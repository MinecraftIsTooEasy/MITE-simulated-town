package com.trhsy.sim.data;

import com.trhsy.sim.SimData;
import com.trhsy.sim.SimMod;
import net.minecraft.NBTTagCompound;

/**
 * 城市经济：余额、收入明细、每日结算。
 *
 * <h3>为什么不用 {@code SimData.money} 那套静态字段</h3>
 * <p>原先余额是 {@code SimData} 的静态 float，问题有三：
 * <ol>
 *   <li><b>多存档串味</b>：静态字段是 JVM 全局的，切存档时若没及时覆盖就会读到上一个世界的余额；</li>
 *   <li><b>老档归零</b>：{@code NBTTagCompound.getFloat} 对缺失键返回 {@code 0}，
 *       早期存档没有 {@code money} 字段，一读出来余额就变成 0；</li>
 *   <li><b>入账不受存档管理</b>：各 TileEntity 直接改静态字段，既不会置 dirty 触发落盘，
 *       也没有任何"这笔钱从哪来"的记录。</li>
 * </ol>
 * 本类把余额收进 {@link SimWorldData} 的存档数据里，读写与其它城市数据同一条路径。
 *
 * <h3>持久化</h3>
 * <p>随 {@code city.dat} 的 {@code econ} 段一起读写。老档没有该段时，
 * 余额取默认值 {@value #DEFAULT_MONEY}（与原先静态字段初值一致，不丢进度）。
 */
public final class SimEconomy {

    /** 新档初始余额（与原静态字段初值一致）。 */
    public static final float DEFAULT_MONEY = 10.0F;

    /** 余额。随 city.dat 持久化。 */
    private static float money = DEFAULT_MONEY;

    /** 累计总收入（只增不减，界面/统计用）。 */
    private static float totalIncome = 0.0F;

    /** 累计总支出。 */
    private static float totalExpense = 0.0F;

    private SimEconomy() {
    }

    public static float money() {
        return money;
    }

    public static float totalIncome() {
        return totalIncome;
    }

    public static float totalExpense() {
        return totalExpense;
    }

    /**
     * 记一笔收入（市民消费、卖出成品等）。
     *
     * @param amount 金额，负数或 0 视为无效并忽略
     * @param reason 收入来源，写入日志便于排查
     * @return 新的余额
     */
    public static float income(float amount, String reason) {
        // 原版 ModSimLoader.addMoney.java:81-85：gamemode == 1（创造）时金钱完全不增减。
        // 主树把 addMoney 拆成 income/expense/add，逐个按同一口径门控。
        if (SimData.gameMode == SimData.MODE_CREATIVE) {
            return money;
        }
        // 与 add()/set() 同一口径：NaN 不满足 <= 0 判断，会直接污染余额并写进存档。
        if (Float.isNaN(amount) || Float.isInfinite(amount) || amount <= 0.0F) {
            return money;
        }
        money += amount;
        totalIncome += amount;
        markDirty();
        syncHud();
        SimMod.LOGGER.info("[Sim] 收入 +{}（{}），余额 {}", SimData.formatMoney(amount), reason, SimData.formatMoney(money));
        return money;
    }

    /**
     * 记一笔支出（建造、雇佣、买卖原料等）。
     *
     * @return 扣款后的余额；余额不足时返回 -1 表示未执行
     */
    public static float expense(float amount, String reason) {
        if (SimData.gameMode == SimData.MODE_CREATIVE) {
            return money;
        }
        if (Float.isNaN(amount) || Float.isInfinite(amount) || amount <= 0.0F) {
            return money;
        }
        if (money < amount) {
            return -1.0F;
        }
        money -= amount;
        totalExpense += amount;
        markDirty();
        syncHud();
        SimMod.LOGGER.info("[Sim] 支出 -{}（{}），余额 {}", SimData.formatMoney(amount), reason, SimData.formatMoney(money));
        return money;
    }

    /**
     * 无条件增减（不检查余额），用于命令与调试。
     *
     * @return 新的余额
     */
    public static float add(float amount, String reason) {
        // 与 set()/fromNbt() 同一口径：NaN/Infinity 会污染余额与累计字段并写进存档，
        // 且 money<0 之类兜底挡不住 NaN。命令层 parseFloatArg 是第一道防线，
        // 但 add 是公共入口（工资、未来任何调用点都可能传值），这里必须自防御。
        if (Float.isNaN(amount) || Float.isInfinite(amount) || amount == 0.0F) {
            return money;
        }
        money += amount;
        if (amount >= 0.0F) {
            totalIncome += amount;
        } else {
            totalExpense += -amount;
        }
        markDirty();
        syncHud();
        SimMod.LOGGER.info("[Sim] 调整 {}（{}），余额 {}", SimData.formatMoney(amount), reason, SimData.formatMoney(money));
        return money;
    }

    /** 直接设值（命令用），负数按 0 处理。 */
    public static void set(float value, String reason) {
        // Math.max(0, NaN) 仍是 NaN，会把坏值写进存档并污染后续所有收支比较。
        float v = Float.isNaN(value) || Float.isInfinite(value) ? 0.0F : Math.max(0.0F, value);
        totalIncome += Math.max(0.0F, v - money);
        totalExpense += Math.max(0.0F, money - v);
        money = v;
        markDirty();
        syncHud();
        SimMod.LOGGER.info("[Sim] 设置余额为 {}（{}）", SimData.formatMoney(money), reason);
    }

    public static boolean has(float amount) {
        return money >= amount;
    }

    /**
     * 客户端显示镜像专用：只覆盖余额，不记账、不标脏、不写日志。
     *
     * <p>专用服上服务端与客户端是不同的 JVM，客户端 {@code SimEconomy} 的静态字段永远停在默认值。
     * 服务端通过 {@code S2CHudState} 把权威余额推送过来，客户端 apply 时调本方法刷新显示。
     * 绝不复用 {@link #set}：那会污染累计收入/支出并触发存档标脏，而客户端根本没有 city.dat。</p>
     */
    public static void applyClientMoney(float value) {
        money = Float.isNaN(value) || Float.isInfinite(value) ? DEFAULT_MONEY : Math.max(0.0F, value);
    }

    /** 重置（新世界）。 */
    public static void reset() {
        money = DEFAULT_MONEY;
        totalIncome = 0.0F;
        totalExpense = 0.0F;
    }

    // ------------------------------------------------------------ 存档

    public static NBTTagCompound toNbt() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setFloat("money", money);
        tag.setFloat("income", totalIncome);
        tag.setFloat("expense", totalExpense);
        return tag;
    }

    /**
     * 从存档恢复。
     *
     * <p><b>老档兼容</b>：早期存档把余额放在 {@code state.money}，本移植更早的版本压根没存
     * （静态字段，切档就丢）。这里依次尝试 {@code econ.money} → {@code state.money} → 默认值，
     * 任何一环缺失都不会把余额变成 0。
     */
    public static void fromNbt(NBTTagCompound econTag, NBTTagCompound stateTag) {
        money = DEFAULT_MONEY;
        totalIncome = 0.0F;
        totalExpense = 0.0F;

        if (econTag != null && econTag.hasKey("money")) {
            money = econTag.getFloat("money");
            totalIncome = econTag.getFloat("income");
            totalExpense = econTag.getFloat("expense");
        } else if (stateTag != null && stateTag.hasKey("money")) {
            // 过渡期存档：余额在 state 段
            money = stateTag.getFloat("money");
        } else {
            SimMod.LOGGER.info("[Sim] 存档没有余额记录，按默认值 {} 开始", SimData.formatMoney(money));
            return;
        }
        // NaN 不满足 money < 0 的兜底，会原样载入并污染后续所有收支比较；
        // Infinity 同理。损坏的金额一律回退默认值，避免坏档扩散。
        if (Float.isNaN(money) || Float.isInfinite(money) || money < 0.0F) {
            money = DEFAULT_MONEY;
        }
        if (Float.isNaN(totalIncome) || Float.isInfinite(totalIncome) || totalIncome < 0.0F) {
            totalIncome = 0.0F;
        }
        if (Float.isNaN(totalExpense) || Float.isInfinite(totalExpense) || totalExpense < 0.0F) {
            totalExpense = 0.0F;
        }
        SimMod.LOGGER.info("[Sim] 载入余额 {}（累计收入 {} / 支出 {}）",
                SimData.formatMoney(money), SimData.formatMoney(totalIncome), SimData.formatMoney(totalExpense));
    }

    /** 金额变更后通知外层置 dirty，保证退出/定时备份时落盘。 */
    private static void markDirty() {
        SimWorldData.markDirty();
    }

    /**
     * 余额变更后同步给所有客户端（原版 {@code ModSimLoader.addMoney:80} 每次金额变化都
     * {@code sendToAll(new PacketUpdateMoney())}）。放在 SimEconomy 内部而不是各调用点，
     * 覆盖收入/支出/命令调整/直接设值四条路径，避免以后新增调用点漏推。
     */
    private static void syncHud() {
        com.trhsy.sim.network.SimNetwork.syncHudState();
    }
}
