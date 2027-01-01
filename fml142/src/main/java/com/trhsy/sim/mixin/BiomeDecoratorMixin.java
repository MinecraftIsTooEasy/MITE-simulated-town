package com.trhsy.sim.mixin;

import com.trhsy.sim.registry.SimBlocks;
import net.minecraft.BiomeDecorator;
import net.minecraft.World;
import net.minecraft.WorldGenMinable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 把锡矿加入世界生成（主世界 + MITE 的地下世界）。
 *
 * <p>注入 {@code BiomeDecorator.generateOres()} 的 RETURN 点，复用 MITE 自己的
 * {@code genMinable(...)}，因此矿脉大小随深度递增、地下世界频率加成等机制全部自动生效。
 *
 * <h3>频次取值（2026-10-07 按用户反馈重做，对照 MITE 与原版 1.12.2 实测）</h3>
 * <pre>
 *              主世界   地下世界        矿脉大小
 *   ------------------------------------------
 *   煤           50        —              16
 *   铜           40       40               6
 *   锡(旧)       20       40               6   ← 抄铜分布+砍半频次 = 又深又少
 *   锡(新)       45       40              16   ← 略高于铜；矿脉对齐原版 1.12.2
 *   银           10       10               6
 *   金           20        —               4
 *   铁60        —               6
 * </pre>
 *
 * <p><b>为什么这么定</b>（用户反馈"太深且太少，没法做前期铜→银→金→铁的过渡"）：</p>
 * <ul>
 *   <li><b>频次 45</b>：MITE 各金属是 铜 40 / 银 10 / 金 20 / 铁 60。锡既然定位在
 *       "铜之后、铁之前"的入门金属，就该<b>略高于铜</b>（玩家前期真正会碰到的就是铜和锡），
 *       45 正好卡在铜(40) 与铁(60) 之间，明显高于银/金。旧值 20 不到铜的一半。</li>
 *   <li><b>矿脉大小 16</b>：原版 1.12.2 的 {@code WorldGeneratorTinOre} 用的就是
 *       {@code new WorldGenMinable(state, 16)}（字节码实证 bipush 16），而 MITE 的铜/银/铁
 *       都是 6。锡矿脉大 = 一次挖到更多，契合"过渡金属不该很难找"的体验。</li>
 *   <li><b>深度</b>：见 {@code WorldGenMinableMixin}（上限 96、70% 概率落浅层）。</li>
 * </ul>
 *
 * <p><b>地下世界</b>频次保持 40（与铜一致）：{@code genMinable} 在 underworld 内部会再 ×8，
 * 且那里矿石普遍更密。</p>
 *
 * <h3>为什么地下世界不需要额外处理高度</h3>
 * {@code WorldGenMinable.getRandomVeinHeight()} 在 underworld 下的
 * {@code block instanceof BlockOre} 分支会直接返回随机高度（见同包的
 * {@code WorldGenMinableMixin}，那里只需补主世界的分布）。
 */
@Mixin(BiomeDecorator.class)
public abstract class BiomeDecoratorMixin {

    /** 主世界频次：45 = 略高于铜(40)、明显高于银(10)/金(20)、低于铁(60)。 */
    @Unique
    private static final int SIM_TIN_FREQUENCY_OVERWORLD = 45;
    /** 地下世界频次（与 MITE 的铜一致） */
    @Unique
    private static final int SIM_TIN_FREQUENCY_UNDERWORLD = 40;
    /**
     * 矿脉大小 = 16（对齐原版 1.12.2 {@code WorldGeneratorTinOre} 的 {@code bipush 16}）。
     * MITE 的铜/银/铁都是 6，锡用大矿脉以贴合"前期过渡金属"的定位。
     */
    @Unique
    private static final int SIM_TIN_VEIN_SIZE = 16;



    @Shadow
    protected World currentWorld;

    @Unique
    private WorldGenMinable sim$tinGen;

    @Shadow
    protected abstract void genMinable(int frequency, WorldGenMinable worldGenMinable,
                                       boolean veinSizeIncreasesWithDepth);

    @Inject(method = "generateOres()V", at = @At("RETURN"))
    private void sim$generateTinOre(CallbackInfo ci) {
        if (this.sim$tinGen == null) {
            this.sim$tinGen = new WorldGenMinable(SimBlocks.TIN_ORE.blockID, SIM_TIN_VEIN_SIZE);
        }
        if (this.currentWorld.isOverworld()) {
            this.genMinable(SIM_TIN_FREQUENCY_OVERWORLD, this.sim$tinGen, true);
        } else if (this.currentWorld.isUnderworld()) {
            this.genMinable(SIM_TIN_FREQUENCY_UNDERWORLD, this.sim$tinGen, true);
        }
    }
}
