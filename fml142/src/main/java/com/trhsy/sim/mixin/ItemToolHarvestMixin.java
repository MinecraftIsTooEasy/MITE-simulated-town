package com.trhsy.sim.mixin;

import com.trhsy.sim.material.MaterialTin;
import net.minecraft.ItemTool;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 让 R196 {@link ItemTool#getMaterialHarvestEfficiency()} 认识锡材质。
 *
 * <p>R196 源码（ItemTool.java:92-131）同样用 {@code this.effective_material == Material.X}
 * 身份比较 if 链；锡不命中 → {@code Minecraft.setErrorMessage("getMaterialHarvestEfficiency:
 * tool material not handled")} 后 {@code return 0.0f}。于是
 * {@code getMultipliedHarvestEfficiency} = 4.0 * 0.0 = 0.0，
 * {@code getStrVsBlock} 落到 {@code Item} 的 0.0f（&lt; 1.0 门槛）→ 锡工具完全挖不动方块
 * （镐/战锤挖不动石头，斧/手斧/战斧挖不动原木）。</p>
 *
 * <p>锡挖掘效率取 <b>1.9</b>（铜银金 1.75 与铁 2.0 之间），与 {@code MaterialTin.getHarvestEfficiency()}
 * 定档一致；命中时直接返回并取消原方法体，避免触发上面的 error 日志。</p>
 *
 * <p>访问方式：同 {@link ItemArmorProtectionMixin}——用转型后调<b>公开</b> {@code getToolMaterial()}
 * ，避免 @Shadow 可能混淆的私有字段。</p>
 */
@Mixin(ItemTool.class)
public abstract class ItemToolHarvestMixin {

    @Inject(method = "getMaterialHarvestEfficiency()F", at = @At("HEAD"), cancellable = true)
    private void sim$getHarvestEfficiency(CallbackInfoReturnable<Float> cir) {
        if (((ItemTool) (Object) this).getToolMaterial() instanceof MaterialTin) {
            cir.setReturnValue(1.9F);
        }
    }
}
