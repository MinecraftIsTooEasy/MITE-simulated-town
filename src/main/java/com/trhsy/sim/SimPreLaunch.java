package com.trhsy.sim;

import com.trhsy.sim.material.EnumEquipmentMaterials;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * 模拟城市 —— 预启动入口点（FML "preLaunch"）。
 *
 * <h3>为什么必须有这个类</h3>
 * <p>{@code fml.mod.json} 的 {@code entrypoints.preLaunch} 一直声明着
 * {@code com.trhsy.sim.SimPreLaunch}，但本类在 2026-11-08 之前<b>从未存在</b>，
 * 于是 FML 在启动时抛：
 * <pre>
 * LanguageAdapterException: java.lang.ClassNotFoundException: com.trhsy.sim.SimPreLaunch
 * </pre>
 * 整个模组在 preLaunch 阶段就整体失败（连带 main/client/registry 都不执行），
 * 表现为「游戏启动即崩」。
 *
 * <h3>本阶段唯一职责：登记枚举扩展</h3>
 * <p>{@link EnumEquipmentMaterials#register()} 必须在这里调用，理由已由 FML 3.4.2
 * 的字节码实证（{@code net/xiaoyu233/fml/relaunch/Launch} 的 {@code launch()}）：
 * <pre>
 *   ldc           "preLaunch"
 *   ldc           class net/fabricmc/loader/api/entrypoint/PreLaunchEntrypoint
 *   invokestatic  net/xiaoyu233/fml/FishModLoader.invokeEntrypoints(...)   ← 先跑所有 preLaunch
 *   invokestatic  net/xiaoyu233/fml/util/EnumExtends.buildEnumExtending()  ← 再固化枚举扩展
 *   ldc           "main"
 *   ...                                                                    ← 最后才跑 main
 * </pre>
 * Manningham Mills 只在目标枚举类<b>被加载之前</b>改写才有效，而
 * {@code EnumEquipmentMaterial} 会在 main 阶段被大量引用，因此登记必须早于
 * {@code buildEnumExtending()}——也就是必须落在 preLaunch 里。
 *
 * <h3>本阶段绝对禁止做的事</h3>
 * <p><b>不要在这里引用 {@link com.trhsy.sim.material.SimMaterials}</b>。
 * 该类只有一个静态字段 {@code TIN = new MaterialTin(EnumEquipmentMaterials.tin())}，
 * 一旦类被初始化就会立刻调 {@code ClassTinkerers.getEnum(...)} 取 {@code SIM_TIN}；
 * 而此刻 {@code buildEnumExtending()} 还没执行、枚举还没被改写，取不到常量会直接炸。
 * 锡材质的初始化放在 {@link SimMod#onInitialize()}（main 阶段）之后才安全。
 */
public class SimPreLaunch implements PreLaunchEntrypoint {

    private static final Logger LOGGER = LogManager.getLogger(SimMod.MOD_ID);

    @Override
    public void onPreLaunch() {
        LOGGER.info("[Sim] preLaunch：登记装备材质枚举扩展 ...");
        EnumEquipmentMaterials.register();
        LOGGER.info("[Sim] preLaunch：SIM_TIN 已登记，等待 FML 固化枚举扩展");
    }
}
