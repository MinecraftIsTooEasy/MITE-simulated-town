package com.trhsy.sim.block;

import com.trhsy.sim.material.SimMaterials;
import net.minecraft.BlockAnvil;

/**
 * 锡砧 —— MITE 的「金属砧」系列里补上锡这一档。
 *
 * <h3>为什么可以一行搞定（R196 源码实证）</h3>
 * <p>{@code BlockAnvil.java:13} 的构造器<b>本来就带金属材质参数</b>：
 * <pre>
 *   protected BlockAnvil(int id, Material metal_type)
 *       super(id, Material.anvil, new BlockConstants().setNeverHidesAdjacentFaces())
 *       this.metal_type = metal_type
 *       this.minimum_damage_for_stage[i] = getMinimumDamageForStage(i, false)
 * </pre>
 * 而且纹理是按材质名<b>动态拼</b>的（{@code BlockAnvil.java:38-43}）：
 * <pre>
 *   registerIcon("anvil/" + metal_type.name + "/base")
 *   registerIcon("anvil/" + metal_type.name + "/top_damaged_{0,1,2}")
 * </pre>
 * MITE 自己就是这么造六种砧的（{@code Block.java:869-954}）：
 * {@code anvilCopper / anvilSilver / anvilGold / anvilMithril / anvilAdamantium / anvilAncientMetal}
 * —— 全部 {@code new BlockAnvil(id, Material.X)}，没有任何额外分支。
 * 所以锡砧<b>不需要重写任何行为</b>，只需要把材质换成 {@link SimMaterials#TIN}，
 * 再把 {@code anvil/tin/base.png} 等五张纹理补上（见 {@code _gen_tin_textures.py}）。
 *
 * <h3>为什么 durability 定 4.5 就自动落在「过渡带」</h3>
 * <p>砧的耐久不是独立数值，而是由材质 durability 线性派生（{@code BlockAnvil.java:203}）：
 * <pre>
 *   getDurability() = getBaseDurabilityPerIngot() * 31 * metal_type.durability
 *                   = 1600 * 31 * durability
 * </pre>
 * R196 {@code EnumEquipmentMaterial} 的真实阶梯（<b>注意铁是 8.0，不是 4.0</b>）：
 * <pre>
 *   铜/银/金 4.0   →   198,400 耐久
 *   锡       4.5   →   223,200 耐久   ← 本类
 *   铁       8.0   →   396,800 耐久
 *   远古金属 16.0  →   793,600 耐久
 * </pre>
 * 锡砧正好卡在铜砧与铁砧之间，与「锡 = 铜银金 → 铁 的过渡金属」定位一致，
 * <b>不需要额外覆写</b>。同理 {@code ItemAnvilBlock} 的 {@code setMaxDamage(getDurability())}
 * 也会自动取到这个值。
 *
 * <p><b>注意</b>：{@code BlockAnvil} 的构造器是 {@code protected}，所以必须像本类
 * 这样用子类暴露；物品形态必须用 {@code ItemAnvilBlock}（不是普通 {@code ItemBlock}），
 * 否则三档磨损 metadata 会被丢掉 —— {@code ItemAnvilBlock.getMetadata(int)} 做的是
 * {@code par1 << 2}，把「磨损档位」写进 metadata 的第 3、4 位。
 *
 * <h3>修复等级限制：自动继承，无需覆写（2026-11-07 核实）</h3>
 * <p>MITE 的砧<b>确实有</b>「等级限制」，不在 {@code BlockAnvil} 里，而在 GUI 容器
 * {@code ContainerRepair}（运行时混淆类 {@code va}，{@code javap -c} 实证）：
 * <pre>
 *   Material m = item.getMaterialForRepairs();                       // 待修物 / 修复材料
 *   if (m != null &amp;&amp; m.isMetal()
 *       &amp;&amp; m.durability &gt; this.getBlockAnvil().getMetalType().durability) {
 *       this.repair_fail_condition = 2;                              // ⇒ 修复失败
 *   }
 * </pre>
 * 同一判断在 {@code onUpdate()} 里出现两次（待修物品一次、修复材料一次，字节码偏移
 * 135-176 与 241-284）。{@code amv.getMetalType()} 就是 {@code BlockAnvil.metal_type}，
 * 本类已在构造器里传成 {@link SimMaterials#TIN}（durability <b>4.5</b>、{@code setMetal(true)}），
 * 因此限制自动生效，<b>一行都不用加</b>：
 * <pre>
 *   能修：燧石 1.0 / 黑曜石 2.0 / 锈铁·铜·银·金 4.0 / 锡 4.5
 *   不能修：铁 8.0 / 远古金属 16.0 / 秘银 64.0 / 精金 256.0
 * </pre>
 * 边界是 {@code >} 而非 {@code >=}，所以锡砧<b>可以</b>修锡装备（4.5 &gt; 4.5 为假）。
 * 这条正好把锡砧钉在「铜砧能修锡、锡砧修不了铁」的过渡位置。
 * <p>若哪天把锡的 durability 调过 8.0，锡砧会立刻变成「能修铁装备」——届时无需改代码，
 * 但会与「锡弱于铁」的定位冲突，需要重新审。
 */
public class BlockTinAnvil extends BlockAnvil {

    public BlockTinAnvil(int id) {
        super(id, SimMaterials.TIN);
        // 注意：Block.setStepSound / setUnlocalizedName 在 R196 里分别是
        // protected / public（javap 实证），Block.java:869 那批金属砧是写在 Block 类
        // 内部才调得动 setStepSound；这里必须挪到子类构造内调用（同一 protected 语义）。
        this.setStepSound(soundAnvilFootstep);
        this.setUnlocalizedName("tinAnvil");
    }
}
