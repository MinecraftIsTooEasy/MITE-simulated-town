package com.trhsy.sim.creativetab;

import com.trhsy.sim.registry.SimBlocks;
import huix.glacier.api.extension.creativetab.GlacierCreativeTabs;
import net.minecraft.CreativeTabs;

/**
 * 模拟城市创造模式标签页。
 *
 * <p>1.6.4 原版的 {@code CreativeTabs} 构造器是 {@code public CreativeTabs(int, String)}，
 * 会把自己写进静态数组 {@code creativeTabArray}，直接用会有索引冲突风险。
 * Glacier 的 {@link GlacierCreativeTabs} 用独立列表管理新标签页，是推荐做法。
 */
public final class SimCreativeTabs {

    /** 模拟城市总标签页。 */
    public static final CreativeTabs TAB = new TabSim();

    private SimCreativeTabs() {
    }

    /** 标签页图标取控制箱。 */
    public static class TabSim extends GlacierCreativeTabs {

        public TabSim() {
            super("SimulatedTown");
        }

        @Override
        public int getTabIconItemIndex() {
            return SimBlocks.CONTROL_BOX == null ? 0 : SimBlocks.CONTROL_BOX.blockID;
        }
    }
}
