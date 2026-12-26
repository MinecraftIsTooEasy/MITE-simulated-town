package com.trhsy.sim.client.gui;

import net.minecraft.I18n;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.packets.C2SWindmillTransfer;
import com.trhsy.sim.network.packets.S2COpenWindmillGui;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;
import net.minecraft.ItemStack;

/**
 * 风车熔炼界面（客户端，对齐原版 {@code GuiWindmill}）。
 *
 * <p>2 格（输入 / 输出）+ 200 tick 进度显示；物品移入移出由
 * {@link C2SWindmillTransfer} 服务端权威执行，回执刷新本界面。</p>
 */
public class GuiWindmill extends GuiScreen {

    private final int x, y, z;
    private final String input;
    private final String output;
    private final int cookTime;
    private final int burnTime;

    public GuiWindmill(S2COpenWindmillGui msg) {
        this.x = msg.x();
        this.y = msg.y();
        this.z = msg.z();
        this.input = msg.input();
        this.output = msg.output();
        this.cookTime = msg.cookTime();
        this.burnTime = msg.burnTime();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void initGui() {
        this.buttonList.clear();
        int w = this.width / 2;
        this.buttonList.add(new GuiButton(0, 5, 5, 50, 20, I18n.getString("container.sim.sim_gui_BC_Done")));
        this.buttonList.add(new GuiButton(200, w - 100, 120, 95, 20, "取回输入"));
        this.buttonList.add(new GuiButton(201, w + 5, 120, 95, 20, "取出产物"));
        int row = 150;
        if (this.mc != null && this.mc.thePlayer != null) {
            for (int inv = 0; inv < this.mc.thePlayer.inventory.getSizeInventory(); inv++) {
                ItemStack is = this.mc.thePlayer.inventory.getStackInSlot(inv);
                if (is == null) {
                    continue;
                }
                this.buttonList.add(new GuiButton(100 + inv, w - 100, row, 200, 20,
                        "放入 1 个 " + is.getDisplayName() + " (" + is.stackSize + ")"));
                row += 20;
                if (row > this.height - 28) {
                    break;
                }
            }
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        this.drawDefaultBackground();
        int w = this.width / 2;
        this.drawCenteredString(this.fontRenderer, "§6风车", w, 12, 0xFFFFFF);
        this.drawString(this.fontRenderer, "§7输入：§f" + describe(this.input), 40, 48, 0xFFFFFF);
        this.drawString(this.fontRenderer, "§7输出：§f" + describe(this.output), 40, 66, 0xFFFFFF);
        int pct = this.cookTime * 100 / 200;
        this.drawString(this.fontRenderer, "§7熔炼进度：§f" + pct + "%"
                + (this.burnTime > 0 ? " §a(运转中)" : " §7(待机)"), 40, 84, 0xFFFFFF);
        this.drawString(this.fontRenderer, "§7把可熔炼物品放入输入槽，风车每 200 tick 自动产出；矿石类额外产 9 粒。",
                40, 102, 0xAAAAAA);
        super.drawScreen(mouseX, mouseY, partialTick);
    }

    private static String describe(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "空";
        }
        try {
            String[] p = raw.split("\\|");
            int id = Integer.parseInt(p[0]);
            int dmg = Integer.parseInt(p[1]);
            int size = Integer.parseInt(p[2]);
            net.minecraft.Item item = net.minecraft.Item.itemsList[id];
            String name = item == null ? ("#" + id) : item.getItemStackDisplayName(new ItemStack(item, 1, dmg));
            return size + " x " + name;
        } catch (Throwable t) {
            return raw;
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button == null || !button.enabled) {
            return;
        }
        if (button.id == 0) {
            this.mc.displayGuiScreen(null);
            return;
        }
        if (button.id == 200) {
            SimNetwork.sendToServer(new C2SWindmillTransfer(this.x, this.y, this.z,
                    C2SWindmillTransfer.TAKE_INPUT, 0, 0));
        } else if (button.id == 201) {
            SimNetwork.sendToServer(new C2SWindmillTransfer(this.x, this.y, this.z,
                    C2SWindmillTransfer.TAKE_OUTPUT, 1, 0));
        } else if (button.id >= 100 && button.id < 200) {
            int slot = button.id - 100;
            ItemStack is = this.mc.thePlayer.inventory.getStackInSlot(slot);
            int count = is == null ? 1 : is.stackSize;
            SimNetwork.sendToServer(new C2SWindmillTransfer(this.x, this.y, this.z,
                    C2SWindmillTransfer.PUT_INPUT, slot, count));
        }
    }
}
