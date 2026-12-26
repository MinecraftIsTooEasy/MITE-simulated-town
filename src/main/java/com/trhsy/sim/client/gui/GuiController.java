package com.trhsy.sim.client.gui;

import net.minecraft.I18n;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.packets.C2SFireWorker;
import com.trhsy.sim.network.packets.C2SHireWorker;
import com.trhsy.sim.network.packets.C2SRotateFacing;
import com.trhsy.sim.network.packets.C2SDemolishBuilding;
import com.trhsy.sim.network.packets.C2SOpenTerrainGui;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;

import java.util.List;

/**
 * 建筑管理界面（客户端）——右键控制箱后由服务端 {@code S2COpenControllerGui} 打开。
 *
 * <p>继承 {@link GuiScreen}（1.6.4 没有 1.12.2 的 Container/Widget 抽象）。展示建筑信息，并：
 * <ul>
 *   <li>住宅：列出自动入住的居民（只读）。</li>
 *   <li>工作建筑：列出工人（带"解雇"按钮）+ 附近可雇佣市民（带"雇佣"按钮）。</li>
 *   <li>装饰/其他：只显示说明，不入住也不招工。</li>
 * </ul>
 *
 * <p>点击"雇佣/解雇"会把 {@code C2SHireWorker}/{@code C2SFireWorker} 发给服务端；
 * 服务端权威校验后，会主动把刷新后的本界面重新推回客户端（见 {@code S2COpenControllerGui.resend}）。</p>
 */
public class GuiController extends GuiScreen {

    /** 每屏最多显示的工人/可雇佣条目数（超出部分忽略，避免界面溢出）。 */
    private static final int PER_PAGE = 8;
    /** 工人区第一行的 y。 */
    private static final int LIST_TOP = 72;
    /** 行高。 */
    private static final int ROW_H = 20;
    /** "雇佣/解雇"按钮与列表文本的 x 偏移（相对屏幕水平中心）。 */
    private static final int BTN_X_OFF = 80;

    private final int boxX;
    private final int boxY;
    private final int boxZ;
    private final String type;
    private final String name;
    private final String workType;
    private final int maxResidents;
    private final int maxWorkers;
    private final List<String> residents;
    private final List<String> workers;
    private final List<String> hireable;

    public GuiController(int x, int y, int z, String type, String name, String workType,
                         int maxResidents, int maxWorkers, List<String> residents,
                         List<String> workers, List<String> hireable) {
        this.boxX = x;
        this.boxY = y;
        this.boxZ = z;
        this.type = type == null ? "decorative" : type;
        this.name = name == null ? "未知建筑" : name;
        this.workType = workType == null ? "" : workType;
        this.maxResidents = maxResidents;
        this.maxWorkers = maxWorkers;
        this.residents = residents;
        this.workers = workers;
        this.hireable = hireable;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        this.buttonList.clear();
        int w = this.width / 2;

        if ("work".equals(this.type)) {
            // 工人：解雇按钮（id 200+i）——与 drawScreen 用同一套行坐标，否则按钮会与文本错位
            int nW = workerRows();
            for (int i = 0; i < nW; i++) {
                this.buttonList.add(new GuiButton(200 + i, w + BTN_X_OFF, workerRowY(i) - 2, 64, 18, I18n.getString("container.sim.Fire")));
            }
            // 可雇佣：雇佣按钮（id 100+i）
            // 旧实现这里写死 `72 + PER_PAGE*20 + 8`（按"工人满 8 行"预留），而 drawScreen 是按
            // **实际** 工人数排版 → 两者差出上百像素，"雇佣"按钮被顶到屏幕底部之外，
            // 玩家看不到也点不到（"无法招募员工"的直接原因）。现改为共用 hireRowY()。
            int nH = hireRows();
            for (int i = 0; i < nH; i++) {
                this.buttonList.add(new GuiButton(100 + i, w + BTN_X_OFF, hireRowY(i) - 2, 64, 18, I18n.getString("container.sim.Hire0")));
            }
        }

        // 转动朝向按钮（对齐原版 GuiBlockControllerBlock 的 Rotate_Stairs）：
        // 旋转整栋建筑内的楼梯/火把/梯子/门/床等朝向型方块，id=300 不与雇佣(100+)/解雇(200+)冲突。
        this.buttonList.add(new GuiButton(300, w + 50, this.height - 30, 120, 20, "转动朝向"));
        // 拆除建筑（对齐原版 PacketDemolishBuilding → Building.demolish(world, true)）
        this.buttonList.add(new GuiButton(301, w + 50, this.height - 54, 120, 20, "拆除建筑"));
        // 地形规划（对齐原版 GuiBlockConstructorBlock 第 13 页的 9 个地形选项）
        if ("work".equals(this.type)) {
            this.buttonList.add(new GuiButton(302, w + 50, this.height - 78, 120, 20, "地形规划"));
        }

        // 关闭按钮
        this.buttonList.add(new GuiButton(0, w - 40, this.height - 30, 80, 20, "关闭"));
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        this.drawDefaultBackground();
        int w = this.width / 2;

        this.drawCenteredString(this.fontRenderer, "§6模拟城市 §f— 建筑管理", w, 14, 0xFFFFFF);
        this.drawCenteredString(this.fontRenderer,
                String.format("§f%s §7类型 §e%s §7· 控制箱 §f%d,%d,%d",
                        this.name, typeName(), this.boxX, this.boxY, this.boxZ),
                w, 30, 0xAAAAAA);

        if ("residential".equals(this.type)) {
            this.drawString(this.fontRenderer,
                    String.format("§e居民 §f(%d/%d) §7— 满足条件的市民会自动入住", safeSize(this.residents), this.maxResidents),
                    w - 150, 54, 0xFFFFFF);
            int y = LIST_TOP;
            int n = Math.min(safeSize(this.residents), 12);
            for (int i = 0; i < n; i++) {
                this.drawString(this.fontRenderer, "§7  - " + nameOf(this.residents.get(i)), w - 150, y + i * 16, 0xCCCCCC);
            }
            y += n * 16;
            if (safeSize(this.residents) == 0) {
                this.drawString(this.fontRenderer,
                        "§8  （暂无居民：无家可归的成年市民会在一分钟内自动入住，请确保已建住宅）",
                        w - 150, y, 0x888888);
            } else if (safeSize(this.residents) > 12) {
                this.drawString(this.fontRenderer, "§8  … 还有 " + (safeSize(this.residents) - 12) + " 名", w - 150, y, 0x888888);
            }
        } else if ("work".equals(this.type)) {
            this.drawString(this.fontRenderer,
                    String.format("§e工人 §f(%d/%d) §7[工种 §f%s§7]", safeSize(this.workers), this.maxWorkers, this.workType),
                    w - 150, 54, 0xFFFFFF);
            int nW = workerRows();
            for (int i = 0; i < nW; i++) {
                this.drawString(this.fontRenderer, "§7  - " + nameOf(this.workers.get(i)), w - 150, workerRowY(i), 0xCCCCCC);
            }
            if (safeSize(this.workers) > PER_PAGE) {
                this.drawString(this.fontRenderer, "§8  … 还有 " + (safeSize(this.workers) - PER_PAGE) + " 名工人",
                        w - 150, LIST_TOP + nW * ROW_H, 0x888888);
            }
            // 可雇佣区：行坐标一律走 hireHeaderY()/hireRowY()，与 initGui 的按钮共用同一套计算
            this.drawString(this.fontRenderer, "§e可雇佣市民 §7（附近 48 格内、无业的市民）",
                    w - 150, hireHeaderY(), 0xFFFFFF);
            int nH = hireRows();
            for (int i = 0; i < nH; i++) {
                this.drawString(this.fontRenderer, "§a  + " + nameOf(this.hireable.get(i)), w - 150, hireRowY(i), 0xCCFFCC);
            }
            if (safeSize(this.hireable) == 0) {
                this.drawString(this.fontRenderer, "§8  （附近没有可雇佣的市民，先用 /sim spawn 生成一些）",
                        w - 150, hireRowY(0), 0x888888);
            } else if (nH < safeSize(this.hireable)) {
                this.drawString(this.fontRenderer, "§8  … 还有 " + (safeSize(this.hireable) - nH) + " 名可雇佣",
                        w - 150, hireRowY(nH), 0x888888);
            }
        } else {
            this.drawCenteredString(this.fontRenderer,
                    "§7这是装饰/其他建筑：不入住市民，也不招募工人。", w, 70, 0xAAAAAA);
        }

        super.drawScreen(mouseX, mouseY, partialTick);
        this.drawCenteredString(this.fontRenderer,
                "§8右键控制箱可重新打开本界面", w, this.height - 16, 0x888888);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) {
            this.mc.displayGuiScreen(null);
            return;
        }
        if (button.id == 300) {
            // 转动朝向：服务端遍历建筑包围盒旋转朝向型方块（原版 Rotate_Stairs 等价）
            SimNetwork.sendToServer(new C2SRotateFacing(this.boxX, this.boxY, this.boxZ));
            return;
        }
        if (button.id == 301) {
            // 拆除建筑：服务端清结构方块 + 驱逐居民/解雇工人/注销（原版 PacketDemolishBuilding）
            SimNetwork.sendToServer(new C2SDemolishBuilding(this.boxX, this.boxY, this.boxZ));
            this.mc.displayGuiScreen(null);
            return;
        }
        if (button.id == 302) {
            SimNetwork.sendToServer(new C2SOpenTerrainGui(this.boxX, this.boxY, this.boxZ));
            this.mc.displayGuiScreen(null);
            return;
        }
        if (button.id >= 200 && button.id < 300) {
            int i = button.id - 200;
            if (i < safeSize(this.workers)) {
                SimNetwork.sendToServer(new C2SFireWorker(this.boxX, this.boxY, this.boxZ, uuidOf(this.workers.get(i))));
            }
            return;
        }
        if (button.id >= 100 && button.id < 200) {
            int i = button.id - 100;
            if (i < safeSize(this.hireable)) {
                SimNetwork.sendToServer(new C2SHireWorker(this.boxX, this.boxY, this.boxZ, uuidOf(this.hireable.get(i)), this.workType));
            }
            return;
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    // ------------------------------------------------- 行坐标（initGui 与 drawScreen 共用）
    // 以前两处各算一套，算错了按钮就与文本错位、甚至被顶出屏幕点不到。

    /** 实际显示的工人行数（不超过 PER_PAGE 与列表长度）。 */
    private int workerRows() {
        return Math.min(safeSize(this.workers), PER_PAGE);
    }

    /** 第 i 行工人的 y。 */
    private int workerRowY(int i) {
        return LIST_TOP + i * ROW_H;
    }

    /** "可雇佣市民"标题所在 y（紧接工人区，含可能的"…还有 N 名工人"行）。 */
    private int hireHeaderY() {
        int y = LIST_TOP + workerRows() * ROW_H;
        if (safeSize(this.workers) > PER_PAGE) {
            y += 16;
        }
        return y + 8;
    }

    /** 第 i 行可雇佣条目的 y（+18 给标题与列表之间留一行间距）。 */
    private int hireRowY(int i) {
        return hireHeaderY() + 18 + i * ROW_H;
    }

    /**
     * 实际显示的可雇佣行数。
     *
     * <p>受屏幕高度约束：GUI 逻辑高度可能只有 ~266（guiScale=2），若照 PER_PAGE=8 无条件铺
     * 8 行，"雇佣"按钮会落到屏幕外——点不到就成了"无法招募员工"。这里按可用高度截断，
     * 截掉的条目会在列表下方以"…还有 N 名可雇佣"提示。</p>
     */
    private int hireRows() {
        int cap = Math.min(safeSize(this.hireable), PER_PAGE);
        int bottom = this.height - 34;               // 给底部"关闭"按钮留净空
        int avail = (bottom - (hireHeaderY() + 18)) / ROW_H;
        return Math.max(0, Math.min(cap, avail));
    }

    // ---------------------------------------------------------------- 小工具

    private String typeName() {
        return switch (this.type) {
            case "residential" -> I18n.getString("container.sim.sim_gui_BC_Residential");
            case "work" -> I18n.getString("container.sim.gui_Folk_Job");
            default -> I18n.getString("container.sim.sim_gui_BC_Other");
        };
    }

    private static int safeSize(List<String> l) {
        return l == null ? 0 : l.size();
    }

    /** "uuid|姓名" → 姓名。 */
    private static String nameOf(String entry) {
        if (entry == null) {
            return "无名市民";
        }
        int idx = entry.indexOf('|');
        return idx >= 0 ? entry.substring(idx + 1) : entry;
    }

    /** "uuid|姓名" → uuid。 */
    private static String uuidOf(String entry) {
        if (entry == null) {
            return "";
        }
        int idx = entry.indexOf('|');
        return idx >= 0 ? entry.substring(0, idx) : entry;
    }
}
