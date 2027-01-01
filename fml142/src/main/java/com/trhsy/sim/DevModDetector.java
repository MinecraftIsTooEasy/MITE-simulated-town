package com.trhsy.sim;

import java.io.File;
import java.net.URL;

/**
 * dev 模组门控检测器。
 *
 * <p>MITE 的 "dev" 指部署端 {@code mods/} 里装载的「创造破解[dev]」模组
 * （确切文件名 {@code [创造破解]devhack fml1.4.2(看好了这是fml1.4).jar}）。
 * {@code /sim} 指令仅在装载该模组后才可用；未装载则拦截。</p>
 *
 * <p>检测方式：定位本 mod 自身的 jar（经 {@link SimMod} 的 CodeSource），
 * 取其所在目录（即部署端 {@code mods/}），扫描其中文件名同时包含
 * 「创造破解」与「dev」的 jar。结果带缓存（mods 目录运行期不变）。</p>
 */
public final class DevModDetector {

    private static Boolean cached = null;

    private DevModDetector() {
    }

    /** 是否已装载「创造破解[dev]」模组。 */
    public static boolean isDevModLoaded() {
        if (cached != null) {
            return cached;
        }
        cached = detect();
        return cached;
    }

    private static boolean detect() {
        try {
            URL url = SimMod.class.getProtectionDomain().getCodeSource().getLocation();
            if (url == null) {
                return false;
            }
            File jar = new File(url.toURI());
            File modsDir = jar.getParentFile();
            if (modsDir == null || !modsDir.isDirectory()) {
                SimMod.LOGGER.warn("[Sim] dev 检测：无法定位 mods 目录（jar={}）", jar.getAbsolutePath());
                return false;
            }
            SimMod.LOGGER.info("[Sim] dev 检测：扫描 mods 目录 {}", modsDir.getAbsolutePath());
            File[] files = modsDir.listFiles((dir, name) -> name.toLowerCase().endsWith(".jar"));
            if (files == null) {
                return false;
            }
            for (File f : files) {
                String n = f.getName();
                // 创造破解 + dev（大小写不敏感，devhack 含 dev）
                if (n.contains("创造破解") && n.toLowerCase().contains("dev")) {
                    SimMod.LOGGER.info("[Sim] dev 检测：命中 dev 模组 {}", n);
                    return true;
                }
            }
            SimMod.LOGGER.info("[Sim] dev 检测：未找到 dev 模组");
            return false;
        } catch (Throwable t) {
            // 任何异常（含 IDE 运行：CodeSource 指向 classes 目录）都按"未装载"处理，安全拦截。
            SimMod.LOGGER.warn("[Sim] dev 检测异常（按未装载处理）: {}", t.getMessage());
            return false;
        }
    }
}
