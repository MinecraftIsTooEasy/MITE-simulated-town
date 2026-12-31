package com.trhsy.sim;

import com.trhsy.sim.building.BlueprintRegistry;
import com.trhsy.sim.client.SimClientEvent;
import com.trhsy.sim.config.SimConfigs;
import net.fabricmc.api.ClientModInitializer;

/**
 * 模拟城市 —— 客户端入口点（FML "client"）。
 *
 * <p>只放纯客户端的东西：按键绑定、HUD、GUI 注册、材质与模型注册。
 * 服务端不会加载本类，因此这里可以安全引用渲染类。
 */
public class SimClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        SimMod.LOGGER.info("[Sim] 客户端初始化");
        // 配置：统一挂在 ManyLib 的配置菜单里（config/sim.json）。
        // ManyLib 现已改为【可选】客户端依赖（不再写进 fml.mod.json 的 depends），
        // 这样专用服务端（不装 ManyLib）也能正常加载本模组；同时客户端若没装 ManyLib
        // 也不应崩溃。因此先探测 ManyLib 类是否存在，存在才注册配置菜单，否则走默认值。
        try {
            Class.forName("fi.dy.masa.malilib.config.SimpleConfigs");
            SimConfigs.register();
        } catch (Throwable t) {
            SimMod.LOGGER.warn("[Sim] 未检测到 ManyLib，配置菜单不可用，将使用默认配置值");
        }
        SimClientEvent.register();
        // 按键绑定（原版 KeyboardManager 的 H 键空壳，经 RIC Keybinding/Tick 钩子接入）
        com.trhsy.sim.key.KeyboardManager.init();
        // 蓝图清单（客户端也要有：蓝图选择界面需要名称/尺寸/费用）
        BlueprintRegistry.ensureLoaded();
        // HUD（原版 GuiHud）、图标与模型注册

        // 2026-10-06 诊断：用户反馈创造模式物品栏 / 物品提示里大量英文方块名。
        // 静态推理查不出根因（lang 键与 setUnlocalizedName 都对得上），故直接实测。
        //
        // ⚠ 2026-10-07 修正（首版完全失效，教训已入 MEMORY.md）：
        //   ① **时机错**：本入口早于 `registry` 入口跑，实测日志里诊断段插在
        //      "已注册 13 个方块"**之前**，只扫到 MITE 自带方块（id=58 工作台），
        //      我们的方块一个都没扫到 → 必须挪到 `Handlers.Initialization.onClientStarted`
        //      （客户端启动完毕：方块表已注册、I18n 已就绪，三个条件同时满足）。
        //   ② **I18n 未就绪**：`I18n.i18nLocale` 在本入口阶段仍是 null，
        //      调 `I18n.getString` 直接 NPE（"Cannot invoke Locale.translateKey because
        //      I18n.i18nLocale is null"）。
        scheduleNameSelfCheck();
    }

    /**
     * 挂一次性延迟自检：等 {@code Handlers.Initialization.onClientStarted} 触发
     * （客户端启动完毕 → 方块/物品表已注册、I18n 已就绪）时再跑一次。
     *
     * <p>RIC 只有 {@code onServerTick} 这种服务端钩子，没有客户端 tick 钩子，
     * 所以用 {@code onClientStarted} 是唯一时机正确的落点。</p>
     */
    private static void scheduleNameSelfCheck() {
        try {
            moddedmite.rustedironcore.api.event.Handlers.Initialization.register(
                    new moddedmite.rustedironcore.api.event.listener.IInitializationListener() {
                        @Override
                        public void onClientStarted(net.minecraft.Minecraft client) {
                            try {
                                selfCheckNames();
                            } catch (Throwable t) {
                                SimMod.LOGGER.warn("[Sim][诊断] 显示名自检失败: {}", t.toString());
                            }
                        }
                    });
        } catch (Throwable t) {
            SimMod.LOGGER.warn("[Sim][诊断] 自检调度失败: {}", t.toString());
        }
    }

    /**
     * 遍历 {@code Block.blocksList} / {@code Item.itemsList}，把本模组注册的那些打印出来。
     *
     * <p>判读要点：</p>
     * <ul>
     *   <li>{@code unlocalizedName} 是 {@code tile.xxx} / {@code item.xxx} 而
     *       {@code localized} 原样等于它 → <b>该键在 lang 里缺失</b>（会显示成 key 本身）；</li>
     *   <li>若所有键明明在 {@code assets/sim/lang/zh_CN.lang} 里却仍原样显示，
     *       说明<b>lang 整体没被加载</b>（不是单个键缺失）。</li>
     * </ul>
     */
    private static void selfCheckNames() {
        int missing = 0;
        int total = 0;
        if (!i18nReady()) {
            SimMod.LOGGER.warn("[Sim][诊断] I18n 尚未就绪（i18nLocale 为 null），本轮自检跳过");
            return;
        }
        net.minecraft.Block[] blocks = net.minecraft.Block.blocksList;
        for (int id = 0; id < blocks.length && id < 1024; id++) {
            net.minecraft.Block b = blocks[id];
            if (b == null || !isOurs(b.getUnlocalizedName())) {
                continue;
            }
            String un = b.getUnlocalizedName();
            String loc;
            try {
                loc = b.getLocalizedName();
            } catch (Throwable t) {
                loc = "<抛异常:" + t + ">";
            }
            total++;
            boolean bad = loc.equals(un) || loc.equals(un + ".name");
            if (bad) {
                missing++;
            }
            SimMod.LOGGER.info("[Sim][诊断] 方块 id={} key={} 显示名={}{}",
                    id, un + ".name", loc, bad ? "  <<< 未翻译" : "");
        }
        net.minecraft.Item[] items = net.minecraft.Item.itemsList;
        for (int id = 0; id < items.length && id < 1024; id++) {
            net.minecraft.Item it = items[id];
            if (it == null) {
                continue;
            }
            String un = it.getUnlocalizedName();
            if (!isOurs(un)) {
                continue;
            }
            String loc;
            try {
                loc = it.getItemStackDisplayName(new net.minecraft.ItemStack(it, 1, 1));
            } catch (Throwable t) {
                loc = "<构造失败:" + t + ">";
            }
            total++;
            boolean bad = loc.equals(un) || loc.equals(un + ".name");
            if (bad) {
                missing++;
            }
            SimMod.LOGGER.info("[Sim][诊断] 物品 id={} key={} 显示名={}{}",
                    id, un + ".name", loc, bad ? "  <<< 未翻译" : "");
        }
        // 创造模式物品栏标题：MITE 用 "itemGroup." + 构造参数（源码实证 CreativeTabs.getTranslatedTabLabel）
        String tabKey = "itemGroup." + com.trhsy.sim.creativetab.SimCreativeTabs.TAB.getTabLabel();
        String tabLoc = net.minecraft.I18n.getString(tabKey);
        boolean tabBad = tabKey.equals(tabLoc);
        if (tabBad) {
            missing++;
        }
        total++;
        SimMod.LOGGER.info("[Sim][诊断] 创造栏 key={} 显示名={}{}",
                tabKey, tabLoc, tabBad ? "  <<< 未翻译" : "");
        SimMod.LOGGER.info("[Sim][诊断] 共检查 {} 项，未翻译 {} 项", total, missing);

        // 哨兵：把几个关键键直接打出来，用来确认「到底加载了哪个 lang 文件」。
        // 判读：若下面显示的是英文原文，说明加载的是 en_US.json（英文环境下这是正常的）；
        // 若显示中文，说明 zh_CN.json 生效。两者都不是键本身 ⇒ 翻译链路通。
        SimMod.LOGGER.info("[Sim][诊断][哨兵] 当前语言={}",
                net.minecraft.Minecraft.getMinecraft().gameSettings.language);
        for (String probe : new String[]{
                "itemGroup.SimulatedTown", "tile.tinWorkbench.name", "tile.lightBox.name",
                "tile.compositeBrick.name", "item.tinIngot.name", "config.name.npcNameStyle"}) {
            SimMod.LOGGER.info("[Sim][诊断][哨兵] {} -> {}", probe, net.minecraft.I18n.getString(probe));
        }
    }

    /**
     * 本模组注册的<b>精确</b> unlocalizedName 白名单（去掉 {@code tile./item.} 前缀后的裸名）。
     *
     * <p>⚠ 2026-10-07：**别再用"名字里含 tin/Box 之类"的模糊匹配**。首版用模糊匹配，
     * 结果把 MITE 自带的原版工作台（{@code tile.workbench.name}，因含 "workbench" 被命中）
     * 也当成我们的项打了出来，掩盖了真正的问题——我们的方块压根没被扫到。
     * 名单从源码全量提取：{@code setUnlocalizedName("x")} 27 个（物品为主）
     * + {@code BlockBase} 构造器第 3 参的 5 个方块名。</p>
     */
    private static final java.util.Set<String> OURS = java.util.Set.of(
            // 方块（BlockBase 构造器第 3 参 / setUnlocalizedName）
            "cheeseBlock", "compositeBrick", "controlBox", "lightBox", "markerBar",
            "blockSpecial", "tinBlock", "tinOre", "tinWorkbench", "fluidMilk", "fluidMilkStill",
            // 物品
            "drinkBeer", "drinkBeerEmpty", "foodBurger", "foodCheeseburger",
            "foodFries", "simReel",
            "tinAxe", "tinBattleAxe", "tinBoots", "tinChestplate", "tinHatchet",
            "tinHelmet", "tinHoe", "tinIngot", "tinKnife", "tinLeggings", "tinMattock",
            "tinNugget", "tinPickaxe", "tinScythe", "tinShears", "tinShovel", "tinSword",
            "tinWarHammer");

    /**
     * 判断某个 unlocalizedName 是否属于本模组。
     *
     * <p>注意<b>不能</b>靠 namespace 字段判断——MITE 的 {@code Block.getUnlocalizedName()}
     * 永远返回 {@code "tile." + unlocalizedName}，没有域前缀，只能按裸名精确比对。</p>
     */
    private static boolean isOurs(String unlocalizedName) {
        if (unlocalizedName == null) {
            return false;
        }
        String n = unlocalizedName;
        if (n.startsWith("tile.")) {
            n = n.substring(5);
        } else if (n.startsWith("item.")) {
            n = n.substring(5);
        }
        return OURS.contains(n);
    }

    /** {@link net.minecraft.I18n} 在客户端启动完成前 {@code i18nLocale} 是 null，直接调会 NPE。 */
    private static boolean i18nReady() {
        try {
            net.minecraft.I18n.getString("sim.diagnostic.probe");
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

}
