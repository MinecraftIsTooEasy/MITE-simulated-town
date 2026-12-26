package com.trhsy.sim.data;

import com.trhsy.sim.SimData;
import com.trhsy.sim.SimMod;
import com.trhsy.sim.building.BuildingManager;
import com.trhsy.sim.building.BuildJobManager;
import com.trhsy.sim.building.SimBuilding;
import com.trhsy.sim.config.SimConfig;
import com.trhsy.sim.entity.EntityNpc;
import com.trhsy.sim.npc.NpcData;
import com.trhsy.sim.npc.NpcNames;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.minecraft.CompressedStreamTools;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;
import net.minecraft.World;

/**
 * 模拟城市 —— 世界数据容器（**NBT + 单文件**）。
 *
 * <p>取代原版的 `.sk2` 文本格式。原格式有三个结构性缺陷（源码实证）：
 * 键匹配用 {@code line.contains("id|")} 子串匹配会串扰、值被 {@code toLowerCase()} 抹掉大小写、
 * 且没有转义机制（名字含 {@code |} 或 {@code ;} 直接破坏文件）。改用 NBT 后这些一次性根除。
 *
 * <h3>文件布局</h3>
 * <pre>
 *   &lt;世界目录&gt;/sim/city.dat                    主存档（世界卸载/服务器停止时写）
 *   &lt;世界目录&gt;/sim/backup/city_yyyyMMdd_HHmmss.dat   定时备份（默认每 5 分钟，保留最近 5 份）
 * </pre>
 *
 * <h3>NBT 结构</h3>
 * <pre>
 *   root
 *   ├── dataVersion : int      预留迁移用
 *   ├── savedAt     : long
 *   └── state       : compound 运行状态（原 settings.sk2 的内容）
 *       ├── running   : byte
 *       ├── money     : float
 *       ├── gameDay   : int
 *       └── dayOfWeek : int
 *   （后续阶段会追加 npcs / buildings / farms / mines / couriers 等 NBTTagList）
 * </pre>
 *
 * <h3>为什么是单文件</h3>
 * 原版每实体一文件，且保存触发点分散在 11 处、每处都全量重写自己那份。
 * 单文件 + {@link #markDirty()} 后，所有调用点只需标脏，由统一时机落盘，
 * 避免"改一个市民名字就重写几百个文件"。
 */
public final class SimWorldData {

    /** 数据版本，用于将来的格式迁移。 */
    public static final int DATA_VERSION = 1;

    private static final String SIM_DIR_NAME = "sim";
    private static final String BACKUP_DIR_NAME = "backup";
    private static final String DATA_FILE_NAME = "city.dat";
    private static final String FILE_PREFIX = "city_";
    private static final String FILE_SUFFIX = ".dat";

    /** 备份保留份数。 */
    private static final int MAX_BACKUPS = 5;

    /**
     * 判定"实体远离玩家、客户端区块不加载因而不可见"的距离阈值（格）。
     *
     * <p>超过此距离的市民实体会被传送回玩家身边。取 64 依据：常见视距下限，
     * 超出即必然不在客户端已加载区块内（2026-10-06 实测踩坑：市民被生成在世界原点
     * {@code (0,64,0)}，玩家在 {@code (-222,1,290)}，相距 400+ 格 → 完全看不见）。</p>
     */
    private static final int STRAY_ENTITY_RANGE = 64;

    /** 是否有未落盘的改动。 */
    private static boolean dirty = false;

    /** 全部市民数据（key = UUID）。实体层是表现，这里才是权威数据。 */
    private static final Map<UUID, NpcData> NPCS = new LinkedHashMap<>();

    /**
     * 建筑盒已指派的建筑师 UUID（key = {@code "x,y,z"}，值 = UUID；空串 = 明确不指派）。
     * 对应原版 {@code GuiBlockConstructorBlock} 把已雇建筑师记在控制箱上
     * （主树无控制箱 TileEntity，改存 city.dat 的 {@code constructorArchitects} 段）。
     */
    private static final Map<String, String> CONSTRUCTOR_ARCHITECTS = new HashMap<>();

    private SimWorldData() {
    }

    /** 取某建筑盒上次指派的建筑师 UUID；从未指派返回 null。 */
    public static String getConstructorArchitect(int x, int y, int z) {
        return CONSTRUCTOR_ARCHITECTS.get(x + "," + y + "," + z);
    }

    /** 记录某建筑盒指派的建筑师 UUID（空串 = 不指派）。 */
    public static void setConstructorArchitect(int x, int y, int z, String uuid) {
        CONSTRUCTOR_ARCHITECTS.put(x + "," + y + "," + z, uuid == null ? "" : uuid);
        markDirty();
    }

    /** 建筑被拆除或建筑盒被挖掉时清掉指派记录。 */
    public static void removeConstructorArchitect(int x, int y, int z) {
        if (CONSTRUCTOR_ARCHITECTS.remove(x + "," + y + "," + z) != null) {
            markDirty();
        }
    }

    /** 供上层遍历/增删的市民数据表（可写）。 */
    public static Map<UUID, NpcData> npcs() {
        return NPCS;
    }

    /**
     * 可雇佣市民数——原版 {@code ModSimClientLoader.tempHireableNpcNames.size()}（HUD 的"人口"行，
     * 见 {@code proxy/ClientProxy.java:78-138} 与 {@code container.sim.trhsy3}）。
     *
     * <p>口径与 {@code S2COpenControllerGui.around()} 的 hireable 列表一致：存活、无业、有已加载实体；
     * 这里不按 48 格过滤（HUD 显示的是全城待雇人数，不是某个控制箱附近）。</p>
     */
    public static int hireableCount() {
        int n = 0;
        for (NpcData npc : NPCS.values()) {
            // 工作箱派遣的市民也已在岗，不算"待雇"（与雇佣界面口径一致）
            if (npc != null && !npc.isDead() && !npc.hasActiveWork() && npc.getEntity() != null) {
                n++;
            }
        }
        return n;
    }

    /**
     * 存活市民数——HUD 与 {@code /sim status} 的"市民总数"口径。
     *
     * <p>死亡市民在会话中由 {@code setDead()} 标记，但 {@link #purgeDeadNpcs()} 只在
     * 写盘前清理，两次落盘之间的 {@code npcs().size()} 会把已死亡的市民也算进去，
     * 导致 HUD 显示的市民数虚高（寿终/饿死后不减）。这里按存活口径统计，
     * 与 {@link #hireableCount()} 的"排除死者"保持一致。</p>
     */
    public static int liveCitizenCount() {
        int n = 0;
        for (NpcData npc : NPCS.values()) {
            if (npc != null && !npc.isDead()) {
                n++;
            }
        }
        return n;
    }

    // ------------------------------------------------------------ 路径

    /**
     * 取世界目录。
     *
     * <p>MITE 没有公开世界目录的 API（{@code SaveHandler.getWorldDirectory()} 是 protected，
     * {@code ISaveHandler} 只暴露目录名）。这里用 {@code getMapFileFromName} 反推：
     * 它返回 {@code <世界目录>/data/<name>.dat}，取两次父目录即得世界目录。
     */
    public static File getWorldDir(World world) {
        File probe = world.getSaveHandler().getMapFileFromName("sim_probe");
        return probe.getParentFile().getParentFile();
    }

    /** {@code <世界目录>/sim}，不存在则创建。 */
    public static File getSimDir(World world) {
        return ensureDir(new File(getWorldDir(world), SIM_DIR_NAME));
    }

    /** {@code <世界目录>/sim/backup}，不存在则创建。 */
    public static File getBackupDir(World world) {
        return ensureDir(new File(getSimDir(world), BACKUP_DIR_NAME));
    }

    /** 主存档文件。 */
    public static File getDataFile(World world) {
        return new File(getSimDir(world), DATA_FILE_NAME);
    }

    private static File ensureDir(File dir) {
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    // ------------------------------------------------------------ 脏标记

    /** 标记有改动待落盘。所有 {@code saveXxx()} 调用点改为调它。 */
    public static void markDirty() {
        dirty = true;
    }

    public static boolean isDirty() {
        return dirty;
    }

    // ------------------------------------------------------------ 组包 / 解包

    /** 把当前运行状态收集成 NBT。 */
    public static NBTTagCompound writeToNbt() {
        // 写盘前清掉会话中死亡的市民：旧实现只在 readFromNbt 清，
        // 死亡数据会一直留在表里并随每次备份落盘，直到下次读档才消失。
        purgeDeadNpcs();
        NBTTagCompound root = new NBTTagCompound();
        root.setInteger("dataVersion", DATA_VERSION);
        root.setLong("savedAt", System.currentTimeMillis());

        NBTTagCompound state = new NBTTagCompound();
        state.setBoolean("running", SimData.running);
        state.setInteger("gamemode", SimData.gameMode); // E3：原版 ModSimLoader 存档键 gamemode
        state.setInteger("gameDay", SimData.gameDay);
        state.setInteger("dayOfWeek", SimData.dayOfWeek);
        root.setCompoundTag("state", state);

        // 经济：余额/累计收支。独立成段，便于老档缺键时按默认值兜底。
        root.setCompoundTag("econ", SimEconomy.toNbt());

        // 市民：每个市民一个 compound，放进 NBTTagList
        NBTTagList npcList = new NBTTagList();
        for (NpcData npc : NPCS.values()) {
            npc.syncFromEntity();
            npcList.appendTag(npc.toNbt());
        }
        root.setTag("npcs", npcList);

        // 建筑：每个建筑一个 compound，放进 NBTTagList（控制箱坐标是其身份锚点）
        NBTTagList buildingList = new NBTTagList();
        for (SimBuilding b : BuildingManager.all()) {
            buildingList.appendTag(b.toNbt());
        }
        root.setTag("buildings", buildingList);

        // 进行中的建筑任务（持久建造进程，重载后继续）
        NBTTagList jobList = new NBTTagList();
        BuildJobManager.writeToNbt(jobList);
        root.setTag("buildJobs", jobList);

        // 建筑盒已指派的建筑师（N3：跨会话保留选择）
        NBTTagCompound arch = new NBTTagCompound();
        for (Map.Entry<String, String> e : CONSTRUCTOR_ARCHITECTS.entrySet()) {
            arch.setString(e.getKey(), e.getValue());
        }
        root.setCompoundTag("constructorArchitects", arch);

        return root;
    }

    /**
     * 修复"无名市民"与"全体同一张皮"：给数据层里缺名字 / 缺皮肤的市民补生成。
     *
     * <p>⚠⚠ 2026-10-06：用户实测发现全部市民"无名"且都是同一张僵尸脸。根因两层：
     * <ol>
     *   <li><b>传输层</b>：MITE 的 {@code Packet24MobSpawn} 不携带 NBT，名字/皮肤只能走 DataWatcher
     *       ——已由 {@code EntityNpc} 的 DW 20/21/22 补上；</li>
     *   <li><b>数据层已损坏</b>：旧实现里 {@code NpcData.syncFromEntity()} 在每次存档时把
     *       <b>实体的空名无条件覆盖回数据层</b>（重载时实体还没绑上名字），
     *       于是写进 city.dat 的 forename/surname 全是空串（实测已确证），
     *       皮肤则根本没存在数据层。数据已经烂在文件里，光修代码不会自动恢复。</li>
     * </ol>
     * 所以必须在<b>读档时</b>补：空名 → 按性别重新生成姓名；无皮肤 → 按性别随机一套外观。
     * 只补缺失项，正常市民一个不动，因此重复读档不会每次换皮。</p>
     *
     * @return 修复条数（名字 / 皮肤分别计数）
     */
    private static int repairMissingIdentities(java.util.Collection<NpcData> npcs) {
        java.util.Random rnd = new java.util.Random();
        boolean english = com.trhsy.sim.config.SimConfig.englishNpcNames();
        int named = 0;
        int skinned = 0;
        for (NpcData d : npcs) {
            if (d == null) {
                continue;
            }
            String fn = d.getForename();
            String sn = d.getSurname();
            if ((fn == null || fn.isEmpty()) && (sn == null || sn.isEmpty())) {
                int g = d.getGender();
                d.setForename(com.trhsy.sim.npc.NpcNames.forename(g, english, rnd));
                d.setSurname(com.trhsy.sim.npc.NpcNames.surname(english, rnd));
                named++;
            }
            String sk = d.getSkin();
            if (sk == null || sk.isEmpty() || "default.png".equals(sk)) {
                d.setSkin(EntityNpc.generateSkinName(d.getGender(), rnd));
                skinned++;
            }
        }
        if (named > 0 || skinned > 0) {
            dirty = true;
            SimMod.LOGGER.info("[Sim] 市民身份修复：补名 {} 人、补外观 {} 人", named, skinned);
        }
        return named + skinned;
    }

    /** 用 NBT 覆盖当前运行状态。 */
    public static void readFromNbt(NBTTagCompound root) {
        int version = root.getInteger("dataVersion");
        if (version > DATA_VERSION) {
            SimMod.LOGGER.warn("[Sim] 存档数据版本 {} 高于本模组支持的 {}，可能出现字段缺失",
                    version, DATA_VERSION);
        }
        NBTTagCompound state = root.hasKey("state") ? root.getCompoundTag("state") : null;
        if (state == null) {
            // 连 state 段都没有（极老或损坏的存档）：运行状态按未启动、余额按默认值起，
            // **不能 return**——建筑师指派 / 建筑 / 市民 / 建筑任务等独立段落仍须照常恢复。
            SimData.running = false;
            SimData.gameMode = SimData.MODE_NOT_STARTED;
            SimData.gameDay = 0;
            SimData.dayOfWeek = 0;
            SimMod.LOGGER.warn("[Sim] 存档缺少 state 段，运行状态按未启动、余额按默认值 {} 开始",
                    SimEconomy.DEFAULT_MONEY);
        } else {
            SimData.running = state.getBoolean("running");
            // E3：老档无 gamemode 键 → getInteger 返回 0（正常模式），正好兼容"曾以正常模式启动"的旧档；
            // 若老档 running=false 则保持未启动哨兵，避免显示成"正常模式运行中"。
            SimData.gameMode = SimData.running ? state.getInteger("gamemode") : SimData.MODE_NOT_STARTED;
            SimData.gameDay = state.getInteger("gameDay");
            SimData.dayOfWeek = state.getInteger("dayOfWeek");
        }

        // 经济：优先读 econ 段；老档可能把余额放在 state.money；都没有则用默认值（不会变 0）。
        SimEconomy.fromNbt(root.hasKey("econ") ? root.getCompoundTag("econ") : null, state);

        // 建筑盒已指派的建筑师（N3）
        CONSTRUCTOR_ARCHITECTS.clear();
        if (root.hasKey("constructorArchitects")) {
            NBTTagCompound arch = root.getCompoundTag("constructorArchitects");
            for (Object o : arch.getTags()) {
                if (o instanceof NBTTagString) {
                    NBTTagString s = (NBTTagString) o;
                    CONSTRUCTOR_ARCHITECTS.put(s.getName(), s.data);
                }
            }
        }

        // 建筑：先清空登记表，再按存档重建（切换世界/重载时避免残留）
        BuildingManager.clear();
        // 进行中的建筑任务：同样先清空再恢复
        BuildJobManager.clear();
        if (root.hasKey("buildings")) {
            NBTTagList bl = root.getTagList("buildings");
            int bad = 0;
            for (int i = 0; i < bl.tagCount(); i++) {
                // 单条坏档隔离：某栋建筑的 UUID/坐标字段损坏时 UUID.fromString 会抛异常，
                // 旧实现让整段读档中断，后面所有建筑 + 全部市民 + 建筑任务全部丢失。
                // 原版 SimmodeStart 对每类文件单独 try-catch；这里对每条记录隔离，跳过坏条目。
                try {
                    SimBuilding b = new SimBuilding();
                    b.readFromNbt((NBTTagCompound) bl.tagAt(i));
                    BuildingManager.register(b);
                } catch (Exception e) {
                    bad++;
                    SimMod.LOGGER.warn("[Sim] 跳过 1 栋损坏的建筑记录（第 {} 条）：{}", i, e.toString());
                }
            }
            if (bad > 0) {
                SimMod.LOGGER.warn("[Sim] 共跳过 {} 栋损坏建筑，其余存档正常载入", bad);
            }
        }

        // 市民（不在此处清 NpcRegistry：readFromNbt 在 tick 中调用，
        // 已反序列化的实体可能刚注册进表，清掉会漏登记；清表只放在 onServerStarted/resetAll）
        NPCS.clear();
        if (root.hasKey("npcs")) {
            NBTTagList npcList = root.getTagList("npcs");
            int bad = 0;
            for (int i = 0; i < npcList.tagCount(); i++) {
                // 同上：单个市民记录坏掉不能拖垮整座城市的存档。
                try {
                    NBTTagCompound npcTag = (NBTTagCompound) npcList.tagAt(i);
                    NpcData data = NpcData.fromNbt(npcTag);
                    NPCS.put(data.getId(), data);
                } catch (Exception e) {
                    bad++;
                    SimMod.LOGGER.warn("[Sim] 跳过 1 名损坏的市民记录（第 {} 条）：{}", i, e.toString());
                }
            }
            if (bad > 0) {
                SimMod.LOGGER.warn("[Sim] 共跳过 {} 名损坏市民，其余存档正常载入", bad);
            }
        }
        repairMissingIdentities(NPCS.values());
        SimMod.LOGGER.info("[Sim] 读入 {} 名市民，{} 栋建筑", NPCS.size(), BuildingManager.count());

        // 建筑任务：按存档恢复（蓝图已在载入前 ensureLoaded，这里可安全反查）
        if (root.hasKey("buildJobs")) {
            BuildJobManager.readFromNbt(root.getTagList("buildJobs"));
        }

        // 按市民归属重建建筑占用（NPC 侧权威）；并清理死亡市民数据
        BuildingManager.reconcileWithNpcs(NPCS);
        purgeDeadNpcs();
    }

    /**
     * 把世界里已经加载的市民实体绑回数据层（存档载入后调用）。
     *
     * <p><b>为什么需要这一步</b>：实体反序列化与城市数据载入是两条独立的时序，
     * 实体有可能<b>先</b>完成反序列化——那时 {@code EntityNpc.readFromNBT} 回查 {@link #npcs()}
     * 会落空，于是它一直挂着一个"不在存档表里"的临时 {@link NpcData}。
     * 后果是建筑居民列表 / 可雇佣列表按 id 回查全部查不到人，
     * 表现为"找不到居民""附近没有可雇佣市民""招募了却没生效"。
     * 这里在数据层就绪后，按实体记下的权威 id（{@code npcId}）一次性补绑。</p>
     */
    public static void bindLoadedNpcs(World world) {
        if (world == null) {
            return;
        }
        int bound = 0;
        for (Object o : world.loadedEntityList) {
            if (!(o instanceof EntityNpc npc)) {
                continue;
            }
            NpcData data = npc.getNpcId() == null ? null : NPCS.get(npc.getNpcId());
            if (data != null) {
                if (data.getEntity() != npc) {
                    bound++;
                }
                // 无条件回填身份（attachData 幂等）：重载后实体字段可能是构造默认值
                // （""/default.png），而数据层才是真相源。不回填就会出现"客户端无名 + 僵尸脸"。
                npc.attachData(data);
                // 旧存档/损坏存档回填外观：本移植此前从不分配皮肤，
                // 所有老市民的 sim$skin 都是 "default.png"（无效布局，视觉上是一团糊色）。
                // 只补 default 的，正常市民不动，因此重复载入不会让外观每存档一次就换一次。
                if ("default.png".equals(npc.getSkinName())) {
                    npc.assignRandomSkin();
                    dirty = true;
                }
            } else {
                // 存档表里没有这名市民（旧存档 / 数据缺失）：把实体自带的 NpcData 补进表，
                // 保证它至少能被建筑与界面检索到，而不是一个"查无此人"的幽灵。
                NpcData own = npc.getData();
                if (own != null && own.getId() != null && !own.isDead() && !NPCS.containsKey(own.getId())) {
                    NPCS.put(own.getId(), own);
                    bound++;
                }
            }
        }
        if (bound > 0) {
            dirty = true;
            SimMod.LOGGER.info("[Sim] 已把 {} 个市民实体绑回数据层", bound);
        }
    }

    /**
     * 老存档 / 异常同步留下的空姓名兜底：市民数据层的姓与名都为空时，
     * 按性别与当前姓名风格从 {@link NpcNames} 补名并回填实体及 DataWatcher，
     * 避免头顶与 GUI 显示「无名市民」。只在载入时补一次，不改动存档格式。
     *
     * @return 补名人数（&gt;0 时调用方需标脏以便写回 city.dat）
     */
    private static int ensureNpcNames() {
        int fixed = 0;
        Random rnd = new Random();
        boolean english = SimConfig.englishNpcNames();
        for (NpcData data : NPCS.values()) {
            if (data == null || data.isDead()) {
                continue;
            }
            String fore = data.getForename();
            String sur = data.getSurname();
            if ((fore != null && !fore.trim().isEmpty()) || (sur != null && !sur.trim().isEmpty())) {
                continue;
            }
            data.setForename(NpcNames.forename(data.getGender(), english, rnd));
            data.setSurname(NpcNames.surname(english, rnd));
            if (data.getEntity() != null) {
                data.getEntity().attachData(data);
            }
            fixed++;
        }
        if (fixed > 0) {
            SimMod.LOGGER.info("[Sim] 为 {} 名缺失姓名的市民补名", fixed);
        }
        return fixed;
    }

    /**
     * 重载后，为每个"数据层有、世界里却没有活体实体"的市民补生成一个实体（文档化设计的 rebuild 半边）。
     *
     * <p><b>为什么必须做这一步</b>：市民实体能否被持久化到 region 文件，取决于它生成时所在的区块
     * 是否曾被加载并保存。一旦实体因生成在边缘 / 所在区块未被保存而"丢了实体、只留数据"，
     * 重载后就只剩 {@code city.dat} 里的 {@code NpcData}（权威数据层），没有可被渲染、可被 AI 驱动、
     * 可被建筑/界面检索的实体——表现为"市民计数涨、世界却看不到人"。这里在数据层就绪后，
     * 按玩家附近的安全落点把缺失的实体补全：既保证本会话可见，也因落点在已加载区块、下次存档能正常持久化。</p>
     *
     * <p><b>不重复生成</b>：{@code NpcData.hasEntity()} 在 {@link #bindLoadedNpcs} 已把"世界里确有实体"的
     * 市民标记为有实体，这里只对仍缺实体的补生成，所以对"实体已正确持久化"的市民零影响、不会雪崩。</p>
     *
     * <p><b>额外回收"僵尸实体"</b>（2026-10-06 实测踩坑）：上一轮 rebuild 曾因落点退化到世界原点
     * {@code (0,64,0)}（当时玩家未登录），把 13 名市民生成到了千里之外。它们<b>确实有实体</b>，
     * 于是 {@code hasEntity()} 为 true、再跑 rebuild 会被跳过，玩家依旧看不到人。
     * 因此这里额外判定：实体已死亡、或离参考点超过 {@link #STRAY_ENTITY_RANGE} 格（区块不加载→不可见），
     * 一律传送到玩家身边的安全落点。</p>
     *
     * @param world 主世界
     * @param px/py/pz 落点中心（绕玩家展开；无玩家时传世界出生点附近）
     * @return 实际补生成的实体数
     */
    public static int rebuildMissingNpcs(World world, double px, double py, double pz) {
        if (world == null || world.isRemote) {
            return 0;
        }
        int spawned = 0;
        int recalled = 0;
        int idx = 0;
        // 复制一份再遍历：rebuild 不改 NPCS 结构，但 spawn 不修改 NPCS，这里保守用副本
        for (NpcData data : new ArrayList<>(NPCS.values())) {
            if (data.isDead()) {
                continue;
            }
            EntityNpc existing = data.getEntity();
            // 注意：MITE 里 Entity.isDead 是 public 字段（不是方法），见 Entity.java:123
            if (existing != null && !existing.isDead) {
                // 实体健在，但可能落在玩家看不见的远处（区块未加载）——传送回玩家身边。
                double dx = existing.posX - px;
                double dy = existing.posY - py;
                double dz = existing.posZ - pz;
                if (dx * dx + dy * dy + dz * dz <= STRAY_ENTITY_RANGE * STRAY_ENTITY_RANGE) {
                    continue;
                }
                double[] spot = findSafeSpawn(world, px, py, pz, idx++);
                existing.setPosition(spot[0], spot[1], spot[2]);
                existing.fallDistance = 0.0F;
                existing.prevPosX = spot[0];
                existing.prevPosY = spot[1];
                existing.prevPosZ = spot[2];
                // 客户端立刻可见：清掉旧维度/区块归属，强制 EntityTracker 重新下发 spawn 包
                existing.dimension = world.provider.dimensionId;
                recalled++;
                continue;
            }
            EntityNpc npc = new EntityNpc(world);
            // 绑定权威数据：npcId 用 data.getId()，绝不用实体 UUID 覆盖（身份铁律）
            // attachData 同时把数据层的名字/皮肤回填到实体并同步 DataWatcher
            npc.attachData(data);
            // 外观兜底：只有数据层也没有皮肤时才随机（时序须在 gender 已知之后）
            if (data.getSkin() == null || data.getSkin().isEmpty() || "default.png".equals(data.getSkin())) {
                npc.assignRandomSkin();
            }
            double[] spot = findSafeSpawn(world, px, py, pz, idx++);
            npc.setPosition(spot[0], spot[1], spot[2]);
            npc.fallDistance = 0.0F;
            world.spawnEntityInWorld(npc);
            spawned++;
        }
        if (spawned > 0) {
            dirty = true;
        }
        if (recalled > 0) {
            dirty = true;
        }
        if (spawned > 0 || recalled > 0) {
            SimMod.LOGGER.info(
                    "[Sim] 市民实体补全：新生 {} 个、召回 {} 个远离参考点的实体，落点围绕 ({},{},{})",
                    spawned, recalled, (int) px, (int) py, (int) pz);
        }
        return spawned + recalled;
    }

    /** 绕中心找安全落点；复用 /sim spawn 的算法，保证绝不悬空生成。 */
    public static double[] findSafeSpawn(World world, double px, double py, double pz, int index) {
        // 玩家站在世界顶部时 py 可达 256+，baseY+dy 会越界传给 isBlockNormalCube；
        // 先钳制到可站立区间，避免越界查询与悬空落点。
        int baseY = Math.min(254, Math.max(2, (int) Math.floor(py)));
        // ① 绕中心一圈找同高度附近的落脚点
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
        // ② 退化：候选列上向下/向上找最近地面
        double ox = px + 2.0D + (index % 5) * 1.2D;
        double oz = pz + (index / 5) * 1.2D;
        return new double[]{ox, findStandY(world, ox, oz, py), oz};
    }

    /** 在 (x,z) 找"离 startY 最近的实体方块表面"：先向下再向上交替探测；找不到退回世界地表。 */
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

    /** 该处是否"可站立"：脚下是实心方块、上方两格为空气（不卡方块、不悬空）。 */
    private static boolean isStandable(World world, int x, int y, int z) {
        return y >= 2 && world.isBlockNormalCube(x, y - 1, z)
                && world.isAirBlock(x, y, z)
                && world.isAirBlock(x, y + 1, z);
    }

    /**
     * 移除已死亡市民的存档数据（它们不再占用任何建筑，也不应无限增长）。
     *
     * <p>原来只在读档时调用一次：会话中市民死亡后数据仍留在 {@link #NPCS}，
     * 并被写进每次定时备份，直到下次读档才清。现在写盘前也调一次，
     * 保证运行中死亡的数据能及时从表和存档里消失。</p>
     */
    public static void purgeDeadNpcs() {
        int removed = 0;
        Iterator<Map.Entry<UUID, NpcData>> it = NPCS.entrySet().iterator();
        while (it.hasNext()) {
            NpcData npc = it.next().getValue();
            if (npc.isDead()) {
                it.remove();
                removed++;
            }
        }
        if (removed > 0) {
            dirty = true;
            SimMod.LOGGER.info("[Sim] 清理 {} 名已死亡市民数据", removed);
        }
    }

    // ------------------------------------------------------------ 读写

    /**
     * 全新世界（没有 city.dat）的初始状态。
     *
     * <p>此前 {@link #load(World)} 在文件不存在时直接返回 false，什么也不清。
     * 单机"退出世界→开新世界"或专用服换存档目录时，上一世界的
     * {@code running/gameMode/gameDay/余额/市民/建筑/施工队列} 会原样带进新世界，
     * 表现为"新档一进去城市已经开着、还顶着上一个人的钱和市民"。
     * 这些静态态必须随"确实没有存档"这件事一并归零。</p>
     *
     * <p>⚠ 只在<b>文件确实不存在</b>时调用；存档存在但读取失败时保留原状，
     * 避免一次 IO 异常把玩家数据抹掉。</p>
     */
    public static void resetAll() {
        NPCS.clear();
        CONSTRUCTOR_ARCHITECTS.clear();
        BuildingManager.clear();
        BuildJobManager.clear();
        SimEconomy.reset();
        SimData.reset();
        // ATM 商品池是服务端静态列表，切档/换世界后一并清空，避免沿用上一世界的上架快照。
        com.trhsy.sim.bank.SimBank.reset();
        // 建材基准价同样是静态运行时状态（原版不随存档），切档恢复初始价格。
        com.trhsy.sim.util.PricesForBlocks.reset();
        com.trhsy.sim.npc.SimShop.reset();
        com.trhsy.sim.npc.SimJobRunner.reset();
        com.trhsy.sim.building.SimTerrainFormer.reset();
        // 与 SimSaveScheduler.reset() 的完整静态态清单对齐（切新档时同样要清）
        com.trhsy.sim.npc.SimHousing.reset();
        com.trhsy.sim.npc.SimPopulationGrowth.reset();
        com.trhsy.sim.npc.SimLivestock.reset();
        com.trhsy.sim.npc.SimCommodityStall.reset();
        com.trhsy.sim.util.SimWeatherControl.reset();
        // 实体注册表 clear() 定义后从未被调用：切档/换世界后旧世界的 EntityNpc 强引用
        // 会永久留在 NpcRegistry.BY_UUID（静态表），既泄漏内存，又让 size()/统计虚高。
        // 新世界本不该有任何市民实体注册，这里一并清掉，与 NPCS.clear() 对齐。
        com.trhsy.sim.entity.NpcRegistry.clear();
        dirty = false;
        SimMod.LOGGER.info("[Sim] 未发现城市存档，已重置为全新城市状态");
    }

    /**
     * 从主存档加载。
     *
     * @return 是否成功读到数据（文件不存在时返回 false，此时保持默认值）
     */
    public static boolean load(World world) {
        File file = getDataFile(world);
        if (!file.exists()) {
            SimMod.LOGGER.info("[Sim] 未发现 {},将按新城市初始化", file.getName());
            return false;
        }
        try (FileInputStream in = new FileInputStream(file)) {
            NBTTagCompound root = CompressedStreamTools.readCompressed(in);
            readFromNbt(root);
            dirty = false;
            // 数据层就绪后，把世界里已经存在的市民实体补绑回存档数据
            bindLoadedNpcs(world);
            // bindLoadedNpcs 的皮肤/绑回回填会置 dirty，必须在补名之前不清空它
            if (ensureNpcNames() > 0) {
                dirty = true;
            }
            SimMod.LOGGER.info("[Sim] 已加载城市数据: {}", file.getAbsolutePath());
            return true;
        } catch (Exception e) {
            SimMod.LOGGER.error("[Sim] 读取城市数据失败: {}", e.toString());
            return false;
        }
    }

    /** 写入主存档（世界卸载 / 服务器停止时调用）。 */
    public static void save(World world) {
        writeTo(world, getDataFile(world), "主存档");
        dirty = false;
        pruneBackups(world);
    }

    /**
     * 写入一份带时间戳的备份（定时保存调用）。
     *
     * <p>用户要求：数据存到 sim 的备份文件夹里，便于回溯。
     */
    public static void saveBackup(World world) {
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
        File file = new File(getBackupDir(world), FILE_PREFIX + stamp + FILE_SUFFIX);
        writeTo(world, file, "定时备份");
        dirty = false;
        pruneBackups(world);
    }

    private static void writeTo(World world, File file, String label) {
        try (FileOutputStream out = new FileOutputStream(file)) {
            CompressedStreamTools.writeCompressed(writeToNbt(), out);
            SimMod.LOGGER.info("[Sim] 已写入{}: {}", label, file.getAbsolutePath());
        } catch (Exception e) {
            SimMod.LOGGER.error("[Sim] 写入{}失败: {}", label, e.toString());
        }
    }

    /** 只保留最近 {@link #MAX_BACKUPS} 份备份。 */
    private static void pruneBackups(World world) {
        File dir = getBackupDir(world);
        File[] files = dir.listFiles((d, name) -> name.startsWith(FILE_PREFIX) && name.endsWith(FILE_SUFFIX));
        if (files == null || files.length <= MAX_BACKUPS) {
            return;
        }
        Arrays.sort(files, Comparator.comparingLong(File::lastModified));
        for (int i = 0; i < files.length - MAX_BACKUPS; i++) {
            if (files[i].delete()) {
                SimMod.LOGGER.info("[Sim] 清理旧备份: {}", files[i].getName());
            }
        }
    }
}
