package com.trhsy.sim.npc;

import com.trhsy.sim.SimData;
import com.trhsy.sim.SimMod;
import com.trhsy.sim.config.SimConfig;
import com.trhsy.sim.data.SimWorldData;
import com.trhsy.sim.entity.EntityNpc;
import net.minecraft.EntityPlayer;
import net.minecraft.World;

import java.util.ArrayList;
import java.util.Random;

/**
 * 人口自然增长（按原版 1.12.2 sim 的 {@code checkAndSpawnNewNpc} 忠实移植，2026-11-07）。
 *
 * <h3>原版出处（反编译源码实证）</h3>
 * <ul>
 *   <li>{@code loader/SimmodeStart.java:651-670}：{@code serverSimModupdate} 每 100ms 跑一次，
 *       {@code manageNpcEntities(world)} 中
 *       {@code System.currentTimeMillis() - npcSpawnCheckTimer > 60000L}
 *       ⇒ <b>每现实 60 秒</b>调一次 {@code checkAndSpawnNewNpc(world)}。</li>
 *   <li>{@code SimmodeStart.java:613-630}：遍历全部市民，只要存在「存活 + 有实体 + 成年 + 无住宅」
 *       就 {@code spawnNew = false} 并 break；「已死亡/无实体 + 有住宅」则清掉住宅归属；
 *       全部通过才 {@code new NpcData(world, false)} 生成 <b>1 名</b>。</li>
 *   <li>{@code npcCode/NpcData.java:149-178}：新市民性别/皮肤随机，
 *       {@code this.age = this.race.maturity}（<b>直接成年</b>），创建实体、落在玩家附近安全位置、
 *       广播「XXX 刚刚进入该地区。」（{@code zh_cn.lang:252 container.sim.folk_data_just}）、存档并登记。</li>
 *   <li>{@code npcCode/race/RaceHuman.java:11} / {@code RaceOrc.java:11}：{@code maturity = 18}；
 *       RaceElf / RaceDarkElf 为 26。主树已实现 {@link SimRace} 四族，
 *       实际成年判定走 {@code NpcData.getMaturityAge()}；本类 {@link #ADULT_AGE} 仅作人族基准常量
 *       （由 {@code SimNpcText.MATURITY_AGE} 引用），新市民出生直接按 {@code data.getMaturityAge()} 成年。</li>
 * </ul>
 *
 * <h3>为什么不会无限刷人</h3>
 * <p>新市民默认无住宅 ⇒ 下一次 60 秒检查命中「成年 + 无住宅」而停止生成。
 * {@code NpcData.onMinute()} 每分钟让无家的成年人自动入住空房
 * （{@code BuildingManager.getEmptyHome()}）；只有玩家盖出新的空住宅、新生市民入住后，
 * 条件才重新满足 ⇒ 再生成 1 名。这就是原版「先有房、再长人」的节奏，天然防刷。</p>
 *
 * <h3>平台适配</h3>
 * <p>原版这段跑在 1.12.2 的 {@code serverSimModupdate}；MITE 1.6.4 移植把城市数据层放在
 * <b>服务端权威</b>，故挂在 {@code SimSaveScheduler.onServerTick}（fml142 由
 * {@code MinecraftServerMixin} 注入，主树由 RIC {@code ITickListener} 驱动），
 * 并补「城市已开启 / 非 remote / 有在线玩家」三个守卫。
 * 落点复用 {@code SimWorldData.findSafeSpawn}（绕玩家找可站立格），
 * 不复刻 1.12.2 的 {@code RandomPositionGenerator}——避免历史上实测过的悬空坠亡。</p>
 */
public final class SimPopulationGrowth {

    /** 原版 {@code npcSpawnCheckTimer} 的间隔：现实 60 秒。 */
    private static final long CHECK_INTERVAL_MS = 60000L;

    /** 成年阈值，见类注释（与 {@code NpcData.onMinute()} 的 18 岁判定保持一致）。 */
    public static final int ADULT_AGE = 18;

    /**
     * 人族寿命基准：原版按种族 {@code Race.lifespan} 判定（人类/兽人 110、精灵/暗精灵 250），
     * 见 {@code SimmodeStart.java:363/440/717}。主树已实现 {@link SimRace}，
     * 实际寿终判定走 {@code NpcData.getLifespanAge()}（见 {@code SimNpcLifecycle.onNewDay}），
     * 本常量仅留作人族基准口径记录、不再参与运行期判定。
     */
    public static final int LIFESPAN_AGE = 110;

    private static final Random RANDOM = new Random();

    /** 上次检查的现实时间戳；0 表示尚未建基线。 */
    private static long lastCheckMs = 0L;
    /** 上次检查所在世界的弱标识（identityHashCode）：切档 / 退出重进时重建基线。
     *  ⚠ 不直接持有 World 引用——静态强引用会把退出的旧世界一直钉在内存里。 */
    private static int lastWorldIdentity = 0;

    private SimPopulationGrowth() {
    }

    /** 服务端每 tick 调用（由 {@code SimSaveScheduler.onServerTick} 转发）。 */
    public static void onServerTick(World world) {
        if (!SimData.running || world == null || world.isRemote) {
            return;
        }
        if (world.playerEntities == null || world.playerEntities.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        int worldId = System.identityHashCode(world);
        if (lastWorldIdentity != worldId || lastCheckMs == 0L) {
            // 首拍 / 切档：只建基线，不检查（与每日收支提示同一套时序策略）
            lastWorldIdentity = worldId;
            lastCheckMs = now;
            return;
        }
        if (now - lastCheckMs < CHECK_INTERVAL_MS) {
            return;
        }
        lastCheckMs = now;
        try {
            checkAndSpawnNewNpc(world);
        } catch (Throwable t) {
            SimMod.LOGGER.warn("[Sim] 人口增长检查异常（不影响游戏）", t);
        }
    }

    /** 切档 / 重进世界时可由外部显式重置（内部也会按 world 实例自动重建基线）。 */
    public static void reset() {
        lastCheckMs = 0L;
        lastWorldIdentity = 0;
    }

    /** 原版 {@code SimmodeStart.checkAndSpawnNewNpc} 等价实现。 */
    private static void checkAndSpawnNewNpc(World world) {
        // D7：原版 ConfigLoader.populationLimit（0=不限）。达到上限后不再自然生成。
        int limit = com.trhsy.sim.config.SimConfig.populationLimit();
        if (limit > 0) {
            int alive = 0;
            for (NpcData npc : SimWorldData.npcs().values()) {
                if (npc != null && !npc.isDead()) {
                    alive++;
                }
            }
            if (alive >= limit) {
                SimMod.LOGGER.info("[Sim] 人口 {} 已达上限 {}，本轮不生成新市民", alive, limit);
                return;
            }
        }
        boolean spawnNew = true;
        for (NpcData npc : new ArrayList<>(SimWorldData.npcs().values())) {
            if (!npc.isDead() && npc.getEntity() != null) {
                if (npc.getHomeBuildingId() == null && npc.getAge() >= npc.getMaturityAge()) {
                    spawnNew = false;
                    SimMod.LOGGER.info("[Sim] 市民 {} 已成年但无住宅，本轮不生成新市民", npc.getFullName());
                    break;
                }
            } else if (npc.getHomeBuildingId() != null) {
                // 原版：home.occupants.remove(npc); npc.home = null
                npc.evict();
            }
        }
        if (!spawnNew) {
            return;
        }
        SimMod.LOGGER.info("[Sim] 所有成年市民均有住宅，生成 1 名新市民");
        spawnAdultNpc(world);
    }

    /** 原版 {@code new NpcData(world, false)} 等价实现：一名成年市民 + 实体 + 登记存档 + 全服广播。 */
    private static void spawnAdultNpc(World world) {
        // 人口增长由服务端 tick 驱动，玩家可能全部下线：playerEntities 为空时
        // 直接 get(0) 会抛 IndexOutOfBounds 并打断后续 tick。无玩家则本轮不生成。
        if (world.playerEntities == null || world.playerEntities.isEmpty()) {
            return;
        }
        Object first = world.playerEntities.get(0);
        if (!(first instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) first;

        EntityNpc npc = new EntityNpc(world);
        NpcData data = npc.getData();
        if (data == null) {
            return;
        }

        int gender = RANDOM.nextInt(2);
        boolean englishNames = SimConfig.englishNpcNames();
        // 性别必须先落到数据层：assignRandomSkin() 读的是 data.getGender()
        data.setGender(gender);
        // 原版 this.age = this.race.maturity —— 新市民按种族直接成年，不生成婴儿
        data.setAge(data.getMaturityAge());

        // 落点绕玩家找可站立格（绝不悬空，见 /sim spawn 的实测踩坑记录）
        double[] spot = SimWorldData.findSafeSpawn(world, player.posX, player.posY, player.posZ, 0);
        npc.setPosition(spot[0], spot[1], spot[2]);
        npc.fallDistance = 0.0F;

        npc.setName(NpcNames.forename(gender, englishNames, RANDOM),
                NpcNames.surname(englishNames, RANDOM));
        // ⚠ MITE Packet24MobSpawn 不携带 NBT，名字/皮肤必须在 spawn 前赋值并同步 DataWatcher
        npc.assignRandomSkin();
        world.spawnEntityInWorld(npc);

        data.setForename(npc.getForename());
        data.setSurname(npc.getSurname());
        data.setSkin(npc.getSkinName());
        SimWorldData.npcs().put(data.getId(), data);
        SimWorldData.markDirty();

        // 原版 ModSimLoader.sendChat(name + "刚刚进入该地区。")：全服广播
        String msg = "§a[模拟城市] §f" + data.getFullName() + " 刚刚进入该地区。";
        for (Object o : world.playerEntities) {
            if (o instanceof EntityPlayer) {
                ((EntityPlayer) o).addChatMessage(msg);
            }
        }
        SimMod.LOGGER.info("[Sim] 新市民 {} 已生成并登记（当前市民 {} 人）",
                data.getFullName(), SimWorldData.npcs().size());
    }

    /**
     * 生育新生儿（原版 {@code NpcData(World, mother, father)} 等价实现）：
     * 婴儿年龄 0、随父姓、登记与父母的双向血缘（孩子→父母 PARENT，父母→孩子 CHILD），
     * 入住母亲住宅，落点在母亲身旁。不受人口上限约束（原版 populationLimit 只管自然生成）。
     *
     * @return 1=成功，0=失败（无玩家 / 母亲无实体 / 无住宅）
     */
    public static int spawnChildNpc(World world, NpcData mother, NpcData father) {
        if (world == null || world.isRemote || mother == null || mother.getEntity() == null) {
            return 0;
        }
        if (mother.getHomeBuildingId() == null) {
            return 0;
        }
        EntityNpc baby = new EntityNpc(world);
        NpcData data = baby.getData();
        if (data == null) {
            return 0;
        }
        int gender = RANDOM.nextInt(2);
        boolean englishNames = SimConfig.englishNpcNames();
        data.setGender(gender);
        data.setAge(0); // 原版新生儿 age=0
        // 原版 NpcData(World, mother, father):225：种族随机继承父或母一方
        SimRace parentRace = RANDOM.nextBoolean() ? mother.getRace()
                : (father == null ? mother.getRace() : father.getRace());
        data.setRace(parentRace);
        // 落点在母亲身旁（必可站立，避免悬空）
        EntityNpc motherEntity = mother.getEntity();
        double[] spot = SimWorldData.findSafeSpawn(world, motherEntity.posX, motherEntity.posY,
                motherEntity.posZ, 0);
        baby.setPosition(spot[0], spot[1], spot[2]);
        baby.fallDistance = 0.0F;
        // 随父姓（原版 surname = father.surname；父可能为 null 则随母姓）
        String surname = father != null ? father.getSurname() : mother.getSurname();
        baby.setName(NpcNames.forename(gender, englishNames, RANDOM), surname);
        baby.assignRandomSkin();
        world.spawnEntityInWorld(baby);
        data.setForename(baby.getForename());
        data.setSurname(baby.getSurname());
        data.setSkin(baby.getSkinName());

        // 血缘：原版 assignFamilyMembers → assignRelationshipsFromParent(mother/father)
        // 建立完整亲属网（父母/兄弟姐妹/叔姑/祖父母/表亲/远亲），非仅父母两代。
        assignRelativesFromParent(data, mother);
        if (father != null) {
            assignRelativesFromParent(data, father);
        }
        // 入住母亲住宅（原版 home = mother.home，直接加 occupant）
        com.trhsy.sim.building.SimBuilding home =
                com.trhsy.sim.building.BuildingManager.getById(mother.getHomeBuildingId());
        data.assignHome(home);

        SimWorldData.npcs().put(data.getId(), data);
        SimWorldData.markDirty();
        com.trhsy.sim.audio.SimSounds.play(world, spot[0], spot[1], spot[2],
                com.trhsy.sim.audio.SimSounds.BIRTH, 1.0F, 1.0F);
        SimMod.LOGGER.info("[Sim] 新生儿 {} 出生（父={} 母={} 当前市民 {} 人）",
                data.getFullName(), father == null ? "?" : father.getFullName(),
                mother.getFullName(), SimWorldData.npcs().size());
        return 1;
    }

    /**
     * 新生儿从父/母一方继承完整亲属网（忠实原版 {@code NpcData.assignRelationshipsFromParent:253-297}）。
     * 血缘关系均双向建立：孩子一条、对方一条。addRelationship 对非 UNRELATED 是单向的，故此处显式成对添加。
     */
    private static void assignRelativesFromParent(NpcData child, NpcData parent) {
        if (child == null || parent == null) {
            return;
        }
        link(child, parent, SimFamily.Type.PARENT, parent, child, SimFamily.Type.CHILD);
        for (SimRelationship rel : parent.getRelationships()) {
            SimFamily.Type pt = rel.getFamilyType();
            if (pt == SimFamily.Type.EXTENDED || pt == SimFamily.Type.GRANDCHILD
                    || pt == SimFamily.Type.GRANDPARENT || pt == SimFamily.Type.PARENTSIBLING
                    || pt == SimFamily.Type.SPOUSE) {
                // SPOUSE 是另一位家长：由 assignRelativesFromParent(另一位) 开头建 PARENT/CHILD。
                // 本树用 Map 每对方仅存一条关系，这里必须跳过，否则 EXTENDED 会占位挤掉 PARENT。
                continue;
            }
            NpcData other = SimWorldData.npcs().get(rel.getOther());
            if (other == null || other.getId().equals(child.getId())) {
                continue;
            }
            switch (pt) {
                case CHILD: // 父母的其它孩子 → 兄弟姐妹
                    if (child.getRelationshipWith(other.getId()) == null) {
                        link(child, other, SimFamily.Type.SIBLING, other, child, SimFamily.Type.SIBLING);
                    }
                    break;
                case SIBLING: // 父母的兄弟姐妹 → 叔姑 / 侄
                    if (child.getRelationshipWith(other.getId()) == null) {
                        link(child, other, SimFamily.Type.PARENTSIBLING,
                                other, child, SimFamily.Type.SIBLINGCHILD);
                    }
                    break;
                case SIBLINGCHILD: // 父母兄弟姐妹的孩子 → 表亲
                    if (child.getRelationshipWith(other.getId()) == null) {
                        link(child, other, SimFamily.Type.COUSIN, other, child, SimFamily.Type.COUSIN);
                    }
                    break;
                case PARENT: // 父母的父母 → 祖父母 / 孙
                    if (child.getRelationshipWith(other.getId()) == null) {
                        link(child, other, SimFamily.Type.GRANDPARENT,
                                other, child, SimFamily.Type.GRANDCHILD);
                    }
                    break;
                default:
                    break;
            }
            // 原版末尾：仍未建立关系的远亲 → EXTENDED
            if (child.getRelationshipWith(other.getId()) == null) {
                link(child, other, SimFamily.Type.EXTENDED, other, child, SimFamily.Type.EXTENDED);
            }
        }
    }

    /** 建立一条双向血缘关系（a→b 与 b→a 各一条）。 */
    private static void link(NpcData a, NpcData b, SimFamily.Type ab,
                             NpcData x, NpcData y, SimFamily.Type xy) {
        a.addRelationship(b.getId(), ab);
        x.addRelationship(y.getId(), xy);
    }
}
