package com.trhsy.sim.mixin;

import com.trhsy.sim.util.SimItfDetector;
import net.minecraft.MITEConstant;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 修 MITE {@code Packet97MultiBlockChange} 把 12 位方块 ID 截断成 1 字节的 bug ——
 * 无 ITF 端「放下建筑箱变成硬化黏土熔炉、右键崩溃」的根因。
 *
 * <h3>实证（2026-11-07 第六轮，{@code libs/mite-mcp.jar} javap）</h3>
 * 实机日志 16:42:58 崩溃在
 * {@code BlockFurnace.onBlockActivated(BlockFurnace.java:257)}（NPE），玩家放下
 * sim 建筑箱后看到的是「硬化黏土熔炉」。R196 {@code Block.java:933-942}：
 * <pre>
 *   furnaceHardenedClayIdle    = new BlockFurnaceHardenedClay(250, false)
 *   furnaceHardenedClayBurning = new BlockFurnaceHardenedClay(251, true)
 * </pre>
 * 建筑箱 ID = 1787 = {@code 0x6FB}，低 8 位 {@code 0xFB} = <b>251</b>，
 * 恰好就是硬化黏土熔炉 —— 指纹完全吻合「ID 被截断成 1 字节」。
 *
 * <p>逐段排除后定位到发包链路（不是读取端，第五轮已修好
 * {@code World.getBlockId} / {@code Chunk.getBlockID}）：
 * <ul>
 *   <li>{@code World.setBlock(IIIIII)} → {@code Chunk.setBlockIDWithMetadata}
 *       → {@code ChunkSection.setExtBlockID}：正确写 LSB byte + MSB nibble（
 *       {@code (id & 255)} / {@code NibbleArray.set(..., (id & 3840) >> 8)}）。</li>
 *   <li>{@code Packet53BlockChange}（单方块）：{@code type} 走
 *       {@code writeShort} / {@code readShort}，2 字节，正确。</li>
 *   <li>{@code Packet52MultiBlockChange}：构造器
 *       {@code (Chunk.getBlockID(...) & 4095) << 4 | metadata}，
 *       客户端 {@code (short >> 4) & 4095} —— <b>原生支持 12 位 ID</b>。</li>
 *   <li><b>{@code Packet97MultiBlockChange}：每条记录只有 5 字节</b>
 *       （{@code x, y, z, (byte)id, (byte)metadata}），构造器偏移 152 处
 *       {@code i2b; bastore} 把 ID 砍成低 8 位；客户端
 *       {@code NetClientHandler.handleMultiBlockChange(Packet97)} 也按 5 字节
 *       {@code byte[3] & 255} 解出 ID。1787 → 251 → 客户端按硬化黏土熔炉写入，
 *       metadata 不是合法熔炉方向 → {@code getDirectionFacing(...)} 返回 null → NPE。</li>
 * </ul>
 *
 * <p>{@code PlayerChunk.onUpdate()} 偏移 309 用
 * {@code MITEConstant.usePacket97MultiBlockChange()}（恒返回 {@code true}）选包：
 * true 发 97、false 发 52。<b>52 是 MITE 自带的官方降级路径</b>，且
 * {@code onUpdate} 已保证：0 个变更不发、1 个变更发 53、恰好 64 个发整区块包，
 * 只有 2–63 个变更才走本分支，不会触发 {@code Packet52} 构造器的
 * {@code size >= 64} 压缩分支。
 *
 * <h3>为什么选「改走 52」而不是照抄 ITF 改 97</h3>
 * ITF {@code Packet97MultiBlockChangeMixin.injectHead} 把记录改成 6 字节，
 * 用 {@code id >> 8} / {@code id - high*256} 拆高低两字节，并配套
 * {@code NetClientHandlerMixin.handleMultiBlockChange} 改解码。照抄需要
 * <b>同时改服务端构造器和客户端解码</b>、改变线上包格式；而改走 52 只动
 * 一处发包开关，两端都不用改解码，52 包本身就是 12 位 ID 协议。
 *
 * <p><b>有 ITF 时必须让路</b>：ITF 已把 {@code Packet97} 修成 6 字节，且 ITF 的
 * {@code NetClientHandlerMixin} 把 {@code Packet52} 的解码改成了
 * {@code var9 >> 8}（与原版 {@code (var9 >> 4) & 4095} 不同），
 * 此时发 52 包反而会被误读。故用 {@link SimItfDetector} 门控：
 * ITF 存在时原样返回 {@code true}（保持 ITF 的 97 包），只有无 ITF 端返回 false。
 *
 * <p>handler <b>非 static</b>：Mixin 0.8.1 {@code checkTargetModifiers} 比较的是
 * <b>包含注入点的方法</b>（{@code PlayerChunk.onUpdate()}，实例方法）的 static 性，
 * 不是被 redirect 的 {@code INVOKESTATIC}（见 {@link SimWorldLightLogMixin} 踩坑记录）。
 * {@code remap = false}：fml142 半混淆运行时类名/方法名即 javap 所见。
 *
 * <p>{@code PlayerChunk} 在半混淆 {@code mite-mcp.jar} 里是<b>包私有</b>
 * （{@code class net.minecraft.PlayerChunk}，源文件名 PlayerInstance.java），
 * 无法从 {@code com.trhsy.sim.mixin} 包直接 import，故用
 * {@code @Mixin(targets = "net.minecraft.PlayerChunk")} 按名指定。
 */
@Mixin(targets = "net.minecraft.PlayerChunk", priority = 900)
public abstract class SimPlayerChunkPacketMixin {

    @Redirect(method = "onUpdate()V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/MITEConstant;usePacket97MultiBlockChange()Z"),
            remap = false, require = 1)
    private boolean sim$avoidLossyPacket97() {
        if (SimItfDetector.isItfPresent()) {
            // ITF 已接管高位 ID 与 Packet97，保持原行为，绝不发 52 包
            return MITEConstant.usePacket97MultiBlockChange();
        }
        // 无 ITF：Packet97 会把 ID 砍成低 8 位，改走原生支持 12 位 ID 的 Packet52
        return false;
    }
}
