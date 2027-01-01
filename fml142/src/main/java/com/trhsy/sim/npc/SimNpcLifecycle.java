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
     * 每 7 天（{@code day % 7 == 6}）年龄 +1，并立即刷新头顶显示数据。
     */
    public static void onNewDay(World world, int day) {
        if (world == null || world.isRemote) {
            return;
        }
        boolean birthday = day % 7 == 6;
        int n = 0;
        // 原版 SimmodeStart.java:332/373-378：把 hunger==0 的市民名字拼起来，
        // 日界末尾用 container.sim.main_is_VERY 发全服聊天警告。
        StringBuilder starving = new StringBuilder();
        for (NpcData npc : SimWorldData.npcs().values()) {
            if (npc == null || npc.isDead()) {
                continue;
            }
            npc.onNewDay(birthday);
            if (npc.isStarving()) {
                if (starving.length() > 0) {
                    starving.append('、');
                }
                starving.append(npc.getFullName());
            }
            n++;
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
        SimMod.LOGGER.info("[Sim] 第 {} 天市民日程推进：{} 人{}", day, n,
                birthday ? "（每周年龄 +1）" : "");
    }
}
