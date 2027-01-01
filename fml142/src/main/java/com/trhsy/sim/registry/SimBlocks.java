package com.trhsy.sim.registry;

import net.minecraft.Block;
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
import com.trhsy.sim.block.BlockTinBlock;
import com.trhsy.sim.block.BlockTinOre;
import com.trhsy.sim.block.BlockTinAnvil;
import com.trhsy.sim.block.BlockTinWorkbench;
import com.trhsy.sim.material.SimMaterials;
import net.minecraft.IBlockWithSubtypes;
import net.minecraft.ItemAnvil;
import net.minecraft.ItemBlock;
import net.minecraft.ItemMultiTexture;

/**
 * 方块声明与注册（FML 1.4.2 版）。
 *
 * <p>1.6.4 的方块在**构造时**就写进了 {@code Block.blocksList}；物品形态用
 * 原生 {@code new ItemBlock(block)}（构造器自注册 {@code itemsList[blockID]}，
 * 见 R196 {@code ItemBlock.java:42}）。灯箱用 {@link ItemMultiTexture} 绑定 8 色 metadata。
 *
 * <p>ID 固定分配 1780-1792（MITE 本体 + 常见附加 mod 之外的空间；改动需同步存档迁移）。
 */
public final class SimBlocks {

    private static int nextId = 1780;

    private static int id() {
        return nextId++;
    }

    /** 复合砖 */
    public static final Block COMPOSITE_BRICK = new BlockCompositeBrick(id());
    /** 奶酪块 */
    public static final Block CHEESE_BLOCK = new BlockCheese(id());
    /** 控制箱（建筑蓝图里的 {@code $}） */
    public static final Block CONTROL_BOX = new BlockControlBox(id());
    /** 灯箱 */
    public static final Block LIGHT_BOX = new BlockLightBox(id());
    /** 锡矿石（世界生成见 mixin：BiomeDecoratorMixin + WorldGenMinableMixin） */
    public static final Block TIN_ORE = new BlockTinOre(id());
    /** 锡块 */
    public static final Block TIN_BLOCK = new BlockTinBlock(id());
    /**
     * 锡工作台（独立单档方块；等级 = 锡材质 durability 4.5，判定链经 3 个工作台 mixin 接管）。
     */
    public static final BlockTinWorkbench TIN_WORKBENCH = new BlockTinWorkbench(id(), SimMaterials.TIN);
    /**
     * 锡砧 —— 材质 durability 4.5 直接派生耐久 1600×31×4.5 = 223,200，
     * 落在铜砧 198,400 与铁砧 396,800 之间（见 {@link BlockTinAnvil} 注释）。
     *
     * <p>stepSound / unlocalizedName 在 {@link BlockTinAnvil} 构造器内设置：
     * {@code Block.setStepSound} 是 protected（javap 实证），外部调用编译不过。</p>
     */
    public static final BlockTinAnvil TIN_ANVIL = new BlockTinAnvil(id());

    // ---- 工作箱（建筑/养殖/采矿/路径）----
    /** 建筑箱：建筑系统的锚点 */
    public static final Block CONSTRUCTOR_BOX = new BlockConstructorBox(id());
    /** 养殖箱 */
    public static final Block FARMING_BOX = new BlockFarmingBox(id());
    /** 采矿箱 */
    public static final Block MINING_BOX = new BlockMiningBox(id());
    /** 路径箱 */
    public static final Block PATH_BOX = new BlockPathBox(id());
    /**
     * 气体占位方块（蓝图字符 {@code 0}~{@code 9} 的映射目标；对应原版 {@code BlockSpecial}）。
     * 刻意不注册物品形态——它永远不出现在玩家世界里，只是蓝图内部的占位标记。
     */
    public static final Block SPECIAL = new BlockSpecial(id());
    /** 标记棒（城市规划标记点；标记管理 GUI 见 T8） */
    public static final Block MARKER = new BlockMarker(id());

    private SimBlocks() {
    }

    /** 注册所有方块的物品形态（preInit 调用；ItemBlock 构造器自注册）。 */
    public static void registerItemBlocks() {
        new ItemBlock(COMPOSITE_BRICK);
        new ItemBlock(CHEESE_BLOCK);
        new ItemBlock(CONTROL_BOX);
        // 灯箱：带 metadata 的多形态物品（普通 ItemBlock 会丢弃 metadata → 8 色退化成 1 个）
        new ItemMultiTexture(LIGHT_BOX, ((IBlockWithSubtypes) LIGHT_BOX).getNames());
        new ItemBlock(TIN_ORE);
        new ItemBlock(TIN_BLOCK);
        new ItemBlock(TIN_WORKBENCH);
        // 锡砧：必须用 ItemAnvil（运行时类名，源文件名是 ItemAnvilBlock.java —— javap 实证），
        // 三档磨损 metadata 靠它 writeback；普通 ItemBlock 会把「轻微/严重损坏」两档丢掉。
        new ItemAnvil(TIN_ANVIL).setCreativeTab(net.minecraft.CreativeModeTab.tabDecorations);
        new ItemBlock(CONSTRUCTOR_BOX);
        new ItemBlock(FARMING_BOX);
        new ItemBlock(MINING_BOX);
        new ItemBlock(PATH_BOX);
        // SPECIAL 刻意不注册物品形态（蓝图内部占位）
        new ItemBlock(MARKER);

        SimMod.LOGGER.info("[Sim] 已注册 14 个方块（含物品形态，SPECIAL 除外）");
    }
}
