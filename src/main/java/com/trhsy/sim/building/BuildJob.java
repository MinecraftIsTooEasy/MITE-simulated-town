package com.trhsy.sim.building;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.data.SimWorldData;
import com.trhsy.sim.npc.NpcData;
import com.trhsy.sim.registry.SimBlocks;
import net.minecraft.Block;
import net.minecraft.EntityPlayer;
import net.minecraft.IInventory;
import net.minecraft.NBTTagCompound;
import net.minecraft.World;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * 一个"正在进行的建筑任务"——持久存在，直到建筑落成或建筑盒被挖掉。
 *
 * <h3>为什么需要它（2026-09-22 玩家明确需求）</h3>
 * 原先 {@link BuildingPlacer#build} 是"一锤子买卖"：材料不够就整个失败、提示玩家重来。
 * 现在改为：建一个 {@code BuildJob} 挂在世界数据里，服务端每个 tick 推进一点——
 * <ul>
 *   <li><b>锚点</b> = 玩家放下的建筑盒（{@link SimBlocks#CONSTRUCTOR_BOX}）。建筑盒被挖掉 → 任务终止（已放置的残骸保留）。</li>
 *   <li><b>料不够不卡死</b>：附近箱子掏空后仍保留任务，玩家往箱子里补料后下一 tick 自动续建。</li>
 *   <li><b>落成才收费 + 登记</b>：中途料尽不扣钱、不登记建筑。</li>
 *   <li><b>持久化</b>：随城市存档写盘，重载世界后任务继续。</li>
 * </ul>
 *
 * <h3>建筑师与建造速度（2026-11-07 按原版 sim 流程补齐）</h3>
 * <p>原版流程是「放建筑盒 → 开界面 → 选分类 → 选建筑 → <b>选一名市民当建筑师</b> → 看确认页 → 开建」，
 * 且<b>建筑师的职业等级决定建造速度</b>（等级越高越快），建造是<b>逐渐进行</b>而不是瞬间落成。
 * 本类因此记录 {@code builderId}，每 tick 的放置预算由该市民的 {@code skillBuilding} 换算成
 * 「等级 0~5 → 每 tick 2~12 块」；建筑师实体同时被派往工地（{@link NpcData#setBuildSite}），
 * 完工后涨熟练度，形成"越建越熟"的正反馈。</p>
 *
 * <h3>缺料提示（2026-11-07 玩家强烈要求）</h3>
 * <p>旧实现在一段缺料里<b>只提示一次</b>（{@code reportedShortfall} 一去不回），玩家补料时只能靠猜要补什么、
 * 体验极差。现在改为：</p>
 * <ul>
 *   <li>提示里直接给出<b>还缺哪些材料、各缺多少</b>（剩余格子需求 − 附近箱子存量），玩家不用猜；</li>
 *   <li><b>每次料用完、且仍缺该材料都会再报一次</b>（有进展即清空记录 ⇒ 下次缺料立即重报）；</li>
 *   <li>一直没人补料时每 10 秒重复提醒一次（不是每 tick 刷屏，也不是永久静默）；</li>
 *   <li>缺口集合变化（缺的东西换了）时立即重报，不等冷却。</li>
 * </ul>
 *
 * <p>建造几何与 {@link BuildingPlacer} 完全一致（以建筑盒前向一格为建筑"最左下角"，建筑盒永不被覆盖）。
 */
public final class BuildJob {

    /** 无建筑师（玩家自建）时每 tick 的放置预算。 */
    private static final int BUDGET_NO_BUILDER = 6;
    /** 等级 0（学徒）时的每 tick 放置预算。 */
    private static final int BUDGET_BASE = 2;
    /** 每提升 1 级增加的每 tick 预算。 */
    private static final int BUDGET_PER_LEVEL = 2;
    /** 建筑师职业等级上限（skillBuilding 100/20 = 5）。 */
    public static final int MAX_LEVEL = 5;

    /** 缺料提示的重复间隔（tick）：10 秒。既不让玩家觉得"没反应"，也不至于刷屏。 */
    private static final int SHORTFALL_REMIND_TICKS = 200;

    /** 建筑师等级名（下标 = 等级 0~5）。 */
    private static final String[] LEVEL_TITLES = {
            "学徒", "工匠", "熟练工匠", "资深建筑师", "建筑师", "大师建筑师"
    };

    /** 蓝图名（反查用，因为蓝图对象本身不序列化）。 */
    public final String blueprintName;
    /** 建筑盒（锚点）坐标。 */
    public final int anchorX, anchorY, anchorZ;
    /** 朝向索引 0=北 1=西 2=南 3=东。 */
    public final int dir;
    /** 发起者名字（用于续建/缺料/落成提示）。 */
    public final String ownerName;

    /** 建筑师市民 id（空串 = 玩家自建，无建筑师）。 */
    public String builderId = "";
    /** 建筑师姓名（仅用于提示；权威数据在 {@link NpcData}）。 */
    public String builderName = "";

    /** 下一个待放置的格子游标（基于 {@link Blueprint#cells} 的线性索引）。 */
    public int nextIndex;
    /** 是否已结束（落成或被终止）。 */
    public boolean done;
    /** 是否因建筑盒被破坏而终止（仅用于日志区分）。 */
    public boolean terminated;

    /** 是否已就"附近无箱子"提示过（避免每个 tick 刷屏）。 */
    public boolean reportedNoChest;
    /** 当前是否处于"缺料暂停"状态（用于续建提示与再次缺料判定）。 */
    public boolean reportedShortfall;
    /** 上次缺料提示的缺口签名（缺口变化 → 立即重报）。 */
    public String lastShortfallSig = "";
    /** 缺料提示冷却（倒数 tick）。 */
    public int shortfallCooldown = 0;
    /** 资金不足提示冷却（倒数 tick，不持久化；重载后再提示一次属正常）。 */
    private int moneyCooldown = 0;

    /** 已放置实体方块数。 */
    public int placed;
    /** 已按逐块扣费记账的方块数（防止落成重复扣费；旧档默认 0 由落成补齐）。 */
    public int chargedBlocks;
    /** 已放置部分的包围盒（落成时作为建筑边界）。 */
    public int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
    public int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;

    public BuildJob(String blueprintName, int anchorX, int anchorY, int anchorZ,
                   int dir, String ownerName) {
        this.blueprintName = blueprintName;
        this.anchorX = anchorX;
        this.anchorY = anchorY;
        this.anchorZ = anchorZ;
        this.dir = dir;
        this.ownerName = ownerName == null ? "" : ownerName;
    }

    /** 由世界/玩家/蓝图/建筑盒坐标即时构造（新建任务用）。 */
    public BuildJob(World world, EntityPlayer player, Blueprint bp, int bx, int by, int bz) {
        this(bp.name, bx, by, bz, BuildingPlacer.playerFacing(player), player.getCommandSenderName());
    }

    // ------------------------------------------------------------ 建筑师

    /** 取建筑师数据（未指定建筑师 / 市民已被删除 → null）。 */
    public NpcData builder() {
        if (this.builderId == null || this.builderId.isEmpty()) {
            return null;
        }
        try {
            UUID id = UUID.fromString(this.builderId);
            NpcData data = SimWorldData.npcs().get(id);
            if (data == null || data.isDead()) {
                return null;
            }
            return data;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 熟练度 → 职业等级（0~{@link #MAX_LEVEL}）。 */
    public static int levelOf(float skill) {
        int lv = (int) (skill / 20.0F);
        if (lv < 0) {
            return 0;
        }
        return Math.min(MAX_LEVEL, lv);
    }

    /** 等级 → 中文职称。 */
    public static String levelTitle(int level) {
        int i = Math.max(0, Math.min(MAX_LEVEL, level));
        return LEVEL_TITLES[i];
    }

    /** 本任务每 tick 能放置的方块数（建筑师等级越高越快；没有建筑师则用默认预算）。 */
    public int budgetPerTick() {
        NpcData b = builder();
        if (b == null) {
            return BUDGET_NO_BUILDER;
        }
        return BUDGET_BASE + levelOf(b.getSkillBuilding()) * BUDGET_PER_LEVEL;
    }

    /** 当前建筑师的等级（无建筑师返回 -1）。 */
    public int builderLevel() {
        NpcData b = builder();
        return b == null ? -1 : levelOf(b.getSkillBuilding());
    }

    /** 把建筑师派到工地（已在该工地则不重复设置）。 */
    private void dispatchBuilder() {
        NpcData b = builder();
        if (b == null) {
            return;
        }
        if (!b.hasBuildSite() || b.getBuildSiteX() != this.anchorX
                || b.getBuildSiteY() != this.anchorY || b.getBuildSiteZ() != this.anchorZ) {
            b.setBuildSite(this.anchorX, this.anchorY, this.anchorZ);
            this.builderName = b.getFullName();
        }
    }

    /** 任务结束时解除建筑师的工地派遣（不解除会让他一直站着不动）。 */
    private void releaseBuilder() {
        NpcData b = builder();
        if (b == null) {
            return;
        }
        b.clearBuildSite();
    }

    // ------------------------------------------------------------ 每 tick 推进

    /**
     * 服务端每个 tick 调用一次：推进本任务的建造。
     *
     * @return 本 tick 是否仍在工作（false = 已结束，应从管理器移除）
     */
    public boolean tick(World world) {
        if (this.done) {
            return false;
        }
        // 夜晚停工（2026-12-18 补缺口 A）：原版 sim 的白天 = worldTime%24000<=11999，
        // 夜里 job.onUpdate 不跑（NpcData.shouldWork:1484-1495），建造随之中断。
        // 这里用同一个原版时钟判定，避免用 MITE isDaytime()（5000~19000）导致停工时段错位。
        // 任务仍存活（返回 true），次日天亮自动续建——建筑盒和箱子都还在原地。
        if (!com.trhsy.sim.npc.NpcData.isSimDaytime(world)) {
            return true;
        }
        // 终止条件：锚点（建筑盒）已不在原地——被玩家挖掉，任务随之终止。
        if (world.getBlockId(this.anchorX, this.anchorY, this.anchorZ) != SimBlocks.CONSTRUCTOR_BOX.blockID) {
            this.done = true;
            this.terminated = true;
            releaseBuilder();
            notify(world, "§c[模拟城市] §f建筑盒已被挖掉，「§e" + this.blueprintName + "§f」的建造中止。");
            SimMod.LOGGER.info("[Sim] 建筑任务终止：建筑盒({})已被移除，蓝图「{}」",
                    this.anchorX + "," + this.anchorY + "," + this.anchorZ, this.blueprintName);
            SimWorldData.markDirty();
            return false;
        }

        Blueprint bp = BlueprintRegistry.byName(this.blueprintName);
        if (bp == null) {
            // 蓝图缺失（理论上不会，因为载入顺序已保证），安全退出避免空转。
            this.done = true;
            releaseBuilder();
            return false;
        }

        // 建筑师可能刚被选上 / 重载存档后实体重新出现 → 每 tick 确保他在往工地走（幂等）。
        dispatchBuilder();

        // 创造模式（对齐原版 JobBuilder:346 gamemode==1）：免材料、免扣费。
        // expense() 内部已按 MODE_CREATIVE 免扣钱；这里再让取料整体跳过，invs 保持空列表即可。
        boolean creative = com.trhsy.sim.SimData.gameMode == com.trhsy.sim.SimData.MODE_CREATIVE;

        // 非免费建筑需要箱子供料；聚合建筑盒附近（半径4格）所有箱子（含大箱子）取料，
        // 而不是只认最近一个 —— 否则玩家把料补到别的箱子里时会永远卡在缺料、不再续建。
        List<IInventory> invs = Collections.emptyList();
        if (!bp.free && !creative) {
            invs = BuildingPlacer.findNearbyInventories(world, this.anchorX, this.anchorY, this.anchorZ);
            if (invs.isEmpty()) {
                if (!this.reportedNoChest) {
                    notify(world, "§c[模拟城市] §f「§e" + bp.name + "§f」建造中：建筑盒附近（半径4格内）没有箱子。"
                            + "放入箱子并装料后会自动续建（不会卡死）。");
                    this.reportedNoChest = true;
                    SimWorldData.markDirty();
                }
                return true; // 任务存活，等玩家放箱子
            }
            this.reportedNoChest = false; // 箱子回来了，允许下次再提示
        }

        int[] f = BuildingPlacer.FORWARD[this.dir];
        int[] r = BuildingPlacer.RIGHT[this.dir];
        int baseX = this.anchorX + f[0];
        int baseZ = this.anchorZ + f[1];
        // 依赖排序：支撑/门框 → 植物 → 床/门双格 → 挂载方块（火把/梯子/活板门等）。
        // 与 BuildingPlacer 共用同一顺序，旧档 nextIndex 语义不变（仍是线性进度游标）。
        int[] order = bp.placementOrder != null && bp.placementOrder.length == bp.cells.length
                ? bp.placementOrder : BuildingPlacer.naturalOrder(bp);

        int budget = Math.max(1, budgetPerTick());
        int placedThisTick = 0;
        boolean shortfall = false;
        boolean noMoney = false;
        // 逐块扣费（对齐原版 JobBuilder:261/496：每放一块扣 0.02，钱不够就停工）。
        // 每 tick 只调用一次 expense（避免每块记一笔日志/写盘），本 tick 累计的扣费块数。
        int chargedThisTick = 0;

        while (this.nextIndex < bp.cells.length && placedThisTick < budget) {
            int orderIdx = this.nextIndex;
            this.nextIndex++;
            int idx = order[orderIdx];

            int y = idx / (bp.length * bp.width);
            int rem = idx % (bp.length * bp.width);
            int z = rem / bp.length;
            int x = rem % bp.length;

            int wx = baseX + x * f[0] + z * r[0];
            int wy = this.anchorY + y;
            int wz = baseZ + x * f[1] + z * r[1];

            Blueprint.Cell cell = bp.cells[idx];
            if (cell == null || cell.block == null) {
                world.setBlockToAir(wx, wy, wz);
                continue;
            }
            Block b = cell.block;
            // 气体（BlockSpecial）：空气状占位区，不落实体方块。
            if (b == SimBlocks.SPECIAL) {
                world.setBlockToAir(wx, wy, wz);
                continue;
            }
            // 走到这里本格计入 solidCount（与 BlueprintRegistry 口径一致：非 null 非 SPECIAL）。
            // 缺钱停工检查放在取料前，避免余额不足时白耗箱子材料（对齐原版先查钱再动手）。
            if (!creative && com.trhsy.sim.data.SimEconomy.money() - chargedThisTick
                    * BuildingPlacer.COST_PER_BLOCK < BuildingPlacer.COST_PER_BLOCK) {
                noMoney = true;
                this.nextIndex--;   // 回退游标，补钱后下一 tick 从同一格续建
                break;
            }
            // 控制箱：留到整栋落成时统一放置（避免半截建筑留下孤儿控制箱）。
            // 但它计入 solidCount，费用照扣（否则落成总额对不上 costOf）。
            if (b == SimBlocks.CONTROL_BOX) {
                chargedThisTick++;
                continue;
            }
            // 模组提供的功能性家具 / 灯箱 / 地毯 / 气体等：照常放置，不从箱子扣料。
            // （原版机制：仅"原版建材"需要玩家从箱子供料；模组方块一律由模组免费自动放置）
            if (!BuildingPlacer.isRequiredBlock(cell)) {
                if (SimBlockPlacer.placeCell(world, bp, idx, this.dir, baseX, this.anchorY, baseZ, f, r)) {
                    addBounds(wx, wy, wz);
                    this.placed++;
                    placedThisTick++;
                    chargedThisTick++;
                }
                continue;
            }
            // 结构材料（原版建材）：从箱子取 1 个对应物品，取到才放置。
            // 取不到 → 暂停推进（break 且回退游标），等玩家补料后下一 tick 从同一格续建；
            // 绝不"跳过"后续方块，否则补料后那些方块永远缺位、建筑莫名"落成"并扣钱。
            int itemId = BuildingPlacer.itemIdForBlock(b);
            // 免费蓝图（FREE=1）不消耗箱子材料（仅扣钱），此时 invs 为空，必须跳过扣料，否则 NPE 崩溃
            if (!invs.isEmpty()) {
                int taken = BuildingPlacer.consumeFor(invs, itemId, cell.meta, 1);
                if (taken < 1) {
                    shortfall = true;
                    this.nextIndex--;   // 关键：游标回退到本格，下一 tick 重试（暂停而非跳过）
                    break;
                }
            }
            if (SimBlockPlacer.placeCell(world, bp, idx, this.dir, baseX, this.anchorY, baseZ, f, r)) {
                addBounds(wx, wy, wz);
                this.placed++;
                placedThisTick++;
                chargedThisTick++;
            }
        }

        // 本 tick 实际推进的方块统一扣费（每块 0.02，与原版逐块扣费等价，只是合并成一次记账）。
        if (chargedThisTick > 0) {
            com.trhsy.sim.data.SimEconomy.expense(
                    chargedThisTick * BuildingPlacer.COST_PER_BLOCK, "建造 " + bp.name);
            this.chargedBlocks += chargedThisTick;
        }

        if (shortfall) {
            reportShortfall(world, bp, invs);
        } else if (noMoney) {
            reportNoMoney(world, bp);
        } else if (placedThisTick > 0) {
            // 之前处于缺料暂停、本 tick 又有进展 → 说明补料生效，明确告知玩家已续建。
            if (this.reportedShortfall) {
                notify(world, "§a[模拟城市] §f「§e" + bp.name + "§f」材料已补齐，继续建造中……");
            }
            // 有进展：清空缺口记录 ⇒ 下次再缺料（哪怕是同一种材料）会立即重新提示，不会静默。
            this.reportedShortfall = false;
            this.lastShortfallSig = "";
            this.shortfallCooldown = 0;
            this.moneyCooldown = 0; // 资金已补上并恢复施工，允许下次缺钱立即提示
        }

        // 全部格子处理完 → 落成。
        if (this.nextIndex >= bp.cells.length) {
            completeBuilding(world, bp, f, r, baseX, baseZ);
            this.done = true;
            SimWorldData.markDirty();
            return false;
        }

        SimWorldData.markDirty();
        return true;
    }

    /**
     * 缺料提示（2026-11-07 重写）。
     *
     * <p>规则：缺口集合变化 → 立即报；否则每 {@link #SHORTFALL_REMIND_TICKS} 重复一次。
     * 提示里直接列出<b>还缺哪些材料、各缺多少</b>，免去玩家猜测。</p>
     */
    private void reportShortfall(World world, Blueprint bp, List<IInventory> invs) {
        this.reportedShortfall = true;
        if (this.shortfallCooldown > 0) {
            this.shortfallCooldown--;
        }
        List<BuildingPlacer.Need> gaps = BuildingPlacer.shortfalls(bp, this.nextIndex, invs);
        String sig = signatureOf(gaps);
        boolean changed = !sig.equals(this.lastShortfallSig);
        if (!changed && this.shortfallCooldown > 0) {
            return; // 同一缺口且冷却中：不重复刷屏
        }
        StringBuilder msg = new StringBuilder();
        msg.append("§e[模拟城市] §f「§e").append(bp.name).append("§f」材料不足，已暂停在第 ")
                .append(this.placed).append("/").append(bp.cells.length).append(" 块：§f还缺 ");
        if (gaps.isEmpty()) {
            // 极少数情况：格子被别的玩家方块占位/取料竞态，缺口算不出来仍取不到料
            msg.append("§c所需方块§f（附近箱子已空，请补充本蓝图用到的建材）");
        } else {
            msg.append(BuildingPlacer.describeShortfalls(gaps, 5));
            msg.append("§8（* 表示木板/原木/羊毛可用任意变体）");
        }
        msg.append("§7。把材料放进建筑盒 4 格内的箱子即自动续建；本提示每 10 秒重复一次。");
        notify(world, msg.toString());
        this.lastShortfallSig = sig;
        this.shortfallCooldown = SHORTFALL_REMIND_TICKS;
        // 服务端日志同步落盘，方便排查"到底缺什么"（聊天框会被刷掉）
        SimMod.LOGGER.info("[Sim] 缺料暂停：{} @ ({},{},{}) 进度 {}/{} 缺口 {}",
                bp.name, this.anchorX, this.anchorY, this.anchorZ,
                this.placed, bp.cells.length, sig);
        SimWorldData.markDirty();
    }

    /** 资金不足停工提示（对齐原版 JobBuilder:261-264 的"钱不够就停"）。冷却避免每 tick 刷屏。 */
    private void reportNoMoney(World world, Blueprint bp) {
        if (this.moneyCooldown > 0) {
            this.moneyCooldown--;
            return;
        }
        notify(world, "§e[模拟城市] §f「§e" + bp.name + "§f」建造暂停：资金不足（每块需 "
                + String.format("%.2f", BuildingPlacer.COST_PER_BLOCK)
                + "），已建 §e" + this.placed + "/" + bp.cells.length
                + "§f。向金库充钱后自动续建；本提示每 10 秒重复一次。");
        this.moneyCooldown = SHORTFALL_REMIND_TICKS;
        SimWorldData.markDirty();
    }

    /** 缺口签名（item:meta:count 拼接），用于判断"缺的东西有没有变化"。 */
    private static String signatureOf(List<BuildingPlacer.Need> gaps) {
        if (gaps == null || gaps.isEmpty()) {
            return "empty";
        }
        StringBuilder sb = new StringBuilder();
        for (BuildingPlacer.Need n : gaps) {
            sb.append(n.itemId).append(':').append(n.meta).append(':').append(n.count).append(',');
        }
        return sb.toString();
    }

    // ------------------------------------------------------------ 落成

    private void completeBuilding(World world, Blueprint bp, int[] f, int[] r, int baseX, int baseZ) {
        // 控制箱（建筑身份锚点）落点：蓝图自带 $ 用其偏移，否则取 (0,0,0) 角。
        int cgx = bp.controlX >= 0 ? bp.controlX : 0;
        int cgy = bp.controlY >= 0 ? bp.controlY : 0;
        int cgz = bp.controlZ >= 0 ? bp.controlZ : 0;
        int cwx = baseX + cgx * f[0] + cgz * r[0];
        int cwy = this.anchorY + cgy;
        int cwz = baseZ + cgx * f[1] + cgz * r[1];

        world.setBlock(cwx, cwy, cwz, SimBlocks.CONTROL_BOX.blockID, 0, 3);
        addBounds(cwx, cwy, cwz);

        float cost = BuildingPlacer.costOf(bp);
        // 逐块扣费已按每块 0.02 记账；这里只补齐尚未扣过的差额（控制箱/边界情况），
        // 保证总额严格等于 costOf(bp)=solidCount*0.02，与原版一致且不会重复扣费。
        int remaining = bp.solidCount - this.chargedBlocks;
        if (remaining > 0) {
            com.trhsy.sim.data.SimEconomy.expense(remaining * BuildingPlacer.COST_PER_BLOCK,
                    "建造 " + bp.name + "（补齐）");
            this.chargedBlocks = bp.solidCount;
        }

        if (this.minX == Integer.MAX_VALUE) {
            this.minX = baseX; this.minY = this.anchorY; this.minZ = baseZ;
            this.maxX = baseX + (bp.length - 1) * Math.abs(f[0]) + (bp.width - 1) * Math.abs(r[0]);
            this.maxZ = baseZ + (bp.length - 1) * Math.abs(f[1]) + (bp.width - 1) * Math.abs(r[1]);
            this.maxY = this.anchorY + bp.height - 1;
        }

        SimBuilding building = new SimBuilding(bp.name, bp.category, bp.job, cwx, cwy, cwz);
        building.minX = this.minX; building.minY = this.minY; building.minZ = this.minZ;
        building.maxX = this.maxX; building.maxY = this.maxY; building.maxZ = this.maxZ;
        if (building.isResidential()) {
            building.maxResidents = Math.max(1, bp.bedCount);
            building.rent = bp.indexSize() * 0.01F;  // 原版 JobBuilder:693
        } else if (building.isWork()) {
            building.maxWorkers = 2;
        }
        BuildingManager.register(building);

        // 完工：建筑师涨熟练度（越建越快），并解除工地派遣
        NpcData builder = builder();
        if (builder != null) {
            builder.growSkillForWork(2, 2.0F);
            this.builderName = builder.getFullName();
            int lv = levelOf(builder.getSkillBuilding());
            notify(world, String.format("§7建筑师 §f%s §7完成本栋，建造熟练度 +2（当前 §e%s Lv.%d§7）。",
                    builder.getFullName(), levelTitle(lv), lv + 1));
        }
        releaseBuilder();

        SimMod.LOGGER.info("[Sim] 建筑落成：{} 类型={} 锚点({},{},{}) 朝向{} 实体方块 {} 扣款 {} 建筑师={}",
                bp.name, building.type, this.anchorX, this.anchorY, this.anchorZ,
                BuildingPlacer.DIR_NAME[this.dir], this.placed, String.format("%.2f", cost),
                this.builderName.isEmpty() ? "无（玩家自建）" : this.builderName);

        com.trhsy.sim.audio.SimSounds.play(world, this.anchorX + 0.5, this.anchorY + 0.5, this.anchorZ + 0.5,
                com.trhsy.sim.audio.SimSounds.CONSTRUCTION, 1.0F, 1.0F);
        notify(world, String.format(
                "§a[模拟城市] §f「§e%s§f」建造完成！§7（建筑盒不会被覆盖，可继续放新建筑盒开建下一栋）", bp.name));
        boolean creative = com.trhsy.sim.SimData.gameMode == com.trhsy.sim.SimData.MODE_CREATIVE;
        if (creative) {
            notify(world, "§7创造模式：免材料、免建造费（对齐原版 gamemode==1）。");
        } else if (bp.free) {
            notify(world, String.format("§7扣款 %.2f（免费建筑，仅消耗金钱）。", cost));
        } else {
            notify(world, String.format("§7扣款 %.2f，并消耗了箱子里的材料。", cost));
        }
        if (building.isResidential()) {
            notify(world, String.format("§7这是住宅，可容纳 §e%d§7 名市民自动入住。", building.maxResidents));
        } else if (building.isWork()) {
            notify(world, String.format("§7这是工作建筑（§e%s§f），右键控制箱可招募 §e%d§7 名工人。",
                    building.workType, building.maxWorkers));
        } else {
            notify(world, "§7这是装饰建筑（不入住、不招工）。");
        }
        notify(world, String.format("§7建筑内控制箱位置：§f%d, %d, %d", cwx, cwy, cwz));

        // 住宅刚落成就立刻安排无家可归的市民入住（不等下一分钟节拍，玩家能马上看到变化）
        if (building.isResidential()) {
            com.trhsy.sim.npc.SimHousing.fillVacancies(world, this.ownerName);
        }
    }

    private void addBounds(int x, int y, int z) {
        if (x < this.minX) this.minX = x;
        if (y < this.minY) this.minY = y;
        if (z < this.minZ) this.minZ = z;
        if (x > this.maxX) this.maxX = x;
        if (y > this.maxY) this.maxY = y;
        if (z > this.maxZ) this.maxZ = z;
    }

    /** 给发起者发聊天消息（在线才发；离线则忽略，避免空指针）。 */
    private void notify(World world, String msg) {
        if (this.ownerName.isEmpty()) {
            return;
        }
        EntityPlayer p = world.getPlayerEntityByName(this.ownerName);
        if (p != null) {
            p.addChatMessage(msg);
        }
    }

    // ------------------------------------------------------------ 持久化

    public void writeToNbt(NBTTagCompound tag) {
        tag.setString("bp", this.blueprintName);
        tag.setInteger("ax", this.anchorX);
        tag.setInteger("ay", this.anchorY);
        tag.setInteger("az", this.anchorZ);
        tag.setInteger("dir", this.dir);
        tag.setString("owner", this.ownerName);
        tag.setString("builderId", this.builderId == null ? "" : this.builderId);
        tag.setString("builderName", this.builderName == null ? "" : this.builderName);
        tag.setInteger("next", this.nextIndex);
        tag.setInteger("placed", this.placed);
        tag.setInteger("charged", this.chargedBlocks);
        tag.setBoolean("rnc", this.reportedNoChest);
        tag.setBoolean("rsf", this.reportedShortfall);
        tag.setString("gapSig", this.lastShortfallSig == null ? "" : this.lastShortfallSig);
        tag.setInteger("gapCd", this.shortfallCooldown);
        tag.setInteger("minX", this.minX); tag.setInteger("minY", this.minY); tag.setInteger("minZ", this.minZ);
        tag.setInteger("maxX", this.maxX); tag.setInteger("maxY", this.maxY); tag.setInteger("maxZ", this.maxZ);
    }

    public static BuildJob fromNbt(NBTTagCompound tag) {
        BuildJob job = new BuildJob(
                tag.getString("bp"),
                tag.getInteger("ax"), tag.getInteger("ay"), tag.getInteger("az"),
                tag.getInteger("dir"), tag.getString("owner"));
        job.builderId = tag.getString("builderId");
        job.builderName = tag.getString("builderName");
        job.nextIndex = tag.getInteger("next");
        job.placed = tag.getInteger("placed");
        // 旧档无 charged 键 → 0，落成时按 solidCount 补齐差额，不会重复扣费。
        job.chargedBlocks = tag.hasKey("charged") ? tag.getInteger("charged") : 0;
        job.reportedNoChest = tag.getBoolean("rnc");
        job.reportedShortfall = tag.getBoolean("rsf");
        job.lastShortfallSig = tag.hasKey("gapSig") ? tag.getString("gapSig") : "";
        job.shortfallCooldown = tag.hasKey("gapCd") ? tag.getInteger("gapCd") : 0;
        job.minX = tag.getInteger("minX"); job.minY = tag.getInteger("minY"); job.minZ = tag.getInteger("minZ");
        job.maxX = tag.getInteger("maxX"); job.maxY = tag.getInteger("maxY"); job.maxZ = tag.getInteger("maxZ");
        return job;
    }
}
