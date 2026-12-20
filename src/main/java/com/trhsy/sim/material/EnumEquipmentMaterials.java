package com.trhsy.sim.material;

import com.chocohead.mm.api.ClassTinkerers;
import net.minecraft.EnumEquipmentMaterial;
import net.minecraft.EnumQuality;
import net.xiaoyu233.fml.util.EnumExtends;

/**
 * 为 {@code EnumEquipmentMaterial} 追加"锡"。
 *
 * <p>MITE 的装备属性全部挂在 {@code EnumEquipmentMaterial} 上，枚举构造器签名是
 * {@code (float durability, int enchantability, EnumQuality max_quality, String name)}，
 * 而 {@code Material(EnumEquipmentMaterial)} 会照抄这四个值。所以要新增一种金属，
 * 必须先扩这个枚举。
 *
 * <p><b>必须在 {@code preLaunch} 阶段调用 {@link #register()}</b>——底层是 FML 内置的
 * Manningham Mills，只在类加载前改写才有效。参考实现：FutureMITE 的
 * {@code EnumEquipmentMaterials#register()}。
 *
 * <p>枚举常量名加 {@code SIM_} 前缀，避免与原版或其他模组冲突。
 */
public final class EnumEquipmentMaterials {

    /** 枚举常量名。 */
    private static final String TIN = "SIM_TIN";

    private EnumEquipmentMaterials() {
    }

    /**
     * 注册"锡"枚举常量。参数顺序与 {@code EnumEquipmentMaterial} 的构造器一致。
     *
     * <p><b>durability = 4.5（2026-10-05 用户定档）</b>：这个值在 MITE 里<b>不只是"耐久"
     * 而是工作台等级门槛的判据</b>——源码实证 {@code GuiContainer} 的合成预览：
     * <pre>
     * } else if (material_to_check_tool_bench_hardness_against.durability &gt; tool_material.durability) {
     *     tooltips.add(Translator.get("container.crafting.needsBetterTools"));  // 禁止合成
     * }
     * </pre>
     * 即"要合成的东西的材质耐久 &gt; 工作台材质的耐久 ⇒ 不给做"。对照原版枚举：
     * <pre>
     *   铜/银/金/铁/远古金属 = 4.0    ← 所以这 5 档工作台能做的配方完全相同
     *   锡                   = 4.5    ← 本模组：比铜银金铁略高一档
     *   秘银                 = 64
     *   精金                 = 256
     * </pre>
     * 取 4.5 的效果：锡工作台能做的比铜/银/金/铁工作台多（凡材质耐久 ≤ 4.5 的都能做，
     * 包括铜银金铁远古金属的全部装备），但仍远不及秘银（64）。
     * 附：原版模拟城市的锡耐久 1700 与铜 1600 之比是 1.0625，早前按比例映射成 4.25；
     * 现在为了让工作台档位可感知上调到 4.5（差异极小，不影响"锡略强于铜"的定位）。
     *
     * <p>enchantability = 60（铜 30 × 原版 44/22 之比）；max_quality = excellent（与铜同档）；
     * name = "tin" ← 决定贴图路径 {@code items/ingots/tin}、{@code items/nuggets/tin}、
     * {@code items/tools/tin_pickaxe}、{@code items/armor/tin_helmet} 等（MITE 源码
     * {@code ItemTool}/{@code ItemArmor} 构造器按 {@code material.name} 拼路径）。</p>
     */
    public static void register() {
        EnumExtends.EQUIPMENT_MATERIAL.addEnum(TIN, () -> new Object[]{
                4.5F,
                60,
                EnumQuality.excellent,
                "tin"
        });
    }

    /** 取回刚才注册的枚举常量。 */
    public static EnumEquipmentMaterial tin() {
        return (EnumEquipmentMaterial) ClassTinkerers.getEnum(EnumEquipmentMaterial.class, TIN);
    }
}
