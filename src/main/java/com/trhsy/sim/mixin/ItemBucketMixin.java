package com.trhsy.sim.mixin;

import com.trhsy.sim.item.SimItems;
import net.minecraft.ItemBucket;
import net.minecraft.ItemVessel;
import net.minecraft.Material;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 让 MITE 原版铁空桶右键牛奶源块时装回 {@link SimItems#BUCKET_MILK}。
 *
 * <p>原版 1.12.2 由 Forge {@code FluidRegistry} 动态决定桶与流体的配对；
 * MITE 1.6.4 的 {@link ItemBucket#getPeer(Material, Material)} 是硬编码水/熔岩静态查表，
 * 故仅在 {@code contents == Material.milk && vessel == Material.iron} 时追加牛奶分支，
 * 不改变任何原版水/熔岩/其它金属桶行为。</p>
 */
@Mixin(ItemBucket.class)
public abstract class ItemBucketMixin {

    @Inject(method = "getPeer(Lnet/minecraft/Material;Lnet/minecraft/Material;)Lnet/minecraft/ItemVessel;",
            at = @At("HEAD"), cancellable = true)
    private static void sim$milkBucketPeer(Material vessel, Material contents,
                                           CallbackInfoReturnable<ItemVessel> cir) {
        if (contents == Material.milk && vessel == Material.iron) {
            cir.setReturnValue(SimItems.BUCKET_MILK);
        }
    }
}
