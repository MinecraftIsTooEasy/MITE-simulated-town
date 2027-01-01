package com.trhsy.sim.material;

import net.minecraft.EnumEquipmentMaterial;
import net.minecraft.Material;

/**
 * 本模组新增的材质单例。
 *
 * <p><b>FML 1.4.2 平台差异（2026-10-31）</b>：主项目用 Fabric 的
 * {@code EnumEquipmentMaterials.tin()}（EnumExtends 运行时枚举扩展）；
 * FML 1.4.2 无该机制，故基于最接近的原生枚举 {@code iron} 构造，
 * 再在 {@link MaterialTin} 构造器内把 durability/enchantability/quality
 * 覆写为锡的定档值（4.5 / 60 / excellent）。
 */
public final class SimMaterials {

    /** 锡。 */
    public static final Material TIN = new MaterialTin(EnumEquipmentMaterial.iron);

    private SimMaterials() {
    }

    /** 触发类初始化。 */
    public static void init() {
    }
}
