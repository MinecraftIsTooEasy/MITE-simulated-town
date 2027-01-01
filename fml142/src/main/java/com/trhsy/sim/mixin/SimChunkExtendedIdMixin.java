package com.trhsy.sim.mixin;

import net.minecraft.Chunk;
import net.minecraft.ChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 修 MITE 原版 {@code Chunk} 读取高位方块 ID 的 bug —— 无 ITF 端「死区块」的<b>根因之一</b>。
 *
 * <p><b>⚠ 第五轮补充（2026-11-07）：同样的错误逻辑在
 * {@code World.getBlockId(III)I} 里还有一份内联副本</b>，且该副本把 chunk 查找与
 * 取 ID 整段内联、<b>不调用本类修复的 {@code Chunk.getBlockID}</b>。仅修本类只能
 * 让渲染（{@code ChunkCache.getBlockId → Chunk.getBlockID}）恢复正常，
 * 放置 / 碰撞 / 破坏 / 掉落 / 光照等逻辑仍返回 0–15 —— 实机即
 * 「渲染正常、放下灯箱变树苗、走着走着摔死」。必须配套
 * {@link SimWorldExtendedIdMixin}（照 ITF {@code WorldMixin.injectGetBlockId}）。
 * 全局实证：{@code mite-mcp.jar} 中引用 {@code blockLSBArray / blockMSBArray}
 * 的类只有 {@link Chunk}、{@code ChunkSection}、{@link World} 三个。
 *
 * <h3>实证（2026-11-07 第四轮，fml142 运行时 {@code libs/mite-mcp.jar} javap）</h3>
 * MITE 用 LSB byte + {@code blockMSBArray} Nibble 存 12 位方块 ID，写入端
 * {@code ChunkSection.setExtBlockID}、存盘端 {@code ChunkRegionLoader}、发包端
 * {@code Packet51MapChunk}、接收端 {@code Chunk.fillChunk} <b>全都正确处理 MSB</b>。
 * 但 {@code Chunk.getBlockID(int,int,int)} 的字节码在
 * {@code blockMSBArray != null} 分支里是这样的：
 * <pre>
 *   ... blockLSBArray[...] &amp; 255 -&gt; var7   (算出 LSB 后存入局部变量)
 *   if (blockMSBArray != null) {
 *      return (index &amp; 1) == 0 ? data[index&gt;&gt;1] &amp; 15 : data[index&gt;&gt;1] &gt;&gt; 4 &amp; 15;
 *   }
 *   return var7;
 * </pre>
 * <b>返回的只是高位 nibble 本身（0–15），LSB 被完全丢掉</b>，而不是
 * {@code MSB &lt;&lt; 8 | LSB}。同样 {@code getBlockIDOptimized(int,int)} 只读
 * {@code blockLSBArray[...] &amp; 0xFF}，高位也丢。
 *
 * <p>后果：只要某 section 因写入过一个 ID&gt;255 的方块（本模组方块 1780+，含锡矿
 * 1784 = 0x6F8）而创建了 MSB 数组，<b>该 section 内所有方块</b>的
 * {@code getBlockID} 都会返回 0–15。锡矿被读成 {@code 6}（sapling），
 * 普通石头/泥土被读成 {@code 0}（空气）→ 客户端整片区块渲染成黑洞；
 * 服务端 {@code BlockBreakInfo.block} 取错 → {@code info.block!=this}；
 * {@code Block.lightOpacity[getBlockID]} 取错 → 光照错乱。
 * 15:51 无 ITF 端日志里 160 条
 * {@code Block: invalid metadata value of 5/7 for Block[6]} 正是
 * 「ID 被读成 6、metadata 还是原方块的 5/7」的直接指纹（
 * {@code BlockSapling.isValidMetadata} 只接受 0–3 / 8–11）。
 *
 * <p>日志静音（{@link SimDiagnosticLogMixin} / {@link SimWorldLightLogMixin}）
 * 只是让区块加载不再被同步 I/O 拖慢，所以第四轮黑块反而更明显、面积更大。
 *
 * <h3>ITF 的做法（{@code MITE-ITF R16e.jar} javap）</h3>
 * ITF {@code net.oilcake.mitelros.mixins.world.ChunkMixin} 用 {@code @Overwrite}
 * 覆写了这两个方法，方法体改调 {@code ChunkSection.getExtBlockID(III)I}
 * （{@code MSB &lt;&lt; 8 | LSB}）—— 这就是有 ITF 端从无死区块的原因。
 * <b>注意：先前「MITE 原生完整支持高位 ID、数据层无需接管」的结论是错的</b>，
 * 错在只查了写入/存盘/发包链路，没查读取端。
 *
 * <h3>为什么用 HEAD cancellable 而不是 @Overwrite</h3>
 * <ul>
 *   <li>{@code @Overwrite} 与 ITF 抢同一个方法会硬冲突；HEAD 注入在两种应用顺序下都安全：
 *       无 ITF 时本类生效；有 ITF 时 ITF 的 {@code @Overwrite} 后应用会接管整段方法体
 *       （本类注入被覆盖），或本类后应用时注入到 ITF 覆写后的方法上、返回同样正确的值。</li>
 *   <li>{@code priority = 900}（ITF 默认 1000）：{@code MixinInfo.compareTo} 按 priority
 *       升序应用，故本类先应用、有 ITF 端由 ITF 接管，零干扰。</li>
 *   <li>handler <b>必须非 static</b>（Mixin 0.8.1 {@code checkTargetModifiers} 比较的是
 *       包含注入点的实例方法），见 {@link SimWorldLightLogMixin} 的踩坑记录。</li>
 *   <li>只替换返回值，不碰 {@code getBlockMetadata}（它走 {@code NibbleArray.get}，正常）。</li>
 * </ul>
 *
 * <p>{@code remap = false}：fml142 半混淆 {@code mite-mcp.jar} 中
 * {@code Chunk.getBlockID(III)I} / {@code getBlockIDOptimized(II)I} /
 * {@code ChunkSection.getExtBlockID(III)I} / {@code storageArrays} 运行时即此名（javap 实证）。
 */
@Mixin(value = Chunk.class, priority = 900)
public abstract class SimChunkExtendedIdMixin {

    @Inject(method = "getBlockID(III)I", at = @At("HEAD"), cancellable = true,
            remap = false, require = 1)
    private void sim$fixExtendedBlockId(int x, int y, int z,
                                        CallbackInfoReturnable<Integer> cir) {
        Chunk self = (Chunk) (Object) this;
        if (self.isEmpty()) {
            cir.setReturnValue(0);
            return;
        }
        int sectionIndex = y >> 4;
        if (sectionIndex < 0 || sectionIndex >= self.storageArrays.length) {
            cir.setReturnValue(0);
            return;
        }
        ChunkSection section = self.storageArrays[sectionIndex];
        cir.setReturnValue(section == null ? 0
                : section.getExtBlockID(x & 15, y & 15, z & 15));
    }

    @Inject(method = "getBlockIDOptimized(II)I", at = @At("HEAD"), cancellable = true,
            remap = false, require = 1)
    private void sim$fixExtendedBlockIdOptimized(int xzIndex, int y,
                                                  CallbackInfoReturnable<Integer> cir) {
        Chunk self = (Chunk) (Object) this;
        if (self.isEmpty()) {
            cir.setReturnValue(0);
            return;
        }
        int sectionIndex = y >> 4;
        if (sectionIndex < 0 || sectionIndex >= self.storageArrays.length) {
            cir.setReturnValue(0);
            return;
        }
        ChunkSection section = self.storageArrays[sectionIndex];
        // xzIndex 编码为 z << 4 | x（原版 blockLSBArray[(y & 15) << 8 | xzIndex]）
        cir.setReturnValue(section == null ? 0
                : section.getExtBlockID(xzIndex & 15, y & 15, xzIndex >> 4 & 15));
    }
}
