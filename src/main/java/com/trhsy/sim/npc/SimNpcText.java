package com.trhsy.sim.npc;

/**
 * 市民头顶信息的文案与常量（对齐原版 1.12.2 反编译源码）。
 *
 * <h3>源码依据</h3>
 * <ul>
 *   <li>{@code npcCode/NpcData.java:1245-1343} 的 {@code getClientIdentity()} /
 *       {@code getJobTitle()} / {@code getHousingStatus()} / {@code getRelationshipStatus()} /
 *       {@code getHunger()}：头顶六行由 name+age / status / job / house / relationship / hunger 组成；</li>
 *   <li>{@code assets/sim/lang/zh_cn.lang} 的
 *       {@code container.sim.gui_Folk_unemployed}（失业的）、{@code folkData2/3/4/6/7/8/9}
 *       （住房 / 婚恋 / 四档饥饿）、{@code Vocation1/4/5/10}（职业名）；</li>
 *   <li>{@code loader/render/RenderEntityFolk.java:86-166} 的显示规则；</li>
 *   <li>{@code loader/SimmodeStart.java:331-339} 每日饥饿衰减，
 *       {@code :349-353} / {@code :424-429} 每周年龄增长。</li>
 * </ul>
 *
 * <p><b>本树与原版的实现差异（机制一致，通道不同）</b>：原版每 1 秒用
 * {@code PacketReturnHireableFolks} 全量广播 {@code NpcIdentity}；本树走
 * 1.6.4 的 {@code DataWatcher}（同样每秒刷新一次，且只发变化），
 * 避免每秒向所有玩家广播全部市民的大包。显示字段、文案、判定规则均与原版一致。</p>
 */
public final class SimNpcText {

    /**
     * 人族成年年龄（原版取 {@code race.maturity}；精灵/暗夜精灵为 26，见 {@code SimRace}）。
     * 这里保留人口增长的 {@link SimPopulationGrowth#ADULT_AGE} 作为人族基准常量，
     * 实际成年/寿命判定一律走 {@code NpcData.getMaturityAge()} / {@code getLifespanAge()} 按种族计算。
     */
    public static final int MATURITY_AGE = SimPopulationGrowth.ADULT_AGE;

    /** 显示距离上限：原版 {@code RenderEntityFolk.java:99} {@code dist < 20.0}。 */
    public static final double DISPLAY_DISTANCE = 20.0D;
    /** 显示六行详情的距离：原版 {@code :104} {@code dist >= 4.0} 只显示两行。 */
    public static final double DETAIL_DISTANCE = 4.0D;

    /** 姓名行缩放 / 颜色（原版 {@code :101} 0.03F、-1 白）。 */
    public static final float NAME_SCALE = 0.03F;
    public static final int NAME_COLOR = -1;
    /** 其余行缩放 / 颜色（原版 {@code :102} 0.02F、-256 黄）。 */
    public static final float LINE_SCALE = 0.02F;
    public static final int LINE_COLOR = -256;

    public static final String UNEMPLOYED = "失业的";          // container.sim.gui_Folk_unemployed
    public static final String HOME_OWNED = "拥有自己的房子";   // container.sim.folkData2
    public static final String HOMELESS = "无家可归的";        // container.sim.folkData3
    public static final String SINGLE = "单身狗";              // container.sim.folkData4
    /** 婚恋状态（原版 {@code getRelationshipStatus():1313-1327} 的 lang 值，逐字对齐）。 */
    public static final String MARRIED = "已婚";               // container.sim.relation_ship_Married
    public static final String IN_RELATIONSHIP = "有对象";      // container.sim.In_a_relationship
    public static final String HUNGER_FULL = "吃饱的";         // container.sim.folkData6
    public static final String HUNGER_PECKISH = "有点饿";      // container.sim.folkData7
    public static final String HUNGER_STARVING = "非常饿";     // container.sim.folkData8
    public static final String HUNGER_DYING = "快饿死了";      // container.sim.folkData9（原版含「了」）

    public static final String JOB_BUILDER = "建筑工";         // container.sim.Vocation1 / JobBuilder
    public static final String JOB_FARMER = "农民";            // container.sim.Vocation5 / JobFarmer
    public static final String JOB_MINER = "矿工";             // container.sim.Vocation4 / JobMiner
    public static final String JOB_COURIER = "快递员";         // container.sim.Vocation10 / JobCourier

    /**
     * 快递员四段行程文案（原版 {@code JobTaskCourier} 的 status，逐字对照
     * {@code assets/sim/lang/zh_cn.lang:448-461,1177}，不能用自造词）。
     */
    /** 原版 {@code container.sim.GOINGTOPICKUP=去取件}（onTaskBegin 的 status）。 */
    public static final String COURIER_GOING_TO_PICKUP = "去取件";
    /** 原版 {@code container.sim.job.courier.On_my=我在去的路上}。 */
    public static final String COURIER_ON_MY_WAY = "我在去的路上";
    /** 原版 {@code container.sim.job.courier.pick_up= (提取)}（注意前导空格）。 */
    public static final String COURIER_PICK_UP = " (提取)";
    /** 原版 {@code container.sim.job.courier.deliveries=无需收货或送货！}（无路线点）。 */
    public static final String COURIER_NO_DELIVERIES = "无需收货或送货！";
    /** 原版 {@code container.sim.job.courier.Picking=取东西}。 */
    public static final String COURIER_PICKING = "取东西";
    /** 原版 {@code container.sim.job.courier.Dropping=卸货}。 */
    public static final String COURIER_DROPPING = "卸货";
    /**
     * 工作箱（type=0 养殖箱）的职业名。原版 {@code JobLivestockFarmer} 按动物细分：
     * Vocation12 养牛户 / 13 养猪户 / 14 养鸡户 / 28 养羊户 / 29 养兔户，
     * 没有总称；本树工作箱不区分动物，故保留通用词「养殖工」（唯一有意保留的扩展文案）。
     */
    public static final String JOB_LIVESTOCK = "养殖工";

    /** 店员营业中状态：原版 {@code container.sim.job_task_Selling=售卖}（JobTaskShopkeep:42）。 */
    public static final String SHOP_SELLING = "售卖";
    /** 店员打烊状态：原版 {@code container.sim.job.Baker_Closing=关闭商店}（JobTaskShopkeep:44）。 */
    public static final String SHOP_CLOSING = "关闭商店";
    /** 原版 {@code container.sim.job.has_sold=今天卖了}（JobTaskShopkeep:48）。 */
    public static final String SHOP_HAS_SOLD = "今天卖了";
    /** 原版 {@code container.sim.job.grocer.farmer.folks= 个食物给小镇居民。}（JobTaskShopkeep:49）。 */
    public static final String SHOP_SOLD_TO_FOLKS = " 个食物给小镇居民。";
    /** 原版 {@code container.sim.job.grocer.farmer.today= 今天没有产品可以卖给小镇居民。}（:53）。 */
    public static final String SHOP_NO_PRODUCE = " 今天没有产品可以卖给小镇居民。";

    // ---- Shopkeep 售卖品名（原版 JobTaskShopkeep 的 product 参数，逐字取自 zh_cn.lang）----
    /** container.sim.job.Baker_bread=面包（JobBaker.java:140）。 */
    public static final String BREAD = "面包";
    /** container.sim.SELLINGMEAT=肉（JobButcher.java:58）。 */
    public static final String SELLING_MEAT = "肉";
    /** container.sim.job.Grocer1=食品（JobGrocer:60、JobBurgers:114、JobMcDonald:164）。 */
    public static final String GROCER_GOODS = "食品";
    /** container.sim.job.Baker_Baking_Sugar=制作糖（JobSugar:74）。 */
    public static final String MAKING_SUGAR = "制作糖";
    /** item.drinkBeer.name=啤酒（JobBartender:72）。 */
    public static final String BEER = "啤酒";

    /** 原版 {@code container.sim.job.builder_Arrived=去上班}（JobTask 阶段 0）。 */
    public static final String ARRIVED_AT_WORK = "去上班";
    /** 原版 {@code container.sim.job_baker1=打开烘焙工具}（JobBaker:49）。 */
    public static final String OPEN_BAKING_TOOLS = "打开烘焙工具";
    /** 原版 {@code container.sim.job_task_Collecting_materials=收集材料}（JobTaskCollectItems:137）。 */
    public static final String COLLECTING_MATERIALS = "收集材料";
    /** 原版 {@code container.sim.job_task_Unloading_inventory=正在卸载货物}（JobTaskUnloadItems:34）。 */
    public static final String UNLOADING_INVENTORY = "正在卸载货物";
    /** 原版 {@code container.sim.job_task_Returning_to_work=返回工作岗位}（JobTaskProduceItem:119）。 */
    public static final String RETURNING_TO_WORK = "返回工作岗位";
    /** 原版 {@code container.sim.job.Baker_Baking=烘烤}（JobBaker:83 等）。 */
    public static final String BAKING = "烘烤";
    /** 原版 {@code container.sim.JobBuilder2=没有钱付给我！}（JobTaskChopTrees:76）。 */
    public static final String NO_MONEY = "没有钱付给我！";
    /** 原版 {@code container.sim.CHOPPINGTREE=砍树}（JobTaskChopTrees:50）。 */
    public static final String CHOPPING_TREE = "砍树";
    /** 原版 {@code container.sim.GOTOTREE=找树}（JobTaskChopTrees:82）。 */
    public static final String GO_TO_TREE = "找树";
    /** 原版 {@code container.sim.FISHING=钓鱼}（JobFisherman:77）。 */
    public static final String FISHING = "钓鱼";
    /** 原版 {@code container.sim.job_task_PlaceInChest1=把收获的物品放入箱子}（JobTaskPlaceInChest:20）。 */
    public static final String PLACE_IN_CHEST = "把收获的物品放入箱子";
    /** 原版 {@code container.sim.job.fisherman.farmer.fish=鱼}（JobFisherman:108）。 */
    public static final String FISH = "鱼";
    /** 原版 {@code container.sim.GOTOCLAYBLOCK=去找方块}（JobGlassMaker:51）。 */
    public static final String GO_TO_BLOCK = "去找方块";
    /** 原版 {@code container.sim.job.glass.farmer.Diggy=挖掘 挖掘 得到}（JobTaskSearchForBlock）。 */
    public static final String DIGGING = "挖掘 挖掘 得到";
    /** 原版 {@code container.sim.job.glass.farmer.There=这里没有沙子！}（JobTaskSearchForBlock）。 */
    public static final String NO_SAND = "这里没有沙子！";
    /** 原版 {@code container.sim.job.glass.farmer.Checking=检查炉子燃料}（JobTaskUseFurnace:58）。 */
    public static final String CHECKING_FURNACE = "检查炉子燃料";
    /** 原版 {@code container.sim.job.glass.farmer.Where=我的炉子哪去了！}（JobTaskUseFurnace:48）。 */
    public static final String FURNACE_MISSING = "我的炉子哪去了！";
    /** 原版 {@code container.sim.job.glass.farmer.furnace= 我的的炉子没有任何燃料}（:67）。 */
    public static final String FURNACE_NO_FUEL = " 我的的炉子没有任何燃料";
    /** 原版 {@code container.sim.job.glass.farmer.Adding=往炉子里加材料}（:84）。 */
    public static final String ADDING_TO_FURNACE = "往炉子里加材料";
    /** 原版 {@code container.sim.job.glass.farmer.Putting=将锻造物放入仓库}（:113）。 */
    public static final String PUTTING_IN_CHEST = "将锻造物放入仓库";
    /** 原版 {@code container.sim.JobTaskCheesemaker1=制作奶酪}（JobCheesemaker:51）。 */
    public static final String MAKING_CHEESE = "制作奶酪";
    /** 原版 {@code container.sim.WAITINGFORCHEST=附近没有箱子}（JobMiner:52）。 */
    public static final String WAITING_FOR_CHEST = "附近没有箱子";
    /** 原版 {@code container.sim.job.dairy.farmer.chests=不行,箱子都满了}（JobMiner:57）。 */
    public static final String CHESTS_FULL = "不行,箱子都满了";
    /** 原版 {@code container.sim.Mining10=开采}（JobMiner:87，后接方块名）。 */
    public static final String MINING = "开采";
    /** 原版 {@code container.sim.job.crop.farmer.Tilling=锄地}（JobTaskFarmer:94）。 */
    public static final String TILLING = "锄地";
    /** 原版 {@code container.sim.job.crop.farmer.Planting=种植}（JobTaskFarmerPlant）。 */
    public static final String PLANTING = "种植";
    /** 原版 {@code container.sim.job.crop.farmer.Harvesting=收获}（JobTaskFarmerHarvest）。 */
    public static final String HARVESTING = "收获";
    /** 原版 {@code container.sim.job.crop.farmer.no_seeds=没有种子}（JobTaskFarmerPlant）。 */
    public static final String NO_SEEDS = "没有种子";
    /** 原版 {@code container.sim.job.crop.farmer.Arrived=到达农场}（JobFarmer）。 */
    public static final String ARRIVED_FARM = "到达农场";

    // ---- 畜牧场（原版 JobTaskSpawnLivestock / HarvestAnimal / ButcherAnimal / JobTaskIdle）----
    /** container.sim.job_task_Spawn1=繁殖牲畜 */
    public static final String SPAWNING_LIVESTOCK = "繁殖牲畜";
    /** container.sim.job.crop.farmer.Tending1=照料 */
    public static final String TENDING = "照料";
    /** container.sim.job_task_Butcher1=屠宰牲畜 */
    public static final String BUTCHERING = "屠宰牲畜";
    /** container.sim.MILKING=挤牛奶 */
    public static final String MILKING = "挤牛奶";
    /** container.sim.SHEARING=剪羊毛 */
    public static final String SHEARING = "剪羊毛";

    // ---- 服务 / 巡逻（原版 JobFlower/JobMerchant/JobBarefootDoctor/JobAccoucheur/JobSoldier）----
    /** container.sim.job.serving_customers=服务客户 */
    public static final String SERVING_CUSTOMERS = "服务客户";
    /** container.sim.ONPATROL=巡逻 */
    public static final String ON_PATROL = "巡逻";
    /** container.sim.ATTACKING=攻击 */
    public static final String ATTACKING = "攻击";

    // ---------------------------------------------------------------- 地形规划（JobTaskTerrain，逐字对齐 zh_cn.lang:505-518）
    /** container.sim.job.terra.farmer.Please */
    public static final String TERRA_PLEASE_CHEST = "请将至少一个箱子放在箱子附近。";
    /** container.sim.job.terra.farmer.choose */
    public static final String TERRA_CHOOSE = "请选择一个地形形成选项";
    /** container.sim.job.terra.farmer.Scanning */
    public static final String TERRA_SCANNING = "扫描地形...";
    /** container.sim.job.terra.farmer.Nothing */
    public static final String TERRA_NOTHING = "没有什么要规划的！";
    /** container.sim.job.terra.farmer.terraformed */
    public static final String TERRA_TERRAFORMED = "这里没有任何东西能以这种方式被规划";
    /** container.sim.job.terra.farmer.process */
    public static final String TERRA_PROCESS = "开始地形规划";
    /** container.sim.job.terra.farmer.dirt */
    public static final String TERRA_DIRT = "我需要更多的泥土！";
    /** container.sim.job.terra.farmer.saplings */
    public static final String TERRA_SAPLINGS = "没有树苗了放一些在箱子里";
    /** container.sim.job.terra.farmer.buckets */
    public static final String TERRA_BUCKETS = "我需要一些空桶来装熔岩。";
    /** container.sim.job.terra.farmer.water */
    public static final String TERRA_WATER = "请在箱子里放一桶水";
    /** container.sim.job.terra.farmer.Terraforming */
    public static final String TERRA_TERRAFORMING = "环境改造";
    /** container.sim.job.terra.farmer.complete */
    public static final String TERRA_COMPLETE = "完成";
    /** container.sim.job.terra.farmer.has_completed */
    public static final String TERRA_HAS_COMPLETED = "已经完成了地形规划";
    /** container.sim.Vocation16=规划师 */
    public static final String JOB_TERRAFORMER = "规划师";
    /** container.sim.job.builder_Awaiting_terrainType=等待规划工作 */
    public static final String TERRA_AWAITING = "等待规划工作";
    /** container.sim.JobBuilder2=没有钱付给我！ */
    public static final String NO_MONEY_BUILDER = "没有钱付给我！";
    /** container.sim.job.builder_constructor_levelled=刚刚升级到建造者等级 */
    public static final String BUILDER_LEVELLED = "刚刚升级到建造者等级";
    /** container.sim.packetTerra1..9 */
    public static final String[] TERRAIN_NAMES = {
            "填海", "绿化", "除草", "平整化", "超值套装", "冰川", "湿润化", "收集岩浆", "除雪"
    };

    /**
     * 按职业取手持物 itemID（原版各 {@code Job} 构造里的 {@code folk.holding = new ItemStack(...)}）。
     *
     * <p>出处：{@code npcCode/job/JobBaker.java:36}（tinSpade）、{@code JobButcher.java:26}
     * （tinAxe）、{@code JobMiner.java:31}（tinPickaxe）、{@code JobFarmer.java:25}（tinHoe）、
     * {@code JobLumberjack.java:26}（tinAxe）、{@code JobCheesemaker.java:22}（itemCheese）、
     * {@code JobDairyFarmer.java:24}（milk bucket）、{@code JobEggFarmer.java:23}（egg）、
     * {@code JobATM.java:20}（gold block）、{@code JobMerchant.java:20}（emerald）、
     * {@code JobBarefootDoctor.java:20} / {@code JobAccoucheur.java:20}（potion）、
     * {@code JobFlower.java:20}（flower pot）、{@code JobGlassMaker.java:27}（sand）、
     * {@code JobBrickMaker.java:28}（clay）。MITE 无对应物时返回 -1（空手）。</p>
     */
    public static int holdingFor(String jobTitle, int workBoxType) {
        if (workBoxType == 0) {
            return com.trhsy.sim.item.SimItems.TIN_AXE.itemID;
        }
        if (workBoxType == 1) {
            return com.trhsy.sim.item.SimItems.TIN_PICKAXE.itemID;
        }
        if (workBoxType == 2) {
            return -1; // 原版 JobCourier 不设 holding
        }
        if (jobTitle == null) {
            return -1;
        }
        switch (jobTitle) {
            case "面包师":
            case "汉堡店老板":
            case "麦当劳老板":
            case "食品商":
            case "制糖师":
                return com.trhsy.sim.item.SimItems.TIN_SHOVEL.itemID;
            case "屠夫":
            case "酒保":
            case "伐木工":
                return com.trhsy.sim.item.SimItems.TIN_AXE.itemID;
            case "矿工":
                return com.trhsy.sim.item.SimItems.TIN_PICKAXE.itemID;
            case "农民":
            case "建筑商":
                return com.trhsy.sim.item.SimItems.TIN_HOE.itemID;
            case "士兵":
                return com.trhsy.sim.item.SimItems.TIN_SWORD.itemID;
            case "奶酪匠":
                return net.minecraft.Item.cheese.itemID;
            case "牛奶农":
                return com.trhsy.sim.item.SimItems.BUCKET_MILK.itemID;
            case "鸡蛋农":
                return net.minecraft.Item.egg.itemID;
            case "玻璃制造商":
                return net.minecraft.Block.sand.blockID;
            case "板砖工匠":
                return net.minecraft.Item.clay.itemID;
            case "行长":
                return net.minecraft.Block.blockGold.blockID;
            case "杂货商":
                return net.minecraft.Item.emerald.itemID;
            case "赤脚大夫":
            case "妇产科医生":
                return net.minecraft.Item.potion.itemID;
            case "插花师":
                return net.minecraft.Item.flowerPot.itemID;
            default:
                return -1;
        }
    }

    private SimNpcText() {
    }

    /**
     * 饥饿四档文本。原版 {@code NpcData.getHunger()} 用 0~10 的 hunger，
     * 阈值 {@code >8 / >4 / >1 / else}（:1329-1336）；本树已对齐为 0~10 制，
     * 直接套用原版阈值（含原版 1~4 档返回「快饿死了」、
     * &lt;=1 档返回「非常饿」的键值顺序）。
     */
    public static String hungerText(double hunger) {
        if (hunger > 8.0D) {
            return HUNGER_FULL;
        }
        if (hunger > 4.0D) {
            return HUNGER_PECKISH;
        }
        if (hunger > 1.0D) {
            return HUNGER_DYING;
        }
        return HUNGER_STARVING;
    }

    /** 工作箱类型 → 职业名（原版 Vocation 键）。 */
    public static String workBoxJob(int workBoxType) {
        switch (workBoxType) {
            case 0:
                return JOB_LIVESTOCK;
            case 1:
                return JOB_MINER;
            case 2:
                return JOB_COURIER;
            default:
                return JOB_FARMER;
        }
    }
}
