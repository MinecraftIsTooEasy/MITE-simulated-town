package com.trhsy.sim.network.packets;

import com.trhsy.sim.SimData;
import com.trhsy.sim.data.SimEconomy;
import com.trhsy.sim.network.SimNetwork;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.EntityPlayer;
import net.minecraft.ResourceLocation;

/**
 * S2C：把城市运行的权威状态同步到客户端，供数据 UI 显示。
 *
 * <p>对应原版 {@code com.trhsy.sim.network.client.PacketUpdateMoney}：
 * 原版在 {@code CommandChangeCredits:39}、{@code ModSimLoader:80}、
 * {@code SimmodeStart:194/238/326/475/587} 等每次城市数据变化时
 * {@code sendToAll(new PacketUpdateMoney())}，本包同构。</p>
 *
 * <h3>字段顺序（与原版 PacketUpdateMoney 完全一致）</h3>
 * <ol>
 *   <li>{@code gamemode} int —— SimData.gameMode</li>
 *   <li>{@code dayOfWeek} int —— SimData.dayOfWeek</li>
 *   <li>{@code gameDay} int —— SimData.gameDay</li>
 *   <li>{@code money} float —— SimEconomy.money()</li>
 *   <li>{@code running} boolean —— SimData.running</li>
 * </ol>
 * <p>末位追加 {@code dimension} int：原版 UI 在下界（dimension==1）时整体下移 20 像素，
 * 这是渲染偏移，不属于状态，但只能随包一起送到客户端才能算对。</p>
 *
 * <p>⚠ 客户端 apply 走 {@link SimData#applyClientState} 与
 * {@link SimEconomy#applyClientMoney}，纯刷新显示镜像，不触碰存档与统计。</p>
 */
public class S2CHudState implements Packet {

    private int gameMode;
    private int dayOfWeek;
    private int gameDay;
    private float money;
    private boolean running;
    private int dimension;
    private int hireable;
    private int citizens;

    /** 客户端解码用（RIC 要求无参构造）。 */
    public S2CHudState() {
    }

    /** 服务端发送用：从当前权威状态取样。 */
    public static S2CHudState capture(int dimension) {
        S2CHudState p = new S2CHudState();
        p.gameMode = SimData.gameMode;
        p.dayOfWeek = SimData.dayOfWeek;
        p.gameDay = SimData.gameDay;
        p.money = SimEconomy.money();
        p.running = SimData.running;
        p.dimension = dimension;
        p.hireable = com.trhsy.sim.data.SimWorldData.hireableCount();
        // 用存活口径：会话中已死亡但尚未 purge 的市民不应计入 HUD 总数。
        p.citizens = com.trhsy.sim.data.SimWorldData.liveCitizenCount();
        return p;
    }

    public S2CHudState(PacketByteBuf buf) {
        this(buf.readInt());       // gamemode
        this.dayOfWeek = buf.readInt();
        this.gameDay = buf.readInt();
        this.money = buf.readFloat();
        this.running = buf.readBoolean();
        this.dimension = buf.readInt();
        this.hireable = buf.readInt();
        this.citizens = buf.readInt();
    }

    private S2CHudState(int gameMode) {
        this.gameMode = gameMode;
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeInt(this.gameMode);
        buf.writeInt(this.dayOfWeek);
        buf.writeInt(this.gameDay);
        buf.writeFloat(this.money);
        buf.writeBoolean(this.running);
        buf.writeInt(this.dimension);
        buf.writeInt(this.hireable);
        buf.writeInt(this.citizens);
    }

    @Override
    public void apply(EntityPlayer player) {
        // 服务端不会收到本包；客户端直接刷新显示镜像。
        SimData.applyClientState(this.running, this.gameMode, this.gameDay, this.dayOfWeek);
        SimData.applyClientPopulation(this.hireable, this.citizens);
        SimEconomy.applyClientMoney(this.money);
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.HUD_STATE;
    }
}
