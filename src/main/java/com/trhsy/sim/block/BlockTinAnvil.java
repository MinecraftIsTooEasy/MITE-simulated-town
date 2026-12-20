package com.trhsy.sim.block;

import com.trhsy.sim.material.SimMaterials;
import net.minecraft.BlockAnvil;

/**
 * 锡砧 —— MITE「金属砧」系列里补上锡这一档（2026-11-07，与 fml142 树同步）。
 *
 * <h3>为什么可以一行搞定（R196 源码实证）</h3>
 * <p>{@code BlockAnvil.java:13} 的构造器<b>本来就带金属材质参数</b>：
 * <pre>
 *   protected BlockAnvil(int id, Material metal_type)
 *       super(id, Material.anvil, new BlockConstants().setNeverHidesAdjacentFaces());
 *       this.metal_type = metal_type;
 *       this.minimum_damage_for_stage[i] = getMinimumDamageForStage(i, false);
 * </pre>
 * 纹理按材质名<b>动态拼</b>（{@code BlockAnvil.java:38-43}）：
 * <pre>
 *   registerIcon("anvil/" + metal_type.name + "/base")
 *   registerIcon("anvil/" + metal_type.name + "/top_damaged_{0,1,2}")
 * </pre>
 * MITE 自己就是这么造六种砧的（{@code Block.java:869-954}，全部 {@code new BlockAnvil(id, Material.X)}）。
 * 所以锡砧<b>不需要重写任何行为</b>，只要换材质 + 补齐四张纹理。
 *
 * <h3>耐久由材质线性派生（{@code BlockAnvil.java:195}）</h3>
 * <pre>
 *   getDurability() = 1600 * 31 * metal_type.durability
 *   铜/银/金 4.0 → 198,400   锡 4.5 → 223,200   铁 8.0 → 396,800   远古 16.0 → 793,600
 * </pre>
 * 锡砧正好卡在铜砧与铁砧之间，与「锡 = 铜银金 → 铁 的过渡金属」定位一致，
 * {@code ItemAnvil} 的 {@code setMaxDamage(getDurability())} 也会自动取到该值。
 *
 * <h3>修复等级限制：自动继承，无需覆写（2026-11-07 核实）</h3>
 * <p>MITE 的砧<b>确实有</b>等级限制，但不在 {@code BlockAnvil} 里，而在 GUI 容器
 * {@code ContainerRepair}（1.6.4 运行时混淆类 {@code va}，{@code javap -c} 实证）：
 * <pre>
 *   Material m = item.getMaterialForRepairs();
 *   if (m != null &amp;&amp; m.isMetal()
 *       &amp;&amp; m.durability &gt; getBlockAnvil().getMetalType().durability) {
 *       this.repair_fail_condition = 2;      // ⇒ 修复失败
 *   }
 * </pre>
 * 该判断在 {@code onUpdate()} 里出现两次（待修物品一次、修复材料一次，字节码偏移 135-176 与 241-284）。
 * {@code getMetalType()} 返回的就是本类构造器传入的 metal_type，因此限制自动生效：
 * <pre>
 *   能修：燧石 1.0 / 黑曜石 2.0 / 锈铁·铜·银·金 4.0 / 锡 4.5
 *   不能修：铁 8.0 / 远古金属 16.0 / 秘银 64.0 / 精金 256.0
 * </pre>
 * 边界是 {@code >} 而非 {@code >=}，所以锡砧<b>可以</b>修锡装备。若日后把锡 durability 调过 8.0，
 * 锡砧会立刻能修铁装备 —— 代码不用改，但与「锡弱于铁」的定位冲突，需重新审。
 *
 * <p><b>踩坑</b>：{@code BlockAnvil} 构造器是 {@code protected}，必须像本类这样用子类暴露；
 * {@code Block.setStepSound} 在 R196 里也是 {@code protected}，模组外部调不到，
 * 只能在子类构造器内调用。物品形态必须用 {@code ItemAnvil}（运行时类名，源文件叫
 * {@code ItemAnvilBlock.java}），普通 {@code ItemBlock} 会丢掉三档磨损 metadata。
 */
public class BlockTinAnvil extends BlockAnvil {

    public BlockTinAnvil(int id) {
        super(id, SimMaterials.TIN);
        this.setStepSound(soundAnvilFootstep);
        this.setUnlocalizedName("tinAnvil");
    }
}
