package com.trhsy.sim.mixin;

import com.trhsy.sim.block.BlockTinWorkbench;
import com.trhsy.sim.material.SimMaterials;
import net.minecraft.BlockWorkbench;
import net.minecraft.Material;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 让 {@code BlockWorkbench.getToolMaterial(int)} 认识锡工作台的哨兵 metadata。
 *
 * <p>配套 {@link ContainerWorkbenchMixin}：工作台容器坐标处是锡工作台（独立方块，
 * metadata 恒 0）时，{@code ContainerWorkbench.getBlockMetadata()} 返回
 * {@link BlockTinWorkbench#TIN_METADATA_SENTINEL}；本混入把哨兵映射为
 * {@code SimMaterials.TIN}（durability 4.5）。</p>
 *
 * <p>覆盖 R196 全部三个消费方：</p>
 * <ul>
 *   <li>{@code GuiContainer}（合成预览门槛：材质 durability &gt; 工作台 durability →
 *       "需要更好的工具"并阻止合成）——不修则锡台被当 metadata 0 = 燧石档(1.0)，
 *       几乎所有配方都被阻止；</li>
 *   <li>{@code GuiCrafting}（界面标题 {@code tile.toolbench.<材质名>.name}）——
 *       不修则标题显示"燧石工作台"，且需补翻译键 {@code tile.toolbench.tin.name}；</li>
 *   <li>{@code EntityPlayerSP}（合成速度档位）。</li>
 * </ul>
 *
 * <p><b>static 注入处理器必须是 private</b>（FML 1.4.2 踩坑：public 会抛
 * InvalidMixinException 崩服务端）。</p>
 */
@Mixin(BlockWorkbench.class)
public abstract class BlockWorkbenchMixin {

    @Inject(method = "getToolMaterial(I)Lnet/minecraft/Material;",
            at = @At("HEAD"), cancellable = true)
    private static void sim$tinToolMaterial(int metadata, CallbackInfoReturnable<Material> cir) {
        if (metadata == BlockTinWorkbench.TIN_METADATA_SENTINEL) {
            cir.setReturnValue(SimMaterials.TIN);
        }
    }
}
