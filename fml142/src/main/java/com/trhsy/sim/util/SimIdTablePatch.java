package com.trhsy.sim.util;

import com.trhsy.sim.SimMod;
import net.minecraft.Block;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/**
 * 方块 ID 表扩容补丁 —— 让本模组在**没有安装 MITE-ITF** 的客户端上也能注册高位方块。
 *
 * <h3>根因（2026-11-06 实机日志 + 字节码实证）</h3>
 * R196 的 {@code Block} 里绝大多数按 blockID 索引的静态数组在 {@code <clinit>} 中是
 * {@code new boolean/int[4096]}（{@code blocksList} / {@code lightValue} /
 * {@code opaqueCubeLookup} / {@code canHaveLightValue} / ...），**唯独**
 * {@code is_normal_cube_lookup} 是 {@code public static final boolean[256]}。
 * {@code Block.<init>} 在客户端 {@code Block.java:781}（字节码 858）写
 * {@code is_normal_cube_lookup[blockID] = ...}，所以任何 blockID ≥ 256 的方块
 * 在构造时都会 {@code ArrayIndexOutOfBoundsException}。
 *
 * <p>本模组 ID 固定从 1780 起（{@code SimBlocks.nextId = 1780}）。此前能跑是因为部署端
 * 装了 {@code MITE-ITF R16e.jar}：ITF 的 {@code net.oilcake.mitelros.block.Blocks.<clinit>}
 * 反射取 {@code Block.class.getDeclaredField("is_normal_cube_lookup")}、去掉 FINAL、
 * {@code field.set(null, new boolean[4096])}（ITF 字节码 1338–1388 实证）。换到无 ITF 的
 * 客户端后，{@code SimBlocks.<clinit>} 在第一个方块就炸，后续配方 / 蓝图 / 创世界连锁
 * {@code NoClassDefFoundError}。
 *
 * <h3>本补丁的做法</h3>
 * 在**任何 Sim 方块构造之前**调用一次：遍历 {@code Block} 的静态基本类型数组，
 * 把长度仍停留在旧上限 256 的表扩容到 {@code Block.blocksList.length}(4096)，
 * 并用 {@code System.arraycopy} 保留原有 0–255 的值（比 ITF 直接换新数组更保守，
 * 不必重算原版方块的标记）。幂等：ITF 已扩到 4096 时直接跳过，不重复覆盖。
 *
 * <p>不硬编码字段名：按「static + 基本类型一维数组 + 长度 < target 且 ≥ 256」筛选，
 * 因此混淆字段名（客户端 jar 中为 {@code x}）或 deobf 名都能命中。
 * 写回先走普通反射（{@code setAccessible(true)} 在 Java 8 已可绕过 static final），
 * 失败再用 {@code sun.misc.Unsafe} 兜底；全程反射调用 Unsafe，编译期不依赖该内部类。
 */
public final class SimIdTablePatch {

    private static final int LEGACY_LIMIT = 256;
    private static boolean applied = false;

    private SimIdTablePatch() {
    }

    /**
     * 扩容 Block 的旧版 256 上限 ID 表。必须在 {@code SimBlocks} 类初始化之前调用。
     * 无论成功失败都只执行一次，避免重复刷日志。
     */
    public static synchronized void apply() {
        if (applied) {
            return;
        }
        applied = true;
        try {
            int target = Block.blocksList.length;
            int grown = 0;
            for (Field f : Block.class.getDeclaredFields()) {
                Class<?> type = f.getType();
                if (!Modifier.isStatic(f.getModifiers()) || !type.isArray()) {
                    continue;
                }
                Class<?> comp = type.getComponentType();
                if (!comp.isPrimitive()) {
                    continue;
                }
                f.setAccessible(true);
                Object old = f.get(null);
                if (old == null) {
                    continue;
                }
                int len = Array.getLength(old);
                // 只扩「旧 256 上限」这类按 blockID 索引的表；
                // 长度 < 256 的多半是按 metadata/方向索引的语义表，绝不乱动。
                if (len >= target || len < LEGACY_LIMIT) {
                    continue;
                }
                Object grownArray = Array.newInstance(comp, target);
                System.arraycopy(old, 0, grownArray, 0, len);
                if (forceSet(f, grownArray)) {
                    int after = Array.getLength(f.get(null));
                    if (after == target) {
                        grown++;
                        SimMod.LOGGER.info("[Sim] ID 表扩容：{} {} -> {}（保留原 {} 项）",
                                f.getName(), len, after, len);
                    } else {
                        SimMod.LOGGER.error("[Sim] ID 表扩容校验失败：{} 实际长度 {}", f.getName(), after);
                    }
                } else {
                    SimMod.LOGGER.error("[Sim] ID 表扩容写入失败：{}（高位方块注册可能崩溃）", f.getName());
                }
            }
            if (grown == 0) {
                SimMod.LOGGER.info("[Sim] ID 表无需扩容（已由 ITF 等扩容，或长度均为 4096）");
            } else {
                SimMod.LOGGER.info("[Sim] ID 表扩容完成，共 {} 张表", grown);
            }
        } catch (Throwable t) {
            SimMod.LOGGER.error("[Sim] ID 表扩容异常（高位方块注册可能崩溃）", t);
        }
    }

    /** 写回静态（可能是 final）字段：普通反射优先，Unsafe 兜底。 */
    private static boolean forceSet(Field field, Object value) {
        try {
            // Java 8：去掉 FINAL 修饰，避免部分 JDK 的 FieldAccessor 仍做只读检查。
            // Java 12+ 屏蔽了 Field.modifiers，取不到就忽略（setAccessible(true) 本身已足够）。
            try {
                Field mods = Field.class.getDeclaredField("modifiers");
                mods.setAccessible(true);
                int m = field.getModifiers();
                if ((m & Modifier.FINAL) != 0) {
                    mods.setInt(field, m & ~Modifier.FINAL);
                }
            } catch (Throwable ignored) {
                // 非 Java 8 环境：走下面的普通 set / Unsafe
            }
            field.set(null, value);
            return true;
        } catch (Throwable t) {
            SimMod.LOGGER.warn("[Sim] {} 普通反射写入失败，尝试 Unsafe：{}", field.getName(), t.toString());
        }
        try {
            Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
            Field theUnsafe = unsafeClass.getDeclaredField("theUnsafe");
            theUnsafe.setAccessible(true);
            Object unsafe = theUnsafe.get(null);
            Method baseMethod = unsafeClass.getMethod("staticFieldBase", Field.class);
            Method offsetMethod = unsafeClass.getMethod("staticFieldOffset", Field.class);
            Method putMethod = unsafeClass.getMethod("putObjectVolatile", Object.class, long.class, Object.class);
            Object base = baseMethod.invoke(unsafe, field);
            long offset = ((Number) offsetMethod.invoke(unsafe, field)).longValue();
            putMethod.invoke(unsafe, base, offset, value);
            return true;
        } catch (Throwable t) {
            SimMod.LOGGER.error("[Sim] Unsafe 兜底写入同样失败", t);
            return false;
        }
    }
}
