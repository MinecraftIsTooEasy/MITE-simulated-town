package com.trhsy.sim.config;

import com.trhsy.sim.SimMod;
import fi.dy.masa.malilib.config.ConfigManager;
import fi.dy.masa.malilib.config.SimpleConfigs;
import fi.dy.masa.malilib.config.options.ConfigBase;
import fi.dy.masa.malilib.config.options.ConfigEnum;
import fi.dy.masa.malilib.config.options.ConfigHotkey;
import fi.dy.masa.malilib.config.options.ConfigInteger;
import fi.dy.masa.malilib.config.options.ConfigBoolean;

import java.util.List;

/**
 * 模拟城市在 <b>ManyLib 配置菜单</b>里的那一页。
 *
 * <p>对齐 ManyLib 自带的 {@code ManyLibConfig} 写法：继承 {@link SimpleConfigs}，
 * 把选项声明成静态字段，构造时交给父类；登记到 {@link ConfigManager} 后就会和
 * 其它模组的配置一起出现在 ManyLib 的配置界面里。</p>
 *
 * <p>父类的行为（ManyLib 2.3.1 反编译确认）：</p>
 * <ul>
 *   <li>配置文件路径 = {@code config/<name>.json}，这里即 {@code config/sim.json}；</li>
 *   <li>{@code load()}：文件不存在就写入一份默认值；存在则读回并回写；</li>
 *   <li>{@code getConfigTabs()}：把 values 放进 {@code generic} 页、hotkeys 放进 {@code hotkey} 页
 *       ——我们只有 values，所以是一页；</li>
 *   <li>ManyLib 自己的 {@code AutoSaveLoad} 项会在"进世界时读、退世界时存"。</li>
 * </ul>
 *
 * <h3>⚠ 界面文案走 lang 翻译，不走这里传进去的 comment（2026-10-06 源码实证）</h3>
 * <p>ManyLib 显示配置项时调的是 {@code IConfigBase} 的 default 方法：</p>
 * <ul>
 *   <li>标题 → {@code config.name.<配置名>}，键缺失才回落到配置名本身（这正是此前界面全英文的原因）；</li>
 *   <li>悬停注释 → {@code config.comment.<配置名>}；</li>
 *   <li>标签页 → {@code config.tab.<页签名>}（{@code SimpleConfigs} 固定用 {@code generic} / {@code hotkey}）；</li>
 *   <li>枚举值 → {@code config.enum.<配置名>.<枚举常量名>}。</li>
 * </ul>
 * <p>这些键是<b>裸键、无命名空间前缀</b>，但 MITE 的 {@code Locale.loadLocaleDataFiles} 会遍历
 * {@code resourceManager.getResourceDomains()} 把所有域（含 {@code sim}）的 {@code lang/<locale>.lang}
 * 合并进同一张表，所以中文翻译写在 {@code assets/sim/lang/zh_CN.lang} 即可生效。</p>
 *
 * <p>下面这些 comment 参数仍然有用——{@code SimpleConfigs.save()} 会把它们写进
 * {@code config/sim.json}，玩家直接翻文件能看到中文说明。但要注意：ManyLib 用的是标准 Gson，
 * <b>不解析 {@code //} 注释</b>，往 json 里塞注释行会让整份配置读不出来（静默回落默认值）。
 * 所以「带注释的 json」这条路走不通，只能靠 lang。</p>
 *
 * <p><b>为什么放在客户端入口注册</b>：ManyLib 是客户端库（配置界面要用 {@code GuiScreen}），
 * 作为<b>可选</b>依赖，装了才提供配置 GUI；服务端不加载本类（client 入口只在客户端运行，
 * 且已从 fml.mod.json 的 depends 移除 ManyLib）。服务端读配置走
 * {@link SimConfig}（不引用 ManyLib，独立可用）。</p>
 */
public class SimConfigs extends SimpleConfigs {

    /** 市民姓名风格。 */
    public enum NameStyle {
        /** 跟随游戏语言（原版行为）。 */
        AUTO,
        /** 强制中文名。 */
        ZH,
        /** 强制英文名。 */
        EN
    }

    public static final ConfigEnum<NameStyle> NPC_NAME_STYLE = new ConfigEnum<>(
            "npcNameStyle", NameStyle.AUTO,
            "市民姓名风格：AUTO=跟随游戏语言（原版行为）/ ZH=中文 / EN=英文。\n"
                    + "名字表照抄原版 sim 的 lang（中/英双表），名按性别取，全名顺序跟随该风格。");

    public static final ConfigInteger AUTO_SAVE_INTERVAL = new ConfigInteger(
            "autoSaveInterval", 300, 30, 3600, true,
            "定时备份间隔（秒）。默认 300 秒 = 5 分钟；改动前是写死的 5 分钟，现在可调。");

    // E5 修复（2026-12-18）：移除 blueprintLanguage / maxPathAttempts 两项自造死配置。
    // 原版 ConfigLoader（1.12.2 反编译）只有 populationLimit/lumberArea/folkTalking/
    // expensiveRecipes/materialReminder/stopRain/folkTalkingEnglish + 三张姓名表，根本没有这两项；
    // 主树当初加它们时即标注"改了暂无效果"——蓝图资源未按语言分目录、寻路用 MITE 原生 PathNavigate
    // 无"尝试次数"概念，接线无任何原版语义可依。留着只会误导玩家，故移除。

    // D7 补齐（2026-12-19）：把原版 ConfigLoader 的六项游戏性配置补回。接线遵循原版实证：
    // - populationLimit → 接 SimPopulationGrowth（原版 SimmodeStart:651-670 语义，主树有对应机制）
    // - stopRain        → 接 SimSaveScheduler 每 tick（原版 SimmodeStart:379/505/753 停雨），
    //                      MITE 无 setRaining(false)，用 World.setRainStrength(0F) 等价压制
    // - folkTalking     → 原版只控"我来了"语音（SoundRegistry.IM_READ_M/Y），MITE 无对应音效资源，
    //                      保留配置但不接线（注释说明，避免造原版没有的行为）
    // - lumberArea      → 原版只用于 JobBrickMaker/JobGlassMaker 的 JobTaskSearchForBlock 半径，
    //                      主树无这两个 Job，保留配置但不接线
    // - expensiveRecipes/materialReminder → 原版自身也只赋值、全源码零机制引用（死配置），
    //                      保留配置以完整对齐原版文件，但不接线
    // - folkTalkingEnglish → 原版只在 ConfigLoader 赋值、零引用，姓名语言已由 npcNameStyle 覆盖

    /** 城市人口上限（0=不限）。原版 ConfigLoader.populationLimit，默认 0。 */
    public static final ConfigInteger POPULATION_LIMIT = new ConfigInteger(
            "populationLimit", 0, 0, 1000, true,
            "城市人口上限（0=不限）。原版默认 0；达到上限后不再自然生成新市民。");

    /** 伐木/采集范围。原版 ConfigLoader.lumberArea，默认 60。 */
    public static final ConfigInteger LUMBER_AREA = new ConfigInteger(
            "lumberArea", 60, 1, 500, true,
            "伐木工/玻璃匠的搜索半径（原版默认 60）。当前移植版无这两个 Job，故仅保留配置。");

    /** 市民说话音效。原版 ConfigLoader.folkTalking，默认 true。 */
    public static final ConfigBoolean FOLK_TALKING = new ConfigBoolean(
            "folkTalking", true,
            "市民上岗时是否播放语音（原版默认开）。当前移植版无对应音效资源，故仅保留配置。");

    /** 昂贵配方。原版 ConfigLoader.useExpensiveRecipes，默认 false。 */
    public static final ConfigBoolean EXPENSIVE_RECIPES = new ConfigBoolean(
            "expensiveRecipes", false,
            "是否使用原版的昂贵配方（原版默认关）。原版此项自身未接线，故仅保留配置。");

    /** 缺料提醒间隔。原版 ConfigLoader.materialReminderInterval，默认 3，<=0 时回退 2000。 */
    public static final ConfigInteger MATERIAL_REMINDER = new ConfigInteger(
            "materialReminderInterval", 3, 1, 2000, true,
            "缺料提醒间隔（原版默认 3，<=0 回退 2000）。原版此项自身未接线，故仅保留配置。");

    /** 自动停雨。原版 ConfigLoader.stopRain，默认 false。 */
    public static final ConfigBoolean STOP_RAIN = new ConfigBoolean(
            "stopRain", false,
            "城市运行时自动停雨（原版默认关，每天多次检测并停雨）。开启后主世界降雨会被持续压制。");

    /** 市民姓名用英文（原版字段，已被 npcNameStyle 覆盖，保留供对照）。 */
    public static final ConfigBoolean FOLK_TALKING_ENGLISH = new ConfigBoolean(
            "folkTalkingEnglish", true,
            "原版姓名字段（当前由 npcNameStyle 覆盖，故仅保留配置）。");

    private static final List<ConfigBase<?>> VALUES = List.<ConfigBase<?>>of(
            NPC_NAME_STYLE, AUTO_SAVE_INTERVAL,
            POPULATION_LIMIT, LUMBER_AREA, FOLK_TALKING,
            EXPENSIVE_RECIPES, MATERIAL_REMINDER, STOP_RAIN, FOLK_TALKING_ENGLISH);

    private static final List<ConfigHotkey> NO_HOTKEYS = List.of();

    private static SimConfigs instance;

    private SimConfigs() {
        super("sim", NO_HOTKEYS, VALUES,
                "模拟城市（Simulated Town）：姓名风格 / 备份间隔");
    }

    /**
     * 客户端入口调用一次：登记进 ManyLib 的配置菜单，读入已有配置文件，
     * 并把取值接到 {@link SimConfig} 的读取入口。
     */
    public static void register() {
        if (instance != null) {
            return;
        }
        try {
            instance = new SimConfigs();
            ConfigManager.getInstance().registerConfig(instance);
            // 文件不存在时父类会写入一份默认值
            instance.load();
        } catch (Throwable t) {
            SimMod.LOGGER.warn("[Sim] ManyLib 配置注册失败，将使用默认值：{}", t.toString());
        }
        if (instance == null) {
            return;
        }
        // 传的是"读当前值"的 lambda（不是快照），所以在菜单里改完立即生效
        SimConfig.bind(
                () -> NPC_NAME_STYLE.getEnumValue().name(),
                AUTO_SAVE_INTERVAL::getIntegerValue,
                POPULATION_LIMIT::getIntegerValue,
                LUMBER_AREA::getIntegerValue,
                FOLK_TALKING::getBooleanValue,
                EXPENSIVE_RECIPES::getBooleanValue,
                MATERIAL_REMINDER::getIntegerValue,
                STOP_RAIN::getBooleanValue,
                FOLK_TALKING_ENGLISH::getBooleanValue);
        SimMod.LOGGER.info("[Sim] 已接入 ManyLib 配置菜单（config/sim.json）");
    }
}
