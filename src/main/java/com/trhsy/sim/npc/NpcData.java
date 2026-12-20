package com.trhsy.sim.npc;

import com.trhsy.sim.entity.EntityNpc;
import com.trhsy.sim.tileentity.WorkBoxHelper;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.EntityItem;
import net.minecraft.IInventory;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.World;

/**
 * 市民数据（对应原版 {@code com.trhsy.sim.npcCode.NpcData}）。
 *
 * <p>原版把「实体」（表现层）与「数据」（权威层）分开：{@code NpcData} 持有 {@code entity} 引用，
 * 加载存档时先复用已有实体、找不到才重建（{@code NpcData.java:933-944}）。本类沿用该设计。
 *
 * <h3>时间节拍</h3>
 * 由 {@link EntityNpc#onUpdate()} 驱动，逐级降频——这是原版的状态机骨架：
 * <pre>
 *   onUpdate()   每 tick（20/秒）   —— 只做极轻量的检查
 *   onSecond()   每 20 tick        —— 需求衰减、简单行为
 *   onMinute()   每 1200 tick      —— 日程推进、状态转换、工作结算
 * </pre>
 * 分级的意义：几百个市民时，若全部逻辑都跑在 tick 上会拖垮服务器。
 *
 * <h3>NBT 键名约定</h3>
 * 一律不加前缀（本类只写进 {@code npcs} 列表的元素 compound 内，不会与原版键冲突）。
 */
public class NpcData {

    /** 每秒的 tick 数（1.6.4 固定 20）。 */
    private static final int TICKS_PER_SECOND = 20;
    /** 每分钟的 tick 数。 */
    private static final int TICKS_PER_MINUTE = TICKS_PER_SECOND * 60;

    // ------------------------------------------------------------ 标识与姓名

    private UUID id;
    private String forename = "";
    private String surname = "";
    /** 0=男 1=女（对应原版 gender 字段）。 */
    private int gender = 0;

    /**
     * 外观皮肤文件名（相对 {@code assets/sim/textures/skins/}，如 {@code male12.png}）。
     *
     * <p>⚠ 2026-10-06 新增：此前皮肤只存在实体 NBT（{@code sim$skin}）里，数据层没有，
     * 于是重载后实体丢皮肤 → 全体回落 {@code default.png}（那张图不是有效玩家皮肤布局，
     * 视觉上就是用户说的"僵尸脸"）。城市数据是权威层，皮肤必须跟名字一样存在这里，
     * 由 {@code EntityNpc.attachData} 回填到实体并经 DataWatcher 下发客户端。</p>
     */
    private String skin = "";

    // ------------------------------------------------------------ 状态

    private int age = 25;
    private double hunger = 100.0D;
    private boolean dead = false;

    // ------------------------------------------------------------ 建筑接入（NPC 机制核心）

    /** 居住建筑 id（住宅）。null 表示无家可归。 */
    private UUID homeBuildingId = null;
    /** 工作建筑 id（工厂 / 牧场 / 工坊）。null 表示无业。 */
    private UUID workBuildingId = null;
    /** 工作类型显示名（如"工坊""牧场"，仅受雇时有值）。 */
    private String workType = "";

    /**
     * 被工作箱（养殖 / 采矿 / 路径箱）派遣的工作坐标；三者均 -1 表示未被工作箱派遣。
     *
     * <p>工作箱是<b>独立于 {@link #workBuildingId}（控制箱建造物雇佣）</b>的另一种"工作"接入：
     * 由<b>玩家在界面里手动指派</b>一名市民去干活（候选列表按相关熟练度排序辅助玩家挑选），
     * 与"控制箱建造物招聘员工"是两套并行机制，{@code workBox} 优先于控制箱雇佣。</p>
     */
    private int workBoxX = -1;
    private int workBoxY = -1;
    private int workBoxZ = -1;
    /** 被派遣的工作箱类型：-1 无 / 0 养殖箱 / 1 采矿箱 / 2 路径箱。 */
    private int workBoxType = -1;

    /**
     * 建筑工地坐标（被建筑盒选为「建筑师」时由 {@code BuildJob} 派遣）。
     *
     * <p>与 {@link #workBoxX} 是两套独立派遣：工作箱是"长期职业"，工地是"一次性施工"。
     * 白天市民会走向工地并在工地待命（{@link NpcState#WORKING}），建筑落成/中止后由
     * {@code BuildJob} 调 {@link #clearBuildSite()} 解除，市民自然回到原有日程。</p>
     */
    private int buildSiteX = -1;
    private int buildSiteY = -1;
    private int buildSiteZ = -1;
    /** 当前日常状态。 */
    private NpcState state = NpcState.WANDER;
    /** 导航目标（建筑中心或游荡点）。 */
    private double goalX;
    private double goalY;
    private double goalZ;
    /** 距离上次重发路径的 tick（避免每秒都重算路径）。 */
    private int repathCooldown = 0;

    /**
     * 昼夜切换与"傍晚回家 / 次日回岗"的边沿触发（2026-12-18 补缺口 A）。
     *
     * <p>原版按 {@code worldTime % 24000 <= 11999} 判白天（{@code ModSimLoader.isDayTime:156-167}），
     * <b>不是</b> MITE 的 {@code World.isDaytime()}（那是 5000~19000，日出日落口径完全不同）。
     * 主树此前用 isDaytime() 导致"傍晚"判定错位 3~7 小时，是"不回家"的根因之一。</p>
     *
     * <p>这里的三个字段记录"上一秒的昼夜 / 上一个游戏日"，只在**边沿**触发一次传送：
     * 白天→夜晚 = 傍晚收工传送回住宅；夜晚→白天且跨日 = 次日清晨传送回工作建筑控制箱。</p>
     */
    private boolean wasSimDaytime = true;
    private int lastWorkDay = -1;
    /** 游荡计时（到点换一个随机落脚点）。 */
    private int wanderCooldown = 0;
    /** 移动速度。 */
    private static final double SPEED = 0.45D;
    /** 判定"到达"的距离阈值。 */
    private static final double ARRIVE = 1.6D;

    /**
     * 允许的最大落差。超过它即视为"悬崖"——市民会停下并重新找路（见 {@link #guardCliff()}）。
     */
    private static final int MAX_SAFE_DROP = 3;

    // ------------------------------------------------------------ 悬崖保护用的位置记忆

    /** 上一 tick 的位置，用于求实际移动方向（判断正前方是不是悬崖）。 */
    private double lastPosX;
    private double lastPosZ;
    private boolean hasLastPos = false;

    /** 技能熟练度（对应原版 skillBuilding / skillFarming / skillMining）。 */
    private float skillBuilding = 0.0F;
    private float skillFarming = 0.0F;
    private float skillMining = 0.0F;

    // ------------------------------------------------------------ 快递员（路径箱 T10 完整派送）

    /**
     * 快递员背包（原版 {@code folk.inventory}）：从路线点箱子搬进来的物品，运回路径箱后放掉。
     * <b>持久化到 NBT（键 {@code carried}）</b>——原版 {@code folk.inventory} 同样随市民存档；
     * 若不持久化，传送途中存档重载会导致背包物品凭空消失。市民离职/死亡时由 {@link #clearWorkBox()}
     * 掉落到世界，避免物品凭空消失。
     */
    private final List<ItemStack> carried = new ArrayList<>();
    /**
     * 巡逻步进（对应原版 {@code JobTaskCourier.step} 0→3）：
     * 0=前往取货点 → 1=取货（搬空路线点附近箱子） → 2=运回路径箱 → 3=放货并结算 → 回 0。
     */
    private int courierStep = 0;
    /** 当前巡逻的路线点下标（在本箱路线点列表内循环）。 */
    private int courierTargetIndex = 0;

    /**
     * 连续买不到东西的拍数（对应原版 {@code JobTaskShopkeep.nhasFed} 的防卡死作用）。
     * 超过约 10 秒（200 拍）就放弃这次购买，回去干活，等下一个饥饿周期再来。
     */
    private int eatingFailTicks = 0;

    // ------------------------------------------------------------ 运行时

    /** 关联实体。加载时可能暂时为 null（实体尚未恢复）。 */
    private EntityNpc entity;

    /** 累积工资（城市金库按工作周期发放，市民离场/死亡不结算给玩家，仅作统计）。 */
    private float money = 0.0F;

    /** 节拍计数。 */
    private int tickCounter = 0;

    public NpcData(UUID id) {
        this.id = id == null ? UUID.randomUUID() : id;
    }

    // ------------------------------------------------------------ 节拍

    /** 每 tick 调用。返回本 tick 内触发了哪些下级节拍（便于实体层记录）。 */
    public void onUpdate() {
        if (this.dead) {
            return;
        }
        // 悬崖保护必须每 tick 跑（每秒跑一次太粗：0.45 的速度 1 秒能走 9 格，早掉下去了）
        guardCliff();
        this.tickCounter++;
        if (this.tickCounter % TICKS_PER_SECOND == 0) {
            onSecond();
            // 头顶显示数据每秒刷新一次（原版 PacketReturnHireableFolks 的 1000ms 全量广播，
            // 这里走 DataWatcher 的按需增量；见 SimNpcText 类注释）
            this.refreshDisplay();
        }
        if (this.tickCounter % TICKS_PER_MINUTE == 0) {
            onMinute();
        }
    }

    /** 失业市民本分钟的休闲状态文本（对应原版 {@code pickRandomTask()} 的三类闲逛）。 */
    private String leisureStatus = "";

    /** 当前休闲行程的真实目标（null = 无）；状态文本与实际导航一致，不再"显示购物却站着不动"。 */
    private double leisureGoalX;
    private double leisureGoalY;
    private double leisureGoalZ;
    private boolean hasLeisureGoal = false;

    // ------------------------------------------------------------ 头顶显示数据（原版 NpcIdentity）
    //
    // 原版 NpcData.getClientIdentity() (:1245-1271) 把 11 个字段打包给客户端，
    // RenderEntityFolk.doRenderFolk (:86-128) 取其中 6 行画在头顶。这里按同样的
    // 语义提供 getter，由 EntityNpc.syncDisplayFrom() 每秒写进 DataWatcher。

    /** 状态行：闲逛 / 去工作 / 工作中 / 回家 / 睡觉 / 在商店购物 …（原版 {@code setStatus} 写入的文本）。 */
    public String getStatusText() {
        if (this.state == NpcState.WANDER && !this.leisureStatus.isEmpty()) {
            return this.leisureStatus;
        }
        return this.state == null ? NpcState.WANDER.label : this.state.label;
    }

    /** 职业行：原版 {@code getJobTitle()} —— 有职业返回职业名，无业返回「失业的」。 */
    public String getJobTitle() {
        if (this.hasBuildSite()) {
            return SimNpcText.JOB_BUILDER;
        }
        if (this.workBoxX >= 0 && this.workBoxType >= 0) {
            return SimNpcText.workBoxJob(this.workBoxType);
        }
        if (this.workBuildingId != null) {
            com.trhsy.sim.building.SimBuilding b =
                    com.trhsy.sim.building.BuildingManager.getById(this.workBuildingId);
            if (b != null) {
                com.trhsy.sim.npc.SimShopRegistry.ShopDef def =
                        com.trhsy.sim.npc.SimShopRegistry.find(b.blueprintName);
                if (def != null && def.jobName != null && !def.jobName.isEmpty()) {
                    return def.jobName;
                }
                return this.workType == null || this.workType.isEmpty() ? "工人" : this.workType;
            }
        }
        return SimNpcText.UNEMPLOYED;
    }

    /** 住房行：原版 {@code getHousingStatus()}（folkData2 / folkData3）。 */
    public String getHousingStatus() {
        return this.homeBuildingId == null ? SimNpcText.HOMELESS : SimNpcText.HOME_OWNED;
    }

    /**
     * 关系行：原版 {@code getRelationshipStatus()} 会返回已婚 / 有对象 / 单身狗。
     * 本树尚未移植婚恋（{@code FolkRelationship} / {@code TaskProcreate}），按原版
     * 无关系时的值返回「单身狗」，不伪造数据。
     */
    public String getRelationshipStatus() {
        return SimNpcText.SINGLE;
    }

    /** 饥饿行：原版 {@code getHunger()} 的四档文本。 */
    public String getHungerText() {
        return SimNpcText.hungerText(this.hunger);
    }

    /** 成年年龄（原版取 {@code race.maturity}）。 */
    public int getMaturityAge() {
        return SimNpcText.MATURITY_AGE;
    }

    /** 显示数据签名，供 EntityNpc 判断是否需要重发 DataWatcher 元数据。 */
    public String displaySignature() {
        return getStatusText() + "|" + getJobTitle() + "|" + getHousingStatus()
                + "|" + getRelationshipStatus() + "|" + getHungerText()
                + "|" + this.age + "|" + getMaturityAge();
    }

    /** 把当前显示数据推给实体（每秒一次，或关键状态变化时）。 */
    public void refreshDisplay() {
        if (this.entity != null) {
            this.entity.syncDisplayFrom(this);
        }
    }

    /**
     * 跨游戏日推进（原版 {@code SimmodeStart.java:331-353}）：
     * 每天饥饿 -1（0~10 制 ⇒ 本树 -10），每周第 6 天年龄 +1。
     *
     * @param birthday 是否为「每周年龄增长日」（{@code getDayOfWorld() % 7 == 6}）
     */
    /**
     * 新的一天推进年龄（与原版 {@code SimmodeStart.java:344-353} 一致）。
     *
     * <p>原版按 {@code dayOfWeek} 与是否成年分别判定：成年每周日（dayOfWeek==6）+1 岁；
     * 未成年周三（3）和周六（6）各 +1，即每周 +2 岁（儿童成长更快）。
     * 旧实现统一用 {@code day % 7 == 6} 让所有人每周只 +1，与源码不符。</p>
     *
     * @param dayOfWeek 当前星期（0..6，来自 {@code SimData.dayOfWeek}），与主树历法同源
     */
    public void onNewDay(int dayOfWeek) {
        if (this.dead) {
            return;
        }
        boolean adult = this.age >= SimPopulationGrowth.ADULT_AGE;
        boolean grow = adult ? (dayOfWeek == 6) : (dayOfWeek == 3 || dayOfWeek == 6);
        if (grow) {
            this.age++;
        }
        if (this.hunger > 0.0D) {
            this.hunger = Math.max(0.0D, this.hunger - 10.0D);
        } else {
            // 原版 SimmodeStart.java:333-339：hunger < 0 时
            // f.entity.attackEntityFrom(DamageSource.starve, 1.0F)，hunger == 0 时记名警告。
            // 本树 SimShop.tickHunger 把 hunger 夹在 0（不会变负），所以「已归零」同时
            // 承担原版的负值掉血分支；警告由 SimNpcLifecycle 汇总发给全服玩家。
            // MITE 1.6.4 的受伤入口是 attackEntityFrom(Damage)，不是原版的 (DamageSource,float)。
            if (this.entity != null && this.entity.worldObj != null && !this.entity.worldObj.isRemote) {
                this.entity.attackEntityFrom(new net.minecraft.Damage(net.minecraft.DamageSource.starve, 1.0F));
            }
        }
        this.refreshDisplay();
    }

    /** 是否处于挨饿（原版 hunger &lt;= 0，头顶显示「非常饿」并触发全服警告）。 */
    public boolean isStarving() {
        return !this.dead && this.hunger <= 0.0D;
    }

    /**
     * 原版口径的白天判定：{@code worldTimeOfDay <= 11999}（{@code ModSimLoader.isDayTime:160}）。
     *
     * <p>必须用这个而不是 {@code World.isDaytime()}：后者按 MITE 的日出 5000 / 日落 19000 判定，
     * 与原版 sim 的作息（0~11999 工作、11600 店铺关门）差了 3~7 小时。抽成 public 供
     * 建造任务 / 店铺 / 收租共用同一时钟，避免多处口径不一。</p>
     */
    public static boolean isSimDaytime(net.minecraft.World world) {
        if (world == null) {
            return true;
        }
        int t = world.getWorldInfo().getWorldTimeOfDay(world.getDimensionId());
        return t <= 11999;
    }

    /** 店铺关门时刻（原版 JobTaskShopkeep:28 的 11600）。 */
    public static final int SHOP_CLOSE_TIME = 11600;

    /**
     * 原版 forceMoveToXYZ 的传送回退（{@code NpcData.java:1848-1877}）：
     * 路径为空或目标超过 15 格时 {@code setPositionAndUpdate} 直接落位。MITE 1.6.4 无该方法，
     * 用 {@code setLocationAndAngles} + 清路径 + 清跌落速度等价替代。
     *
     * @return 是否真的传送了
     */
    private boolean forceTeleport(double x, double y, double z) {
        if (this.entity == null) {
            return false;
        }
        double dist = Math.hypot(this.entity.posX - x, this.entity.posZ - z);
        net.minecraft.PathEntity path = this.entity.getNavigator().getPathToXYZ(x, y, z);
        if (path != null && dist < 15.0D) {
            return false; // 走得过去，交给寻路（保留原版"能走就走"的行为）
        }
        this.entity.getNavigator().clearPathEntity();
        this.entity.setLocationAndAngles(x, y, z, this.entity.rotationYaw, this.entity.rotationPitch);
        this.entity.fallDistance = 0.0F;
        return true;
    }

    /**
     * 昼夜/跨日边沿：傍晚传送回住宅、次日清晨传送回工作控制箱。
     * 只在边沿触发一次，避免每秒传送导致市民"粘"在建筑里。
     */
    private void onDayBoundary(boolean dayNow, int worldDay) {
        boolean wasDay = this.wasSimDaytime;
        this.wasSimDaytime = dayNow;

        if (wasDay && !dayNow) {
            // 傍晚收工：先停掉一切工作（含建造/工作箱/店铺），再传送回住宅
            clearAllWorkForNight();
            com.trhsy.sim.building.SimBuilding home = this.homeBuildingId == null ? null
                    : com.trhsy.sim.building.BuildingManager.getById(this.homeBuildingId);
            if (home != null && this.entity != null) {
                double[] spot = com.trhsy.sim.data.SimWorldData.findSafeSpawn(
                        this.entity.worldObj, home.centerX(), home.centerY(), home.centerZ(),
                        Math.abs(this.id.hashCode()) % 16);
                if (forceTeleport(spot[0], spot[1], spot[2])) {
                    com.trhsy.sim.SimMod.LOGGER.info("[Sim] {} 傍晚收工，传送回住宅 {} ({},{},{})",
                            getFullName(), home.blueprintName, spot[0], spot[1], spot[2]);
                }
            }
            return;
        }

        if (!wasDay && dayNow && worldDay != this.lastWorkDay) {
            // 次日清晨：恢复工作派遣状态已由 clearAllWorkForNight 清理，这里只做回岗传送
            com.trhsy.sim.building.SimBuilding work = this.workBuildingId == null ? null
                    : com.trhsy.sim.building.BuildingManager.getById(this.workBuildingId);
            if (work != null && this.entity != null) {
                double[] spot = com.trhsy.sim.data.SimWorldData.findSafeSpawn(
                        this.entity.worldObj, work.centerX(), work.centerY(), work.centerZ(),
                        Math.abs(this.id.hashCode()) % 16);
                if (forceTeleport(spot[0], spot[1], spot[2])) {
                    com.trhsy.sim.SimMod.LOGGER.info("[Sim] {} 次日清晨，传送回工作建筑 {} ({},{},{})",
                            getFullName(), work.blueprintName, spot[0], spot[1], spot[2]);
                }
            }
        }
        if (dayNow) {
            this.lastWorkDay = worldDay;
        }
    }

    /** 由每日日界调度重置昼夜边沿基准（见 {@link com.trhsy.sim.npc.SimNpcLifecycle#onNewDay}）。 */
    public void resetDayBoundary(boolean simDaytimeNow, int worldDay) {
        this.wasSimDaytime = simDaytimeNow;
        this.lastWorkDay = worldDay;
    }

    /**
     * 傍晚统一停工作：只清"在岗状态"与移动，保留雇佣/派遣关系（原版 job 保留，次日自动恢复）。
     *
     * <p>注意<b>不能</b>清 {@code buildSiteX/Y/Z}：{@link com.trhsy.sim.building.BuildJob#tick}
     * 每 tick 会 {@code dispatchBuilder()} 重新派工地，清了当晚就会被重派、白折腾。
     * 真正的"夜里不建造"由 {@code BuildJob.tick} 的原版时钟门控负责；这里只把 state 置 SLEEPING，
     * 于是 {@code SimShop.workersOnDuty}（要求 WORKING）判无人 → 工厂生产/养殖/售货自然停摆。</p>
     */
    private void clearAllWorkForNight() {
        this.setGoalState(NpcState.SLEEPING);
        this.stopMoving();
    }

    /** 每秒：日常状态机推进（白天上班/闲逛，夜晚回家睡觉）。 */
    public void onSecond() {
        if (this.entity == null || this.entity.worldObj == null || this.entity.worldObj.isRemote) {
            return;
        }
        if (!com.trhsy.sim.SimData.running) {
            return;
        }
        if (this.repathCooldown > 0) {
            this.repathCooldown--;
        }
        if (this.wanderCooldown > 0) {
            this.wanderCooldown--;
        }

        // 用原版时钟判昼夜（不是 MITE isDaytime），并驱动傍晚回家 / 次日回岗的边沿传送
        boolean day = isSimDaytime(this.entity.worldObj);
        int worldDay = this.entity.worldObj.getDayOfWorld();
        onDayBoundary(day, worldDay);

        boolean employed = this.workBuildingId != null && !this.workType.isEmpty();

        // 饥饿优先：饿了先去吃饭（对应原版 JobTaskShopkeep）。
        // 放在白天/夜晚分流之前——原版市民白天黑夜都要吃东西。
        if (this.tickEating()) {
            return;
        }

        if (day) {
            // 建筑师在岗（被建筑盒选中）：优先于工作箱/雇佣——工地施工是玩家的即时指令。
            // 只在白天执行：夜里让市民照常回家睡觉（否则会站在工地过夜）。
            if (this.hasBuildSite()) {
                double cx = this.buildSiteX + 0.5D;
                double cz = this.buildSiteZ + 0.5D;
                double cy = this.buildSiteY;
                boolean atSite = Math.hypot(this.entity.posX - cx, this.entity.posZ - cz) <= ARRIVE + 1.0D
                        && Math.abs(this.entity.posY - cy) <= 3.0D;
                if (atSite) {
                    this.setGoalState(NpcState.WORKING);
                    this.stopMoving();
                } else {
                    this.setGoalState(NpcState.GOING_WORK);
                    this.navigateTo(cx, cy, cz);
                }
                return;
            }
            // 被工作箱派遣：优先于 SimBuilding 雇佣（两套"工作"接入机制独立，workBox 优先）
            if (this.workBoxX >= 0) {
                double cx = this.workBoxX + 0.5D;
                double cz = this.workBoxZ + 0.5D;
                double cy = this.workBoxY;
                boolean atBox = Math.hypot(this.entity.posX - cx, this.entity.posZ - cz) <= ARRIVE
                        && Math.abs(this.entity.posY - cy) <= 3.0D;
                if (this.workBoxType == 2) {
                    // 路径箱快递员：到岗后进入"取货→运回→放货"巡逻循环（原版 JobTaskCourier 机制），
                    // 不再像养殖/采矿箱那样到站站死
                    this.tickCourier(cx, cy, cz, atBox);
                } else if (atBox) {
                    this.setGoalState(NpcState.WORKING_BOX);
                    this.stopMoving();
                } else {
                    this.setGoalState(NpcState.GOING_WORKBOX);
                    this.navigateTo(cx, cy, cz);
                }
            } else if (employed) {
                // 白天 + 受雇：去工作建筑
                com.trhsy.sim.building.SimBuilding b =
                        com.trhsy.sim.building.BuildingManager.getById(this.workBuildingId);
                if (b == null) {
                    this.workBuildingId = null;
                    this.workType = "";
                    this.setGoalState(NpcState.WANDER);
                } else if (b.contains(this.entity.posX, this.entity.posZ)) {
                    this.setGoalState(NpcState.WORKING);
                    this.stopMoving();
                } else {
                    this.setGoalState(NpcState.GOING_WORK);
                    this.navigateTo(b.centerX(), b.centerY(), b.centerZ());
                }
            } else {
                // 白天 + 无业：在住处附近游荡（无住处则原地小幅游走）
                this.setGoalState(NpcState.WANDER);
                if (this.wanderCooldown <= 0) {
                    this.pickWanderTarget();
                    this.wanderCooldown = 80 + (int) (Math.random() * 80); // 4~8 秒换一次落脚点
                }
            }
        } else {
            // 夜晚：回家睡觉；无家则在原地"睡"（工作箱派遣的市民同样遵循回家规则）
            com.trhsy.sim.building.SimBuilding b = this.homeBuildingId == null ? null
                    : com.trhsy.sim.building.BuildingManager.getById(this.homeBuildingId);
            if (b != null && b.contains(this.entity.posX, this.entity.posZ)) {
                this.setGoalState(NpcState.SLEEPING);
                this.stopMoving();
            } else if (b != null) {
                this.setGoalState(NpcState.GOING_HOME);
                this.navigateTo(b.centerX(), b.centerY(), b.centerZ());
                // 走不回去的兜底：原版 forceMoveToXYZ 在距离≥15/无路径时传送。
                // 傍晚边沿只传送一次，若当时实体未加载/无家，这里持续兜底直到到家。
                if (this.repathCooldown <= 0
                        && this.entity.getNavigator().noPath()) {
                    double[] spot = com.trhsy.sim.data.SimWorldData.findSafeSpawn(
                            this.entity.worldObj, b.centerX(), b.centerY(), b.centerZ(),
                            Math.abs(this.id.hashCode()) % 16);
                    if (forceTeleport(spot[0], spot[1], spot[2])) {
                        this.setGoalState(NpcState.SLEEPING);
                        this.stopMoving();
                    }
                }
            } else {
                this.setGoalState(NpcState.SLEEPING);
                this.stopMoving();
            }
        }
    }

    /**
     * 进食状态机的一拍：找店 → 走过去 → 买 → 吃完。
     *
     * <p>忠实原版 {@code JobTaskShopkeep}：饿了以后走向最近的商店，站在店里买东西吃，
     * 吃完继续原来的事。走到店门口时 {@code stayPut}（原版用这个标志让 AI 停下别乱跑），
     * 这里对应 {@link #stopMoving()}。</p>
     *
     * @return 本拍是否处于"处理吃饭"中（是则主循环不再往下走）
     */
    private boolean tickEating() {
        com.trhsy.sim.building.SimBuilding shop = SimShop.getShopTarget(this);
        // 已经找到的店没了（被拆/改名）→ 清目标重新找
        if (shop != null && com.trhsy.sim.building.BuildingManager.getById(shop.id) == null) {
            SimShop.setShopTarget(this, null);
            shop = null;
        }
        // 不饿了：退出进食，回到正常作息
        if (this.hunger >= SimShop.HUNGER_FULL) {
            if (shop != null) {
                SimShop.setShopTarget(this, null);
            }
            return false;
        }
        // 还不饿，但正在去店的路上 → 继续走
        if (this.hunger >= SimShop.HUNGER_BUY_THRESHOLD && shop == null) {
            return false;
        }
        // 决定去哪家店
        if (shop == null) {
            if (this.hunger >= SimShop.HUNGER_BUY_THRESHOLD) {
                return false;
            }
            shop = SimShop.findNearestShop(this);
            if (shop == null) {
                // 城里没有商店：饿着，继续原来的作息（等玩家建店）
                return false;
            }
            SimShop.setShopTarget(this, shop);
        }
        // 走到店门口
        double dx = this.entity.posX - shop.centerX();
        double dz = this.entity.posZ - shop.centerZ();
        boolean arrived = Math.hypot(dx, dz) <= ARRIVE && Math.abs(this.entity.posY - shop.centerY()) <= 3.0D;
        if (!arrived) {
            this.setGoalState(NpcState.GOING_SHOP);
            this.navigateTo(shop.centerX(), shop.centerY(), shop.centerZ());
            return true;
        }
        // 到店：买一份（买不到就原地等下一拍，别把状态卡死）
        this.setGoalState(NpcState.EATING);
        this.stopMoving();
        if (SimShop.buyFood(this, shop)) {
            SimShop.setShopTarget(this, null);
        } else if (++this.eatingFailTicks > 200) {
            // 约 10 秒还买不到（店被搬空/钱不够）→ 放弃这次购买，回去干活
            this.eatingFailTicks = 0;
            SimShop.setShopTarget(this, null);
            this.setGoalState(NpcState.WANDER);
            return false;
        }
        return true;
    }

    /**
     * 路径箱快递员的巡逻驱动（对应原版 {@code JobTaskCourier} 的 step 0→3 循环）。
     *
     * <p>每秒推进一次：前往当前路线点 → 搬空该点半径 5 格内的箱子进背包 → 运回路径箱 →
     * 把背包物品放进路径箱附近的箱子（放不下的掉落在箱顶）→ 结算一轮工资/建造熟练度 →
     * 切换到下一个路线点循环。路线点为空或取货点附近没有箱子时按原版逻辑跳过对应环节，
     * 巡逻不会卡死。</p>
     */
    private void tickCourier(double boxX, double boxY, double boxZ, boolean atBox) {
        World w = this.entity.worldObj;
        List<String> points = WorkBoxHelper.pathBoxPoints(w, this.workBoxX, this.workBoxY, this.workBoxZ);
        if (points == null || points.isEmpty()) {
            // 没有路线点：退化为"在箱旁站岗"（与养殖/采矿箱一致的兜底）
            if (atBox) {
                this.setGoalState(NpcState.WORKING_BOX);
                this.stopMoving();
            } else {
                this.setGoalState(NpcState.GOING_WORKBOX);
                this.navigateTo(boxX, boxY, boxZ);
            }
            return;
        }
        if (this.courierTargetIndex < 0 || this.courierTargetIndex >= points.size()) {
            this.courierTargetIndex = 0;
            // 背着货时先去路径箱卸货，避免重复取货；空载则从取货点重新开始
            this.courierStep = this.carried.isEmpty() ? 0 : 2;
        }
        double[] pt = WorkBoxHelper.parsePoint(points.get(this.courierTargetIndex));
        switch (this.courierStep) {
            case 0: { // 原版 step0：前往取货点
                this.setGoalState(NpcState.GOING_WORKBOX);
                this.navigateTo(pt[0] + 0.5D, pt[1], pt[2] + 0.5D);
                if (Math.hypot(this.entity.posX - (pt[0] + 0.5D), this.entity.posZ - (pt[2] + 0.5D)) <= ARRIVE
                        && Math.abs(this.entity.posY - pt[1]) <= 3.0D) {
                    this.courierStep = 1;
                }
                break;
            }
            case 1: { // 原版 step1：取货（搬空路线点半径 5 内箱子）
                this.setGoalState(NpcState.WORKING_BOX);
                this.entity.status = "快递员·取货中";
                List<IInventory> src = WorkBoxHelper.findClosestInventories(w,
                        (int) pt[0], (int) pt[1], (int) pt[2], 5);
                if (!src.isEmpty()) {
                    WorkBoxHelper.transferFromChests(this.carried, src);
                }
                this.stopMoving();
                this.courierStep = 2;
                break;
            }
            case 2: { // 原版 step2：运回路径箱
                this.setGoalState(NpcState.GOING_WORKBOX);
                this.navigateTo(boxX, boxY, boxZ);
                if (atBox) {
                    this.courierStep = 3;
                }
                break;
            }
            default: { // 原版 step3：放货 + 结算一轮 + 下一个路线点
                this.setGoalState(NpcState.WORKING_BOX);
                this.entity.status = "快递员·送货中";
                WorkBoxHelper.dropIntoChestsOrWorld(this.carried, w,
                        this.workBoxX, this.workBoxY, this.workBoxZ);
                this.carried.clear();
                // 工资/建造熟练度：每完成一轮取送货结算一次
                float skill = this.getSkillForWork(2);
                WorkBoxHelper.growSkill(this, 2, WorkBoxHelper.SKILL_GAIN);
                WorkBoxHelper.payWage(this, WorkBoxHelper.PATH_WAGE * WorkBoxHelper.wageMultiplier(skill));
                this.courierTargetIndex = (this.courierTargetIndex + 1) % points.size();
                this.courierStep = 0;
                break;
            }
        }
    }

    /** 每分钟：无家可归的成年人自动寻找空房入住 + 失业市民的休闲行程。 */
    public void onMinute() {
        // 2026-12-18 补缺口 B：入住判定移到实体守卫**之前**。
        // 旧逻辑要求 entity!=null，导致"读档后实体未重建/区块卸载"的无家市民永远不入住，
        // 进而 SimPopulationGrowth 永远见到"成年无家"→ 人口停滞。入住只依赖数据层，无需实体。
        if (!com.trhsy.sim.SimData.running) {
            return;
        }
        if (this.homeBuildingId == null && this.age >= SimPopulationGrowth.ADULT_AGE) {
            com.trhsy.sim.building.SimBuilding home =
                    com.trhsy.sim.building.BuildingManager.getEmptyHome();
            if (home != null) {
                this.assignHome(home);
                com.trhsy.sim.SimMod.LOGGER.info("[Sim] {} 自动入住 {}", this.getFullName(), home.blueprintName);
            }
        }
        if (this.entity == null || this.entity.worldObj == null || this.entity.worldObj.isRemote) {
            return;
        }
        // 对应原版 NpcData.pickRandomTask() (:1669-1722)：失业市民白天并非只有「闲逛」，
        // 还会随机去商店购物 / 参观建筑 / 在家放松，状态文本随行程变化并显示在头顶。
        this.tickLeisure();
        this.refreshDisplay();
    }

    /**
     * 休闲行程抽样（2026-12-18 补缺口 D）：原版 {@code pickRandomTask():1669-1722} 生成的是
     * **真任务**（TaskGoTo 会走过去）。旧实现只改状态文本、人站着不动，才出现"显示购物却不动"。
     * 现在随机选店/建筑/家作为真实目标并导航；状态文本随目标走，显示与行为一致。
     */
    private void tickLeisure() {
        boolean free = this.state == NpcState.WANDER && !this.hasBuildSite()
                && this.workBoxX < 0 && this.workBuildingId == null;
        if (!free) {
            this.leisureStatus = "";
            this.hasLeisureGoal = false;
            return;
        }
        // 上一段行程还没走到：保留文本与目标，不重复抽样（每分钟一拍，避免状态乱跳）
        if (this.hasLeisureGoal) {
            double d = Math.hypot(this.entity.posX - this.leisureGoalX,
                    this.entity.posZ - this.leisureGoalZ);
            if (d > 2.0D) {
                this.navigateTo(this.leisureGoalX, this.leisureGoalY, this.leisureGoalZ);
                return;
            }
            this.hasLeisureGoal = false; // 到达，下一拍重新抽签
        }

        double r = Math.random();
        com.trhsy.sim.building.SimBuilding target = null;
        String text = "";
        if (r < 0.20D) {
            target = SimShop.findNearestShop(this);   // 在商店购物
            text = "在商店购物";                       // container.sim.folk_data_Shopping
        } else if (r < 0.35D) {
            // 参观：随机一栋非住宅建筑
            java.util.List<com.trhsy.sim.building.SimBuilding> all =
                    new java.util.ArrayList<>(com.trhsy.sim.building.BuildingManager.all());
            for (int i = 0; i < all.size() && target == null; i++) {
                com.trhsy.sim.building.SimBuilding b = all.get((int) (Math.random() * all.size()));
                if (!b.isResidential()) {
                    target = b;
                }
            }
            text = "参观";                             // container.sim.folk_data_Visiting
        } else if (r < 0.50D && this.homeBuildingId != null) {
            target = com.trhsy.sim.building.BuildingManager.getById(this.homeBuildingId);
            text = "在家放松";                         // container.sim.folk_data_Relaxing_home
        }
        this.leisureStatus = text;
        this.hasLeisureGoal = target != null;
        if (target != null) {
            this.leisureGoalX = target.centerX();
            this.leisureGoalY = target.centerY();
            this.leisureGoalZ = target.centerZ();
            this.navigateTo(this.leisureGoalX, this.leisureGoalY, this.leisureGoalZ);
        }
    }

    // ------------------------------------------------------------ 导航与状态

    /** 设置目标状态；状态改变时重发导航目标。 */
    private void setGoalState(NpcState next) {
        if (this.state != next) {
            this.state = next;
            this.repathCooldown = 0;
            if (this.entity != null) {
                this.entity.status = next.label;
            }
        }
    }

    private void navigateTo(double x, double y, double z) {
        if (this.entity == null) {
            return;
        }
        boolean changed = this.goalX != x || this.goalY != y || this.goalZ != z;
        boolean lost = this.entity.getNavigator().noPath();
        if (this.repathCooldown <= 0 || changed || lost) {
            // 原版 FolkAIOpenFenceGate:40-45：路径前方有栅栏门就主动打开（bit4）。
            // MITE 的 PathFinder:235 对关着的木门直接判不可通行，不开门就会永远 noPath 反复重发。
            this.openGatesTowards(x, z);
            this.goalX = x;
            this.goalY = y;
            this.goalZ = z;
            this.entity.getNavigator().tryMoveToXYZ(x, y, z, SPEED);
            this.repathCooldown = 20; // 至少 1 秒后才允许再次重发
        }
    }

    /**
     * 打开市民与目标之间、以及脚下的关闭栅栏门——对齐原版
     * {@code FolkAIOpenFenceGate.startExecuting():23-26} 的主动开门语义。
     *
     * <p>MITE 栅栏门开关位是 meta bit4（{@code BlockFenceGate.isFenceGateOpen():132-134}）。
     * 只开不关（原版 closeGate=true 会延迟关，但主树无 tick AI，保持常开更稳，也符合玩家
     * 手动把门打开后的预期）。扫描范围取自身到目标线段上每一步的脚/身高两格。</p>
     */
    private void openGatesTowards(double targetX, double targetZ) {
        net.minecraft.World w = this.entity.worldObj;
        if (w == null || w.isRemote) {
            return;
        }
        int ox = (int) Math.floor(this.entity.posX);
        int oz = (int) Math.floor(this.entity.posZ);
        int tx = (int) Math.floor(targetX);
        int tz = (int) Math.floor(targetZ);
        int footY = (int) Math.floor(this.entity.posY);
        int steps = Math.max(Math.abs(tx - ox), Math.abs(tz - oz));
        if (steps > 64) {
            steps = 64; // 长距离只处理近段，避免每拍扫太多
        }
        for (int s = 0; s <= steps; s++) {
            int gx = ox + (tx - ox) * s / Math.max(1, steps);
            int gz = oz + (tz - oz) * s / Math.max(1, steps);
            for (int dy = 0; dy <= 1; dy++) {
                int id = w.getBlockId(gx, footY + dy, gz);
                if (id == net.minecraft.Block.fenceGate.blockID) {
                    int meta = w.getBlockMetadata(gx, footY + dy, gz);
                    if (!net.minecraft.BlockFenceGate.isFenceGateOpen(meta)) {
                        w.setBlockMetadataWithNotify(gx, footY + dy, gz, meta | 4, 2);
                    }
                }
            }
        }
    }

    private void stopMoving() {
        if (this.entity != null) {
            this.entity.getNavigator().clearPathEntity();
        }
    }

    /**
     * 在住处（或当前位置）附近挑一个游荡落脚点。
     *
     * <p>只挑"脚下有地"且落差不超过 {@link #MAX_SAFE_DROP} 的格子——否则等于把市民直接引到悬崖边
     * （MITE 的寻路不限制落差，见 {@link #guardCliff()}）。挑不到就原地待着。</p>
     */
    private void pickWanderTarget() {
        if (this.entity == null) {
            return;
        }
        com.trhsy.sim.building.SimBuilding home = this.homeBuildingId == null ? null
                : com.trhsy.sim.building.BuildingManager.getById(this.homeBuildingId);
        double cx = home != null ? home.centerX() : this.entity.posX;
        double cz = home != null ? home.centerZ() : this.entity.posZ;
        int footY = (int) Math.floor(this.entity.posY);
        for (int attempt = 0; attempt < 8; attempt++) {
            double rx = (Math.random() - 0.5) * 10.0D;
            double rz = (Math.random() - 0.5) * 10.0D;
            int tx = (int) Math.floor(cx + rx);
            int tz = (int) Math.floor(cz + rz);
            if (hasGroundWithin(this.entity.worldObj, tx, footY + 1, tz, MAX_SAFE_DROP)) {
                this.navigateTo(tx + 0.5D, footY, tz + 0.5D);
                return;
            }
        }
        // 附近没有安全落脚点：原地待命
        this.setGoalState(NpcState.WANDER);
        this.stopMoving();
    }

    // ------------------------------------------------------------ 悬崖保护（防摔死）

    /**
     * 悬崖保护，每 tick 一次。
     *
     * <p><b>为什么需要</b>：查 MITE 源码 {@code PathFinder.func_82565_a} 确认——它的
     * {@code getVerticalOffset} 只避开水、岩浆、仙人掌、栅栏/栅栏门这类"不可通行方块"，
     * <b>完全不限制落差</b>。也就是说寻路会心安理得地把市民带下 60 格悬崖。</p>
     *
     * <p>于是在实体层补一层"防呆"：</p>
     * <ol>
     *   <li>正在下坠（{@code fallDistance > 1.5}）→ 立刻放弃当前路径，阻止继续朝虚空漂移；</li>
     *   <li>站在地上且正在移动 → 检查前进方向 1~2 格处是否是落差超过 {@link #MAX_SAFE_DROP}
     *       的悬崖，是则取消路径（宁可原地站着，也不要踩空）。</li>
     * </ol>
     * 取消路径后由 {@code repathCooldown} 控制重试节奏，实现"换条路走"。
     */
    private void guardCliff() {
        EntityNpc e = this.entity;
        if (e == null || e.worldObj == null || e.worldObj.isRemote) {
            return;
        }
        // ① 已经在往下掉：立刻放弃路径
        if (e.fallDistance > 1.5F) {
            e.getNavigator().clearPathEntity();
            this.repathCooldown = Math.max(this.repathCooldown, 40);
            return;
        }
        if (!e.onGround) {
            return;
        }
        // ② 站在地上：看前进方向 1~2 格是不是悬崖
        if (this.hasLastPos) {
            double dx = e.posX - this.lastPosX;
            double dz = e.posZ - this.lastPosZ;
            double len = Math.sqrt(dx * dx + dz * dz);
            if (len > 0.02D) {
                double nx = dx / len;
                double nz = dz / len;
                int footY = (int) Math.floor(e.posY);
                for (double ahead = 1.2D; ahead <= 2.2D; ahead += 0.5D) {
                    int bx = (int) Math.floor(e.posX + nx * ahead);
                    int bz = (int) Math.floor(e.posZ + nz * ahead);
                    if (!hasGroundWithin(e.worldObj, bx, footY, bz, MAX_SAFE_DROP)) {
                        e.getNavigator().clearPathEntity();
                        this.repathCooldown = Math.max(this.repathCooldown, 30);
                        break;
                    }
                }
            }
        }
        this.lastPosX = e.posX;
        this.lastPosZ = e.posZ;
        this.hasLastPos = true;
    }

    /**
     * (x,z) 处、从 {@code fromY} 向下 {@code maxDrop} 格内是否存在"可站立的地面"
     * （脚下实心 + 上方两格空气）。返回 false 即表示落差过大或没有落脚点。
     */
    private static boolean hasGroundWithin(World world, int x, int fromY, int z, int maxDrop) {
        if (world == null) {
            return false;
        }
        for (int y = fromY; y >= fromY - maxDrop; y--) {
            if (world.isBlockNormalCube(x, y - 1, z)
                    && world.isAirBlock(x, y, z)
                    && world.isAirBlock(x, y + 1, z)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------ 入住 / 入职 / 离职

    /** 入住一栋住宅（若已有住所先搬出）。 */
    public void assignHome(com.trhsy.sim.building.SimBuilding home) {
        if (home == null || !home.isResidential() || !home.hasFreeResidentSlot()) {
            return;
        }
        if (this.homeBuildingId != null) {
            this.evict();
        }
        this.homeBuildingId = home.id;
        if (!home.residents.contains(this.id)) {
            home.residents.add(this.id);
        }
    }

    /** 搬出当前住所。 */
    public void evict() {
        if (this.homeBuildingId != null) {
            com.trhsy.sim.building.BuildingManager.releaseResident(this.homeBuildingId, this.id);
        }
        this.homeBuildingId = null;
    }

    /** 受雇于一栋工作建筑（若已有工作先离职）。 */
    public void hireAt(com.trhsy.sim.building.SimBuilding work, String workType) {
        if (work == null || !work.isWork() || !work.hasFreeWorkerSlot()) {
            return;
        }
        if (this.workBuildingId != null) {
            this.fire();
        }
        this.workBuildingId = work.id;
        this.workType = workType == null ? work.workType : workType;
        if (!work.workers.contains(this.id)) {
            work.workers.add(this.id);
        }
    }

    /** 从当前工作离职。 */
    public void fire() {
        if (this.workBuildingId != null) {
            com.trhsy.sim.building.BuildingManager.releaseWorker(this.workBuildingId, this.id);
        }
        this.workBuildingId = null;
        this.workType = "";
    }

    /** 死亡/卸载时从所有建筑中清除占用。 */
    public void releaseFromBuildings() {
        this.evict();
        this.fire();
        this.clearWorkBox();
        this.clearBuildSite();
    }

    // ------------------------------------------------------------ 工作箱派遣（T10）

    /** 被某个工作箱派遣去干活（坐标即该工作箱方块位置）。 */
    public void assignWorkBox(int x, int y, int z, int type) {
        this.workBoxX = x;
        this.workBoxY = y;
        this.workBoxZ = z;
        this.workBoxType = type;
        this.state = NpcState.GOING_WORKBOX;
        if (this.entity != null) {
            this.entity.status = NpcState.GOING_WORKBOX.label;
        }
    }

    /** 取消工作箱派遣（箱子停用 / 市民离职 / 市民死亡时调用）。 */
    public void clearWorkBox() {
        this.workBoxX = -1;
        this.workBoxY = -1;
        this.workBoxZ = -1;
        this.workBoxType = -1;
        this.courierStep = 0;
        this.courierTargetIndex = 0;
        // 快递员背包里的物品掉落在市民当前位置（避免凭空消失）
        if (!this.carried.isEmpty() && this.entity != null
                && this.entity.worldObj != null && !this.entity.worldObj.isRemote) {
            World w = this.entity.worldObj;
            for (ItemStack s : this.carried) {
                if (s != null) {
                    w.spawnEntityInWorld(new EntityItem(w,
                            this.entity.posX, this.entity.posY + 1.0D, this.entity.posZ, s));
                }
            }
        }
        this.carried.clear();
        if (this.state == NpcState.GOING_WORKBOX || this.state == NpcState.WORKING_BOX) {
            this.state = NpcState.WANDER;
            if (this.entity != null) {
                this.entity.status = NpcState.WANDER.label;
            }
        }
    }

    /** 是否正被某个工作箱派遣（用于工作箱侧去重，避免一个市民被多个箱子抢）。 */
    public boolean isAssignedToWorkBox() {
        return this.workBoxX >= 0;
    }

    /** 累积工资（由城市金库按工作周期发放，见 {@code WorkBoxHelper.payWage}）。 */
    public void addMoney(float amount) {
        this.money += amount;
    }

    // ------------------------------------------------------------ 绑定实体

    public EntityNpc getEntity() {
        return this.entity;
    }

    /** 市民所在世界（实体未绑定时返回 null）。 */
    public World getWorld() {
        return this.entity == null ? null : this.entity.worldObj;
    }

    public void setEntity(EntityNpc entity) {
        // 只记录关联实体，绝不再用实体 UUID 覆盖 this.id。
        //
        // NpcData.id 是市民的**权威身份**：它既是 SimWorldData.npcs() 的 key，
        // 又被 SimBuilding.residents / workers 直接引用。若在此处用实体 UUID 覆盖它，
        // 存档 key（= 存档里写的 id）与 getId()（= 实体 UUID）就会分叉：
        //   · 建筑居民列表按 residents 里的 id 回查 → 查不到 → 显示"居民 0/N"（找不到居民）
        //   · 界面"可雇佣"用 getId() 发回服务端，服务端按 id 回查 → 查不到 → "该市民不存在"
        // 实体层面的 UUID 由 NpcRegistry 单独按实体维度维护，与市民身份解耦。
        this.entity = entity;
    }

    public boolean hasEntity() {
        return this.entity != null && !this.entity.isDead;
    }

    /**
     * 用实体的位置与姓名刷新自身快照。
     *
     * <p>⚠⚠ 2026-10-06 修正数据损坏：原实现无条件
     * {@code forename = entity.getForename()}。但重载后实体可能先于城市数据载入完成反序列化
     * （此时字段还是构造默认值 {@code ""}），若此时存档（{@code SimWorldData.writeToNbt} 每存档必调
     * 本方法）就会把<b>数据层里已有的名字覆盖成空串并落盘</b> —— 实测 city.dat 里 24 名市民的
     * forename/surname 全是 {@code \x00\x00}（空串），表现即用户反馈的"市民全都无名"。</p>
     *
     * <p>现在改为<b>非空才覆盖</b>：实体有名字才同步下来，空名不污染权威数据层。
     * 反向回填（数据层 → 实体）由 {@code EntityNpc.attachData} 负责。</p>
     */
    public void syncFromEntity() {
        if (this.entity == null) {
            return;
        }
        String fn = this.entity.getForename();
        String sn = this.entity.getSurname();
        if (fn != null && !fn.isEmpty()) {
            this.forename = fn;
        }
        if (sn != null && !sn.isEmpty()) {
            this.surname = sn;
        }
        String sk = this.entity.getSkinName();
        if (sk != null && !sk.isEmpty() && !"default.png".equals(sk)) {
            this.skin = sk;
        }
    }

    // ------------------------------------------------------------ 持久化

    public NBTTagCompound toNbt() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("id", this.id.toString());
        tag.setString("forename", this.forename);
        tag.setString("surname", this.surname);
        tag.setInteger("gender", this.gender);
        tag.setString("skin", this.skin);
        tag.setInteger("age", this.age);
        tag.setDouble("hunger", this.hunger);
        tag.setBoolean("dead", this.dead);
        tag.setFloat("skillBuilding", this.skillBuilding);
        tag.setFloat("skillFarming", this.skillFarming);
        tag.setFloat("skillMining", this.skillMining);
        // 建筑接入：家 / 工作 / 工作类型 / 工作箱派遣 / 当前状态
        tag.setString("home", this.homeBuildingId == null ? "" : this.homeBuildingId.toString());
        tag.setString("work", this.workBuildingId == null ? "" : this.workBuildingId.toString());
        tag.setString("workType", this.workType);
        tag.setInteger("wbx", this.workBoxX);
        tag.setInteger("wby", this.workBoxY);
        tag.setInteger("wbz", this.workBoxZ);
        tag.setInteger("wbtype", this.workBoxType);
        tag.setInteger("bsx", this.buildSiteX);
        tag.setInteger("bsy", this.buildSiteY);
        tag.setInteger("bsz", this.buildSiteZ);
        tag.setFloat("money", this.money);
        tag.setString("nstate", this.state == null ? NpcState.WANDER.name() : this.state.name());
        // 位置仅作"最后已知位置"的备份；实体位置以 MC 区块存档为准
        if (this.entity != null) {
            tag.setDouble("lastX", this.entity.posX);
            tag.setDouble("lastY", this.entity.posY);
            tag.setDouble("lastZ", this.entity.posZ);
        }
        // 快递员背包持久化：重载后若背着货，进入"运回路径箱"步骤卸货，避免重复取货
        NBTTagList carriedTag = new NBTTagList();
        for (ItemStack s : this.carried) {
            if (s != null && s.stackSize > 0) {
                carriedTag.appendTag(s.writeToNBT(new NBTTagCompound()));
            }
        }
        if (carriedTag.tagCount() > 0) {
            tag.setTag("carried", carriedTag);
        }
        return tag;
    }

    /** 读档熟练度：NaN/Infinity/越界一律回退 0，避免坏档污染产出倍率计算。 */
    private static float finiteSkill(NBTTagCompound tag, String key) {
        float v = tag.getFloat(key);
        if (Float.isNaN(v) || Float.isInfinite(v) || v < 0.0F) {
            return 0.0F;
        }
        return Math.min(SKILL_MAX, v);
    }

    public static NpcData fromNbt(NBTTagCompound tag) {
        NpcData data = new NpcData(UUID.fromString(tag.getString("id")));
        data.forename = tag.getString("forename");
        data.surname = tag.getString("surname");
        data.gender = tag.getInteger("gender");
        data.skin = tag.getString("skin");
        data.age = tag.getIntegerWithDefault("age", 25);
        // 坏档防护：NaN/Infinity 不满足常规范围检查，会污染头顶显示与饱食度判定。
        double loadedHunger = tag.getDouble("hunger");
        data.hunger = (Double.isNaN(loadedHunger) || Double.isInfinite(loadedHunger))
                ? 100.0D : Math.max(0.0D, Math.min(100.0D, loadedHunger));
        data.dead = tag.getBoolean("dead");
        data.skillBuilding = finiteSkill(tag, "skillBuilding");
        data.skillFarming = finiteSkill(tag, "skillFarming");
        data.skillMining = finiteSkill(tag, "skillMining");
        String home = tag.getString("home");
        data.homeBuildingId = home.isEmpty() ? null : UUID.fromString(home);
        String work = tag.getString("work");
        data.workBuildingId = work.isEmpty() ? null : UUID.fromString(work);
        data.workType = tag.getString("workType");
        data.workBoxX = tag.getInteger("wbx");
        data.workBoxY = tag.getInteger("wby");
        data.workBoxZ = tag.getInteger("wbz");
        data.workBoxType = tag.getInteger("wbtype");
        data.buildSiteX = tag.hasKey("bsx") ? tag.getInteger("bsx") : -1;
        data.buildSiteY = tag.hasKey("bsy") ? tag.getInteger("bsy") : -1;
        data.buildSiteZ = tag.hasKey("bsz") ? tag.getInteger("bsz") : -1;
        float loadedMoney = tag.getFloat("money");
        data.money = (Float.isNaN(loadedMoney) || Float.isInfinite(loadedMoney) || loadedMoney < 0.0F)
                ? 0.0F : loadedMoney;
        try {
            data.state = NpcState.valueOf(tag.getString("nstate"));
        } catch (Exception e) {
            data.state = NpcState.WANDER;
        }
        // 快递员背包反序列化（旧存档无此键则忽略）
        if (tag.hasKey("carried")) {
            data.carried.clear();
            NBTTagList cl = (NBTTagList) tag.getTag("carried");
            for (int i = 0; i < cl.tagCount(); i++) {
                ItemStack s = ItemStack.loadItemStackFromNBT((NBTTagCompound) cl.tagAt(i));
                if (s != null) {
                    data.carried.add(s);
                }
            }
            if (!data.carried.isEmpty()) {
                data.courierStep = 2;       // 先去路径箱卸货
                data.courierTargetIndex = 0;
            }
        }
        return data;
    }

    // ------------------------------------------------------------ 访问器

    public UUID getId() {
        return this.id;
    }

    public String getForename() {
        return this.forename;
    }

    public void setForename(String forename) {
        this.forename = forename == null ? "" : forename;
    }

    public String getSurname() {
        return this.surname;
    }

    public void setSurname(String surname) {
        this.surname = surname == null ? "" : surname;
    }

    /** 外观皮肤文件名（空串表示尚未分配）。 */
    public String getSkin() {
        return this.skin;
    }

    public void setSkin(String skin) {
        this.skin = skin == null ? "" : skin;
    }

    public String getFullName() {
        // 顺序跟随姓名风格：英文「名 姓」、中文「姓 名」（与原版 NpcData.getName() 一致）。
        // 放在展示时组合而不是生成时写死，切换配置后所有市民立即跟着变。
        String full = NpcNames.fullName(this.forename, this.surname,
                com.trhsy.sim.config.SimConfig.englishNpcNames());
        return full.isEmpty() ? "无名市民" : full;
    }

    public int getGender() {
        return this.gender;
    }

    public void setGender(int gender) {
        this.gender = gender;
    }

    public int getAge() {
        return this.age;
    }

    public void setAge(int age) {
        this.age = age;
    }

    public double getHunger() {
        return this.hunger;
    }

    public void setHunger(double hunger) {
        this.hunger = hunger;
    }

    public boolean isDead() {
        return this.dead;
    }

    public void setDead(boolean dead) {
        this.dead = dead;
    }

    public float getSkillBuilding() {
        return this.skillBuilding;
    }

    public float getSkillFarming() {
        return this.skillFarming;
    }

    public float getSkillMining() {
        return this.skillMining;
    }

    /** 技能熟练度上限（封顶值）。 */
    public static final float SKILL_MAX = 100.0F;

    /**
     * 取与指定工作箱类型对应的熟练度。
     *
     * @param workBoxType 0=养殖箱 / 1=采矿箱 / 2=路径箱
     * @return 对应熟练度（0~{@link #SKILL_MAX}）
     */
    public float getSkillForWork(int workBoxType) {
        switch (workBoxType) {
            case 0:
                return this.skillFarming;
            case 1:
                return this.skillMining;
            case 2:
                return this.skillBuilding;
            default:
                return 0.0F;
        }
    }

    /** 工作箱类型对应的熟练度中文名（用于界面/聊天展示）。 */
    public static String getSkillLabel(int workBoxType) {
        switch (workBoxType) {
            case 0:
                return "务农";
            case 1:
                return "采矿";
            case 2:
                return "建造";
            default:
                return "未知";
        }
    }

    /**
     * 增长指定工作箱类型对应的熟练度（封顶 {@link #SKILL_MAX}）。
     *
     * <p>工作箱派遣市民干活时按周期调用，使"熟练度机制"真正发育——干得越多越熟练，
     * 技能仅作界面展示辅助玩家挑选（候选名单按相关熟练度降序，见 {@code WorkBoxHelper.candidateEntries}）。</p>
     *
     * @param workBoxType 0=养殖箱 / 1=采矿箱 / 2=路径箱
     * @param amount      本次增长的熟练度（<=0 忽略）
     */
    public void growSkillForWork(int workBoxType, float amount) {
        if (amount <= 0.0F) {
            return;
        }
        switch (workBoxType) {
            case 0:
                this.skillFarming = Math.min(SKILL_MAX, this.skillFarming + amount);
                break;
            case 1:
                this.skillMining = Math.min(SKILL_MAX, this.skillMining + amount);
                break;
            case 2:
                this.skillBuilding = Math.min(SKILL_MAX, this.skillBuilding + amount);
                break;
            default:
                break;
        }
    }

    // ------------------------------------------------------------ 建筑接入访问器

    // ---- 工地派遣（建筑师） ----

    public boolean hasBuildSite() {
        return this.buildSiteX >= 0 && this.buildSiteZ >= 0;
    }

    public int getBuildSiteX() {
        return this.buildSiteX;
    }

    public int getBuildSiteY() {
        return this.buildSiteY;
    }

    public int getBuildSiteZ() {
        return this.buildSiteZ;
    }

    /** 派往工地（建筑师）。 */
    public void setBuildSite(int x, int y, int z) {
        this.buildSiteX = x;
        this.buildSiteY = y;
        this.buildSiteZ = z;
    }

    /** 解除工地派遣（建筑落成 / 中止 / 市民被解职）。 */
    public void clearBuildSite() {
        this.buildSiteX = -1;
        this.buildSiteY = -1;
        this.buildSiteZ = -1;
    }

    public UUID getHomeBuildingId() {
        return this.homeBuildingId;
    }

    public void setHomeBuildingId(UUID id) {
        this.homeBuildingId = id;
    }

    public UUID getWorkBuildingId() {
        return this.workBuildingId;
    }

    public void setWorkBuildingId(UUID id) {
        this.workBuildingId = id;
    }

    public String getWorkType() {
        return this.workType;
    }

    // ------------------------------------------------------------ 工作箱派遣坐标访问器（供工作箱侧认领/判定）

    public int getWorkBoxX() {
        return this.workBoxX;
    }

    public int getWorkBoxY() {
        return this.workBoxY;
    }

    public int getWorkBoxZ() {
        return this.workBoxZ;
    }

    public int getWorkBoxType() {
        return this.workBoxType;
    }

    public boolean isEmployed() {
        return this.workBuildingId != null && !this.workType.isEmpty();
    }

    /**
     * 渲染用：手上是否有"活计"（职业/工作箱派遣）。对应原版市民 {@code holding}
     * 非空时 {@code RenderEntityFolk:117-122} 把右臂摆成持物姿态。
     * 主树无独立工具物品，以"有职业或在岗"等价表达。
     */
    public boolean hasActiveWork() {
        return this.isEmployed() || this.workBoxType >= 0;
    }

    public boolean hasHome() {
        return this.homeBuildingId != null;
    }

    public NpcState getState() {
        return this.state == null ? NpcState.WANDER : this.state;
    }

    /** 当前状态中文（界面/聊天展示）。 */
    public String getStateLabel() {
        return getState().label;
    }}
