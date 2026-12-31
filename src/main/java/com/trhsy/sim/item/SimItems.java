package com.trhsy.sim.item;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.creativetab.SimCreativeTabs;
import com.trhsy.sim.material.SimMaterials;
import net.minecraft.Item;
import net.minecraft.ItemAxe;
import net.minecraft.ItemBucketMilk;
import net.minecraft.ItemBattleAxe;
import net.minecraft.ItemFood;
import net.minecraft.ItemBoots;
import net.minecraft.ItemChain;
import net.minecraft.ItemCoin;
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
import net.minecraft.Potion;
import net.xiaoyu233.fml.reload.event.ItemRegistryEvent;
import net.xiaoyu233.fml.reload.utils.IdUtil;

/**
 * 模拟城市 —— 锡系物品全套 + 食物（T4，忠实移植原版 {@code com.trhsy.sim.item}）。
 *
 * <h3>翻译关键点（本次修复）</h3>
 * MITE 1.6.4 里物品显示名查找键为 {@code item.<unlocalizedName>.name}（已对照原版
 * {@code zh_cn.lang} 确认，例如 {@code item.tinPickaxe.name}）。FML 的
 * {@code ItemRegistryEvent.register} 第三参（注册名）<b>不会</b>自动设为 unlocalizedName，
 * 因此每个物品都必须显式 {@code setUnlocalizedName(...)}，否则回退成 {@code item.<数字>.name} 而显示未翻译。
 *
 * <h3>内部子类存在理由</h3>
 * MITE 的 {@code ItemIngot}/{@code ItemNugget}/{@code ItemTool}/{@code ItemArmor} 构造器是
 * protected，跨包只能继承。参考实现 FutureMITE 同写法。
 *
 * <h3>贴图</h3>
 * 直接复用原版模拟城市 jar 内的贴图（汉堡/芝士汉堡/奶酪/薯条来自原版；啤酒为自制占位），
 * 按 MITE 约定放在 {@code assets/sim/textures/items/<ingots|nuggets|tools|armor|food>/...}。
 */
public final class SimItems {

    private static final Material TIN = SimMaterials.TIN;

    public static final ItemIngot TIN_INGOT = (ItemIngot) new TinItemIngot(IdUtil.getNextItemID(), TIN).setUnlocalizedName("tinIngot");
    public static final ItemNugget TIN_NUGGET = (ItemNugget) new TinItemNugget(IdUtil.getNextItemID(), TIN).setUnlocalizedName("tinNugget");

    public static final ItemPickaxe TIN_PICKAXE = (ItemPickaxe) new TinItemPickaxe(IdUtil.getNextItemID(), TIN).setUnlocalizedName("tinPickaxe");
    public static final ItemShovel TIN_SHOVEL = (ItemShovel) new TinItemShovel(IdUtil.getNextItemID(), TIN).setUnlocalizedName("tinShovel");
    public static final ItemAxe TIN_AXE = (ItemAxe) new TinItemAxe(IdUtil.getNextItemID(), TIN).setUnlocalizedName("tinAxe");
    public static final ItemHoe TIN_HOE = (ItemHoe) new TinItemHoe(IdUtil.getNextItemID(), TIN).setUnlocalizedName("tinHoe");
    public static final ItemSword TIN_SWORD = (ItemSword) new TinItemSword(IdUtil.getNextItemID(), TIN).setUnlocalizedName("tinSword");

    // ---- 锡的 MITE 衍生物（2026-10-05 新增）----
    // MITE 给每种金属配了 10 种工具（源码 RecipesTools 的 tools 表，按列顺序）：
    //   镐 pickaxe / 铲 shovel / 斧 axe / 锄 hoe / 镢 mattock
    //   / 战斧 battleAxe / 战锤 warHammer / 镰 scythe / 手斧 hatchet / 剪 shears
    // 铜/银/金/铁/秘银/精金/远古金属都有全套；锡是本模组新增金属，同样补齐衍生工具。
    // 贴图路径由 ItemTool 构造器按 "tools/" + material.name + "_" + getToolType() 拼出，
    //   ⇒ 锡 = assets/sim/textures/items/tools/tin_mattock.png 等（见下方资源说明）。
    public static final ItemMattock TIN_MATTOCK = (ItemMattock) new TinItemMattock(IdUtil.getNextItemID(), TIN).setUnlocalizedName("tinMattock");
    public static final ItemBattleAxe TIN_BATTLEAXE = (ItemBattleAxe) new TinItemBattleAxe(IdUtil.getNextItemID(), TIN).setUnlocalizedName("tinBattleAxe");
    public static final ItemWarHammer TIN_WARHAMMER = (ItemWarHammer) new TinItemWarHammer(IdUtil.getNextItemID(), TIN).setUnlocalizedName("tinWarHammer");
    public static final ItemScythe TIN_SCYTHE = (ItemScythe) new TinItemScythe(IdUtil.getNextItemID(), TIN).setUnlocalizedName("tinScythe");
    public static final ItemHatchet TIN_HATCHET = (ItemHatchet) new TinItemHatchet(IdUtil.getNextItemID(), TIN).setUnlocalizedName("tinHatchet");
    public static final ItemShears TIN_SHEARS = (ItemShears) new TinItemShears(IdUtil.getNextItemID(), TIN).setUnlocalizedName("tinShears");
    public static final ItemKnife TIN_KNIFE = (ItemKnife) new TinItemKnife(IdUtil.getNextItemID(), TIN).setUnlocalizedName("tinKnife");

    public static final ItemHelmet TIN_HELMET = (ItemHelmet) new TinItemHelmet(IdUtil.getNextItemID(), TIN).setUnlocalizedName("tinHelmet");
    public static final ItemCuirass TIN_CHESTPLATE = (ItemCuirass) new TinItemCuirass(IdUtil.getNextItemID(), TIN).setUnlocalizedName("tinChestplate");
    public static final ItemLeggings TIN_LEGGINGS = (ItemLeggings) new TinItemLeggings(IdUtil.getNextItemID(), TIN).setUnlocalizedName("tinLeggings");
    public static final ItemBoots TIN_BOOTS = (ItemBoots) new TinItemBoots(IdUtil.getNextItemID(), TIN).setUnlocalizedName("tinBoots");

    // ---- 锡锁链与锡锁链甲（2026-11-07，与 fml142 树同步）----
    // ItemChain 的贴图由构造器按 "chains/" + material.name 拼（R196 ItemChain.java 实证），
    // 因此链图标 = assets/sim/textures/items/chains/tin.png；
    // ItemArmor(material, is_chain_mail=true) 拼 "armor/" + material.name + "_chainmail_" + type，
    // 模型层拼 "models/armor/" + material.name + "_chainmail_layer_" + n。
    public static final ItemChain TIN_CHAIN = (ItemChain) new TinItemChain(IdUtil.getNextItemID(), TIN).setUnlocalizedName("tinChain");
    public static final ItemHelmet TIN_CHAIN_HELMET = (ItemHelmet) new TinItemChainHelmet(IdUtil.getNextItemID(), TIN, true).setUnlocalizedName("tinChainHelmet");
    public static final ItemCuirass TIN_CHAIN_CHESTPLATE = (ItemCuirass) new TinItemChainCuirass(IdUtil.getNextItemID(), TIN, true).setUnlocalizedName("tinChainChestplate");
    public static final ItemLeggings TIN_CHAIN_LEGGINGS = (ItemLeggings) new TinItemChainLeggings(IdUtil.getNextItemID(), TIN, true).setUnlocalizedName("tinChainLeggings");
    public static final ItemBoots TIN_CHAIN_BOOTS = (ItemBoots) new TinItemChainBoots(IdUtil.getNextItemID(), TIN, true).setUnlocalizedName("tinChainBoots");

    /** 锡币（面值 11 = √(5×25)，R196 阶梯 铜5 &lt; 锡11 &lt; 银25 &lt; 金100）。 */
    public static final ItemCoin TIN_COIN = (ItemCoin) new TinItemCoin(IdUtil.getNextItemID(), TIN).setUnlocalizedName("tinCoin");

    /** 模拟城市启动卷轴——城市玩法的开关（对应原版 {@code ItemSimULoader}，其内部已 setUnlocalizedName）。 */
    public static final Item SIM_U_LOADER = new ItemSimULoader(IdUtil.getNextItemID());

    // ---- 食物（忠实对照原版 simulated-1.12.2 的 food 包）----
    // 原版：Burger/Cheeseburger/Cheese/Fries 均为 ItemFood(6, 0.6F, false)；Drink 为啤酒(ItemDrink)。
    // MITE 1.6.4 的 ItemFood 构造器为 (id, Material, satiation, nutrition, 蛋白质, 必需脂肪, 植物营养素, 贴图名)。
    // 下方 satiation/nutrition 按 MITE 尺度估值（面包 8/2、烤土豆 6/2 为锚），非原版 sim 源码值，待游戏内校准。
    // 啤酒：原版 ItemDrink:33-45 喝下给速度药水 200tick(Potion id 1)、饱和 2/0.2F，用完返回空瓶。
    // 药水用 ItemFood.setPotionEffect(id=1, 10秒, 0级, 100%) 等价实现，
    // 由 MITE 的 ItemFood.onEaten(:57-63) 自动 addPotionEffect(new PotionEffect(id, 10*20, 0))；
    // 空瓶由覆盖 getItemProducedOnItemUseFinish() 返回 DRINK_EMPTY 实现（见下方）。
    //
    // **奶酪已改用 MITE 自带的 `Item.cheese`（2026-10-05 修正）**：早期误以为 MITE 没有奶酪，
    // 自造了一个 `SimItems.CHEESE`（ItemFood + Material.milk）——与 MITE 重复。
    // javap 实证 MITE 自带：`Item.cheese = new ItemFood(927, Material.cheese, 3, 3, true, false, false, "cheese")`，
    // 且自带配方（4 碗奶 → 1 奶酪，难度 6400，技能 BREWING，见 RecipesMITE:71），
    // 旧版矿井战利品表也刷奶酪（StructureMineshaftPieces:20）。故删掉自造奶酪，
    // 奶酪块 ⇄ 奶酪的互转配方改用 MITE 奶酪（见 SimRecipes.CHEESE）。
    public static final ItemFood HAMBURGER = (ItemFood) new ItemFood(IdUtil.getNextItemID(), Material.bread, 8, 5, true, true, true, "hamburger").setUnlocalizedName("foodBurger");
    public static final ItemFood CHEESEBURGER = (ItemFood) new ItemFood(IdUtil.getNextItemID(), Material.bread, 10, 6, true, true, true, "cheeseburger").setUnlocalizedName("foodCheeseburger");
    public static final ItemFood FRIES = (ItemFood) new ItemFood(IdUtil.getNextItemID(), Material.vegetable, 6, 3, false, false, true, "fries").setUnlocalizedName("foodFries");
    // 原版 ItemDrink:33-45：喝下给速度药水 200 tick、饱和 2/0.2F，用完返回空酒瓶（itemDrinkEmpty）。
    // MITE 1.6.4 的 Item.onItemUseFinish 会调用 getItemProducedOnItemUseFinish() 替换手持物，
    // 故这里覆盖该方法返回 DRINK_EMPTY，忠实实现"喝完返回空瓶"（早期误判 MITE 做不到，已修正）。
    public static final ItemFood BEER = (ItemFood) new ItemFood(IdUtil.getNextItemID(), Material.fruit, 2, 1, false, false, true, "beer") {
        @Override
        public net.minecraft.Item getItemProducedOnItemUseFinish() {
            return DRINK_EMPTY;
        }

        @Override
        public void addInformation(net.minecraft.ItemStack stack, net.minecraft.EntityPlayer player,
                                   java.util.List list, boolean advanced, net.minecraft.Slot slot) {
            try {
                list.add(net.minecraft.I18n.getString("container.sim.items_drink"));
            } catch (Throwable ignored) {
                // 客户端语言未加载时静默跳过
            }
            super.addInformation(stack, player, list, advanced, slot);
        }
    }
            .setPotionEffect(Potion.moveSpeed.id, 10, 0, 1.0F) // 速度药水 10 秒 = 200 tick（原版 ItemDrink:36）
            .setUnlocalizedName("drinkBeer");

    // ---- 牛奶桶与空酒瓶（忠实对照原版 ItemBucketMilk / ItemDrinkEmpty）----
    /** 牛奶桶复用 MITE 原生铁奶桶（{@code Item.bucketIronMilk}），右键行为由 mixin/ItemBucketMilkMixin 覆盖。 */
    public static final ItemBucketMilk BUCKET_MILK = net.minecraft.Item.bucketIronMilk;
    public static final ItemDrinkEmpty DRINK_EMPTY = new ItemDrinkEmpty(IdUtil.getNextItemID());

    // ---- 风车三部件（忠实对照原版 ItemWindmillBase / Sails / Vane）----
    public static final ItemWindmillPart WINDMILL_BASE =
            new ItemWindmillPart(IdUtil.getNextItemID(), ItemWindmillPart.BASE, "windmillBase");
    public static final ItemWindmillPart WINDMILL_SAILS =
            new ItemWindmillSails(IdUtil.getNextItemID(), "windmillSails");
    public static final ItemWindmillPart WINDMILL_VANE =
            new ItemWindmillVane(IdUtil.getNextItemID(), "windmillVane");

    private SimItems() {
    }

    /** 注册全部物品。由 {@code ItemRegistryEvent} 触发。 */
    public static void registerItems(ItemRegistryEvent event) {
        event.register(SimMod.MOD_ID, "sim:ingots/tin", "tinIngot", TIN_INGOT, SimCreativeTabs.TAB);
        event.register(SimMod.MOD_ID, "sim:nuggets/tin", "tinNugget", TIN_NUGGET, SimCreativeTabs.TAB);

        event.register(SimMod.MOD_ID, "sim:tools/tin_pickaxe", "tinPickaxe", TIN_PICKAXE, SimCreativeTabs.TAB);
        event.register(SimMod.MOD_ID, "sim:tools/tin_shovel", "tinShovel", TIN_SHOVEL, SimCreativeTabs.TAB);
        event.register(SimMod.MOD_ID, "sim:tools/tin_axe", "tinAxe", TIN_AXE, SimCreativeTabs.TAB);
        event.register(SimMod.MOD_ID, "sim:tools/tin_hoe", "tinHoe", TIN_HOE, SimCreativeTabs.TAB);
        event.register(SimMod.MOD_ID, "sim:tools/tin_sword", "tinSword", TIN_SWORD, SimCreativeTabs.TAB);

        event.register(SimMod.MOD_ID, "sim:armor/tin_helmet", "tinHelmet", TIN_HELMET, SimCreativeTabs.TAB);
        event.register(SimMod.MOD_ID, "sim:armor/tin_chestplate", "tinChestplate", TIN_CHESTPLATE, SimCreativeTabs.TAB);
        event.register(SimMod.MOD_ID, "sim:armor/tin_leggings", "tinLeggings", TIN_LEGGINGS, SimCreativeTabs.TAB);
        event.register(SimMod.MOD_ID, "sim:armor/tin_boots", "tinBoots", TIN_BOOTS, SimCreativeTabs.TAB);

        // 锡锁链 + 锁链甲 + 锡币（2026-11-07，与 fml142 树同步）
        event.register(SimMod.MOD_ID, "sim:chains/tin", "tinChain", TIN_CHAIN, SimCreativeTabs.TAB);
        event.register(SimMod.MOD_ID, "sim:armor/tin_chainmail_helmet", "tinChainHelmet", TIN_CHAIN_HELMET, SimCreativeTabs.TAB);
        event.register(SimMod.MOD_ID, "sim:armor/tin_chainmail_chestplate", "tinChainChestplate", TIN_CHAIN_CHESTPLATE, SimCreativeTabs.TAB);
        event.register(SimMod.MOD_ID, "sim:armor/tin_chainmail_leggings", "tinChainLeggings", TIN_CHAIN_LEGGINGS, SimCreativeTabs.TAB);
        event.register(SimMod.MOD_ID, "sim:armor/tin_chainmail_boots", "tinChainBoots", TIN_CHAIN_BOOTS, SimCreativeTabs.TAB);
        event.register(SimMod.MOD_ID, "sim:coins/tin", "tinCoin", TIN_COIN, SimCreativeTabs.TAB);

        // 锡的 MITE 衍生物（镢/战斧/战锤/镰/手斧/剪/刀）——补齐 MITE 给每种金属的 10 件工具套
        event.register(SimMod.MOD_ID, "sim:tools/tin_mattock", "tinMattock", TIN_MATTOCK, SimCreativeTabs.TAB);
        event.register(SimMod.MOD_ID, "sim:tools/tin_battle_axe", "tinBattleAxe", TIN_BATTLEAXE, SimCreativeTabs.TAB);
        event.register(SimMod.MOD_ID, "sim:tools/tin_war_hammer", "tinWarHammer", TIN_WARHAMMER, SimCreativeTabs.TAB);
        event.register(SimMod.MOD_ID, "sim:tools/tin_scythe", "tinScythe", TIN_SCYTHE, SimCreativeTabs.TAB);
        event.register(SimMod.MOD_ID, "sim:tools/tin_hatchet", "tinHatchet", TIN_HATCHET, SimCreativeTabs.TAB);
        event.register(SimMod.MOD_ID, "sim:tools/tin_shears", "tinShears", TIN_SHEARS, SimCreativeTabs.TAB);
        event.register(SimMod.MOD_ID, "sim:tools/tin_knife", "tinKnife", TIN_KNIFE, SimCreativeTabs.TAB);

        // 城市玩法开关
        event.register(SimMod.MOD_ID, "sim:sim_u_loader", "simReel", SIM_U_LOADER, SimCreativeTabs.TAB);

        // 食物（T4）——注意不含奶酪：奶酪用 MITE 自带的 Item.cheese
        event.register(SimMod.MOD_ID, "sim:food/hamburger", "foodBurger", HAMBURGER, SimCreativeTabs.TAB);
        event.register(SimMod.MOD_ID, "sim:food/cheeseburger", "foodCheeseburger", CHEESEBURGER, SimCreativeTabs.TAB);
        event.register(SimMod.MOD_ID, "sim:food/fries", "foodFries", FRIES, SimCreativeTabs.TAB);
        event.register(SimMod.MOD_ID, "sim:food/beer", "drinkBeer", BEER, SimCreativeTabs.TAB);
        // MITE 物品图集 basePath 已是 "textures/items"，贴图路径不能再带 items/ 段
        event.register(SimMod.MOD_ID, "sim:drinkbeerempty", "drinkBeerEmpty", DRINK_EMPTY, SimCreativeTabs.TAB);

        // 风车三部件（16 色帆/叶片由 ItemWindmillPart.registerIcons 自注册）
        event.register(SimMod.MOD_ID, "sim:windmill_base", "windmillBase", WINDMILL_BASE, SimCreativeTabs.TAB);
        event.register(SimMod.MOD_ID, "sim:sails/windmill_sails0", "windmillSails", WINDMILL_SAILS, SimCreativeTabs.TAB);
        event.register(SimMod.MOD_ID, "sim:vane/windmill_vane0", "windmillVane", WINDMILL_VANE, SimCreativeTabs.TAB);

        SimMod.LOGGER.info("[Sim] 已注册 11 个锡系物品 + 7 个锡衍生物 + 5 个锡新物品（锁链/锁链甲×4/锡币）+ 启动卷轴 + 4 个食物（奶酪用 MITE 自带）");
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

    // ---- 锡衍生物的内部子类（理由同上：跨包访问 protected 构造器）----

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

    // ---- 锁链系列（2026-11-07，与 fml142 树同步）----
    // ItemChain / ItemArmor 的构造器都是 protected，跨包只能靠子类暴露。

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
     * {@code SlotCrafting} 的经验门槛）全部继承 R196 {@link ItemCoin}。
     *
     * <p>面值 11：R196 {@code ItemCoin.getExperienceValue()} 实测 铜5/银25/金100/远古500/秘银2500/精金10000，
     * 铁无币（落 else 返回 0）。ITF 加新金属币的规则反编译实证为「取相邻两档几何中点」
     * （镍 50=√(25×100)、钨 5000=√(2500×10000)）。锡紧贴铜之上、银之下 ⇒ √(5×25)=11.18 → <b>11</b>，
     * 阶梯 铜5 &lt; 锡11 &lt; 银25 &lt; 镍50 &lt; 金100 &lt; 远古500 &lt; 秘银2500 &lt; 钨5000 &lt; 精金10000 单调无空档。
     *
     * <p><b>必须覆写这两个方法</b>：不覆写 {@code getExperienceValue()} 时基类对锡落到 else 返回 0
     * （合成白嫖经验）；不覆写 {@code getNuggetPeer()} 时返回 null，注册「粒⇄币」配方会因
     * {@code new ItemStack(null)} 抛 NPE。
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
