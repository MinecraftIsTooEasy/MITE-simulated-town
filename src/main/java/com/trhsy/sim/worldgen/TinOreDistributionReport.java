package com.trhsy.sim.worldgen;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.registry.SimBlocks;
import java.util.Random;
import net.minecraft.World;
import net.minecraft.WorldGenMinable;

/**
 * 锡矿脉高度分布统计（诊断用，2026-10-07）。
 *
 * <h3>为什么需要它</h3>
 * <p>用户反馈"锡矿石刷得太深且太少，没法达到前期铜→银→金→铁的过渡效果"。
 * "太深"这件事光看代码判断不了——<b>多深算深</b>取决于实际生效的分布，
 * 而分布还叠加了 {@code WorldGenMinableMixin} 注入的改动。所以这里
 * <b>调用 MITE 自己的 {@code WorldGenMinable.getRandomVeinHeight} 做 2000 次采样</b>，
 * 把中位数与各高度段占比打出来，用数字说话。</p>
 *
 * <h3>为什么不放在 mixin 里</h3>
 * <ul>
 *   <li>放在 {@code BiomeDecorator.generateOres()} 的 RETURN 上：那个时机<b>依赖区块生成</b>，
 *       空跑服务端（只生成 spawn 区）实测一次都不触发，391 条日志里零统计。</li>
 *   <li>做成 mixin 里的 static 方法：MITE 的 mixin 校验会拒绝
 *       {@code InvalidMixinException: contains non-private static method}，
 *       直接让服务端崩溃（实测踩过）。</li>
 * </ul>
 * <p>所以拆成独立的普通类，由 {@code SimEventRIC.onServerStarted} 调用——
 * 那里世界已就绪，且不在 mixin 里，不受可见性限制。</p>
 *
 * <h3>参数来源（MITE + 原版 1.12.2 字节码实证）</h3>
 * <pre>
 *   矿石   主世界频次  最低层  最高层  分布
 *   --------------------------------------------------
 *   煤       50      16     96    全偏斜低值
 *   铜       40       0    128    50% 浅(0.4~1.0) + 50% 偏斜低值
 *   锡(旧)   20       0    128    ← 抄铜：又深又少
 *   锡(新)   45       0     96    70% 浅(0.5~1.0) + 30% 偏斜低值，矿脉大小 16
 *   银       10       0     96    全偏斜低值
 *   金       20       0     48    全偏斜低值
 *   铁       60       0     64    全偏斜低值
 * </pre>
 */
public final class TinOreDistributionReport {

    /** 与 {@code WorldGenMinableMixin.SIM_TIN_MAX_HEIGHT} 一致（mixin 常量 private，此处按值对齐）。 */
    private static final int TIN_MAX_HEIGHT = 96;

    /** 与 {@code WorldGenMinableMixin.SIM_TIN_SHALLOW_CHANCE} 一致。 */
    private static final int TIN_SHALLOW_CHANCE = 70;

    /** 与 {@code BiomeDecoratorMixin.SIM_TIN_VEIN_SIZE} 一致。 */
    private static final int TIN_VEIN_SIZE = 16;

    /** 与 {@code BiomeDecoratorMixin.SIM_TIN_FREQUENCY_OVERWORLD} 一致。 */
    private static final int TIN_FREQUENCY = 45;

    /** 固定随机种子，保证多次启动的统计可直接对比。 */
    private static final long SEED = 20261007L;

    private static boolean logged = false;

    private TinOreDistributionReport() {
    }

    /**
     * 采样并打印一次锡矿脉高度分布。重复调用只生效第一次。
     *
     * @param overworld 主世界实例（必须是 overworld，否则 getRandomVeinHeight 会走 underworld 分支）
     */
    public static synchronized void logOnce(World overworld) {
        if (logged || overworld == null || !overworld.isOverworld()) {
            return;
        }
        logged = true;
        try {
            int samples = 2000;
            int[] heights = new int[samples];
            Random rand = new Random(SEED);
            WorldGenMinable gen = new WorldGenMinable(SimBlocks.TIN_ORE.blockID, TIN_VEIN_SIZE);
            for (int i = 0; i < samples; i++) {
                int y = gen.getRandomVeinHeight(overworld, rand);
                if (y >= 0) {
                    heights[i] = y;
                }
            }
            java.util.Arrays.sort(heights);
            int p10 = heights[samples / 10];
            int median = heights[samples / 2];
            int p90 = heights[(samples * 9) / 10];
            int[] b = new int[5];
            for (int y : heights) {
                if (y < 16) {
                    b[0]++;
                } else if (y < 48) {
                    b[1]++;
                } else if (y < 64) {
                    b[2]++;
                } else if (y < 96) {
                    b[3]++;
                } else {
                    b[4]++;
                }
            }
            SimMod.LOGGER.info(
                    "[Sim][锡矿分布] 采样 {} 次 | 上限={} 浅层权重={}% 矿脉大小={} 主世界频次={}"
                            + " | p10={} 中位={} p90={}",
                    samples, TIN_MAX_HEIGHT, TIN_SHALLOW_CHANCE, TIN_VEIN_SIZE, TIN_FREQUENCY,
                    p10, median, p90);
            SimMod.LOGGER.info(
                    "[Sim][锡矿分布] 高度段占比 y<16:{}/{} ({}) y16-48:{}/{} ({})"
                            + " y48-64:{}/{} ({}) y64-96:{}/{} ({}) y>=96:{}/{} ({})",
                    b[0], samples, pct(b[0], samples), b[1], samples, pct(b[1], samples),
                    b[2], samples, pct(b[2], samples), b[3], samples, pct(b[3], samples),
                    b[4], samples, pct(b[4], samples));
            SimMod.LOGGER.info(
                    "[Sim][锡矿分布] 对照（MITE 源码实测）铜 上限128/50%浅 → 锡 上限96/70%浅"
                            + " → 银 上限96/全偏深 → 金 上限48/全偏深 → 铁 上限64/全偏深");
        } catch (Throwable t) {
            SimMod.LOGGER.warn("[Sim][锡矿分布] 采样统计失败: {}", t.toString());
        }
    }

    /**
     * 百分比字符串。
     *
     * <p>⚠ 不能用 slf4j 的 {@code {:.1f}}——它只认 {@code {}} 占位符，
     * 格式串里的 {@code {{.}} 会原样打出来（实测日志出现 {@code y16-48:9.85/259} 这种乱码）。
     * 所以这里预先拼好字符串再传进去。</p>
     */
    private static String pct(int part, int total) {
        return String.format("%.1f%%", 100.0D * part / total);
    }
}