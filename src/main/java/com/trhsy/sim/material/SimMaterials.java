package com.trhsy.sim.material;

import net.minecraft.Material;

/**
 * 本模组新增的材质单例。
 *
 * <p><b>类加载时序</b>：{@link #TIN} 依赖 {@link EnumEquipmentMaterials#tin()}，
 * 而后者要求枚举已被 {@code EnumExtends} 扩展，因此本类只能在 {@code preLaunch} 之后加载。
 * 由于它首次被引用是在 {@code registry} 阶段（注册物品时），时序天然正确。
 */
public final class SimMaterials {

    /** 锡。 */
    public static final Material TIN = new MaterialTin(EnumEquipmentMaterials.tin());

    private SimMaterials() {
    }

    /** 触发类初始化。在 {@code preLaunch} 末尾调用，确保枚举扩展已完成。 */
    public static void init() {
    }
}
