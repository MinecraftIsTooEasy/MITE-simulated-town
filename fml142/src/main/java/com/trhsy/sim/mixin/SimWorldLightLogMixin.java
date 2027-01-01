package com.trhsy.sim.mixin;

import com.trhsy.sim.SimMod;
import net.minecraft.Minecraft;
import net.minecraft.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 静音 {@code World.computeLightValue} 的空区块诊断（{@code Minecraft} 通道）——
 * 无 ITF 端「死区块」修复第 2/2 通道，与 {@link SimDiagnosticLogMixin} 配套。
 *
 * <h3>为什么必须单独有这个类（2026-11-07 第二轮实机日志实证）</h3>
 * R196 {@code World.java:3640}：
 * <pre>
 *   Chunk chunk = this.getChunkFromBlockCoords(par1, par3);
 *   if (chunk.isEmpty()) {
 *      if (Minecraft.inDevMode()) {
 *         Minecraft.setErrorMessage("computeLightValue: chunk was empty at " + par1 + "," + par3, false);
 *      }
 *      ... 递归从相邻区块取光 ...
 *   }
 * </pre>
 * 它调的是<b>双参</b> {@code Minecraft.setErrorMessage(String,boolean)}，不经过
 * {@code Debug.setErrorMessage(String)}，所以 {@link SimDiagnosticLogMixin} 拦不到。
 * 而 FML 1.4.2 的 {@code MinecraftTrans} 用 {@code @Overwrite} 把该双参方法改成
 * 无条件 {@code LOGGER.error(text)}（javap：偏移 0 即
 * {@code FishModLoader.LOGGER.error}），{@code echo_to_err=false} 也照打。
 *
 * <p>客户端区块尚未从服务端送达时，{@code ChunkProviderClient} 返回
 * {@code EmptyChunk}；本就只是加载时序，但 {@code computeLightValue} 的递归取光
 * 会把这个分支放大：无 ITF 端实测 <b>1 秒内 21253 条</b>（全天 22348 条），
 * 该秒客户端主线程其它事件为 0 —— 同步日志 I/O 独占主线程，区块包排队，
 * 视距边缘持续是 {@code EmptyChunk}，就是截图里的黑色死区块。
 *
 * <p>MITE-ITF 靠 {@code NoConsoleLogManager}（所有 log 方法空 {@code return}）
 * 全局吞日志 + {@code ChunkSectionMixin} 静音 {@code setExtBlockID}，所以有 ITF 端
 * 日志只有 157KB、此类记录 0 条。本类按文本前缀精准静音，不做全局吞日志，
 * 保留其它 dev 诊断与 mod 日志。
 *
 * <h3>注入点与共存</h3>
 * <ul>
 *   <li>{@code @Redirect} 限定在 {@code computeLightValue} 单个方法内的那一个
 *       INVOKE（javap 实证偏移 184，描述符
 *       {@code (Ljava/lang/String;Z)V}），不碰 {@code World} 其余 22 处诊断调用。</li>
 *   <li>不改 {@code Minecraft} 本体，避开 FML {@code @Overwrite} 与 devhack
 *       {@code DevMinecraft} 的 mixin 优先级冲突。</li>
 *   <li>ITF 无 {@code World} mixin；有 ITF 端该分支本就不打日志，本类空转无害。</li>
 *   <li>非预期文本仍调用原 {@code Minecraft.setErrorMessage}，保持原版行为。</li>
 * </ul>
 *
 * <p>{@code remap = false}：fml142 是半混淆 {@code mite-mcp.jar}，
 * {@code World.computeLightValue(IIILnet/minecraft/EnumSkyBlock;)I} 与
 * {@code Minecraft.setErrorMessage(String,boolean)} 运行时即此名（javap 实证）。
 *
 * <h3>⚠ Mixin 0.8.1 铁律：handler 的 static 必须与「包含注入点的方法」一致</h3>
 * 2026-11-07 第三轮实机日志：本类最初写成 {@code private static}，启动时
 * {@code Injector.checkTargetModifiers} 抛
 * {@code InvalidInjectionException: 'static' modifier of handler method does not match target}
 * → {@code net.minecraft.World} 类加载失败 → {@code Block.<clinit>} 连锁
 * {@code NoClassDefFoundError} → 方块/物品/配方/实体/TileEntity/渲染器/蓝图全注册失败 →
 * 主线程退出。<b>比较的是 {@code Target.isStatic}（即 {@code computeLightValue}，实例方法）
 * 与 handler 的 {@code isStatic}，不是被 redirect 的那个 static INVOKE。</b>
 * 参照 ITF 实机生效的 {@code ChunkSectionMixin.deletePrintBlockIdMessage(String)}
 * —— 同样是「static INVOKE → 非 static handler」，其声明为实例方法。
 * 故此处 handler 必须<b>非 static</b>；{@link SimDiagnosticLogMixin} 注入的是
 * static 方法 {@code Debug.setErrorMessage(String)}，那里才用 static，两者不可互换。
 */
@Mixin(World.class)
public abstract class SimWorldLightLogMixin {

    @Redirect(method = "computeLightValue(IIILnet/minecraft/EnumSkyBlock;)I",
              at = @At(value = "INVOKE",
                       target = "Lnet/minecraft/Minecraft;setErrorMessage(Ljava/lang/String;Z)V"),
              remap = false, require = 1)
    private void sim$silenceChunkEmptyDiagnostic(String text, boolean echoToErr) {
        if (text != null && text.startsWith("computeLightValue: chunk was empty")) {
            if (System.getProperty("sim.chunkEmptySilenceLogged") == null) {
                System.setProperty("sim.chunkEmptySilenceLogged", "1");
                SimMod.LOGGER.info("[Sim] 已静音 MITE 空区块光照诊断日志（computeLightValue: chunk was empty），避免 dev 模式刷屏挤掉区块包");
            }
            return;
        }
        // 非高频诊断：保持原版行为
        Minecraft.setErrorMessage(text, echoToErr);
    }
}
