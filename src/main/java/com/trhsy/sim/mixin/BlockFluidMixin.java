package com.trhsy.sim.mixin;

import net.minecraft.BlockFluid;
import net.minecraft.IBlockAccess;
import net.minecraft.Material;
import net.minecraft.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * MITE 原版 {@link BlockFluid} 对牛奶流体的两处补丁（服务端 + 客户端均加载）。
 *
 * <p>1. {@code getFlowDirection}：实证（1.6.4-MITE 反编译）该方法只对 {@code Material.water}
 * 与 {@code Material.lava} 调用 {@code getFlowVector} 赋值局部变量 {@code var5}，随后无条件读
 * {@code var5.xCoord}；而 {@code RenderBlocks.renderBlockFluids} 对任何 {@link BlockFluid} 子类
 * （含 {@code BlockMilk}/{@code BlockMilkStill}）都会静态调用此方法，故客户端只要渲染到牛奶，
 * 必然抛 {@code NullPointerException: Cannot read field "xCoord" because "var5" is null}。
 * 这里对 {@code Material.milk} 返回 {@code -1000.0D}（MITE 语义：小于 -999 表示无流向），
 * 使 {@code RenderBlocks} 走静止面图标 {@code sim:fluid/milk_still}；水/熔岩分支完全不动。</p>
 *
 * <p>2. {@code tickRate}：MITE {@code BlockFluid.tickRate} 只对 water(5) / lava(16/48) 返回值，
 * 其余材质返回 {@code 0}，而它是 {@code final}，{@code BlockMilk} 无法覆写。MITE 水每 5 tick
 * 流动一次，牛奶要「属性与水对等」（{@code BlockMilk} 直接复用 {@code BlockFlowing} 的
 * {@code this.tickRate(world)} 作为调度间隔与 freefall/降级节拍），故这里对
 * {@code Material.milk} 返回 5；water/lava 分支不动。</p>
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

    @Inject(method = "tickRate(Lnet/minecraft/World;)I", at = @At("HEAD"), cancellable = true)
    private void sim$milkTickRate(World world, CallbackInfoReturnable<Integer> cir) {
        if (((BlockFluid) (Object) this).blockMaterial == Material.milk) {
            cir.setReturnValue(5);
        }
    }
}
