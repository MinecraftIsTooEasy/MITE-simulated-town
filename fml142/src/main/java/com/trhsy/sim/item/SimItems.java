package com.trhsy.sim.item;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.creativetab.SimCreativeTabs;
import com.trhsy.sim.material.SimMaterials;
import net.minecraft.Item;
import net.minecraft.ItemAxe;
import net.minecraft.ItemBattleAxe;
import net.minecraft.ItemChain;
import net.minecraft.ItemCoin;
import net.minecraft.ItemFood;
import net.minecraft.ItemBoots;
import net.minecraft.ItemCuirass;
import net.minecraft.ItemHatchet;
import net.minecraft.ItemHelmet;
import net.minecraft.ItemHoe;
import net.minecraft.ItemIngot;
import net.minecraft.ItemKnife;
import net.minecraft.ItemLeggings;
import net.minecraft.ItemMattock;
import net.minecraft.ItemNugget;
import net.minecraft.ItemPickaxe;
import net.minecraft.ItemScythe;
import net.minecraft.ItemShears;
import net.minecraft.ItemShovel;
import net.minecraft.ItemSword;
import net.minecraft.ItemWarHammer;
import net.minecraft.Material;

/**
 * 模拟城市 —— 锡系物品全套 + 食物（FML 1.4.2 版）。
 *
 * <p>物品在构造时即写入 {@code Item.itemsList}；贴图由 MITE 按材质名自动派生
 * （{@code ingots/tin}、{@code tools/tin_pickaxe}、{@code armor/tin_helmet}...，
 * 见 R196 {@code ItemIngot.java:13} 等），资源在 {@code assets/minecraft/textures/}。
 *
 * <p>ID 固定分配 6000-6020（MITE 本体该区间空闲）。
 */
public final class SimItems {

    private static int nextId = 6000;

    private static int id() {
        return nextId++;
    }

    private static final Material TIN = SimMaterials.TIN;

    public static final ItemIngot TIN_INGOT = (ItemIngot) new TinItemIngot(id(), TIN)
            .setUnlocalizedName("tinIngot").setCreativeTab(SimCreativeTabs.TAB);
    public static final ItemNugget TIN_NUGGET = (ItemNugget) new TinItemNugget(id(), TIN)
            .setUnlocalizedName("tinNugget").setCreativeTab(SimCreativeTabs.TAB);

    public static final ItemPickaxe TIN_PICKAXE = (ItemPickaxe) new TinItemPickaxe(id(), TIN)
            .setUnlocalizedName("tinPickaxe").setCreativeTab(SimCreativeTabs.TAB_TOOLS);
    public static final ItemShovel TIN_SHOVEL = (ItemShovel) new TinItemShovel(id(), TIN)
            .setUnlocalizedName("tinShovel").setCreativeTab(SimCreativeTabs.TAB_TOOLS);
    public static final ItemAxe TIN_AXE = (ItemAxe) new TinItemAxe(id(), TIN)
            .setUnlocalizedName("tinAxe").setCreativeTab(SimCreativeTabs.TAB_TOOLS);
    public static final ItemHoe TIN_HOE = (ItemHoe) new TinItemHoe(id(), TIN)
            .setUnlocalizedName("tinHoe").setCreativeTab(SimCreativeTabs.TAB_TOOLS);
    public static final ItemSword TIN_SWORD = (ItemSword) new TinItemSword(id(), TIN)
            .setUnlocalizedName("tinSword").setCreativeTab(SimCreativeTabs.TAB_COMBAT);

    // ---- 锡的 MITE 衍生物（镢/战斧/战锤/镰/手斧/剪/刀）----
    public static final ItemMattock TIN_MATTOCK = (ItemMattock) new TinItemMattock(id(), TIN)
            .setUnlocalizedName("tinMattock").setCreativeTab(SimCreativeTabs.TAB_TOOLS);
    public static final ItemBattleAxe TIN_BATTLEAXE = (ItemBattleAxe) new TinItemBattleAxe(id(), TIN)
            .setUnlocalizedName("tinBattleAxe").setCreativeTab(SimCreativeTabs.TAB_TOOLS);
    public static final ItemWarHammer TIN_WARHAMMER = (ItemWarHammer) new TinItemWarHammer(id(), TIN)
            .setUnlocalizedName("tinWarHammer").setCreativeTab(SimCreativeTabs.TAB_TOOLS);
    public static final ItemScythe TIN_SCYTHE = (ItemScythe) new TinItemScythe(id(), TIN)
            .setUnlocalizedName("tinScythe").setCreativeTab(SimCreativeTabs.TAB_TOOLS);
    public static final ItemHatchet TIN_HATCHET = (ItemHatchet) new TinItemHatchet(id(), TIN)
            .setUnlocalizedName("tinHatchet").setCreativeTab(SimCreativeTabs.TAB_TOOLS);
    public static final ItemShears TIN_SHEARS = (ItemShears) new TinItemShears(id(), TIN)
            .setUnlocalizedName("tinShears").setCreativeTab(SimCreativeTabs.TAB_TOOLS);
    public static final ItemKnife TIN_KNIFE = (ItemKnife) new TinItemKnife(id(), TIN)
            .setUnlocalizedName("tinKnife").setCreativeTab(SimCreativeTabs.TAB_TOOLS);

    public static final ItemHelmet TIN_HELMET = (ItemHelmet) new TinItemHelmet(id(), TIN)
            .setUnlocalizedName("tinHelmet").setCreativeTab(SimCreativeTabs.TAB_COMBAT);
    public static final ItemCuirass TIN_CHESTPLATE = (ItemCuirass) new TinItemCuirass(id(), TIN)
            .setUnlocalizedName("tinChestplate").setCreativeTab(SimCreativeTabs.TAB_COMBAT);
    public static final ItemLeggings TIN_LEGGINGS = (ItemLeggings) new TinItemLeggings(id(), TIN)
            .setUnlocalizedName("tinLeggings").setCreativeTab(SimCreativeTabs.TAB_COMBAT);
    public static final ItemBoots TIN_BOOTS = (ItemBoots) new TinItemBoots(id(), TIN)
            .setUnlocalizedName("tinBoots").setCreativeTab(SimCreativeTabs.TAB_COMBAT);

    /** 模拟城市启动卷轴——城市玩法的开关。 */
    public static final Item SIM_U_LOADER = new ItemSimULoader(id());

    // ---------------------------------------------------------------- 锡锁链系列（2026-11-07）
    //
    // R196 里每种金属都有一套「锁链 + 锁链护甲」，只是锡不在原版表里：
    //   Item.java:537-544  chainCopper / chainSilver / chainGold / chainIron /
    //                      chainMithril / chainAdamantium / chainRustedIron / chainAncientMetal
    //   Item.java:46-49    helmetChainIron / plateChainIron / legsChainIron / bootsChainIron
    //                      （第 3 个构造参数 is_chain_mail = true）
    //   RecipesMITE.java:14-27   nugget_based_items：4 金属粒 → 1 锁链（" ? ","? ?"," ? "）
    //   RecipesMITE.java:61-70   chain_based_items：1 锁链 → 4 金属粒
    //   RecipesArmor.java:56-63  用锁链当 component 合成四件套
    //
    // 数值全部由 ItemArmor / ItemChain 从材质推导，不需要覆写：
    //   锁链护甲保护 = getMaterialProtection() - 2（is_chain_mail）
    //                 锡 7 - 2 = 5，铜/银锁链也是 5，铁锁链 6  → 落在过渡带
    //   锁链护甲耐久 = getNumComponentsForDurability() * durability（锁链不 ×2）
    //                 锡: 头 5×4.5=22 / 胸 8×4.5=36 / 腿 7×4.5=31 / 靴 4×4.5=18
    //                 铜: 20 / 32 / 28 / 16        铁: 40 / 64 / 56 / 32
    //   锁链本体   = ItemChain，maxStackSize 8，纹理 chains/tin.png

    /** 锡锁链（4 锡粒合成 1 个；可拆回 4 粒，与 MITE 其它锁链一致）。 */
    public static final Item TIN_CHAIN = new TinItemChain(id(), TIN)
            .setUnlocalizedName("tinChain").setCreativeTab(SimCreativeTabs.TAB);

    public static final ItemHelmet TIN_CHAIN_HELMET = (ItemHelmet) new TinItemChainHelmet(id(), TIN, true)
            .setUnlocalizedName("tinChainHelmet").setCreativeTab(SimCreativeTabs.TAB_COMBAT);
    public static final ItemCuirass TIN_CHAIN_CHESTPLATE = (ItemCuirass) new TinItemChainCuirass(id(), TIN, true)
            .setUnlocalizedName("tinChainChestplate").setCreativeTab(SimCreativeTabs.TAB_COMBAT);
    public static final ItemLeggings TIN_CHAIN_LEGGINGS = (ItemLeggings) new TinItemChainLeggings(id(), TIN, true)
            .setUnlocalizedName("tinChainLeggings").setCreativeTab(SimCreativeTabs.TAB_COMBAT);
    public static final ItemBoots TIN_CHAIN_BOOTS = (ItemBoots) new TinItemChainBoots(id(), TIN, true)
            .setUnlocalizedName("tinChainBoots").setCreativeTab(SimCreativeTabs.TAB_COMBAT);

    // ---------------------------------------------------------------- 锡币（2026-11-07）
    //
    // 直接继承 R196 的 ItemCoin（Item.java:712-714 / 761-763 六种金属币全是 new ItemCoin(id, Material)），
    // 贴图名由基类构造器按 "coins/" + material.name 自动生成为 coins/tin。
    //
    // ⚠ 必须覆写两个方法，否则锡币是坏的：
    //   getExperienceValue()  基类是 if 链（铜5/银25/金100/远古500/秘银2500/精金10000，其余 0），
    //                         锡落到 else ⇒ 返回 0 ⇒ 合成时免疫经验门槛、白嫖一个币。
    //   getNuggetPeer()       基类同样 if 链，锡 ⇒ 返回 null ⇒ 配方注册时 ItemStack(null) 直接 NPE。
    //
    // 面值 11 的推算（详见 TinItemCoin 注释）：
    //   R196 阶梯 5 / 25 / 100 / 500 / 2500 / 10000（无铁币）；
    //   ITF 的插入规则（ItemCoinMixin 反编译实证）= 取相邻两档几何中点：
    //     镍 50 = √(25×100)、钨 5000 = √(2500×10000)，两点全中；
    //   锡是贱金属（durability 4.5、quality excellent 与铜银同档），紧贴铜之上 ⇒ √(5×25) ≈ 11。

    /** 锡币（1 锡粒 ↔ 1 币；合成时消耗经验，与 MITE 其它金属币同构）。 */
    public static final ItemCoin TIN_COIN = (ItemCoin) new TinItemCoin(id(), TIN)
            .setUnlocalizedName("tinCoin").setCreativeTab(SimCreativeTabs.TAB);

    // ---- 食物（奶酪用 MITE 自带 Item.cheese）----
    public static final ItemFood HAMBURGER = (ItemFood) new ItemFood(id(), Material.bread, 8, 5, true, true, true, "hamburger")
            .setUnlocalizedName("foodBurger").setCreativeTab(SimCreativeTabs.TAB_FOOD);
    public static final ItemFood CHEESEBURGER = (ItemFood) new ItemFood(id(), Material.bread, 10, 6, true, true, true, "cheeseburger")
            .setUnlocalizedName("foodCheeseburger").setCreativeTab(SimCreativeTabs.TAB_FOOD);
    public static final ItemFood FRIES = (ItemFood) new ItemFood(id(), Material.vegetable, 6, 3, false, false, true, "fries")
            .setUnlocalizedName("foodFries").setCreativeTab(SimCreativeTabs.TAB_FOOD);
    public static final ItemFood BEER = (ItemFood) new ItemFood(id(), Material.fruit, 2, 1, false, false, true, "beer")
            .setUnlocalizedName("drinkBeer").setCreativeTab(SimCreativeTabs.TAB_FOOD);

    private SimItems() {
    }

    /** 触发静态初始化（preInit 调用，保证注册顺序在配方之前）。 */
    public static void init() {
        SimMod.LOGGER.info("[Sim] 已注册 11 个锡系物品 + 7 个锡衍生物 + 1 锡锁链 + 4 件锡锁链护甲"
                + " + 1 锡币 + 启动卷轴 + 4 个食物");
    }

    // ---------------------------------------------------------------- 内部子类
    // 存在的唯一理由：跨包访问 protected 构造器。

    static class TinItemIngot extends ItemIngot {
        TinItemIngot(int id, Material material) {
            super(id, material);
        }
    }

    static class TinItemNugget extends ItemNugget {
        TinItemNugget(int id, Material material) {
            super(id, material);
        }
    }

    static class TinItemPickaxe extends ItemPickaxe {
        TinItemPickaxe(int id, Material material) {
            super(id, material);
        }
    }

    static class TinItemShovel extends ItemShovel {
        TinItemShovel(int id, Material material) {
            super(id, material);
        }
    }

    static class TinItemAxe extends ItemAxe {
        TinItemAxe(int id, Material material) {
            super(id, material);
        }
    }

    static class TinItemHoe extends ItemHoe {
        TinItemHoe(int id, Material material) {
            super(id, material);
        }
    }

    static class TinItemSword extends ItemSword {
        TinItemSword(int id, Material material) {
            super(id, material);
        }
    }

    static class TinItemMattock extends ItemMattock {
        TinItemMattock(int id, Material material) {
            super(id, material);
        }
    }

    static class TinItemBattleAxe extends ItemBattleAxe {
        TinItemBattleAxe(int id, Material material) {
            super(id, material);
        }
    }

    static class TinItemWarHammer extends ItemWarHammer {
        TinItemWarHammer(int id, Material material) {
            super(id, material);
        }
    }

    static class TinItemScythe extends ItemScythe {
        TinItemScythe(int id, Material material) {
            super(id, material);
        }
    }

    static class TinItemHatchet extends ItemHatchet {
        TinItemHatchet(int id, Material material) {
            super(id, material);
        }
    }

    static class TinItemShears extends ItemShears {
        TinItemShears(int id, Material material) {
            super(id, material);
        }
    }

    static class TinItemKnife extends ItemKnife {
        TinItemKnife(int id, Material material) {
            super(id, material);
        }
    }

    static class TinItemHelmet extends ItemHelmet {
        TinItemHelmet(int id, Material material) {
            super(id, material, false);
        }
    }

    static class TinItemCuirass extends ItemCuirass {
        TinItemCuirass(int id, Material material) {
            super(id, material, false);
        }
    }

    static class TinItemLeggings extends ItemLeggings {
        TinItemLeggings(int id, Material material) {
            super(id, material, false);
        }
    }

    static class TinItemBoots extends ItemBoots {
        TinItemBoots(int id, Material material) {
            super(id, material, false);
        }
    }

    // ---- 锁链系列（2026-11-07）----
    // ItemChain / ItemXxx 的构造器都是 protected，跨包只能靠子类暴露。

    static class TinItemChain extends ItemChain {
        TinItemChain(int id, Material material) {
            super(id, material);
        }
    }

    static class TinItemChainHelmet extends ItemHelmet {
        TinItemChainHelmet(int id, Material material, boolean isChainMail) {
            super(id, material, isChainMail);
        }
    }

    static class TinItemChainCuirass extends ItemCuirass {
        TinItemChainCuirass(int id, Material material, boolean isChainMail) {
            super(id, material, isChainMail);
        }
    }

    static class TinItemChainLeggings extends ItemLeggings {
        TinItemChainLeggings(int id, Material material, boolean isChainMail) {
            super(id, material, isChainMail);
        }
    }

    static class TinItemChainBoots extends ItemBoots {
        TinItemChainBoots(int id, Material material, boolean isChainMail) {
            super(id, material, isChainMail);
        }
    }

    /**
     * 锡币。覆写面值与「对应金属粒」，其余（堆叠 64、贴图、经验扣除、
     * {@code SlotCrafting} 的经验门槛、tooltip 经验提示）全部继承 R196 {@link ItemCoin}。
     *
     * <h3>面值 11 是怎么推算出来的（R196 源码 + ITF 反编译双向校验）</h3>
     * <p>R196 {@code ItemCoin.getExperienceValue()}（源码 <b>实读</b>）：
     * <pre>
     *   铜 5 → 银 25 → 金 100 → 远古金属 500 → 秘银 2500 → 精金 10000
     *   （铁<b>没有币</b>；该方法对铁落到 else 分支返回 0，
     *     且 Item.java 只有 ironNugget(702)、没有 coinIron ⇒ 铁币在原版根本不存在）
     * </pre>
     * <p>ITF 如何处理「新金属没有原生币」——{@code net.oilcake.mitelros.mixins.item.ItemCoinMixin}
     * 反编译结果（javap 实证）：
     * <pre>
     *   镍 (durability 8.0)  = 50   = √(25 × 100)      ← 银与金的几何中点
     *   钨 (durability 128)  = 5000 = √(2500 × 10000)  ← 秘银与精金的几何中点
     * </pre>
     * 两个点都<b>精确命中</b>几何中点，这就是 ITF 的插入规则：新金属币取相邻两档的几何中点。
     *
     * <p>锡的落位：本模组锡 durability <b>4.5</b>、quality <b>excellent</b>（与铜/银同档，
     * 低于金的 superb），是<b>贱金属</b>，币价不按「工具强度」而按「金属贵贱」排
     * （反证：ITF 的镍强度 8.0 高于金 4.0，币价却只有 50 &lt; 金 100）。锡紧贴铜之上、
     * 银之下，取 √(5 × 25) = 11.18 → <b>11</b>。
     *
     * <p>于是整条阶梯单调且无空档：
     * <pre>
     *   铜 5 &lt; <b>锡 11</b> &lt; 银 25 &lt; 镍 50(ITF) &lt; 金 100 &lt; 远古 500 &lt; 秘银 2500 &lt; 钨 5000(ITF) &lt; 精金 10000
     * </pre>
     *
     * <p>本模组锡不另开「铁币」：R196 没有、ITF 也把镍放在银与金之间而非铁档，
     * 凭空造铁币会破坏上表的单调性（铁若取 √(100×500)≈224 会高于金）。
     */
    static class TinItemCoin extends ItemCoin {

        /** 面值：11 经验（推算过程见类注释）。 */
        private static final int XP_VALUE = 11;

        TinItemCoin(int id, Material material) {
            super(id, material);
        }

        @Override
        public int getExperienceValue() {
            return XP_VALUE;
        }

        /** 币 ↔ 粒 的对应关系；基类是 if 链，锡会拿到 null 导致配方注册 NPE。 */
        @Override
        public Item getNuggetPeer() {
            return TIN_NUGGET;
        }
    }
}
