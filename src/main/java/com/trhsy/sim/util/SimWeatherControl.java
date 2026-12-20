package com.trhsy.sim.util;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.config.SimConfig;
import net.minecraft.World;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

/**
 * 城市自动停雨（D7，对齐原版 {@code ConfigLoader.configStopRain}）。
 *
 * <p>原版 1.12.2 用 {@code WorldInfo.setRaining(false)} 停雨
 * （{@code SimmodeStart.java:379/505/753}：下雨且 rainTime>1 时关雨 + 全服广播
 * {@code chat.sim.xiayu}）。</p>
 *
 * <p><b>MITE 1.6.4 无 {@code WorldInfo.setRaining}</b>：其天气是事件驱动的，
 * {@code World.updateWeatherFlags()}（反编译 :6783-6808）每 tick 按
 * {@code current_weather_event} 重算私有字段 {@code is_precipitating} / {@code is_storming}，
 * {@code updateWeather()}（:3342-3360）再据此把 {@code rainingStrength} 拉向 1.0。
 * 公开 API 只有 {@code World.setRainStrength(float)}（:5412），但它只改强度、改不了判定。</p>
 *
 * <p><b>本实现</b>：每 tick 若配置为停雨且正在下雨，反射把 {@code is_precipitating} /
 * {@code is_storming} 置 false、清掉当前天气事件、并 {@code setRainStrength(0F)}——
 * 等价于原版 {@code setRaining(false)} 的效果（世界判定为不下雨 + 渲染强度归零）。
 * 字段名全部来自 {@code net.minecraft.Block/net/minecraft/World.java} 反编译实证，
 * 反射失败只记日志、不影响游戏。每个游戏日只广播一次，避免刷屏。</p>
 */
public final class SimWeatherControl {

    /** 每个世界最后一次广播停雨的游戏日（避免每 tick 刷屏）。 */
    private static final Map<Integer, Integer> LAST_NOTICE_DAY = new HashMap<>();

    private static Field fPrecipitating;
    private static Field fStorming;
    private static Field fWeatherEvent;
    private static boolean reflectInit;
    private static boolean reflectFailed;

    private SimWeatherControl() {
    }

    /** 服务端每 tick 调用（由 {@code SimSaveScheduler.onServerTick} 转发）。 */
    public static void onServerTick(World world) {
        if (world == null || world.isRemote) {
            return;
        }
        if (!SimConfig.stopRain()) {
            return;
        }
        boolean raining;
        try {
            raining = world.isPrecipitating(false);
        } catch (Throwable t) {
            return;
        }
        if (!raining) {
            return;
        }

        boolean suppressed = suppressViaReflection(world);
        // 反射失败也要压渲染强度，至少视觉上停雨
        world.setRainStrength(0.0F);

        int day = world.getDayOfWorld();
        int key = System.identityHashCode(world);
        Integer last = LAST_NOTICE_DAY.get(key);
        if (last == null || last != day) {
            LAST_NOTICE_DAY.put(key, day);
            try {
                net.minecraft.server.MinecraftServer server = net.minecraft.server.MinecraftServer.getServer();
                if (server != null) {
                    server.getConfigurationManager().sendChatMsg(
                            net.minecraft.ChatMessageComponent.createFromTranslationKey("chat.sim.xiayu"));
                }
            } catch (Throwable ignored) {
                // 广播失败不影响停雨本体
            }
            SimMod.LOGGER.info("[Sim] 自动停雨（反射压制={}，游戏日 {}）", suppressed, day);
        }
    }

    /** 切档 / 重进时清理按世界 identity 缓存的广播日。 */
    public static void reset() {
        LAST_NOTICE_DAY.clear();
    }

    private static boolean suppressViaReflection(World world) {
        if (!reflectInit) {
            reflectInit = true;
            try {
                fPrecipitating = findField(World.class, "is_precipitating");
                fStorming = findField(World.class, "is_storming");
                fWeatherEvent = findField(World.class, "current_weather_event");
            } catch (Throwable t) {
                reflectFailed = true;
                SimMod.LOGGER.warn("[Sim] 停雨反射字段定位失败（将只压渲染强度）：{}", t.toString());
            }
        }
        if (reflectFailed || fPrecipitating == null) {
            return false;
        }
        try {
            fPrecipitating.setBoolean(world, false);
            if (fStorming != null) {
                fStorming.setBoolean(world, false);
            }
            if (fWeatherEvent != null) {
                fWeatherEvent.set(world, null);
            }
            return true;
        } catch (Throwable t) {
            SimMod.LOGGER.warn("[Sim] 停雨反射写入失败（将只压渲染强度）：{}", t.toString());
            return false;
        }
    }

    private static Field findField(Class<?> cls, String name) throws NoSuchFieldException {
        Class<?> c = cls;
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                c = c.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }
}
