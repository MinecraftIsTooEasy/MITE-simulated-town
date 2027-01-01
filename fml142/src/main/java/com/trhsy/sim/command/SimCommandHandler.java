package com.trhsy.sim.command;

import com.trhsy.sim.data.SimEconomy;
import com.trhsy.sim.SimData;
import com.trhsy.sim.SimMod;
import com.trhsy.sim.building.Blueprint;
import com.trhsy.sim.building.BlueprintRegistry;
import com.trhsy.sim.building.BuildJobManager;
import com.trhsy.sim.building.BuildingManager;
import com.trhsy.sim.config.SimConfig;
import com.trhsy.sim.data.SimWorldData;
import com.trhsy.sim.entity.EntityNpc;
import com.trhsy.sim.entity.NpcRegistry;
import com.trhsy.sim.npc.NpcData;
import com.trhsy.sim.npc.NpcNames;
import com.trhsy.sim.registry.SimBlocks;
import java.util.Random;
import net.minecraft.EntityPlayer;
import net.minecraft.World;
import net.xiaoyu233.fml.reload.event.HandleChatCommandEvent;

/**
 * 模拟城市聊天命令（{@code /sim ...}）。
 *
 * <p>原版把命令处理放在 {@code HandleChatCommandEvent} 里。本类做同样的事，
 * 并提供最小闭环所需的自检入口——**没有这些命令，存档链路就只能靠反复重启游戏来验证**。
 *
 * <h3>命令表</h3>
 * <pre>
 *   /sim status              查看城市状态（是否运行 / 金钱 / 天数）
 *   /sim start               开启城市玩法（等价于使用启动卷轴）
 *   /sim stop                关闭城市玩法
 *   /sim money &lt;金额&gt;      增加金钱（可为负）
 *   /sim setmoney &lt;金额&gt;    直接设置金钱
 *   /sim save                立即写一份备份
 * </pre>
 */
public final class SimCommandHandler {

    private static final String PREFIX = "sim";

    /** 随机取名用。名字表见 {@link NpcNames}（照抄原版 sim 1.12.2 的 lang，中/英双表）。 */
    private static final Random RANDOM = new Random();

    private SimCommandHandler() {
    }

    /** 处理一条聊天命令。返回是否已消费该命令。 */
    public static boolean handle(HandleChatCommandEvent event) {
        String raw = event.getCommand();
        if (raw == null) {
            return false;
        }
        String cmd = raw.trim();
        if (!cmd.equalsIgnoreCase(PREFIX) && !cmd.toLowerCase().startsWith(PREFIX + " ")) {
            return false;
        }

        // 原版 sim 对 /sim 指令没有 dev 限制；启动卷轴右键也会提示玩家用 /sim status 查状态。
        // 此前新增的 DevModDetector 门控会拦截全部子命令，导致非 dev 客户端玩家误以为
        // 「卷轴要 dev 才能用」（2026-11-06 玩家反馈）。此处恢复为所有客户端可用。
        // DevModDetector 类保留但不再调用，需要恢复门控时只需还原这段判断。

        EntityPlayer player = event.getPlayer();
        if (player == null) {
            return false;
        }

        String[] parts = cmd.split("\\s+");
        String sub = parts.length > 1 ? parts[1].toLowerCase() : "status";

        switch (sub) {
            case "status":
                showStatus(player);
                break;
            case "start":
                startCity(player);
                break;
            case "stop":
                SimData.running = false;
                SimWorldData.markDirty();
                player.addChatMessage("§e[模拟城市] §f城市玩法已关闭");
                break;
            case "money":
                changeMoney(player, parts);
                break;
            case "setmoney":
                setMoney(player, parts);
                break;
            case "save":
                doSave(player, event.getWorld());
                break;
            case "spawn":
                spawnNpc(player, event.getWorld(), parts);
                break;
            case "buildings":
                listBuildings(player);
                break;
            case "homes":
                showHomes(player);
                break;
            case "jobs":
                listJobs(player);
                break;
            case "shops":
                listShops(player);
                break;
            case "clean":
                cleanStrayBlocks(player, parts);
                break;
            case "npcs":
                // 以权威数据表为准（NpcRegistry 只在实体分到 UUID 后才登记，构造期记不到）
                player.addChatMessage("§6[模拟城市] §f当前市民数：" + SimWorldData.npcs().size()
                        + " §7（已登记实体 " + NpcRegistry.size() + " 个）");
                // 与头顶六行同源的显示数据，便于核对状态/职业是否推进
                int shown = 0;
                for (com.trhsy.sim.npc.NpcData n : SimWorldData.npcs().values()) {
                    if (n.isDead() || shown >= 10) {
                        continue;
                    }
                    player.addChatMessage(String.format("§f%s §7· %s · %s · %s · %d岁",
                            n.getFullName(), n.getStatusText(), n.getJobTitle(),
                            n.getHungerText(), n.getAge()));
                    shown++;
                }
                if (SimWorldData.npcs().size() > shown) {
                    player.addChatMessage("§8（仅列出前 10 名）");
                }
                break;
            case "config":
                showConfigHelp(player);
                break;
            default:
                player.addChatMessage("§c[模拟城市] §f未知子命令：" + sub);
                showHelp(player);
                return true;
        }
        return true;
    }

    private static void showStatus(EntityPlayer player) {
        player.addChatMessage("§6===== 模拟城市 =====");
        player.addChatMessage("§f运行状态：" + (SimData.running ? "§a已开启" : "§c未开启"));
        player.addChatMessage("§f金钱：" + SimData.formatMoney(SimEconomy.money())
                + " §7（收入 " + SimData.formatMoney(SimEconomy.totalIncome())
                + " / 支出 " + SimData.formatMoney(SimEconomy.totalExpense()) + "）");
        player.addChatMessage("§f天数：第 §f" + SimData.gameDay + " §f天（星期 " + SimData.dayOfWeek + "）");
        player.addChatMessage("§7/sim start | /sim money <金额> | /sim save");
    }

    /**
     * 列出配置项的<b>中文说明与当前生效值</b>。
     *
     * <p>为什么要有这个命令（2026-10-06）：配置界面走 ManyLib，而 ManyLib 是<b>可选</b>客户端依赖
     * ——没装、或界面显示英文时，玩家就完全看不懂配置是干什么的。这个命令不依赖任何 GUI，
     * 直接把中文说明和当前值打在聊天栏，保证任何情况下都有中文可读。</p>
     *
     * <p>取值走 {@link SimConfig}，与 ManyLib 菜单是同一套来源（{@code SimConfigs.register} 里
     * 用 lambda 绑的），所以这里显示的就是真正生效的值。</p>
     */
    private static void showConfigHelp(EntityPlayer player) {
        player.addChatMessage("§6===== 模拟城市 · 配置说明 =====");
        player.addChatMessage("§f市民姓名风格：§e" + nameStyleText(SimConfig.npcNameStyle())
                + " §7（决定市民叫什么、用哪国语言表）");
        player.addChatMessage("§f建筑蓝图语言：§e" + blueprintLangText(SimConfig.language())
                + " §7（预留项，改了暂无效果）");
        player.addChatMessage("§f定时备份间隔：§e" + SimConfig.autoSaveInterval()
                + " 秒 §7（城市数据自动备份，只留最近 5 份）");
        player.addChatMessage("§f寻路最大尝试：§e" + SimConfig.maxPathAttempts()
                + " 次 §7（预留项，改了暂无效果）");
        player.addChatMessage("§7要改这些值：ManyLib 选项菜单，或直接编辑 config/sim.json");
    }

    private static String nameStyleText(String v) {
        if ("en".equals(v) || "en_us".equals(v) || "english".equals(v)) {
            return "强制英文名";
        }
        if ("zh".equals(v) || "zh_cn".equals(v) || "chinese".equals(v)) {
            return "强制中文名";
        }
        return "跟随游戏语言";
    }

    private static String blueprintLangText(String v) {
        return "en_us".equals(v) ? "英文" : "简体中文";
    }

    private static void showHelp(EntityPlayer player) {
        player.addChatMessage("§7/sim status  查看状态");
        player.addChatMessage("§7/sim start   开启城市玩法");
        player.addChatMessage("§7/sim stop    关闭城市玩法");
        player.addChatMessage("§7/sim money <金额>    增减金钱");
        player.addChatMessage("§7/sim setmoney <金额> 设置金钱");
        player.addChatMessage("§7/sim spawn [数量]    生成市民");
        player.addChatMessage("§7/sim buildings  列出全部建筑");
        player.addChatMessage("§7/sim homes    查看住宅入住情况（诊断「市民不入住」）");
        player.addChatMessage("§7/sim shops     列出商店与工厂业态");
        player.addChatMessage("§7/sim config    查看配置说明（中文）");
        player.addChatMessage("§7/sim jobs       查看进行中的建造任务");
        player.addChatMessage("§7/sim clean [半径] 清理残留的不可见/无碰撞气体方块（默认16，最大32）");
        player.addChatMessage("§7/sim save    立即保存");
    }

    private static void startCity(EntityPlayer player) {
        if (SimData.running) {
            player.addChatMessage("§e[模拟城市] §f城市玩法已经在运行中");
            return;
        }
        SimData.running = true;
        SimWorldData.markDirty();
        player.addChatMessage("§a[模拟城市] §f城市玩法已开启");
    }

    private static void changeMoney(EntityPlayer player, String[] parts) {
        Float amount = parseFloatArg(player, parts, "money");
        if (amount == null) {
            return;
        }
        SimEconomy.add(amount, "命令 /sim money");
        SimWorldData.markDirty();
        player.addChatMessage("§a[模拟城市] §f金钱 " + (amount >= 0 ? "+" : "") + SimData.formatMoney(amount)
                + " §7→ §f" + SimData.formatMoney(SimEconomy.money()));
    }

    private static void setMoney(EntityPlayer player, String[] parts) {
        Float amount = parseFloatArg(player, parts, "setmoney");
        if (amount == null) {
            return;
        }
        SimEconomy.set(amount, "命令 /sim setmoney");
        SimWorldData.markDirty();
        player.addChatMessage("§a[模拟城市] §f金钱已设为 " + SimData.formatMoney(SimEconomy.money()));
    }

    private static void doSave(EntityPlayer player, World world) {
        if (world == null) {
            player.addChatMessage("§c[模拟城市] §f世界未就绪，无法保存");
            return;
        }
        SimWorldData.saveBackup(world);
        player.addChatMessage("§a[模拟城市] §f已保存城市数据");
    }

    private static void spawnNpc(EntityPlayer player, World world, String[] parts) {
        if (world == null) {
            player.addChatMessage("§c[模拟城市] §f世界未就绪，无法生成市民");
            return;
        }
        if (world.isRemote) {
            return;
        }
        // 可选数量参数：/sim spawn [n]，默认 1，上限 30
        int count = 1;
        if (parts.length >= 3) {
            try {
                count = Math.max(1, Math.min(30, Integer.parseInt(parts[2])));
            } catch (NumberFormatException e) {
                count = 1;
            }
        }
        int spawned = 0;
        for (int i = 0; i < count; i++) {
            EntityNpc npc = new EntityNpc(world);
            // 落点 = 玩家周围"最近的实体方块"上（优先同高度的一圈，其次向下找地面）。
            // 绝不能直接用 player.posY：玩家站在山脊/屋顶时相邻格子下方可能是几十格空档，
            // 市民一生成就悬空坠落（实测一次 /sim spawn 10 有 7 人当场坠亡）。
            double[] spot = findSpawnSpot(world, player.posX, player.posY, player.posZ, i);
            npc.setPosition(spot[0], spot[1], spot[2]);
            npc.fallDistance = 0.0F;
            // 姓名：按性别从原版中/英名字表取（风格由 SimConfig.npcNameStyle 决定：
            // auto 跟随游戏语言 / zh / en）。原版同样是"按性别取自 lang 里的名字表"。
            boolean englishNames = SimConfig.englishNpcNames();
            int gender = RANDOM.nextInt(2);          // 0=男 1=女
            // 性别必须先落到数据层：assignRandomSkin() 读的是 data.getGender()，
            // 顺序反了会把女性市民分配成男性外观（EntityNpc 内的时序铁律）。
            NpcData data = npc.getData();
            if (data != null) {
                data.setGender(gender);
            }
            npc.setName(NpcNames.forename(gender, englishNames, RANDOM),
                    NpcNames.surname(englishNames, RANDOM));
            // ⚠ 皮肤必须在 spawnEntityInWorld **之前**分配：MITE 的 Packet24MobSpawn
            // 携带的是 DataWatcher 快照，晚于生成赋值就得靠增量包补发（虽也能到，
            // 但首帧会闪一下默认皮）。名字/同理。
            npc.assignRandomSkin();
            world.spawnEntityInWorld(npc);

            // 登记到世界数据（存档的权威层）
            if (data != null) {
                data.setForename(npc.getForename());
                data.setSurname(npc.getSurname());
                data.setSkin(npc.getSkinName());
                SimWorldData.npcs().put(data.getId(), data);
                spawned++;
            }
        }
        if (spawned > 0) {
            SimWorldData.markDirty();
        }
        player.addChatMessage("§a[模拟城市] §f已生成 §e" + spawned + " §f名市民"
                + " §7（当前共 " + SimWorldData.npcs().size() + " 名）");
    }

    /**
     * 给第 {@code index} 名市民挑一个生成点：**玩家周围最近的实体方块表面**。
     *
     * <p>两级策略：</p>
     * <ol>
     *   <li>先绕玩家一圈（半径 2~6 格 × 8 个方向）找"与玩家同高度 ±2 内"的可站立格子
     *       —— 大多数情况会站在玩家旁边同层的实地上；</li>
     *   <li>都找不到才退化为"该列向下找最近的地面"（玩家在悬崖边/树冠上时）。</li>
     * </ol>
     *
     * @return {x, y, z}（x/z 取格子中心，y 为脚部高度）
     */
    private static double[] findSpawnSpot(World world, double px, double py, double pz, int index) {
        int baseY = (int) Math.floor(py);
        // ① 绕玩家一圈找同高度附近的落脚点
        for (int ring = 2; ring <= 6; ring++) {
            for (int a = 0; a < 8; a++) {
                double ang = (Math.PI * 2.0 / 8.0) * a + index * 0.7;
                int x = (int) Math.floor(px + Math.cos(ang) * ring);
                int z = (int) Math.floor(pz + Math.sin(ang) * ring);
                for (int dy = 2; dy >= -2; dy--) {
                    if (isStandable(world, x, baseY + dy, z)) {
                        return new double[]{x + 0.5D, baseY + dy, z + 0.5D};
                    }
                }
            }
        }
        // ② 退化：原候选列上向下找最近的实体方块
        double ox = px + 2.0D + (index % 5) * 1.2D;
        double oz = pz + (index / 5) * 1.2D;
        return new double[]{ox, findStandY(world, ox, oz, py), oz};
    }

    /**
     * 在 (x,z) 找"离 {@code startY} 最近的实体方块表面"：先向下再向上交替探测，
     * 判定条件为脚下（y-1）是实心方块、且 y 与 y+1 两格都是空气。
     *
     * <p>找不到（48 格内都没有落脚点）就退回该列的世界地表，总之<b>绝不让市民悬空生成</b>。</p>
     */
    private static double findStandY(World world, double x, double z, double startY) {
        int bx = (int) Math.floor(x);
        int bz = (int) Math.floor(z);
        int y0 = Math.min(254, Math.max(2, (int) Math.floor(startY)));
        for (int d = 0; d <= 48; d++) {
            int down = y0 - d;
            if (down >= 2 && isStandable(world, bx, down, bz)) {
                return down;
            }
            int up = y0 + d;
            if (d > 0 && up <= 254 && isStandable(world, bx, up, bz)) {
                return up;
            }
        }
        int surf = world.getTopSolidOrLiquidBlock(bx, bz) + 1;
        return Math.max(1, surf);
    }

    /** 该处是否"可站立"：脚下是实心方块，且上方两格为空气（不会卡在方块里、也不悬空）。 */
    private static boolean isStandable(World world, int x, int y, int z) {
        return y >= 2 && world.isBlockNormalCube(x, y - 1, z)
                && world.isAirBlock(x, y, z)
                && world.isAirBlock(x, y + 1, z);
    }

    /** 列出全部已落成建筑（调试 / 自检用）。 */
    private static void listBuildings(EntityPlayer player) {
        int total = BuildingManager.count();
        int res = BuildingManager.countType("residential");
        int work = BuildingManager.countType("work");
        player.addChatMessage("§6===== 城市建筑 =====");
        player.addChatMessage(String.format("§f住宅 §e%d §f· 工作 §e%d §f· 装饰/其他 §e%d §f· 共 §e%d §f栋",
                res, work, total - res - work, total));
        for (String line : BuildingManager.describeAll()) {
            player.addChatMessage(line);
        }
    }

    /**
     * 住宅入住诊断（2026-11-07 新增 `/sim homes`）。
     *
     * <p>玩家遇到「市民不进房子」时最需要的是<b>结论</b>而不是翻代码：
     * 没有住宅 / 住宅已住满 / 有空位但没人来，三种情况给出的建议完全不同。
     * 这里直接列出每栋住宅的占用，并附 {@code SimHousing.diagnose()} 的结论。</p>
     */
    private static void showHomes(EntityPlayer player) {
        player.addChatMessage("§6===== 住宅入住情况 =====");
        player.addChatMessage("§f" + com.trhsy.sim.npc.SimHousing.diagnose());
        boolean any = false;
        for (com.trhsy.sim.building.SimBuilding b : BuildingManager.all()) {
            if (!b.isResidential()) {
                continue;
            }
            any = true;
            player.addChatMessage(String.format("§e%s§f @(%d,%d,%d) §7居民 %d/%d",
                    b.blueprintName, b.controlX, b.controlY, b.controlZ,
                    b.residents.size(), b.maxResidents));
        }
        if (!any) {
            player.addChatMessage("§7（还没有住宅类建筑；住宅是 residential 分类下的蓝图）");
        }
    }

    /** 查看进行中的建造任务（持久建造进程）。 */
    private static void listJobs(EntityPlayer player) {
        int n = BuildJobManager.count();
        player.addChatMessage("§6===== 进行中的建造 =====");
        if (n == 0) {
            player.addChatMessage("§7（当前没有进行中的建造任务）");
            return;
        }
        for (com.trhsy.sim.building.BuildJob job : BuildJobManager.snapshot()) {
            Blueprint bp = BlueprintRegistry.byName(job.blueprintName);
            int total = (bp != null && bp.cells != null) ? bp.cells.length : 0;
            int pct = total > 0 ? (int) (100.0 * job.nextIndex / total) : 0;
            player.addChatMessage(String.format("§e%s§f @(%d,%d,%d) §7进度 %d%% §7建筑师 %s §7（%s）",
                    job.blueprintName, job.anchorX, job.anchorY, job.anchorZ, pct,
                    job.builderName == null || job.builderName.isEmpty() ? "无" : job.builderName,
                    job.reportedShortfall ? "缺料待补" : "建造中"));
        }
    }

    /**
     * 列出城市里已建成的商店与工厂，以及各自的业态映射。
     *
     * <p>用于核对"建筑盖了但没接上功能"的情况：没出现在列表里的建筑说明
     * 蓝图名不在业态表内（对照 {@code assets/sim/buildings/index.txt}）。</p>
     */
    private static void listShops(EntityPlayer player) {
        player.addChatMessage("§6===== 商店与工厂 =====");
        java.util.List<String> lines = com.trhsy.sim.npc.SimShop.describeAll();
        for (String line : lines) {
            player.addChatMessage("§e" + line);
        }
        player.addChatMessage("§7已登记业态共 " + com.trhsy.sim.npc.SimShopRegistry.count() + " 条");
    }

    /**
     * 清理残留的"不可见 / 无碰撞"气体方块（BlockSpecial）。
     *
     * <p>这些方块曾因旧版建造逻辑被误放到世界里：它们材质为空气、无碰撞箱，
     * 所以玩家既看不到、也点不到（无法破坏）。本命令在玩家周围半径内把它们扫成空气。
     * 半径默认 16、最大 32；扫描量随半径立方增长，故设上限避免卡顿。</p>
     */
    private static void cleanStrayBlocks(EntityPlayer player, String[] parts) {
        int r = 16;
        if (parts.length >= 3) {
            try {
                r = Math.min(32, Math.max(1, Integer.parseInt(parts[2])));
            } catch (NumberFormatException ignored) {
                r = 16;
            }
        }
        World world = player.worldObj;
        if (world == null) {
            player.addChatMessage("§c[模拟城市] §f世界未就绪。");
            return;
        }
        int cx = (int) player.posX, cy = (int) player.posY, cz = (int) player.posZ;
        int sid = SimBlocks.SPECIAL.blockID;
        int removed = 0;
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    int bx = cx + dx, by = cy + dy, bz = cz + dz;
                    if (world.getBlockId(bx, by, bz) == sid) {
                        world.setBlockToAir(bx, by, bz);
                        removed++;
                    }
                }
            }
        }
        if (removed > 0) {
            SimWorldData.markDirty();
        }
        player.addChatMessage("§a[模拟城市] §f已清理 §e" + removed + " §f个残留气体方块（半径 " + r + " 内）。");
    }

    /** 解析第 3 个参数为浮点数；失败时给玩家提示并返回 null。 */
    private static Float parseFloatArg(EntityPlayer player, String[] parts, String usage) {
        if (parts.length < 3) {
            player.addChatMessage("§c[模拟城市] §f用法：/sim " + usage + " <金额>");
            return null;
        }
        try {
            return Float.parseFloat(parts[2]);
        } catch (NumberFormatException e) {
            player.addChatMessage("§c[模拟城市] §f金额格式不正确：" + parts[2]);
            SimMod.LOGGER.warn("[Sim] 无法解析金额参数: {}", parts[2]);
            return null;
        }
    }
}
