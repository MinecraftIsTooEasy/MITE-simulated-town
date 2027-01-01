package com.trhsy.sim.client;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.entity.EntityNpc;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;

/**
 * 客户端专用注册枢纽（FML 1.4.2：无任何客户端注册事件，全部走反射）。
 *
 * <p><b>为什么单独一个类</b>：{@link RenderNpc} 的继承链里含渲染类（客户端专有），
 * 若把注册写在 common 类里，服务端加载时会连带解析渲染类而崩溃。
 * 这里的注册动作只从 {@link SimClient} 触发（preInit 里 {@code Class.forName("net.minecraft.bgl")}
 * 探测到客户端后才调用），服务端不会执行。
 *
 * <h3>RenderManager（{@code bgl}）注册时序（2026-10-31 / 2026-11-07 javap 实证）</h3>
 * <ul>
 *   <li>静态块只有 {@code a = new bgl()}；私有构造器里 {@code q = new HashMap()} 后
 *       <b>立即</b> put 全部原版渲染器（只 new 渲染器对象，不依赖 GL/世界实例）。</li>
 *   <li>因此无论何时触发类初始化，map 都已填满且<b>不会重建</b>——之后 put 我们的
 *       {@code EntityNpc → RenderNpc} 即可，时序安全。</li>
 *   <li>{@code q} 是 private 字段，必须 {@code setAccessible(true)}。</li>
 *   <li><b>⚠ 但只 put 不够（2026-11-07 实机崩溃修复）</b>：{@code bgl.&lt;init&gt;} 末尾
 *       字节码 2008–2043 会遍历 {@code q.values()}，对每个渲染器调
 *       {@code bgm.a:(Lbgl;)V}（方法体仅一句 {@code this.b = renderManager}）。
 *       我们后加的 {@code RenderNpc} 没进过这个循环，{@code bgm.b} 恒为 null，
 *       渲染时 {@code Render.java:109} / {@code RendererLivingEntity.java:590} 读
 *       {@code this.renderManager.xxx} 直接 NPE → "Rendering entity in world" 崩溃。
 *       所以 put 之后必须手工补一次 setter（见 {@link #registerNpcRenderer()}）。</li>
 * </ul>
 */
public final class SimClientEvent {

    private SimClientEvent() {
    }

    /** 从 SimClient（仅客户端）调用。 */
    public static void register() {
        registerNpcRenderer();
    }

    /** 反射往 {@code bgl.a}（RenderManager.instance）的 {@code q}（entityRenderMap）注册市民渲染器。 */
    private static void registerNpcRenderer() {
        try {
            Class<?> renderManagerClass = Class.forName("net.minecraft.bgl");
            Object renderManager = renderManagerClass.getField("a").get(null);
            Field entityRenderMapField = renderManagerClass.getDeclaredField("q");
            entityRenderMapField.setAccessible(true);
            // 通配泛型无法 put，转 raw
            @SuppressWarnings("unchecked")
            Map<Object, Object> entityRenderMap = (Map<Object, Object>) entityRenderMapField.get(renderManager);

            Object renderer = new RenderNpc();
            entityRenderMap.put(EntityNpc.class, renderer);

            // ---- 关键：补上原版 bgl.<init> 末尾 2008–2043 的 setter 循环 ----
            // 没有这一步，Render.renderManager(bgm.b) 为 null，市民一进渲染管线就 NPE。
            Class<?> renderClass = Class.forName("net.minecraft.bgm");
            boolean viaSetter = false;
            try {
                Method setRenderManager = renderClass.getMethod("a", renderManagerClass);
                setRenderManager.invoke(renderer, renderManager);
                viaSetter = true;
            } catch (Throwable e) {
                SimMod.LOGGER.warn("[Sim] Render.setRenderManager(bgl) 反射调用失败，改用字段直写", e);
            }

            // 校验绑定结果。⚠ 混淆后的 bgm 里存在同名不同描述符的字段，
            // 不能按名字 getDeclaredField("b")，必须按"字段类型 == bgl"定位。
            Field boundField = null;
            for (Field f : renderClass.getDeclaredFields()) {
                if (f.getType() == renderManagerClass) {
                    boundField = f;
                    boundField.setAccessible(true);
                    break;
                }
            }
            if (boundField == null) {
                throw new IllegalStateException("bgm 中找不到 RenderManager 类型字段");
            }
            if (boundField.get(renderer) == null) {
                boundField.set(renderer, renderManager);
                SimMod.LOGGER.warn("[Sim] 市民渲染器 RenderManager 绑定兜底：字段直写生效");
            }
            SimMod.LOGGER.info("[Sim] 已注册市民渲染器 RenderNpc（setter={}，RenderManager 已绑定={}）",
                    viaSetter, boundField.get(renderer) != null);
        } catch (Throwable t) {
            // 渲染器注册失败不阻断启动，只会在实体渲染时表现为不可见/粉色
            SimMod.LOGGER.warn("[Sim] 市民渲染器注册失败（客户端实体将不可见）", t);
        }
    }
}
