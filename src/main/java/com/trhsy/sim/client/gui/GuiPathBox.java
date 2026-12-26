package com.trhsy.sim.client.gui;

import net.minecraft.I18n;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.packets.C2SAssignWorkBox;
import com.trhsy.sim.network.packets.C2SUpdatePathBox;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;
import net.minecraft.GuiTextField;

import java.util.List;

/**
 * 路径箱界面（客户端）——右键路径箱后由服务端 {@code S2COpenPathBoxGui} 打开。
 *
 * <p>展示已登记路线点，提供名称输入框 + "登记当前位置" / "清空全部"。同时支持<b>玩家手动选择一名市民</b>
 * 作为快递员站岗（路径箱无自动派工）：界面下方列出可派遣市民（按建造熟练度降序），点击"指派"把市民派来；
 * 当前快递员可"解除派遣"。</p>
 */
public class GuiPathBox extends GuiScreen {

    private final int boxX;
    private final int boxY;
    private final int boxZ;
    private final List<String> points;
    /** 当前快递员："uuid|姓名|熟练度" 或 null。 */
    private final String workerEntry;
    /** 可派遣市民："uuid|姓名|熟练度"（按建造熟练度降序）。 */
    private final List<String> candidates;

    private GuiTextField nameField;

    /** 候选列表每行高度。 */
    private static final int ROW_H = 18;
    /** 路线点最多显示行数（超出部分以"…还有 N"提示，给下方快递员区留空间）。 */
    private static final int ROUTE_CAP = 3;

    // ---- 动态布局（initGui 计算，drawScreen 复用，保证按钮与文本不错位）----
    private int routeBottom;
    private int courierLineY;
    private int candidatesTop;
    private int shownCandidates;

    public GuiPathBox(int x, int y, int z, List<String> points, String workerEntry, List<String> candidates) {
        this.boxX = x;
        this.boxY = y;
        this.boxZ = z;
        this.points = points;
        this.workerEntry = workerEntry;
        this.candidates = candidates;
    }

    @Override
    public void initGui() {
        this.buttonList.clear();
        int w = this.width / 2;

        this.nameField = new GuiTextField(this.fontRenderer, w - 150, 50, 200, 18);
        this.nameField.setMaxStringLength(32);
        this.nameField.setFocused(true);
        this.nameField.setText("路线点" + (safeSize(this.points) + 1));

        this.buttonList.add(new GuiButton(1, w - 150, 74, 95, 20, "登记当前位置"));
        this.buttonList.add(new GuiButton(2, w - 45, 74, 95, 20, "清空全部"));
        this.buttonList.add(new GuiButton(0, w - 40, this.height - 30, 80, 20, "关闭"));

        // 计算下方布局
        int routeRows = Math.min(safeSize(this.points), ROUTE_CAP);
        this.routeBottom = 116 + routeRows * 16;
        if (safeSize(this.points) > ROUTE_CAP) {
            this.routeBottom += 16;
        }
        this.courierLineY = this.routeBottom + 14;
        // 快递员 + 候选标题 + 候选列表
        int belowCourier = (this.workerEntry != null ? 18 : 4);
        this.candidatesTop = this.courierLineY + belowCourier + 20;

        // 当前快递员"解除"按钮（id 3）
        if (this.workerEntry != null) {
            this.buttonList.add(new GuiButton(3, w + 90, this.courierLineY - 2, 70, 18, "解除"));
        }
        // 候选"指派"按钮（id 100+i）
        int bottom = this.height - 34;
        int avail = (bottom - this.candidatesTop) / ROW_H;
        this.shownCandidates = Math.max(0, Math.min(Math.min(safeSize(this.candidates), 24), avail));
        for (int i = 0; i < this.shownCandidates; i++) {
            this.buttonList.add(new GuiButton(100 + i, w + 90, this.candidatesTop + i * ROW_H - 2, 70, 18, "指派"));
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        this.drawDefaultBackground();
        if (this.nameField != null) {
            this.nameField.updateCursorCounter();
        }
        int w = this.width / 2;

        this.drawCenteredString(this.fontRenderer, "§6路径箱 §f— 快递路线点管理", w, 14, 0xFFFFFF);
        this.drawCenteredString(this.fontRenderer,
                String.format("§7箱子 §f%d,%d,%d §7· 已登记 §e%d §7个路线点",
                        this.boxX, this.boxY, this.boxZ, safeSize(this.points)),
                w, 30, 0xAAAAAA);

        this.drawString(this.fontRenderer, "§7路线点名称：", w - 150, 38, 0xCCCCCC);
        if (this.nameField != null) {
            this.nameField.drawTextBox();
        }

        // 路线点列表（截断）
        if (safeSize(this.points) == 0) {
            this.drawString(this.fontRenderer,
                    "§8（暂无路线点，填写名称后点击“登记当前位置”）", w - 150, 116, 0x888888);
        } else {
            int ly = 116;
            int max = Math.min(safeSize(this.points), ROUTE_CAP);
            for (int i = 0; i < max; i++) {
                this.drawString(this.fontRenderer, "§7  - " + this.points.get(i), w - 150, ly, 0xDDDDDD);
                ly += 16;
            }
            if (safeSize(this.points) > max) {
                this.drawString(this.fontRenderer, "§8  … 还有 " + (safeSize(this.points) - max) + I18n.getString("container.sim.sim_gui_ATMs_for"),
                        w - 150, ly, 0x888888);
            }
        }

        // 快递员区
        this.drawString(this.fontRenderer, "§e快递员（玩家手动选择市民站岗）：", w - 150, this.courierLineY - 14, 0xFFFFFF);
        if (this.workerEntry != null) {
            this.drawString(this.fontRenderer, "§e  " + nameOf(this.workerEntry)
                    + " §7(建造熟练度 " + fmtSkill(this.workerEntry) + ")", w - 150, this.courierLineY, 0xFFFFFF);
        } else {
            this.drawString(this.fontRenderer, "§8  （未指派，请在下方选择市民）", w - 150, this.courierLineY, 0x888888);
        }

        // 候选列表
        this.drawCenteredString(this.fontRenderer,
                "§a可派遣市民 §7（按建造熟练度排序，点击「指派」）", w, this.candidatesTop - 14, 0xCCFFCC);
        for (int i = 0; i < this.shownCandidates; i++) {
            String e = this.candidates.get(i);
            this.drawString(this.fontRenderer, "§a  + " + nameOf(e) + " §7(建造 " + fmtSkill(e) + ")",
                    w - 150, this.candidatesTop + i * ROW_H, 0xCCFFCC);
        }
        if (safeSize(this.candidates) == 0) {
            this.drawString(this.fontRenderer, "§8  （没有可派遣的市民：先用 /sim spawn 生成，并确保其无业）",
                    w - 150, this.candidatesTop, 0x888888);
        } else if (this.shownCandidates < safeSize(this.candidates)) {
            this.drawString(this.fontRenderer, "§8  … 还有 " + (safeSize(this.candidates) - this.shownCandidates) + " 名可派遣",
                    w - 150, this.candidatesTop + this.shownCandidates * ROW_H, 0x888888);
        }

        super.drawScreen(mouseX, mouseY, partialTick);
        this.drawCenteredString(this.fontRenderer, "§8右键路径箱可重新打开本界面", w, this.height - 16, 0x888888);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) {
            this.mc.displayGuiScreen(null);
            return;
        }
        if (button.id == 1) {
            String name = this.nameField != null ? this.nameField.getText() : "";
            SimNetwork.sendToServer(new C2SUpdatePathBox(this.boxX, this.boxY, this.boxZ, C2SUpdatePathBox.ADD, name));
            return;
        }
        if (button.id == 2) {
            SimNetwork.sendToServer(new C2SUpdatePathBox(this.boxX, this.boxY, this.boxZ, C2SUpdatePathBox.CLEAR, ""));
            return;
        }
        if (button.id == 3) {
            SimNetwork.sendToServer(new C2SAssignWorkBox(this.boxX, this.boxY, this.boxZ, "", false));
            return;
        }
        if (button.id >= 100) {
            int i = button.id - 100;
            if (i < safeSize(this.candidates)) {
                SimNetwork.sendToServer(new C2SAssignWorkBox(this.boxX, this.boxY, this.boxZ,
                        uuidOf(this.candidates.get(i)), true));
            }
            return;
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (this.nameField != null) {
            this.nameField.mouseClicked(mouseX, mouseY, mouseButton);
        }
    }

    @Override
    protected void keyTyped(char c, int keyCode) {
        if (this.nameField != null && this.nameField.textboxKeyTyped(c, keyCode)) {
            return;
        }
        if (keyCode == 1) { // ESC
            this.mc.displayGuiScreen(null);
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private static int safeSize(List<String> l) {
        return l == null ? 0 : l.size();
    }

    private static String nameOf(String entry) {
        if (entry == null) {
            return "无名市民";
        }
        int first = entry.indexOf('|');
        int last = entry.lastIndexOf('|');
        if (first < 0) {
            return entry;
        }
        if (last == first) {
            return entry.substring(first + 1);
        }
        return entry.substring(first + 1, last);
    }

    private static String uuidOf(String entry) {
        if (entry == null) {
            return "";
        }
        int first = entry.indexOf('|');
        return first < 0 ? entry : entry.substring(0, first);
    }

    private static String fmtSkill(String entry) {
        if (entry == null) {
            return "0.0";
        }
        int last = entry.lastIndexOf('|');
        if (last < 0) {
            return "0.0";
        }
        try {
            return String.format("%.1f", Float.parseFloat(entry.substring(last + 1)));
        } catch (Exception e) {
            return "0.0";
        }
    }
}
