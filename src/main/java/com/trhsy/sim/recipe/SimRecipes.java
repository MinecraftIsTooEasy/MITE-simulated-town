package com.trhsy.sim.recipe;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.item.SimItems;
import com.trhsy.sim.registry.SimBlocks;
import net.minecraft.Block;
import net.minecraft.FurnaceRecipes;
import net.minecraft.Item;
import net.minecraft.ItemDye;
import net.minecraft.ItemStack;
import net.xiaoyu233.fml.reload.event.RecipeRegistryEvent;

/**
 * 模拟城市 —— 锡系全套 + <b>全部方块配方</b> + 食物（路线图 T2；方块部分 2026-10-05 补齐）。
 *
 * <h3>格式说明</h3>
 * 沿用原版 {@code CraftingManager} 写法：
 * <ul>
 *   <li>{@code registerShapedRecipe(result, include, "行1","行2",..., '字符', 材料, ...)}</li>
 *   <li>{@code registerShapelessRecipe(result, include, 材料, 材料, ...)}</li>
 * </ul>
 * 第二个参数 {@code include}（{@code include_in_lowest_crafting_difficulty_determination}）
 * 设 {@code true}，保证任意 MITE 合成难度下都可用。
 *
 * <h3>方块配方（2026-10-05 逐条对照原版 {@code assets/sim/recipes/} 补齐）</h3>
 * 原版共 11 个方块配方，本移植此前<b>全部缺失</b>，导致除锡系外所有方块都无法合成
 * （控制箱 / 建筑箱 / 养殖箱 / 采矿箱 / 路径箱 / 标记棒 / 灯箱 / 奶酪块 / 复合砖）。
 * 现按原版 JSON 逐条补齐，仅在"1.12.2 材料 → MITE 等价物"处做平台适配。
 *
 * <h3>1.12.2 → MITE 材料换算（javap 实测，勿凭直觉改）</h3>
 * <table border="1">
 *   <tr><th>原版材料</th><th>MITE 等价物</th><th>依据</th></tr>
 *   <tr><td>{@code minecraft:stick}</td><td>{@link Item#stick}</td><td>javap 确认存在</td></tr>
 *   <tr><td>{@code minecraft:cobblestone}</td><td>{@link Block#cobblestone}</td><td>javap 确认存在</td></tr>
 *   <tr><td>{@code minecraft:stone}</td><td>{@link Block#stone}</td><td>javap 确认存在</td></tr>
 *   <tr><td>{@code minecraft:hardened_clay}</td><td>{@link Block#hardenedClay}</td><td>javap 确认存在</td></tr>
 *   <tr><td>{@code minecraft:crafting_table}</td><td>{@link Block#workbench}</td>
 *       <td><b>MITE 改了名</b>：1.6.4 的 {@code craftingTable} 在 MITE 里叫 {@code workbench}，
 *           {@code Block.craftingTable} <b>不存在</b>。</td></tr>
 *   <tr><td>ore_dict {@code plankWood}（任意木板）</td><td>{@code ItemStack(Block.planks, 1, 0)}</td>
 *       <td><b>MITE 无 {@code Item.plank}</b>：MITE 取消了木板物品，木板是方块
 *           {@link Block#planks}（{@code BlockWood}），靠 metadata 区分树种（0=橡木）。
 *           Forge 的 ore_dict 语义在 MITE 不存在，故固定取 metadata 0。</td></tr>
 *   <tr><td>ore_dict {@code fenceWood}（任意木栅栏）</td><td>{@link Block#fence}</td>
 *       <td>MITE 木栅栏是单一方块，无变体。</td></tr>
 *   <tr><td>ore_dict {@code torch}（任意火把）</td><td>{@code ItemStack(Block.torchWood, 1, 5)}</td>
 *       <td>MITE 火把也是方块 {@code Block.torchWood}；<b>立在地上时 metadata 必须是 5</b>
 *           （源码 {@code BlockTorch.getFaceMountedTo}：1=东 2=西 3=南 4=北 <b>5=顶</b>）。</td></tr>
 *   <tr><td>{@code minecraft:dye} + data</td><td>{@code ItemStack(Item.dyePowder, 1, meta)}</td>
 *       <td>1.12.2 与 1.6.4 的染料 meta 编号一致（{@link ItemDye} 的 16 个常量），
 *           可直接沿用原版 JSON 里的 data 值。</td></tr>
 * </table>
 *
 * <p>其余方块（控制箱 / 灯箱 / 工作箱等）直接以 {@code Block} 实例作材料传入——MITE 的
 * {@code CraftingManager} 原生支持（其自带配方第 64-65 行就是
 * {@code addRecipe(new ItemStack(Block.fence, 2), "###","###",'#',Item.stick)}）。</p>
 */
public final class SimRecipes {

    /** 是否纳入"最低合成难度"——true 表示全难度可用。 */
    private static final boolean INCLUDE = true;

    /** MITE 橡木木板（{@code Block.planks} 的 metadata 0），代替 1.12.2 的 ore_dict {@code plankWood}。 */
    private static ItemStack oakPlanks() {
        return new ItemStack(Block.planks, 1, 0);
    }

    /** MITE 立式木火把（{@code Block.torchWood} metadata 5 = 贴在顶面），代替 ore_dict {@code torch}。 */
    private static ItemStack standingTorch() {
        return new ItemStack(Block.torchWood, 1, 5);
    }

    /** 某色染料。 */
    private static ItemStack dye(int meta) {
        return new ItemStack(Item.dyePowder, 1, meta);
    }

    private SimRecipes() {
    }

    public static void register(RecipeRegistryEvent event) {
        registerTin(event);
        registerTinWorkbench(event);
        registerBlocks(event);
        registerLiving(event);
        registerWindmill(event);
        registerFood(event);
        registerSmelting();

        SimMod.LOGGER.info("[Sim] 已注册配方：锡系 11 合成 + 2 无序；方块 12 组"
                + "（标记棒/建筑箱/养殖箱/采矿箱/路径箱/控制箱/灯箱 8 色/奶酪块/奶酪/复合砖）；"
                + "地毯 16 色；风车 34 条；食物 3 合成 + 1 无序；熔炼 6 条");
    }

    // ------------------------------------------------------------------ 锡系

    private static void registerTin(RecipeRegistryEvent event) {
        Item ingot = SimItems.TIN_INGOT;
        Item nugget = SimItems.TIN_NUGGET;
        Item stick = Item.stick;

        // ---- 锡粒 ⇄ 锡锭 ----
        // 9 锡粒 → 1 锡锭
        event.registerShapedRecipe(new ItemStack(ingot), INCLUDE,
                "XXX", "XXX", "XXX",
                'X', nugget);
        // 1 锡锭 → 9 锡粒
        event.registerShapelessRecipe(new ItemStack(nugget, 9), INCLUDE, ingot);

        // ---- 锡锭 ⇄ 锡块 ----
        // 9 锡锭 → 1 锡块
        event.registerShapedRecipe(new ItemStack(SimBlocks.TIN_BLOCK), INCLUDE,
                "XXX", "XXX", "XXX",
                'X', ingot);
        // 1 锡块 → 9 锡锭
        event.registerShapelessRecipe(new ItemStack(ingot, 9), INCLUDE, SimBlocks.TIN_BLOCK);

        // ---- 锡制工具 ----
        // 镐：XXX / # / #
        event.registerShapedRecipe(new ItemStack(SimItems.TIN_PICKAXE), INCLUDE,
                "XXX", " # ", " # ",
                'X', ingot, '#', stick);
        // 铲：X / # / #（等宽，避免 MITE addRecipe 按"末行宽度×行数"取网格越界）
        event.registerShapedRecipe(new ItemStack(SimItems.TIN_SHOVEL), INCLUDE,
                "X", "#", "#",
                'X', ingot, '#', stick);
        // 斧：XX / X# /  #
        event.registerShapedRecipe(new ItemStack(SimItems.TIN_AXE), INCLUDE,
                "XX", "X#", " #",
                'X', ingot, '#', stick);
        // 锄：XX /  # /  #
        event.registerShapedRecipe(new ItemStack(SimItems.TIN_HOE), INCLUDE,
                "XX", " #", " #",
                'X', ingot, '#', stick);
        // 剑：X / X / #
        event.registerShapedRecipe(new ItemStack(SimItems.TIN_SWORD), INCLUDE,
                "X", "X", "#",
                'X', ingot, '#', stick);

        // ---- 锡制盔甲 ----
        // 头盔：XXX / X X
        event.registerShapedRecipe(new ItemStack(SimItems.TIN_HELMET), INCLUDE,
                "XXX", "X X",
                'X', ingot);
        // 胸甲：X X / XXX / XXX
        event.registerShapedRecipe(new ItemStack(SimItems.TIN_CHESTPLATE), INCLUDE,
                "X X", "XXX", "XXX",
                'X', ingot);
        // 护腿：XXX / X X / X X
        event.registerShapedRecipe(new ItemStack(SimItems.TIN_LEGGINGS), INCLUDE,
                "XXX", "X X", "X X",
                'X', ingot);
        // 靴子：X X / X X
        event.registerShapedRecipe(new ItemStack(SimItems.TIN_BOOTS), INCLUDE,
                "X X", "X X",
                'X', ingot);

        // ---- 锡的 MITE 衍生物（2026-10-05 新增）----
        // MITE 给每种金属配了 10 种工具（源码 RecipesTools 的 tools 表），锡补齐其余 7 种
        // （镐/铲/斧/锄/剑已在上方）。形状逐条取自 MITE `RecipesTools.tools` 的同位置字符串，
        // '?'=锡锭  '/'=木棍  ' '=空，原样照抄不做改动。
        ItemStack ingotStack = new ItemStack(ingot);
        // 镢：??? /  /? /  / 空间
        event.registerShapedRecipe(new ItemStack(SimItems.TIN_MATTOCK), INCLUDE,
                "???", " /?", " / ",
                '?', ingotStack, '/', stick);
        // 战斧：? ? / ?/? /  / 空间
        event.registerShapedRecipe(new ItemStack(SimItems.TIN_BATTLEAXE), INCLUDE,
                "? ?", "?/?", " / ",
                '?', ingotStack, '/', stick);
        // 战锤：??? / ?/? /  / 空间
        event.registerShapedRecipe(new ItemStack(SimItems.TIN_WARHAMMER), INCLUDE,
                "???", "?/?", " / ",
                '?', ingotStack, '/', stick);
        // 镰：/?  /  / ?  /  空间（两个木棍分列两行）
        event.registerShapedRecipe(new ItemStack(SimItems.TIN_SCYTHE), INCLUDE,
                "/? ", "/ ?", "/  ",
                '?', ingotStack, '/', stick);
        // 手斧：/? / / 空间
        event.registerShapedRecipe(new ItemStack(SimItems.TIN_HATCHET), INCLUDE,
                "/?", "/ ",
                '?', ingotStack, '/', stick);
        // 剪： 空格? / ? 空格（一个木棍 + 一个锡锭）
        event.registerShapedRecipe(new ItemStack(SimItems.TIN_SHEARS), INCLUDE,
                " ?", "? ",
                '?', ingotStack);
        // 刀：单件（MITE RecipesMITE 里刀具是"1 块成品 ⇄ 1 工作台"的可逆配方，
        //      基础形态给"1 锡锭"，与 MITE 的 flint/obsidian 刀同构）
        event.registerShapedRecipe(new ItemStack(SimItems.TIN_KNIFE), INCLUDE,
                "?", '?', ingotStack);

        // ---- 锡锁链（2026-11-07，与 fml142 树同步）----
        // 正向：4 锡粒 → 1 锡锁链。形状逐字取自 R196 RecipesMITE.java:14-27
        //   `nugget_based_items`（material=粒，产品=锁链，pattern={" ? ","? ?"," ? "}）。
        event.registerShapedRecipe(new ItemStack(SimItems.TIN_CHAIN), INCLUDE,
                " ? ", "? ?", " ? ",
                '?', nugget);
        // 反向：1 锡锁链 → 4 锡粒。取自 RecipesMITE.java:61-70 `chain_based_items`（quantity=4）。
        event.registerShapelessRecipe(new ItemStack(nugget, 4), INCLUDE, SimItems.TIN_CHAIN);

        // ---- 锡锁链甲 ----
        // 形状逐字取自 R196 RecipesArmor.java:6-30（addHelmet/Cuirass/Leggings/BootsRecipe），
        // 材料由「锭」换成「锁链」，与 MITE 用 Item.chainCopper 合成锁子甲完全同构。
        event.registerShapedRecipe(new ItemStack(SimItems.TIN_CHAIN_HELMET), INCLUDE,
                "XXX", "X X",
                'X', SimItems.TIN_CHAIN);
        event.registerShapedRecipe(new ItemStack(SimItems.TIN_CHAIN_CHESTPLATE), INCLUDE,
                "X X", "XXX", "XXX",
                'X', SimItems.TIN_CHAIN);
        event.registerShapedRecipe(new ItemStack(SimItems.TIN_CHAIN_LEGGINGS), INCLUDE,
                "XXX", "X X", "X X",
                'X', SimItems.TIN_CHAIN);
        event.registerShapedRecipe(new ItemStack(SimItems.TIN_CHAIN_BOOTS), INCLUDE,
                "X X", "X X",
                'X', SimItems.TIN_CHAIN);

        // ---- 锡砧 ----
        // 形状逐字取自 R196 RecipesMITE.java:266-276（六种金属砧共用同一条）：
        //   "III" / " i " / "iii"，I = 金属块，i = 金属锭。
        event.registerShapedRecipe(new ItemStack(SimBlocks.TIN_ANVIL), INCLUDE,
                "III", " i ", "iii",
                'I', SimBlocks.TIN_BLOCK, 'i', ingot);

        // ---- 锡币（2026-11-07，与 fml142 树同步）----
        // 逐字照抄 R196 RecipesMITE.java:387-397 的金属币循环：
        //   for (j = 1..9)  j 枚币 → j 个粒   （R196 的粒:币是 1:1，不是 9:1）
        //   1 个粒 → 1 枚币
        // 经验面值由 ItemCoin 在合成时扣（SlotCrafting / ItemCoin.onCreated），此处无需处理。
        for (int j = 1; j <= 9; j++) {
            event.registerShapelessRecipe(new ItemStack(nugget, j), INCLUDE,
                    new ItemStack(SimItems.TIN_COIN, j));
        }
        event.registerShapelessRecipe(new ItemStack(SimItems.TIN_COIN), INCLUDE, nugget);

    }

    // ------------------------------------------------------------- 锡工作台

    /**
     * 锡工作台配方：**完全沿用 MITE 的标准金属工作台配方，不做任何改动**。
     *
     * <p>MITE 所有金属工作台的配方都是同一条（源码 {@code RecipesMITE.addCraftingRecipes} 第 145-147 行）：
     * <pre>
     *   for (每种原木 plank_subtype = 0..3)
     *       addRecipe(new ItemStack(Block.workbench, 1, i), "IL", "s#",
     *                 'I', 该材质锭, 'L', Item.leather,
     *                 's', Item.stick,  '#', new ItemStack(Block.planks, 1, plank_subtype));
     * </pre>
     * 即 <b>锭 + 皮革 + 木棍 + 木板（4 种原木各一条）</b>，<b>没有"升级链"</b>——
     * 铜工作台不是锡工作台的前置，反之亦然，各档之间是平行关系。
     *
     * <p>本方法<b>手工注册</b>与 MITE 逐字等价的那条标准配方（不调 RIC 的
     * {@code registerSimpleRecipe}——它对模组自建材质会崩，详见方法体内注释）。
     * <b>不要</b>再手工写"铜工作台 + 锡锭 → 锡工作台 → 铁工作台"这种升级链：
     * 那是凭空发明机制，MITE 没有、会让锡系列偏离"铜银金铁之间过渡金属"的定位。</p>
     */
    private static void registerTinWorkbench(RecipeRegistryEvent event) {
        // ⚠ 不能用 RIC 的 `WorkbenchBlock.registerSimpleRecipe(event)`。
        //
        // 根因（2026-10-05 实测崩溃）：该方法内部用
        //     ItemIngot.getMatchingItem(ItemIngot.class, this.material)
        // 作为 'I' 号材料（javap 实证字节码第 3 号数组元素）。而 MITE 的
        // `Item.getMatchingItem`（源码 Item.java:1337）做的是**精确类比较**：
        //     if (item == null || item.getClass() != item_class || !item.hasMaterial(material)) continue;
        // 锡锭的类是我们的 `SimItems.TinItemIngot`（继承 ItemIngot 仅为跨包访问
        // protected 构造器），`getClass()` 自然是 `TinItemIngot` ≠ `ItemIngot`
        // ⇒ 被跳过 ⇒ 返回 null ⇒ MITE `CraftingManager.addRecipe` 走到 else 分支
        // 报 `Invalid recipe component for tile.toolbench.tin.name`，
        // 紧接着 StatList 静态初始化抛 ExceptionInInitializerError ⇒ **游戏直接启动失败**。
        //
        // 这里改为**手工注册与 MITE 逐字等价的那条标准配方**（源码 RecipesMITE:145-147）：
        //     "IL" / "s#"    I=该金属锭  L=皮革  s=木棍  #=木板
        // 4 种原木各一条。配方形状、材料、顺序都与 MITE 自身一致，
        // 只是把 `getMatchingItem(...)` 换成我们确知的 `SimItems.TIN_INGOT`。
        for (int plankSubtype = 0; plankSubtype < 4; plankSubtype++) {
            event.registerShapedRecipe(new ItemStack(SimBlocks.TIN_WORKBENCH), INCLUDE,
                    "IL", "s#",
                    'I', SimItems.TIN_INGOT,
                    'L', Item.leather,
                    's', Item.stick,
                    '#', new ItemStack(Block.planks, 1, plankSubtype));
        }
    }

    // ------------------------------------------------------------- 方块配方

    /**
     * 方块配方（2026-10-05 补齐）。逐条对照原版 {@code assets/sim/recipes/*.json}。
     *
     * <p><b>关于控制箱</b>：原版 {@code block_control_box.json} 的 {@code result} 写的是
     * {@code sim:block_constructor_box}（建筑箱）——这是原版自身的复制粘贴 bug（JSON 的
     * {@code group} 也写着 {@code sim:block_constructor_box}）。本移植<b>按原版照抄</b>，
     * 不擅自"修正"成控制箱：否则既偏离原版，玩家也从正常途径拿不到控制箱
     * （控制箱实际靠蓝图里的 {@code $} 字符落地，这与原版一致）。</p>
     *
     * <p><b>关于养殖/采矿箱的工具：用 MITE 自带铜制（2026-10-05 修正）</b><br>
     * 原版 {@code block_farming_box.json} / {@code block_mining_box.json} 的中间材料是
     * <b>sim 自建的铜锄 / 铜镐</b>（{@code sim:item_copper_hoe} / {@code sim:item_copper_pickaxe}），
     * 另有一套 {@code *1.json} 用锡制。早前本移植误以为"MITE 没有铜制物品"，改用了锡制版——
     * 这与原版不符。MITE 实际上<b>自带完整铜系</b>（源码实证）：
     * <pre>
     *   Item.ingotCopper / Item.copperNugget
     *   Item.pickaxeCopper / Item.shovelCopper / Item.axeCopper / Item.hoeCopper / Item.swordCopper
     *   Item.helmetCopper / Item.plateCopper / Item.legsCopper / Item.bootsCopper
     *   Block.oreCopper / Block.blockCopper
     *   EnumEquipmentMaterial.copper = copper(4.0f, 30, EnumQuality.excellent, "copper")
     * </pre>
     * 且 MITE <b>自带铜的全部合成表</b>（{@code RecipesTools} / {@code RecipesArmor} /
     * {@code RecipesIngots} 均含 copper 列），因此<b>本模组不再重复注册铜装备配方</b>
     * ——重复注册会导致同一产物出现两条配方、且可能被 MITE 的合成难度判定干扰。
     * 本模组只需把工作箱的中间材料指向 MITE 铜，即与原版设计完全一致。</p>
     */
    private static void registerBlocks(RecipeRegistryEvent event) {
        ItemStack planks = oakPlanks();

        // ---- 标记棒：染料(青=data 11) + 木棍 竖排 ----
        // 原版 block_marker.json: " A " / " B " / " B "，A=dye:11（青），B=stick
        event.registerShapedRecipe(new ItemStack(SimBlocks.MARKER), INCLUDE,
                " A ", " B ", " B ",
                'A', dye(ItemDye.LIGHT_BLUE), 'B', Item.stick);

        // ---- 建筑箱：木板 / 合成台 / 圆石 ----
        // 原版 block_constructor_box.json: "AAA"/"CBC"/"CCC"，B=crafting_table → MITE Block.workbench
        event.registerShapedRecipe(new ItemStack(SimBlocks.CONSTRUCTOR_BOX), INCLUDE,
                "AAA", "CBC", "CCC",
                'A', planks, 'B', Block.workbench, 'C', Block.cobblestone);

        // ---- 养殖箱：木板 / 铜锄 / 圆石 ----
        // 原版 block_farming_box.json: "AAA"/"CBC"/"CCC"，B=sim:item_copper_hoe
        // → MITE 铜锄 Item.hoeCopper（材质 Material.copper，与原版同属铜系）
        event.registerShapedRecipe(new ItemStack(SimBlocks.FARMING_BOX), INCLUDE,
                "AAA", "CBC", "CCC",
                'A', planks, 'B', Item.hoeCopper, 'C', Block.cobblestone);

        // ---- 采矿箱：木板 / 铜镐 / 圆石 ----
        // 原版 block_mining_box.json: B=sim:item_copper_pickaxe → MITE Item.pickaxeCopper
        event.registerShapedRecipe(new ItemStack(SimBlocks.MINING_BOX), INCLUDE,
                "AAA", "CBC", "CCC",
                'A', planks, 'B', Item.pickaxeCopper, 'C', Block.cobblestone);

        // ---- 路径箱：木板 / 标记棒 / 圆石 ----
        event.registerShapedRecipe(new ItemStack(SimBlocks.PATH_BOX), INCLUDE,
                "AAA", "CBC", "CCC",
                'A', planks, 'B', SimBlocks.MARKER, 'C', Block.cobblestone);

        // ---- 控制箱：照抄原版，产出是建筑箱（见方法注释）----
        event.registerShapedRecipe(new ItemStack(SimBlocks.CONSTRUCTOR_BOX), INCLUDE,
                "AAA", "CBC", "CCC",
                'A', planks, 'B', SimBlocks.CONSTRUCTOR_BOX, 'C', Block.cobblestone);

        // ---- 灯箱：4 个立式火把（2×2）----
        // 原版 block_light_box.json: "AA "/"AA "/"   "，A=ore_dict torch → MITE Block.torchWood meta 5
        event.registerShapedRecipe(new ItemStack(SimBlocks.LIGHT_BOX, 1, 0), INCLUDE,
                "AA", "AA", "  ",
                'A', standingTorch());

        // ---- 灯箱 8 色变体：白灯箱 + 染料 → 8 个对应色 ----
        // 原版 block_light_box1..6.json: "AAA"/"ABA"/"AAA"，产出 8 个对应 meta。
        // meta↔染料对照（逐条读原版 JSON 得出，勿凭直觉改）：
        //   1 RED=1  2 ORANGE=14  3 YELLOW=11  4 GREEN=10  5 BLUE=5  6 PURPLE=12
        ItemStack whiteLight = new ItemStack(SimBlocks.LIGHT_BOX, 8, 0);
        int[][] variants = {
                {1, ItemDye.RED},
                {2, ItemDye.ORANGE},
                {3, ItemDye.YELLOW},
                {4, ItemDye.GREEN},
                {5, ItemDye.BLUE},
                {6, ItemDye.PURPLE},
        };
        for (int[] v : variants) {
            event.registerShapedRecipe(new ItemStack(SimBlocks.LIGHT_BOX, 8, v[0]), INCLUDE,
                    "AAA", "ABA", "AAA",
                    'A', whiteLight, 'B', dye(v[1]));
        }
        // 彩色灯箱(7)：红/橙/黄/绿/蓝/紫 六色染料围一圈
        // 原版 block_light_box7.json pattern 为 "BCD"/"EAF"/" G "（G 是空格 = 不放材料），
        // 故 3×3 只有 7 格有料，产出 1 个。
        event.registerShapedRecipe(new ItemStack(SimBlocks.LIGHT_BOX, 1, 7), INCLUDE,
                "BCD", "EAF", "   ",
                'B', dye(ItemDye.RED), 'C', dye(ItemDye.ORANGE), 'D', dye(ItemDye.YELLOW),
                'E', dye(ItemDye.GREEN), 'A', dye(ItemDye.BLUE), 'F', dye(ItemDye.PURPLE));

        // ---- 奶酪块 ⇄ 奶酪（互相转换，与原版一致）----
        // 原版 block_cheese.json: 9 奶酪 → 1 奶酪块
        // 奶酪用 MITE 自带的 Item.cheese（早期误建了自造奶酪，与 MITE 重复，已删）
        event.registerShapedRecipe(new ItemStack(SimBlocks.CHEESE_BLOCK), INCLUDE,
                "AAA", "AAA", "AAA",
                'A', CHEESE);
        // 原版 food_cheese.json: 1 奶酪块 → 9 奶酪
        event.registerShapelessRecipe(new ItemStack(CHEESE, 9), INCLUDE,
                SimBlocks.CHEESE_BLOCK);

        // ---- 复合砖：陶砖(上下左右) / 石头(四角) / 木栅栏(上下左右)----
        // 原版 block_composite_brick.json: "ABA"/"BCB"/"ABA"
        // A=hardened_clay B=stone C=ore_dict fenceWood
        event.registerShapedRecipe(new ItemStack(SimBlocks.COMPOSITE_BRICK), INCLUDE,
                "ABA", "BCB", "ABA",
                'A', Block.hardenedClay, 'B', Block.stone, 'C', Block.fence);
    }

    /** MITE 自带奶酪（早期误建了自造奶酪，与 MITE 重复，见下方说明）。 */
    private static final net.minecraft.Item CHEESE = Item.cheese;

    // ------------------------------------------------------------------ 16 色地毯

    /**
     * 原版 {@code block_living*.json} 的 16 色地毯（lang：{@code tile.livingBlock.*.name=*色地毯}）。
     *
     * <p>原版 {@code BlockLiving} 是 1/16 高、需下方支撑、不遮挡光线的薄方块，
     * 与 MITE 原生 {@link Block#carpet}（16 色）功能与元数据顺序完全一致；
     * 主树蓝图映射 {@code BlueprintRegistry:60} 已把 {@code sim:block_living} 指向
     * {@code Block.carpet}（制糖厂蓝图 J 字符用到），此处仅补齐原版 16 条合成配方：
     * 3 个同色羊毛横排 → 6 个对应色地毯。</p>
     */
    private static void registerLiving(RecipeRegistryEvent event) {
        for (int meta = 0; meta < 16; meta++) {
            event.registerShapedRecipe(new ItemStack(Block.carpet, 6, meta), INCLUDE,
                    "AAA",
                    'A', new ItemStack(Block.cloth, 1, meta));
        }
    }

    /**
     * 原版 {@code assets/sim/recipes/item_windmill_*} + {@code block_windmill} 共 34 条：
     * 底座 1（7 复合砖）、叶片 16 色（3 同色羊毛 + 3 木棍）、帆 16 色（4 同色叶片 + 1 木板）、
     * 风车本体 1（帆在上 + 底座在下）。逐条对齐原版 JSON。
     */
    private static void registerWindmill(RecipeRegistryEvent event) {
        // item_windmill_base：7 个复合砖（上 1 + 中 3 + 下 3）
        event.registerShapedRecipe(new ItemStack(SimItems.WINDMILL_BASE), INCLUDE,
                " A ", "AAA", "AAA",
                'A', new ItemStack(SimBlocks.COMPOSITE_BRICK));
        for (int meta = 0; meta < 16; meta++) {
            // item_windmill_vane<0..15>：3 同色羊毛 + 3 木棍
            event.registerShapedRecipe(new ItemStack(SimItems.WINDMILL_VANE, 1, meta), INCLUDE,
                    "AAA", "BBB",
                    'A', new ItemStack(Block.cloth, 1, meta),
                    'B', Item.stick);
            // item_windmill_sails<0..15>：4 同色叶片 + 1 木板
            event.registerShapedRecipe(new ItemStack(SimItems.WINDMILL_SAILS, 1, meta), INCLUDE,
                    " A ", "ABA", " A ",
                    'A', new ItemStack(SimItems.WINDMILL_VANE, 1, meta),
                    'B', oakPlanks());
        }
        // block_windmill：帆在上 + 底座在下
        event.registerShapedRecipe(new ItemStack(SimBlocks.WINDMILL), INCLUDE,
                "A  ", "B  ",
                'A', SimItems.WINDMILL_SAILS,
                'B', SimItems.WINDMILL_BASE);
    }

    // ------------------------------------------------------------------ 食物

    private static void registerFood(RecipeRegistryEvent event) {
        // 汉堡：面包 + 熟牛肉，竖排夹心
        event.registerShapedRecipe(new ItemStack(SimItems.HAMBURGER), INCLUDE,
                "B", "M", "B",
                'B', Item.bread, 'M', Item.beefCooked);
        // 芝士汉堡：汉堡 + 奶酪
        event.registerShapedRecipe(new ItemStack(SimItems.CHEESEBURGER), INCLUDE,
                "H", "C", "H",
                'H', SimItems.HAMBURGER, 'C', CHEESE);
        // 薯条：1 土豆 → 2 薯条（切分）
        event.registerShapelessRecipe(new ItemStack(SimItems.FRIES, 2), INCLUDE, Item.potato);
        // 啤酒：小麦 + 糖 → 1 啤酒（提神饮品）
        event.registerShapedRecipe(new ItemStack(SimItems.BEER), INCLUDE,
                "S", "W",
                'S', Item.sugar, 'W', Item.wheat);
    }

    // ------------------------------------------------------------------ 熔炼

    /**
     * 原版 {@code loader/CraftingLoader.registerSmelting():14-25} 的 6 条熔炼配方。
     *
     * <p>铜系与金/铁粒在 MITE 1.6.4 已由游戏本体提供（{@code Block.oreCopper}、
     * {@code Item.ingotCopper}、{@code Item.copperNugget}、{@code Item.goldNugget}、
     * {@code Item.ironNugget}），因此不重复注册铜物品，只补齐熔炼链。</p>
     */
    private static void registerSmelting() {
        FurnaceRecipes.smelting().addSmelting(SimBlocks.TIN_ORE.blockID, new ItemStack(SimItems.TIN_INGOT, 2));
        FurnaceRecipes.smelting().addSmelting(Block.oreCopper.blockID, new ItemStack(Item.ingotCopper, 2));
        FurnaceRecipes.smelting().addSmelting(Item.goldNugget.itemID, new ItemStack(Item.ingotGold));
        FurnaceRecipes.smelting().addSmelting(Item.ironNugget.itemID, new ItemStack(Item.ingotIron));
        FurnaceRecipes.smelting().addSmelting(SimItems.TIN_NUGGET.itemID, new ItemStack(SimItems.TIN_INGOT));
        FurnaceRecipes.smelting().addSmelting(Item.copperNugget.itemID, new ItemStack(Item.ingotCopper));
    }
}
