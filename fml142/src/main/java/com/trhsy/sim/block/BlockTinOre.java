package com.trhsy.sim.block;

import net.minecraft.Block;
import com.trhsy.sim.material.SimMaterials;
import net.minecraft.BlockOre;

/**
 * 锡矿石。
 *
 * <p>对应原版 {@code com.trhsy.sim.block.BlockTinOre}
 * （{@code SoundType.STONE} / 硬度 5.0 / 抗性 5.0，掉落自身）。
 *
 * <p>基类用 MITE 的 {@link BlockOre}，构造为
 * {@code BlockOre(int id, Material vein_material, int min_harvest_level)}，
 * 其 metadata 只有两个取值：{@code 0=Natural / 1=Placed}（放置后不再触发矿脉相关的特殊逻辑）。
 *
 * <p><b>注意</b>：{@code BlockOre} 构造器里是
 * {@code super(id, Material.stone, ...)} —— 方块的 {@code blockMaterial} 是石头，
 * {@code vein_material}（锡）只是单独存了个字段。所以本方块的挖掘等级
 * <b>完全由构造器第 3 参决定</b>，与锡材质的等级无关（锡块那边才是 +1 关系）。
 *
 * <p>数值对照（MITE 实测，源码 {@code Material.m} + {@code BlockOre} 构造器第 3 参）：
 * <pre>
 *                      铜矿(MITE)   铁矿(MITE)   锡矿(本实现)   说明
 *   --------------------------------------------------------------------
 *   材质 min_harvest_level  2            3           3        锡材质同铁/远古金属
 *   矿石 min_harvest_level  2            2           2        ⚠ MITE 铁矿也只有 2（铜镐能挖）
 *   setHardness            2.5          3.0         2.5        按 MITE 铜矿
 *   音效               soundStone   soundStone  soundStone
 * </pre>
 * 原版的 5.0 是 1.12.2 的硬度量纲，MITE 的矿石在 2.5–4.0 之间（铜 2.5 / 铁 3.0 / 精金 4.0）。
 *
 * <p><b>用户定档：锡矿 = 2（铜镐即可开采），与 MITE 铁矿同构</b>；锡块 = 3（见 {@link BlockTinBlock}）。
 * 效果是"铜镐能采矿、但要锡镐/铁镐才能挖锡块"，而<b>锡镐能采自己的矿与块</b>（3 ≥ 2 且 3 ≥ 3），
 * 不会出现"新材料自己的矿自己挖不动"的窘境。判定链见 {@code MaterialTin} 的类注释。
 *
 * <p>世界生成由 {@code mixins} 包下的 {@code BiomeDecoratorMixin} +
 * {@code WorldGenMinableMixin} 完成（MITE 的 {@code WorldGenMinable.getRandomVeinHeight()}
 * 对未登记的矿石会报错并返回 -1，必须挂钩子）。
 */
public class BlockTinOre extends BlockOre {

    /**
     * 挖掘等级 2：铜镐即可开采（与 MITE 铜矿、铁矿同为 2；锡镐当然也能）。
     * 对照：锡块 = 3（见 {@link BlockTinBlock}），秘银块 = 5，精金块 = 6。
     */
    private static final int MIN_HARVEST_LEVEL = 2;

    public BlockTinOre(int id) {
        super(id, SimMaterials.TIN, MIN_HARVEST_LEVEL);
        this.setUnlocalizedName("tinOre");
        this.setTextureName("tin_ore");
        this.setHardness(2.5F);
        this.setStepSound(Block.soundStoneFootstep);
        this.setCreativeTab(com.trhsy.sim.creativetab.SimCreativeTabs.TAB_BLOCK);
    }

    /**
     * 挖掘等级覆写：显式钉死为 2，防止将来改动基类或材质等级时被动漂移。
     *
     * <p>MITE 实测：铜矿 = 2、银矿 = 2、金矿 = 2、<b>铁矿 = 2</b>；
     * 铜银金块 = 3、铁块 = 4。用户定档「锡矿铜级可采、锡块铁级」，故 2 / 3。</p>
     */
    @Override
    public int getMinHarvestLevel(int metadata) {
        return MIN_HARVEST_LEVEL;
    }
}
