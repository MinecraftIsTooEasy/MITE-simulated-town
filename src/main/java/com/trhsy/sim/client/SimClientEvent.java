package com.trhsy.sim.client;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.entity.EntityNpc;
import com.google.common.eventbus.Subscribe;
import net.xiaoyu233.fml.reload.event.EntityRendererRegistryEvent;
import net.xiaoyu233.fml.reload.event.MITEEvents;

/**
 * 客户端专用事件枢纽。
 *
 * <p><b>为什么单独一个类</b>：{@link RenderNpc} 的继承链里含渲染类（客户端专有），
 * 若把注册写在 {@code SimEvent}（common）里，服务端加载该类时会连带解析渲染类而崩溃。
 * 这里的注册动作只从 {@code SimClient}（FML 的 {@code client} 入口点）触发，服务端不会执行。
 */
public final class SimClientEvent {

    private SimClientEvent() {
    }

    /** 从客户端入口点调用。 */
    public static void register() {
        MITEEvents.MITE_EVENT_BUS.register(new SimClientEvent());
        SimMod.LOGGER.info("[Sim] 客户端事件已挂载");
    }

    /** 实体渲染器注册。 */
    @Subscribe
    public void onEntityRendererRegister(EntityRendererRegistryEvent event) {
        event.register(EntityNpc.class, new RenderNpc());
        event.register(com.trhsy.sim.entity.EntityConBox.class, new RenderConBox());
        event.register(com.trhsy.sim.entity.EntityDinkEmpty.class,
                new net.minecraft.RenderSnowball(com.trhsy.sim.item.SimItems.DRINK_EMPTY));
        SimMod.LOGGER.info("[Sim] 已注册市民渲染器 RenderNpc、悬浮构建箱 RenderConBox 与空酒瓶 RenderSnowball");
    }
}
