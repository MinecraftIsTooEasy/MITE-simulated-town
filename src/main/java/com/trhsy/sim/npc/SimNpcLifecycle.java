package com.trhsy.sim.npc;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.data.SimWorldData;
import net.minecraft.World;

/**
 * 跨游戏日的市民日程推进。
 *
 * <h3>源码依据（1.12.2 原版反编译）</h3>
 * <ul>
 *   <li>{@code loader/SimmodeStart.java:331-339}：新的一天对全体市民
 *       {@code hunger--}（0~10 制），{@code hunger < 0} 时挨饿掉血 1.0、{@code hunger == 0}
 *       时记名；{@code :373-378} 把挨饿市民名字拼起来，用
 *       {@code container.sim.main_is_VERY} 发全服警告；</li>
 *   <li>{@code loader/SimmodeStart.java:344-353} / {@code :424-429}：
 *       每 {@code dayOfWeek} 周期的固定日给市民 {@code age++}
 *       （儿童每周两次、成人每周一次，第 6 天）。</li>
 *   <li>{@code loader/ModSimLoader.java:156-160}：白天 =
 *       {@code worldTime % 24000 <= 11999}，市民只在白天上班。</li>
 * </ul>
 *
 * <p>本类由 {@code SimSaveScheduler.checkDailyIncome} 在检测到
 * {@code world.getDayOfWorld()} 自增（自然天亮或睡觉快进都覆盖）时调用，
 * 与「每日收支汇总」同一个日界，不会产生第二套计时。</p>
 */
public final class SimNpcLifecycle {

    private SimNpcLifecycle() {
    }

    /**
     * 新的一天：全体市民饥饿 -10（0~100 制，等价于原版 -1）、
     * 按星期推进年龄（成年每周六 +1、未成年周三/周六各 +1，
     * 原版 {@code SimmodeStart.java:344-353}），并立即刷新头顶显示数据。
     *
     * <p>睡觉快进可能一次跨多天：星期/天数在 {@code SimSaveScheduler} 里已按差值补推，
     * 这里必须按同样的天数逐日补推市民日程，否则「星期过了 3 天、市民只饿了一次／
     * 成长日判定只看最后一天」会与 HUD 和存档口径脱节。收租仍按一次日界结算
     * （原版收租由 {@code rentalsTimer} 真实时间驱动，不因睡觉快进而翻倍）。</p>
     *
     * @param day             当前世界天数（用于日志与收租提示）
     * @param daysPassed      本次跨过的天数（白天自然过夜为 1）
     * @param startDayOfWeek  跨日前一天的星期（推进前的 {@code SimData.dayOfWeek}）
     */
    public static void onNewDay(World world, int day, int daysPassed, int startDayOfWeek) {
        if (world == null || world.isRemote) {
            return;
        }
        int days = Math.max(1, daysPassed);
        // 成长日只在日志里汇总一次，不按市民重复拼（每个市民的年龄推进各自判定）。
        StringBuilder growthNote = new StringBuilder();
        for (int d = 0; d < days; d++) {
            int dow = (startDayOfWeek + d + 1) % 7;
            if (dow == 6) {
                growthNote.append("（第 ").append(d + 1).append(" 天：全员成长）");
            } else if (dow == 3) {
                growthNote.append("（第 ").append(d + 1).append(" 天：未成年成长）");
            }
        }
        int n = 0;
        // 原版 SimmodeStart.java:332/373-378：把 hunger==0 的市民名字拼起来，
        // 日界末尾用 container.sim.main_is_VERY 发全服聊天警告。
        StringBuilder starving = new StringBuilder();
        for (NpcData npc : SimWorldData.npcs().values()) {
            if (npc == null || npc.isDead()) {
                continue;
            }
            // 逐日推进：每天用当天的星期判定成长日（周日 6 / 周三 3），
            // 这样跨多天时周日、周三各成长一次，不会只按最后一天算。
            // ⚠ 原版 SimmodeStart.java:285-291 先把 dayOfWeek 推进到新的一天，
            // :347-354 才用「推进后的值」判定成长。startDayOfWeek 是推进前的星期，
            // 故第 d 天（d 从 0 起）对应的星期是 startDayOfWeek + d + 1，不能漏掉这个 +1，
            // 否则市民成长日会比 HUD 显示的星期整整晚一天（原版对照实证）。
            int ageBefore = npc.getAge();
            boolean diedOfOldAge = false;
            for (int d = 0; d < days; d++) {
                int dow = (startDayOfWeek + d + 1) % 7;
                npc.onNewDay(dow);
                // 原版 SimmodeStart.java:363/440/717：age >= lifespan 时每个日界 1/10
                // 概率寿终，先广播 main_is_old 再 attackEntityFrom(STARVE, 999)。
                // 主树无种族系统，统一取人类寿命 LIFESPAN_AGE=110。创造模式跳过——
                // 与收租/饥饿一致：创造模式下城市不结算消耗，市民也不应自然死亡。
                if (npc.getAge() >= SimPopulationGrowth.LIFESPAN_AGE
                        && com.trhsy.sim.SimData.gameMode != com.trhsy.sim.SimData.MODE_CREATIVE
                        && new java.util.Random().nextInt(10) == 5) {
                    String msg = "§7[模拟城市] §f" + npc.getFullName()
                            + net.minecraft.I18n.getString("container.sim.main_is_old");
                    if (world.playerEntities != null) {
                        for (Object o : world.playerEntities) {
                            if (o instanceof net.minecraft.EntityPlayer) {
                                ((net.minecraft.EntityPlayer) o).addChatMessage(msg);
                            }
                        }
                    }
                    // 走实体伤害入口：EntityNpc.onDeath 会广播死亡消息，setDead 会释放
                    // 建筑/工作箱占用并标记数据层 dead，写盘前由 purgeDeadNpcs 清理。
                    com.trhsy.sim.entity.EntityNpc ent = npc.getEntity();
                    if (ent != null && ent.worldObj != null && !ent.worldObj.isRemote) {
                        ent.attackEntityFrom(new net.minecraft.Damage(net.minecraft.DamageSource.starve, 999.0F));
                    } else {
                        // 实体未绑定（区块未加载）：至少标记数据层死亡，避免永生。
                        npc.setDead(true);
                        npc.releaseFromBuildings();
                    }
                    diedOfOldAge = true;
                    break;
                }
            }
            if (diedOfOldAge) {
                continue;
            }
            // 原版 SimmodeStart.java:435：未成年跨过成年线时广播 main_is_now。
            // 主树未成年本就不入住住宅，无需 evict，只补玩家可见的成年提示。
            if (ageBefore < SimPopulationGrowth.ADULT_AGE
                    && npc.getAge() >= SimPopulationGrowth.ADULT_AGE) {
                String msg = "§a[模拟城市] §f" + npc.getFullName()
                        + " 现在" + SimPopulationGrowth.ADULT_AGE + "岁了，可以开始找房子，也能雇佣他们了。";
                if (world.playerEntities != null) {
                    for (Object o : world.playerEntities) {
                        if (o instanceof net.minecraft.EntityPlayer) {
                            ((net.minecraft.EntityPlayer) o).addChatMessage(msg);
                        }
                    }
                }
            }
            if (npc.isStarving()) {
                if (starving.length() > 0) {
                    starving.append('、');
                }
                starving.append(npc.getFullName());
            }
            n++;
        }
        // 重置市民的昼夜边沿基准（睡觉快进跨日时，onSecond 可能没经过"傍晚"那一拍）。
        // 不重置的话，wasSimDaytime 留着昨天的值，次日不会触发回岗传送。
        for (NpcData npc : SimWorldData.npcs().values()) {
            if (npc != null && !npc.isDead()) {
                npc.resetDayBoundary(NpcData.isSimDaytime(world), day);
            }
        }

        // 每日收租（2026-12-18 补缺口 C）：原版 SimmodeStart.java:448-500 在白天按
        // "有住客的住宅"累加 building.rent → ModSimLoader.addMoney + 聊天提示。
        // 移植树没有 building.rent 字段，现补在 SimBuilding 上；这里按同一条件结算。
        float rent = 0.0F;
        int rentedHomes = 0;
        for (com.trhsy.sim.building.SimBuilding b : com.trhsy.sim.building.BuildingManager.all()) {
            if (b.isResidential() && !b.residents.isEmpty() && b.rent > 0.0F) {
                rent += b.rent;
                rentedHomes++;
            }
        }
        if (rent > 0.0F) {
            com.trhsy.sim.data.SimEconomy.income(rent, "第 " + day + " 天房租（" + rentedHomes + " 栋）");
            // 原版 SimmodeStart.collectRent:478-495：只有 gamemode==0（正常模式）才发聊天提示，
            // 创造/专业模式只发 money 更新包。主树金钱由服务端数据驱动、无需更新包，
            // 因此非正常模式跳过聊天，避免"钱没变却提示收到房租"的误导。租金入账照常（收入侧门控在 SimEconomy）。
            if (com.trhsy.sim.SimData.gameMode == com.trhsy.sim.SimData.MODE_NORMAL
                    && world.playerEntities != null) {
                String msg = "§6[模拟城市] §f收到今日房租 §e" + com.trhsy.sim.SimData.formatMoney(rent)
                        + " §f（" + rentedHomes + " 栋有人居住的住宅）";
                for (Object o : world.playerEntities) {
                    if (o instanceof net.minecraft.EntityPlayer) {
                        ((net.minecraft.EntityPlayer) o).addChatMessage(msg);
                    }
                }
            }
            SimMod.LOGGER.info("[Sim] 第 {} 天收租 {}（{} 栋住宅）", day, rent, rentedHomes);
        }

        if (starving.length() > 0 && world.playerEntities != null) {
            // 原版 zh_cn.lang：container.sim.main_is_VERY
            String msg = "§c[模拟城市] §f" + starving
                    + " 快饿死了！你应该建立一个农场，食品店，面包店或向他们扔一些食物。";
            for (Object o : world.playerEntities) {
                if (o instanceof net.minecraft.EntityPlayer) {
                    ((net.minecraft.EntityPlayer) o).addChatMessage(msg);
                }
            }
            SimMod.LOGGER.info("[Sim] 挨饿警告：{}", starving);
        }
        SimMod.LOGGER.info("[Sim] 第 {} 天市民日程推进：{} 人，补推 {} 天{}",
                day, n, days, growthNote.length() > 0 ? growthNote.toString() : "");
    }
}
