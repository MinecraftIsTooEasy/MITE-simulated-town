package com.trhsy.sim.item;

import net.minecraft.CreativeTabs;
import net.minecraft.ItemStack;
import java.util.List;

/**
 * 风车帆（16 色，对应原版 {@code ItemWindmillSails}）。
 *
 * <p>独立子类的必要性：MITE 的 {@code Item(int, String, int)} 在<b>构造期间</b>就调用
 * {@code getSubItems()} 计算 {@code has_subtypes}，此时基类的实例字段尚未赋值，
 * 因此在覆写方法里无条件声明 16 个 subtype，避免出现 960 条
 * "subtypes are different but item does not have subtypes" 自检错误。</p>
 */
public class ItemWindmillSails extends ItemWindmillPart {

    public ItemWindmillSails(int id, String unlocalizedName) {
        super(id, SAILS, unlocalizedName);
    }

    @Override
    public void getSubItems(int id, CreativeTabs tab, List list) {
        for (int i = 0; i < 16; i++) {
            list.add(new ItemStack(this, 1, i));
        }
    }
}
