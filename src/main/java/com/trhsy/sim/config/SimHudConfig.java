package com.trhsy.sim.config;

import com.trhsy.sim.SimMod;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Properties;

/**
 * 城市数据 UI 的显示模式配置（纯文件，不依赖 ManyLib）。
 *
 * <p><b>为什么不用 ManyLib</b>：dev 客户端没装 ManyLib（{@code SimClient} 里探测失败会跳过配置注册），
 * 而用户要求"加配置文件 true 用原版 UI / false 用自造 UI"，必须有一个装不装 ManyLib 都能改的开关。
 * 故单独用 {@code config/sim-hud.properties}，与 ManyLib 的 {@code config/sim.json} 互不干扰。</p>
 *
 * <h3>键</h3>
 * <ul>
 *   <li>{@code useOriginalHud=true}（默认）：原版数据 UI——顶部居中单行，
 *       {@code worldname + 第N天 (星期) - 可雇佣: N [金钱: ¥X]}，创造模式不显示钱，F3 隐藏；</li>
 *   <li>{@code useOriginalHud=false}：自造 UI——左下角三行（金钱/待雇·市民·天数/运行中），带聊天框避让。</li>
 * </ul>
 *
 * <p>配置在<b>每次渲染时读取并比对文件修改时间</b>，改文件后无需重进游戏即可生效；
 * 文件不存在时自动写一份默认值，便于用户直接找到并编辑。</p>
 */
public final class SimHudConfig {

    /** 默认：使用原版数据 UI（忠于原版 ClientProxy/GuiHud 的显示）。 */
    private static final boolean DEFAULT_USE_ORIGINAL_HUD = true;

    private static final String KEY = "useOriginalHud";
    private static final File FILE = new File("config", "sim-hud.properties");

    private static boolean cached = DEFAULT_USE_ORIGINAL_HUD;
    private static long lastModified = -1L;
    private static boolean initialized = false;

    private SimHudConfig() {
    }

    /** 当前是否使用原版数据 UI。每次调用都检查文件是否变化。 */
    public static boolean useOriginalHud() {
        reloadIfChanged();
        return cached;
    }

    /** 文件被改动时重新载入；首次调用会写默认配置。 */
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
            cached = (v == null) ? DEFAULT_USE_ORIGINAL_HUD : Boolean.parseBoolean(v.trim());
        } catch (Throwable t) {
            SimMod.LOGGER.warn("[Sim] 读取 {} 失败，沿用上次值 {}", FILE, cached, t);
        }
    }

    /** 写出一份带注释的默认配置。 */
    private static void writeDefault() {
        try {
            File parent = FILE.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                SimMod.LOGGER.warn("[Sim] 无法创建配置目录 {}", parent);
                return;
            }
            Properties props = new Properties();
            props.setProperty(KEY, Boolean.toString(DEFAULT_USE_ORIGINAL_HUD));
            try (FileOutputStream out = new FileOutputStream(FILE)) {
                props.store(out,
                        "Simulated Town city data HUD\n"
                                + "useOriginalHud=true  -> original UI (top center, vanilla style)\n"
                                + "useOriginalHud=false -> custom UI (bottom left, 3 lines)");
            }
            SimMod.LOGGER.info("[Sim] 已生成默认配置 {}", FILE);
        } catch (IOException e) {
            SimMod.LOGGER.warn("[Sim] 写默认配置 {} 失败", FILE, e);
        }
    }
}
