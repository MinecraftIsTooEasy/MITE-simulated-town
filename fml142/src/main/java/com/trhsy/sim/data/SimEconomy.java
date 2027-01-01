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
        if (amount <= 0.0F) {
            return money;
        }
        money += amount;
        totalIncome += amount;
        markDirty();
        SimMod.LOGGER.info("[Sim] 收入 +{}（{}），余额 {}", SimData.formatMoney(amount), reason, SimData.formatMoney(money));
        return money;
    }

    /**
     * 记一笔支出（建造、雇佣、买卖原料等）。
     *
     * @return 扣款后的余额；余额不足时返回 -1 表示未执行
     */
    public static float expense(float amount, String reason) {
        if (amount <= 0.0F) {
            return money;
        }
        if (money < amount) {
            return -1.0F;
        }
        money -= amount;
        totalExpense += amount;
        markDirty();
        SimMod.LOGGER.info("[Sim] 支出 -{}（{}），余额 {}", SimData.formatMoney(amount), reason, SimData.formatMoney(money));
        return money;
    }

    /**
     * 无条件增减（不检查余额），用于命令与调试。
     *
     * @return 新的余额
     */
    public static float add(float amount, String reason) {
        money += amount;
        if (amount >= 0.0F) {
            totalIncome += amount;
        } else {
            totalExpense += -amount;
        }
        markDirty();
        SimMod.LOGGER.info("[Sim] 调整 {}（{}），余额 {}", SimData.formatMoney(amount), reason, SimData.formatMoney(money));
        return money;
    }

    /** 直接设值（命令用），负数按 0 处理。 */
    public static void set(float value, String reason) {
        float v = Math.max(0.0F, value);
        totalIncome += Math.max(0.0F, v - money);
        totalExpense += Math.max(0.0F, money - v);
        money = v;
        markDirty();
        SimMod.LOGGER.info("[Sim] 设置余额为 {}（{}）", SimData.formatMoney(money), reason);
    }

    public static boolean has(float amount) {
        return money >= amount;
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
        if (money < 0.0F) {
            money = 0.0F;
        }
        SimMod.LOGGER.info("[Sim] 载入余额 {}（累计收入 {} / 支出 {}）",
                SimData.formatMoney(money), SimData.formatMoney(totalIncome), SimData.formatMoney(totalExpense));
    }

    /** 金额变更后通知外层置 dirty，保证退出/定时备份时落盘。 */
    private static void markDirty() {
        SimWorldData.markDirty();
    }
}
