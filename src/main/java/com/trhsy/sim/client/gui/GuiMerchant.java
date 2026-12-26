package com.trhsy.sim.client.gui;

import net.minecraft.I18n;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.packets.C2SMerchantBuy;
import com.trhsy.sim.network.packets.C2SMerchantSell;
import com.trhsy.sim.util.PricesForBlocks;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;

import java.util.Arrays;

/**
 * 建筑商建材买卖界面（客户端）——由服务端 {@code S2COpenMerchantGui} 打开。
 *
 * <p>忠实原版 {@code GuiMerchant} 的结构：START 页（问候语 + 买/卖两按钮）→
 * 购买页（九种建材按 64 个一包计价，&lt; / &gt; 调数量、底部 Total、* 购买 *）→
 * 出售页（原版保留但当前流程点击「我想卖建筑材料」即直接发包关闭，与原文一致）。
 * 文案全部取自原版 {@code zh_cn.lang}（Merchant0..24）。</p>
 *
 * <p>价格来自服务端随包下发的快照（专用服下客户端拿不到服务端动态价格）；
 * 点击购买只发意图给服务端，余额是否足够由服务端权威判定。</p>
 */
public class GuiMerchant extends GuiScreen {

    /** 原版 lang Merchant16..24，下标与 {@code SimMerchant.blockForIndex} 一致。 */
    private static final String[] BLOCK_NAMES = com.trhsy.sim.npc.SimMerchant.BLOCK_NAMES;
    /** 与原版一致的单档数量上限（服务端同样按 64 包钳制，两端口径统一）。 */
    private static final int MAX_PACKS = 64;

    private final int bankX;
    private final int bankY;
    private final int bankZ;
    /** 服务端下发的 9 档买入价（一包价）。 */
    private final float[] prices;
    /** 服务端下发的 9 档每包个数（原版 64；MITE 堆叠上限下木板/栏栅 8、其余 4）。 */
    private final int[] packSizes = new int[9];
    /** 9 档选购包数。 */
    private final int[] quantities = new int[9];
    /** 原版出售页数量上限（原版初始化后无人赋值恒 0，忠实保留结构）。 */
    private final int[] sellLimits = new int[9];

    private int currentPage = 0;
    private float totalCost = 0.0F;

    public GuiMerchant(int x, int y, int z, float[] prices, int[] packSizes) {
        this.bankX = x;
        this.bankY = y;
        this.bankZ = z;
        this.prices = new float[9];
        if (prices != null) {
            System.arraycopy(prices, 0, this.prices, 0, Math.min(9, prices.length));
        }
        if (packSizes != null) {
            System.arraycopy(packSizes, 0, this.packSizes, 0, Math.min(9, packSizes.length));
        } else {
            Arrays.fill(this.packSizes, 64);
        }
    }

    /** 是否全部为原版 64 个一包（用于决定文案是否沿用原版"64"字样）。 */
    private boolean isVanillaPack() {
        for (int i = 0; i < 9; i++) {
            if (this.packSizes[i] != 64) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void initGui() {
        Arrays.fill(this.quantities, 0);
        Arrays.fill(this.sellLimits, 0);
        this.showPage();
    }

    private void showPage() {
        this.buttonList.clear();
        this.buttonList.add(new GuiButton(0, 2, 2, 50, 20, I18n.getString("container.sim.sim_gui_BC_Go_Back")));
        if (this.currentPage == 0) {
            this.buttonList.add(new GuiButton(1, this.width / 2 - 100, 70, 200, 20, I18n.getString("container.sim.Merchant7")));
            this.buttonList.add(new GuiButton(2, this.width / 2 - 100, 90, 200, 20, I18n.getString("container.sim.Merchant8")));
        } else if (this.currentPage == 1) {
            for (int b = 0; b < 9; b++) {
                this.buttonList.add(new GuiButton(100 + b, 250, 35 + b * 20, 20, 20, "<"));
                this.buttonList.add(new GuiButton(200 + b, 270, 35 + b * 20, 20, 20, ">"));
            }
            this.buttonList.add(new GuiButton(2, this.width - 100, this.height - 20, 100, 20, I18n.getString("container.sim.Merchant9")));
        } else if (this.currentPage == 2) {
            for (int b = 0; b < 9; b++) {
                this.buttonList.add(new GuiButton(100 + b, 250, 35 + b * 20, 20, 20, "<"));
                this.buttonList.add(new GuiButton(200 + b, 270, 35 + b * 20, 20, 20, ">"));
            }
            this.buttonList.add(new GuiButton(2, this.width - 100, this.height - 20, 100, 20, I18n.getString("container.sim.Merchant10")));
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        this.drawDefaultBackground();
        if (this.currentPage == 0) {
            this.drawCenteredString(this.fontRenderer, I18n.getString("container.sim.Merchant0"),
                    this.width / 2, 5, 0xFFFFFF);
        } else if (this.currentPage == 1) {
            this.drawCenteredString(this.fontRenderer, I18n.getString("container.sim.Merchant1"),
                    this.width / 2, 5, 0xFFFFFF);
            this.drawString(this.fontRenderer, I18n.getString("container.sim.Merchant2"), 2, 25, 0xFFFFA0);
            this.drawString(this.fontRenderer, I18n.getString("container.sim.Merchant3"), 100, 25, 0xFFFFA0);
            this.drawString(this.fontRenderer, this.isVanillaPack() ? I18n.getString("container.sim.Merchant4") : "数量（包）", 200, 25, 0xFFFFA0);
            this.drawString(this.fontRenderer, I18n.getString("container.sim.Merchant5"), 350, 25, 0xFFFFA0);
            float grandTotal = 0.0F;
            for (int b = 0; b < 9; b++) {
                float fprice = this.prices[b];
                String price = PricesForBlocks.formatPrice(fprice);
                String subtotal = PricesForBlocks.formatPrice(this.quantities[b] * fprice);
                grandTotal += this.quantities[b] * fprice;
                String name = this.isVanillaPack() ? BLOCK_NAMES[b]
                        : BLOCK_NAMES[b] + "(" + this.packSizes[b] + "个/包)";
                this.drawString(this.fontRenderer, name, 2, 40 + b * 20, 0xFFFFFF);
                this.drawString(this.fontRenderer, price, 100, 40 + b * 20, 0xFFFFFF);
                this.drawString(this.fontRenderer, this.quantities[b] + "", 200, 40 + b * 20, 0xFFFFFF);
                this.drawString(this.fontRenderer, subtotal, 350, 40 + b * 20, 0xFFFFFF);
            }
            this.drawString(this.fontRenderer, "Total: " + PricesForBlocks.formatPrice(grandTotal),
                    2, this.height - 15, 0xF0FFFF);
            this.totalCost = grandTotal;
        }
        super.drawScreen(mouseX, mouseY, partialTick);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) {
            this.mc.displayGuiScreen(null);
            return;
        }
        if (this.currentPage == 0) {
            if (button.id == 1) {
                this.currentPage = 1;
                this.showPage();
            } else if (button.id == 2) {
                // 原版：点「我想卖建筑材料」直接发送 PacketSellStuff 并关界面
                SimNetwork.sendToServer(new C2SMerchantSell(this.bankX, this.bankY, this.bankZ));
                this.mc.displayGuiScreen(null);
            }
        } else if (this.currentPage == 1) {
            if (button.id >= 100 && button.id < 200) {
                int b = button.id - 100;
                if (this.quantities[b] > 0) {
                    this.quantities[b]--;
                }
            } else if (button.id >= 200) {
                int b = button.id - 200;
                if (b >= 0 && b < 9 && this.quantities[b] < MAX_PACKS) {
                    this.quantities[b]++;
                }
            } else if (button.id == 2) {
                // 余额与价格由服务端权威校验；客户端只发意图并关闭界面（与原版同流程）
                SimNetwork.sendToServer(new C2SMerchantBuy(this.bankX, this.bankY, this.bankZ, this.quantities));
                this.mc.displayGuiScreen(null);
            }
        } else if (this.currentPage == 2) {
            // 原版保留的出售页（当前流程不可达），按原文逻辑保留
            if (button.id >= 100 && button.id < 200) {
                int b = button.id - 100;
                if (this.quantities[b] > 0) {
                    this.quantities[b]--;
                }
            } else if (button.id >= 200) {
                int b = button.id - 200;
                if (b >= 0 && b < 9 && this.quantities[b] < this.sellLimits[b]) {
                    this.quantities[b]++;
                }
            } else if (button.id == 2) {
                SimNetwork.sendToServer(new C2SMerchantSell(this.bankX, this.bankY, this.bankZ));
                this.mc.displayGuiScreen(null);
            }
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
