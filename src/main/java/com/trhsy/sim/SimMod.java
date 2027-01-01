package com.trhsy.sim;

import com.trhsy.sim.event.SimEvent;
import com.trhsy.sim.event.SimEventRIC;
import com.trhsy.sim.material.SimMaterials;
import com.trhsy.sim.network.SimNetwork;
import net.fabricmc.api.ModInitializer;
import net.xiaoyu233.fml.ModResourceManager;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * 模拟城市 —— 主入口点（FML "main"）。
 *
 * <p>1.12.2 原版对应 {@code com.trhsy.sim.ModSim} 的 preInit/init/postInit 三阶段，
 * 在 FML 上统一为一次 {@link #onInitialize()}，具体内容注册交由 {@link SimEvent} 处理。
 */
public class SimMod implements ModInitializer {

    /** 模组 id，同时作为资源命名空间。 */
    public static final String MOD_ID = "sim";

    /** 模组显示名。 */
    public static final String NAME = "Simulated Town";

    /** 模组版本，与 gradle.properties 的 mod_version 保持一致。 */
    public static final String VERSION = "1.0.0";

    public static final Logger LOGGER = LogManager.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        LOGGER.info("[Sim] 模拟城市 开始加载 ...");

        // 注册资源域，使 assets/sim/ 下的资源可被引擎访问
        ModResourceManager.addResourcePackDomain(MOD_ID);

        // 配置：改由 ManyLib 统一托管，在客户端入口 SimClient 里注册
        // （SimConfig 本身不引用 ManyLib，服务端读配置见 SimConfig 的说明）

        // 锡材质初始化：此刻 EnumExtends.buildEnumExtending() 已由 FML 执行完毕
        // （见 SimPreLaunch 里的时序实证），EnumEquipmentMaterials.tin() 才能取到 SIM_TIN。
        // 必须早于 SimEvent.register()——后者会初始化 SimBlocks/SimItems，
        // 那些类的静态字段直接引用 SimMaterials.TIN。
        SimMaterials.init();

        // 内容注册与事件挂载
        SimEvent.register();
        SimEventRIC.register();

        // 网络通道（GUI 打开、建造请求等自定义包）
        SimNetwork.init();

        // ⚠ 锡工作台门槛改写在 SimEventRIC.onServerStarted 里调用，不能放在此处：
        // main entrypoint 阶段提前触发 CraftingManager 静态初始化会导致
        // Block.<clinit> → StatList.initCraftableStats NPE（2027-01-01 探针实证）。
        // 服务端就绪时所有方块/物品/配方已注册完毕，改写才安全。

        LOGGER.info("[Sim] 模拟城市 加载完成");
    }
}
