package com.trhsy.sim.building;

import com.trhsy.sim.data.SimEconomy;
import com.trhsy.sim.SimData;
import com.trhsy.sim.SimMod;
import com.trhsy.sim.building.BuildingManager;
import com.trhsy.sim.building.SimBuilding;
import com.trhsy.sim.data.SimWorldData;
import com.trhsy.sim.registry.SimBlocks;
import net.minecraft.Block;
import net.minecraft.EntityPlayer;
import net.minecraft.IInventory;
import net.minecraft.InventoryLargeChest;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.TileEntity;
import net.minecraft.TileEntityChest;
import net.minecraft.World;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 建筑放置器（测试实现：瞬时落成，扣钱 + 从附近箱子取材料）。
 *
 * <h3>锚点语义（2026-09-22 按实机反馈修正）</h3>
 * <b>建筑盒（玩家放下的控制箱）永不被建筑覆盖。</b>
 * 建筑以玩家朝向为基准，其<b>最左下角</b>位于建筑盒<b>向前一格</b>处：
 * <pre>
 *   朝向 dir = floor(rotationYaw*4/360 + 0.5) & 3   （0=北 1=西 2=南 3=东，照抄原版 BlockPistonBase）
 *   前向向量 F = FORWARD[dir]，右向向量 R = RIGHT[dir]
 *   起点(最左下角) base = (boxX + F.x, boxY, boxZ + F.z)        ← 盒子前向一格，盒子本身永不被占用
 *   网格 (gx=长, gz=宽, y=层)：
 *      wx = base.x + gx*F.x + gz*R.x
 *      wz = base.z + gx*F.z + gz*R.z
 *      wy = boxY + y                                   ← 第一行 y=0 是最底层，建筑从盒子同高向上长
 * </pre>
 * 蓝图里的 {@code $} 会在它自己的偏移处生成一栋建筑内部的控制箱（原版 {@code $} 即控制箱标记）。
 *
 * <h3>材料消耗规则（2026-09-22 玩家反馈修正）</h3>
 * <ul>
 *   <li>除声明 {@code FREE=1} 的蓝图外，必须从建筑盒附近（半径 4 格）的<b>箱子</b>取料。</li>
 *   <li><b>支持大箱子</b>：两个木箱并排组成的双格箱会被识别为 {@link InventoryLargeChest}，容量合计。</li>
 *   <li><b>边建边消耗</b>：放置每个结构方块时即时从箱子扣 1 个对应材料；<b>只有在箱子被掏空、建筑仍没建完时才提示缺料</b>，
 *       而不是事先全量预判。中途料尽则停止放置该材料方块（留空气），并汇总尚缺清单。</li>
 *   <li>气体方块（{@code 0~9}）按原版 {@code BlockSpecial} 语义为<b>空气状占位区</b>，建造时不落实体方块。</li>
 *   <li>门/床等模组提供的功能性家具照常放置，但不从箱子扣除。</li>
 *   <li>仅当整栋按蓝图完整落成时才扣建造费；中途料尽则只放置已供料的部分、不收费、不登记建筑。</li>
 * </ul>
 */
public final class BuildingPlacer {

    /** 蓝图未携带 placementOrder 时的自然索引顺序（兼容旧档/运行时构造）。 */
    static int[] naturalOrder(Blueprint bp) {
        int[] order = new int[bp.cells == null ? 0 : bp.cells.length];
        for (int i = 0; i < order.length; i++) {
            order[i] = i;
        }
        return order;
    }

    /** 每个实体方块的建造费用。 */
    public static final float COST_PER_BLOCK = 0.02F;

    /** 朝向索引 0=北 1=西 2=南 3=东（与 BlockPistonBase 的公式一致）。 */
    public static final int[][] FORWARD = {
            {0, -1},  // 0 北
            {-1, 0},  // 1 西
            {0, 1},   // 2 南
            {1, 0},   // 3 东
    };
    /** 玩家右手方向（前向顺时针 90°，用于展开建筑宽度）。 */
    public static final int[][] RIGHT = {
            {1, 0},   // 0 北 → 右为东
            {0, -1},  // 1 西 → 右为北
            {-1,0},   // 2 南 → 右为西
            {0, 1},   // 3 东 → 右为南
    };
    static final String[] DIR_NAME = {"北", "西", "南", "东"};

    private BuildingPlacer() {
    }

    public static float costOf(Blueprint bp) {
        return bp.solidCount * COST_PER_BLOCK;
    }

    /** 由玩家朝向推导朝向索引（0=北 1=西 2=南 3=东）。 */
    public static int playerFacing(EntityPlayer player) {
        return (int) Math.floor((player.rotationYaw * 4.0D / 360.0D) + 0.5D) & 3;
    }

    /**
     * 建造前的通用落位校验（瞬时建造 / 渐进施工共用）。
     *
     * <p>① Y 边界：MITE {@code World.setBlock} 只接受 y∈[0,255]，越界会静默失败；
     * 若不拦，建筑照样扣费登记、但实际方块/控制箱丢失，变成"幽灵建筑"。
     * ② 重复建造：同一控制箱坐标已有建筑时拒绝，避免新控制箱覆盖旧建筑登记，
     * 旧建筑仍留在 {@code BuildingManager} 里占床位/工位/收租。</p>
     *
     * @return 校验失败的原因文案（已可直接发给玩家）；通过返回 {@code null}
     */
    static String placementError(EntityPlayer player, Blueprint bp,
                                 int boxX, int boxY, int boxZ) {
        if (bp == null) {
            return "§c[模拟城市] §f这个蓝图不存在，无法建造。";
        }
        int top = boxY + bp.height - 1;
        if (boxY < 0 || top > 255) {
            return String.format(
                    "§c[模拟城市] §f这里高度不够：建筑共 §e%d§f 层，从 Y=§e%d§f 起建会超出世界顶部（Y=255）。请到低一点的地方再建。",
                    bp.height, boxY);
        }
        int dir = playerFacing(player);
        int[] f = FORWARD[dir];
        int[] r = RIGHT[dir];
        int baseX = boxX + f[0];
        int baseZ = boxZ + f[1];
        int cgx = bp.controlX >= 0 ? bp.controlX : 0;
        int cgy = bp.controlY >= 0 ? bp.controlY : 0;
        int cgz = bp.controlZ >= 0 ? bp.controlZ : 0;
        int cwx = baseX + cgx * f[0] + cgz * r[0];
        int cwy = boxY + cgy;
        int cwz = baseZ + cgx * f[1] + cgz * r[1];
        if (BuildingManager.getByControl(cwx, cwy, cwz) != null) {
            return "§c[模拟城市] §f这里已经有建筑的控制箱了，请换个位置或先拆掉旧建筑。";
        }
        return null;
    }

    /**
     * 以 (boxX/Y/Z) 处的建筑盒为锚点（永不被覆盖），按玩家朝向瞬时落成整栋建筑。
     *
     * @return 失败返回 null（并给玩家聊天反馈）；成功返回已扣费用
     */
    public static Float build(World world, EntityPlayer player, Blueprint bp,
                              int boxX, int boxY, int boxZ) {
        return build(world, player, bp, boxX, boxY, boxZ, false);
    }

    /**
     * dev 指令建造（{@code /sim build}，2026-12-18）：以玩家所在格为锚点、朝向为方向瞬时落成。
     *
     * <p>与正常建造的唯一区别：跳过城市开启 / 余额 / 材料 / 扣费四项校验，
     * 但<b>照常登记建筑</b>（住宅可入住、工作建筑可招工、控制箱可右键），
     * 因为是 dev 调试工具，产出必须是"功能完整的真建筑"而非空壳。</p>
     */
    public static Float buildDev(World world, EntityPlayer player, Blueprint bp,
                                 int boxX, int boxY, int boxZ) {
        return build(world, player, bp, boxX, boxY, boxZ, true);
    }

    private static Float build(World world, EntityPlayer player, Blueprint bp,
                               int boxX, int boxY, int boxZ, boolean dev) {
        if (!SimData.running && !dev) {
            player.addChatMessage("§7[模拟城市] §f城市玩法尚未开启，请先用§e模拟城市启动卷轴§f开启。");
            return null;
        }

        // 落位校验：高度越界 / 控制箱已存在（避免扣费后静默丢方块或产生幽灵建筑）
        String placementErr = placementError(player, bp, boxX, boxY, boxZ);
        if (placementErr != null) {
            player.addChatMessage(placementErr);
            return null;
        }

        float cost = costOf(bp);
        if (!dev && !SimEconomy.has(cost)) {
            player.addChatMessage(String.format(
                    "§c[模拟城市] §f余额不足：需要 §e%.2f§f，当前 §e%.2f§f。", cost, SimEconomy.money()));
            return null;
        }

        // 材料检测（非免费建筑）：聚合建筑盒附近所有箱子（含大箱子）取料，边建边扣，料尽才提示
        // dev 建造不取料、不扣费：invs 保持空，下方扣料分支整体跳过
        List<IInventory> invs = java.util.Collections.emptyList();
        if (!bp.free && !dev) {
            invs = findNearbyInventories(world, boxX, boxY, boxZ);
            if (invs.isEmpty()) {
                player.addChatMessage(String.format(
                        "§c[模拟城市] §f建造「§e%s§f」需要材料：请在建筑盒附近（半径4格内）放一个箱子（两个并排木箱可组成大箱子），并放入所需方块。",
                        bp.name));
                return null;
            }
        }

        int dir = playerFacing(player);
        int[] f = FORWARD[dir];
        int[] r = RIGHT[dir];
        // 朝向型方块（床/火把/梯子/门/楼梯等）的 meta 由 SimBlockPlacer 按
        // 「玩家朝向 vs 蓝图 DIR」旋转（2026-12-19 修复，对齐原版 JobBuilder:410-490）。

        // 建筑最左下角 = 盒子前向一格（盒子本身永不被占用）
        int baseX = boxX + f[0];
        int baseZ = boxZ + f[1];

        // 建筑内控制箱（锚点）坐标：蓝图自带 $ 用其坐标，否则用 (0,0,0) 角
        int cgx = bp.controlX >= 0 ? bp.controlX : 0;
        int cgy = bp.controlY >= 0 ? bp.controlY : 0;
        int cgz = bp.controlZ >= 0 ? bp.controlZ : 0;
        boolean needsControlBox = bp.controlX < 0;
        int cwx = baseX + cgx * f[0] + cgz * r[0];
        int cwy = boxY + cgy;
        int cwz = baseZ + cgx * f[1] + cgz * r[1];

        int placed = 0;
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;

        // 缺料汇总（物品显示名 → 尚缺数量）
        Map<String, Integer> missing = new LinkedHashMap<>();
        boolean shortfall = false;

        // 依赖排序：先地板/墙/门框 → 植物 → 床/门双格 → 火把/梯子/活板门等挂载方块，
        // 避免 MITE Block.isLegalAt 在支撑或伴侣尚未就位时触发 onNotLegal 静默掉落。
        int[] order = bp.placementOrder != null && bp.placementOrder.length == bp.cells.length
                ? bp.placementOrder : naturalOrder(bp);
        for (int idx : order) {
            Blueprint.Cell cell = bp.cells[idx];
            int floor = bp.length * bp.width;
            int y = idx / floor;
            int rem = idx % floor;
            int gz = rem / bp.length;
            int gx = rem % bp.length;
            int wx = baseX + gx * f[0] + gz * r[0];
            int wy = boxY + y;
            int wz = baseZ + gx * f[1] + gz * r[1];

            if (cell == null || cell.block == null) {
                world.setBlockToAir(wx, wy, wz);
                continue;
            }
            Block b = cell.block;
            // 气体（BlockSpecial）：空气状占位区，不落实体方块（修复"隐形实心地板"bug）
            if (b == SimBlocks.SPECIAL) {
                world.setBlockToAir(wx, wy, wz);
                continue;
            }
            // 控制箱：延迟到最后（整栋落成时）再放，避免半截建筑留下孤儿控制箱
            if (b == SimBlocks.CONTROL_BOX) {
                continue;
            }
            // 模组提供的功能性家具 / 灯箱 / 地毯 / 气体等：照常放置，不从箱子扣料
            // （原版机制：仅"原版建材"需要玩家从箱子供料；模组方块一律由模组免费自动放置）
            if (!isRequiredBlock(cell)) {
                if (SimBlockPlacer.placeCell(world, bp, idx, dir, baseX, boxY, baseZ, f, r)) {
                    placed++;
                    minX = Math.min(minX, wx); minY = Math.min(minY, wy); minZ = Math.min(minZ, wz);
                    maxX = Math.max(maxX, wx); maxY = Math.max(maxY, wy); maxZ = Math.max(maxZ, wz);
                }
                continue;
            }
            // 结构材料（原版建材）：从箱子取 1 个对应物品，取到才放置，取不到则留空气并记缺料
            int itemId = itemIdForBlock(b);
            // 免费蓝图（FREE=1）invs 为空，跳过扣料（仅扣钱），避免 NPE
            if (!invs.isEmpty()) {
                int taken = consumeFromInventory(invs, itemId, cell.meta, 1);
                if (taken < 1) {
                    shortfall = true;
                    missing.merge(itemName(itemId, cell.meta), 1, Integer::sum);
                    world.setBlockToAir(wx, wy, wz);
                    continue;
                }
            }
            if (SimBlockPlacer.placeCell(world, bp, idx, dir, baseX, boxY, baseZ, f, r)) {
                placed++;
                minX = Math.min(minX, wx); minY = Math.min(minY, wy); minZ = Math.min(minZ, wz);
                maxX = Math.max(maxX, wx); maxY = Math.max(maxY, wy); maxZ = Math.max(maxZ, wz);
            }
        }

        // 中途料尽：只放置了已供料的部分，不收费、不登记建筑、不放置控制箱
        if (shortfall) {
            player.addChatMessage(String.format("§c[模拟城市] §f「§e%s§f」材料不足，箱子已掏空但建筑尚未建成。还缺：", bp.name));
            for (Map.Entry<String, Integer> e : missing.entrySet()) {
                player.addChatMessage("§7  - " + e.getKey() + " x" + e.getValue());
            }
            player.addChatMessage("§7（已放置的部分结构保留在世界上，补全材料后重新建造即可；本次未扣建造费）");
            SimWorldData.markDirty();
            return null;
        }

        // 整栋落成：放置控制箱（锚点）+ 扣费 + 登记
        if (needsControlBox) {
            world.setBlock(cwx, cwy, cwz, SimBlocks.CONTROL_BOX.blockID, 0, 3);
        } else {
            world.setBlock(cwx, cwy, cwz, SimBlocks.CONTROL_BOX.blockID, 0, 3);
        }
        placed++;
        minX = Math.min(minX, cwx); minY = Math.min(minY, cwy); minZ = Math.min(minZ, cwz);
        maxX = Math.max(maxX, cwx); maxY = Math.max(maxY, cwy); maxZ = Math.max(maxZ, cwz);

        // dev 建造不扣钱；正常建造才记账
        if (!dev) {
            SimEconomy.expense(cost, "建造 " + bp.name);
        }
        SimWorldData.markDirty();

        if (minX == Integer.MAX_VALUE) {
            minX = baseX; minY = boxY; minZ = baseZ;
            maxX = baseX + (bp.length - 1) * Math.abs(f[0]) + (bp.width - 1) * Math.abs(r[0]);
            maxZ = baseZ + (bp.length - 1) * Math.abs(f[1]) + (bp.width - 1) * Math.abs(r[1]);
            maxY = boxY + bp.height - 1;
        }

        SimBuilding building = new SimBuilding(bp.name, bp.category, bp.job, cwx, cwy, cwz);
        building.minX = minX; building.minY = minY; building.minZ = minZ;
        building.maxX = maxX; building.maxY = maxY; building.maxZ = maxZ;
        // 精确拆除所需：锚点与控制箱朝向（与 BuildJob 落块公式同源）
        building.anchorX = boxX; building.anchorY = boxY; building.anchorZ = boxZ;
        building.dir = dir;
        if (building.isResidential()) {
            building.maxResidents = Math.max(1, bp.bedCount);
            // 原版 JobBuilder:693：rent = 蓝图方块数 × 0.01（房子越大租金越高）
            building.rent = bp.indexSize() * 0.01F;
        } else if (building.isWork()) {
            building.maxWorkers = 2;            // 每座工作建筑默认招 2 名工人
        }
        BuildingManager.register(building);
        SimWorldData.markDirty();
        com.trhsy.sim.audio.SimSounds.play(world, boxX + 0.5, boxY + 0.5, boxZ + 0.5,
                com.trhsy.sim.audio.SimSounds.CONSTRUCTION, 1.0F, 1.0F);

        SimMod.LOGGER.info("[Sim] 建筑落成：{} 类型={} 锚点({},{},{}) 朝向{} 起点({},{},{}) {} 实体方块 {}",
                bp.name, building.type, boxX, boxY, boxZ, DIR_NAME[dir], baseX, boxY, baseZ,
                dev ? "dev免耗" : "扣款 " + String.format("%.2f", cost), placed);

        if (dev) {
            player.addChatMessage(String.format(
                    "§a[模拟城市] §f[dev]「§e%s§f」建造完成！§7朝向§f%s§7，以你所在格为基点（前方起建）。§c不扣钱、不耗方块。",
                    bp.name, DIR_NAME[dir]));
        } else {
            player.addChatMessage(String.format(
                    "§a[模拟城市] §f「§e%s§f」建造完成！§7朝向§f%s§7，从建筑盒前方起建（建筑盒不会被覆盖）。",
                    bp.name, DIR_NAME[dir]));
            if (bp.free) {
                player.addChatMessage(String.format("§7扣款 %.2f（免费建筑，仅消耗金钱）。", cost));
            } else {
                player.addChatMessage(String.format("§7扣款 %.2f，并消耗了箱子里的材料。", cost));
            }
        }

        String typeHint;
        if (building.isResidential()) {
            typeHint = String.format("§7这是住宅，可容纳 §e%d§7 名市民自动入住。", building.maxResidents);
        } else if (building.isWork()) {
            typeHint = String.format("§7这是工作建筑（§e%s§f），右键控制箱可招募 §e%d§7 名工人。", building.workType, building.maxWorkers);
        } else {
            typeHint = "§7这是装饰建筑（不入住、不招工）。";
        }
        player.addChatMessage(typeHint);
        player.addChatMessage(String.format(
                "§7建筑内控制箱位置：§f%d, %d, %d §7（右键它可管理本栋建筑）", cwx, cwy, cwz));

        // 住宅落成即分配入住（2026-12-18 补缺口 B）：
        // BuildJob 的渐进建造路径已在 completeBuilding 里调过，但**瞬时建造**（正常 /sim build dev）
        // 此前漏了这一步 → 表现为"住宅造好却不绑定家、无家市民卡住人口生成"。
        // fillVacancies 内部按 age/maxResidents 判定，空住宅无人可住时是零开销，重复调用安全。
        if (building.isResidential()) {
            int moved = com.trhsy.sim.npc.SimHousing.fillVacancies(world, player.getCommandSenderName());
            player.addChatMessage(String.format(
                    "§7入住检查：§e%d§7 名无家市民已迁入（无符合条件者则稍后自动再试）。", moved));
        }
        return cost;
    }

    // ---------------------------------------------------------------- 材料检测（非免费建筑需从附近箱子取料）

    /** 一种所需材料：物品 id + metadata + 数量。 */
    private static final class ReqItem {
        final int itemId;
        final int meta;
        int count;

        ReqItem(int itemId, int meta, int count) {
            this.itemId = itemId;
            this.meta = meta;
            this.count = count;
        }
    }

    /** 把方块映射到玩家手中对应的"物品 id"（床/门等物品与方块 id 不同）。 */
    static int itemIdForBlock(Block b) {
        if (b == Block.bed) {
            return Item.bed.itemID;
        }
        if (b == Block.doorWood) {
            return Item.doorWood.itemID;
        }
        if (b == Block.doorIron) {
            return Item.doorIron.itemID;
        }
        return b.blockID;
    }

    /**
     * 一个方块是否为"需要从箱子供料的原版建材"。
     * 对照原版 {@code BuildingBlueprint.isRequiredBlock()}：仅原版建材才需要玩家从箱子供料；
     * 模组自己的方块（灯箱 / 地毯 / 控制箱 / 气体 / 门 / 床 / 栅栏门 / 玻璃板 / 铁栅栏 等）一律由模组免费自动放置。
     *
     * <p>原版列表含 {@code Blocks.STONE} / {@code LOG2} / {@code Wall}，但 MITE 1.6.4 中
     * stone 没有可放置的对应 item（掉落的是圆石）、log2/wall 也不存在，故在此适配剔除，
     * 否则会变成"永远缺料、建筑卡死"。</p>
     */
    static boolean isRequiredBlock(Block b) {
        return b == Block.planks
                || b == Block.cobblestone
                || b == Block.glass
                || b == Block.cloth            // 羊毛
                || b == Block.brick
                || b == Block.dirt
                || b == Block.stoneBrick
                || b == Block.wood             // 原木（Logs）
                || b == Block.fence;           // 木栅栏
    }

    /**
     * 逐格供料判定：原版 {@code minecraft:ice} 不在 {@code BuildingBlueprint.isRequiredBlock()}
     * 列表内（免费自动放置），改映 MITE 淡蓝玻璃后仍须保持免费，不能把 9877 格冰算成玻璃需求。
     */
    static boolean isRequiredBlock(Blueprint.Cell cell) {
        return cell != null && !cell.freeSupply && isRequiredBlock(cell.block);
    }

    /**
     * 在建筑盒周围（半径 4 格）收集<b>所有</b>可用箱子库存（相邻双箱合并为大箱子，避免重复计数）。
     *
     * <p><b>⚠ 2026-11-07 修正「补料后不续建」：</b>旧实现 {@code findNearbyInventory} 只取
     * 「离建筑盒最近的那一个箱子」(+它相邻的那一个)。实机表现：玩家把材料补到附近<b>另一个</b>
     * 箱子、或最近的箱子恰好是空的时，任务会永远卡在缺料、不再续建（「补料后大部分建筑停下，
     * 只有少数继续」——只有最近箱子正好是被填满那个的建筑才会动）；两个建筑盒挨着时还会各认一个
     * 空箱，出现「一个动一个不动」。改为<b>聚合半径内全部箱子</b>后，只要材料在任意一个附近箱子里
     * 就能续建，多个建筑箱也能各自从共享箱子群取料。</p>
     *
     * @return 附近箱子库存列表（可能为空）；相邻双箱会合并成一个 {@link InventoryLargeChest}
     */
    static List<IInventory> findNearbyInventories(World world, int bx, int by, int bz) {
        List<TileEntityChest> chests = new ArrayList<>();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dy = -2; dy <= 4; dy++) {
                for (int dz = -4; dz <= 4; dz++) {
                    int x = bx + dx, y = by + dy, z = bz + dz;
                    if (world.getBlockId(x, y, z) == Block.chest.blockID) {
                        TileEntity te = world.getBlockTileEntity(x, y, z);
                        if (te instanceof TileEntityChest) {
                            TileEntityChest c = (TileEntityChest) te;
                            if (!chests.contains(c)) {
                                chests.add(c);
                            }
                        }
                    }
                }
            }
        }
        List<IInventory> out = new ArrayList<>();
        Set<TileEntityChest> used = new HashSet<>();
        for (TileEntityChest c : chests) {
            if (used.contains(c)) {
                continue;
            }
            // 相邻双箱合并为大箱子，两半都标记已用，避免后面被当成独立箱子再算一遍
            TileEntityChest neighbor = findAdjacentChestIn(chests, c);
            if (neighbor != null && !used.contains(neighbor)) {
                out.add(new InventoryLargeChest("simChest", c, neighbor));
                used.add(c);
                used.add(neighbor);
            } else {
                out.add(c);
                used.add(c);
            }
        }
        return out;
    }

    /** 在已收集的箱子列表里查找与 c 水平相邻（同 y、曼哈顿距离 1）的另一个木箱。 */
    private static TileEntityChest findAdjacentChestIn(List<TileEntityChest> chests, TileEntityChest c) {
        for (TileEntityChest o : chests) {
            if (o == c) {
                continue;
            }
            if (o.yCoord == c.yCoord
                    && Math.abs(o.xCoord - c.xCoord) + Math.abs(o.zCoord - c.zCoord) == 1) {
                return o;
            }
        }
        return null;
    }

    /** 统计库存里某种物品（按 id + meta）的堆叠总数（跨大箱子两半）。 */
    private static int countInInventory(IInventory inv, int itemId, int meta) {
        int n = 0;
        for (int i = 0; i < inv.getSizeInventory(); i++) {
            ItemStack s = inv.getStackInSlot(i);
            if (s != null && s.itemID == itemId && s.getItemDamage() == meta) {
                n += s.stackSize;
            }
        }
        return n;
    }

    /**
     * 从一组库存里扣除材料（尽量扣，返回实际扣除数量，不校验是否备齐）。
     *
     * <p>聚合所有附近箱子后，只要任意一个箱子有对应材料就会被取走——这是「补料后所有建筑都能
     * 续建」的关键（旧实现只从最近一个箱子取，其它箱子的料等于看不见）。</p>
     */
    static int consumeFromInventory(List<IInventory> invs, int itemId, int meta, int need) {
        int remaining = need;
        for (IInventory inv : invs) {
            for (int i = 0; i < inv.getSizeInventory() && remaining > 0; i++) {
                ItemStack s = inv.getStackInSlot(i);
                if (s != null && s.itemID == itemId && s.getItemDamage() == meta) {
                    int take = Math.min(remaining, s.stackSize);
                    inv.decrStackSize(i, take);
                    remaining -= take;
                }
            }
            if (remaining <= 0) {
                break;
            }
        }
        return need - remaining;
    }

    /** 物品的中文显示名（用于"缺料"提示）。 */
    static String itemName(int itemId, int meta) {
        return new ItemStack(itemId, 1, meta).getDisplayName();
    }

    // ================================================================ 材料需求 / 缺口（2026-11-07 新增）

    /**
     * 一份"所需材料"的快照（公开给界面与缺料提示用）。
     *
     * <p>为什么要有它：玩家反馈「缺料只报一次，只能靠猜要补什么」。
     * 要给出"还缺什么、缺多少"就必须能<b>按剩余格子统计需求</b>并<b>与附近箱子现有存量相减</b>，
     * 这套计算既要在建造任务里用（{@link com.trhsy.sim.building.BuildJob}），
     * 也要在客户端确认页里用（材料清单），所以提炼成公开数据结构。</p>
     */
    public static final class Need {
        public final int itemId;
        public final int meta;
        public final int count;
        public final String name;

        Need(int itemId, int meta, int count, String name) {
            this.itemId = itemId;
            this.meta = meta;
            this.count = count;
            this.name = name;
        }

        /** 变体名（木板/原木/羊毛这类同 id 多 meta 的方块，允许任意变体顶替）。 */
        public String variantHint() {
            return allowsAnyVariant(this.itemId) ? "§8(任意变体均可)" : "";
        }
    }

    private static long needKey(int itemId, int meta) {
        return ((long) itemId << 32) | (meta & 0xFFFFFFFFL);
    }

    /**
     * 统计蓝图<b>从 {@code fromIndex} 起剩余需要</b>的供料建材（按 item+meta 聚合）。
     *
     * @param bp        蓝图
     * @param fromIndex 起始线性下标（{@link BuildJob#nextIndex}）；传 0 即整栋的材料清单
     * @return 按首次出现顺序排列的需求列表；不需要供料的方块（模组方块/控制箱/气体/空气）不计入
     */
    public static List<Need> remainingNeeds(Blueprint bp, int fromIndex) {
        List<Need> out = new ArrayList<>();
        if (bp == null || bp.cells == null) {
            return out;
        }
        Map<Long, int[]> raw = new LinkedHashMap<>();
        int from = Math.max(0, Math.min(fromIndex, bp.cells.length));
        int[] order = bp.placementOrder != null && bp.placementOrder.length == bp.cells.length
                ? bp.placementOrder : naturalOrder(bp);
        for (int i = from; i < order.length; i++) {
            Blueprint.Cell cell = bp.cells[order[i]];
            if (cell == null || cell.block == null || cell.block == SimBlocks.SPECIAL
                    || cell.block == SimBlocks.CONTROL_BOX) {
                continue;
            }
            if (!isRequiredBlock(cell)) {
                continue;
            }
            int itemId = itemIdForBlock(cell.block);
            long key = needKey(itemId, cell.meta);
            int[] c = raw.get(key);
            if (c == null) {
                c = new int[]{0};
                raw.put(key, c);
            }
            c[0]++;
        }
        for (Map.Entry<Long, int[]> e : raw.entrySet()) {
            int itemId = (int) (e.getKey() >> 32);
            int meta = (int) (long) e.getKey();
            out.add(new Need(itemId, meta, e.getValue()[0], itemName(itemId, meta)));
        }
        return out;
    }

    /** 附近箱子里某材料的<b>存量</b>（先按精确 meta，取不到再按同 itemId 任意变体累加）。 */
    public static int stockOf(List<IInventory> invs, Need need) {
        if (invs == null || invs.isEmpty() || need == null) {
            return 0;
        }
        int n = 0;
        for (IInventory inv : invs) {
            n += countInInventory(inv, need.itemId, need.meta);
        }
        if (n == 0 && allowsAnyVariant(need.itemId)) {
            for (IInventory inv : invs) {
                n += countInInventoryAnyMeta(inv, need.itemId);
            }
        }
        return n;
    }

    /**
     * 计算"真实缺口"＝剩余需求 − 附近箱子现有存量（只返回 &gt;0 的项）。
     *
     * <p>提示里因此能直接说"还缺 圆石×34"，玩家不必再猜；存量够的材料不会出现在列表里，
     * 免得玩家被"清单很长其实已够"误导。</p>
     */
    public static List<Need> shortfalls(Blueprint bp, int fromIndex, List<IInventory> invs) {
        List<Need> out = new ArrayList<>();
        for (Need need : remainingNeeds(bp, fromIndex)) {
            int gap = need.count - stockOf(invs, need);
            if (gap > 0) {
                out.add(new Need(need.itemId, need.meta, gap, need.name));
            }
        }
        return out;
    }

    /** 把缺口列表拼成一行聊天文本（超过 {@code maxShow} 项折叠为"等 N 种"）。 */
    public static String describeShortfalls(List<Need> gaps, int maxShow) {
        if (gaps == null || gaps.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        int shown = 0;
        for (Need n : gaps) {
            if (shown >= maxShow) {
                sb.append("§7 等 §c").append(gaps.size()).append("§7 种");
                break;
            }
            if (shown > 0) {
                sb.append("§f、");
            }
            sb.append("§c").append(n.name).append("§f×").append(n.count);
            if (allowsAnyVariant(n.itemId)) {
                sb.append("§8(*)");
            }
            shown++;
        }
        return sb.toString();
    }

    /** 同一 itemID 的多种变体是否可以互相顶替（木板 / 原木 / 羊毛）。 */
    static boolean allowsAnyVariant(int itemId) {
        return itemId == Block.planks.blockID
                || itemId == Block.wood.blockID
                || itemId == Block.cloth.blockID;
    }

    /** {@link #allowsAnyVariant} 的公开版本（客户端材料清单需要显示"任意变体"提示）。 */
    public static boolean allowsAnyVariantPublic(int itemId) {
        return allowsAnyVariant(itemId);
    }

    /** 统计库存里某 itemID 下<b>所有 meta</b> 的堆叠总数（变体容错兜底用）。 */
    private static int countInInventoryAnyMeta(IInventory inv, int itemId) {
        int n = 0;
        for (int i = 0; i < inv.getSizeInventory(); i++) {
            ItemStack s = inv.getStackInSlot(i);
            if (s != null && s.itemID == itemId) {
                n += s.stackSize;
            }
        }
        return n;
    }

    /**
     * 取料（带变体容错）：先按 item+meta 精确取；不够且该物品是多变体方块时，再按同 itemID 任意 meta 补齐。
     *
     * <p><b>为什么必须容错：</b>蓝图来自 1.12.2，木板/原木的 meta 与 MITE 1.6.4 并不一一对应。
     * 旧实现严格 `itemID + meta` 匹配，玩家放了一整箱"橡木木板"却因为蓝图要的是 meta=4 的变体
     * 而永远判为缺料——这正是"补了料还是不动"的另一半原因。</p>
     *
     * @return 实际取到的数量
     */
    static int consumeFor(List<IInventory> invs, int itemId, int meta, int need) {
        int got = consumeFromInventory(invs, itemId, meta, need);
        if (got < need && allowsAnyVariant(itemId)) {
            got += consumeFromInventoryAnyMeta(invs, itemId, need - got);
        }
        return got;
    }

    /** 从一组库存里扣掉某 itemID 的任意变体（尽可能扣）。 */
    private static int consumeFromInventoryAnyMeta(List<IInventory> invs, int itemId, int need) {
        int remaining = need;
        for (IInventory inv : invs) {
            for (int i = 0; i < inv.getSizeInventory() && remaining > 0; i++) {
                ItemStack s = inv.getStackInSlot(i);
                if (s != null && s.itemID == itemId) {
                    int take = Math.min(remaining, s.stackSize);
                    inv.decrStackSize(i, take);
                    remaining -= take;
                }
            }
            if (remaining <= 0) {
                break;
            }
        }
        return need - remaining;
    }
}
