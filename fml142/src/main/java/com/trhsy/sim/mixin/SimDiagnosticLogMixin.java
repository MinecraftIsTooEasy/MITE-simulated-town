package com.trhsy.sim.mixin;

import com.trhsy.sim.SimMod;
import net.minecraft.Debug;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 静音 MITE 高频 dev 诊断日志（{@code Debug} 通道）—— 无 ITF 端「死区块」修复第 1/2 通道。
 *
 * <h3>根因（2026-11-07 两轮实机日志 + R196 源码 + FML/ITF 字节码实证）</h3>
 * MITE 原生<b>完整支持</b> 12 位方块 ID：{@code ChunkSection} 用
 * {@code blockLSBArray}(byte) + {@code blockMSBArray}(Nibble)，
 * {@code ChunkRegionLoader} 存 NBT 键 {@code "Add"}，{@code Packet51MapChunk}
 * 按 {@code chunkHasAddSectionFlag} 附带 MSB 段，{@code Chunk.getBlockID} 走
 * {@code getExtBlockID}。所以本模组 ID 1780+（含锡矿 1784）在数据层合法，
 * <b>不需要接管区块读写</b>。
 *
 * <p>真正的问题是 dev 模式诊断日志刷屏：{@code ChunkSection.setExtBlockID} 只要该
 * section 的 {@code blockMSBArray != null}，<b>此后每次</b>写方块都调
 * {@code Debug.setErrorMessage("setExtBlockID: ...")}；锡矿频次 45 / 矿脉 16 /
 * 全域偏浅 → 大量 section 建 MSB 数组 → 第一轮实测 261680 行 / 21MB（其中
 * 206510 条 blockMSBArray），服务端生成与发包被同步日志 I/O 拖死。
 *
 * <h3>第二轮（本版）发现</h3>
 * 静音了 {@code setExtBlockID} 后，日志从 21MB 降到 2MB，但无 ITF 端仍有
 * <b>22348 条</b> {@code computeLightValue: chunk was empty at X,Z}，其中
 * 09:58:33 一秒内爆发 21253 条、该秒其它事件 0 条 —— 客户端主线程被日志 I/O
 * 独占，区块包排队 → 视距边缘区块长时间是 {@code EmptyChunk} → 黑色死区块。
 *
 * <p>原因是 <b>FML 1.4.2 的 {@code MinecraftTrans}</b> 用 {@code @Overwrite} 把
 * {@code Minecraft.setErrorMessage(String,boolean)} 改成第一行就无条件
 * {@code FishModLoader.LOGGER.error(text)}（忽略 {@code echo_to_err}）。
 * 而 {@code World.java:3640 computeLightValue} 在 {@code chunk.isEmpty()} 分支里
 * <b>直接调双参 {@code Minecraft.setErrorMessage(text, false)}</b>，绕过了本类注入的
 * {@code Debug.setErrorMessage(String)} 单参通道 —— 这就是上一版漏掉它的原因。
 * 该通道由 {@link SimWorldLightLogMixin} 在 {@code World} 调用点 {@code @Redirect} 补齐。
 *
 * <h3>为什么不照抄 ITF 的 Redirect / 不注入 Minecraft 本体</h3>
 * <ul>
 *   <li>ITF {@code ChunkSectionMixin} Redirect 的是
 *       {@code ChunkSection.setExtBlockID} 里的 {@code Debug.setErrorMessage} INVOKE。
 *       两个 mod 抢同一个 INVOKE 会互相顶掉注入点，故本类注入 {@code Debug} 本体；
 *       有 ITF 时 ITF 已在调用侧重定向，本类永不命中，天然共存。</li>
 *   <li>{@code Minecraft.setErrorMessage(String,boolean)} 已被 FML {@code @Overwrite}，
 *       再往同一方法 {@code @Inject} 会受 mixin priority 应用顺序影响（后应用的
 *       {@code @Overwrite} 会覆盖先注入的回调），不做这种不确定改动。</li>
 * </ul>
 *
 * <p>只按前缀拦截高频诊断，其它 dev 信息原样保留。{@code remap = false}：
 * fml142 是半混淆 {@code mite-mcp.jar}，{@code Debug.setErrorMessage} 运行时即此名。
 */
@Mixin(Debug.class)
public abstract class SimDiagnosticLogMixin {

    /**
     * 只在首次拦截时打一条日志，便于实机确认注入体生效。
     * 刻意<b>不在 mixin 类里声明可变静态字段</b>：字段会被合并进目标 {@code Debug} 类，
     * 不同 Mixin 版本行为有差异；改用 JDK 系统属性做一次性门控，mixin 类保持零字段。
     */
    @Inject(method = "setErrorMessage(Ljava/lang/String;)V", at = @At("HEAD"),
            cancellable = true, remap = false, require = 1)
    private static void sim$silenceHighBlockIdDiagnostics(String text, CallbackInfo ci) {
        if (text == null
                || !(text.startsWith("setExtBlockID:")
                  || text.startsWith("updateLightByType: chunk was empty")
                  || text.startsWith("computeLightValue: chunk was empty")
                  || text.startsWith("dropBlockAsEntityItem:"))) {
            return;
        }
        if (System.getProperty("sim.diagnosticSilenceLogged") == null) {
            System.setProperty("sim.diagnosticSilenceLogged", "1");
            SimMod.LOGGER.info("[Sim] 已静音 MITE 高频 dev 诊断日志（Debug 通道：setExtBlockID / chunk was empty / dropBlockAsEntityItem）");
        }
        ci.cancel();
    }
}
