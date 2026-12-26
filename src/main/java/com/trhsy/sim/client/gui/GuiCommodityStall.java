package com.trhsy.sim.client.gui;

import net.minecraft.I18n;
import com.trhsy.sim.SimData;
import com.trhsy.sim.bank.SimBank;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.packets.C2SStallTrade;
import com.trhsy.sim.npc.SimCommodityStall;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;
import net.minecraft.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 插花师 / 杂货商商品界面（客户端），对应原版 {@code GuiFlower} / {@code GuiMerchants}。
 *
 * <p>三屏结构：START（* 出售 * / * 购买 *）、DEPOSIT（按银行 8 档回收价卖花/杂物）、
 * COMMODITIES（当日上架 + 购物车）。所有结算走 {@link C2SStallTrade} 服务端权威校验。</p>
 */
public class GuiCommodityStall extends GuiScreen {

    private enum Screen { START, DEPOSIT, COMMODITIES }

    private final int stallType;
    private final int x;
    private final int y;
    private final int z;
    private final List<SimBank.Commodity> goods;
    private Screen screen = Screen.START;
    private final int[] cart;
    private String errorText = "";

    private static Screen pageToScreen(int page) {
        if (page == 1) {
            return Screen.DEPOSIT;
        }
        if (page == 2) {
            return Screen.COMMODITIES;
        }
        return Screen.START;
    }

    private static int screenToPage(Screen screen) {
        if (screen == Screen.DEPOSIT) {
            return 1;
        }
        if (screen == Screen.COMMODITIES) {
            return 2;
        }
        return 0;
    }

    public GuiCommodityStall(int stallType, int x, int y, int z, List<SimBank.Commodity> goods, int page) {
        this.stallType = stallType;
        this.x = x;
        this.y = y;
        this.z = z;
        this.goods = goods == null ? new ArrayList<>() : goods;
        this.cart = new int[this.goods.size()];
        this.screen = pageToScreen(page);
    }

    @Override
    public void initGui() {
        this.buttonList.clear();
        int w = this.width / 2;
        if (this.screen == Screen.START) {
            this.buttonList.add(new GuiButton(0, w - 50, 50, 100, 20, I18n.getString("container.sim.Merchant10")));
            this.buttonList.add(new GuiButton(1, w - 50, 70, 100, 20, I18n.getString("container.sim.Merchant9")));
        } else if (this.screen == Screen.DEPOSIT) {
            int offset = 30;
            if (this.mc != null && this.mc.thePlayer != null) {
                for (int inv = 0; inv < this.mc.thePlayer.inventory.getSizeInventory(); inv++) {
                    ItemStack is = this.mc.thePlayer.inventory.getStackInSlot(inv);
                    if (is != null && SimCommodityStall.isSellable(this.stallType, is.getItem())) {
                        float unit = SimCommodityStall.sellPrice(this.stallType, is.getItem());
                        this.buttonList.add(new GuiButton(100 + inv, w, offset, 100, 20,
                                I18n.getString("container.sim.sim_gui_ATMs_Sell_1") + SimData.formatMoney(unit)));
                        this.buttonList.add(new GuiButton(500 + inv, w + 100, offset, 100, 20,
                                I18n.getString("container.sim.sim_gui_ATMs_Sell") + is.stackSize + I18n.getString("container.sim.sim_gui_ATMs_for") + SimData.formatMoney(unit * is.stackSize)));
                        offset += 20;
                    }
                }
            }
        } else if (this.screen == Screen.COMMODITIES) {
            int offset = 30;
            for (int i = 0; i < this.goods.size(); i++) {
                this.buttonList.add(new GuiButton(200 + i, w, offset, 20, 20, "-"));
                this.buttonList.add(new GuiButton(300 + i, w + 20, offset, 20, 20, "+"));
                offset += 20;
            }
            this.buttonList.add(new GuiButton(400, this.width - 60, this.height - 30, 50, 20, I18n.getString("container.sim.sim_gui_ATMs_Buy")));
        }
        this.buttonList.add(new GuiButton(9, w - 40, this.height - 30, 80, 20, I18n.getString("container.sim.sim_gui_BC_Go_Back")));
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        this.drawDefaultBackground();
        int w = this.width / 2;
        this.drawCenteredString(this.fontRenderer,
                this.stallType == SimCommodityStall.FLOWER ? I18n.getString("container.sim.Vocation32") : I18n.getString("container.sim.Vocation9"), w, 5, 0xFFFFFF);
        if (this.screen == Screen.START) {
            this.drawCenteredString(this.fontRenderer, "欢迎光临，请选择出售或购买", w, 20, 0x00FF00);
        } else if (this.screen == Screen.DEPOSIT) {
            this.drawCenteredString(this.fontRenderer, I18n.getString("container.sim.sim_gui_ATMs_Items1"), w, 15, 0x00FF00);
            int offset = 35;
            boolean has = false;
            if (this.mc != null && this.mc.thePlayer != null) {
                for (int inv = 0; inv < this.mc.thePlayer.inventory.getSizeInventory(); inv++) {
                    ItemStack is = this.mc.thePlayer.inventory.getStackInSlot(inv);
                    if (is != null && SimCommodityStall.isSellable(this.stallType, is.getItem())) {
                        this.drawString(this.fontRenderer, is.stackSize + " x " + is.getDisplayName(),
                                40, offset, 0x00FF00);
                        offset += 20;
                        has = true;
                    }
                }
            }
            if (!has) {
                this.drawString(this.fontRenderer, I18n.getString("container.sim.sim_gui_ATMs_sorry"), 40, offset, 0x00FF00);
            }
        } else if (this.screen == Screen.COMMODITIES) {
            this.drawCenteredString(this.fontRenderer, I18n.getString("container.sim.sim_gui_ATMs_today"), w, 20, 0x00FF00);
            int offset = 35;
            if (this.goods.isEmpty()) {
                this.drawString(this.fontRenderer, I18n.getString("container.sim.sim_gui_ATMs_later"), 20, offset, 0x00FF00);
            }
            for (int i = 0; i < this.goods.size(); i++) {
                SimBank.Commodity c = this.goods.get(i);
                String name = new ItemStack(c.itemId, 1, c.damage).getDisplayName();
                this.drawString(this.fontRenderer,
                        c.quantity + " x " + name + " @ " + SimData.formatMoney(c.priceEach) + I18n.getString("container.sim.job.credits"),
                        20, offset, 0x00FF00);
                this.drawString(this.fontRenderer, String.valueOf(this.cart[i]), w - 30, offset, 0x00FF00);
                offset += 20;
            }
        }
        this.drawCenteredString(this.fontRenderer, this.errorText, w, this.height - 15, 0xFF0000);
        super.drawScreen(mouseX, mouseY, partialTick);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 9) {
            if (this.screen == Screen.START) {
                this.mc.displayGuiScreen(null);
            } else {
                this.screen = Screen.START;
                this.errorText = "";
                this.initGui();
            }
            return;
        }
        if (this.screen == Screen.START) {
            if (button.id == 0) {
                this.screen = Screen.DEPOSIT;
            } else if (button.id == 1) {
                this.screen = Screen.COMMODITIES;
            }
            this.errorText = "";
            this.initGui();
            return;
        }
        if (this.screen == Screen.DEPOSIT) {
            if (button.id >= 100 && button.id < 200) {
                SimNetwork.sendToServer(new C2SStallTrade(this.stallType, this.x, this.y, this.z,
                        C2SStallTrade.SELL_ONE, button.id - 100, 0, 0, 0, screenToPage(this.screen)));
                this.errorText = "";
            } else if (button.id >= 500 && button.id < 600) {
                SimNetwork.sendToServer(new C2SStallTrade(this.stallType, this.x, this.y, this.z,
                        C2SStallTrade.SELL_ALL, button.id - 500, 0, 0, 0, screenToPage(this.screen)));
                this.errorText = "";
            }
            return;
        }
        if (this.screen == Screen.COMMODITIES) {
            if (button.id >= 200 && button.id < 300) {
                int i = button.id - 200;
                if (i < this.cart.length && this.cart[i] > 0) {
                    this.cart[i]--;
                }
            } else if (button.id >= 300 && button.id < 400) {
                int i = button.id - 300;
                if (i < this.cart.length && this.cart[i] < this.goods.get(i).quantity) {
                    this.cart[i]++;
                }
            } else if (button.id == 400) {
                int total = 0;
                for (int q : this.cart) {
                    total += q;
                }
                if (total == 0) {
                    this.errorText = I18n.getString("container.sim.sim_gui_ATMs_added");
                    return;
                }
                for (int i = 0; i < this.cart.length; i++) {
                    if (this.cart[i] > 0) {
                        SimBank.Commodity c = this.goods.get(i);
                        SimNetwork.sendToServer(new C2SStallTrade(this.stallType, this.x, this.y, this.z,
                                C2SStallTrade.BUY, i, c.itemId, c.damage, this.cart[i],
                                screenToPage(this.screen)));
                        this.cart[i] = 0;
                    }
                }
                this.errorText = "";
            }
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
