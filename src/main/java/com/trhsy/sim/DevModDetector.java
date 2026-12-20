package com.trhsy.sim;

import java.io.File;
import java.net.URL;

/**
 * dev 模组门控检测器（主树 fml3x，2026-12-18 从 fml142 树同源移植）。
 *
 * <p>MITE 的"dev"在本项目的实际语境里指部署端 {@code mods/} 里装载的「创造破解」模组
 * ——主树实测客户端文件名 {@code [创造破解]DevHackMod  fml3.0.0+.jar}，
 * fml142 端是 {@code [创造破解]devhack fml1.4.2(...).jar}。
 * 检测方式照搬 fml142 的 {@code DevModDetector}：定位本 mod 自身 jar（经 {@link SimMod}
 * 的 CodeSource），取所在目录（即 mods/），扫文件名同时含「创造破解」与「dev」的 jar。
 * 结果带缓存（mods 目录运行期不变）。</p>
 *
 * <p>⚠ 为什么不直接用 {@code net.minecraft.Minecraft.inDevMode()}：
 * 那是 MITE 原版的另一套 dev 判据（靠 {@code C:\dm} 文件），与本项目"装了创造破解才算 dev"
 * 的运维约定不是一回事。编译探针实证主树**能**调 inDevMode()（旧注释说"本树无"是错的），
 * 但按用户选定口径，这里只认创造破解模组。</p>
 *
 * <p>⚠ 本检测器**只**给 dev 专属命令（{@code /sim build}）用，不拦普通 {@code /sim} 子命令
 * ——历史教训：10-31 曾把整条 {@code /sim} 加 dev 门控，导致玩家误以为启动卷轴也要 dev，
 * 11-06 已撤除。别再犯。</p>
 */
public final class DevModDetector {

    private static Boolean cached = null;

    private DevModDetector() {
    }

    /** 是否已装载「创造破解 dev」模组。 */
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
                // 创造破解 + dev（大小写不敏感，DevHackMod 含 dev）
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
