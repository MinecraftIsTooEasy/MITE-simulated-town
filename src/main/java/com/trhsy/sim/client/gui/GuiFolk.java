package com.trhsy.sim.client.gui;

import net.minecraft.I18n;
import com.trhsy.sim.network.packets.S2COpenFolkGui;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;

/**
 * 市民信息界面（客户端）——右键市民后由服务端 {@code S2COpenFolkGui} 打开。
 *
 * <p>忠实原版 {@code GuiFolk} 的页面结构：
 * <ol>
 *   <li>基本信息：姓名/年龄/性别/种族/职业/住宅/三项技能/怀孕进度（对齐原版）；</li>
 *   <li>关系：逐条列出「对方名:称呼」（原版 FolkRelationship.getText()）；</li>
 *   <li>状态与饥饿：当前状态文本 + 饥饿档位与数值；</li>
 *   <li>特质：三项特质名称与效果描述（对齐原版 page 3）；</li>
 *   <li>婚姻状况：已婚/有对象/单身狗（主树扩展，保留）。</li>
 * </ol>
 * <p>MITE 1.6.4 的 GuiScreen 无贴图方法，按主树既有 GUI 惯例用纯文字 + 渐变背景绘制。</p>
 */
public class GuiFolk extends GuiScreen {

    private final String uuid;
    private final String name;
    private final int age;
    private final String raceName;
    private final int gender;
    private final String jobTitle;
    private final String housingStatus;
    private final String relationshipStatus;
    private final String status;
    private final String hungerStatus;
    private final String relationshipData;
    private final float skillBuilding;
    private final float skillFarming;
    private final float skillMining;
    private final String trait1;
    private final String trait2;
    private final String trait3;
    private final String traitDesc1;
    private final String traitDesc2;
    private final String traitDesc3;
    private final float pregnancyStage;

    private int page = 0;

    public GuiFolk(S2COpenFolkGui msg) {
        this.uuid = msg.uuid();
        this.name = msg.name();
        this.age = msg.age();
        this.raceName = msg.raceName();
        this.gender = msg.gender();
        this.jobTitle = msg.jobTitle();
        this.housingStatus = msg.housingStatus();
        this.relationshipStatus = msg.relationshipStatus();
        this.status = msg.status();
        this.hungerStatus = msg.hungerStatus();
        this.relationshipData = msg.relationshipData();
        this.skillBuilding = msg.skillBuilding();
        this.skillFarming = msg.skillFarming();
        this.skillMining = msg.skillMining();
        this.trait1 = msg.trait1();
        this.trait2 = msg.trait2();
        this.trait3 = msg.trait3();
        this.traitDesc1 = msg.traitDesc1();
        this.traitDesc2 = msg.traitDesc2();
        this.traitDesc3 = msg.traitDesc3();
        this.pregnancyStage = msg.pregnancyStage();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void initGui() {
        super.initGui();
        this.buttonList.clear();
        int cx = this.width / 2;
        this.buttonList.add(new GuiButton(0, 5, 5, 50, 20, I18n.getString("container.sim.sim_gui_BC_Done")));
        if (this.page == 0) {
            this.buttonList.add(new GuiButton(1, cx + 20, 60, 100, 20, I18n.getString("container.sim.gui_Folk_Relationship")));
            this.buttonList.add(new GuiButton(2, cx + 20, 84, 100, 20, "状态与需要"));
            this.buttonList.add(new GuiButton(3, cx + 20, 108, 100, 20, "特质"));
            this.buttonList.add(new GuiButton(4, cx + 20, 132, 100, 20, "婚姻状况"));
        } else {
            this.buttonList.add(new GuiButton(9, 5, this.height - 28, 60, 20, I18n.getString("container.sim.sim_gui_BC_Go_Back")));
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        this.drawDefaultBackground();
        int cx = this.width / 2;
        int x = cx - 150;

        if (this.page == 0) {
            this.drawCenteredString(this.fontRenderer, "§6" + this.name + " §f— 市民信息", cx, 30, 0xFFFFFF);
            int y = 48;
            this.drawString(this.fontRenderer, "§7姓名：§f" + this.name, x, y, 0xFFFFFF); y += 13;
            this.drawString(this.fontRenderer, "§7年龄：§f" + this.age + I18n.getString("container.sim.gui_Folk_years_old"), x, y, 0xFFFFFF); y += 13;
            this.drawString(this.fontRenderer, "§7性别：§f" + (this.gender == 0 ? "男" : "女"), x, y, 0xFFFFFF); y += 13;
            this.drawString(this.fontRenderer, "§7种族：§f" + safe(this.raceName), x, y, 0xFFFFFF); y += 13;
            this.drawString(this.fontRenderer, "§7职业：§f" + this.jobTitle, x, y, 0xFFFFFF); y += 13;
            this.drawString(this.fontRenderer, "§7住宅：§f" + this.housingStatus, x, y, 0xFFFFFF); y += 13;
            this.drawString(this.fontRenderer, "§7建筑技能：§f" + fmt(this.skillBuilding), x, y, 0xFFFFFF); y += 13;
            this.drawString(this.fontRenderer, "§7农耕技能：§f" + fmt(this.skillFarming), x, y, 0xFFFFFF); y += 13;
            this.drawString(this.fontRenderer, "§7采矿技能：§f" + fmt(this.skillMining), x, y, 0xFFFFFF); y += 13;
            if (this.pregnancyStage > 0.0F) {
                int days = (int) (this.pregnancyStage * 9.0F);
                this.drawString(this.fontRenderer,
                        "§7医疗状况：§d" + (days <= 0 ? "刚怀孕" : "怀孕 " + days + " 天"),
                        x, y, 0xFFFFFF);
            }
        } else if (this.page == 1) {
            this.drawCenteredString(this.fontRenderer, "§6关系", cx, 30, 0xFFFFFF);
            int y = 56;
            if (this.relationshipData == null || this.relationshipData.isEmpty()) {
                this.drawString(this.fontRenderer, "§7暂无关系记录", x, y, 0xAAAAAA);
            } else {
                for (String rel : this.relationshipData.split(";")) {
                    if (rel == null || rel.trim().isEmpty()) {
                        continue;
                    }
                    this.drawString(this.fontRenderer, "§f" + rel, x, y, 0xFFFFFF);
                    y += 16;
                    if (y > this.height - 40) {
                        break;
                    }
                }
            }
        } else if (this.page == 2) {
            this.drawCenteredString(this.fontRenderer, "§6" + this.name + " 的状态与需要", cx, 30, 0xFFFFFF);
            this.drawString(this.fontRenderer, "§7状态：§f" + this.status, x, 60, 0xFFFFFF);
            this.drawString(this.fontRenderer, "§7饥饿：§f" + this.hungerStatus, x, 84, 0xFFFFFF);
        } else if (this.page == 3) {
            this.drawCenteredString(this.fontRenderer, "§6" + this.name + " 的特质", cx, 30, 0xFFFFFF);
            int y = 52;
            y = drawTrait(x, y, this.trait1, this.traitDesc1);
            y = drawTrait(x, y, this.trait2, this.traitDesc2);
            drawTrait(x, y, this.trait3, this.traitDesc3);
        } else if (this.page == 4) {
            this.drawCenteredString(this.fontRenderer, "§6婚姻状况", cx, 30, 0xFFFFFF);
            this.drawString(this.fontRenderer, "§f" + this.relationshipStatus, x, 60, 0xFFFFFF);
        }

        super.drawScreen(mouseX, mouseY, partialTick);
    }

    /** 按原版 GuiFolk page 3 的 28 字换行绘制一条特质及其效果描述。 */
    private int drawTrait(int x, int y, String title, String desc) {
        this.drawString(this.fontRenderer, "§6" + safe(title) + "§f:", x, y, 0xFFFFFF);
        y += 13;
        String text = safe(desc);
        int line = 28;
        for (int start = 0; start < text.length() && y < this.height - 32; start += line) {
            int end = Math.min(start + line, text.length());
            this.drawString(this.fontRenderer, "§7" + text.substring(start, end), x, y, 0xFFFFFF);
            y += 12;
        }
        return y + 6;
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
        if (button.id == 9) {
            this.page = 0;
            this.initGui();
            return;
        }
        if (button.id >= 1 && button.id <= 4) {
            this.page = button.id;
            this.initGui();
        }
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    private static String fmt(float v) {
        return String.format("%.2f", v);
    }
}
