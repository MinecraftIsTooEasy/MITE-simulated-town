package com.trhsy.sim.mixin;

import com.trhsy.sim.material.MaterialTin;
import net.minecraft.ItemArmor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 让 R196 {@link ItemArmor#getMaterialProtection()} 认识锡材质。
 *
 * <p>R196 源码（ItemArmor.java:71-96）用 {@code this.effective_material == Material.X}
 * 的<b>身份比较 if 链</b>算护甲值；锡是独立的 {@code MaterialTin} 对象，不命中任何分支
 * → 落入 {@code else { return 0; }}。于是锡盔甲保护值恒为 0、"可抵消 0.00 伤害"。
 * 引擎<b>不会</b>调用我们写在 {@code MaterialTin} 里的 {@code getProtection()}，
 * 必须在此 Inject 拦截。</p>
 *
 * <h3>锁链要减 2（2026-11-07 补）</h3>
 * <p>原版方法末尾还有一段（{@code ItemArmor.java:85-88}）：
 * <pre>
 *   if (this.is_chain_mail) {
 *      protection -= 2;
 *   }
 * </pre>
 * 既然在 HEAD 直接 {@code setReturnValue}，就必须自己复现这条规则，
 * 否则锡锁链甲会拿到和板甲一样的 7，直接等于铁甲档，违背「锡 = 铜银金 → 铁 的过渡」定位。
 * 复现后：锡锁链 = 7 - 2 = <b>5</b>，与铜/银锁链同档、严格低于铁锁链（8 - 2 = 6）。</p>
 *
 * <p>访问方式：目标私有字段 {@code effective_material} 在运行时可能被混淆（FML 1.4.2 字段名
 * 保持 obf 真名），故不 @Shadow 字段，改用转型后调<b>公开</b> {@code getArmorMaterial()}
 * 与 {@code isChainMail()}（两者都在 {@code javap net.minecraft.ItemArmor} 里实证为 public）。</p>
 */
@Mixin(ItemArmor.class)
public abstract class ItemArmorProtectionMixin {

    @Inject(method = "getMaterialProtection()I", at = @At("HEAD"), cancellable = true)
    private void sim$getMaterialProtection(CallbackInfoReturnable<Integer> cir) {
        ItemArmor armor = (ItemArmor) (Object) this;
        if (armor.getArmorMaterial() instanceof MaterialTin) {
            // 板甲 7 / 锁链 5 —— 与 MaterialTin.getProtection() 定档一致，锁链复现原版 -2
            cir.setReturnValue(armor.isChainMail() ? 5 : 7);
        }
    }
}
