package com.trhsy.sim.npc;

/**
 * 市民日常状态（对应原版 NpcData 的"白天闲逛 / 去上班 / 上班中 / 回家 / 睡觉"分流）。
 *
 * <p>原版用 Task/JobTask 任务队列驱动，本实现用更直白的有限状态机，
 * 逻辑集中在 {@link NpcData} 的 {@code onUpdate()}。</p>
 *
 * <p><b>2026-11-08 源码复核</b>：label 逐条对齐原版
 * {@code assets/sim/lang/zh_cn.lang} 与
 * {@code npcCode/job/JobBuilder.java:208}（{@code FolkAction3=工作中}）、
 * {@code npcCode/NpcData.addGoToTask()} 用到的
 * {@code folk_data_Going_home / folk_data_Going_work / folk_data_Shopping / folk_data.Sleeping}。
 * 状态文本会原样画在市民头顶，不能自造词。</p>
 */
public enum NpcState {
    /** 白天、无业：在住处附近游荡。原版 {@code container.sim.folk_data.Wandering=闲逛}。 */
    WANDER("闲逛"),
    /** 夜晚且离家：正在走回家。原版 {@code folk_data_Going_home=回家}。 */
    GOING_HOME("回家"),
    /** 已到家且是夜晚：原地"睡觉"（站立不动）。原版 {@code folk_data.Sleeping=睡觉}。 */
    SLEEPING("睡觉"),
    /** 白天受雇、未到岗：正前往工作建筑。原版 {@code folk_data_Going_work=去工作}。 */
    GOING_WORK("去工作"),
    /** 已到岗：在工作建筑内"工作"（站立待命）。原版 {@code FolkAction3=工作中}。 */
    WORKING("工作中"),
    /** 白天被工作箱（养殖/采矿/路径箱）派遣、未到岗：复用原版「去工作」。 */
    GOING_WORKBOX("去工作"),
    /** 已到工作箱：在被派遣的工作箱旁"工作"，复用原版「工作中」。 */
    WORKING_BOX("工作中"),
    /** 饿了：正在走向商店。原版 {@code folk_data_Shopping=在商店购物}（TaskGoTo 进店阶段的 status）。 */
    GOING_SHOP("在商店购物"),
    /** 已在店里：买好吃的。原版进食同样落在「在商店购物」这一行程状态里。 */
    EATING("在商店购物");

    /** 中文状态，聊天/界面展示用。 */
    public final String label;

    NpcState(String label) {
        this.label = label;
    }
}
