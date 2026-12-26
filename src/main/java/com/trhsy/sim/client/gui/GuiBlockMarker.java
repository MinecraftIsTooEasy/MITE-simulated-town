package com.trhsy.sim.client.gui;

import net.minecraft.I18n;
import com.trhsy.sim.building.BlueprintRegistry;
import com.trhsy.sim.data.SimWorldData;
import com.trhsy.sim.marker.BlueprintCopier;
import com.trhsy.sim.marker.Marker;
import com.trhsy.sim.marker.MarkerManager;
import net.minecraft.EntityPlayer;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;

import java.io.File;

/**
 * 标记棒管理界面（客户端）——右键标记棒方块后打开（T8 方块 GUI 批次收尾）。
 *
 * <p>与原版 simulated-1.12.2 的 {@code GuiBlockMarker} 对齐：登记 3 个标记点（角 / 长边 / 宽边）
 * 后「复制建筑」，把框定的长方体扫描成蓝图文件，供建筑箱蓝图列表读取并建造。
 * 因 MITE 1.6.4 无 {@code onBlockPlacedBy} 且 {@code onBlockAdded} 在区块重载时也会触发，
 * 标记点改为在 GUI 内登记玩家当前坐标（见 {@link MarkerManager} 说明）。</p>
 *
 * <p>坐标布局抽成常量、列表区与底部按钮行严格分离，避免重蹈蓝图列表按钮重叠的覆辙。</p>
 */
public class GuiBlockMarker extends GuiScreen {

    private final int boxX;
    private final int boxY;
    private final int boxZ;
    private final EntityPlayer player;

    /** 标记点按钮首行 y / 行高。 */
    private static final int MARK_TOP = 60;
    private static final int MARK_H = 24;

    public GuiBlockMarker(int x, int y, int z, EntityPlayer player) {
        this.boxX = x;
        this.boxY = y;
        this.boxZ = z;
        this.player = player;
    }

    @Override
    public void initGui() {
        this.buttonList.clear();
        int w = this.width / 2;
        int cx = w - 100; // 按钮宽 200，居中

        this.buttonList.add(new GuiButton(1, cx, MARK_TOP, 200, 20, "标记点 1（角）"));
        this.buttonList.add(new GuiButton(2, cx, MARK_TOP + MARK_H, 200, 20, "标记点 2（长边）"));
        this.buttonList.add(new GuiButton(3, cx, MARK_TOP + 2 * MARK_H, 200, 20, "标记点 3（宽边）"));
        this.buttonList.add(new GuiButton(4, cx, MARK_TOP + 3 * MARK_H + 8, 200, 20, "清空标记"));

        int bottomY = this.height - 52;
        // 复制（id 5）与完成（id 0）水平错开
        GuiButton copy = new GuiButton(5, cx, bottomY, 95, 20, "复制建筑");
        copy.enabled = MarkerManager.get().allSet();
        this.buttonList.add(copy);
        this.buttonList.add(new GuiButton(0, cx + 105, bottomY, 95, 20, I18n.getString("container.sim.sim_gui_BC_Done")));
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        this.drawDefaultBackground();
        int w = this.width / 2;

        this.drawCenteredString(this.fontRenderer, "§6模拟城市 §f— 标记 / 复制建筑", w, 14, 0xFFFFFF);
        this.drawCenteredString(this.fontRenderer,
                "§7标记棒 §f" + boxX + ", " + boxY + ", " + boxZ, w, 32, 0xAAAAAA);

        // 三个标记点的当前坐标
        for (int i = 0; i < 3; i++) {
            Marker m = MarkerManager.get().get(i);
            String txt = (m != null) ? ("§f" + m) : "§8未设置";
            this.drawString(this.fontRenderer, "§7标记点 " + (i + 1) + "：", w - 100, MARK_TOP + i * MARK_H + 5, 0xCCCCCC);
            this.drawString(this.fontRenderer, txt, w - 20, MARK_TOP + i * MARK_H + 5, 0xFFFFFF);
        }

        this.drawCenteredString(this.fontRenderer,
                "§8在 3 个角放置标记点（同一高度），「复制建筑」会把它框定的长方体扫成蓝图",
                w, this.height - 74, 0x888888);

        super.drawScreen(mouseX, mouseY, partialTick);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) {
            this.mc.displayGuiScreen(null);
            return;
        }
        if (button.id >= 1 && button.id <= 3) {
            int i = button.id - 1;
            int px = (int) Math.floor(player.posX);
            int py = (int) Math.floor(player.posY);
            int pz = (int) Math.floor(player.posZ);
            MarkerManager.get().set(i, px, py, pz, player.dimension);
            this.initGui(); // 刷新（更新「复制建筑」可用状态）
            return;
        }
        if (button.id == 4) {
            MarkerManager.get().clear();
            this.initGui();
            return;
        }
        if (button.id == 5) {
            Marker m0 = MarkerManager.get().get(0);
            Marker m1 = MarkerManager.get().get(1);
            Marker m2 = MarkerManager.get().get(2);
            if (m0 == null || m1 == null || m2 == null) {
                player.addChatMessage("§6[模拟城市] §c请先设置 3 个标记点");
                return;
            }
            File f = BlueprintCopier.copy(player.worldObj, new Marker[]{m0, m1, m2});
            if (f != null) {
                // 同 JVM 共享静态列表：客户端即时载入后，SP 服务端也能建造该蓝图
                BlueprintRegistry.loadRuntime(SimWorldData.getSimDir(player.worldObj));
                player.addChatMessage("§6[模拟城市] §f已复制建筑为蓝图：§e" + f.getName()
                        + "§f（建筑箱蓝图列表「其他」分类可找到并建造）");
                this.mc.displayGuiScreen(null);
            } else {
                player.addChatMessage("§6[模拟城市] §c复制建筑失败，详见日志");
            }
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
