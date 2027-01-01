package com.trhsy.sim.registry;

import net.minecraft.EntityTypes;
import net.minecraft.TileEntity;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

/**
 * 实体 / TileEntity 注册助手（FML 1.4.2 版）。
 *
 * <p>1.6.4 的 {@code EntityTypes.addMapping(Class,String,int)} 与
 * {@code TileEntity.addMapping(Class,String)} 都是 {@code private static}——
 * RIC 平台上有公开 API，FML 1.4.2 没有，这里统一用反射调用。
 * MITF 运行时 jar 的方法名是可读的（仅字段混淆），因此直接按可读名查找即可；
 * 再兜底试混淆名 {@code a}。</p>
 *
 * <p><b>为什么放在非 mixin 包</b>：原 {@code com.trhsy.sim.mixin.EntityTypesMixin}
 * 虽然没有任何 mixin 注解，但所在包被 {@code PackageMarker} 注册成 mixin 包，
 * FML 在类加载期禁止从包外直接引用 mixin 包内的类
 * （{@code IllegalClassLoadError: ... is in a defined mixin package ... and cannot
 * be referenced directly}），导致 {@code SimEvent.registerAll} 第 45 行崩溃。
 * 这里把纯反射工具逻辑迁到普通包，彻底避开该限制。</p>
 */
public final class SimRegistry {

    private SimRegistry() {
    }

    /** 注册市民实体（自动挑一个未占用的实体 ID）。 */
    public static void registerSimNpc() {
        int id = nextFreeEntityTypeId();
        invokeEntityAddMapping(com.trhsy.sim.entity.EntityNpc.class, "SimNpc", id);
    }

    /** 注册三个 TileEntity（名称即 NBT save-key，须唯一稳定）。 */
    public static void registerTileEntities() {
        invokeTileAddMapping(com.trhsy.sim.tileentity.TileEntityPath.class, "SimPathBox");
        invokeTileAddMapping(com.trhsy.sim.tileentity.TileEntityFarm.class, "SimFarmingBox");
        invokeTileAddMapping(com.trhsy.sim.tileentity.TileEntityMine.class, "SimMiningBox");
    }

    // ---------------------------------------------------------------- 内部

    private static void invokeEntityAddMapping(Class<?> cls, String name, int id) {
        Exception last = null;
        for (String mn : new String[]{"addMapping", "a"}) {
            for (Method m : EntityTypes.class.getDeclaredMethods()) {
                if (!m.getName().equals(mn)) {
                    continue;
                }
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 3 && p[0] == Class.class && p[1] == String.class && p[2] == int.class) {
                    try {
                        m.setAccessible(true);
                        m.invoke(null, cls, name, id);
                        com.trhsy.sim.SimMod.LOGGER.info("[Sim] 实体注册成功: {} -> {} (id={})", name, cls.getSimpleName(), id);
                        return;
                    } catch (Exception e) {
                        last = e;
                    }
                }
            }
        }
        throw new IllegalStateException("EntityTypes.addMapping 反射失败", last);
    }

    private static void invokeTileAddMapping(Class<?> cls, String id) {
        Exception last = null;
        for (String mn : new String[]{"addMapping", "a"}) {
            for (Method m : TileEntity.class.getDeclaredMethods()) {
                if (!m.getName().equals(mn)) {
                    continue;
                }
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 2 && p[0] == Class.class && p[1] == String.class) {
                    try {
                        m.setAccessible(true);
                        m.invoke(null, cls, id);
                        return;
                    } catch (Exception e) {
                        last = e;
                    }
                }
            }
        }
        throw new IllegalStateException("TileEntity.addMapping 反射失败", last);
    }

    /**
     * 找一个未占用的实体类型 ID：扫 {@code EntityTypes.a}（id→Class 的 HashMap）取 max+1；
     * 反射失败则回退固定值 150（远高于原版/MITE 全部实体）。
     */
    @SuppressWarnings("unchecked")
    private static int nextFreeEntityTypeId() {
        try {
            for (Field f : EntityTypes.class.getDeclaredFields()) {
                if (!HashMap.class.isAssignableFrom(f.getType())) {
                    continue;
                }
                f.setAccessible(true);
                Object o = f.get(null);
                if (!(o instanceof Map)) {
                    continue;
                }
                int max = -1;
                for (Object k : ((Map<Object, Object>) o).keySet()) {
                    if (k instanceof Integer) {
                        max = Math.max(max, (Integer) k);
                    }
                }
                if (max >= 0) {
                    return max + 1;
                }
            }
        } catch (Throwable ignored) {
        }
        return 150;
    }
}
