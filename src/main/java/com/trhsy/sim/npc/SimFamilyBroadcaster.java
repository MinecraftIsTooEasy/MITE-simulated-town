package com.trhsy.sim.npc;

import net.minecraft.EntityPlayer;
import net.minecraft.World;
import net.minecraft.server.MinecraftServer;

/**
 * 婚恋/生育事件的全服广播。
 *
 * <p>婚恋触发点分散在 {@code NpcData.onSecond/onMinute}（市民自身节拍），
 * 没有现成的 world 参数，故统一从 {@link MinecraftServer} 取所有世界在线玩家广播，
 * 与 {@code SimNpcLifecycle} 的逐玩家 addChatMessage 口径一致，且专用服可用。</p>
 */
public final class SimFamilyBroadcaster {

    private SimFamilyBroadcaster() {
    }

    public static void broadcast(String msg) {
        try {
            MinecraftServer server = MinecraftServer.getServer();
            if (server == null || server.worldServers == null) {
                return;
            }
            for (World w : server.worldServers) {
                if (w == null || w.playerEntities == null) {
                    continue;
                }
                for (Object o : w.playerEntities) {
                    if (o instanceof EntityPlayer) {
                        ((EntityPlayer) o).addChatMessage(msg);
                    }
                }
            }
        } catch (Throwable t) {
            // 广播失败不影响婚恋/生育本体
        }
    }
}
