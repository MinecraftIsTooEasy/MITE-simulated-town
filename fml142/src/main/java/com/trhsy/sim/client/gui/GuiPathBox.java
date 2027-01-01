package com.trhsy.sim.client.gui;

import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.packets.C2SAssignWorkBox;
import com.trhsy.sim.network.packets.C2SUpdatePathBox;
import net.minecraft.aut;
import net.minecraft.awe;
import net.minecraft.avf;

import java.util.List;

/**
 * 路径箱界面（客户端）——右键路径箱后由服务端 {@code S2COpenPathBoxGui} 打开。
 *
 * <p>展示已登记路线点，提供名称输入框 + "登记当前位置" / "清空全部"。同时支持<b>玩家手动选择一名市民</b>
 * 作为快递员站岗（路径箱无自动派工）：界面下方列出可派遣市民（按建造熟练度降序），点击"指派"把市民派来；
 * 当前快递员可"解除派遣"。</p>
 */
public class GuiPathBox extends awe {

    private final int boxX;
    private final int boxY;
    private final int boxZ;
    private final List<String> points;
    /** 当前快递员："uuid|姓名|熟练度" 或 null。 */
    private final String workerEntry;
    /** 可派遣市民："uuid|姓名|熟练度"（按建造熟练度降序）。 */
    private final List<String> candidates;

    private avf nameField;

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
    public void A_() {
        this.i.clear();
        int w = this.g / 2;

        this.nameField = new avf(this.o, w - 150, 50, 200, 18);
        this.nameField.f(32);
        this.nameField.b(true);
        this.nameField.a("路线点" + (safeSize(this.points) + 1));

        this.i.add(new aut(1, w - 150, 74, 95, 20, "登记当前位置"));
        this.i.add(new aut(2, w - 45, 74, 95, 20, "清空全部"));
        this.i.add(new aut(0, w - 40, this.h - 30, 80, 20, "关闭"));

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
            this.i.add(new aut(3, w + 90, this.courierLineY - 2, 70, 18, "解除"));
        }
        // 候选"指派"按钮（id 100+i）
        int bottom = this.h - 34;
        int avail = (bottom - this.candidatesTop) / ROW_H;
        this.shownCandidates = Math.max(0, Math.min(Math.min(safeSize(this.candidates), 24), avail));
        for (int i = 0; i < this.shownCandidates; i++) {
            this.i.add(new aut(100 + i, w + 90, this.candidatesTop + i * ROW_H - 2, 70, 18, "指派"));
        }
    }

    @Override
    public void a(int mouseX, int mouseY, float partialTick) {
        this.e();
        if (this.nameField != null) {
            this.nameField.a();
        }
        int w = this.g / 2;

        this.a(this.o, "§6路径箱 §f— 快递路线点管理", w, 14, 0xFFFFFF);
        this.a(this.o,
                String.format("§7箱子 §f%d,%d,%d §7· 已登记 §e%d §7个路线点",
                        this.boxX, this.boxY, this.boxZ, safeSize(this.points)),
                w, 30, 0xAAAAAA);

        this.b(this.o, "§7路线点名称：", w - 150, 38, 0xCCCCCC);
        if (this.nameField != null) {
            this.nameField.f();
        }

        // 路线点列表（截断）
        if (safeSize(this.points) == 0) {
            this.b(this.o,
                    "§8（暂无路线点，填写名称后点击“登记当前位置”）", w - 150, 116, 0x888888);
        } else {
            int ly = 116;
            int max = Math.min(safeSize(this.points), ROUTE_CAP);
            for (int i = 0; i < max; i++) {
                this.b(this.o, "§7  - " + this.points.get(i), w - 150, ly, 0xDDDDDD);
                ly += 16;
            }
            if (safeSize(this.points) > max) {
                this.b(this.o, "§8  … 还有 " + (safeSize(this.points) - max) + " 个",
                        w - 150, ly, 0x888888);
            }
        }

        // 快递员区
        this.b(this.o, "§e快递员（玩家手动选择市民站岗）：", w - 150, this.courierLineY - 14, 0xFFFFFF);
        if (this.workerEntry != null) {
            this.b(this.o, "§e  " + nameOf(this.workerEntry)
                    + " §7(建造熟练度 " + fmtSkill(this.workerEntry) + ")", w - 150, this.courierLineY, 0xFFFFFF);
        } else {
            this.b(this.o, "§8  （未指派，请在下方选择市民）", w - 150, this.courierLineY, 0x888888);
        }

        // 候选列表
        this.a(this.o,
                "§a可派遣市民 §7（按建造熟练度排序，点击「指派」）", w, this.candidatesTop - 14, 0xCCFFCC);
        for (int i = 0; i < this.shownCandidates; i++) {
            String e = this.candidates.get(i);
            this.b(this.o, "§a  + " + nameOf(e) + " §7(建造 " + fmtSkill(e) + ")",
                    w - 150, this.candidatesTop + i * ROW_H, 0xCCFFCC);
        }
        if (safeSize(this.candidates) == 0) {
            this.b(this.o, "§8  （没有可派遣的市民：先用 /sim spawn 生成，并确保其无业）",
                    w - 150, this.candidatesTop, 0x888888);
        } else if (this.shownCandidates < safeSize(this.candidates)) {
            this.b(this.o, "§8  … 还有 " + (safeSize(this.candidates) - this.shownCandidates) + " 名可派遣",
                    w - 150, this.candidatesTop + this.shownCandidates * ROW_H, 0x888888);
        }

        super.a(mouseX, mouseY, partialTick);
        this.a(this.o, "§8右键路径箱可重新打开本界面", w, this.h - 16, 0x888888);
    }

    @Override
    protected void a(aut button) {
        if (button.g == 0) {
            this.f.a((awe) null);
            return;
        }
        if (button.g == 1) {
            String name = this.nameField != null ? this.nameField.b() : "";
            SimNetwork.sendToServer(new C2SUpdatePathBox(this.boxX, this.boxY, this.boxZ, C2SUpdatePathBox.ADD, name));
            return;
        }
        if (button.g == 2) {
            SimNetwork.sendToServer(new C2SUpdatePathBox(this.boxX, this.boxY, this.boxZ, C2SUpdatePathBox.CLEAR, ""));
            return;
        }
        if (button.g == 3) {
            SimNetwork.sendToServer(new C2SAssignWorkBox(this.boxX, this.boxY, this.boxZ, "", false));
            return;
        }
        if (button.g >= 100) {
            int i = button.g - 100;
            if (i < safeSize(this.candidates)) {
                SimNetwork.sendToServer(new C2SAssignWorkBox(this.boxX, this.boxY, this.boxZ,
                        uuidOf(this.candidates.get(i)), true));
            }
            return;
        }
    }

    @Override
    protected void a(int mouseX, int mouseY, int mouseButton) {
        super.a(mouseX, mouseY, mouseButton);
        if (this.nameField != null) {
            this.nameField.a(mouseX, mouseY, mouseButton);
        }
    }

    @Override
    protected void a(char c, int keyCode) {
        if (this.nameField != null && this.nameField.a(c, keyCode)) {
            return;
        }
        if (keyCode == 1) { // ESC
            this.f.a((awe) null);
        }
    }

    @Override
    public boolean f() {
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
