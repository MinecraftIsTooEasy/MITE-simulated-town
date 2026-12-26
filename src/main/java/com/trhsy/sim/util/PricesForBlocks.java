package com.trhsy.sim.util;

import net.minecraft.Block;

import java.text.DecimalFormat;
import java.util.Random;

/**
 * 建材基准价与买卖调价（逐条对照 1.12.2 原版 {@code util/PricesForBlocks.java}）。
 *
 * <h3>原版数值</h3>
 * <ul>
 *   <li>{@code PricesForBlocks:11-19} 九档基准价（<b>单块</b>价格）：
 *       木板 .0131 / 原木 .0524 / 圆石 .0032 / 石头 .0141 / 玻璃 .0121 /
 *       羊毛 .0115 / 板砖 .0251 / 石砖 .0261 / 栏栅 .0113；</li>
 *   <li>{@code getPrice:42-69}：{@code base *= 64}（一包 64 个的价格），
 *       买入（{@code isBuying}）再 {@code + base*1.12}（即 2.12 倍），卖出为基准价；</li>
 *   <li>{@code adjustPrice:101-133}：买入后基准价随机上浮 {@code rand.nextFloat()/100}
 *       （上限 0.99），卖出后随机下浮（下限 0.012）；木板与原木联动（×4 / ÷4）；</li>
 *   <li>{@code formatPrice:136-147}：{@code DecimalFormat("#0.00")}。</li>
 * </ul>
 *
 * <p>本类是服务端权威的价格表：购买扣款、回收计价都在服务端用它；客户端界面显示的
 * 买入价由服务端随 {@code S2COpenMerchantGui} 下发快照（专用服下两边不同 JVM，
 * 不能让客户端自己算价）。切档/新世界由 {@link #reset()} 恢复初值。</p>
 */
public final class PricesForBlocks {

    // 原版初始基准价（单块，getPrice 里 ×64 后是一包价）
    private static final float INIT_PLANKS = 0.0131F;
    private static final float INIT_LOGS = 0.0524F;
    private static final float INIT_COBBLESTONE = 0.0032F;
    private static final float INIT_STONE = 0.0141F;
    private static final float INIT_GLASS = 0.0121F;
    private static final float INIT_WOOL = 0.0115F;
    private static final float INIT_BRICK = 0.0251F;
    private static final float INIT_STONEBRICK = 0.0261F;
    private static final float INIT_FENCE = 0.0113F;

    private static float basePricePlanks = INIT_PLANKS;
    private static float basePriceLogs = INIT_LOGS;
    private static float basePriceCobblestone = INIT_COBBLESTONE;
    private static float basePriceStone = INIT_STONE;
    private static float basePriceGlass = INIT_GLASS;
    private static float basePriceWool = INIT_WOOL;
    private static float basePriceBrick = INIT_BRICK;
    private static float basePriceStonebrick = INIT_STONEBRICK;
    private static float basePriceFence = INIT_FENCE;

    private static final DecimalFormat FORMAT = new DecimalFormat("#0.00");
    private static final Random RANDOM = new Random();

    private PricesForBlocks() {
    }

    /**
     * 一包的价格（单块基准价 × 每包个数）。原版 {@code getPrice(Block, boolean)}（原版固定 64 个一包；
     * 主树按 {@code packSize} 计价：未启用原版堆叠时为 MITE 堆叠上限，启用且装有原版堆叠模组时为 64）。
     *
     * @param block    九种建材之一；其它方块（含 {@code null}）返回 0
     * @param isBuying {@code true}=玩家买入价（基准价 +112%），{@code false}=回收价（基准价）
     * @param packSize 每包个数（&gt;0）
     */
    public static float getPrice(Block block, boolean isBuying, int packSize) {
        float base = 0.0F;
        if (block == Block.planks) {
            base = basePricePlanks;
        } else if (block == Block.wood) {
            base = basePriceLogs;
        } else if (block == Block.cobblestone) {
            base = basePriceCobblestone;
        } else if (block == Block.stone) {
            base = basePriceStone;
        } else if (block == Block.glass) {
            base = basePriceGlass;
        } else if (block == Block.cloth) {
            base = basePriceWool;
        } else if (block == Block.brick) {
            base = basePriceBrick;
        } else if (block == Block.stoneBrick) {
            base = basePriceStonebrick;
        } else if (block == Block.fence) {
            base = basePriceFence;
        }
        base *= Math.max(1, packSize);
        if (isBuying) {
            base = base + base * 1.12F;
        }
        return base;
    }

    /** 设置某建材的基准价（单块）。原版 {@code setPrice}。 */
    public static void setPrice(Block block, float newPrice) {
        if (block == Block.planks) {
            basePricePlanks = newPrice;
        } else if (block == Block.wood) {
            basePriceLogs = newPrice;
        } else if (block == Block.cobblestone) {
            basePriceCobblestone = newPrice;
        } else if (block == Block.stone) {
            basePriceStone = newPrice;
        } else if (block == Block.glass) {
            basePriceGlass = newPrice;
        } else if (block == Block.cloth) {
            basePriceWool = newPrice;
        } else if (block == Block.brick) {
            basePriceBrick = newPrice;
        } else if (block == Block.stoneBrick) {
            basePriceStonebrick = newPrice;
        } else if (block == Block.fence) {
            basePriceFence = newPrice;
        }
    }

    /**
     * 买卖后调价（原版 {@code adjustPrice}）。
     *
     * <p>忠实保留原版两处细节：①卖出分支原版传入的是未赋值的 {@code block}（恒为 {@code null}），
     * {@code setPrice(null, …)} 是空操作 ⇒ 卖出实际不调价，只有买入会涨；②木板与原木联动。</p>
     */
    public static void adjustPrice(Block block, boolean afterBuying, int packSize) {
        int ps = Math.max(1, packSize);
        float cprice;
        if (afterBuying) {
            cprice = getPrice(block, false, ps) / (float) ps;
            cprice += RANDOM.nextFloat() / 100.0F;
            if (cprice > 0.99F) {
                cprice = 0.99F;
            }
            setPrice(block, cprice);
        } else {
            cprice = getPrice(block, false, ps) / (float) ps;
            cprice -= RANDOM.nextFloat() / 100.0F;
            if (cprice < 0.012F) {
                cprice = 0.012F;
            }
            setPrice(block, cprice);
        }
        if (block == Block.planks) {
            setPrice(Block.wood, cprice * 4.0F);
        }
        if (block == Block.wood) {
            setPrice(Block.planks, cprice / 4.0F);
        }
    }

    /** 价格显示（原版 {@code formatPrice}：两位小数、无千分位）。 */
    public static String formatPrice(float price) {
        return FORMAT.format(price);
    }

    /** 切档/新世界恢复初始价格（原版静态字段随存档不持久化，这里按主树 reset 口径统一）。 */
    public static void reset() {
        basePricePlanks = INIT_PLANKS;
        basePriceLogs = INIT_LOGS;
        basePriceCobblestone = INIT_COBBLESTONE;
        basePriceStone = INIT_STONE;
        basePriceGlass = INIT_GLASS;
        basePriceWool = INIT_WOOL;
        basePriceBrick = INIT_BRICK;
        basePriceStonebrick = INIT_STONEBRICK;
        basePriceFence = INIT_FENCE;
    }
}
