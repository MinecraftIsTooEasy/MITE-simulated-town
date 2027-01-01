package com.trhsy.sim;

import com.google.common.eventbus.Subscribe;
import net.xiaoyu233.fml.reload.event.LanguageResourceReloadEvent;
import net.xiaoyu233.fml.reload.event.MITEEvents;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.Timer;
import java.util.TimerTask;

/**
 * 模拟城市 —— 翻译注入（FML 1.4.2 专用）。
 *
 * <p><b>根因</b>：FML 1.4.2 的 {@code Translations} 静态表<b>游戏根本不读</b>
 * （全项目零引用），是张死表；而 MITE 的翻译链是
 * {@code Translator → bu(LocaleI18n) → bv(LocaleLanguage)}，实时表在 {@code bv} 的实例字段 {@code d}。
 * 运行时混淆名已在 1.6.4-MITE.jar 字节码核实：{@code bu.a} 持有 {@code bv} 单例，{@code bv.d} 是翻译 Map。</p>
 *
 * <p><b>解法（双通道 + 确定性重注入）</b>：
 * <ol>
 *   <li><b>官方通道</b>：订阅 {@link LanguageResourceReloadEvent}（FML 在加载每种语言时 post，
 *       携带该语言的翻译 Map 与 languageKey），把本 mod 对应语言条目 putAll 进事件表；</li>
 *   <li><b>实时通道</b>：同一时刻直接反射灌进 {@code bu.a.d}（MITE 实时翻译表）。
 *       FML 1.4.2 的注入回调 {@code a(List)} 是空壳，事件表未必回流到 {@code bv.d}，
 *       故必须直接注入才能保证物品/方块名真正显示；</li>
 *   <li><b>确定性重注入</b>：游戏启动后（locale 完全就绪）用 Timer 再灌一次，并按<b>实时表里
 *       已加载的原版键</b>推断当前语言，避免事件时序/被后续加载覆盖导致串语言或漏注入。</li>
 * </ol>
 * 每次注入都按当前语言选对应语种，绝不串语言。</p>
 *
 * <p><b>注意</b>：{@code bv.a(Map)} 是 clear+putAll，会清空原版翻译，<b>禁用</b>；
 * 这里只 {@code putAll} 进 {@code bv.d}，绝不 clear。</p>
 */
public final class SimLang {

    private static final String ZH_CN =
            "container.sim.title=丨 模拟城市 丨\n" +
            "container.sim.config_name1=模拟城市游戏配置\n" +
            "container.sim.config_name2=模拟城市 NPC 名称设置\n" +
            "configgui.title=模拟城市配置\n" +
            "tile.controlBox.name=控制箱\n" +
            "tile.controlBox.top.name=建筑盒控制箱\n" +
            "tile.controlBox.atm.name=银行控制箱\n" +
            "tile.controlBox.other.name=其他控制箱\n" +
            "tile.constructor_box.name=建筑箱\n" +
            "tile.city_box.name=城市箱\n" +
            "tile.farmingBox.name=养殖箱\n" +
            "tile.miningBox.name=采矿箱\n" +
            "tile.pathBox.name=路径箱\n" +
            "tile.markerBar.name=标记棒\n" +
            "tile.lightBox.name=灯箱\n" +
            "tile.lightBox.white.name=白色灯箱\n" +
            "tile.lightBox.red.name=红色灯箱\n" +
            "tile.lightBox.orange.name=橙色灯箱\n" +
            "tile.lightBox.yellow.name=黄色灯箱\n" +
            "tile.lightBox.green.name=绿色灯箱\n" +
            "tile.lightBox.blue.name=蓝色灯箱\n" +
            "tile.lightBox.purple.name=紫色灯箱\n" +
            "tile.lightBox.rainbow.name=彩色灯箱\n" +
            "tile.livingBlock.name=地毯\n" +
            "tile.livingBlock.white.name=白色地毯\n" +
            "tile.livingBlock.orange.name=橙色地毯\n" +
            "tile.livingBlock.magenta.name=品红色地毯\n" +
            "tile.livingBlock.lightblue.name=浅蓝色地毯\n" +
            "tile.livingBlock.yellow.name=黄色地毯\n" +
            "tile.livingBlock.lime.name=浅绿色地毯\n" +
            "tile.livingBlock.pink.name=粉色地毯\n" +
            "tile.livingBlock.gray.name=灰色地毯\n" +
            "tile.livingBlock.silver.name=银白色地毯\n" +
            "tile.livingBlock.cyan.name=青色地毯\n" +
            "tile.livingBlock.purple.name=紫色地毯\n" +
            "tile.livingBlock.blue.name=蓝色地毯\n" +
            "tile.livingBlock.brown.name=棕色地毯\n" +
            "tile.livingBlock.green.name=绿色地毯\n" +
            "tile.livingBlock.red.name=红色地毯\n" +
            "tile.livingBlock.black.name=黑色地毯\n" +
            "tile.compositeBrick.name=复合砖\n" +
            "tile.blockSpecial.name=空气\n" +
            "tile.blockCarbonDioxide.name=二氧化碳\n" +
            "tile.blockRadiationGas.name=辐射气体\n" +
            "tile.blockSulphurDioxide.name=二氧化硫\n" +
            "tile.blockGasDispenser.carbonDioxide.name=二氧化碳充气机\n" +
            "tile.blockGasDispenser.sulphurDioxide.name=二氧化硫充气机\n" +
            "tile.blockGasDispenser.radiationGas.name=辐射气体充气机\n" +
            "tile.windmill.name=风车\n" +
            "tile.cheeseBlock.name=奶酪块\n" +
            "tile.fluidMilk.name=液体奶\n" +
            "tile.tinOre.name=锡矿石\n" +
            "tile.tinBlock.name=锡块\n" +
            "item.tinIngot.name=锡锭\n" +
            "item.tinNugget.name=锡粒\n" +
            "item.tinPickaxe.name=锡镐\n" +
            "item.tinShovel.name=锡铲\n" +
            "item.tinAxe.name=锡斧\n" +
            "item.tinHoe.name=锡锄\n" +
            "item.tinSword.name=锡剑\n" +
            "item.tinHelmet.name=锡头盔\n" +
            "item.tinChestplate.name=锡胸甲\n" +
            "item.tinLeggings.name=锡护腿\n" +
            "item.tinBoots.name=锡靴子\n" +
            "item.simReel.name=模拟城市启动卷轴\n" +
            "container.sim.copper_ingot=用来合成铜制工具\n" +
            "container.sim.tin_ingot=用来合成锡制工具\n" +
            "item.foodBurger.name=汉堡\n" +
            "item.foodCheeseburger.name=芝士汉堡\n" +
            "item.foodFries.name=炸薯条\n" +
            "item.drinkBeer.name=啤酒\n" +
            "chat.sim.saving=模拟城市mod即将保存城市数据 期间可能卡顿\n" +
            "block.sim.control_box.tooltip=控制箱：右键打开管理界面\n" +
            "block.sim.composite_brick.tooltip=复合砖：高强度建筑材料，可用镐开采\n" +
            "block.sim.cheeseBlock.tooltip=奶酪块，用户制作奶酪汉堡\n" +
            "entity.sim:npc.name=市民\n" +
            "item.tinMattock.name=锡镢\n" +
            "item.tinBattleAxe.name=锡战斧\n" +
            "item.tinWarHammer.name=锡战锤\n" +
            "item.tinScythe.name=锡镰\n" +
            "item.tinHatchet.name=锡手斧\n" +
            "item.tinShears.name=锡剪\n" +
            "item.tinKnife.name=锡刀\n" +
            "tile.tinWorkbench.name=锡工作台\n" +
            "item.tinChain.name=锡锁链\n" +
            "item.tinChainHelmet.name=锡锁链头盔\n" +
            "item.tinChainChestplate.name=锡锁链胸甲\n" +
            "item.tinChainLeggings.name=锡锁链护腿\n" +
            "item.tinChainBoots.name=锡锁链靴子\n" +
            "item.tinCoin.name=锡币\n" +
            "tile.tinAnvil.name=锡砧\n" +
            "tile.tinAnvil.intact.name=锡砧\n" +
            "tile.tinAnvil.slightlyDamaged.name=锡砧（轻微损坏）\n" +
            "tile.tinAnvil.veryDamaged.name=锡砧（严重损坏）\n" +
            "config.tab.generic=模拟城市设置\n" +
            "config.tab.generic.comment=市民姓名风格、蓝图语言、备份间隔、寻路尝试次数。\n" +
            "config.name.npcNameStyle=市民姓名风格\n" +
            "config.comment.npcNameStyle=决定市民叫什么、用哪种语言的表。跟随游戏语言=按当前客户端语言自动选中文或英文表（原版行为）；强制中文/英文则无视游戏语言。名字表照抄原版，名按性别取，全名顺序跟随该风格（英文「名 姓」、中文「姓 名」）。\n" +
            "config.enum.npcNameStyle.AUTO=跟随游戏语言\n" +
            "config.enum.npcNameStyle.ZH=强制中文名\n" +
            "config.enum.npcNameStyle.EN=强制英文名\n" +
            "config.name.blueprintLanguage=建筑蓝图语言\n" +
            "config.comment.blueprintLanguage=预留项目前无效。蓝图资源尚未按语言分目录，改了不会有任何效果。\n" +
            "config.enum.blueprintLanguage.ZH_CN=简体中文\n" +
            "config.enum.blueprintLanguage.EN_US=英文\n" +
            "config.name.autoSaveInterval=定时备份间隔（秒）\n" +
            "config.comment.autoSaveInterval=城市数据自动备份的间隔秒数。默认 300 秒=5分钟，可设范围 30~3600 秒。间隔越短越安全，但硬盘写入也越频繁。存档写在存档目录下sim/backup/，只保留最近 5 份。\n" +
            "config.name.maxPathAttempts=NPC 寻路最大尝试次数\n" +
            "config.comment.maxPathAttempts=预留项目前无效。市民寻路失败时最多重试多少次的上限尚未接入寻路代码，改了不会有任何效果。\n" +
            "itemGroup.SimulatedTown=模拟城市\n" +
            "itemGroup.search=搜索\n" +
            "itemGroup.inventory=物品栏\n" +
            "tile.toolbench.tin.name=锡工作台\n";
    private static final String ZH_TW =
            "container.sim.title=丨 模擬城市 丨\n" +
            "container.sim.config_name1=模擬城市遊戲配置\n" +
            "container.sim.config_name2=模擬城市 NPC 名稱設置\n" +
            "configgui.title=模擬城市配置\n" +
            "tile.controlBox.name=控制箱\n" +
            "tile.controlBox.top.name=建築盒控制箱\n" +
            "tile.controlBox.atm.name=銀行控制箱\n" +
            "tile.controlBox.other.name=其他控制箱\n" +
            "tile.constructor_box.name=建築箱\n" +
            "tile.city_box.name=城市箱\n" +
            "tile.farmingBox.name=養殖箱\n" +
            "tile.miningBox.name=採礦箱\n" +
            "tile.pathBox.name=路徑箱\n" +
            "tile.markerBar.name=標記棒\n" +
            "tile.lightBox.name=燈箱\n" +
            "tile.lightBox.white.name=白色燈箱\n" +
            "tile.lightBox.red.name=紅色燈箱\n" +
            "tile.lightBox.orange.name=橙色燈箱\n" +
            "tile.lightBox.yellow.name=黃色燈箱\n" +
            "tile.lightBox.green.name=綠色燈箱\n" +
            "tile.lightBox.blue.name=藍色燈箱\n" +
            "tile.lightBox.purple.name=紫色燈箱\n" +
            "tile.lightBox.rainbow.name=彩色燈箱\n" +
            "tile.livingBlock.name=地毯\n" +
            "tile.livingBlock.white.name=白色地毯\n" +
            "tile.livingBlock.orange.name=橙色地毯\n" +
            "tile.livingBlock.magenta.name=品紅色地毯\n" +
            "tile.livingBlock.lightblue.name=淺藍色地毯\n" +
            "tile.livingBlock.yellow.name=黃色地毯\n" +
            "tile.livingBlock.lime.name=淺綠色地毯\n" +
            "tile.livingBlock.pink.name=粉色地毯\n" +
            "tile.livingBlock.gray.name=灰色地毯\n" +
            "tile.livingBlock.silver.name=銀白色地毯\n" +
            "tile.livingBlock.cyan.name=青色地毯\n" +
            "tile.livingBlock.purple.name=紫色地毯\n" +
            "tile.livingBlock.blue.name=藍色地毯\n" +
            "tile.livingBlock.brown.name=棕色地毯\n" +
            "tile.livingBlock.green.name=綠色地毯\n" +
            "tile.livingBlock.red.name=紅色地毯\n" +
            "tile.livingBlock.black.name=黑色地毯\n" +
            "tile.compositeBrick.name=複合磚\n" +
            "tile.blockSpecial.name=空氣\n" +
            "tile.blockCarbonDioxide.name=二氧化碳\n" +
            "tile.blockRadiationGas.name=輻射氣體\n" +
            "tile.blockSulphurDioxide.name=二氧化硫\n" +
            "tile.blockGasDispenser.carbonDioxide.name=二氧化碳充氣機\n" +
            "tile.blockGasDispenser.sulphurDioxide.name=二氧化硫充氣機\n" +
            "tile.blockGasDispenser.radiationGas.name=輻射氣體充氣機\n" +
            "tile.windmill.name=風車\n" +
            "tile.cheeseBlock.name=奶酪塊\n" +
            "tile.fluidMilk.name=液體奶\n" +
            "tile.tinOre.name=錫礦石\n" +
            "tile.tinBlock.name=錫塊\n" +
            "item.tinIngot.name=錫錠\n" +
            "item.tinNugget.name=錫粒\n" +
            "item.tinPickaxe.name=錫鎬\n" +
            "item.tinShovel.name=錫鏟\n" +
            "item.tinAxe.name=錫斧\n" +
            "item.tinHoe.name=錫鋤\n" +
            "item.tinSword.name=錫劍\n" +
            "item.tinHelmet.name=錫頭盔\n" +
            "item.tinChestplate.name=錫胸甲\n" +
            "item.tinLeggings.name=錫護腿\n" +
            "item.tinBoots.name=錫靴子\n" +
            "item.simReel.name=模擬城市啟動卷軸\n" +
            "container.sim.copper_ingot=用來合成銅製工具\n" +
            "container.sim.tin_ingot=用來合成錫製工具\n" +
            "item.foodBurger.name=漢堡\n" +
            "item.foodCheeseburger.name=芝士漢堡\n" +
            "item.foodFries.name=炸薯條\n" +
            "item.drinkBeer.name=啤酒\n" +
            "chat.sim.saving=模擬城市mod即將保存城市數據 期間可能卡頓\n" +
            "block.sim.control_box.tooltip=控制箱：右鍵打開管理界面\n" +
            "block.sim.composite_brick.tooltip=複合磚：高強度建築材料，可用鎬開採\n" +
            "block.sim.cheeseBlock.tooltip=奶酪塊，用戶製作奶酪漢堡\n" +
            "entity.sim:npc.name=市民\n" +
            "item.tinMattock.name=錫鎬\n" +
            "item.tinBattleAxe.name=錫戰斧\n" +
            "item.tinWarHammer.name=錫戰鎚\n" +
            "item.tinScythe.name=錫鐮\n" +
            "item.tinHatchet.name=錫手斧\n" +
            "item.tinShears.name=錫剪\n" +
            "item.tinKnife.name=錫刀\n" +
            "tile.tinWorkbench.name=錫工作台\n" +
            "item.tinChain.name=錫鎖鏈\n" +
            "item.tinChainHelmet.name=錫鎖鏈頭盔\n" +
            "item.tinChainChestplate.name=錫鎖鏈胸甲\n" +
            "item.tinChainLeggings.name=錫鎖鏈護腿\n" +
            "item.tinChainBoots.name=錫鎖鏈靴子\n" +
            "item.tinCoin.name=錫幣\n" +
            "tile.tinAnvil.name=錫砧\n" +
            "tile.tinAnvil.intact.name=錫砧\n" +
            "tile.tinAnvil.slightlyDamaged.name=錫砧（輕微損壞）\n" +
            "tile.tinAnvil.veryDamaged.name=錫砧（嚴重損壞）\n" +
            "config.tab.generic=模擬城市設定\n" +
            "config.tab.generic.comment=市民姓名風格、藍圖語言、備份間隔、尋路嘗試次數。\n" +
            "config.name.npcNameStyle=市民姓名風格\n" +
            "config.comment.npcNameStyle=決定市民叫什麼、用哪種語言的表。跟隨遊戲語言=按目前用戶端語言自動選中文或英文表（原版行為）；強制中文/英文則無視遊戲語言。全名順序跟隨該風格（英文「名 姓」、中文「姓 名」）。\n" +
            "config.enum.npcNameStyle.AUTO=跟隨遊戲語言\n" +
            "config.enum.npcNameStyle.ZH=強制中文名\n" +
            "config.enum.npcNameStyle.EN=強制英文名\n" +
            "config.name.blueprintLanguage=建築藍圖語言\n" +
            "config.comment.blueprintLanguage=預留項目目前無效。藍圖資源尚未按語言分目錄，改了不會有任何效果。\n" +
            "config.enum.blueprintLanguage.ZH_CN=簡體中文\n" +
            "config.enum.blueprintLanguage.EN_US=英文\n" +
            "config.name.autoSaveInterval=定時備份間隔（秒）\n" +
            "config.comment.autoSaveInterval=城市資料自動備份的間隔秒數。預設 300 秒=5 分鐘，可設範圍 30~3600 秒。間隔越短越安全，但硬碟寫入也越頻繁。存檔寫在存檔目錄下sim/backup/，只保留最近 5 份。\n" +
            "config.name.maxPathAttempts=NPC 尋路最大嘗試次數\n" +
            "config.comment.maxPathAttempts=預留項目目前無效。市民尋路失敗時最多重試多少次的上限尚未接入尋路程式碼，改了不會有任何效果。\n" +
            "itemGroup.SimulatedTown=模擬城市\n" +
            "itemGroup.search=搜尋\n" +
            "itemGroup.inventory=物品欄\n" +
            "tile.toolbench.tin.name=錫工作台\n";
    private static final String EN_US =
            "container.sim.title=| Simulated Town |\n" +
            "container.sim.config_name1=Sim game configuration\n" +
            "container.sim.config_name2=sim npc names\n" +
            "configgui.title=sim config gui\n" +
            "tile.controlBox.name=control box\n" +
            "tile.controlBox.top.name=control box\n" +
            "tile.controlBox.atm.name=ATM control box\n" +
            "tile.controlBox.other.name=other control box\n" +
            "tile.constructor_box.name=constructor box\n" +
            "tile.city_box.name=city box\n" +
            "tile.farmingBox.name=farming box\n" +
            "tile.miningBox.name=mining box\n" +
            "tile.pathBox.name=path box\n" +
            "tile.markerBar.name=marker bar\n" +
            "tile.lightBox.name=light block\n" +
            "tile.lightBox.white.name=white light block\n" +
            "tile.lightBox.red.name=red light block\n" +
            "tile.lightBox.orange.name=orange light block\n" +
            "tile.lightBox.yellow.name=yellow light block\n" +
            "tile.lightBox.green.name=green light block\n" +
            "tile.lightBox.blue.name=blue light block\n" +
            "tile.lightBox.purple.name=purple light block\n" +
            "tile.lightBox.rainbow.name=rainbow light block\n" +
            "tile.livingBlock.name=carpet\n" +
            "tile.livingBlock.white.name=white carpet\n" +
            "tile.livingBlock.orange.name=orange carpet\n" +
            "tile.livingBlock.magenta.name=magenta carpet\n" +
            "tile.livingBlock.lightblue.name=light blue carpet\n" +
            "tile.livingBlock.yellow.name=yellow carpet\n" +
            "tile.livingBlock.lime.name=lime carpet\n" +
            "tile.livingBlock.pink.name=pink carpet\n" +
            "tile.livingBlock.gray.name=gray carpet\n" +
            "tile.livingBlock.silver.name=silver carpet\n" +
            "tile.livingBlock.cyan.name=cyan carpet\n" +
            "tile.livingBlock.purple.name=purple carpet\n" +
            "tile.livingBlock.blue.name=blue carpet\n" +
            "tile.livingBlock.brown.name=brown carpet\n" +
            "tile.livingBlock.green.name=green carpet\n" +
            "tile.livingBlock.red.name=red carpet\n" +
            "tile.livingBlock.black.name=black carpet\n" +
            "tile.compositeBrick.name=composite brick\n" +
            "tile.blockSpecial.name=air\n" +
            "tile.blockCarbonDioxide.name=Carbon Dioxide\n" +
            "tile.blockRadiationGas.name=Radiation Gas\n" +
            "tile.blockSulphurDioxide.name=Sulphur Dioxide\n" +
            "tile.blockGasDispenser.carbonDioxide.name=carbon dioxide dispenser\n" +
            "tile.blockGasDispenser.sulphurDioxide.name=sulphur dioxide dispenser\n" +
            "tile.blockGasDispenser.radiationGas.name=radiation gas dispenser\n" +
            "tile.windmill.name=Windmill\n" +
            "tile.cheeseBlock.name=cheese block\n" +
            "tile.fluidMilk.name=fluid Milk\n" +
            "tile.tinOre.name=tin ore\n" +
            "tile.tinBlock.name=block of tin\n" +
            "item.tinIngot.name=tin ingot\n" +
            "item.tinNugget.name=tin nugget\n" +
            "item.tinPickaxe.name=tin pickaxe\n" +
            "item.tinShovel.name=tin shovel\n" +
            "item.tinAxe.name=tin axe\n" +
            "item.tinHoe.name=tin hoe\n" +
            "item.tinSword.name=tin sword\n" +
            "item.tinHelmet.name=tin helmet\n" +
            "item.tinChestplate.name=tin chestplate\n" +
            "item.tinLeggings.name=tin leggings\n" +
            "item.tinBoots.name=tin boots\n" +
            "item.simReel.name=Sim-U-Loader\n" +
            "container.sim.copper_ingot=used to craft copper tools\n" +
            "container.sim.tin_ingot=used to craft tin tools\n" +
            "item.foodBurger.name=Burger\n" +
            "item.foodCheeseburger.name=Cheeseburger\n" +
            "item.foodFries.name=Fries\n" +
            "item.drinkBeer.name=Beer\n" +
            "chat.sim.saving=Simulated Town is about to save city data. Brief lag is possible.\n" +
            "block.sim.control_box.tooltip=Control box: right click to open the management screen\n" +
            "block.sim.composite_brick.tooltip=Composite brick: high strength building material, mineable with a pickaxe\n" +
            "block.sim.cheeseBlock.tooltip=Cheese chunks, users make cheese burgers\n" +
            "entity.sim:npc.name=Citizen\n" +
            "item.tinMattock.name=Tin Mattock\n" +
            "item.tinBattleAxe.name=Tin Battle Axe\n" +
            "item.tinWarHammer.name=Tin War Hammer\n" +
            "item.tinScythe.name=Tin Scythe\n" +
            "item.tinHatchet.name=Tin Hatchet\n" +
            "item.tinShears.name=Tin Shears\n" +
            "item.tinKnife.name=Tin Knife\n" +
            "tile.tinWorkbench.name=Tin Workbench\n" +
            "item.tinChain.name=Tin Chain\n" +
            "item.tinChainHelmet.name=Tin Chainmail Helmet\n" +
            "item.tinChainChestplate.name=Tin Chainmail Chestplate\n" +
            "item.tinChainLeggings.name=Tin Chainmail Leggings\n" +
            "item.tinChainBoots.name=Tin Chainmail Boots\n" +
            "item.tinCoin.name=Tin Coin\n" +
            "tile.tinAnvil.name=Tin Anvil\n" +
            "tile.tinAnvil.intact.name=Tin Anvil\n" +
            "tile.tinAnvil.slightlyDamaged.name=Tin Anvil (Slightly Damaged)\n" +
            "tile.tinAnvil.veryDamaged.name=Tin Anvil (Very Damaged)\n" +
            "config.tab.generic=Simulated Town Settings\n" +
            "config.tab.generic.comment=NPC name style, blueprint language, backup interval, pathfinding attempts.\n" +
            "config.name.npcNameStyle=NPC Name Style\n" +
            "config.comment.npcNameStyle=Decides what NPCs are called and which name table is used. Follow Game Language picks the Chinese or English table automatically based on the current client language (vanilla behaviour); Forced Chinese/English ignores the game language. The full name order follows this style (English \"Given Family\", Chinese \"Family Given\").\n" +
            "config.enum.npcNameStyle.AUTO=Follow Game Language\n" +
            "config.enum.npcNameStyle.ZH=Forced Chinese Names\n" +
            "config.enum.npcNameStyle.EN=Forced English Names\n" +
            "config.name.blueprintLanguage=Blueprint Language\n" +
            "config.comment.blueprintLanguage=Reserved, currently has no effect. Blueprint assets are not split by language yet, so changing this does nothing.\n" +
            "config.enum.blueprintLanguage.ZH_CN=Simplified Chinese\n" +
            "config.enum.blueprintLanguage.EN_US=English\n" +
            "config.name.autoSaveInterval=Auto Backup Interval (seconds)\n" +
            "config.comment.autoSaveInterval=How often the city data is backed up automatically, in seconds. Default 300 = 5 minutes, allowed range 30-3600. Shorter intervals are safer but write to disk more often. Backups go to sim/backup/ inside the save folder and only the 5 most recent are kept.\n" +
            "config.name.maxPathAttempts=Max NPC Pathfinding Attempts\n" +
            "config.comment.maxPathAttempts=Reserved, currently has no effect. The retry cap for NPC pathfinding is not wired into the pathfinding code yet, so changing this does nothing.\n" +
            "itemGroup.SimulatedTown=Simulated Town\n" +
            "itemGroup.search=Search\n" +
            "itemGroup.inventory=Inventory\n" +
            "tile.toolbench.tin.name=Tin Workbench\n";

    private SimLang() {
    }

    /** 在 postInit 调用：订阅语言重载事件 + 调度确定性延迟重注入。 */
    public static void init() {
        MITEEvents.MITE_EVENT_BUS.register(new LangHandler());
        scheduleReinject();
    }

    /** 语言重载事件处理器——FML 在加载每种语言时 post，附带来语言 key 与实时翻译表。 */
    public static final class LangHandler {
        @Subscribe
        public void onLanguageReload(LanguageResourceReloadEvent event) {
            String key = event.getLanguageKey();
            Map<String, String> map = mapForLocale(key);
            if (map == null || map.isEmpty()) {
                return;
            }
            // 官方通道：写入事件携带的翻译表（FML 设计意图）
            try {
                event.getTranslation().putAll(map);
            } catch (Throwable ignored) {
            }
            // 实时通道：直接灌进 MITE 实时翻译表（bu.a.d）
            injectLive(key, map);
            SimMod.LOGGER.info("[Sim] 已注入翻译 {} 条（locale={}）", map.size(), key);
            // 事件可能在基础翻译加载之前触发，稍后确定性重注入以兜底
            scheduleDelayedReinject();
        }
    }

    /** 立即按事件语言 key 选对应语种。 */
    private static Map<String, String> mapForLocale(String key) {
        if (key == null) {
            return parse(ZH_CN);
        }
        if (key.startsWith("zh_TW") || key.contains("TW")) {
            return parse(ZH_TW);
        }
        if (key.startsWith("zh")) {
            return parse(ZH_CN);
        }
        if (key.startsWith("en")) {
            return parse(EN_US);
        }
        return parse(ZH_CN);
    }

    /** 读实时翻译表，按当前已加载的原版键推断语言（zh_CN/zh_TW/en_US）。 */
    private static Map<String, String> mapForLiveLocale() {
        String locale = detectLocaleFromLive();
        if ("en_US".equals(locale)) {
            return parse(EN_US);
        }
        if ("zh_TW".equals(locale)) {
            return parse(ZH_TW);
        }
        return parse(ZH_CN);
    }

    /** 确定性重注入：游戏启动后、locale 完全就绪时再灌一次，规避事件时序/被覆盖。 */
    private static void ensureInjected() {
        try {
            Map<String, String> live = getLiveMap();
            if (live == null) {
                return;
            }
            Map<String, String> map = mapForLiveLocale();
            live.putAll(map);
            SimMod.LOGGER.info("[Sim] 延迟重注入翻译 {} 条", map.size());
        } catch (ClassNotFoundException cnfe) {
            // 服务端 / 无客户端翻译类：无需翻译，静默跳过。
        } catch (Throwable t) {
            SimMod.LOGGER.warn("[Sim] 延迟重注入跳过: {}", t.getMessage());
        }
    }

    private static void scheduleReinject() {
        try {
            Timer timer = new Timer("SimLang-reinject", true);
            timer.schedule(new TimerTask() {
                @Override
                public void run() {
                    ensureInjected();
                }
            }, 1500L);
            timer.schedule(new TimerTask() {
                @Override
                public void run() {
                    ensureInjected();
                }
            }, 4000L);
        } catch (Throwable t) {
            SimMod.LOGGER.warn("[Sim] 翻译重注入调度失败: {}", t.getMessage());
        }
    }

    private static void scheduleDelayedReinject() {
        try {
            Timer timer = new Timer("SimLang-delayed", true);
            timer.schedule(new TimerTask() {
                @Override
                public void run() {
                    ensureInjected();
                }
            }, 800L);
        } catch (Throwable ignored) {
        }
    }

    /**
     * 直接注入 MITE 实时翻译表（bu.a.d）。
     * 运行时混淆名（已在 1.6.4-MITE.jar 字节码核实）：
     *   bu = LocaleI18n，静态字段 a 持有 bv(LocaleLanguage) 实例；
     *   bv = LocaleLanguage（源自 StringTranslate.java），实例字段 d 是翻译 Map。
     */
    private static void injectLive(String localeKey, Map<String, String> map) {
        try {
            injectIntoLive(map);
        } catch (ClassNotFoundException cnfe) {
            // 服务端 / 无客户端翻译类：无需翻译，静默跳过。
        } catch (Throwable t) {
            SimMod.LOGGER.warn("[Sim] 实时翻译注入跳过(locale={}): {}", localeKey, t.getMessage());
        }
    }

    private static void injectIntoLive(Map<String, String> map) throws Exception {
        Object bvInstance = getLiveInstance();
        if (bvInstance == null) {
            return;
        }
        Field fd = bvInstance.getClass().getDeclaredField("d");
        fd.setAccessible(true);
        Object d = fd.get(bvInstance);
        if (d instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, String> live = (Map<String, String>) d;
            live.putAll(map);
        }
    }

    /** 取实时翻译 Map（bu.a.d）；取不到返回 null。 */
    @SuppressWarnings("unchecked")
    private static Map<String, String> getLiveMap() throws Exception {
        Object bvInstance = getLiveInstance();
        if (bvInstance == null) {
            return null;
        }
        Field fd = bvInstance.getClass().getDeclaredField("d");
        fd.setAccessible(true);
        Object d = fd.get(bvInstance);
        return (d instanceof Map) ? (Map<String, String>) d : null;
    }

    private static Object getLiveInstance() throws Exception {
        Class<?> bu = Class.forName("bu");
        Field fa = bu.getDeclaredField("a");
        fa.setAccessible(true);
        Object bvInstance = fa.get(null);
        if (bvInstance == null) {
            Class<?> bv = Class.forName("bv");
            Method gi = bv.getDeclaredMethod("a");
            gi.setAccessible(true);
            bvInstance = gi.invoke(null);
        }
        return bvInstance;
    }

    /** 依据实时表里某个稳定原版键的值推断当前语言（中文/英文；默认简中）。 */
    private static String detectLocaleFromLive() {
        try {
            Map<String, String> live = getLiveMap();
            if (live == null) {
                return "zh_CN";
            }
            for (String probe : new String[]{"tile.stone.name", "item.paper.name", "tile.dirt.name"}) {
                String v = live.get(probe);
                if (v == null) {
                    continue;
                }
                String lower = v.toLowerCase();
                if (lower.contains("stone") || lower.contains("paper") || lower.contains("dirt")) {
                    return "en_US";
                }
                // 非英文即视为中文（简中；繁中用户会显示简中，影响极小）
                return "zh_CN";
            }
        } catch (Throwable ignored) {
        }
        return "zh_CN";
    }

    private static Map<String, String> parse(String text) {
        Map<String, String> m = new HashMap<String, String>();
        for (String raw : text.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            int idx = line.indexOf('=');
            if (idx < 0) {
                continue;
            }
            m.put(line.substring(0, idx).trim(), line.substring(idx + 1).trim());
        }
        return m;
    }
}
