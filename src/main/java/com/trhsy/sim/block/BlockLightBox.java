package com.trhsy.sim.block;

import net.minecraft.Block;
import net.minecraft.IBlockWithSubtypes;
import net.minecraft.IconRegister;
import net.minecraft.Material;

/**
 * 灯箱（BlockLightBox）：8 种颜色的装饰光源，以 metadata 区分。
 *
 * <p>对应原版 {@code com.trhsy.sim.block.BlockLightBox} 与
 * {@code com.trhsy.sim.block.enums.EnumLightColour}。
 * 原版：{@code Material.WOOD} / {@code SoundType.WOOD} / 硬度 2.0 / 抗性 1.0 /
 * {@code setLightLevel(3.0F)}。
 *
 * <p>亮度换算（2026-11-01 修正）：1.12.2 的 {@code setLightLevel(value)} 内部实现是
 * {@code lightValue = (int)(15.0F * value)}，与 1.6.4 的 {@code setLightValue} 语义完全相同（都乘 15）。
 * 原版传 {@code 3.0F} → 光级 45 → 光照引擎饱和为 <b>15 级满亮</b>（接近萤石）。
 * 此前错误地把 1.12.2 理解成"0–15 直传制"换算成 {@code 0.2F}（光级 3），导致灯箱黑暗中几乎不发光。
 *
 * <p>MITE 没有等价的 8 色装饰光源（{@code redstoneLamp} 需要红石信号，
 * {@code glowStone} 是单色），所以这个方块需要自建。</p>
 *
 * <h3>多物品形态（2026-10-28 修复）</h3>
 * 要让 8 色各自以独立物品进入创造栏、持有各自的名字与贴图，必须：
 * <ol>
 *   <li>实现 {@link IBlockWithSubtypes}（提供 {@code getTextures()} / {@code getNames()}）；</li>
 *   <li>覆写 {@code isValidMetadata} 让 0–7 合法（默认 {@code Block} 只认 {@code metadata==0}，
 *       会让灯箱退化成 1 个物品形态）；</li>
 *   <li>覆写 {@code getBlockSubtypeUnchecked} 让每种颜色各自成为子块；</li>
 *   <li>用 MITE 的 {@code ItemMultiTextureTile}（而非普通 {@code ItemBlock}）绑定物品形态——
 *       普通 {@code ItemBlock} 的 {@code getIconFromSubtype} 忽略 metadata、名字也不带颜色后缀，
 *       会导致 8 个创造栏条目长得一样、名字都叫"灯箱"。</li>
 * </ol>
 * {@code ItemMultiTextureTile} 构造时会校验 {@code getNumSubBlocks() == names.length}，
 * 这里两者都是 8，通过。
 */
public class BlockLightBox extends BlockBase implements IBlockWithSubtypes {

    /** 按 metadata 索引的贴图，顺序必须与 {@link #NAMES} 一致（0=白…7=彩）。 */
    public static final String[] TEXTURES = {
            "sim:light/block_light_white",   // 0 WHITE
            "sim:light/block_light_red",     // 1 RED
            "sim:light/block_light_orange",  // 2 ORANGE
            "sim:light/block_light_yellow",  // 3 YELLOW
            "sim:light/block_light_green",   // 4 GREEN
            "sim:light/block_light_blue",    // 5 BLUE
            "sim:light/block_light_purple",  // 6 PURPLE
            "sim:light/block_light_rainbow"  // 7 RAINBOW
    };

    /** 与 {@link #TEXTURES} 顺序一致的本地化后缀，对应 lang 的 {@code tile.lightBox.<后缀>.name}。 */
    private static final String[] NAMES = {
            "white", "red", "orange", "yellow", "green", "blue", "purple", "rainbow"
    };

    public BlockLightBox(int id) {
        super(id, Material.wood, "lightBox", TEXTURES[0], 2.0F);
        this.setStepSound(soundWoodFootstep);
        // 原版 setLightLevel(3.0F) = (int)(15*3)=45 → 饱和 15 级满亮（与萤石同级）
        this.setLightValue(1.0F);
    }

    @Override
    public void registerIcons(IconRegister register) {
        this.registerVariantIcons(register, TEXTURES);
    }

    // ---- IBlockWithSubtypes：让 8 色分别以独立物品形态进入创造栏、持有各自名字与贴图 ----

    @Override
    public String[] getTextures() {
        return TEXTURES;
    }

    @Override
    public String[] getNames() {
        return NAMES;
    }

    /**
     * 仅 0–7 是合法 metadata。默认 {@code Block.isValidMetadata} 只认 {@code metadata==0}，
     * 会导致 {@code getItemSubtypes()} 只收集到 [0]，灯箱退化成 1 个物品形态。
     */
    @Override
    public boolean isValidMetadata(int metadata) {
        return metadata >= 0 && metadata < TEXTURES.length;
    }

    /**
     * 每种颜色各自成为一个子块。默认 {@code Block.getBlockSubtypeUnchecked} 返回 0，
     * 会让所有 metadata 折叠成同一个子块（subtype 0）。
     */
    @Override
    public int getBlockSubtypeUnchecked(int metadata) {
        return metadata;
    }
}
