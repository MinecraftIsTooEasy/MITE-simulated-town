package com.trhsy.sim.entity;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.npc.NpcData;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.packets.C2SOpenFolkGui;
import net.minecraft.EntityCreature;
import net.minecraft.EntityPlayer;
import net.minecraft.IAnimals;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import net.minecraft.Packet24MobSpawn;
import net.minecraft.World;

import java.util.UUID;

/**
 * 模拟城市市民实体。
 *
 * <p>对应原版 {@code com.trhsy.sim.entity.EntityNpc}（387 行，继承 {@code EntityCreature}）。
 * 本类目前只实现**最小可用形态**：能生成、能被 {@link NpcRegistry} 找到、能随 MC 存档保存位置。
 * 状态机（饥饿/技能/职业/睡眠）与 AI 任务将在后续阶段叠加。
 *
 * <h3>两个 MITE 特有的坑（已实测）</h3>
 * <ul>
 *   <li>实体更新方法编译期名为 {@code onUpdate()}。
 *       <b>注意</b>：CFR 反编译源码里显示为 {@code onUpdate_()}（带下划线），
 *       但那是反编译产物的命名，**编译期以 remapped jar 为准**（用 {@code javap} 核对）。</li>
 *   <li>实体 NBT 覆写点是 {@code writeToNBT} / {@code readFromNBT}，
 *       不是 1.12.2 的 {@code writeEntityToNBT} / {@code readEntityFromNBT}</li>
 * </ul>
 *
 * <h3>⚠⚠ 必须 implements IAnimals，否则客户端永远看不到市民（2026-10-06 核心坑）</h3>
 * <p>{@code EntityTrackerEntry.getSpawnPacket()}（MITE 源码 344-457 行）的结构是：
 * <pre>
 *   if (!(entity instanceof IAnimals) &amp;&amp; !(entity instanceof EntityDragon)) {
 *       // 一长串硬编码的原生实体类型（EntityItem/Boat/Minecart/Fireball/...）
 *       throw new IllegalArgumentException("Don't know how to add " + class + "!");
 *   }
 *   if (entity instanceof EntityLiving) {
 *       return new Packet24MobSpawn(...);   // ← 活体生物走这里
 *   }
 * </pre>
 * 也就是说：<b>实体只有实现 {@link IAnimals} 才会绕开那个 throw、走到
 * {@code Packet24MobSpawn} 分支</b>。而 {@code IAnimals} 是空标记接口，MITE 里仅
 * {@code EntityAmbientCreature / EntityAnimal / EntityGolem / EntityWaterMob} 实现它。
 * {@code EntityNpc extends EntityCreature}（不是 {@code EntityAnimal}）→ 默认<b>不</b>实现
 * {@code IAnimals} → {@code getSpawnPacket()} 直接抛异常 → <b>spawn 包发不出去</b>，
 * 客户端永远没有该实体（表现：服务端日志"已把 N 个市民实体绑回数据层"、
 * 区块存档里也有 {@code sim:npc}，但玩家就是看不见，且客户端连
 * {@code RenderNpc.getEntityTexture} 都不会被调用）。
 * <p>修复就是加上 {@code implements IAnimals}（空接口，无方法要实现）。</p>
 *
 * <p>自定义 NBT 键一律加 {@code sim$} 前缀，避免与原版/其他模组的键冲突。
 */
public class EntityNpc extends EntityCreature implements IAnimals {

    /** 名 */
    private String forename = "";
    /** 姓 */
    private String surname = "";

    /** 对应的权威数据（状态机在它里面跑）。 */
    private NpcData data;

    /**
     * 权威市民 id（= {@link NpcData#getId()}），也是 {@code SimWorldData.npcs()} 的 key。
     *
     * <p>它跨重载稳定：存档里记的是它（{@code sim$npcid}）。实体一旦生成/反序列化就把自
     * 己的 {@code npcId} 记下来，以便在城市数据载入后把实体重新绑回对应的 {@link NpcData}
     * ——「实体反序列化」可能早于「城市数据载入」，那时回查会落空，必须靠这个 id 事后补绑。</p>
     */
    private UUID npcId;

    /** 外观皮肤文件名（相对 {@code assets/sim/textures/skins/}）。 */
    private String skinName = "default.png";

    /** 每种性别的外观数量（原版 {@code assets/sim/skins/} 下 male0~64 / female0~64）。 */
    private static final int SKINS_PER_GENDER = 65;

    // ------------------------------------------------------------ DataWatcher 通道
    //
    // ⚠⚠ MITE 的 {@code Packet24MobSpawn} **不携带 NBT**（2026-10-06 源码实证：只有
    // entity_id/type/坐标/朝向 + DataWatcher 元数据 + is_decoy，构造时调
    // {@code onSendToClient(this)} 钩子）。因此自定义数据（名字/皮肤）**唯一**的传输途径
    // 就是 DataWatcher——服务端 {@code addObject}/{@code updateObject}，客户端在
    // {@code onSendToClient} 里读出来。
    //
    // 此前本类完全没往 DataWatcher 写名字/皮肤 ⇒ 客户端实体只能拿到默认值
    // ⇒ 表现即用户反馈的"市民全部无名 + 全部同一张（default.png/僵尸脸）皮肤"。
    //
    // 占用 ID：实体继承链已用 Entity(0,1) + EntityLiving(10=名字,11=名字显示开关)，
    // 故取 20/21/22 安全。DataWatcher.writeWatchableObjects 会写出**所有**对象，
    // 因此只要在生成前赋值，生成包必带。
    /** DataWatcher：名。 */
    private static final int DW_FORENAME = 20;
    /** DataWatcher：姓。 */
    private static final int DW_SURNAME = 21;
    /** DataWatcher：皮肤文件名。 */
    private static final int DW_SKIN = 22;

    // ------------------------------------------------------------ 头顶显示数据（原版 NpcIdentity）
    // 原版 1.12.2 由 PacketReturnHireableFolks 每 1 秒全量广播 NpcIdentity 的 11 个字段，
    // 客户端 RenderEntityFolk 按 UUID 查缓存后画 6 行文字。本树走 1.6.4 的 DataWatcher：
    // 同样每秒刷新一次，但只发变化的实体、不需要新增网络包与客户端缓存。
    // ID 20/21/22 已占，继承链用到 11，故 23~29 安全（DataWatcher 上限 31）。
    private static final int DW_STATUS = 23;
    private static final int DW_JOB = 24;
    private static final int DW_HOUSE = 25;
    private static final int DW_RELATION = 26;
    private static final int DW_HUNGER = 27;
    private static final int DW_AGE = 28;
    private static final int DW_MATURITY = 29;
    /** 原版 {@code folk.holding} 手持物 itemID（-1=空手）。 */
    private static final int DW_HOLDING = 30;

    /** 服务端：上一次写入的显示数据签名，避免每秒都打元数据包。 */
    private String lastDisplaySignature = "";

    /** 外观随机源（服务端命名流程用；不用 {@code Random} 现场 new，避免每次调用都换种子）。 */
    private static final java.util.Random RANDOM = new java.util.Random();

    /** 当前状态中文（由 NpcData 的有限状态机写入，界面/调试用）。 */
    public String status = "闲逛";

    public EntityNpc(World world) {
        super(world);
        // 与玩家一致的身形
        this.setSize(0.6F, 1.8F);
        // 原版 EntityNpc 构造/AI 里 setEnterDoors(true)+setCanSwim(true)（源 :70-71/87-88/106-107）。
        // 主树靠 NpcData.openGatesTowards 主动开栅栏门；这里再打开原版门通行开关做兜底，
        // 避免 PathFinder.func_82565_a():235 把带门的路径整段判死。
        if (this.getNavigator() != null) {
            this.getNavigator().setEnterDoors(true);
        }
        // 客户端的实体只是渲染壳（由 Packet23VehicleSpawn 重建），不建数据层、不登记，
        // 也绝不调用 getUniqueID()——MITE 对"尚未分配 UUID"的实体会刷 ERROR 日志。
        if (world != null && !world.isRemote) {
            // silent getter：构造期实体往往还没有 UUID，返回 null 时 NpcData 会自己生成一个。
            this.data = new NpcData(this.getUniqueIDSilent());
            this.npcId = this.data.getId();
            this.data.setEntity(this);
            NpcRegistry.register(this);
        } else {
            this.data = new NpcData(null);
            this.npcId = this.data.getId();
        }
    }

    // ------------------------------------------------------------ DataWatcher 身份传输

    /**
     * 注册自定义身份通道：名 / 姓 / 皮肤。
     *
     * <p>⚠ MITE 的 {@code Packet24MobSpawn} 不携带 NBT，客户端唯一能拿到自定义数据的途径就是
     * DataWatcher。{@code addObject} 的 ID 必须与继承链上已占用的错开：{@code Entity}(0,1) +
     * {@code EntityLivingBase}(6,7,8,9) + {@code EntityLiving}(10,11)，故取 20/21/22（已用源码实证空闲）。</p>
     */
    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DW_FORENAME, "");
        this.dataWatcher.addObject(DW_SURNAME, "");
        this.dataWatcher.addObject(DW_SKIN, "default.png");
        // 头顶六行 + 成年判定（原版 NpcIdentity 的对应字段）
        this.dataWatcher.addObject(DW_STATUS, "闲逛");
        this.dataWatcher.addObject(DW_JOB, com.trhsy.sim.npc.SimNpcText.UNEMPLOYED);
        this.dataWatcher.addObject(DW_HOUSE, com.trhsy.sim.npc.SimNpcText.HOMELESS);
        this.dataWatcher.addObject(DW_RELATION, com.trhsy.sim.npc.SimNpcText.SINGLE);
        this.dataWatcher.addObject(DW_HUNGER, com.trhsy.sim.npc.SimNpcText.HUNGER_FULL);
        this.dataWatcher.addObject(DW_AGE, Integer.valueOf(com.trhsy.sim.npc.SimNpcText.MATURITY_AGE));
        this.dataWatcher.addObject(DW_MATURITY, Integer.valueOf(com.trhsy.sim.npc.SimNpcText.MATURITY_AGE));
        this.dataWatcher.addObject(DW_HOLDING, Integer.valueOf(-1));
    }

    /**
     * 服务端：把当前名/姓/皮肤写进 DataWatcher（生成包会原样带出去）。
     * 客户端调用被 {@code isRemote} 分支挡住，无副作用。
     */
    private void syncIdentityToDW() {
        if (this.worldObj != null && !this.worldObj.isRemote) {
            this.dataWatcher.updateObject(DW_FORENAME, this.forename == null ? "" : this.forename);
            this.dataWatcher.updateObject(DW_SURNAME, this.surname == null ? "" : this.surname);
            this.dataWatcher.updateObject(DW_SKIN, this.skinName == null ? "default.png" : this.skinName);
        }
    }

    /**
     * 服务端：把市民的显示数据写进 DataWatcher（对应原版每秒一次的
     * {@code PacketReturnHireableFolks} 全量同步）。
     *
     * <p>由 {@code NpcData.onUpdate()} 每秒调用一次；用签名比对，只有字段真的变了才
     * {@code updateObject}，避免每实体每秒都产生 {@code Packet40EntityMetadata}。</p>
     */
    public void syncDisplayFrom(NpcData data) {
        if (data == null || this.worldObj == null || this.worldObj.isRemote) {
            return;
        }
        String sig = data.displaySignature();
        if (sig.equals(this.lastDisplaySignature)) {
            return;
        }
        this.lastDisplaySignature = sig;
        this.status = data.getStatusText();
        this.dataWatcher.updateObject(DW_STATUS, safe(data.getStatusText()));
        this.dataWatcher.updateObject(DW_JOB, safe(data.getJobTitle()));
        this.dataWatcher.updateObject(DW_HOUSE, safe(data.getHousingStatus()));
        this.dataWatcher.updateObject(DW_RELATION, safe(data.getRelationshipStatus()));
        this.dataWatcher.updateObject(DW_HUNGER, safe(data.getHungerText()));
        this.dataWatcher.updateObject(DW_AGE, Integer.valueOf(data.getAge()));
        this.dataWatcher.updateObject(DW_MATURITY, Integer.valueOf(data.getMaturityAge()));
        this.dataWatcher.updateObject(DW_HOLDING, Integer.valueOf(
                com.trhsy.sim.npc.SimNpcText.holdingFor(data.getJobTitle(), data.getWorkBoxType())));
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    // 客户端渲染器直接按 DataWatcher 读（原版是查 ModSimClientLoader 的 NpcIdentity 缓存）。
    // 全部带兜底：旧存档实体 / 生成包尚未刷新元数据时不会抛异常导致渲染崩溃。
    public String displayStatus() {
        return dwString(DW_STATUS, "闲逛");
    }

    public String displayJob() {
        return dwString(DW_JOB, com.trhsy.sim.npc.SimNpcText.UNEMPLOYED);
    }

    public String displayHouse() {
        return dwString(DW_HOUSE, com.trhsy.sim.npc.SimNpcText.HOMELESS);
    }

    public String displayRelation() {
        return dwString(DW_RELATION, com.trhsy.sim.npc.SimNpcText.SINGLE);
    }

    public String displayHunger() {
        return dwString(DW_HUNGER, com.trhsy.sim.npc.SimNpcText.HUNGER_FULL);
    }

    public int displayAge() {
        try {
            return this.dataWatcher.getWatchableObjectInt(DW_AGE);
        } catch (Throwable ignored) {
            return com.trhsy.sim.npc.SimNpcText.MATURITY_AGE;
        }
    }

    public int displayMaturityAge() {
        try {
            return this.dataWatcher.getWatchableObjectInt(DW_MATURITY);
        } catch (Throwable ignored) {
            return com.trhsy.sim.npc.SimNpcText.MATURITY_AGE;
        }
    }

    public int displayHolding() {
        try {
            return this.dataWatcher.getWatchableObjectInt(DW_HOLDING);
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private String dwString(int id, String fallback) {
        try {
            String s = this.dataWatcher.getWatchableObjectString(id);
            return s == null || s.isEmpty() ? fallback : s;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    /**
     * 客户端 / 服务端双侧钩子（MITE 源码实证：{@code Packet24MobSpawn} 构造时、以及
     * {@code NetClientHandler.handleMobSpawn} 用包的元数据刷新 DataWatcher 后，都会调它）：
     * <ul>
     *   <li>服务端：生成包构造前触发，确保 DataWatcher 是最新值（兜底任何漏更新的时机）；</li>
     *   <li>客户端：此时 DataWatcher 已被包的元数据刷新，从这里把名/姓/皮肤读回实体字段，
     *       供渲染（{@code RenderNpc.getEntityTexture}）、头顶名、死亡消息使用。</li>
     * </ul>
     */
    @Override
    public void onSendToClient(Packet24MobSpawn packet) {
        if (this.worldObj != null && this.worldObj.isRemote) {
            try {
                String fn = this.dataWatcher.getWatchableObjectString(DW_FORENAME);
                String sn = this.dataWatcher.getWatchableObjectString(DW_SURNAME);
                String sk = this.dataWatcher.getWatchableObjectString(DW_SKIN);
                if (fn != null) {
                    this.forename = fn;
                }
                if (sn != null) {
                    this.surname = sn;
                }
                if (sk != null) {
                    this.setSkinName(sk);
                }
            } catch (Throwable t) {
                SimMod.LOGGER.warn("[Sim] 客户端解析市民身份(DataWatcher)失败: {}", t.toString());
            }
        } else {
            this.syncIdentityToDW();
            // 生成包也带上一次完整的头顶数据（之后由 NpcData 每秒推进）
            this.syncDisplayFrom(this.data);
        }
    }

    /** 按性别生成一张随机皮肤文件名（供数据层补皮肤 / 读档修复用）。 */
    public static String generateSkinName(int gender, java.util.Random r) {
        String prefix = gender == 1 ? "female" : "male";
        int idx = r.nextInt(SKINS_PER_GENDER);
        return prefix + idx + ".png";
    }

    /**
     * MITE 1.6.4 的 {@code EntityLivingBase.getAIMoveSpeed():1860-1862} 是
     * {@code isAIEnabled() ? landMovementFactor : 0.1F}。本类此前未覆写，默认
     * {@code false}（{@code EntityLiving:692}），导致：
     * <ul>
     *   <li>寻路 {@code MoveHelper} 算出的 {@code landMovementFactor} 被忽略，市民恒用 0.1 的固定速度；</li>
     *   <li>{@code EntityLiving.onLivingUpdate():2118-2120} 的 AI 分支不跑，移动/摆臂驱动错位。</li>
     * </ul>
     * 原版 {@code EntityNpc.initEntityAI():117-132} 启用了完整 AI（含步行/开门）。这里同样打开 AI 开关，
     * 让 PathNavigate 的速度真正生效、摆腿动画 ({@code limbSwing}, EntityLivingBase:1844-1853) 随位移驱动。
     */
    @Override
    protected boolean isAIEnabled() {
        return true;
    }

    /**
     * 右键市民：客户端发 C2S 请求，服务端组装 GuiFolk 展示数据推回（对齐原版
     * {@code EntityNpc.rightClickMouse} → {@code PacketOpenFolkGui}）。
     *
     * <p>只拦截客户端右键；服务端侧返回 false 让原版交互流程继续（不消费）。</p>
     */
    @Override
    public boolean onEntityRightClicked(EntityPlayer player, ItemStack itemStack) {
        if (this.worldObj != null && this.worldObj.isRemote) {
            SimNetwork.sendToServer(new C2SOpenFolkGui(this.entityId));
            return true;
        }
        return false;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        // 分级节拍：tick → 秒 → 分钟（见 NpcData 的说明）
        if (this.data != null) {
            this.data.onUpdate();
        }
    }

    @Override
    public void setDead() {
        // 仅服务端改权威数据（客户端实体只是渲染壳，改了会污染本地副本）
        if (this.data != null && this.worldObj != null && !this.worldObj.isRemote) {
            this.data.setDead(true);
            this.data.releaseFromBuildings();
        }
        NpcRegistry.unregister(this);
        super.setDead();
    }

    /**
     * 市民不会被自然刷新移除（否则建筑里的居民会凭空消失）。
     */
    @Override
    protected boolean canDespawn() {
        return false;
    }

    // 注意：市民**保留**掉落伤害（不覆写 Entity.fall）。
    // 防摔死改由两条更合理的途径解决：
    //   ① 生成时落到最近的实体方块上（见 SimCommandHandler.findStandY）；
    //   ② 寻路 AI 加"悬崖保护"（见 NpcData.guardCliff）。
    // 用户明确要求：不能取消市民的摔落伤害。

    /**
     * 市民的显示名（用于死亡消息等）：返回"名 姓"，与玩家死亡消息同格式。
     *
     * <p>原版 {@code DamageSource.getDeathMessage()} 会取受害者 {@code getEntityName()} 填进
     * {@code death.attack.<类型>} 翻译键，所以覆写这里，死亡提示就会是
     * "§e玛丽 周 §f摔死了" 而不是裸实体键。</p>
     */
    @Override
    public String getEntityName() {
        String full = this.getFullName();
        return full == null || full.isEmpty() ? "市民" : full;
    }

    /**
     * 市民死亡时向全服广播死亡消息（与玩家死亡完全同格式，走原版
     * {@code DamageSource.getDeathMessage} + {@code ServerConfigurationManager.sendChatMsg}）。
     *
     * <p>用户要求：NPC 死亡必须在聊天栏（左下角）提示"xxx 如何死亡"，而不是只写日志。</p>
     */
    @Override
    public void onDeath(net.minecraft.DamageSource source) {
        if (this.worldObj != null && !this.worldObj.isRemote && source != null) {
            try {
                // 直接复用原版死亡消息（death.attack.<类型> + 受害者名 = getEntityName()），
                // 与玩家死亡完全同格式，客户端按自己的语言本地化。
                net.minecraft.ChatMessageComponent msg = source.getDeathMessage(this);
                net.minecraft.server.MinecraftServer server = net.minecraft.server.MinecraftServer.getServer();
                if (server != null && server.getConfigurationManager() != null && msg != null) {
                    server.getConfigurationManager().sendChatMsg(msg);
                }
            } catch (Throwable t) {
                SimMod.LOGGER.warn("[Sim] 广播市民死亡消息失败: {}", t.toString());
            }
        }
        super.onDeath(source);
    }

    /** 取对应的数据对象。 */
    public NpcData getData() {
        return this.data;
    }

    /** 权威市民 id（= {@link NpcData#getId()}，也是存档里 {@code npcs} 表的 key）。 */
    public UUID getNpcId() {
        return this.npcId;
    }

    /**
     * 把存档里的权威 {@link NpcData} 绑到本实体上。
     *
     * <p>由 {@code SimWorldData.bindLoadedNpcs()} 在城市数据载入后调用——用于补救
     * "实体反序列化早于城市数据载入"的顺序问题：那种情况下 {@code readFromNBT} 回查落空，
     * 实体会一直挂着一个"不在存档表里"的临时 NpcData，于是建筑列表/可雇佣列表都看不到它。</p>
     */
    public void attachData(NpcData data) {
        if (data == null) {
            return;
        }
        this.data = data;
        this.npcId = data.getId();
        data.setEntity(this);
        // 把数据层权威的名字/皮肤回填到实体——数据层才是身份真相源。
        // 重载后 rebuild 出来的实体字段默认是空（"" / default.png），若不回填：
        //   · 客户端经 DataWatcher 拿到的也是空 → 头顶名丢、渲染名变"无名市民"；
        //   · 服务端后续 syncFromEntity 还会把这份空名写回数据层，污染 city.dat（历史 bug 根源）。
        this.forename = data.getForename();
        this.surname = data.getSurname();
        if (data.getSkin() != null && !data.getSkin().isEmpty()) {
            this.setSkinName(data.getSkin());
        }
        this.syncIdentityToDW();
    }

    /** 外观皮肤文件名。 */
    public String getSkinName() {
        return this.skinName;
    }

    public void setSkinName(String skinName) {
        this.skinName = (skinName == null || skinName.isEmpty()) ? "default.png" : skinName;
        // 回写数据层：皮肤必须存在 city.dat 里，重载后才有身份（否则又全体回落 default.png）
        if (this.data != null && this.worldObj != null && !this.worldObj.isRemote) {
            this.data.setSkin(this.skinName);
        }
        this.syncIdentityToDW();
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setString("sim$forename", this.forename);
        tag.setString("sim$surname", this.surname);
        tag.setString("sim$skin", this.skinName);
        // 持久化数据层 id，便于跨重载把实体重新绑回已有的 NpcData（优先用权威 npcId）
        if (this.npcId != null) {
            tag.setString("sim$npcid", this.npcId.toString());
        } else if (this.data != null) {
            tag.setString("sim$npcid", this.data.getId().toString());
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        this.forename = tag.getString("sim$forename");
        this.surname = tag.getString("sim$surname");
        this.setSkinName(tag.getString("sim$skin"));

        // 跨重载重新绑回已有 NpcData（仅服务端需要；客户端是渲染幽灵，不做数据层绑定/登记）
        if (this.worldObj.isRemote) {
            return;
        }
        String savedId = tag.getString("sim$npcid");
        if (savedId != null && !savedId.isEmpty()) {
            try {
                UUID id = UUID.fromString(savedId);
                // 先把权威 id 记下来：即使此刻城市数据还没载入（回查落空），
                // 载入后 SimWorldData.bindLoadedNpcs() 也能靠它把实体补绑回去。
                this.npcId = id;
                NpcData existing = com.trhsy.sim.data.SimWorldData.npcs().get(id);
                if (existing != null) {
                    this.data = existing;
                    this.data.setEntity(this);
                }
            } catch (Exception ignored) {
                // id 损坏：保留构造器里新建的 NpcData
            }
        }
        // 反序列化后补登记（构造器里的登记发生在字段填充之前，且此时可能尚未入表）
        NpcRegistry.register(this);
    }

    // ------------------------------------------------------------ 姓名

    public String getForename() {
        return this.forename;
    }

    public String getSurname() {
        return this.surname;
    }

    public void setForename(String forename) {
        this.forename = forename == null ? "" : forename;
        this.syncIdentityToDW();
    }

    public void setSurname(String surname) {
        this.surname = surname == null ? "" : surname;
        this.syncIdentityToDW();
    }

    /** 全名，用于聊天提示与界面显示（顺序跟随姓名风格：英文「名 姓」、中文「姓 名」）。 */
    public String getFullName() {
        String full = com.trhsy.sim.npc.NpcNames.fullName(this.forename, this.surname,
                com.trhsy.sim.config.SimConfig.englishNpcNames());
        return full.isEmpty() ? "无名市民" : full;
    }

    public void setName(String forename, String surname) {
        setForename(forename);
        setSurname(surname);
        SimMod.LOGGER.debug("[Sim] 市民命名: {}", getFullName());
    }

    /**
     * 按性别分配一套随机外观（2026-10-05 新增）。
     *
     * <p>原版 1.12.2 的 {@code assets/sim/skins/} 下有 65 男（{@code male0}~{@code male64}）
     * + 65 女（{@code female0}~{@code female64}）共 130 张 64×32 皮肤。
     * 此前本移植从未调用它 ⇒ 所有市民共用 {@code default.png}
     * （那张图不是有效的玩家皮肤布局，视觉上是一片糊色块），
     * 表现即用户反馈的"市民不显示 + 无贴图"。</p>
     *
     * <p><b>调用时序铁律</b>：必须在 {@code NpcData.setGender(...)} <b>之后</b>调用，
     * 否则这里读到的仍是默认 gender=0，会把女性市民分配成男性外观。
     * 只在服务端命名流程里调一次，随后由 {@code sim$skin} 持久化，重载后保持不变。</p>
     */
    public void assignRandomSkin() {
        int gender = this.data == null ? 0 : this.data.getGender();
        this.setSkinName(generateSkinName(gender, RANDOM));
    }
}
