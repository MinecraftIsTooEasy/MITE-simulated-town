package com.trhsy.sim.config;

import java.util.Locale;
import java.util.function.Supplier;

/**
 * 模拟城市配置项的**统一读取入口**。
 *
 * <p>「界面 + 存储」统一交给 <b>ManyLib</b>（MaLiLib 的 MITE 移植，<b>本模组的【可选】客户端依赖</b>，
 * 不再写进 fml.mod.json 的 depends，故专用服务端或不装 ManyLib 的客户端也能运行）：
 * 见 {@link SimConfigs}，那里用 ManyLib 的 {@code SimpleConfigs} 声明选项，登记进 {@code ConfigManager}，
 * 于是本模组的配置会和其它模组一起出现在 <b>ManyLib 的配置菜单</b>里，落盘到 {@code config/sim.json}。</p>
 *
 * <p><b>本类刻意不引用 ManyLib 的任何类型</b>：它只持有四个"取值来源"（{@link Supplier}），
 * 默认值与 ManyLib 菜单里的值对齐。服务端代码（生成市民、寻路、定时存档）读配置时
 * 走同一套访问器；ManyLib 作为可选客户端库，缺装时 {@link SimConfigs} 不会注册，
 * {@link SimConfig} 的取值来源保持默认，单机下客户端装了 ManyLib 则绑上来的取值是活的。</p>
 *
 * <p>取值在**调用时**才读取（不是启动时快照），所以在 ManyLib 菜单里改完立刻生效，不必重进游戏。</p>
 */
public final class SimConfig {

    // ------------------------------------------------------------ 默认值（无 ManyLib 时）

    private static final String DEFAULT_NAME_STYLE = "auto";
    private static final String DEFAULT_BLUEPRINT_LANG = "zh_cn";
    private static final int DEFAULT_AUTO_SAVE_SECONDS = 300;
    private static final int DEFAULT_PATH_ATTEMPTS = 20;

    // ------------------------------------------------------------ 取值来源

    private static Supplier<String> nameStyleProvider = () -> DEFAULT_NAME_STYLE;
    private static Supplier<String> blueprintLangProvider = () -> DEFAULT_BLUEPRINT_LANG;
    private static Supplier<Integer> autoSaveSecondsProvider = () -> DEFAULT_AUTO_SAVE_SECONDS;
    private static Supplier<Integer> pathAttemptsProvider = () -> DEFAULT_PATH_ATTEMPTS;

    private SimConfig() {
    }

    /**
     * 由 {@link SimConfigs} 在客户端注册配置后调用，把取值接到 ManyLib 的选项对象上。
     * 传 {@code null} 的项保持默认。
     */
    public static void bind(Supplier<String> npcNameStyle,
                            Supplier<String> blueprintLanguage,
                            Supplier<Integer> autoSaveIntervalSeconds,
                            Supplier<Integer> maxPathAttempts) {
        if (npcNameStyle != null) {
            nameStyleProvider = npcNameStyle;
        }
        if (blueprintLanguage != null) {
            blueprintLangProvider = blueprintLanguage;
        }
        if (autoSaveIntervalSeconds != null) {
            autoSaveSecondsProvider = autoSaveIntervalSeconds;
        }
        if (maxPathAttempts != null) {
            pathAttemptsProvider = maxPathAttempts;
        }
    }

    // ------------------------------------------------------------ 访问器

    /** 姓名风格原始配置值（已归一化小写）：{@code auto} / {@code zh} / {@code en}。 */
    public static String npcNameStyle() {
        String v = readString(nameStyleProvider, DEFAULT_NAME_STYLE);
        return v.isEmpty() ? "auto" : v;
    }

    /**
     * 市民姓名是否用英文表（同时决定全名顺序：英文「名 姓」、中文「姓 名」）。
     *
     * <p>{@code auto} 时跟随客户端语言——原版就是这么判断的
     * （{@code ConfigLoader} + {@code FMLCommonHandler.getCurrentLanguage()}，
     * 在 MITE 上对应 {@code Minecraft.w().u.an}）。
     * 专用服务端没有客户端实例时回退为中文。</p>
     */
    public static boolean englishNpcNames() {
        switch (npcNameStyle()) {
            case "en":
            case "en_us":
            case "english":
                return true;
            case "zh":
            case "zh_cn":
            case "zh_tw":
            case "chinese":
                return false;
            default:
                break;
        }
        try {
            net.minecraft.Minecraft mc = net.minecraft.Minecraft.w();
            if (mc != null && mc.u != null && mc.u.an != null) {
                return mc.u.an.toLowerCase(Locale.ROOT).startsWith("en");
            }
        } catch (Throwable ignored) {
            // 专用服务端 / 初始化早期没有客户端实例：走下面的中文兜底
        }
        return false;
    }

    /** 建筑蓝图语言（{@code zh_cn} / {@code en_us}）。当前预留：尚无 buildings_&lt;lang&gt; 资源分目录。 */
    public static String language() {
        String v = readString(blueprintLangProvider, DEFAULT_BLUEPRINT_LANG);
        return v.isEmpty() ? DEFAULT_BLUEPRINT_LANG : v;
    }

    /** 定时备份间隔（秒）。默认 300 秒，等于改造前写死的 5 分钟。 */
    public static int autoSaveInterval() {
        Integer v = readInt(autoSaveSecondsProvider, DEFAULT_AUTO_SAVE_SECONDS);
        return v == null || v < 30 ? DEFAULT_AUTO_SAVE_SECONDS : v;
    }

    /** NPC 寻路最大尝试次数。当前预留（尚未接到寻路代码）。 */
    public static int maxPathAttempts() {
        Integer v = readInt(pathAttemptsProvider, DEFAULT_PATH_ATTEMPTS);
        return v == null || v <= 0 ? DEFAULT_PATH_ATTEMPTS : v;
    }

    // ------------------------------------------------------------ 小工具

    private static String readString(Supplier<String> provider, String fallback) {
        try {
            String v = provider.get();
            return v == null ? fallback : v.trim().toLowerCase(Locale.ROOT);
        } catch (Throwable t) {
            return fallback;
        }
    }

    private static Integer readInt(Supplier<Integer> provider, int fallback) {
        try {
            Integer v = provider.get();
            return v == null ? fallback : v;
        } catch (Throwable t) {
            return fallback;
        }
    }
}
