package com.trhsy.sim.registry;

import com.trhsy.sim.SimMod;
import huix.glacier.api.entrypoint.IGameRegistry;
import huix.glacier.api.registry.MinecraftRegistry;

/**
 * 内容注册入口点（FML "registry" → Glacier {@link IGameRegistry}）。
 *
 * <p>说明：本项目的内容注册统一走 FML 的事件（{@code ItemRegistryEvent} 等，见 {@link com.trhsy.sim.event.SimEvent}），
 * 与 FutureMITE 的做法一致，避免与 Glacier 的自动注册重复。
 * 这里保留 Glacier 注册器实例，供后续需要按命名空间注册的场景（方块/物品/砧）使用。
 */
public class SimRegistry implements IGameRegistry {

    /** Glacier 注册器实例，命名空间为 mod id。 */
    public static final MinecraftRegistry registry = new MinecraftRegistry(SimMod.MOD_ID);

    @Override
    public void onGameRegistry() {
        // 目前内容注册由 SimEvent 的 ItemRegistryEvent 完成，此处留空。
        // 后续如需使用 Glacier 的 registerBlock / registerBlockAnvil / registerItemHeatLevel，在此调用。
        SimMod.LOGGER.info("[Sim] Glacier 注册器就绪：{}", registry.getNameSpace());
    }
}
