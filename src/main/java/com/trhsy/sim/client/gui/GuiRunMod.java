package com.trhsy.sim.client.gui;

import net.minecraft.I18n;
import com.trhsy.sim.SimData;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.packets.C2SSetupMod;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;

/**
 * 模拟城市启动模式选择界面（E3，对齐原版 {@code GuiRunMod}）。
 *
 * <p>原版右键启动卷轴弹此界面，三模式（正常 0 / 创造 1 / 专业 2）确认后发
 * {@code PacketSetupMod} 给服务端并置 {@code sim_is_running=true}。本实现同构：
 * 三个按钮分别发 {@link C2SSetupMod}，服务端权威设置模式与运行状态并存档。</p>
 *
 * <p>模式语义（原版实证）：创造模式免材料/快速种植（{@code JobTaskFarmer:53} 等），
 * 正常模式按经济规则建造，专业模式为原版预留的第三种玩法。<b>本轮 E3 只做模式的选择、
 * 记录与存档持久化</b>；创造模式的免材料效果涉及建造经济核心判定，未在本轮接线
 * （见更新日志与待办）。三种模式当前都按既有经济规则建造。</p>
 */
public class GuiRunMod extends GuiScreen {

    private static final int BTN_NORMAL = 1;
    private static final int BTN_CREATIVE = 2;
    private static final int BTN_PROFESSIONAL = 3;
    private static final int BTN_CANCEL = 0;

    @Override
    public void initGui() {
        this.buttonList.clear();
        int cx = this.width / 2 - 100;
        int top = 70;
        this.buttonList.add(new GuiButton(BTN_NORMAL, cx, top, 200, 20, I18n.getString("container.sim.normal")));
        this.buttonList.add(new GuiButton(BTN_CREATIVE, cx, top + 28, 200, 20, I18n.getString("container.sim.creative")));
        this.buttonList.add(new GuiButton(BTN_PROFESSIONAL, cx, top + 56, 200, 20, "专业模式"));
        this.buttonList.add(new GuiButton(BTN_CANCEL, cx, top + 90, 200, 20, I18n.getString("container.sim.sim_gui_player_to_Cancel")));
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        this.drawDefaultBackground();
        int w = this.width / 2;
        this.drawCenteredString(this.fontRenderer, "§6模拟城市 §f— 选择启动模式", w, 20, 0xFFFFFF);
        this.drawCenteredString(this.fontRenderer, "§7选择模式后开启城市玩法（非创造模式将消耗 1 个启动卷轴）", w, 38, 0xAAAAAA);
        this.drawCenteredString(this.fontRenderer, "§8正常 / 创造 / 专业：原版三种启动模式（当前均按既有经济规则建造）", w, 52, 0x888888);
        super.drawScreen(mouseX, mouseY, partialTick);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == BTN_CANCEL) {
            this.mc.displayGuiScreen(null);
            return;
        }
        int mode;
        switch (button.id) {
            case BTN_NORMAL -> mode = SimData.MODE_NORMAL;
            case BTN_CREATIVE -> mode = SimData.MODE_CREATIVE;
            case BTN_PROFESSIONAL -> mode = SimData.MODE_PROFESSIONAL;
            default -> {
                return;
            }
        }
        SimNetwork.sendToServer(new C2SSetupMod(mode));
        this.mc.displayGuiScreen(null);
    }
}
