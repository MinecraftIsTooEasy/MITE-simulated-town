package com.trhsy.sim.creativetab;

import net.minecraft.CreativeModeTab;

/**
 * 模拟城市 —— 创造页（FML 1.4.2 版）。
 *
 * <p>FML 1.4.2 没有 Glacier 的 {@code GlacierCreativeTabs}，而 MITE 的
 * {@code CreativeModeTab.creativeTabArray} 是定长 12 的数组且 0-11 全部占满
 * （clinit 字节码实证），自建标签页没有空闲槽位。
 * 故本移植复用 MITE 原生创造页：锡锭/锡粒 → 材料(tabMaterials=l)、
 * 工具 → 工具(tabTools=i)、护甲 → 战斗(tabCombat=j)、食物 → 食物(tabFood=h)、
 * 方块 → 建筑方块(tabBlock=b)。
 */
public final class SimCreativeTabs {

    /** 材料页（锡锭/锡粒/启动卷轴等）。 */
    public static final CreativeModeTab TAB = CreativeModeTab.tabMaterials;
    /** 建筑方块页（锡块/锡矿/复合砖/奶酪块/控制箱/灯箱/各工作箱/标记棒/锡工作台）。 */
    public static final CreativeModeTab TAB_BLOCK = CreativeModeTab.tabBlock;
    /** 工具页（锡镐/锹/斧/锄/镢/战斧/战锤/镰/手斧/剪刀/刀）。 */
    public static final CreativeModeTab TAB_TOOLS = CreativeModeTab.tabTools;
    /** 战斗页（锡剑 + 锡头盔/胸甲/腿甲/靴）。 */
    public static final CreativeModeTab TAB_COMBAT = CreativeModeTab.tabCombat;
    /** 食物页（汉堡/芝士堡/薯条/啤酒）。 */
    public static final CreativeModeTab TAB_FOOD = CreativeModeTab.tabFood;

    private SimCreativeTabs() {
    }

    /** preInit 触发类加载（保持与旧版 SimEvent 调用点兼容）。 */
    public static void register() {
        // 创造页复用 MITE 原生 tab，无需注册
    }
}
