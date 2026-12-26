package com.trhsy.sim.client.gui;

import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.packets.C2STerrainForm;
import com.trhsy.sim.npc.SimNpcText;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;

import java.util.List;

/**
 * 地形规划选项界面（客户端）——对齐原版 {@code GuiBlockConstructorBlock} 第 13 页
 * 的 9 个 {@code container.sim.packetTerra1..9} 按钮（原版按钮 id 21..29，返回 id 505）。
 *
 * <p>顶部可切换该建筑的在岗工人，默认选第一名。选择后立即发
 * {@link C2STerrainForm} 并关闭界面，由服务端权威校验并驱动 {@code SimTerrainFormer}。</p>
 */
public class GuiTerrainSelect extends GuiScreen {

    private final int boxX;
    private final int boxY;
    private final int boxZ;
    private final List<String> workers;
    private int selected = 0;

    public GuiTerrainSelect(int x, int y, int z, List<String> workers) {
        this.boxX = x;
        this.boxY = y;
        this.boxZ = z;
        this.workers = workers;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        this.buttonList.clear();
        int w = this.width / 2;
        int top = 70;

        // 工人在岗时显示切换按钮（id 400+i），与 drawScreen 共用行坐标
        int n = this.workers == null ? 0 : this.workers.size();
        for (int i = 0; i < n; i++) {
            String name = nameOf(this.workers.get(i));
            this.buttonList.add(new GuiButton(400 + i, w - 160 + (i % 2) * 164,
                    48 + (i / 2) * 20, 160, 18, (i == this.selected ? "§a" : "§f") + name));
            top = Math.max(top, 48 + (n / 2 + 1) * 20 + 6);
        }

        // 9 个地形选项：原版 id 21..29，2 列排布
        int cols = 2;
        for (int i = 0; i < SimNpcText.TERRAIN_NAMES.length; i++) {
            int col = i % cols;
            int row = i / cols;
            int y = top + row * 22;
            if (y + 20 > this.height - 26) {
                break;
            }
            this.buttonList.add(new GuiButton(21 + i, w - 130 + col * 134, y, 128, 20,
                    (i + 1) + ". " + SimNpcText.TERRAIN_NAMES[i]));
        }
        this.buttonList.add(new GuiButton(505, w - 40, this.height - 26, 80, 20, "关闭"));
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        this.drawDefaultBackground();
        int w = this.width / 2;
        this.drawCenteredString(this.fontRenderer, "§6模拟城市 §f— 地形规划", w, 14, 0xFFFFFF);
        this.drawCenteredString(this.fontRenderer,
                "§7控制箱 §f" + this.boxX + "," + this.boxY + "," + this.boxZ
                        + " §7· 选择要指派的规划师与地形方案", w, 30, 0xAAAAAA);
        if (this.workers == null || this.workers.isEmpty()) {
            this.drawCenteredString(this.fontRenderer,
                    "§c该建筑暂无在岗工人，请先雇用市民。", w, this.height / 2 - 10, 0xFF8888);
        }
        super.drawScreen(mouseX, mouseY, partialTick);
        this.drawCenteredString(this.fontRenderer,
                "§8选择后市民将自动前往附近箱子取材并施工", w, this.height - 14, 0x888888);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 505) {
            this.mc.displayGuiScreen(null);
            return;
        }
        if (button.id >= 400 && button.id < 500) {
            int i = button.id - 400;
            if (this.workers != null && i < this.workers.size()) {
                this.selected = i;
                this.initGui();
            }
            return;
        }
        if (button.id >= 21 && button.id <= 29) {
            if (this.workers == null || this.selected >= this.workers.size()) {
                return;
            }
            String uuid = uuidOf(this.workers.get(this.selected));
            SimNetwork.sendToServer(new C2STerrainForm(this.boxX, this.boxY, this.boxZ, uuid, button.id - 20));
            this.mc.displayGuiScreen(null);
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private static String nameOf(String entry) {
        int idx = entry.indexOf('|');
        return idx >= 0 ? entry.substring(idx + 1) : entry;
    }

    private static String uuidOf(String entry) {
        int idx = entry.indexOf('|');
        return idx >= 0 ? entry.substring(0, idx) : entry;
    }
}
