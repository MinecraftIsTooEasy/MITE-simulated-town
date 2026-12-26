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
    private static final int DEFAULT_AUTO_SAVE_SECONDS = 300;
    // D7：原版 ConfigLoader 六项游戏性配置的默认值（无 ManyLib 时）
    private static final int DEFAULT_POPULATION_LIMIT = 0;
    private static final int DEFAULT_LUMBER_AREA = 60;
    private static final boolean DEFAULT_FOLK_TALKING = true;
    private static final boolean DEFAULT_EXPENSIVE_RECIPES = false;
    private static final int DEFAULT_MATERIAL_REMINDER = 3;
    private static final boolean DEFAULT_STOP_RAIN = false;
    private static final boolean DEFAULT_FOLK_TALKING_ENGLISH = true;

    // ------------------------------------------------------------ 取值来源

    private static Supplier<String> nameStyleProvider = () -> DEFAULT_NAME_STYLE;
    private static Supplier<Integer> autoSaveSecondsProvider = () -> DEFAULT_AUTO_SAVE_SECONDS;
    private static Supplier<Integer> populationLimitProvider = () -> DEFAULT_POPULATION_LIMIT;
    private static Supplier<Integer> lumberAreaProvider = () -> DEFAULT_LUMBER_AREA;
    private static Supplier<Boolean> folkTalkingProvider = () -> DEFAULT_FOLK_TALKING;
    private static Supplier<Boolean> expensiveRecipesProvider = () -> DEFAULT_EXPENSIVE_RECIPES;
    private static Supplier<Integer> materialReminderProvider = () -> DEFAULT_MATERIAL_REMINDER;
    private static Supplier<Boolean> stopRainProvider = () -> DEFAULT_STOP_RAIN;
    private static Supplier<Boolean> folkTalkingEnglishProvider = () -> DEFAULT_FOLK_TALKING_ENGLISH;

    private SimConfig() {
    }

    /**
     * 由 {@link SimConfigs} 在客户端注册配置后调用，把取值接到 ManyLib 的选项对象上。
     * 传 {@code null} 的项保持默认。
     */
    public static void bind(Supplier<String> npcNameStyle,
                            Supplier<Integer> autoSaveIntervalSeconds) {
        if (npcNameStyle != null) {
            nameStyleProvider = npcNameStyle;
        }
        if (autoSaveIntervalSeconds != null) {
            autoSaveSecondsProvider = autoSaveIntervalSeconds;
        }
    }

    /**
     * D7 完整绑定：由 {@link SimConfigs} 一次性接入原版六项游戏性配置。
     * 传 {@code null} 的项保持默认。服务端不使用 {@link SimConfigs} 时这些访问器全部回退默认值。
     */
    public static void bind(Supplier<String> npcNameStyle,
                            Supplier<Integer> autoSaveIntervalSeconds,
                            Supplier<Integer> populationLimit,
                            Supplier<Integer> lumberArea,
                            Supplier<Boolean> folkTalking,
                            Supplier<Boolean> expensiveRecipes,
                            Supplier<Integer> materialReminder,
                            Supplier<Boolean> stopRain,
                            Supplier<Boolean> folkTalkingEnglish) {
        bind(npcNameStyle, autoSaveIntervalSeconds);
        if (populationLimit != null) {
            populationLimitProvider = populationLimit;
        }
        if (lumberArea != null) {
            lumberAreaProvider = lumberArea;
        }
        if (folkTalking != null) {
            folkTalkingProvider = folkTalking;
        }
        if (expensiveRecipes != null) {
            expensiveRecipesProvider = expensiveRecipes;
        }
        if (materialReminder != null) {
            materialReminderProvider = materialReminder;
        }
        if (stopRain != null) {
            stopRainProvider = stopRain;
        }
        if (folkTalkingEnglish != null) {
            folkTalkingEnglishProvider = folkTalkingEnglish;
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
     * 在 MITE 上对应 {@code Minecraft.getMinecraft().gameSettings.language}）。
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
            net.minecraft.Minecraft mc = net.minecraft.Minecraft.getMinecraft();
            if (mc != null && mc.gameSettings != null && mc.gameSettings.language != null) {
                return mc.gameSettings.language.toLowerCase(Locale.ROOT).startsWith("en");
            }
        } catch (Throwable ignored) {
            // 专用服务端 / 初始化早期没有客户端实例：走下面的中文兜底
        }
        return false;
    }

    /** 定时备份间隔（秒）。默认 300 秒，等于改造前写死的 5 分钟。 */
    public static int autoSaveInterval() {
        Integer v = readInt(autoSaveSecondsProvider, DEFAULT_AUTO_SAVE_SECONDS);
        return v == null || v < 30 ? DEFAULT_AUTO_SAVE_SECONDS : v;
    }

    // ------------------------------------------------------------ D7 原版配置项访问器

    /** 人口上限（0=不限）。原版 ConfigLoader.populationLimit。 */
    public static int populationLimit() {
        Integer v = readInt(populationLimitProvider, DEFAULT_POPULATION_LIMIT);
        return v == null || v < 0 ? DEFAULT_POPULATION_LIMIT : v;
    }

    /** 伐木/采集半径。原版 ConfigLoader.lumberArea；主树无对应 Job，仅保留读取。 */
    public static int lumberArea() {
        Integer v = readInt(lumberAreaProvider, DEFAULT_LUMBER_AREA);
        return v == null || v <= 0 ? DEFAULT_LUMBER_AREA : v;
    }

    /** 市民语音开关。原版 ConfigLoader.folkTalking；主树无对应音效，仅保留读取。 */
    public static boolean folkTalking() {
        return readBool(folkTalkingProvider, DEFAULT_FOLK_TALKING);
    }

    /** 昂贵配方开关。原版 ConfigLoader.useExpensiveRecipes（自身未接线）。 */
    public static boolean expensiveRecipes() {
        return readBool(expensiveRecipesProvider, DEFAULT_EXPENSIVE_RECIPES);
    }

    /** 缺料提醒间隔。原版 ConfigLoader.materialReminderInterval（<=0 回退 2000）。 */
    public static int materialReminderInterval() {
        Integer v = readInt(materialReminderProvider, DEFAULT_MATERIAL_REMINDER);
        return v == null || v <= 0 ? 2000 : v;
    }

    /** 自动停雨开关。原版 ConfigLoader.stopRain。 */
    public static boolean stopRain() {
        return readBool(stopRainProvider, DEFAULT_STOP_RAIN);
    }

    /** 原版 folkTalkingEnglish 字段（已被 npcNameStyle 覆盖，仅保留读取）。 */
    public static boolean folkTalkingEnglish() {
        return readBool(folkTalkingEnglishProvider, DEFAULT_FOLK_TALKING_ENGLISH);
    }

    // ------------------------------------------------------------ 服务端权威同步（原版 SimConfigSync）

    /** 服务端下发的 3 张自定义姓名表（null = 用 NpcNames 原版默认表）。 */
    private static String[] serverMaleNames;
    private static String[] serverFemaleNames;
    private static String[] serverSurnames;

    public static String[] serverMaleNames() { return serverMaleNames; }
    public static String[] serverFemaleNames() { return serverFemaleNames; }
    public static String[] serverSurnames() { return serverSurnames; }

    /**
     * 玩家登录时由 {@code S2CSimConfigSync} 调用，用服务端权威值覆盖客户端取值来源。
     *
     * <p>顺序与 {@link SimServerConfig#snapshot()} 一致：
     * npcNameStyle, populationLimit, lumberArea, folkTalking, expensiveRecipes,
     * materialReminder, stopRain, maleNames, femaleNames, surnames。</p>
     */
    public static void applyServerSync(String[] values) {
        if (values == null || values.length < 10) {
            return;
        }
        final String style = values[0];
        final int pop = parseInt(values[1], DEFAULT_POPULATION_LIMIT);
        final int lumber = parseInt(values[2], DEFAULT_LUMBER_AREA);
        final boolean talk = parseBool(values[3], DEFAULT_FOLK_TALKING);
        final boolean expensive = parseBool(values[4], DEFAULT_EXPENSIVE_RECIPES);
        final int remind = parseInt(values[5], DEFAULT_MATERIAL_REMINDER);
        final boolean rain = parseBool(values[6], DEFAULT_STOP_RAIN);
        nameStyleProvider = () -> style;
        populationLimitProvider = () -> pop;
        lumberAreaProvider = () -> lumber;
        folkTalkingProvider = () -> talk;
        expensiveRecipesProvider = () -> expensive;
        materialReminderProvider = () -> remind;
        stopRainProvider = () -> rain;
        serverMaleNames = parseTable(values[7]);
        serverFemaleNames = parseTable(values[8]);
        serverSurnames = parseTable(values[9]);
    }

    private static String[] parseTable(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        String[] parts = raw.split("[,，;；]");
        java.util.List<String> list = new java.util.ArrayList<String>();
        for (String p : parts) {
            String s = p.trim();
            if (!s.isEmpty()) {
                list.add(s);
            }
        }
        return list.isEmpty() ? null : list.toArray(new String[0]);
    }

    private static int parseInt(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Throwable t) {
            return def;
        }
    }

    private static boolean parseBool(String s, boolean def) {
        if (s == null || s.trim().isEmpty()) {
            return def;
        }
        return Boolean.parseBoolean(s.trim());
    }

    // ------------------------------------------------------------ 小工具

    private static boolean readBool(Supplier<Boolean> provider, boolean fallback) {
        try {
            Boolean v = provider.get();
            return v == null ? fallback : v;
        } catch (Throwable t) {
            return fallback;
        }
    }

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
