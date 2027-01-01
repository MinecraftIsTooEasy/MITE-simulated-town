package com.trhsy.sim.util;

import com.trhsy.sim.SimMod;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

/**
 * 修 MITE {@code RenderBlocks.minecraftRB} 为 {@code null} 导致掉落物渲染崩溃。
 *
 * <h3>实机崩溃（2026-11-08 11:13，MITE-SIM 无 ITF 端）</h3>
 * <pre>
 * java.lang.NullPointerException
 *   at net.minecraft.bfr.setRenderBoundsForNonStandardFormBlock(RenderBlocks.java:379)
 *   at net.minecraft.bfr.a(RenderBlocks.java:9328)      // renderBlockAsItem
 *   at net.minecraft.bgw.a(RenderItem.java:149)         // RenderItem 渲染掉落方块
 * EntityItem: 地毯 x 1 / 床 x 1
 * </pre>
 * 只有<b>非标准形态方块</b>（地毯、床、栅栏……）的掉落物会崩；普通整方块掉落物走
 * {@code setRenderBoundsForStandardFormBlock}，不碰 {@code minecraftRB}，所以平时看不到。
 *
 * <h3>根因（字节码实证，非推测）</h3>
 * {@code RenderItem}（运行时 {@code net.minecraft.bgw}）在构造器里
 * {@code this.i = new bfr()} —— 自己 new 了一个 {@code RenderBlocks}。而 {@code bfr} 的
 * 两个构造器都会执行 {@code this.o = atv.w()}：
 * <pre>
 *   72: invokestatic  atv.w:()Latv;     // getstatic atv.O（Minecraft 单例）
 *   76: putfield      bfr.o:Latv;       // private final
 * </pre>
 * {@code atv.w()} 只是 {@code return O}。只要该 {@code bfr} 实例创建时 {@code atv.O} 还是
 * {@code null}，{@code o} 就<b>永久为 null</b>（final，之后再没人写）。
 * 之后任何一次 {@code this.o.u.k}（{@code gameSettings.ambientOcclusion}）就是 NPE ——
 * 崩溃行 379 = 该方法行号表 {@code line 379: 86}，pc 86 起正是
 * {@code this.minecraftRB.gameSettings.ambientOcclusion >= 2 && ...}。
 *
 * <h3>为什么不 @Shadow / 不写 deobf 类型</h3>
 * FML v1.4.2 自带映射表实证（{@code FishModLoader-v1.4.2.jar}）：
 * <pre>
 *   class.mapping:  bfr : net/minecraft/bfr          // 类名不变，只加包前缀
 *   field.mapping:  bfr.oLatv; : net/minecraft/bfr.o // 字段名、类型都不变（atv，不是 Minecraft）
 * </pre>
 * 也就是说 {@code net.minecraft.bfr.o} 的<b>声明类型是 {@code atv}</b>。若在 Mixin 里写
 * {@code @Shadow private Minecraft o;}，描述符 {@code Lnet/minecraft/Minecraft;} 与真实的
 * {@code Latv;} 不符，Mixin 会报 "not located in target class"。所以本类全程用反射：
 * <ol>
 *   <li>按名字 {@code o} 找到字段（{@code bfr} 里类型为引用类型的字段只有这一个）；</li>
 *   <li>用 {@code o.getType()} 拿到 {@code atv} 的 Class —— <b>不硬编码任何一个 deobf 名</b>；</li>
 *   <li>在该 Class 上找「静态 + 类型等于自身」的字段，即 {@code public static atv O} 单例；</li>
 *   <li>把 {@code null} 的 {@code o} 写成该单例。</li>
 * </ol>
 *
 * <p>写 final 字段：Java 8 下 {@code Field.set} 在 {@code setAccessible(true)} 后允许改
 * 实例 final 字段；失败再退 {@code sun.misc.Unsafe.putObject}。JDK 8 默认
 * {@code -XX:-TrustFinalNonStaticFields}，JIT <b>不会</b>把实例 final 字段折叠成立即常量，
 * 所以改完后原方法体内的 {@code getfield bfr.o} 能读到新值。</p>
 */
public final class SimRenderBlocksPatch {

    /** {@code bfr.o}，类型为 {@code atv}（Minecraft）。 */
    private static Field rbMcField;
    /** {@code atv.O}，{@code public static atv}，即 Minecraft 单例。 */
    private static Field mcSingletonField;

    private static boolean resolved;
    private static boolean disabled;
    private static boolean reported;
    private static int calls;

    private SimRenderBlocksPatch() {
    }

    /**
     * 在 {@code RenderBlocks} 每次设置渲染边界前调用：保证 {@code minecraftRB} 指向活着的
     * Minecraft 单例。幂等，修好后只剩一次引用比较。
     */
    public static void ensure(Object renderBlocks) {
        if (renderBlocks == null || disabled) {
            return;
        }
        try {
            if (!resolved) {
                resolve(renderBlocks.getClass());
            }
            if (disabled) {
                return;
            }
            calls++;
            Object current = rbMcField.get(renderBlocks);
            Object real = mcSingletonField.get(null);
            if (real == null) {
                return;
            }
            if (current == real) {
                return;
            }
            write(renderBlocks, real);
            if (!reported) {
                reported = true;
                SimMod.LOGGER.warn("[Sim] 已修正 RenderBlocks.minecraftRB（{} → {}）。掉落物渲染 NPE 应消失；"
                        + "这是 MITE 渲染器在 Minecraft 单例就绪前构造的遗留问题。", current, real);
            }
        } catch (Throwable t) {
            disabled = true;
            SimMod.LOGGER.warn("[Sim] 渲染兜底已停用（{}）。", t.toString());
        }
    }

    /** 诊断用：本次会话兜底被调用的次数。 */
    public static int calls() {
        return calls;
    }

    private static void resolve(Class<?> rbClass) {
        Field found = null;
        for (Field f : rbClass.getDeclaredFields()) {
            if (!"o".equals(f.getName())) {
                continue;
            }
            if (f.getType().isPrimitive() || f.getType().isArray()) {
                continue;
            }
            found = f;
            break;
        }
        if (found == null) {
            // 名字被改动过时的退路：bfr 里唯一的引用类型实例字段就是 minecraftRB
            for (Field f : rbClass.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                if (f.getType().isPrimitive() || f.getType().isArray()) {
                    continue;
                }
                if (found != null) {
                    found = null;
                    break;   // 不唯一，放弃
                }
                found = f;
            }
        }
        if (found == null) {
            disabled = true;
            SimMod.LOGGER.warn("[Sim] 未在 {} 中定位 minecraftRB 字段，渲染兜底停用。", rbClass.getName());
            return;
        }
        found.setAccessible(true);

        Class<?> mcClass = found.getType();
        Field singleton = null;
        for (Field f : mcClass.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers())) {
                continue;
            }
            if (f.getType() == mcClass) {
                singleton = f;
                break;
            }
        }
        if (singleton == null) {
            disabled = true;
            SimMod.LOGGER.warn("[Sim] 未在 {} 中定位 Minecraft 单例字段，渲染兜底停用。", mcClass.getName());
            return;
        }
        singleton.setAccessible(true);

        rbMcField = found;
        mcSingletonField = singleton;
        resolved = true;
        SimMod.LOGGER.info("[Sim] 渲染兜底就绪：{}.{}({}) ← {}.{}",
                rbClass.getName(), found.getName(), mcClass.getName(),
                mcClass.getName(), singleton.getName());
    }

    private static void write(Object target, Object value) throws Exception {
        try {
            rbMcField.set(target, value);
        } catch (Throwable t) {
            // final 字段在个别 JVM 上拒绝反射写入，退 Unsafe（不做内存屏障，仅改对象引用）
            Object unsafe = UnsafeHolder.UNSAFE;
            if (unsafe == null) {
                throw t instanceof Exception ? (Exception) t : new IllegalStateException(t);
            }
            long offset = UnsafeHolder.objectFieldOffset(unsafe, rbMcField);
            UnsafeHolder.putObject(unsafe, target, offset, value);
        }
    }

    /** 延迟初始化的 Unsafe 包装（拿不到就整体退化，不影响游戏）。 */
    private static final class UnsafeHolder {
        static final Object UNSAFE;
        static final java.lang.reflect.Method PUT_OBJECT;
        static final java.lang.reflect.Method OBJECT_FIELD_OFFSET;

        static {
            Object u = null;
            java.lang.reflect.Method put = null;
            java.lang.reflect.Method off = null;
            try {
                Class<?> c = Class.forName("sun.misc.Unsafe");
                Field f = c.getDeclaredField("theUnsafe");
                f.setAccessible(true);
                u = f.get(null);
                put = c.getMethod("putObject", Object.class, long.class, Object.class);
                off = c.getMethod("objectFieldOffset", Field.class);
            } catch (Throwable ignored) {
                u = null;
            }
            UNSAFE = u;
            PUT_OBJECT = put;
            OBJECT_FIELD_OFFSET = off;
        }

        static long objectFieldOffset(Object unsafe, Field f) throws Exception {
            return (Long) OBJECT_FIELD_OFFSET.invoke(unsafe, f);
        }

        static void putObject(Object unsafe, Object target, long offset, Object value) throws Exception {
            PUT_OBJECT.invoke(unsafe, target, offset, value);
        }
    }
}
