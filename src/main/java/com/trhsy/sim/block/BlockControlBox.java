package com.trhsy.sim.block;

import net.minecraft.Block;
import com.trhsy.sim.SimData;
import com.trhsy.sim.building.BuildingManager;
import com.trhsy.sim.building.SimBuilding;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.packets.S2COpenControllerGui;
import net.minecraft.EntityPlayer;
import net.minecraft.EnumFace;
import net.minecraft.Icon;
import net.minecraft.IconRegister;
import net.minecraft.Material;
import net.minecraft.ServerPlayer;
import net.minecraft.World;
import com.trhsy.sim.SimMod;

/**
 * 控制箱（BlockControlBox）：建筑的身份锚点，玩家右键它的入口。
 *
 * <p>1.6.4 没有容器式 GUI 打开包，右键走"自定义 S2C 包 + displayGuiScreen"
 * （与蓝图选择界面同款做法）。本类只负责把坐标交给服务端 → 发 {@link S2COpenControllerGui}。</p>
 *
 * <p>三种 metadata 对应三种外观（仅贴图区分，功能一致）：0 普通 / 1 ATM / 2 其它。
 * 建筑蓝图里的 {@code $} 落成的就是它，其坐标即 {@link BuildingManager} 反查建筑的键。</p>
 */
public class BlockControlBox extends BlockBase {

    /** 按 metadata 索引的顶/底面贴图，顺序与 EnumControlBox 一致。 */
    public static final String[] TOP_TEXTURES = {
            "sim:control/block_control_box",        // 0 TOP
            "sim:control/block_control_box_atm",    // 1 ATM
            "sim:control/block_control_box_other"   // 2 OTHER
    };

    /** 侧面贴图（三变体共用）。 */
    public static final String SIDE_TEXTURE = "sim:control/block_control_box_side";

    private Icon sideIcon;

    public BlockControlBox(int id) {
        super(id, Material.wood, "controlBox", TOP_TEXTURES[0], 10.0F);
        this.setStepSound(soundWoodFootstep);
    }

    @Override
    public void registerIcons(IconRegister register) {
        this.registerVariantIcons(register, TOP_TEXTURES);
        this.sideIcon = register.registerIcon(SIDE_TEXTURE);
    }

    /**
     * 顶/底取变体贴图，四个侧面取统一侧面贴图。
     */
    @Override
    public Icon getIcon(int side, int meta) {
        if (side != 0 && side != 1 && this.sideIcon != null) {
            return this.sideIcon;
        }
        return super.getIcon(side, meta);
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z,
                                   EntityPlayer player, EnumFace face,
                                   float offsetX, float offsetY, float offsetZ) {
        // 仅服务端处理
        if (world.isRemote) {
            return true;
        }
        if (!SimData.running) {
            player.addChatMessage("§c[模拟城市] §f城市玩法尚未开启，请先使用 §e模拟城市启动卷轴");
            return true;
        }
        SimBuilding building = BuildingManager.getByControl(x, y, z);
        if (building == null) {
            player.addChatMessage("§c[模拟城市] §f这里没有已登记的城市建筑（控制箱被移动或数据丢失）。");
            return true;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            S2COpenControllerGui packet = S2COpenControllerGui.create(x, y, z);
            if (packet != null) {
                SimNetwork.sendToClient(serverPlayer, packet);
            }
        }
        return true;
    }

    /**
     * 控制箱被挖掉时注销它锚定的建筑，避免留下"幽灵建筑"。
     *
     * <p>控制箱是 {@link BuildingManager} 反查建筑的键。若挖掉后不注销，
     * 建筑记录会永远留在表里：住宅继续占床位（新市民无法入住）、
     * 每日收租继续把已拆住宅算进去、居民/工人仍显示在已消失的建筑里工作。
     * 这里在方块移除时双向解绑（见 {@link BuildingManager#removeByControl}）。
     * 仅服务端处理，避免客户端本地副本误删权威登记。</p>
     */
    @Override
    public void breakBlock(World world, int x, int y, int z, int id, int meta) {
        if (world != null && !world.isRemote) {
            com.trhsy.sim.building.SimBuilding removed =
                    BuildingManager.removeByControl(x, y, z);
            if (removed != null) {
                com.trhsy.sim.data.SimWorldData.markDirty();
                SimMod.LOGGER.info("[Sim] 控制箱 ({},{},{}) 拆除，建筑「{}」已注销",
                        x, y, z, removed.blueprintName);
            }
        }
        super.breakBlock(world, x, y, z, id, meta);
    }
}
