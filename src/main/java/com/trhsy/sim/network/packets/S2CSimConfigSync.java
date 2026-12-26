package com.trhsy.sim.network.packets;

import com.trhsy.sim.config.SimConfig;
import com.trhsy.sim.config.SimServerConfig;
import com.trhsy.sim.network.SimNetwork;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.EntityPlayer;
import net.minecraft.ResourceLocation;

/**
 * S2C：玩家登录时把服务端权威配置（Gameplay + Nameplay）下发客户端（对齐原版
 * {@code ConfigSyncPacket} / {@code SimConfigSync.playerLoggedIn}）。
 *
 * <p>顺序与 {@link SimServerConfig#snapshot()} 一致，共 10 个字符串字段。</p>
 */
public class S2CSimConfigSync implements Packet {

    private String[] values = new String[10];

    public S2CSimConfigSync() {
    }

    public static S2CSimConfigSync fromServer() {
        S2CSimConfigSync p = new S2CSimConfigSync();
        p.values = SimServerConfig.snapshot();
        return p;
    }

    public S2CSimConfigSync(PacketByteBuf buf) {
        for (int i = 0; i < this.values.length; i++) {
            this.values[i] = buf.readString();
        }
    }

    @Override
    public void write(PacketByteBuf buf) {
        for (int i = 0; i < this.values.length; i++) {
            buf.writeString(this.values[i] == null ? "" : this.values[i]);
        }
    }

    @Override
    public void apply(EntityPlayer player) {
        SimConfig.applyServerSync(this.values);
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.CONFIG_SYNC;
    }
}
