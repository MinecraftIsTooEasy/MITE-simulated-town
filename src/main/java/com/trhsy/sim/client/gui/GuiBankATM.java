package com.trhsy.sim.client.gui;

import net.minecraft.I18n;
import com.trhsy.sim.SimData;
import com.trhsy.sim.bank.SimBank;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.packets.C2SBankAtm;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;
import net.minecraft.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 银行 ATM 界面（客户端）——由服务端 {@code S2COpenBankAtmGui} 打开。
 *
 * <p>忠实原版 {@code GuiBankATM} 的三屏结构：START（存款项目 / 购买商品）、
 * DEPOSIT（列出背包里银行接受的 8 种矿石，逐个或整堆出售）、
 * COMMODITIES（当日上架商品，购物车加减数量后购买）。
 *
 * <p>与原版的关键差异：原版直接在客户端改 {@code ModSimLoader.money} 和背包（单机 mod 写法）；
 * 主树是服务端权威，所有出售/购买都发 {@link C2SBankAtm} 由服务端校验并结算，
 * 界面只发意图、不碰钱和背包。成功/失败由服务端 chat 提示与刷新包回执。</p>
 */
public class GuiBankATM extends GuiScreen {

    private enum Screen { START, DEPOSIT, COMMODITIES }

    private final int bankX;
    private final int bankY;
    private final int bankZ;
    private final int dimension;
    private final List<SimBank.Commodity> goods;

    private Screen screen = Screen.START;
    /** 购物车：每件商品当前选中的数量（下标与 goods 对齐）。 */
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

    public GuiBankATM(int x, int y, int z, int dimension, List<SimBank.Commodity> goods) {
        this(x, y, z, dimension, goods, 0);
    }

    public GuiBankATM(int x, int y, int z, int dimension, List<SimBank.Commodity> goods, int page) {
        this.bankX = x;
        this.bankY = y;
        this.bankZ = z;
        this.dimension = dimension;
        this.goods = goods == null ? new ArrayList<>() : goods;
        this.cart = new int[this.goods.size()];
        this.screen = pageToScreen(page);
    }

    @Override
    public void initGui() {
        this.buttonList.clear();
        int w = this.width / 2;
        if (this.screen == Screen.START) {
            this.buttonList.add(new GuiButton(0, w - 50, 50, 100, 20, I18n.getString("container.sim.sim_gui_ATMs_Deposit")));
            this.buttonList.add(new GuiButton(1, w - 50, 70, 100, 20, I18n.getString("container.sim.sim_gui_ATMs_Commodities")));
        } else if (this.screen == Screen.DEPOSIT) {
            int offset = 30;
            if (this.mc != null && this.mc.thePlayer != null) {
                for (int inv = 0; inv < this.mc.thePlayer.inventory.getSizeInventory(); inv++) {
                    ItemStack is = this.mc.thePlayer.inventory.getStackInSlot(inv);
                    if (is != null && SimBank.isDepositable(is.getItem())) {
                        float unit = SimBank.depositPrice(is.getItem());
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
        this.drawCenteredString(this.fontRenderer, I18n.getString("container.sim.sim_gui_ATMs_Ltd"), w, 5, 0xFFFFFF);
        if (this.screen == Screen.START) {
            this.drawCenteredString(this.fontRenderer, I18n.getString("container.sim.sim_gui_ATMs_Welcome"), w, 15, 0x00FF00);
            this.drawCenteredString(this.fontRenderer, I18n.getString("container.sim.sim_gui_ATMs_exchange"), w, 25, 0x00FF00);
            this.drawCenteredString(this.fontRenderer, I18n.getString("container.sim.sim_gui_ATMs_Diamonds"), w, 35, 0x00FF00);
        } else if (this.screen == Screen.DEPOSIT) {
            this.drawCenteredString(this.fontRenderer, I18n.getString("container.sim.sim_gui_ATMs_Items"), w, 15, 0x00FF00);
            int offset = 35;
            boolean has = false;
            if (this.mc != null && this.mc.thePlayer != null) {
                for (int inv = 0; inv < this.mc.thePlayer.inventory.getSizeInventory(); inv++) {
                    ItemStack is = this.mc.thePlayer.inventory.getStackInSlot(inv);
                    if (is != null && SimBank.isDepositable(is.getItem())) {
                        this.drawString(this.fontRenderer, is.stackSize + " x " + is.getDisplayName(), 40, offset, 0x00FF00);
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
                String name = itemName(c.itemId);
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
                int slot = button.id - 100;
                SimNetwork.sendToServer(new C2SBankAtm(this.bankX, this.bankY, this.bankZ,
                        C2SBankAtm.SELL_ONE, slot, 0, 0, screenToPage(this.screen)));
                this.errorText = "";
            } else if (button.id >= 500 && button.id < 600) {
                int slot = button.id - 500;
                SimNetwork.sendToServer(new C2SBankAtm(this.bankX, this.bankY, this.bankZ,
                        C2SBankAtm.SELL_ALL, slot, 0, 0, screenToPage(this.screen)));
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
                        SimNetwork.sendToServer(new C2SBankAtm(this.bankX, this.bankY, this.bankZ,
                                C2SBankAtm.BUY, i, this.goods.get(i).itemId, this.cart[i],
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

    private static String itemName(int itemId) {
        ItemStack stack = new ItemStack(itemId, 1, 0);
        return stack.getDisplayName();
    }
}
