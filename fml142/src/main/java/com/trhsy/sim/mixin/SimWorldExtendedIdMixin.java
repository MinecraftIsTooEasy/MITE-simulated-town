package com.trhsy.sim.mixin;

import net.minecraft.Chunk;
import net.minecraft.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 修 MITE {@code World.getBlockId(int,int,int)} <b>内联</b>读取高位方块 ID 的 bug ——
 * 无 ITF 端「渲染正常、实际不正常」的最后一块拼图。
 *
 * <h3>实证（2026-11-07 第五轮，fml142 运行时 {@code libs/mite-mcp.jar} javap）</h3>
 * 全局扫描 {@code mite-mcp.jar} 中引用
 * {@code ChunkSection.blockLSBArray / blockMSBArray} 的类，只有 3 个：
 * {@link Chunk}、{@code ChunkSection}、{@link World}。
 * {@code Chunk.getBlockID(III)I} / {@code getBlockIDOptimized(II)I} 已由
 * {@link SimChunkExtendedIdMixin} 接管；{@code ChunkSection.getExtBlockID}
 * 本身返回 {@code MSB << 8 | LSB}，正确；<b>只剩 {@code World.getBlockId}</b>。
 *
 * <p>关键在于 {@code World.getBlockId(III)I} 为性能把 chunk 查找与取 ID
 * <b>整段内联</b>（318 行字节码，直接 {@code getfield Chunk.storageArrays}
 * → {@code getfield ChunkSection.blockLSBArray / blockMSBArray}），
 * <b>根本不调用 {@code Chunk.getBlockID}</b>：
 * <pre>
 *   361: invokevirtual Chunk.isEmpty()Z
 *   369: aload 4                    // var4 = Chunk
 *   371: getfield Chunk.storageArrays:[Lnet/minecraft/ChunkSection;
 *   407: getfield ChunkSection.blockMSBArray
 *   410: ifnonnull 437
 *   413..436: return blockLSBArray[(y&amp;15)&lt;&lt;8 | (z&amp;15)&lt;&lt;4 | (x&amp;15)] &amp; 255   // 丢高位
 *   437..496: return MSB nibble 本身（data[idx]&amp;15 或 &gt;&gt;4&amp;15）                // 丢 LSB
 * </pre>
 * 与 {@code Chunk.getBlockID} 是<b>同一份错误逻辑的两个副本</b>。
 *
 * <p>这解释了第五轮实机现象「渲染正常、实际不正常」：渲染走
 * {@code ChunkCache.getBlockId → Chunk.getBlockID}（上一轮注入已修好，黑块消失），
 * 而放置 / 碰撞 / 破坏 / 掉落 / 光照等逻辑全走 {@code World.getBlockId}
 * （仍返回 0–15）：灯箱 1780=0x6F4 被读成 {@code 6}（sapling），
 * 石头 1=0x001 被读成 {@code 0}（空气）→ 「放下灯箱变成树苗、走着走着摔死」，
 * 并持续打印 {@code Block: invalid metadata value of 7 for Block[6]} 与
 * {@code dropBlockAsEntityItem: info.block!=this}（后者走
 * {@code Minecraft.setErrorMessage(String)} 单参，故 {@link SimDiagnosticLogMixin}
 * 的 {@code Debug} 通道静音拦不到，属真实逻辑错误而非日志噪音）。
 *
 * <h3>数据流照抄 ITF，注入点为何不同</h3>
 * {@code MITE-ITF R16e.jar} 的
 * {@code net.oilcake.mitelros.mixins.world.WorldMixin.injectGetBlockId} 用
 * {@code @Inject(at=@At(value="FIELD",
 * target="Lnet/minecraft/Chunk;storageArrays:[Lnet/minecraft/ChunkSection;",
 * shift=AFTER), locals=CAPTURE_FAILHARD)} 捕获局部变量 {@code var4 : Chunk}，
 * 返回 {@code ChunkSection.getExtBlockID(x&15, y&15, z&15)}。
 * ITF 的 {@code getBlockId(III)I} 只是 {@code @Shadow @Final} 占位，并未 @Overwrite。
 *
 * <p><b>本类不照抄该注入点</b>，原因是有 ITF 端会同时存在两个
 * {@code CAPTURE_FAILHARD} 注入器打在同一个 FIELD 上：{@code require=1} 的局部变量
 * 捕获在<b>类转换期</b>做硬校验，后应用的那个会因前一个注入新增的回调局部变量而
 * 失配 → {@code InvalidInjectionException} → {@code World} 类加载失败 → 启动崩溃
 * （第三轮已踩过同类坑）。改为 {@code @At("HEAD")} 后：
 * <ul>
 *   <li>不捕获局部变量，无转换期硬校验；</li>
 *   <li>HEAD 先 cancel，ITF 的 FIELD 注入体永远不会执行，两端零冲突；</li>
 *   <li>取值复用 {@code Chunk.getBlockID(III)I}：无 ITF 端由
 *       {@link SimChunkExtendedIdMixin} 修好，有 ITF 端由 ITF
 *       {@code ChunkMixin} 的 {@code @Overwrite} 修好，<b>两端统一</b>。</li>
 * </ul>
 *
 * <p>保留原版 {@code getBlockId} 的前置边界语义：
 * {@code isWithinBlockDomain(x,z)}、{@code (y & -256) != 0}、chunk 不存在返回 0；
 * 用官方 {@code getChunkFromBlockCoordsIfItExists}（服务端
 * {@code ChunkProviderServer.id2ChunkMap}、客户端 {@code bdb} 的
 * {@code LongHashMap}，javap 实证二者都实现
 * {@code IChunkProvider.getChunkIfItExists} 且不加载新区块）替代原版内联查找，
 * 语义等价、不递归回 {@code getBlockId}。
 *
 * <p>{@code remap = false}：fml142 半混淆 {@code mite-mcp.jar} 中
 * {@code World.getBlockId(III)I} / {@code isWithinBlockDomain(II)Z} /
 * {@code getChunkFromBlockCoordsIfItExists(II)Lnet/minecraft/Chunk;} /
 * {@code Chunk.getBlockID(III)I} 运行时即此名（javap 实证）。
 * handler <b>非 static</b>（{@code getBlockId} 是实例方法，见
 * {@link SimWorldLightLogMixin} 的 Mixin 0.8.1 static 校验踩坑）。
 */
@Mixin(value = World.class, priority = 900)
public abstract class SimWorldExtendedIdMixin {

    @Inject(method = "getBlockId(III)I", at = @At("HEAD"), cancellable = true,
            remap = false, require = 1)
    private void sim$fixWorldGetBlockId(int x, int y, int z,
                                        CallbackInfoReturnable<Integer> cir) {
        World self = (World) (Object) this;
        if (!self.isWithinBlockDomain(x, z) || (y & -256) != 0) {
            cir.setReturnValue(0);
            return;
        }
        Chunk chunk = self.getChunkFromBlockCoordsIfItExists(x, z);
        if (chunk == null) {
            cir.setReturnValue(0);
            return;
        }
        // Chunk.getBlockID 已由 SimChunkExtendedIdMixin（无 ITF）/ ITF ChunkMixin（有 ITF）修好
        cir.setReturnValue(chunk.getBlockID(x & 15, y, z & 15));
    }
}
