package com.trhsy.sim.client;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.building.BlueprintRegistry;

/**
 * 客户端启动器（FML 1.4.2 没有 client 入口点）。
 *
 * <p>由 {@code SimMod.postInit()} 通过 {@code FishModLoader.getSide() == Side.CLIENT}
 * 判定后调用（postInit 阶段经 LaunchClassLoader 加载，游戏类可见）。
 * 服务端 side != CLIENT → 本类永不被加载。
 *
 * <p>职责：
 * <ol>
 *   <li>注册客户端事件/渲染器（见 {@link SimClientEvent}）；</li>
 *   <li>预载 350 张建筑蓝图（客户端 GUI/预览需要，服务端也会在用到时懒加载）。</li>
 * </ol>
 */
public final class SimClient {

    private static boolean registered = false;

    private SimClient() {
    }

    /** 仅客户端调用（服务端禁止）。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        SimClientEvent.register();
        BlueprintRegistry.ensureLoaded();
        SimMod.LOGGER.info("[Sim] 客户端注册完成");
    }
}
