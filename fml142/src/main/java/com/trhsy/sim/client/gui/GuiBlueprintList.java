package com.trhsy.sim.client.gui;

import com.trhsy.sim.building.Blueprint;
import com.trhsy.sim.building.BlueprintRegistry;
import com.trhsy.sim.building.BuildJob;
import com.trhsy.sim.building.BuildingPlacer;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.packets.C2SBuildBlueprint;
import net.minecraft.aut;
import net.minecraft.awe;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 建筑盒界面（客户端）—— 按原版 sim {@code GuiBlockConstructorBlock} 的页面骨架重写。
 *
 * <h3>原版实测结构（{@code /tmp/simdec/.../gui/block/GuiBlockConstructorBlock.java}，994 行）</h3>
 * <pre>
 *   page 0  主页      Done(2,12,50,20) / Choose building(g/2-60,150) / Hire(g/2-180,150)
 *                    Fire worker(g/2+60,150) / Show Employees(g/2+60,170) / Terraform(g/2-60,170)
 *   page 1  分类      住宅/商业/工业/其它 四个 100 宽按钮在 y=150，特殊/装饰 两个在 y=180
 *   page 4..10 列表   每栋建筑占 4 行 120×20：名字(可点) / 长宽高 / 费用 / 作者
 *                    起点 (10,60)，每格 120 宽，放不下 x 归 10、y += 71
 *                    左右翻页按钮 501(5,h-20) / 500(w-80,h-20)，底部中间是搜索框
 *   page 11 预览      Go Back / Preview / requirements -&gt;
 *   page 12 需求      Go Back / Build it
 *   page 2  雇人      失业市民名字按 110×20 铺成网格，底部 Cancel / OK
 * </pre>
 *
 * <h3>本实现的对齐点</h3>
 * <ul>
 *   <li><b>主页</b>：关闭 / 选择建筑 / 当前建筑师 / 更换建筑师 —— 原版"先雇人再选建筑"的入口顺序；</li>
 *   <li><b>分类页</b>：6 个分类按钮按原版 4+2 两行排布，不再是"上一类 / 下一类"左右翻；</li>
 *   <li><b>列表页</b>：每栋建筑 4 行信息（名字 / 长×宽×高 / Sim 费用 / 作者），
 *       120 宽卡片 + 原版同样的 x 换行、y+71 递进、左右翻页按钮位置；</li>
 *   <li><b>材料需求页</b>：左侧材料清单，右侧建筑师 / 费用 / 占地 / 锚点，底部"建造"。</li>
 * </ul>
 *
 * <p><b>与原版的两处有意差异</b>：①原版把"雇佣建筑师"存进建筑箱 TileEntity（关掉界面再开还在），
 * 本模组建筑盒没有对应字段，建筑师选择随建造包一次性提交，关掉界面即重置；
 * ②原版有 3D 预览页与整地（Terraform），本实现暂未做预览渲染，材料页合并了原版
 * 预览页的信息（尺寸 / 费用 / 坐标）。</p>
 *
 * <p>1.6.4 GUI 体系：继承 {@link awe}，按钮 {@link aut}，文本 {@code a()} 居中 / {@code b()} 左对齐。</p>
 */
public class GuiBlueprintList extends awe {

    // ---------------------------------------------------------------- 页面

    private static final int PAGE_HOME = 0;
    private static final int PAGE_CATEGORY = 1;
    private static final int PAGE_LIST = 2;
    private static final int PAGE_REQUIRE = 3;
    private static final int PAGE_HIRE = 4;

    // ---------------------------------------------------------------- 布局（与原版同源）

    /** 列表卡片：宽 120、行距 71、起点 (10, 60)。 */
    private static final int CARD_W = 120;
    private static final int CARD_H = 71;
    private static final int LIST_X0 = 10;
    private static final int LIST_Y0 = 60;
    /** 卡片内四行文字的纵向偏移（名字 / 尺寸 / 费用 / 作者）。 */
    private static final int CARD_LINE_DY = 18;
    /** 翻页按钮宽高（原版 75×20）。 */
    private static final int PAGE_BTN_W = 75;

    /** 材料清单每页行数 / 行高 / 起始 y。 */
    private static final int MAT_PER_PAGE = 6;
    private static final int MAT_ROW_H = 12;
    private static final int MAT_TOP = 96;

    // ---------------------------------------------------------------- 状态

    private final int boxX;
    private final int boxY;
    private final int boxZ;

    /** 建筑师候选，条目格式 {@code uuid|姓名|熟练度}，服务端随开界面下发。 */
    private final List<String> builders;

    private int page = PAGE_HOME;

    private int catIndex = 0;
    /** 列表翻页偏移（原版 buildingOffset）。 */
    private int listOffset = 0;

    private List<Blueprint> currentList = new ArrayList<Blueprint>();
    private Blueprint selected;
    private int builderIndex = -1;
    private int matPage = 0;
    /** 当前蓝图需要的材料，进材料页时算一次缓存。 */
    private List<BuildingPlacer.Need> needs = new ArrayList<BuildingPlacer.Need>();

    public GuiBlueprintList(int boxX, int boxY, int boxZ) {
        this(boxX, boxY, boxZ, new ArrayList<String>());
    }

    public GuiBlueprintList(int boxX, int boxY, int boxZ, List<String> builders) {
        this.boxX = boxX;
        this.boxY = boxY;
        this.boxZ = boxZ;
        this.builders = builders == null ? new ArrayList<String>() : builders;
        // 默认选中熟练度最高者（服务端已按熟练度降序下发）
        this.builderIndex = this.builders.isEmpty() ? -1 : 0;
    }

    // ---------------------------------------------------------------- initGui

    @Override
    @SuppressWarnings("unchecked")
    public void A_() {
        this.i.clear();
        switch (this.page) {
            case PAGE_CATEGORY:
                initCategory();
                break;
            case PAGE_LIST:
                initList();
                break;
            case PAGE_REQUIRE:
                initRequire();
                break;
            case PAGE_HIRE:
                initHire();
                break;
            default:
                initHome();
                break;
        }
    }

    /** 页面切换后重建控件（1.6.4 的等价于 Minecraft.currentScreen.initGui 路径）。 */
    @SuppressWarnings("unchecked")
    private void switchTo(int newPage) {
        this.page = newPage;
        this.A_();
    }

    // ---------------------------------------------------------------- 页面 0：主页

    @SuppressWarnings("unchecked")
    private void initHome() {
        int cx = this.g / 2;
        this.i.add(new aut(0, 2, 12, 50, 20, "关闭"));
        // 原版 Choose building 在 (g/2-60,150) 120 宽
        this.i.add(new aut(100, cx - 60, 150, 120, 20, "§a选择建筑"));
        // 雇佣 / 更换建筑师（原版 Hire 在 (g/2-180,150)）
        this.i.add(new aut(101, cx - 180, 150, 120, 20,
                this.builders.isEmpty() ? "§8无可用市民" : "雇佣建筑师"));
        // 解除指派
        this.i.add(new aut(102, cx + 60, 150, 120, 20, "取消指派"));
        // 返回建筑盒信息（原版 Show Employees 位置）
        this.i.add(new aut(103, cx + 60, 170, 120, 20, "查看市民名录"));
    }

    // ---------------------------------------------------------------- 页面 1：分类

    @SuppressWarnings("unchecked")
    private void initCategory() {
        int cx = this.g / 2;
        List<String> keys = BlueprintRegistry.categoryKeys();
        // 原版：四类在 y=150（各 100 宽，中心对齐），另两类在 y=180
        int[][] slots = {
                {cx - 200, 150}, {cx - 100, 150}, {cx, 150}, {cx + 100, 150},
                {cx - 150, 180}, {cx - 50, 180}
        };
        Map<String, List<Blueprint>> grouped = BlueprintRegistry.grouped();
        for (int i = 0; i < keys.size() && i < slots.length; i++) {
            List<Blueprint> list = grouped.get(keys.get(i));
            String label = (list != null && !list.isEmpty()) ? list.get(0).categoryName : keys.get(i);
            int count = list == null ? 0 : list.size();
            this.i.add(new aut(200 + i, slots[i][0], slots[i][1], 100, 20,
                    label + " §8" + count));
        }
        this.i.add(new aut(1, 52, 12, 50, 20, "返回"));
    }

    // ---------------------------------------------------------------- 页面 2：列表

    /** 一行能放几个卡片（与原版同样按 120 宽切分）。 */
    private int cols() {
        return Math.max(1, (this.g - LIST_X0) / CARD_W);
    }

    /** 一列能放几行卡片（底部留 30 给翻页按钮）。 */
    private int rows() {
        return Math.max(1, (this.h - LIST_Y0 - 30) / CARD_H);
    }

    private int perPage() {
        return cols() * rows();
    }

    @SuppressWarnings("unchecked")
    private void initList() {
        List<String> keys = BlueprintRegistry.categoryKeys();
        if (keys.isEmpty()) {
            currentList = new ArrayList<Blueprint>();
        } else {
            if (catIndex < 0 || catIndex >= keys.size()) {
                catIndex = 0;
            }
            currentList = BlueprintRegistry.grouped().getOrDefault(keys.get(catIndex),
                    new ArrayList<Blueprint>());
        }

        int per = perPage();
        int total = currentList.size();
        if (listOffset < 0) {
            listOffset = 0;
        }
        if (listOffset >= total && total > 0) {
            // 退回最后一页
            listOffset = ((total - 1) / per) * per;
        }
        if (listOffset > 0 && listOffset >= total) {
            listOffset = 0;
        }

        this.i.add(new aut(1, 52, 12, 50, 20, "返回"));

        // 卡片：名字按钮 + 下面 3 行文字（尺寸 / 费用 / 作者），与原版 4 行信息一致
        int cols = cols();
        for (int k = 0; k < per; k++) {
            int idx = listOffset + k;
            if (idx >= total) {
                break;
            }
            Blueprint bp = currentList.get(idx);
            int col = k % cols;
            int row = k / cols;
            int x = LIST_X0 + col * CARD_W;
            int y = LIST_Y0 + row * CARD_H;
            this.i.add(new aut(300 + k, x, y, CARD_W, 20, bp.name));
        }

        // 左翻页（原版 501 在 (5, h-20)）
        if (listOffset > 0) {
            this.i.add(new aut(500, 5, this.h - 20, PAGE_BTN_W, 20, "< 翻页"));
        }
        // 右翻页（原版 500 在 (w-80, h-20)）
        if (listOffset + per < total) {
            this.i.add(new aut(501, this.g - 80, this.h - 20, PAGE_BTN_W, 20, "翻页 >"));
        }
        // 分类切换回到分类页
        this.i.add(new aut(2, 52 + 55, 12, 50, 20, "换类别"));
    }

    // ---------------------------------------------------------------- 页面 3：材料需求

    @SuppressWarnings("unchecked")
    private void initRequire() {
        int bottom = this.h - 25;
        // 材料清单翻页（原版把搜索框放在 h-30，这里放材料分页）
        int pages = Math.max(1, (needs.size() + MAT_PER_PAGE - 1) / MAT_PER_PAGE);
        if (pages > 1) {
            this.i.add(new aut(400, this.g / 2 - 50, bottom, 40, 20, "‹"));
            this.i.add(new aut(401, this.g / 2 - 10, bottom, 40, 20, "›"));
        }
        // 原版 page 12：Go Back(g/2-150) / Build it(g/2+50)
        this.i.add(new aut(1, this.g / 2 - 150, bottom, 100, 20, "返回"));
        this.i.add(new aut(300, this.g / 2 + 50, bottom, 100, 20, "§a建造"));
        // 换建筑师（不回到主页，直接在本页循环）
        if (!this.builders.isEmpty()) {
            this.i.add(new aut(301, this.g / 2 + 50, 12, 100, 20, "换建筑师"));
        }
    }

    // ---------------------------------------------------------------- 页面 4：雇佣市民

    @SuppressWarnings("unchecked")
    private void initHire() {
        // 原版 page 2：失业市民名字 110×20 网格，起点 (10,80)
        int x = 10;
        int y = 80;
        for (int i = 0; i < this.builders.size(); i++) {
            String name = nameOf(this.builders.get(i));
            String label = (i == this.builderIndex ? "§e▶ " : "") + name;
            this.i.add(new aut(500 + i, x, y, 110, 20, label));
            x += 110;
            if (x + 110 > this.g) {
                x = 10;
                y += 20;
            }
            if (y + 20 > this.h - 50) {
                break;
            }
        }
        this.i.add(new aut(599, this.g / 2 - 150, this.h - 25, 130, 20, "取消指派"));
        this.i.add(new aut(1, this.g / 2 + 20, this.h - 25, 130, 20, "确定"));
    }

    // ---------------------------------------------------------------- drawScreen

    @Override
    public void a(int mouseX, int mouseY, float partialTick) {
        this.e();
        switch (this.page) {
            case PAGE_CATEGORY:
                drawCategory();
                break;
            case PAGE_LIST:
                drawList();
                break;
            case PAGE_REQUIRE:
                drawRequire();
                break;
            case PAGE_HIRE:
                drawHire();
                break;
            default:
                drawHome();
                break;
        }
        super.a(mouseX, mouseY, partialTick);
    }

    private void drawHeader(String title, String sub) {
        this.a(this.o, "§6模拟城市 §f— " + title, this.g / 2, 14, 0xFFFFFF);
        if (sub != null) {
            this.a(this.o, sub, this.g / 2, 30, 0xAAAAAA);
        }
    }

    private void drawHome() {
        drawHeader("建筑盒", String.format("§7位置 §f%d, %d, %d",
                this.boxX, this.boxY, this.boxZ));

        // 当前建筑师（原版这一块显示的是已雇佣的 worker）
        this.a(this.o, "§e当前建筑师", this.g / 2, 62, 0xFFFFFF);
        this.a(this.o, builderLine(), this.g / 2, 76, 0xCCCCCC);

        if (this.builders.isEmpty()) {
            this.a(this.o, "§8没有可指派的成年市民（市民成年后会自动出现在名录里）",
                    this.g / 2, 92, 0x888888);
        } else {
            this.a(this.o, String.format("§8可指派市民 %d 人，熟练度越高每次放置的方块越多",
                    this.builders.size()), this.g / 2, 92, 0x888888);
        }

        this.a(this.o, "§7建筑盒会从方圆 4 格内的箱子取建材；料不够自动暂停并提示缺什么",
                this.g / 2, this.h - 34, 0x888888);
    }

    private void drawCategory() {
        drawHeader("选择建筑", "§7先选建筑种类");
        this.a(this.o, "§8建筑分类（括号内为该类蓝图数量）", this.g / 2, this.h - 34, 0x888888);
    }

    private void drawList() {
        List<String> keys = BlueprintRegistry.categoryKeys();
        String catName = "未分类";
        if (!keys.isEmpty() && catIndex < keys.size()) {
            List<Blueprint> l = BlueprintRegistry.grouped().get(keys.get(catIndex));
            if (l != null && !l.isEmpty()) {
                catName = l.get(0).categoryName;
            }
        }
        int per = perPage();
        int total = currentList.size();
        int from = total == 0 ? 0 : listOffset + 1;
        int to = Math.min(listOffset + per, total);
        drawHeader(catName, String.format("§7%s §8· %d–%d / %d 栋",
                catName, from, to, total));

        int cols = cols();
        for (int k = 0; k < per; k++) {
            int idx = listOffset + k;
            if (idx >= total) {
                break;
            }
            Blueprint bp = currentList.get(idx);
            int col = k % cols;
            int row = k / cols;
            int x = LIST_X0 + col * CARD_W;
            int y = LIST_Y0 + row * CARD_H;

            // 名字下面三行（原版：尺寸 / 费用 / 作者）
            int ly = y + CARD_LINE_DY;
            this.b(this.o, String.format("§7%d × %d × %d", bp.length, bp.width, bp.height),
                    x + 3, ly, 0xAAAAAA);
            this.b(this.o, String.format("§e¥ %.2f", BuildingPlacer.costOf(bp)),
                    x + 3, ly + 11, 0xFFDD55);
            String author = bp.author == null || bp.author.isEmpty() ? "佚名" : bp.author;
            if (author.length() > 13) {
                author = author.substring(0, 13) + "…";
            }
            this.b(this.o, "§8" + author, x + 3, ly + 22, 0x777777);
        }

        if (total == 0) {
            this.a(this.o, "§c该分类暂无蓝图", this.g / 2, 110, 0xFF5555);
        }
        this.a(this.o, "§8点建筑名查看材料与费用", this.g / 2, this.h - 34, 0x888888);
    }

    private void drawRequire() {
        if (this.selected == null) {
            this.f.a((awe) null);
            return;
        }
        Blueprint bp = this.selected;
        drawHeader("建造确认", String.format("§f%s §7· %d × %d × %d",
                bp.name, bp.length, bp.width, bp.height));

        // 左：材料清单（原版 requirements 页）
        int lx = this.g / 2 - 150;
        this.b(this.o, "§e所需材料 §7（取自 4 格内的箱子）", lx, 52, 0xFFFFFF);
        if (needs.isEmpty()) {
            this.b(this.o, "§8  （本蓝图无需供料，仅扣费用）", lx + 4, MAT_TOP - 6, 0x888888);
        } else {
            int start = matPage * MAT_PER_PAGE;
            for (int i = 0; i < MAT_PER_PAGE; i++) {
                int idx = start + i;
                if (idx >= needs.size()) {
                    break;
                }
                BuildingPlacer.Need n = needs.get(idx);
                String line = "§7- §f" + n.name + " §7× §f" + n.count
                        + (BuildingPlacer.allowsAnyVariantPublic(n.itemId) ? " §8(任意)" : "");
                this.b(this.o, line, lx + 4, MAT_TOP + i * MAT_ROW_H, 0xCCCCCC);
            }
            int pages = Math.max(1, (needs.size() + MAT_PER_PAGE - 1) / MAT_PER_PAGE);
            this.b(this.o, String.format("§8  材料页 %d/%d（共 %d 种）",
                    matPage + 1, pages, needs.size()), lx + 4,
                    MAT_TOP + MAT_PER_PAGE * MAT_ROW_H + 2, 0x888888);
        }

        // 右：建筑师 / 费用 / 占地 / 锚点
        int rx = this.g / 2 + 20;
        this.b(this.o, "§e建筑师", rx, 52, 0xFFFFFF);
        this.b(this.o, builderLine(), rx, 64, 0xCCCCCC);
        this.b(this.o, "§e费用", rx, 84, 0xFFFFFF);
        this.b(this.o, String.format("§f¥ %.2f §7（落成时扣款）",
                BuildingPlacer.costOf(bp)), rx, 96, 0xCCCCCC);
        this.b(this.o, "§e占地", rx, 112, 0xFFFFFF);
        this.b(this.o, String.format("§7%d × %d × %d §7格", bp.length, bp.width, bp.height),
                rx, 124, 0xCCCCCC);
        this.b(this.o, "§7锚点 §f" + this.boxX + ", " + this.boxY + ", " + this.boxZ,
                rx, 136, 0xCCCCCC);
    }

    private void drawHire() {
        drawHeader("指派建筑师", "§7选择一名市民负责这栋建筑");
        if (this.builders.isEmpty()) {
            this.a(this.o, "§c暂无可用市民", this.g / 2, 110, 0xFF5555);
        }
        this.a(this.o, "§8熟练度越高，每次放置的方块越多（Lv 越高单 tick 越快）",
                this.g / 2, this.h - 40, 0x888888);
    }

    // ---------------------------------------------------------------- 点击

    @Override
    protected void a(aut button) {
        int id = button.g;
        switch (this.page) {
            case PAGE_HOME:
                handleHome(id);
                break;
            case PAGE_CATEGORY:
                handleCategory(id);
                break;
            case PAGE_LIST:
                handleList(id);
                break;
            case PAGE_REQUIRE:
                handleRequire(id);
                break;
            case PAGE_HIRE:
                handleHire(id);
                break;
            default:
                break;
        }
    }

    private void handleHome(int id) {
        switch (id) {
            case 0:
                this.f.a((awe) null);
                break;
            case 100:
                switchTo(PAGE_CATEGORY);
                break;
            case 101:
            case 103:
                // 雇佣建筑师 / 查看市民名录 —— 同一页（网格列出全部候选，点名字即指派）
                switchTo(PAGE_HIRE);
                break;
            case 102:
                this.builderIndex = -1;
                this.A_();
                break;
            default:
                break;
        }
    }

    private void handleCategory(int id) {
        if (id == 1) {
            switchTo(PAGE_HOME);
            return;
        }
        int idx = id - 200;
        if (idx >= 0) {
            this.catIndex = idx;
            this.listOffset = 0;
            switchTo(PAGE_LIST);
        }
    }

    private void handleList(int id) {
        if (id == 1) {
            switchTo(PAGE_CATEGORY);
            return;
        }
        if (id == 2) {
            switchTo(PAGE_CATEGORY);
            return;
        }
        if (id == 500) {
            listOffset -= perPage();
            if (listOffset < 0) {
                listOffset = 0;
            }
            this.A_();
            return;
        }
        if (id == 501) {
            if (listOffset + perPage() < currentList.size()) {
                listOffset += perPage();
            }
            this.A_();
            return;
        }
        if (id >= 300) {
            int idx = listOffset + (id - 300);
            if (idx >= 0 && idx < currentList.size()) {
                openRequire(currentList.get(idx));
            }
        }
    }

    private void handleRequire(int id) {
        if (id == 1) {
            switchTo(PAGE_LIST);
            return;
        }
        if (id == 400) {
            if (matPage > 0) {
                matPage--;
                this.A_();
            }
            return;
        }
        if (id == 401) {
            int pages = Math.max(1, (needs.size() + MAT_PER_PAGE - 1) / MAT_PER_PAGE);
            if (matPage < pages - 1) {
                matPage++;
                this.A_();
            }
            return;
        }
        if (id == 301) {
            cycleBuilder();
            return;
        }
        if (id == 300 && this.selected != null) {
            int global = BlueprintRegistry.all().indexOf(this.selected);
            if (global >= 0) {
                String builderUuid = "";
                if (builderIndex >= 0 && builderIndex < builders.size()) {
                    String entry = builders.get(builderIndex);
                    int cut = entry.indexOf('|');
                    builderUuid = cut >= 0 ? entry.substring(0, cut) : entry;
                }
                SimNetwork.sendToServer(new C2SBuildBlueprint(
                        this.boxX, this.boxY, this.boxZ, global, builderUuid));
                this.f.a((awe) null);
            }
        }
    }

    private void handleHire(int id) {
        if (id == 1) {
            switchTo(PAGE_HOME);
            return;
        }
        if (id == 599) {
            this.builderIndex = -1;
            switchTo(PAGE_HOME);
            return;
        }
        int idx = id - 500;
        if (idx >= 0 && idx < this.builders.size()) {
            this.builderIndex = idx;
            switchTo(PAGE_HOME);
        }
    }

    /** 材料页"换建筑师"：在候选 + 不指派之间循环。 */
    private void cycleBuilder() {
        if (this.builders.isEmpty()) {
            return;
        }
        int n = this.builders.size();
        if (builderIndex < 0) {
            builderIndex = 0;
        } else {
            builderIndex++;
            if (builderIndex >= n) {
                builderIndex = -1;
            }
        }
        this.A_();
    }

    /** 进入材料需求页：选中蓝图并预算材料清单（只算一次）。 */
    private void openRequire(Blueprint bp) {
        this.selected = bp;
        this.matPage = 0;
        this.needs = BuildingPlacer.remainingNeeds(bp, 0);
        switchTo(PAGE_REQUIRE);
    }

    // ---------------------------------------------------------------- 小工具

    private static String nameOf(String entry) {
        String[] parts = entry.split("\\|");
        return parts.length > 1 ? parts[1] : "无名市民";
    }

    private String builderLine() {
        if (this.builders.isEmpty()) {
            return "§8无可用市民（按默认速度自建）";
        }
        if (builderIndex < 0 || builderIndex >= builders.size()) {
            return "§7不指派（默认速度自建）";
        }
        String entry = builders.get(builderIndex);
        String[] parts = entry.split("\\|");
        float skill = 0.0F;
        if (parts.length > 2) {
            try {
                skill = Float.parseFloat(parts[2]);
            } catch (NumberFormatException ignored) {
                skill = 0.0F;
            }
        }
        int lv = BuildJob.levelOf(skill);
        return "§f" + nameOf(entry) + " §7· " + BuildJob.levelTitle(lv)
                + " §7Lv." + (lv + 1) + " §8(" + (int) skill + ")";
    }

    /** 建造时不暂停游戏（配合世界 tick 更自然）。 */
    @Override
    public boolean f() {
        return false;
    }
}
