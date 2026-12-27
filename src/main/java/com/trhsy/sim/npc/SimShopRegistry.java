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
 * 建筑业态注册表：把蓝图名字映射成「收什么原料 / 产什么」。
 *
 * <h3>来源</h3>
 * <p>对照 1.12.2 原版 {@code com.trhsy.sim.npcCode.job} 下的职业类还原：
 * 原料厂用阶段机把原料加工成商品（{@code JobDairyFarmer} 收草料出奶、
 * {@code JobCheesemaker} 用牛奶出奶酪、{@code JobEggFarmer} 养鸡出蛋、
 * {@code JobButcher} 收肉挂售、{@code JobBaker} 收麦/蛋/糖出面包、
 * {@code JobBurgers} 收面包+生牛肉+奶酪出汉堡、{@code JobMcDonald} 收生肉/鱼出熟肉），
 * 商店由 {@code JobTaskShopkeep} 在打烊时调 {@code Job.feedFolks()} 喂饱全城饥饿市民。</p>
 *
 * <h3>忠实性口径</h3>
 * <p>原版没有给本表配「售价系数 / 营养值 / 每周期工资」：食物恢复量取自
 * {@code ItemFood.getHealAmount}（{@code Job.java:422}），工资字段 {@code Job.pay}
 * 全工程无引用（死字段）。本表因此只保留配方与产出，不设自创数值。</p>
 *
 * <h3>识别方式</h3>
 * <p>按 {@link com.trhsy.sim.building.SimBuilding#blueprintName}（即蓝图名/建筑名）匹配，
 * 名单与 {@code assets/sim/buildings/index.txt} 对齐。</p>
 */
public final class SimShopRegistry {

    /** 业态种类。 */
    public enum Kind {
        /** 原料厂：消耗原料、产出加工品，产物放进店内箱子。 */
        FACTORY,
        /** 商店：店员在岗营业，打烊时把店内食品喂给饥饿市民。 */
        SHOP,
        /** 畜牧场：由 {@link SimLivestock} 按原版 JobTask 链（补活体/照料/挤奶剪毛收蛋/屠宰）驱动，不走配方表。 */
        LIVESTOCK,
        /** 服务型职业（士兵/插花师/杂货商/赤脚大夫/妇产科医生）：由 {@link SimJobRunner} 驱动，不售货不喂食。 */
        SERVICE,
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

        ShopDef(String building, String jobName, Kind kind,
                Map<Item, Integer> inputs, Map<Item, Integer> outputs) {
            this.building = building;
            this.jobName = jobName;
            this.kind = kind;
            this.inputs = inputs;
            this.outputs = outputs;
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
                            Map<Item, Integer> in, Map<Item, Integer> out) {
        BY_NAME.put(building, new ShopDef(building, jobName, kind, in, out));
    }

    static {
        // ---------------- 原料厂（工业分类）----------------
        // ⚠ 职业名逐条按原版 npcCode/job/Job*.java 里的 Vocation 键 +
        //   assets/sim/lang/zh_cn.lang 的中文值对齐（2026-11-08 源码复核）。
        //   jobName 会出现在市民头顶第 3 行，不能用自造词。
        // 奶牛场：补牛→照料→挤牛奶（原版 JobDairyFarmer / Vocation20=牛奶农，JobTaskHarvestAnimal）
        def("奶牛场", "牛奶农", Kind.LIVESTOCK, NONE, NONE);
        // 鸡蛋农场：补鸡→照料→收蛋（原版 JobEggFarmer / Vocation3=鸡蛋农，JobTaskPlaceInChest）
        def("鸡蛋农场", "鸡蛋农", Kind.LIVESTOCK, NONE, NONE);
        // 养鸡场：补鸡→照料→屠宰（原版 JobLivestockFarmer chicken / Vocation14=养鸡户）
        def("养鸡场", "养鸡户", Kind.LIVESTOCK, NONE, NONE);
        // 奶酪工厂：牛奶 → 奶酪（JobCheesemaker / Vocation21=奶酪匠）
        def("奶酪工厂", "奶酪匠", Kind.FACTORY, map(com.trhsy.sim.item.SimItems.BUCKET_MILK, 1), map(Item.cheese, 2));
        // 制糖厂：甘蔗 → 糖（原版 JobSugar.java:59-64，REEDS 1 → SUGAR 1，60000ms）
        def("制糖厂", "制糖师", Kind.FACTORY, map(Item.reed, 1), map(Item.sugar, 1));
        // 玻璃工厂：沙子 → 玻璃（JobGlassMaker / Vocation17=玻璃制造商）
        def("玻璃工厂", "玻璃制造商", Kind.FACTORY, map(Block.sand, 3), map(Block.glass, 2));
        // 板砖厂：黏土 → 砖（JobBrickMaker / Vocation25=板砖工匠）
        def("板砖厂", "板砖工匠", Kind.FACTORY, map(Item.clay, 3), map(Item.brick, 2));
        // 伐木场（JobLumberjack / Vocation2=伐木工）
        def("伐木场", "伐木工", Kind.FACTORY, NONE, map(Block.planks, 4));
        // 牧场系列（原版 JobLivestockFarmer 按动物分 Vocation12/13/14/28/29，JobTaskButcherAnimal）
        def("牧场", "养牛户", Kind.LIVESTOCK, NONE, NONE);
        def("养牛场", "养牛户", Kind.LIVESTOCK, NONE, NONE);
        def("养猪场", "养猪户", Kind.LIVESTOCK, NONE, NONE);
        def("养羊场", "养羊户", Kind.LIVESTOCK, NONE, NONE);
        // 羊毛场：补羊→照料→剪羊毛（原版 JobShepherd / Vocation8=牧羊人，JobTaskHarvestAnimal）
        def("羊毛场", "牧羊人", Kind.LIVESTOCK, NONE, NONE);
        // 养兔场：MITE 无兔实体/兔肉，不出活体；小麦照常换算成生鸡肉收益（用户已确认的平台适配）
        def("养兔场", "养兔户", Kind.FACTORY, map(Item.wheat, 3), map(Item.chickenRaw, 1));
        def("渔场", "渔夫", Kind.FACTORY, NONE, map(Item.fishRaw, 2));   // JobFisherman / Vocation18

        // ---------------- 商店（商业分类）----------------
        // 面包店：原版 JobBaker.java:57-62 收麦/蛋/南瓜/奶桶/糖/染料；
        //   饼干配方需要 DYE 1（JobBaker.java:112-118），MITE 1.6.4 对应 Item.dyePowder
        def("面包店", "面包师", Kind.SHOP,
                map(Item.wheat, 3, Item.egg, 1, Item.sugar, 1, Item.dyePowder, 1),
                map(Item.bread, 3));
        // 肉铺：原版 JobButcher 把肉挂售
        def("肉铺", "屠夫", Kind.SHOP, NONE,
                map(Item.beefCooked, 1, Item.porkCooked, 1, Item.chickenCooked, 1, Item.lambchopCooked, 1));
        // 汉堡店：原版 JobBurgers.java:53-56 Collect BREAD/BEEF/POTATO/cheese；
        //   配方 BEEF 1 + BREAD 2 → itemBurger（:86-94）、cheese 1 + BEEF 1 + BREAD 2 → itemCheeseburger（:71-79）
        def("汉堡店", "汉堡店老板", Kind.SHOP,
                map(Item.bread, 2, Item.beefRaw, 1, Item.cheese, 1),
                map(SimItems.HAMBURGER, 1));
        // 麦当劳：原版 JobMcDonald.java:56-62 Collect 生猪排/羊/兔/牛/鸡/鲑鱼/鳕鱼，
        //   :79-160 Produce 7 条熟肉；MITE 无羊肉/兔肉，取可映射的 5 条（鲑鱼位以大鱼近似）
        def("麦当劳", "麦当劳老板", Kind.SHOP,
                map(Item.beefRaw, 1, Item.porkRaw, 1, Item.chickenRaw, 1, Item.fishRaw, 1, Item.fishLargeRaw, 1),
                map(Item.beefCooked, 1, Item.porkCooked, 1, Item.chickenCooked, 1, Item.fishCooked, 1, Item.fishLargeCooked, 1));
        // 杂货铺：JobMerchant / Vocation9=杂货商；食品店：JobGrocer / Vocation26=食品商
        def("杂货铺", "杂货商", Kind.SHOP, NONE,
                map(Item.bread, 1, Item.appleRed, 1, Item.cookie, 1));
        def("食品店", "食品商", Kind.SHOP, NONE,
                map(Item.bread, 1, Item.pumpkinPie, 1, Item.cookie, 1));
        // 叶老酒馆：JobBartender / Vocation37=酒保
        def("叶老酒馆", "酒保", Kind.SHOP, NONE, map(SimItems.BEER, 1));

        // ---------------- 服务型职业（原版 JobSoldier / JobFlower / JobMerchant / 医生）----------------
        // 职业名逐条对齐原版 lang Vocation 键；职业行为由 SimJobRunner 驱动，不走配方表。
        def("军营", "士兵", Kind.SERVICE, NONE, NONE);               // Vocation7
        def("花店", "插花师", Kind.SERVICE, NONE, NONE);             // Vocation32
        def("杂货铺", "杂货商", Kind.SERVICE, NONE, NONE);           // Vocation9
        def("诊所", "赤脚大夫", Kind.SERVICE, NONE, NONE);           // Vocation33
        def("医院", "妇产科医生", Kind.SERVICE, NONE, NONE);         // Vocation34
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

    /** 记录一条日志，便于开局核对业态是否全部载入。 */
    public static void logSummary() {
        SimMod.LOGGER.info("[Sim] 建筑业态注册表载入 {} 条：{}", count(), names());
    }
}
