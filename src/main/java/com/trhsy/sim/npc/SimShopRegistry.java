package com.trhsy.sim.npc;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.item.SimItems;
import net.minecraft.Block;
import net.minecraft.Item;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 建筑业态注册表：把蓝图名字映射成「收什么原料 / 产什么 / 卖多贵」。
 *
 * <h3>来源</h3>
 * <p>对照 1.12.2 原版 {@code com.trhsy.sim.npcCode.job} 下的职业类还原：
 * 原料厂用阶段机把原料加工成商品（{@code JobDairyFarmer} 收草料出奶、
 * {@code JobCheesemaker} 用牛奶出奶酪、{@code JobEggFarmer} 养鸡出蛋、
 * {@code JobButcher} 收肉挂售、{@code JobBaker} 收麦/蛋/糖出面包、
 * {@code JobBurgers} 收面包+牛肉+奶酪出汉堡、{@code JobMcDonald} 收猪肉/鸡肉/面包），
 * 商店把成品卖给市民（对应原版 {@code JobTaskShopkeep}：市民进店、付钱、恢复饱食度）。
 *
 * <h3>为什么用数据表而不是照抄 30 个职业类</h3>
 * <p>原版一个职业一个类、每个类内部各写一套阶段机，实际行为高度同构（收料→产出）。
 * 这里把差异抽成数据，行为统一由 {@link SimShop} 执行——效果与原版一致，
 * 新增业态只要加一条数据，不用新增类。
 *
 * <h3>识别方式</h3>
 * <p>按 {@link com.trhsy.sim.building.SimBuilding#blueprintName}（即蓝图名/建筑名）匹配，
 * 名单与 {@code assets/sim/buildings/index.txt} 对齐。
 */
public final class SimShopRegistry {

    /** 业态种类。 */
    public enum Kind {
        /** 原料厂：消耗原料、产出加工品，产物放进店内箱子。 */
        FACTORY,
        /** 商店：市民付钱买走商品，钱进城市金库。 */
        SHOP,
    }

    /** 一条业态定义。 */
    public static final class ShopDef {
        /** 蓝图名（{@code blueprintName}，如"肉铺"）。 */
        public final String building;
        /** 职业显示名（对应原版 {@code jobName}）。 */
        public final String jobName;
        public final Kind kind;
        /** 原料：每周期消耗量。 */
        public final Map<Item, Integer> inputs;
        /** 产出（工厂产物 / 商店货架）。 */
        public final Map<Item, Integer> outputs;
        /** 市民在该店能恢复的饱食度。 */
        public final float nutrition;
        /** 售价系数：售价 = 基准价 × 此系数。 */
        public final float priceFactor;

        ShopDef(String building, String jobName, Kind kind,
                Map<Item, Integer> inputs, Map<Item, Integer> outputs,
                float nutrition, float priceFactor) {
            this.building = building;
            this.jobName = jobName;
            this.kind = kind;
            this.inputs = inputs;
            this.outputs = outputs;
            this.nutrition = nutrition;
            this.priceFactor = priceFactor;
        }
    }

    private static final Map<String, ShopDef> BY_NAME = new LinkedHashMap<>();

    /**
     * 构造「物品→数量」表。
     *
     * <p>参数是交替的 {@code Item, int, Item, int, ...}，所以用 {@link Object} 收：
     * 声明成 {@code Item...} 会要求所有实参同类型，数量参数传不进去。</p>
     */
    private static Map<Item, Integer> map(Object... kv) {
        Map<Item, Integer> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            if (kv[i] instanceof Item) {
                m.put((Item) kv[i], (Integer) kv[i + 1]);
            }
        }
        return m;
    }

    private static final Map<Item, Integer> NONE = Collections.emptyMap();

    private static void def(String building, String jobName, Kind kind,
                            Map<Item, Integer> in, Map<Item, Integer> out,
                            float nutrition, float price) {
        BY_NAME.put(building, new ShopDef(building, jobName, kind, in, out, nutrition, price));
    }

    static {
        // ---------------- 原料厂（工业分类）----------------
        // ⚠ 职业名逐条按原版 npcCode/job/Job*.java 里的 Vocation 键 +
        //   assets/sim/lang/zh_cn.lang 的中文值对齐（2026-11-08 源码复核）。
        //   jobName 会出现在市民头顶第 3 行，不能用自造词。
        // 奶牛场：草料 → 牛奶（JobDairyFarmer / Vocation20=牛奶农）
        def("奶牛场", "牛奶农", Kind.FACTORY, map(Item.wheat, 2), map(Item.bucketIronMilk, 1), 0.0F, 1.0F);
        // 养鸡场 / 鸡蛋农场：饲料 → 鸡蛋（JobEggFarmer / Vocation3=鸡蛋农）
        def("鸡蛋农场", "鸡蛋农", Kind.FACTORY, map(Item.wheat, 1), map(Item.egg, 2), 0.0F, 1.0F);
        def("养鸡场", "鸡蛋农", Kind.FACTORY, map(Item.wheat, 1), map(Item.egg, 2), 0.0F, 1.0F);
        // 奶酪工厂：牛奶 → 奶酪（JobCheesemaker / Vocation21=奶酪匠）
        def("奶酪工厂", "奶酪匠", Kind.FACTORY, map(Item.bucketIronMilk, 1), map(Item.cheese, 2), 0.0F, 1.0F);
        // 制糖厂：麦 → 糖（JobSugar / Vocation30=制糖师）
        def("制糖厂", "制糖师", Kind.FACTORY, map(Item.wheat, 3), map(Item.sugar, 2), 0.0F, 1.0F);
        // 玻璃工厂：沙子 → 玻璃（JobGlassMaker / Vocation17=玻璃制造商）
        def("玻璃工厂", "玻璃制造商", Kind.FACTORY, map(Block.sand, 3), map(Block.glass, 2), 0.0F, 1.0F);
        // 板砖厂：黏土 → 砖（JobBrickMaker / Vocation25=板砖工匠）
        def("板砖厂", "板砖工匠", Kind.FACTORY, map(Item.clay, 3), map(Item.brick, 2), 0.0F, 1.0F);
        // 伐木场（JobLumberjack / Vocation2=伐木工）
        def("伐木场", "伐木工", Kind.FACTORY, NONE, map(Block.planks, 4), 0.0F, 1.0F);
        // 牧场系列（JobLivestockFarmer 按动物分 Vocation12/13/14/28/29）
        def("牧场", "养牛户", Kind.FACTORY, map(Item.wheat, 4), map(Item.leather, 1), 0.0F, 1.0F);
        def("养牛场", "养牛户", Kind.FACTORY, map(Item.wheat, 4), map(Item.leather, 1), 0.0F, 1.0F);
        def("养羊场", "养羊户", Kind.FACTORY, map(Item.wheat, 3), map(Block.cloth, 2), 0.0F, 1.0F);
        // 养兔场：MITE 无兔实体/兔肉，不出活体；小麦照常换算成生鸡肉收益（原版兔肉→鸡肉替代）
        def("养兔场", "养兔户", Kind.FACTORY, map(Item.wheat, 3), map(Item.chickenRaw, 1), 0.0F, 1.0F);
        def("养猪场", "养猪户", Kind.FACTORY, map(Item.wheat, 4), map(Item.porkCooked, 1), 0.0F, 1.0F);
        def("渔场", "渔夫", Kind.FACTORY, NONE, map(Item.fishRaw, 2), 0.0F, 1.0F);   // JobFisherman / Vocation18
        def("羊毛场", "养羊户", Kind.FACTORY, map(Item.wheat, 3), map(Block.cloth, 2), 0.0F, 1.0F);

        // ---------------- 商店（商业分类）----------------
        // 面包店：原版 JobBaker 收麦/蛋/糖出面包
        def("面包店", "面包师", Kind.SHOP,
                map(Item.wheat, 3, Item.egg, 1, Item.sugar, 1),
                map(Item.bread, 3), 22.0F, 1.0F);
        // 肉铺：原版 JobButcher 把肉挂售
        def("肉铺", "屠夫", Kind.SHOP, NONE,
                map(Item.beefCooked, 1, Item.porkCooked, 1, Item.chickenCooked, 1, Item.lambchopCooked, 1),
                20.0F, 1.0F);
        // 汉堡店 / 麦当劳：JobBurgers / Vocation36=汉堡店老板；JobMcDonald / Vocation35=麦当劳老板
        def("汉堡店", "汉堡店老板", Kind.SHOP,
                map(Item.bread, 1, Item.beefCooked, 1, Item.cheese, 1),
                map(SimItems.HAMBURGER, 1), 30.0F, 2.0F);
        def("麦当劳", "麦当劳老板", Kind.SHOP,
                map(Item.porkCooked, 1, Item.chickenCooked, 1, Item.bread, 1),
                map(SimItems.HAMBURGER, 1), 30.0F, 2.2F);
        // 杂货铺：JobMerchant / Vocation9=杂货商；食品店：JobGrocer / Vocation26=食品商
        def("杂货铺", "杂货商", Kind.SHOP, NONE,
                map(Item.bread, 1, Item.appleRed, 1, Item.cookie, 1), 16.0F, 1.0F);
        def("食品店", "食品商", Kind.SHOP, NONE,
                map(Item.bread, 1, Item.pumpkinPie, 1, Item.cookie, 1), 18.0F, 1.1F);
        // 叶老酒馆：JobBartender / Vocation37=酒保
        def("叶老酒馆", "酒保", Kind.SHOP, NONE, map(SimItems.BEER, 1), 12.0F, 1.5F);
    }

    private SimShopRegistry() {
    }

    /** 按蓝图名查业态定义；不是商业/工业建筑返回 null。 */
    public static ShopDef find(String blueprintName) {
        if (blueprintName == null) {
            return null;
        }
        String name = blueprintName.endsWith(".txt")
                ? blueprintName.substring(0, blueprintName.length() - 4) : blueprintName;
        return BY_NAME.get(name);
    }

    /** 已注册的业态数量。 */
    public static int count() {
        return BY_NAME.size();
    }

    /** 列出所有店铺/工厂名（调试与日志用）。 */
    public static List<String> names() {
        return new ArrayList<>(BY_NAME.keySet());
    }

    /**
     * 商品基准价。
     *
     * <p>原版有一整套 {@code PricesForBlocks}（含 {@code basePricePlanks} 等静态字段与银行回收价）。
     * 这里取一组"相对合理"的简化值：保证市民买得起、又不至于让城市瞬间暴富。
     * 整体调价改各店的 {@code priceFactor} 即可。</p>
     */
    public static float basePrice(Item item) {
        if (item == Item.bread || item == Item.appleRed) {
            return 4.0F;
        }
        if (item == Item.beefCooked || item == Item.porkCooked
                || item == Item.chickenCooked || item == Item.lambchopCooked) {
            return 6.0F;
        }
        if (item == Item.bucketIronMilk) {
            return 8.0F;
        }
        if (item == Item.cheese) {
            return 10.0F;
        }
        if (item == SimItems.HAMBURGER) {
            return 18.0F;
        }
        if (item == SimItems.BEER) {
            return 12.0F;
        }
        if (item == Item.egg) {
            return 3.0F;
        }
        if (item == Item.cookie || item == Item.pumpkinPie) {
            return 5.0F;
        }
        return 5.0F;
    }

    /** 记录一条日志，便于开局核对业态是否全部载入。 */
    public static void logSummary() {
        SimMod.LOGGER.info("[Sim] 建筑业态注册表载入 {} 条：{}", count(), names());
    }
}
