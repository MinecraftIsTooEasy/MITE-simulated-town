package com.trhsy.sim;

import com.trhsy.sim.event.SimEvent;
import com.trhsy.sim.material.SimMaterials;
import com.trhsy.sim.material.SimWorkbenchGate;
import com.trhsy.sim.network.SimNetwork;
import net.xiaoyu233.fml.AbstractMod;
import net.xiaoyu233.fml.FishModLoader;
import net.xiaoyu233.fml.classloading.Mod;
import net.xiaoyu233.fml.config.InjectionConfig;
import org.apache.logging.log4j.Logger;
import org.spongepowered.asm.mixin.MixinEnvironment;

/**
 * 模拟城市 —— FML 1.4.2 版主入口。
 *
 * <p>FML 1.4.2 的入口模型是单个 {@link AbstractMod}：{@code mod.json} 声明本类，
 * 加载器依次回调 {@link #preInit()} / {@link #postInit()}。
 * mixin 以 {@code InjectionConfig} 包式注册（无 mixins.json）。
 *
 * <p><b>必须带 {@link Mod} 注解</b>：{@code ModsWalker.loadMods} 对主类调
 * {@code getDeclaredAnnotation(Mod.class)} 后不判空直接 {@code value()}——
 * 缺注解会在启动期 NPE（ModsWalker.java:73，实测崩溃）。无参形式走注解
 * 默认值 {@code {CLIENT, SERVER}}（双端注册，与参考 mod TPA 一致）。
 *
 * <h3>双阶段类加载（Launch 反汇编实证）</h3>
 * <ul>
 *   <li><b>preInit</b> 在 <b>AppClassLoader</b> 下运行——此时运行时游戏 jar 里的
 *       原版类还是混淆名（{@code net.minecraft.Material} 等可读类名是 FML 的
 *       Renamer 在 LaunchClassLoader 加载游戏类时重映射出来的），
 *       因此 preInit 里<b>任何游戏类引用都会 CNFE</b>，只允许碰 FML 类与纯 Java 逻辑；</li>
 *   <li><b>postInit</b> 由 FML 用 <b>LaunchClassLoader</b> 重新加载本类并 new
 *       新实例后反射调用（Launch.java 偏移 289-353）——此处游戏类可见，
 *       所有注册工作都在这里做。</li>
 * </ul>
 */
@Mod
public class SimMod extends AbstractMod {

    public static final String MOD_ID = "sim";
    public static final String VERSION = "1.1.0";

    /** FML 1.4.2 的统一日志入口。 */
    public static final Logger LOGGER = org.apache.logging.log4j.LogManager.getLogger("SimulatedTown");

    @Override
    public String modId() {
        return MOD_ID;
    }

    @Override
    public int modVerNum() {
        return 1;
    }

    @Override
    public String modVerStr() {
        return VERSION;
    }

    @Override
    public void preInit() {
        // AppClassLoader 阶段：游戏类不可见（见类注释），只留日志。
        LOGGER.info("[Sim] 模拟城市(fml1.4.2) preInit（注册延后到 postInit）");
    }

    @Override
    public void postInit() {
        // LaunchClassLoader 阶段：游戏类可见，全部注册在此完成。
        LOGGER.info("[Sim] 模拟城市(fml1.4.2) 开始注册 ...");

        // 材质（锡）—— 必须先于任何方块/物品构造
        SimMaterials.init();

        // 翻译注入（FML Translations API，绕过未加载的 assets/sim 资源域）
        SimLang.init();

        // 内容注册：方块（构造即注册）、物品、配方、实体、TileEntity、创造页
        SimEvent.registerAll();

        // 网络通道（自定义 Packet 子类 + PacketRegisterEvent 注册）
        SimNetwork.init();

        // 客户端：FML 提供 side 探测（勿用 Class.forName 探测——bgl 虽是恒等映射，
        // 但经 LaunchClassLoader 加载才是游戏实际使用的那个类定义）。
        if (FishModLoader.getSide() == MixinEnvironment.Side.CLIENT) {
            com.trhsy.sim.client.SimClient.register();
        }

        // 锡工作台强制过渡：配方门槛改写（此时所有配方已注册完毕）
        SimWorkbenchGate.apply();

        LOGGER.info("[Sim] 模拟城市 postInit 完成");
    }

    @Override
    public InjectionConfig getInjectionConfig() {
        return InjectionConfig.Builder.of("SimulatedTown", com.trhsy.sim.mixin.PackageMarker.class.getPackage(),
                org.spongepowered.asm.mixin.MixinEnvironment.Phase.INIT).setRequired().build();
    }
}
