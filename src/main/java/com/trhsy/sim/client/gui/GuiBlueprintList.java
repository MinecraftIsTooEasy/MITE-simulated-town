package com.trhsy.sim.client.gui;

import net.minecraft.I18n;
import com.trhsy.sim.building.Blueprint;
import com.trhsy.sim.building.BlueprintRegistry;
import com.trhsy.sim.building.BuildJob;
import com.trhsy.sim.building.BuildingPlacer;
import com.trhsy.sim.client.SimBlueprintPreview;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.packets.C2SBuildBlueprint;
import com.trhsy.sim.network.packets.C2SSetConstructorArchitect;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;
import net.minecraft.GuiTextField;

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
 * <p><b>与原版的差异</b>：①原版把"雇佣建筑师"记在控制箱上；本模组建筑盒没有对应 TileEntity，
 * N3 补齐改为服务端 {@code city.dat} 的 {@code constructorArchitects} 段（按控制箱坐标存建筑师 uuid），
 * 通过 {@code S2COpenBlueprintGui} 下发、{@code C2SSetConstructorArchitect} 回写，关界面 / 重进游戏均保留；
 * 客户端静态缓存仅作 dev 界面与老包回退；②原版预览页（点击 Preview 关 GUI 在世界里画红色占地框）
 * 已按 {@link com.trhsy.sim.client.SimBlueprintPreview} + {@code EntityRendererMixin} 补齐；
 * 原版整地入口在本实现中由控制箱「地形规划」按钮替代。</p>
 *
 * <p>1.6.4 GUI 体系：继承 {@link GuiScreen}，按钮 {@link GuiButton}，文本用 {@code drawCenteredString}/{@code drawString}。</p>
 */
public class GuiBlueprintList extends GuiScreen {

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
    /** dev 免耗建造：由 /sim build 打开的界面为 true，提交后服务端走 buildDev。 */
    private final boolean dev;

    /**
     * N3：建筑师选择的客户端会话缓存。key=控制箱坐标，value=建筑师 uuid（不是 index，
     * 因为候选列表按熟练度降序、会随游戏进程变化）。原版存 TileEntity 可跨会话，本缓存只在本次游戏内有效。
     */
    private static final java.util.Map<String, String> BUILDER_CACHE = new java.util.HashMap<>();

    private static String builderCacheKey(int x, int y, int z) {
        return x + "," + y + "," + z;
    }

    /** 建筑师候选，条目格式 {@code uuid|姓名|熟练度}，服务端随开界面下发。 */
    private final List<String> builders;
    /** 服务端存档里该建筑盒上次指派的建筑师 UUID（N3）。 */
    private final String savedBuilderUuid;

    private int page = PAGE_HOME;

    private int catIndex = 0;
    /** 列表翻页偏移（原版 buildingOffset）。 */
    private int listOffset = 0;

    private List<Blueprint> currentList = new ArrayList<Blueprint>();
    private Blueprint selected;
    private int builderIndex = -1;
    private int matPage = 0;
    /** 指派建筑师页的页码（超出一屏时翻页，避免后面的市民选不到）。 */
    private int hirePage = 0;
    /** 当前蓝图需要的材料，进材料页时算一次缓存。 */
    private List<BuildingPlacer.Need> needs = new ArrayList<BuildingPlacer.Need>();

    // ---------------------------------------------------------------- 名称搜索（对齐原版列表页底部搜索框）
    /** 列表页搜索框。只在 PAGE_LIST 存在，每次重建 initList 时按 searchText/searchFocused 复位。 */
    private GuiTextField searchField;
    /** 搜索关键字（跨 initGui 重建保留）。 */
    private String searchText = "";
    /** 搜索框是否聚焦（跨 initGui 重建保留）。 */
    private boolean searchFocused = false;

    public GuiBlueprintList(int boxX, int boxY, int boxZ) {
        this(boxX, boxY, boxZ, new ArrayList<String>(), false);
    }

    public GuiBlueprintList(int boxX, int boxY, int boxZ, List<String> builders) {
        this(boxX, boxY, boxZ, builders, false);
    }

    public GuiBlueprintList(int boxX, int boxY, int boxZ, List<String> builders, boolean dev) {
        this(boxX, boxY, boxZ, builders, dev, null);
    }

    public GuiBlueprintList(int boxX, int boxY, int boxZ, List<String> builders,
                            boolean dev, String savedBuilderUuid) {
        this.boxX = boxX;
        this.boxY = boxY;
        this.boxZ = boxZ;
        this.builders = builders == null ? new ArrayList<String>() : builders;
        this.dev = dev;
        this.savedBuilderUuid = savedBuilderUuid;
        // N3：先恢复上次为这个控制箱选的建筑师（按 uuid 匹配）；没缓存才默认选熟练度最高者
        this.builderIndex = restoreBuilderIndex();
        // U1：原版再次右键同一个建筑盒时恢复预览前选中的蓝图并清掉占地框
        // （GuiBlockConstructorBlock.java:76-87）。
        restorePreview();
    }

    /** 若本建筑盒有待恢复的预览选择，则恢复蓝图/建筑师并停在材料页，随后清预览状态。 */
    private void restorePreview() {
        if (!SimBlueprintPreview.matches(this.boxX, this.boxY, this.boxZ)) {
            return;
        }
        int idx = SimBlueprintPreview.savedBlueprintIndex;
        List<Blueprint> all = BlueprintRegistry.all();
        if (idx >= 0 && idx < all.size()) {
            this.selected = all.get(idx);
            this.matPage = 0;
            this.needs = BuildingPlacer.remainingNeeds(this.selected, 0);
            this.page = PAGE_REQUIRE;
            if (SimBlueprintPreview.savedBuilderUuid != null
                    && !SimBlueprintPreview.savedBuilderUuid.isEmpty()) {
                for (int i = 0; i < this.builders.size(); i++) {
                    String entry = this.builders.get(i);
                    int cut = entry.indexOf('|');
                    String uuid = cut >= 0 ? entry.substring(0, cut) : entry;
                    if (SimBlueprintPreview.savedBuilderUuid.equals(uuid)) {
                        this.builderIndex = i;
                        break;
                    }
                }
            }
        }
        SimBlueprintPreview.clear();
    }

    /** N3：按缓存的 uuid 在当前候选里找回 index（-1=不指派）。 */
    private int restoreBuilderIndex() {
        if (this.builders.isEmpty()) {
            return -1;
        }
        // 优先用服务端 city.dat 持久化的建筑师；dev / 老客户端包回退到会话缓存
        String cached = this.savedBuilderUuid != null
                ? this.savedBuilderUuid
                : BUILDER_CACHE.get(builderCacheKey(this.boxX, this.boxY, this.boxZ));
        if (cached != null) {
            for (int i = 0; i < this.builders.size(); i++) {
                String entry = this.builders.get(i);
                int cut = entry.indexOf('|');
                String uuid = cut >= 0 ? entry.substring(0, cut) : entry;
                if (cached.equals(uuid)) {
                    return i;
                }
            }
            if ("".equals(cached)) {
                return -1; // 上次选的是"不指派"
            }
        }
        return 0; // 服务端已按熟练度降序下发
    }

    /** N3：把当前选择写回缓存（uuid 或空串=不指派）。 */
    private void saveBuilderIndex() {
        String uuid = "";
        if (this.builderIndex >= 0 && this.builderIndex < this.builders.size()) {
            String entry = this.builders.get(this.builderIndex);
            int cut = entry.indexOf('|');
            uuid = cut >= 0 ? entry.substring(0, cut) : entry;
        }
        BUILDER_CACHE.put(builderCacheKey(this.boxX, this.boxY, this.boxZ), uuid);
        // N3：同步给服务端落盘 city.dat（原版 PacketHireFolk 记在控制箱上），
        // dev 免耗建造界面不写正式存档的建筑师指派。
        if (!this.dev) {
            SimNetwork.sendToServer(new C2SSetConstructorArchitect(
                    this.boxX, this.boxY, this.boxZ, uuid));
        }
    }

    // ---------------------------------------------------------------- initGui

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        this.buttonList.clear();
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
        // 原版 GuiBlockConstructorBlock:394 每次进列表页都 func_146195_b(true)
        // （即 setFocused(true)）：搜索框默认聚焦，打开就能直接打字。
        if (newPage == PAGE_LIST) {
            this.searchFocused = true;
        }
        if (newPage == PAGE_HIRE) {
            this.hirePage = 0;
        }
        this.initGui();
    }

    // ---------------------------------------------------------------- 页面 0：主页

    @SuppressWarnings("unchecked")
    private void initHome() {
        int cx = this.width / 2;
        this.buttonList.add(new GuiButton(0, 2, 12, 50, 20, "关闭"));
        // 原版 Choose building 在 (g/2-60,150) 120 宽
        this.buttonList.add(new GuiButton(100, cx - 60, 150, 120, 20, "§a选择建筑"));
        // 雇佣 / 更换建筑师（原版 Hire 在 (g/2-180,150)）
        this.buttonList.add(new GuiButton(101, cx - 180, 150, 120, 20,
                this.builders.isEmpty() ? "§8无可用市民" : "雇佣建筑师"));
        // 解除指派
        this.buttonList.add(new GuiButton(102, cx + 60, 150, 120, 20, "取消指派"));
        // 返回建筑盒信息（原版 Show Employees 位置）
        this.buttonList.add(new GuiButton(103, cx + 60, 170, 120, 20, "查看市民名录"));
    }

    // ---------------------------------------------------------------- 页面 1：分类

    @SuppressWarnings("unchecked")
    private void initCategory() {
        int cx = this.width / 2;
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
            this.buttonList.add(new GuiButton(200 + i, slots[i][0], slots[i][1], 100, 20,
                    label + " §8" + count));
        }
        this.buttonList.add(new GuiButton(1, 52, 12, 50, 20, I18n.getString("container.sim.sim_gui_BC_Go_Back")));
    }

    // ---------------------------------------------------------------- 页面 2：列表

    /** 一行能放几个卡片（与原版同样按 120 宽切分）。 */
    private int cols() {
        return Math.max(1, (this.width - LIST_X0) / CARD_W);
    }

    /** 一列能放几行卡片（底部留 30 给翻页按钮）。 */
    private int rows() {
        return Math.max(1, (this.height - LIST_Y0 - 30) / CARD_H);
    }

    private int perPage() {
        return cols() * rows();
    }

    /**
     * 名称搜索：关键字非空时跨全部分类按名字/描述/作者包含匹配（大小写不敏感），
     * 为空时维持原版"按当前分类浏览"的语义。
     */
    private List<Blueprint> filteredBlueprints() {
        String q = this.searchText == null ? "" : this.searchText.trim();
        if (q.isEmpty()) {
            List<String> keys = BlueprintRegistry.categoryKeys();
            if (keys.isEmpty()) {
                return new ArrayList<Blueprint>();
            }
            if (catIndex < 0 || catIndex >= keys.size()) {
                catIndex = 0;
            }
            return BlueprintRegistry.grouped().getOrDefault(keys.get(catIndex),
                    new ArrayList<Blueprint>());
        }
        String lower = q.toLowerCase();
        List<Blueprint> hits = new ArrayList<Blueprint>();
        for (Blueprint bp : BlueprintRegistry.all()) {
            if (containsIgnoreCase(bp.name, lower)
                    || containsIgnoreCase(bp.desc, lower)
                    || containsIgnoreCase(bp.author, lower)) {
                hits.add(bp);
            }
        }
        return hits;
    }

    private static boolean containsIgnoreCase(String text, String lowerQuery) {
        return text != null && !text.isEmpty() && text.toLowerCase().contains(lowerQuery);
    }

    @SuppressWarnings("unchecked")
    private void initList() {
        currentList = filteredBlueprints();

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

        this.buttonList.add(new GuiButton(1, 52, 12, 50, 20, I18n.getString("container.sim.sim_gui_BC_Go_Back")));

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
            this.buttonList.add(new GuiButton(300 + k, x, y, CARD_W, 20, bp.name));
        }

        // 左翻页（原版 501 在 (5, h-20)）
        if (listOffset > 0) {
            this.buttonList.add(new GuiButton(500, 5, this.height - 20, PAGE_BTN_W, 20, "< 翻页"));
        }
        // 右翻页（原版 500 在 (w-80, h-20)）
        if (listOffset + per < total) {
            this.buttonList.add(new GuiButton(501, this.width - 80, this.height - 20, PAGE_BTN_W, 20, "翻页 >"));
        }
        // 分类切换回到分类页
        this.buttonList.add(new GuiButton(2, 52 + 55, 12, 50, 20, "换类别"));

        // 搜索框：原版在 (g/2-50, h-30, 100×20)，两侧是翻页按钮；这里略放宽到 160 便于中文输入。
        // 两侧翻页按钮各占 80，故宽度上限 = 屏宽 - 180，窄窗口下自动收窄，避免与翻页按钮重叠。
        int sw = Math.max(60, Math.min(160, this.width - 180));
        this.searchField = new GuiTextField(this.fontRenderer, this.width / 2 - sw / 2,
                this.height - 30, sw, 20);
        this.searchField.setMaxStringLength(24);
        this.searchField.setText(this.searchText);
        this.searchField.setFocused(this.searchFocused);
    }

    // ---------------------------------------------------------------- 页面 3：材料需求

    @SuppressWarnings("unchecked")
    private void initRequire() {
        int bottom = this.height - 25;
        // 材料清单翻页（原版把搜索框放在 h-30，这里放材料分页）
        int pages = Math.max(1, (needs.size() + MAT_PER_PAGE - 1) / MAT_PER_PAGE);
        if (pages > 1) {
            this.buttonList.add(new GuiButton(400, this.width / 2 - 50, bottom, 40, 20, "‹"));
            this.buttonList.add(new GuiButton(401, this.width / 2 - 10, bottom, 40, 20, "›"));
        }
        // 原版 page 11/12：Go Back(g/2-150) / Preview(g/2-50) / Build it(g/2+50)
        this.buttonList.add(new GuiButton(1, this.width / 2 - 150, bottom, 100, 20, I18n.getString("container.sim.sim_gui_BC_Go_Back")));
        this.buttonList.add(new GuiButton(302, this.width / 2 - 50, bottom, 100, 20, I18n.getString("container.sim.sim_gui_BC_Preview")));
        this.buttonList.add(new GuiButton(300, this.width / 2 + 50, bottom, 100, 20, "§a建造"));
        // 换建筑师（不回到主页，直接在本页循环）
        if (!this.builders.isEmpty()) {
            this.buttonList.add(new GuiButton(301, this.width / 2 + 50, 12, 100, 20, "换建筑师"));
        }
    }

    // ---------------------------------------------------------------- 页面 4：雇佣市民

    /** 指派页每屏列数 / 行数（110×20 网格，起点 (10,80)，底部留 50 净空）。 */
    private int hireCols() {
        return Math.max(1, (this.width - 10) / 110);
    }

    private int hireRowsPerPage() {
        return Math.max(1, (this.height - 130) / 20);
    }

    /** 每页最多显示的候选数（上限 90，保证按钮 id 500..589 不与翻页/取消指派冲突）。 */
    private int hirePerPage() {
        return Math.min(90, hireCols() * hireRowsPerPage());
    }

    private int hirePages() {
        int per = hirePerPage();
        return Math.max(1, (this.builders.size() + per - 1) / per);
    }

    @SuppressWarnings("unchecked")
    private void initHire() {
        if (this.hirePage >= hirePages()) {
            this.hirePage = hirePages() - 1;
        }
        if (this.hirePage < 0) {
            this.hirePage = 0;
        }
        // 原版 page 2：失业市民名字 110×20 网格，起点 (10,80)；超出一屏时翻页
        int start = this.hirePage * hirePerPage();
        int cols = hireCols();
        int shown = 0;
        for (int i = start; i < this.builders.size() && shown < hirePerPage(); i++, shown++) {
            String name = nameOf(this.builders.get(i));
            String label = (i == this.builderIndex ? "§e▶ " : "") + name;
            int col = shown % cols;
            int row = shown / cols;
            this.buttonList.add(new GuiButton(500 + shown, 10 + col * 110, 80 + row * 20, 110, 20, label));
        }
        if (hirePages() > 1) {
            this.buttonList.add(new GuiButton(496, 10, 54, 40, 20, "‹"));
            this.buttonList.add(new GuiButton(497, 54, 54, 40, 20, "›"));
        }
        this.buttonList.add(new GuiButton(498, this.width / 2 - 150, this.height - 25, 130, 20, "取消指派"));
        this.buttonList.add(new GuiButton(1, this.width / 2 + 20, this.height - 25, 130, 20, "确定"));
    }

    // ---------------------------------------------------------------- drawScreen

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        this.drawDefaultBackground();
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
        super.drawScreen(mouseX, mouseY, partialTick);
    }

    private void drawHeader(String title, String sub) {
        this.drawCenteredString(this.fontRenderer, "§6模拟城市 §f— " + title, this.width / 2, 14, 0xFFFFFF);
        if (sub != null) {
            this.drawCenteredString(this.fontRenderer, sub, this.width / 2, 30, 0xAAAAAA);
        }
    }

    private void drawHome() {
        drawHeader("建筑盒", String.format("§7位置 §f%d, %d, %d",
                this.boxX, this.boxY, this.boxZ));

        // 当前建筑师（原版这一块显示的是已雇佣的 worker）
        this.drawCenteredString(this.fontRenderer, "§e当前建筑师", this.width / 2, 62, 0xFFFFFF);
        this.drawCenteredString(this.fontRenderer, builderLine(), this.width / 2, 76, 0xCCCCCC);

        if (this.builders.isEmpty()) {
            this.drawCenteredString(this.fontRenderer, "§8没有可指派的成年市民（市民成年后会自动出现在名录里）",
                    this.width / 2, 92, 0x888888);
        } else {
            this.drawCenteredString(this.fontRenderer, String.format("§8可指派市民 %d 人，熟练度越高每次放置的方块越多",
                    this.builders.size()), this.width / 2, 92, 0x888888);
        }

        this.drawCenteredString(this.fontRenderer, "§7建筑盒会从方圆 4 格内的箱子取建材；料不够自动暂停并提示缺什么",
                this.width / 2, this.height - 34, 0x888888);
    }

    private void drawCategory() {
        drawHeader(I18n.getString("container.sim.sim_gui_BC_Choose_building"), "§7先选建筑种类");
        this.drawCenteredString(this.fontRenderer, "§8建筑分类（括号内为该类蓝图数量）", this.width / 2, this.height - 34, 0x888888);
    }

    private void drawList() {
        int per = perPage();
        int total = currentList.size();
        int from = total == 0 ? 0 : listOffset + 1;
        int to = Math.min(listOffset + per, total);
        String q = this.searchText == null ? "" : this.searchText.trim();
        if (!q.isEmpty()) {
            drawHeader("搜索结果", String.format("§7匹配 §f\"%s\" §8· %d–%d / %d 栋",
                    q, from, to, total));
        } else {
            List<String> keys = BlueprintRegistry.categoryKeys();
            String catName = "未分类";
            if (!keys.isEmpty() && catIndex < keys.size()) {
                List<Blueprint> l = BlueprintRegistry.grouped().get(keys.get(catIndex));
                if (l != null && !l.isEmpty()) {
                    catName = l.get(0).categoryName;
                }
            }
            drawHeader(catName, String.format("§7%s §8· %d–%d / %d 栋",
                    catName, from, to, total));
        }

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
            this.drawString(this.fontRenderer, String.format("§7%d × %d × %d", bp.length, bp.width, bp.height),
                    x + 3, ly, 0xAAAAAA);
            this.drawString(this.fontRenderer, String.format("§e¥ %.2f", BuildingPlacer.costOf(bp)),
                    x + 3, ly + 11, 0xFFDD55);
            String author = bp.author == null || bp.author.isEmpty() ? "佚名" : bp.author;
            if (author.length() > 13) {
                author = author.substring(0, 13) + "…";
            }
            this.drawString(this.fontRenderer, "§8" + author, x + 3, ly + 22, 0x777777);
        }

        if (total == 0) {
            String empty = q.isEmpty() ? "该分类暂无蓝图" : "没有匹配的建筑，换个关键字试试";
            this.drawCenteredString(this.fontRenderer, "§c" + empty, this.width / 2, 110, 0xFF5555);
        }
        this.drawCenteredString(this.fontRenderer, "§8点建筑名查看材料与费用 · 下方输入名称可搜索全部建筑",
                this.width / 2, this.height - 42, 0x888888);
        // 搜索框（原版 drawTextBox 绘制路径）
        if (this.searchField != null) {
            this.searchField.drawTextBox();
            if (this.searchText.isEmpty() && !this.searchField.isFocused()) {
                this.drawCenteredString(this.fontRenderer, "§8输入建筑名搜索",
                        this.width / 2, this.height - 25, 0x666666);
            }
        }
    }

    private void drawRequire() {
        if (this.selected == null) {
            this.mc.displayGuiScreen(null);
            return;
        }
        Blueprint bp = this.selected;
        drawHeader("建造确认", String.format("§f%s §7· %d × %d × %d",
                bp.name, bp.length, bp.width, bp.height));

        // 左：材料清单（原版 requirements 页）
        int lx = this.width / 2 - 150;
        this.drawString(this.fontRenderer, "§e所需材料 §7（取自 4 格内的箱子）", lx, 52, 0xFFFFFF);
        if (needs.isEmpty()) {
            this.drawString(this.fontRenderer, "§8  （本蓝图无需供料，仅扣费用）", lx + 4, MAT_TOP - 6, 0x888888);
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
                this.drawString(this.fontRenderer, line, lx + 4, MAT_TOP + i * MAT_ROW_H, 0xCCCCCC);
            }
            int pages = Math.max(1, (needs.size() + MAT_PER_PAGE - 1) / MAT_PER_PAGE);
            this.drawString(this.fontRenderer, String.format("§8  材料页 %d/%d（共 %d 种）",
                    matPage + 1, pages, needs.size()), lx + 4,
                    MAT_TOP + MAT_PER_PAGE * MAT_ROW_H + 2, 0x888888);
        }

        // 右：建筑师 / 费用 / 占地 / 锚点
        int rx = this.width / 2 + 20;
        this.drawString(this.fontRenderer, "§e建筑师", rx, 52, 0xFFFFFF);
        this.drawString(this.fontRenderer, builderLine(), rx, 64, 0xCCCCCC);
        this.drawString(this.fontRenderer, "§e费用", rx, 84, 0xFFFFFF);
        if (this.dev) {
            this.drawString(this.fontRenderer, "§a[dev] §f不扣款、不耗方块", rx, 96, 0xCCCCCC);
        } else {
            this.drawString(this.fontRenderer, String.format("§f¥ %.2f §7（落成时扣款）",
                    BuildingPlacer.costOf(bp)), rx, 96, 0xCCCCCC);
        }
        this.drawString(this.fontRenderer, "§e占地", rx, 112, 0xFFFFFF);
        this.drawString(this.fontRenderer, String.format("§7%d × %d × %d §7格", bp.length, bp.width, bp.height),
                rx, 124, 0xCCCCCC);
        this.drawString(this.fontRenderer, "§7锚点 §f" + this.boxX + ", " + this.boxY + ", " + this.boxZ,
                rx, 136, 0xCCCCCC);
    }

    private void drawHire() {
        drawHeader("指派建筑师", "§7选择一名市民负责这栋建筑");
        if (this.builders.isEmpty()) {
            this.drawCenteredString(this.fontRenderer, "§c暂无可用市民", this.width / 2, 110, 0xFF5555);
        } else if (hirePages() > 1) {
            this.drawString(this.fontRenderer,
                    "§7第 " + (this.hirePage + 1) + " / " + hirePages() + " 页（共 " + this.builders.size() + " 名）",
                    102, 60, 0xAAAAAA);
        }
        this.drawCenteredString(this.fontRenderer, "§8熟练度越高，每次放置的方块越多（Lv 越高单 tick 越快）",
                this.width / 2, this.height - 40, 0x888888);
    }

    // ---------------------------------------------------------------- 点击

    @Override
    protected void actionPerformed(GuiButton button) {
        int id = button.id;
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
                this.mc.displayGuiScreen(null);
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
                saveBuilderIndex();
                this.initGui();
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
            // 切换分类时清空搜索词：否则全局搜索结果会覆盖新分类，看起来像"换类别没反应"。
            this.searchText = "";
            this.searchFocused = false;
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
            this.initGui();
            return;
        }
        if (id == 501) {
            if (listOffset + perPage() < currentList.size()) {
                listOffset += perPage();
            }
            this.initGui();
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
                this.initGui();
            }
            return;
        }
        if (id == 401) {
            int pages = Math.max(1, (needs.size() + MAT_PER_PAGE - 1) / MAT_PER_PAGE);
            if (matPage < pages - 1) {
                matPage++;
                this.initGui();
            }
            return;
        }
        if (id == 301) {
            cycleBuilder();
            return;
        }
        if (id == 302 && this.selected != null) {
            // 原版 GuiBlockConstructorBlock:599-603：记下占地两角、关闭 GUI，在世界里画红色线框。
            int global = BlueprintRegistry.all().indexOf(this.selected);
            int dir = (this.mc.thePlayer != null)
                    ? BuildingPlacer.playerFacing(this.mc.thePlayer) : 0;
            SimBlueprintPreview.start(this.boxX, this.boxY, this.boxZ, dir,
                    this.selected, global, currentBuilderUuid(), this.page);
            this.mc.displayGuiScreen(null);
            return;
        }
        if (id == 300 && this.selected != null) {
            int global = BlueprintRegistry.all().indexOf(this.selected);
            if (global >= 0) {
                SimNetwork.sendToServer(new C2SBuildBlueprint(
                        this.boxX, this.boxY, this.boxZ, global, currentBuilderUuid(), this.dev));
                this.mc.displayGuiScreen(null);
            }
        }
    }

    /** 当前选中的建筑师 UUID（空串 = 不指派）。 */
    private String currentBuilderUuid() {
        if (builderIndex >= 0 && builderIndex < builders.size()) {
            String entry = builders.get(builderIndex);
            int cut = entry.indexOf('|');
            return cut >= 0 ? entry.substring(0, cut) : entry;
        }
        return "";
    }

    private void handleHire(int id) {
        if (id == 1) {
            switchTo(PAGE_HOME);
            return;
        }
        if (id == 498) {
            this.builderIndex = -1;
            saveBuilderIndex();
            switchTo(PAGE_HOME);
            return;
        }
        if (id == 496) {
            if (this.hirePage > 0) {
                this.hirePage--;
                this.initGui();
            }
            return;
        }
        if (id == 497) {
            if (this.hirePage + 1 < hirePages()) {
                this.hirePage++;
                this.initGui();
            }
            return;
        }
        int idx = this.hirePage * hirePerPage() + (id - 500);
        if (id >= 500 && idx >= 0 && idx < this.builders.size()) {
            this.builderIndex = idx;
            saveBuilderIndex();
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
        saveBuilderIndex();
        this.initGui();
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

    // ---------------------------------------------------------------- 搜索框输入事件

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (this.page == PAGE_LIST && this.searchField != null) {
            if (this.searchField.textboxKeyTyped(typedChar, keyCode)) {
                String typed = this.searchField.getText();
                if (!typed.equals(this.searchText)) {
                    this.searchText = typed;
                    this.listOffset = 0; // 输入即回到第一页（对齐原版 func_73869_a）
                    this.initGui();      // 重建列表按新关键字过滤
                }
                return; // 输入被搜索框消费，不再走 ESC 关窗等默认逻辑
            }
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (this.page == PAGE_LIST && this.searchField != null) {
            this.searchField.mouseClicked(mouseX, mouseY, mouseButton);
            this.searchFocused = this.searchField.isFocused();
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    public void updateScreen() {
        if (this.searchField != null) {
            this.searchField.updateCursorCounter();
        }
        super.updateScreen();
    }

    /** 建造时不暂停游戏（配合世界 tick 更自然）。 */
    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
