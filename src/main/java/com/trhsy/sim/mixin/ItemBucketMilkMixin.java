package com.trhsy.sim.mixin;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.packets.C2SPourMilk;
import net.minecraft.EntityPlayer;
import net.minecraft.GuiScreen;
import net.minecraft.ItemBucketMilk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 给 MITE 原生奶桶（{@link ItemBucketMilk}）加 Ctrl + 右键倒出液体奶。
 *
 * <p>仅客户端加载：检测到 Ctrl 按住时发 {@link C2SPourMilk} 并拦截原版饮用/灭火，
 * 服务端校验与放置逻辑在包内完成。不按 Ctrl 时完全保持 MITE 原生行为。</p>
 */
@Mixin(ItemBucketMilk.class)
public abstract class ItemBucketMilkMixin {

    @Inject(method = "onItemRightClick(Lnet/minecraft/EntityPlayer;FZ)Z",
            at = @At("HEAD"), cancellable = true)
    private void sim$ctrlRightClickPourMilk(EntityPlayer player, float partialTick, boolean flag,
                                            CallbackInfoReturnable<Boolean> cir) {
        if (player == null || player.onServer() || !GuiScreen.isCtrlKeyDown()) {
            return;
        }
        SimMod.LOGGER.info("[Sim][PourMilk] client ctrl+right-click fired (mite:ItemBucketMilk)");
        SimNetwork.sendToServer(new C2SPourMilk());
        cir.setReturnValue(true);
    }
}
