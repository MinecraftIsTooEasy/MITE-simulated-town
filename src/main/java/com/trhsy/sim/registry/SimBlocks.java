package com.trhsy.sim.registry;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.block.BlockCheese;
import com.trhsy.sim.block.BlockCompositeBrick;
import com.trhsy.sim.block.BlockConstructorBox;
import com.trhsy.sim.block.BlockControlBox;
import com.trhsy.sim.block.BlockFarmingBox;
import com.trhsy.sim.block.BlockLightBox;
import com.trhsy.sim.block.BlockMarker;
import com.trhsy.sim.block.BlockMiningBox;
import com.trhsy.sim.block.BlockPathBox;
import com.trhsy.sim.block.BlockSpecial;
import com.trhsy.sim.block.BlockTinAnvil;
import com.trhsy.sim.block.BlockTinBlock;
import com.trhsy.sim.block.BlockTinOre;
import com.trhsy.sim.block.BlockTinWorkbench;
import com.trhsy.sim.creativetab.SimCreativeTabs;
import com.trhsy.sim.material.SimMaterials;
import net.minecraft.Block;
import net.minecraft.IBlockWithSubtypes;
import net.minecraft.ItemAnvilBlock;
import net.minecraft.ItemMultiTextureTile;
import net.xiaoyu233.fml.api.block.IBlock;
import net.xiaoyu233.fml.api.item.IItem;
import net.xiaoyu233.fml.reload.event.ItemRegistryEvent;
import net.xiaoyu233.fml.reload.utils.IdUtil;

/**
 * 方块声明与注册。
 *
 * <p>1.6.4 的方块在**构造时**就写进了 {@code Block.blocksList[id]}，所以不需要额外的方块注册事件
 * （FutureMITE 1.1.1 也没有用 {@code BlockRegistryEvent}）。
 * 这里要做的是：分配 id → 构造 → 通过 {@link ItemRegistryEvent#registerItemBlock} 绑定物品形态。
 */
public final class SimBlocks {

    /** 复合砖 */
    public static final Block COMPOSITE_BRICK = new BlockCompositeBrick(IdUtil.getNextBlockID());
    /** 奶酪块 */
    public static final Block CHEESE_BLOCK = new BlockCheese(IdUtil.getNextBlockID());
    /** 控制箱（建筑蓝图里的 {@code $}） */
    public static final Block CONTROL_BOX = new BlockControlBox(IdUtil.getNextBlockID());
    /** 灯箱 */
    public static final Block LIGHT_BOX = new BlockLightBox(IdUtil.getNextBlockID());
    /** 锡矿石（世界生成见 mixin：BiomeDecoratorMixin + WorldGenMinableMixin） */
    public static final Block TIN_ORE = new BlockTinOre(IdUtil.getNextBlockID());
    /** 锡块 */
    public static final Block TIN_BLOCK = new BlockTinBlock(IdUtil.getNextBlockID());
    /**
     * 锡砧（2026-11-07，与 fml142 树同步）。
     *
     * <p>耐久 = {@code 1600 × 31 × durability} = 223,200，落在铜砧 198,400 与铁砧 396,800 之间；
     * 修复等级限制由 {@code ContainerRepair} 用 {@code metal_type.durability} 自动判定
     * （锡砧能修 ≤ 4.5 的：铜/银/金/锡；不能修铁 8.0 及以上）。详见 {@link BlockTinAnvil}。</p>
     */
    public static final BlockTinAnvil TIN_ANVIL = new BlockTinAnvil(IdUtil.getNextBlockID());
    /**
     * 锡工作台（RIC {@code WorkbenchBlock} 单档方块；等级 = 锡材质 durability 4.5）。
     *
     * <p>声明为 {@link BlockTinWorkbench} 而非 {@link Block}，以便调用
     * {@code registerSimpleRecipe(RecipeRegistryEvent)}——那是 RIC 提供的
     * "按 MITE 标准金属工作台配方自动注册"入口（锭 + 皮革 + 木棍 + 4 种木板）。</p>
     */
    public static final BlockTinWorkbench TIN_WORKBENCH = new BlockTinWorkbench(IdUtil.getNextBlockID(), SimMaterials.TIN);

    // ---- 工作箱（建筑/养殖/采矿/路径）----
    /** 建筑箱：建筑系统的锚点 */
    public static final Block CONSTRUCTOR_BOX = new BlockConstructorBox(IdUtil.getNextBlockID());
    /** 养殖箱 */
    public static final Block FARMING_BOX = new BlockFarmingBox(IdUtil.getNextBlockID());
    /** 采矿箱 */
    public static final Block MINING_BOX = new BlockMiningBox(IdUtil.getNextBlockID());
    /** 路径箱 */
    public static final Block PATH_BOX = new BlockPathBox(IdUtil.getNextBlockID());
    /**
     * 气体占位方块（蓝图字符 {@code 0}~{@code 9} 的映射目标；对应原版 {@code BlockSpecial}）。
     *
     * <p><b>刻意不注册物品形态</b>（2026-10-05）：建造循环一律把它当空气处理
     * （{@code BuildJob}/{@code BuildingPlacer} 里都是 {@code setBlockToAir}），
     * 它永远不出现在玩家世界里，只是个蓝图内部的占位标记。
     * 原版 1.12.2 会给它注册物品形态，那是历史包袱（不可见的方块 + 物品 = 一个
     * 永远放不出来的图标）。玩家若需要清理残留，可用 {@code /sim clean}。</p>
     */
    public static final Block SPECIAL = new BlockSpecial(IdUtil.getNextBlockID());
    /** 标记棒（城市规划标记点；标记管理 GUI 见 T8） */
    public static final Block MARKER = new BlockMarker(IdUtil.getNextBlockID());
    /** 风车（静止态；2 格自动熔炼，矿石额外 9 粒） */
    public static final com.trhsy.sim.block.BlockWindmill WINDMILL =
            new com.trhsy.sim.block.BlockWindmill(IdUtil.getNextBlockID(), false);
    /** 风车（燃烧态；与静止态共享 TileEntity） */
    public static final com.trhsy.sim.block.BlockWindmill WINDMILL_ACTIVE =
            new com.trhsy.sim.block.BlockWindmill(IdUtil.getNextBlockID(), true);
    /**
     * 牛奶静止态（对应 MITE {@code Block.waterStill}）：id 必须等于 {@link #MILK} + 1。
     * {@code IdUtil.getNextBlockID()} 递减分配，故这里先构造静止态拿到 N，再构造流动态拿到 N-1。
     */
    public static final Block MILK_STILL = new com.trhsy.sim.block.BlockMilkStill(IdUtil.getNextBlockID());
    /** 牛奶流动流体（对应 MITE {@code Block.waterMoving} 的 BlockFlowing；玩家经牛奶桶放置） */
    public static final Block MILK = new com.trhsy.sim.block.BlockMilk(IdUtil.getNextBlockID());

    private SimBlocks() {
    }

    /** 注册所有方块的物品形态。由 {@code ItemRegistryEvent} 触发。 */
    public static void registerItemBlocks(ItemRegistryEvent event) {
        event.registerItemBlock(SimMod.MOD_ID, COMPOSITE_BRICK);
        event.registerItemBlock(SimMod.MOD_ID, CHEESE_BLOCK);
        event.registerItemBlock(SimMod.MOD_ID, CONTROL_BOX);
        // 灯箱用带 metadata 的 ItemMultiTextureTile 绑定物品形态（普通 ItemBlock 会忽略 metadata，
        // 导致 8 色无法区分）。FML 的 registerItemBlock 不支持传入 ItemBlock 类，故手动复刻其步骤：
        // 设 block namespace → 构造 ItemMultiTextureTile（其构造器自注册 itemsList[blockID]）
        // → 设 item namespace → 设栈大小。详见 BlockLightBox 的类注释。
        IBlock lightBoxIb = (IBlock) LIGHT_BOX;
        if (!lightBoxIb.hasNamespaceSet()) {
            lightBoxIb.setNamespace(SimMod.MOD_ID);
        }
        ItemMultiTextureTile lightBoxItem = new ItemMultiTextureTile(LIGHT_BOX, ((IBlockWithSubtypes) LIGHT_BOX).getNames());
        ((IItem) lightBoxItem).setNamespace(SimMod.MOD_ID);
        lightBoxItem.setMaxStackSize(LIGHT_BOX.getItemStackLimit());
        event.registerItemBlock(SimMod.MOD_ID, TIN_ORE);
        event.registerItemBlock(SimMod.MOD_ID, TIN_BLOCK);
        event.registerItemBlock(SimMod.MOD_ID, TIN_WORKBENCH);

        // 锡砧：不能用 registerItemBlock（它只造普通 ItemBlock，会把三档磨损 metadata 丢掉）。
        // 照 LIGHT_BOX 的写法手动复刻其步骤：设 block namespace → 构造 ItemAnvil
        // （R196 里其构造器内部自注册 itemsList[blockID]）→ 设 item namespace → 设栈大小。
        // ItemAnvil 做的是 getMetadata = damage << 2，把磨损档位写进 metadata 第 3、4 位。
        IBlock anvilIb = (IBlock) TIN_ANVIL;
        if (!anvilIb.hasNamespaceSet()) {
            anvilIb.setNamespace(SimMod.MOD_ID);
        }
        ItemAnvilBlock anvilItem = new ItemAnvilBlock(TIN_ANVIL);
        ((IItem) anvilItem).setNamespace(SimMod.MOD_ID);
        anvilItem.setMaxStackSize(TIN_ANVIL.getItemStackLimit());
        anvilItem.setCreativeTab(SimCreativeTabs.TAB);
        event.registerItemBlock(SimMod.MOD_ID, CONSTRUCTOR_BOX);
        event.registerItemBlock(SimMod.MOD_ID, FARMING_BOX);
        event.registerItemBlock(SimMod.MOD_ID, MINING_BOX);
        event.registerItemBlock(SimMod.MOD_ID, PATH_BOX);
        // 刻意不注册 SPECIAL 的物品形态：它是蓝图内部的气体占位标记，永不落入世界。
        // 见 SPECIAL 字段的注释。
        event.registerItemBlock(SimMod.MOD_ID, MARKER);
        event.registerItemBlock(SimMod.MOD_ID, WINDMILL);
        // ⚠ 燃烧态也必须注册物品形态：MITE Block.validate() 会对每个方块构造
        // new ItemStack(this) 并调 getItem().isBlock()，缺物品形态直接 NPE 崩启动
        event.registerItemBlock(SimMod.MOD_ID, WINDMILL_ACTIVE);
        // 流体同样必须有物品形态过 MITE Block.validate()；实际放置走奶桶，
        // 因此从创造栏隐藏这两个内部 ItemBlock（原版流体亦无独立方块物品）。
        event.registerItemBlock(SimMod.MOD_ID, MILK);
        event.registerItemBlock(SimMod.MOD_ID, MILK_STILL);
        net.minecraft.Item.itemsList[MILK.blockID].setCreativeTab(null);
        net.minecraft.Item.itemsList[MILK_STILL.blockID].setCreativeTab(null);

        SimMod.LOGGER.info("[Sim] 已注册 {} 个方块（牛奶流动/静止 id={}/{}）",
                18, MILK.blockID, MILK_STILL.blockID);
    }
}
