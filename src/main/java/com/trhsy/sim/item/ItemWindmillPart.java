package com.trhsy.sim.item;

import com.trhsy.sim.creativetab.SimCreativeTabs;
import net.minecraft.CreativeTabs;
import net.minecraft.Icon;
import net.minecraft.IconRegister;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.Material;
import java.util.List;

/**
 * 风车三部件（忠实移植原版 1.12.2 {@code ItemWindmillBase} / {@code ItemWindmillSails} /
 * {@code ItemWindmillVane}）。
 *
 * <p>底座为单贴图；帆与叶片为 16 色 meta，按原版贴图路径逐色注册
 * （{@code assets/sim/textures/items/sails/windmill_sails0..15.png}、
 * {@code assets/sim/textures/items/vane/windmill_vane0..15.png}）。</p>
 */
public class ItemWindmillPart extends Item {

    public static final int BASE = 0;
    public static final int SAILS = 1;
    public static final int VANE = 2;

    private final int kind;
    private Icon[] icons;

    public ItemWindmillPart(int id, int kind, String unlocalizedName) {
        super(id, unlocalizedName);
        this.kind = kind;
        this.setCreativeTab(SimCreativeTabs.TAB);
        this.setMaxStackSize(1);
        // MITE 合成难度系统要求每个物品声明材料，否则刷 "No materials defined" 警告
        this.setMaterial(Material.wood, Material.cloth);
    }

    /** 16 色帆/叶片声明 16 个 subtype，使 MITE 的 has_subtypes=true（否则堆叠比较报错）。 */
    @Override
    public void getSubItems(int id, CreativeTabs tab, List list) {
        if (this.kind == BASE) {
            list.add(new ItemStack(this, 1, 0));
        } else {
            for (int i = 0; i < 16; i++) {
                list.add(new ItemStack(this, 1, i));
            }
        }
    }

    @Override
    public void registerIcons(IconRegister register) {
        // MITE 物品图集 basePath 已是 "textures/items"，注册名不可再带 items/ 段
        if (this.kind == BASE) {
            this.icons = new Icon[]{register.registerIcon("sim:windmill_base")};
        } else {
            String prefix = this.kind == SAILS
                    ? "sim:sails/windmill_sails"
                    : "sim:vane/windmill_vane";
            this.icons = new Icon[16];
            for (int i = 0; i < 16; i++) {
                this.icons[i] = register.registerIcon(prefix + i);
            }
        }
    }

    @Override
    public Icon getIconFromSubtype(int subtype) {
        int idx = this.kind == BASE ? 0 : (subtype & 15);
        return this.icons != null && idx < this.icons.length ? this.icons[idx] : null;
    }

    @Override
    public int getMetadata(int damage) {
        return this.kind == BASE ? 0 : (damage & 15);
    }

    /** 16 色帆/叶片按原版 lang 键命名（{@code item.item_windmill_sails0.name} 等）。 */
    @Override
    public String getUnlocalizedName(ItemStack stack) {
        if (this.kind == SAILS) {
            return "item_windmill_sails" + (stack == null ? 0 : stack.getItemDamage() & 15);
        }
        if (this.kind == VANE) {
            return "item_windmill_vane" + (stack == null ? 0 : stack.getItemDamage() & 15);
        }
        return this.getUnlocalizedName();
    }
}
