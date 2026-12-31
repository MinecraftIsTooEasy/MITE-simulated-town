package com.trhsy.sim.mixin;

import net.minecraft.Item;
import net.minecraft.ItemBucketMilk;
import net.minecraft.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 让 MITE 原生奶桶（{@link ItemBucketMilk}）关闭「饮用优先」，先走
 * {@code ItemBucketMilk.onItemRightClick}（放置牛奶/灭火），返回 false 时才进入饮用。
 *
 * <p>MITE 的 {@code EntityPlayer.onPlayerRightClick} 先判
 * {@code hasIngestionPriority(ctrl) && checkForIngestion()}，默认 {@code Item.hasIngestionPriority}
 * 对一切可食/可饮物品返回 {@code true}，所以奶桶原本右键永远先喝；MITE 自身对「装液体的饮用容器」
 * 就是覆写该方法返回 {@code false}（{@code ItemBowl: hasIngestionPriority = !contains(water)}、
 * {@code ItemPotion: !isBottleOfWater}），让放置逻辑先行、放不了再喝。奶桶原版没有覆写，
 * 这里补上与它们一致的行为；只影响 {@link ItemBucketMilk} 实例。</p>
 */
@Mixin(Item.class)
public abstract class ItemMixin {

    @Inject(method = "hasIngestionPriority(Lnet/minecraft/ItemStack;Z)Z",
            at = @At("RETURN"), cancellable = true)
    private void sim$milkBucketIngestAfterRightClick(ItemStack item_stack, boolean ctrl_is_down,
                                                     CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ItemBucketMilk) {
            cir.setReturnValue(false);
        }
    }
}
