package com.trhsy.sim.network.packets;

import com.trhsy.sim.SimData;
import com.trhsy.sim.SimMod;
import com.trhsy.sim.data.SimWorldData;
import com.trhsy.sim.network.SimNetwork;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.EntityPlayer;
import net.minecraft.ResourceLocation;

/**
 * C2S：玩家在启动界面选定模式后通知服务端（对应原版 {@code PacketSetupMod}）。
 *
 * <p>服务端权威设置 {@link SimData#gameMode} 与 {@link SimData#running}，落盘存档并全服广播。
 * 模式取值见 {@link SimData} 常量：0 正常 / 1 创造 / 2 专业（999 为未启动，不作为可选项）。</p>
 */
public class C2SSetupMod implements Packet {

    private final int mode;

    public C2SSetupMod(int mode) {
        this.mode = mode;
    }

    public C2SSetupMod(PacketByteBuf buf) {
        this(buf.readInt());
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeInt(this.mode);
    }

    @Override
    public void apply(EntityPlayer player) {
        if (!player.onServer()) {
            return;
        }
        if (this.mode != SimData.MODE_NORMAL
                && this.mode != SimData.MODE_CREATIVE
                && this.mode != SimData.MODE_PROFESSIONAL) {
            SimMod.LOGGER.warn("[Sim] 收到非法游戏模式 {}，忽略", this.mode);
            return;
        }
        if (SimData.running) {
            player.addChatMessage("§e[模拟城市] §f城市玩法已经在运行中，启动模式不再更改");
            return;
        }

        SimData.gameMode = this.mode;
        SimData.running = true;
        SimWorldData.markDirty();
        // 开启后立刻同步给所有客户端，否则客户端 SimData.running 永远是 false，
        // 数据 UI（无论原版还是自造）都不会显示——专用服上这是必现的。
        SimNetwork.syncHudState();

        // 启动卷轴在右键时就已消耗（原版 ItemSimULoader.onItemRightClick:26-28），不在这里重复扣。

        String label = modeLabel(this.mode);
        String msg = "§a[模拟城市] §f城市玩法已开启（" + label + "）！";
        if (player.worldObj != null && player.worldObj.playerEntities != null) {
            for (Object o : player.worldObj.playerEntities) {
                if (o instanceof EntityPlayer p) {
                    p.addChatMessage(msg);
                }
            }
        }
        SimMod.LOGGER.info("[Sim] {} 以{}模式开启城市玩法", player.getEntityName(), label);
    }

    private static String modeLabel(int mode) {
        return switch (mode) {
            case SimData.MODE_CREATIVE -> "创造";
            case SimData.MODE_PROFESSIONAL -> "专业";
            default -> "正常";
        };
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.SETUP_MOD;
    }
}
