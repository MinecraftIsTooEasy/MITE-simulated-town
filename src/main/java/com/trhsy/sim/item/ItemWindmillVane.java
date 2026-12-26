package com.trhsy.sim.item;

import net.minecraft.CreativeTabs;
import net.minecraft.ItemStack;
import java.util.List;

/**
 * 风车叶片（16 色，对应原版 {@code ItemWindmillVane}）。
 *
 * <p>同 {@link ItemWindmillSails}：构造期即声明 16 个 subtype，
 * 保证 MITE {@code has_subtypes=true}。</p>
 */
public class ItemWindmillVane extends ItemWindmillPart {

    public ItemWindmillVane(int id, String unlocalizedName) {
        super(id, VANE, unlocalizedName);
    }

    @Override
    public void getSubItems(int id, CreativeTabs tab, List list) {
        for (int i = 0; i < 16; i++) {
            list.add(new ItemStack(this, 1, i));
        }
    }
}
