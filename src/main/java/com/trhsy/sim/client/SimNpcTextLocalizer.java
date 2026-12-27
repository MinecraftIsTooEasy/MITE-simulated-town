package com.trhsy.sim.client;

import net.minecraft.StatCollector;

import java.util.HashMap;
import java.util.Map;

/**
 * 市民头顶文案的客户端本地化（对齐原版 1.12.2 的 {@code TextComponentTranslation}）。
 *
 * <h3>为什么需要这个类</h3>
 * <p>主树用 1.6.4 的 {@code DataWatcher} 传头顶 5 行文案（状态/职业/住房/关系/饥饿），
 * 服务端写进去的是简体中文常量（{@code SimNpcText}）。原版则是在客户端用
 * {@code TextComponentTranslation("container.sim.xxx")} 按当前语言渲染，因此主树此前
 * 在英文/繁中客户端也会显示简体中文。</p>
 *
 * <p>本类在 {@link RenderNpc} 绘制前把中文常量还原成原版 lang 键，再走
 * {@link StatCollector#translateToLocal(String)} 取当前语言译文。<b>不改网络协议、不改存档</b>：
 * 数据链路仍是 DataWatcher 中文字符串，只是客户端显示时按语言转换；zh_CN 下结果与原来逐字一致。</p>
 *
 * <h3>语言资源实证</h3>
 * <ul>
 *   <li>FML 3.4.2 {@code LanguageLoaderTrans#loadJsonData} 遍历
 *       {@code ResourceManager.getResourceDomains()} 加载 {@code lang/<locale>.json}
 *       并注入 {@code StringTranslate.languageList}；</li>
 *   <li>构建脚本 {@code build.gradle:147-203} 的 {@code langToJson} 把
 *       {@code assets/sim/lang/*.lang} 转成 jar 内的 {@code assets/sim/lang/*.json}；</li>
 *   <li>下表 74 条中文→原版键映射逐条按 {@code SimNpcText} 注释键 + 三语言文件
 *       {@code zh_CN.lang} 值精确核对，且 en_US / zh_TW 均有对应译文。</li>
 * </ul>
 *
 * <p>未纳入的 5 条：{@code COURIER_PICK_UP} / {@code SHOP_SOLD_TO_FOLKS} /
 * {@code SHOP_NO_PRODUCE} / {@code FURNACE_NO_FUEL} 是带前后缀的动态拼接片段，
 * 完整串由原版运行时拼数字/方块名；{@code JOB_LIVESTOCK}（养殖工）是主树工作箱
 * 有意保留的通用词，原版按动物细分为 5 个 Vocation 键。它们原样显示中文。</p>
 */
public final class SimNpcTextLocalizer {

    private static final Map<String, String> ZH_TO_KEY = new HashMap<>(96);

    static {
        ZH_TO_KEY.put("失业的", "container.sim.gui_Folk_unemployed"); // UNEMPLOYED
        ZH_TO_KEY.put("拥有自己的房子", "container.sim.folkData2"); // HOME_OWNED
        ZH_TO_KEY.put("无家可归的", "container.sim.folkData3"); // HOMELESS
        ZH_TO_KEY.put("单身狗", "container.sim.folkData4"); // SINGLE
        ZH_TO_KEY.put("已婚", "container.sim.relation_ship_Married"); // MARRIED
        ZH_TO_KEY.put("有对象", "container.sim.In_a_relationship"); // IN_RELATIONSHIP
        ZH_TO_KEY.put("吃饱的", "container.sim.folkData6"); // HUNGER_FULL
        ZH_TO_KEY.put("有点饿", "container.sim.folkData7"); // HUNGER_PECKISH
        ZH_TO_KEY.put("非常饿", "container.sim.folkData8"); // HUNGER_STARVING
        ZH_TO_KEY.put("快饿死了", "container.sim.folkData9"); // HUNGER_DYING
        ZH_TO_KEY.put("建筑工", "container.sim.Vocation1"); // JOB_BUILDER
        ZH_TO_KEY.put("农民", "container.sim.Vocation5"); // JOB_FARMER
        ZH_TO_KEY.put("矿工", "container.sim.Vocation4"); // JOB_MINER
        ZH_TO_KEY.put("快递员", "container.sim.Vocation10"); // JOB_COURIER
        ZH_TO_KEY.put("去取件", "container.sim.GOINGTOPICKUP"); // COURIER_GOING_TO_PICKUP
        ZH_TO_KEY.put("我在去的路上", "container.sim.job.courier.On_my"); // COURIER_ON_MY_WAY
        ZH_TO_KEY.put("无需收货或送货！", "container.sim.job.courier.deliveries"); // COURIER_NO_DELIVERIES
        ZH_TO_KEY.put("取东西", "container.sim.job.courier.Picking"); // COURIER_PICKING
        ZH_TO_KEY.put("卸货", "container.sim.job.courier.Dropping"); // COURIER_DROPPING
        ZH_TO_KEY.put("售卖", "container.sim.job_task_Selling"); // SHOP_SELLING
        ZH_TO_KEY.put("关闭商店", "container.sim.job.Baker_Closing"); // SHOP_CLOSING
        ZH_TO_KEY.put("今天卖了", "container.sim.job.has_sold"); // SHOP_HAS_SOLD
        ZH_TO_KEY.put("去上班", "container.sim.job.builder_Arrived"); // ARRIVED_AT_WORK
        ZH_TO_KEY.put("打开烘焙工具", "container.sim.job_baker1"); // OPEN_BAKING_TOOLS
        ZH_TO_KEY.put("收集材料", "container.sim.job_task_Collecting_materials"); // COLLECTING_MATERIALS
        ZH_TO_KEY.put("正在卸载货物", "container.sim.job_task_Unloading_inventory"); // UNLOADING_INVENTORY
        ZH_TO_KEY.put("返回工作岗位", "container.sim.job_task_Returning_to_work"); // RETURNING_TO_WORK
        ZH_TO_KEY.put("烘烤", "container.sim.job.Baker_Baking"); // BAKING
        ZH_TO_KEY.put("没有钱付给我！", "container.sim.JobBuilder2"); // NO_MONEY / NO_MONEY_BUILDER
        ZH_TO_KEY.put("砍树", "container.sim.CHOPPINGTREE"); // CHOPPING_TREE
        ZH_TO_KEY.put("找树", "container.sim.GOTOTREE"); // GO_TO_TREE
        ZH_TO_KEY.put("钓鱼", "container.sim.FISHING"); // FISHING
        ZH_TO_KEY.put("把收获的物品放入箱子", "container.sim.job_task_PlaceInChest1"); // PLACE_IN_CHEST
        ZH_TO_KEY.put("鱼", "container.sim.job.fisherman.farmer.fish"); // FISH
        ZH_TO_KEY.put("去找方块", "container.sim.GOTOCLAYBLOCK"); // GO_TO_BLOCK
        ZH_TO_KEY.put("挖掘 挖掘 得到", "container.sim.job.glass.farmer.Diggy"); // DIGGING
        ZH_TO_KEY.put("这里没有沙子！", "container.sim.job.glass.farmer.There"); // NO_SAND
        ZH_TO_KEY.put("检查炉子燃料", "container.sim.job.glass.farmer.Checking"); // CHECKING_FURNACE
        ZH_TO_KEY.put("我的炉子哪去了！", "container.sim.job.glass.farmer.Where"); // FURNACE_MISSING
        ZH_TO_KEY.put("往炉子里加材料", "container.sim.job.glass.farmer.Adding"); // ADDING_TO_FURNACE
        ZH_TO_KEY.put("将锻造物放入仓库", "container.sim.job.glass.farmer.Putting"); // PUTTING_IN_CHEST
        ZH_TO_KEY.put("制作奶酪", "container.sim.JobTaskCheesemaker1"); // MAKING_CHEESE
        ZH_TO_KEY.put("附近没有箱子", "container.sim.WAITINGFORCHEST"); // WAITING_FOR_CHEST
        ZH_TO_KEY.put("不行,箱子都满了", "container.sim.job.dairy.farmer.chests"); // CHESTS_FULL
        ZH_TO_KEY.put("开采", "container.sim.Mining10"); // MINING
        ZH_TO_KEY.put("锄地", "container.sim.job.crop.farmer.Tilling"); // TILLING
        ZH_TO_KEY.put("种植", "container.sim.job.crop.farmer.Planting"); // PLANTING
        ZH_TO_KEY.put("收获", "container.sim.job.crop.farmer.Harvesting"); // HARVESTING
        ZH_TO_KEY.put("没有种子", "container.sim.job.crop.farmer.no_seeds"); // NO_SEEDS
        ZH_TO_KEY.put("到达农场", "container.sim.job.crop.farmer.Arrived"); // ARRIVED_FARM
        ZH_TO_KEY.put("繁殖牲畜", "container.sim.job_task_Spawn1"); // SPAWNING_LIVESTOCK
        ZH_TO_KEY.put("照料", "container.sim.job.crop.farmer.Tending1"); // TENDING
        ZH_TO_KEY.put("屠宰牲畜", "container.sim.job_task_Butcher1"); // BUTCHERING
        ZH_TO_KEY.put("挤牛奶", "container.sim.MILKING"); // MILKING
        ZH_TO_KEY.put("剪羊毛", "container.sim.SHEARING"); // SHEARING
        ZH_TO_KEY.put("服务客户", "container.sim.job.serving_customers"); // SERVING_CUSTOMERS
        ZH_TO_KEY.put("巡逻", "container.sim.ONPATROL"); // ON_PATROL
        ZH_TO_KEY.put("攻击", "container.sim.ATTACKING"); // ATTACKING
        ZH_TO_KEY.put("请将至少一个箱子放在箱子附近。", "container.sim.job.terra.farmer.Please"); // TERRA_PLEASE_CHEST
        ZH_TO_KEY.put("请选择一个地形形成选项", "container.sim.job.terra.farmer.choose"); // TERRA_CHOOSE
        ZH_TO_KEY.put("扫描地形...", "container.sim.job.terra.farmer.Scanning"); // TERRA_SCANNING
        ZH_TO_KEY.put("没有什么要规划的！", "container.sim.job.terra.farmer.Nothing"); // TERRA_NOTHING
        ZH_TO_KEY.put("这里没有任何东西能以这种方式被规划", "container.sim.job.terra.farmer.terraformed"); // TERRA_TERRAFORMED
        ZH_TO_KEY.put("开始地形规划", "container.sim.job.terra.farmer.process"); // TERRA_PROCESS
        ZH_TO_KEY.put("我需要更多的泥土！", "container.sim.job.terra.farmer.dirt"); // TERRA_DIRT
        ZH_TO_KEY.put("没有树苗了放一些在箱子里", "container.sim.job.terra.farmer.saplings"); // TERRA_SAPLINGS
        ZH_TO_KEY.put("我需要一些空桶来装熔岩。", "container.sim.job.terra.farmer.buckets"); // TERRA_BUCKETS
        ZH_TO_KEY.put("请在箱子里放一桶水", "container.sim.job.terra.farmer.water"); // TERRA_WATER
        ZH_TO_KEY.put("环境改造", "container.sim.job.terra.farmer.Terraforming"); // TERRA_TERRAFORMING
        ZH_TO_KEY.put("完成", "container.sim.job.terra.farmer.complete"); // TERRA_COMPLETE
        ZH_TO_KEY.put("已经完成了地形规划", "container.sim.job.terra.farmer.has_completed"); // TERRA_HAS_COMPLETED
        ZH_TO_KEY.put("规划师", "container.sim.Vocation16"); // JOB_TERRAFORMER
        ZH_TO_KEY.put("等待规划工作", "container.sim.job.builder_Awaiting_terrainType"); // TERRA_AWAITING
        ZH_TO_KEY.put("刚刚升级到建造者等级", "container.sim.job.builder_constructor_levelled"); // BUILDER_LEVELLED
    }

    private SimNpcTextLocalizer() {
    }

    /** 把 DataWatcher 里的中文文案转成当前客户端语言；未知文本原样返回。 */
    public static String localize(String zh) {
        if (zh == null || zh.isEmpty()) {
            return zh;
        }
        String key = ZH_TO_KEY.get(zh);
        if (key == null) {
            return zh;
        }
        String translated = StatCollector.translateToLocal(key);
        // 语言资源未加载时 translateToLocal 返回键名本身，此时保留原中文而不是显示英文键。
        return translated == null || translated.equals(key) ? zh : translated;
    }
}
