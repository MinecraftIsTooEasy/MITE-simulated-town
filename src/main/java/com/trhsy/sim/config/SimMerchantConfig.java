package com.trhsy.sim.config;

import com.trhsy.sim.SimMod;
import net.minecraft.Block;
import net.minecraft.ItemStack;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.URL;
import java.util.Properties;

/**
 * 建筑商（建材交易）的堆叠口径配置（纯文件，不依赖 ManyLib，服务端/客户端都能读）。
 *
 * <h3>键</h3>
 * <ul>
 *   <li>{@code allowVanillaStacking=true}（默认）：若同时装载了「作弊-原版堆叠」模组，
 *       建筑商按<b>64 个一组</b>出售并回收建材（对齐原版 1.12.2 的 64 一包）；</li>
 *   <li>{@code allowVanillaStacking=false}（或 true 但未装原版堆叠模组）：按 MITE 修改后的
 *       真实堆叠上限收/卖（对照反编译源码：橡木木板/栏栅 8，橡木/圆石/石头/玻璃/羊毛/板砖/石砖 4），
 *       每包价格 = 单块基准价 × 该包个数。</li>
 * </ul>
 *
 * <p>配置文件 {@code config/sim-merchant.properties}，每次调用比对 lastModified 热生效，
 * 不存在时自动写一份默认值。</p>
 */
public final class SimMerchantConfig {

    /** 默认：允许在装有「原版堆叠」模组时按 64 一组交易。 */
    private static final boolean DEFAULT_ALLOW_VANILLA_STACKING = true;

    private static final String KEY = "allowVanillaStacking";
    private static final File FILE = new File("config", "sim-merchant.properties");

    private static boolean cached = DEFAULT_ALLOW_VANILLA_STACKING;
    private static long lastModified = -1L;
    private static boolean initialized = false;

    /** 原版堆叠模组检测结果缓存（mods 目录运行期不变）。 */
    private static Boolean stackModCached = null;

    private SimMerchantConfig() {
    }

    /** 配置是否允许「原版堆叠」模组下按 64 个一组交易。每次调用检查文件是否变化。 */
    public static boolean allowVanillaStacking() {
        reloadIfChanged();
        return cached;
    }

    private static void reloadIfChanged() {
        long stamp = FILE.exists() ? FILE.lastModified() : -1L;
        if (initialized && stamp == lastModified) {
            return;
        }
        initialized = true;
        lastModified = stamp;
        if (!FILE.exists()) {
            writeDefault();
            lastModified = FILE.exists() ? FILE.lastModified() : -1L;
            return;
        }
        Properties props = new Properties();
        try (FileInputStream in = new FileInputStream(FILE)) {
            props.load(in);
            String v = props.getProperty(KEY);
            cached = (v == null) ? DEFAULT_ALLOW_VANILLA_STACKING : Boolean.parseBoolean(v.trim());
        } catch (Throwable t) {
            SimMod.LOGGER.warn("[Sim] 读取 {} 失败，沿用上次值 {}", FILE, cached, t);
        }
    }

    private static void writeDefault() {
        try {
            File parent = FILE.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                SimMod.LOGGER.warn("[Sim] 无法创建配置目录 {}", parent);
                return;
            }
            Properties props = new Properties();
            props.setProperty(KEY, Boolean.toString(DEFAULT_ALLOW_VANILLA_STACKING));
            try (FileOutputStream out = new FileOutputStream(FILE)) {
                props.store(out,
                        "Simulated Town builder merchant material trade\n"
                                + "allowVanillaStacking=true  -> if the vanilla-stacking (64) mod is loaded, trade 64 per pack\n"
                                + "allowVanillaStacking=false -> always trade MITE stack limits (planks/fence 8, others 4)");
            }
            SimMod.LOGGER.info("[Sim] 已生成默认配置 {}", FILE);
        } catch (IOException e) {
            SimMod.LOGGER.warn("[Sim] 写默认配置 {} 失败", FILE, e);
        }
    }

    /**
     * 是否装载了「作弊-原版堆叠」模组。
     *
     * <p>判据一：mods 目录下存在文件名含「堆叠」的 jar（「作弊-原版堆叠」按其文件名命中）；
     * 判据二（兜底）：运行时橡木木板的堆叠上限被恢复到 ≥ 64（MITE 原始值为 8），
     * 说明某个恢复原版堆叠的模组已生效，按原版 64 一组交易在功能上同样成立。</p>
     */
    public static boolean isVanillaStackModLoaded() {
        if (stackModCached != null) {
            return stackModCached;
        }
        boolean found = false;
        try {
            found = scanModsDir() || runtimeStackRestored();
        } catch (Throwable t) {
            SimMod.LOGGER.warn("[Sim] 原版堆叠模组检测异常（按未装载处理）: {}", t.getMessage());
        }
        stackModCached = found;
        SimMod.LOGGER.info("[Sim] 原版堆叠模组检测：{}", found ? "已装载" : "未装载");
        return found;
    }

    private static boolean scanModsDir() {
        // 候选目录：本 mod 自身 jar 所在目录（部署端即 mods/）、工作目录下的 mods/
        File[] candidates = new File[2];
        try {
            URL url = SimMod.class.getProtectionDomain().getCodeSource().getLocation();
            if (url != null) {
                File jar = new File(url.toURI());
                if (jar.isFile()) {
                    candidates[0] = jar.getParentFile();
                }
            }
        } catch (Throwable ignored) {
        }
        File local = new File("mods");
        if (local.isDirectory()) {
            candidates[1] = local;
        }
        for (File dir : candidates) {
            if (dir == null || !dir.isDirectory()) {
                continue;
            }
            File[] files = dir.listFiles((d, name) -> name.toLowerCase().endsWith(".jar"));
            if (files == null) {
                continue;
            }
            for (File f : files) {
                String n = f.getName();
                if (n.contains("堆叠")) {
                    SimMod.LOGGER.info("[Sim] 原版堆叠模组命中：{}", n);
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean runtimeStackRestored() {
        return new ItemStack(Block.planks, 1).getMaxStackSize() >= 64;
    }
}
