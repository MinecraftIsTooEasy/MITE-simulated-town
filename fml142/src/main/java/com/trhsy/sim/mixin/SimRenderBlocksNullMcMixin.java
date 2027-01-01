package com.trhsy.sim.mixin;

import com.trhsy.sim.util.SimRenderBlocksPatch;
import net.minecraft.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 注入 MITE 的 {@code RenderBlocks}，在每次计算渲染边界前把为 {@code null} 的
 * {@code minecraftRB}（{@code bfr.o}）补成活着的 Minecraft 单例。
 *
 * <p><b>目标类为什么写 {@code net.minecraft.bfr} 而不是 {@code RenderBlocks}</b>：
 * FML v1.4.2 自带映射表（{@code FishModLoader-v1.4.2.jar}）实证：
 * <pre>
 *   class.mapping:  bfr : net/minecraft/bfr      // 类名不变，只加包前缀
 *                   aqz : net/minecraft/Block    // Block 被 remap 成可读名
 *                   atv : net/minecraft/Minecraft
 *   field.mapping:  bfr.oLatv; : net/minecraft/bfr.o   // 字段名 o、类型 atv 都不变
 * </pre>
 * 也就是说运行时真实类名就是 {@code net.minecraft.bfr}，与崩溃栈
 * {@code at net.minecraft.bfr.setRenderBoundsForNonStandardFormBlock} 一致；
 * 若写成 {@code @Mixin(RenderBlocks.class)}，在 remap 关掉的本环境下找不到目标。</p>
 *
 * <p>方法名本身已是可读名（{@code setRenderBoundsForNonStandardFormBlock}，栈里可见），
 * 参数 {@code Block} 在目标描述符里已被 remap 成 {@code Lnet/minecraft/Block;}，故 handler
 * 写 {@code Block} 就能对上；{@code remap = false} 保证 Mixin 不再二次转换我们的签名。</p>
 *
 * <p>{@code require = 0}：版本差异导致方法名对不上时静默跳过 —— 宁可<b>不修</b>，
 * 也不能让游戏起不来。是否生效看启动日志里的
 * {@code Mixing SimRenderBlocksNullMcMixin from SimulatedTown into net.minecraft.bfr}。</p>
 *
 * <p>根因与字节码级证据见 {@link SimRenderBlocksPatch}。</p>
 */
@Mixin(targets = "net.minecraft.bfr", remap = false)
public class SimRenderBlocksNullMcMixin {

    /** 崩溃路径：非标准形态方块（地毯 / 床 / 栅栏…）的渲染边界。 */
    @Inject(method = "setRenderBoundsForNonStandardFormBlock", at = @At("HEAD"), require = 0)
    private void sim$fixMcBeforeNonStandard(Block block, CallbackInfo ci) {
        SimRenderBlocksPatch.ensure(this);
    }

    /** 同源路径：按 block 状态推导边界（内部同样读 minecraftRB）。 */
    @Inject(method = "XXXsetRenderBoundsFromBlock", at = @At("HEAD"), require = 0)
    private void sim$fixMcBeforeFromBlock(Block block, CallbackInfo ci) {
        SimRenderBlocksPatch.ensure(this);
    }

    /** 同源路径：强制覆盖边界（渲染实体 / GUI 内方块时常用）。 */
    @Inject(method = "overrideBlockBounds", at = @At("HEAD"), require = 0)
    private void sim$fixMcBeforeOverride(double minX, double minY, double minZ,
                                        double maxX, double maxY, double maxZ,
                                        CallbackInfo ci) {
        SimRenderBlocksPatch.ensure(this);
    }
}
