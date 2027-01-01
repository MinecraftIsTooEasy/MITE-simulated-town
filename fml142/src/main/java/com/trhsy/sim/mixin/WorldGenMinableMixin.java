package com.trhsy.sim.mixin;

import net.minecraft.Block;
import com.trhsy.sim.registry.SimBlocks;
import java.util.Random;
import net.minecraft.World;
import net.minecraft.WorldGenMinable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 为锡矿提供矿脉高度分布。
 *
 * <h3>为什么必须挂钩子</h3>
 * {@code WorldGenMinable.getRandomVeinHeight(World, Random)} 内部是**按方块硬编码的 if 链**，
 * 未登记的方块会走到
 * <pre>
 *   Minecraft.setErrorMessage("WorldGenMinable: unknown ore id " + this.minableBlockId);
 *   return -1;
 * </pre>
 * 而 {@code BiomeDecorator.genMinable()} 遇到负高度会 {@code continue} 跳过——
 * 结果是**锡矿永远不生成，并在日志里刷错误**。
 *
 * <h3>高度取值（2026-10-07 按用户反馈重做）</h3>
 * <p>用户实测反馈"锡矿石太深且太少，没法达到前期铜→银→金→铁的过渡效果"。
 * 复核后发现根因是<b>把"浅层特性"丢掉了</b>——此前直接抄了铜的全域分布：</p>
 * <pre>
 *   矿石       最低层   最高层     频次   MITE 实际分布
 *   ---------------------------------------------------
 *   煤           16      96      50     偏斜低值（中位数~0.29→y≈28）
 *   铜            0     128      40     50%浅(0.4~1.0) + 50%偏斜低值
 *   锡(旧)         0     128      20     ← 抄铜：既深又少
 *   锡(新)         0      96      45     ← 85%浅层(0.6~1.0，y≈58~96) + 15%偏斜低值
 *                                        （2026-11-01 由 70%/0.5 上调：用户实测仍嫌深）
 *   银            0      96      10     偏斜低值
 *   金            0      48      20     偏斜低值
 *   铁            0      64      60     偏斜低值
 * </pre>
 *
 * <p><b>关键差异</b>：铜是"一半很浅（y≈51~128）+ 一半偏深"，而用户要的"前期过渡"意味着
 * 锡应该<b>整体更浅、且比铜更常见</b>（铜 40 / 银 10 / 金 20 / 铁 60，锡夹在铜与铁之间
 * 才是合理的入门金属定位）。故改成：上限 96（与银持平、比铜低 32 层）、以浅层为主、
 * 频次 45（略高于铜，明显高于银/金）。</p>
 *
 * <p>对照原版 1.12.2 {@code WorldGeneratorTinOre}（字节码实证）：原版把锡挂在
 * <b>煤矿脉事件</b>（{@code OreGenEvent.Post} + {@code GenerateMinable.EventType.COAL}）上，
 * 每触发一次生成 <b>4 处</b>，每处取 {@code posY + rand.nextInt(16)}（贴着煤脉的浅层），
 * 矿脉大小 <b>16</b>。所以原版锡本来就是<b>浅层 + 大矿脉 + 高频</b>，
 * 我们此前那套"抄铜"的做法与原版设计意图相反。</p>
 * <h3>必须同时 hook 三个方法（2026-10-06 服务端实测补充）</h3>
 * {@code WorldGenMinable} 里有**三处**"按方块硬编码的 if 链"，漏一个就刷错：
 * <pre>
 *   getRandomVeinHeight()  ← 选矿脉 y；原来是 -1 ⇒ 矿直接不生成
 *   getMaxVeinHeight()    ← generate() 深度加成用；返回 -1 ⇒ 日志刷错
 *   getMinVeinHeight()    ← 同上
 * </pre>
 * 只 hook 第一个时，服务端 {@code runServer} 实测刷出
 * <b>1116 条 {@code WorldGenMinable: unknown ore id 4091}</b>（4091 = 锡矿 id，
 * {@code IdUtil.getNextBlockID()} 是**递减**分配，SimBlocks 里第 4 个声明）——
 * 正是 {@code generate()} 里那 2 次调用（1116 = 558 次生成 × 2）。
 *
 * <p><b>地下世界不在此处理</b>：MITE 的 {@code isUnderworld()} 分支里
 * {@code block instanceof BlockOre} 已会返回随机高度，锡矿继承自 {@code BlockOre}，天然适用。
 * 且 {@code getMin/MaxVeinHeight} 在 underworld 下直接返回 0/255，压根走不到 if 链。
 */
@Mixin(WorldGenMinable.class)
public abstract class WorldGenMinableMixin {

    @Shadow
    private int minableBlockId;

    /**
     * 锡矿的最高层 = <b>96</b>（与 MITE 的银持平，比铜的 128 低 32 层）。
     *
     * <p>2026-10-07 由 128 改为 96：用户反馈"太深"，而 128 是抄铜的值。
     * 锡的定位是"铜之后、铁之前的过渡金属"，应该比铜浅、比铁高不成问题（铁只到 64），
     * 但要明显比 128 浅，玩家前期挖矿时才不会觉得"锡比铜还难找"。</p>
     */
    private static final int SIM_TIN_MAX_HEIGHT = 96;

    /**
     * 「落在浅层」的概率 = <b>85%</b>。
     *
     * <p>演进：铜 50% → 锡初版 70%（2026-10-07）→ 85%（2026-11-01）。
     * 70% 版实机后用户仍反馈"大多深埋在石头里或在极深的矿洞中，中前期拿不到，
     * 违背铜→铁过渡定位"。原因：30% 深部偏斜矿（期望 y≈28）+ 浅层均匀分布的
     * 下半段（y48~64）占比过高，玩家前期地表活动（y≈64+）时肉眼可见的锡太少。
     * 提到 85% 后仅留 15% 深部矿作为探矿洞的额外奖励。</p>
     */
    private static final int SIM_TIN_SHALLOW_CHANCE = 85;

    /**
     * 浅层分支的相对高度下限：<b>0.6</b>（铜 0.4、锡初版 0.5 → 再抬高一档）。
     * 对应 y≈58~96 均匀分布，保证浅层矿绝大多数落在玩家前期挖矿可达范围。
     */
    private static final float SIM_TIN_SHALLOW_MIN = 0.6F;

    @Inject(method = "getRandomVeinHeight(Lnet/minecraft/World;Ljava/util/Random;)I",
            at = @At("HEAD"), cancellable = true)
    private void sim$tinVeinHeight(World world, Random rand, CallbackInfoReturnable<Integer> cir) {
        if (this.minableBlockId != SimBlocks.TIN_ORE.blockID) {
            return;
        }
        // 地下世界交给 MITE 自己的 instanceof BlockOre 分支
        if (world.isUnderworld()) {
            return;
        }
        // 主世界：85% 概率浅层（0.6~1.0，y≈58~96），15% 概率偏斜低值（与银/金/铁同分布，探矿洞奖励）
        float relativeHeight;
        if (rand.nextInt(100) < SIM_TIN_SHALLOW_CHANCE) {
            relativeHeight = rand.nextFloat() * (1.0F - SIM_TIN_SHALLOW_MIN) + SIM_TIN_SHALLOW_MIN;
        } else {
            // 偏斜到低值：直到 r1 < r2 为止（与 MITE 源码各金属一致）
            while (!((relativeHeight = rand.nextFloat()) < rand.nextFloat())) {
                // 空循环，与 MITE 源码一致
            }
        }
        cir.setReturnValue((int) (relativeHeight * (float) (SIM_TIN_MAX_HEIGHT + 1)));
    }

    /**
     * 锡矿的矿脉高度上限（{@code generate()} 的深度加成要用它）。
     * 取 96（源码 {@code getMaxVeinHeight} 的 {@code Block.oreSilver} 分支 = 96，与银持平）。
     * 不补这个 hook 的后果：{@code generate()} 每次调它 + {@code getMinVeinHeight} 各一次，
     * 原版 if 链走到 else 打一条 "unknown ore id" 并返回 -1（实测 1116 条 = 558 次 × 2）。
     */
    @Inject(method = "getMaxVeinHeight(Lnet/minecraft/World;)I",
            at = @At("HEAD"), cancellable = true)
    private void sim$tinMaxVeinHeight(World world, CallbackInfoReturnable<Integer> cir) {
        if (this.minableBlockId != SimBlocks.TIN_ORE.blockID) {
            return;
        }
        // 地下世界：原版已在 if 链之前 return 255，交给它
        if (world.isUnderworld()) {
            return;
        }
        cir.setReturnValue(SIM_TIN_MAX_HEIGHT);
    }

    /** 锡矿的矿脉高度下限。取 0 = 铜矿下限（源码 {@code getMinVeinHeight} 的 {@code Block.oreCopper} 分支）。 */
    @Inject(method = "getMinVeinHeight(Lnet/minecraft/World;)I",
            at = @At("HEAD"), cancellable = true)
    private void sim$tinMinVeinHeight(World world, CallbackInfoReturnable<Integer> cir) {
        if (this.minableBlockId != SimBlocks.TIN_ORE.blockID) {
            return;
        }
        // 地下世界：原版已在 if 链之前 return 0，交给它
        if (world.isUnderworld()) {
            return;
        }
        cir.setReturnValue(0);
    }
}
