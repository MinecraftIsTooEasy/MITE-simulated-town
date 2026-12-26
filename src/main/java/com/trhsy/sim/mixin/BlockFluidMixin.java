package com.trhsy.sim.mixin;

import net.minecraft.BlockFluid;
import net.minecraft.IBlockAccess;
import net.minecraft.Material;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 修复 MITE 原生 {@link BlockFluid#getFlowDirection} 渲染牛奶流体时的空指针崩溃。
 *
 * <p>实证（1.6.4-MITE 反编译）：该方法只对 {@code Material.water} 与 {@code Material.lava}
 * 调用 {@code getFlowVector} 赋值局部变量 {@code var5}，随后无条件读 {@code var5.xCoord}；
 * 而 {@code RenderBlocks.renderBlockFluids} 对任何 {@link BlockFluid} 子类（含
 * {@code com.trhsy.sim.block.BlockMilk}）都会静态调用此方法，故客户端只要渲染到牛奶，
 * 必然抛 {@code NullPointerException: Cannot read field "xCoord" because "var5" is null}。</p>
 *
 * <p>对 {@code Material.milk} 返回 {@code -1000.0D}（MITE 语义：小于 -999 表示无流向），
 * 使 {@code RenderBlocks} 走静止面图标 {@code sim:fluid/milk_still}；水/熔岩分支完全不动。</p>
 */
@Mixin(BlockFluid.class)
public abstract class BlockFluidMixin {

    @Inject(method = "getFlowDirection(Lnet/minecraft/IBlockAccess;IIILnet/minecraft/Material;)D",
            at = @At("HEAD"), cancellable = true)
    private static void sim$milkFlowDirection(IBlockAccess world, int x, int y, int z, Material material,
                                              CallbackInfoReturnable<Double> cir) {
        if (material == Material.milk) {
            cir.setReturnValue(-1000.0D);
        }
    }
}
