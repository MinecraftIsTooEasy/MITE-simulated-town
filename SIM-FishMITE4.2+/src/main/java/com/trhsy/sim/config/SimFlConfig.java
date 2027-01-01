package com.trhsy.sim.config;

import java.nio.file.Path;
import java.util.List;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

import com.trhsy.sim.SimMod;

/**
 * FishLoader 4.2.3 原生配置接入（替代 ManyLib 可选客户端依赖）。
 *
 * <p>用 {@link ModConfigSpec} 声明原版 ConfigLoader 的 9 项配置，经
 * {@link ModContainer#registerConfig} 注册到 FL 的配置菜单（{@code config/sim.json}），
 * 再把每个 {@link ModConfigSpec.ConfigValue}（本身实现 {@link java.util.function.Supplier}）
 * 直接绑到 {@link SimConfig#bind}。因此客户端配置界面修改后立即生效，完全不需要 ManyLib。
 */
public final class SimFlConfig {
    private static boolean registered;

    private SimFlConfig() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        try {
            ModConfigSpec.Builder b = new ModConfigSpec.Builder();
            b.translation("config.tab.generic").comment("模拟城市（Simulated Town）设置");

            ModConfigSpec.ConfigValue<String> npcNameStyle = b
                    .translation("config.name.npcNameStyle")
                    .comment("市民姓名风格：auto=跟随游戏语言（原版行为）/ zh=强制中文 / en=强制英文。")
                    .defineInList("npcNameStyle", "auto", List.of("auto", "zh", "en"));

            ModConfigSpec.IntValue autoSaveInterval = b
                    .translation("config.name.autoSaveInterval")
                    .comment("定时备份间隔（秒），默认 300 秒，范围 30~3600。")
                    .defineInRange("autoSaveInterval", 300, 30, 3600);

            ModConfigSpec.IntValue populationLimit = b
                    .translation("config.name.populationLimit")
                    .comment("城市人口上限（0=不限），原版默认 0。")
                    .defineInRange("populationLimit", 0, 0, 1000);

            ModConfigSpec.IntValue lumberArea = b
                    .translation("config.name.lumberArea")
                    .comment("伐木工/玻璃匠的搜索半径，原版默认 60。")
                    .defineInRange("lumberArea", 60, 1, 500);

            ModConfigSpec.BooleanValue folkTalking = b
                    .translation("config.name.folkTalking")
                    .comment("右键市民时是否播放问候语音（原版默认开）。")
                    .define("folkTalking", true);

            ModConfigSpec.BooleanValue expensiveRecipes = b
                    .translation("config.name.expensiveRecipes")
                    .comment("是否使用原版的昂贵配方（原版默认关，原版此项自身未接线）。")
                    .define("expensiveRecipes", false);

            ModConfigSpec.IntValue materialReminder = b
                    .translation("config.name.materialReminderInterval")
                    .comment("缺料提醒间隔（原版默认 3，<=0 回退 2000）。")
                    .defineInRange("materialReminderInterval", 3, 1, 2000);

            ModConfigSpec.BooleanValue stopRain = b
                    .translation("config.name.stopRain")
                    .comment("城市运行时自动停雨（原版默认关）。")
                    .define("stopRain", false);

            ModConfigSpec.BooleanValue folkTalkingEnglish = b
                    .translation("config.name.folkTalkingEnglish")
                    .comment("原版姓名字段（当前由 npcNameStyle 覆盖，仅保留对照）。")
                    .define("folkTalkingEnglish", true);

            ModConfigSpec spec = b.build();
            new ModContainer(SimMod.MOD_ID).registerConfig(ModConfig.Type.CLIENT, spec, "sim.json");
            // ModConfigSpec.load 内部会按 spec 的 editorRoot 注册到 ConfigAccess（配置菜单），
            // 并读取/生成 config/sim.json；不要手动 attach 空 ConfigRoot，否则菜单条目为 0。
            Path path = java.nio.file.Paths.get("config", "sim.json");
            spec.load(path);

            SimConfig.bind(npcNameStyle, autoSaveInterval, populationLimit, lumberArea,
                    folkTalking, expensiveRecipes, materialReminder, stopRain, folkTalkingEnglish);
            SimMod.LOGGER.info("[Sim] 已接入 FishLoader 配置菜单（config/sim.json）");
        } catch (Throwable t) {
            SimMod.LOGGER.warn("[Sim] FishLoader 配置注册失败，将使用默认值：{}", t.toString());
        }
    }
}
