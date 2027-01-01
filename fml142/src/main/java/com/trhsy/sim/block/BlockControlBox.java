package com.trhsy.sim.block;

import net.minecraft.Block;
import com.trhsy.sim.SimData;
import com.trhsy.sim.building.BuildingManager;
import com.trhsy.sim.building.SimBuilding;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.packets.S2COpenControllerGui;
import net.minecraft.EntityPlayer;
import net.minecraft.EnumFace;
import net.minecraft.IIcon;
import net.minecraft.mt;
import net.minecraft.Material;
import net.minecraft.ServerPlayer;
import net.minecraft.World;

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
            "control/block_control_box",        // 0 TOP
            "control/block_control_box_atm",    // 1 ATM
            "control/block_control_box_other"   // 2 OTHER
    };

    /** 侧面贴图（三变体共用）。 */
    public static final String SIDE_TEXTURE = "control/block_control_box_side";

    private IIcon sideIcon;

    public BlockControlBox(int id) {
        super(id, Material.wood, "controlBox", TOP_TEXTURES[0], 10.0F, com.trhsy.sim.creativetab.SimCreativeTabs.TAB_BLOCK);
        this.setStepSound(Block.soundWoodFootstep);
    }

    @Override
    public void a(mt register) {
        this.registerVariantIcons(register, TOP_TEXTURES);
        this.sideIcon = register.a(SIDE_TEXTURE);
    }

    /**
     * 顶/底取变体贴图，四个侧面取统一侧面贴图。
     */
    @Override
    public IIcon a(int side, int meta) {
        if (side != 0 && side != 1 && this.sideIcon != null) {
            return this.sideIcon;
        }
        return super.a(side, meta);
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
        if (player instanceof ServerPlayer) {
            ServerPlayer serverPlayer = (ServerPlayer) player;
            S2COpenControllerGui packet = S2COpenControllerGui.create(x, y, z);
            if (packet != null) {
                SimNetwork.sendToClient(serverPlayer, packet);
            }
        }
        return true;
    }
}
