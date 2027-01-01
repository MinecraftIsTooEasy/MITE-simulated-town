package com.trhsy.sim.mixin;

import com.trhsy.sim.block.BlockTinWorkbench;
import com.trhsy.sim.registry.SimBlocks;
import net.minecraft.Container;
import net.minecraft.ContainerWorkbench;
import net.minecraft.EntityPlayer;
import net.minecraft.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 让原生 {@code ContainerWorkbench} 接受锡工作台（独立方块）。
 *
 * <h3>根因（R196 源码实证，2026-11-01 实机表现为"锡工作台无法打开合成页面"）</h3>
 * {@code ContainerWorkbench.canInteractWith} 硬编码只认原版工作台：
 * <pre>
 *   return this.world.getBlockId(x,y,z) != Block.workbench.blockID ? false : 距离 &lt;= 64;
 * </pre>
 * 锡工作台是<b>独立方块 ID</b> → canInteractWith 恒 false → 服务端每 tick 的
 * 容器校验失败 → GUI 在打开的当拍就被 {@code closeScreen()} 关掉——表现为
 * "合成页面打不开/一闪而过"。
 *
 * <h3>修复</h3>
 * <ol>
 *   <li>{@code canInteractWith}：坐标处是锡工作台时，只按距离判定（与原版语义一致）。</li>
 *   <li>{@code getBlockMetadata}：坐标处是锡工作台时返回
 *       {@link BlockTinWorkbench#TIN_METADATA_SENTINEL}——R196 里该方法的全部三个消费方
 *       （GuiContainer 门槛预览 / GuiCrafting 标题 / EntityPlayerSP 合成速度）都把它传给
 *       {@code BlockWorkbench.getToolMaterial(int)}，由 {@link BlockWorkbenchMixin} 把
 *       哨兵映射为 {@code SimMaterials.TIN}，从而一次注入覆盖全部三处（否则锡台会被当成
 *       metadata 0 = 燧石档，所有配方显示"需要更好的工具"并被阻止合成）。</li>
 * </ol>
 */
@Mixin(ContainerWorkbench.class)
public abstract class ContainerWorkbenchMixin {

    @Shadow
    private int x;

    @Shadow
    private int y;

    @Shadow
    private int z;

    /**
     * 父类 {@code Container} 的 {@code public final World world}。
     *
     * <p>⚠ 不能对它用 {@code @Shadow}：Sponge mixin 预处理器要求 shadow 成员必须存在于
     * <b>目标类本身</b>（{@code world} 声明在父类 Container → 会抛
     * "was not located in the target class" 并在应用期崩溃）。改用标准惯用法：
     * 把 {@code this} 经 {@code Object} 转回父类类型后直接读公共字段。</p>
     */
    private World sim$world() {
        return ((Container) (Object) this).world;
    }

    /** 坐标处是否为锡工作台。 */
    private boolean sim$isTinWorkbench() {
        return this.sim$world().getBlockId(this.x, this.y, this.z) == SimBlocks.TIN_WORKBENCH.blockID;
    }

    /**
     * 锡工作台：绕过"必须是原版工作台方块"的硬编码，只按距离判定（复刻原版 else 分支语义）。
     */
    @Inject(method = "canInteractWith(Lnet/minecraft/EntityPlayer;)Z",
            at = @At("HEAD"), cancellable = true)
    private void sim$tinWorkbenchCanInteract(EntityPlayer player, CallbackInfoReturnable<Boolean> cir) {
        if (this.sim$isTinWorkbench()) {
            cir.setReturnValue(player.getDistanceSq(
                    (double) this.x + 0.5, (double) this.y + 0.5, (double) this.z + 0.5) <= 64.0);
        }
    }

    /**
     * 锡工作台：返回哨兵 metadata，交由 {@link BlockWorkbenchMixin#getToolMaterial} 映射为 TIN。
     */
    @Inject(method = "getBlockMetadata()I", at = @At("HEAD"), cancellable = true)
    private void sim$tinWorkbenchMetadata(CallbackInfoReturnable<Integer> cir) {
        if (this.sim$isTinWorkbench()) {
            cir.setReturnValue(BlockTinWorkbench.TIN_METADATA_SENTINEL);
        }
    }
}
