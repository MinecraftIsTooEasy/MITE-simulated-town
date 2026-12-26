package com.trhsy.sim.client.gui;

import net.minecraft.I18n;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.packets.C2SAssignWorkBox;
import com.trhsy.sim.network.packets.C2SUpdateWorkBox;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;

import java.util.List;

/**
 * 养殖箱 / 采矿箱配置界面（客户端）——右键对应箱子后由服务端 {@code S2COpenWorkBoxGui} 打开。
 *
 * <p>继承 {@link GuiScreen}。展示并允许调整：启用状态开关、工作半径（2~32）。
 * <b>核心：由玩家手动选择哪名市民来干活</b>——界面列出"可派遣市民"（按相关熟练度降序），
 * 玩家点击"指派"把一个市民派到本箱；当前已派遣的市民可"解除派遣"。实际产出/收入仍由市民职业系统驱动。</p>
 */
public class GuiWorkBox extends GuiScreen {

    private final int boxX;
    private final int boxY;
    private final int boxZ;
    private final String title;
    private final String workType;
    private boolean active;
    private int radius;
    /** 当前派遣："uuid|姓名|熟练度" 或 null。 */
    private final String workerEntry;
    /** 可派遣市民："uuid|姓名|熟练度"（按相关熟练度降序）。 */
    private final List<String> candidates;

    /** 候选列表每行高度。 */
    private static final int ROW_H = 18;
    /** 候选列表最多显示的行数。 */
    private static final int MAX_ROWS = 16;
    /** 候选列表首行 y。 */
    private static final int LIST_TOP = 148;

    public GuiWorkBox(int x, int y, int z, String title, String workType, boolean active, int radius,
                      String workerEntry, List<String> candidates) {
        this.boxX = x;
        this.boxY = y;
        this.boxZ = z;
        this.title = title == null ? "工作箱" : title;
        this.workType = workType == null ? "" : workType;
        this.active = active;
        this.radius = radius;
        this.workerEntry = workerEntry;
        this.candidates = candidates;
    }

    /** 相关熟练度中文名（用于列表标题）。 */
    private String skillLabel() {
        return "farm".equals(this.workType) ? "务农" : I18n.getString("container.sim.MINING");
    }

    @Override
    public void initGui() {
        this.buttonList.clear();
        int w = this.width / 2;

        // 启用 / 停用开关（id 1）
        this.buttonList.add(new GuiButton(1, w - 150, 60, 140, 20,
                this.active ? "§a已启用（点击停用）" : "§c已停用（点击启用）"));
        // 工作半径 -（id 2）/ +（id 3）
        this.buttonList.add(new GuiButton(2, w + 10, 60, 30, 20, "-"));
        this.buttonList.add(new GuiButton(3, w + 44, 60, 30, 20, "+"));
        // 关闭（id 0）
        this.buttonList.add(new GuiButton(0, w - 40, this.height - 30, 80, 20, "关闭"));

        // 解除当前派遣（id 4，有派遣时才放）
        if (this.workerEntry != null) {
            this.buttonList.add(new GuiButton(4, w + 120, 106, 60, 18, "解除"));
        }
        // 候选"指派"按钮（id 100+i），行坐标与 drawScreen 共用 LIST_TOP
        int n = shownCandidates();
        for (int i = 0; i < n; i++) {
            this.buttonList.add(new GuiButton(100 + i, w + 120, LIST_TOP + i * ROW_H - 2, 60, 18, "指派"));
        }
    }

    /** 实际可显示的候选行数（受列表长度与屏幕高度双重约束）。 */
    private int shownCandidates() {
        int cap = Math.min(safeSize(this.candidates), MAX_ROWS);
        int bottom = this.height - 34;
        int avail = (bottom - LIST_TOP) / ROW_H;
        return Math.max(0, Math.min(cap, avail));
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        this.drawDefaultBackground();
        int w = this.width / 2;

        this.drawCenteredString(this.fontRenderer, "§6" + this.title + " §f— 工作配置", w, 14, 0xFFFFFF);
        this.drawCenteredString(this.fontRenderer,
                String.format("§7箱子 §f%d,%d,%d", this.boxX, this.boxY, this.boxZ), w, 30, 0xAAAAAA);

        this.drawString(this.fontRenderer, "§7启用状态：", w - 150, 46, 0xCCCCCC);
        this.drawString(this.fontRenderer,
                this.active ? "§a已启用" : "§c已停用", w - 70, 46, 0xFFFFFF);
        this.drawString(this.fontRenderer, "§7工作半径：", w - 150, 66, 0xCCCCCC);
        this.drawString(this.fontRenderer, "§e" + this.radius + " §7格（2~32）", w + 80, 66, 0xFFFFFF);

        // 当前派遣
        this.drawString(this.fontRenderer, "§e市民派遣：", w - 150, 92, 0xFFFFFF);
        if (this.workerEntry != null) {
            this.drawString(this.fontRenderer, "§e" + nameOf(this.workerEntry)
                            + " §7(" + this.skillLabel() + "熟练度 " + fmtSkill(this.workerEntry) + ")",
                    w - 70, 108, 0xFFFFFF);
        } else {
            this.drawString(this.fontRenderer, "§8（未指派，请在下方选择市民）", w - 70, 108, 0x888888);
        }

        // 候选列表
        this.drawCenteredString(this.fontRenderer,
                "§a可派遣市民 §7（按" + this.skillLabel() + "熟练度排序，点击「指派」）", w, 132, 0xCCFFCC);
        int n = shownCandidates();
        for (int i = 0; i < n; i++) {
            String e = this.candidates.get(i);
            this.drawString(this.fontRenderer, "§a  + " + nameOf(e)
                    + " §7(" + this.skillLabel() + " " + fmtSkill(e) + ")", w - 150, LIST_TOP + i * ROW_H, 0xCCFFCC);
        }
        if (safeSize(this.candidates) == 0) {
            this.drawString(this.fontRenderer, "§8  （没有可派遣的市民：先用 /sim spawn 生成，并确保其无业）",
                    w - 150, LIST_TOP, 0x888888);
        } else if (n < safeSize(this.candidates)) {
            this.drawString(this.fontRenderer, "§8  … 还有 " + (safeSize(this.candidates) - n) + " 名可派遣",
                    w - 150, LIST_TOP + n * ROW_H, 0x888888);
        }

        super.drawScreen(mouseX, mouseY, partialTick);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) {
            this.mc.displayGuiScreen(null);
            return;
        }
        if (button.id == 1) {
            this.active = !this.active;
            SimNetwork.sendToServer(new C2SUpdateWorkBox(this.boxX, this.boxY, this.boxZ, this.active, this.radius));
            return;
        }
        if (button.id == 2) {
            this.radius = Math.max(2, this.radius - 1);
            SimNetwork.sendToServer(new C2SUpdateWorkBox(this.boxX, this.boxY, this.boxZ, this.active, this.radius));
            return;
        }
        if (button.id == 3) {
            this.radius = Math.min(32, this.radius + 1);
            SimNetwork.sendToServer(new C2SUpdateWorkBox(this.boxX, this.boxY, this.boxZ, this.active, this.radius));
            return;
        }
        if (button.id == 4) {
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
    public boolean doesGuiPauseGame() {
        return false;
    }

    // ---------------------------------------------------------------- 小工具

    private static int safeSize(List<String> l) {
        return l == null ? 0 : l.size();
    }

    /** "uuid|姓名|熟练度" → 姓名。 */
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

    /** "uuid|姓名|熟练度" → uuid。 */
    private static String uuidOf(String entry) {
        if (entry == null) {
            return "";
        }
        int first = entry.indexOf('|');
        return first < 0 ? entry : entry.substring(0, first);
    }

    /** "uuid|姓名|熟练度" → 熟练度（保留 1 位小数）。 */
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
