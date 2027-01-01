package com.trhsy.sim.mixin;

import com.trhsy.sim.SimData;
import com.trhsy.sim.data.SimEconomy;
import com.trhsy.sim.data.SimWorldData;
import net.minecraft.Debug;
import net.minecraft.GuiIngame;
import net.minecraft.Minecraft;
import net.minecraft.awf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 城市 HUD —— 把"核心城市信息"从 /sim 聊天栏输出搬回屏幕左上角（复刻原版 sim 的常驻信息条）。
 *
 * <h3>为什么是这里（renderGameOverlay 尾部注入）</h3>
 * <p>原版 sim（1.12.2 {@code GuiHud}）把 {@code worldname + 第N天 + 市民数 + 金钱} 画在屏幕常驻位置；
 * 本移植此前只能靠 {@code /sim status} 在聊天栏打印，玩家要主动敲指令才能看到，体验远差于原版。
 * 这里在 {@link GuiIngame} 的 {@code renderGameOverlay}（deobf 名即混淆名 {@code a(float,boolean,int,int)}）
 * RETURN 点追加绘制，等价于"常驻信息条"。</p>
 *
 * <h3>落点：左上角智能避让（2026-11-01 用户拍板）</h3>
 * <p>MITE 界面很满，硬挤左上角会被三样东西糊住：① MITE-ITF 的 buff/难度（但它在<b>右上角</b>，不影响左上）；
 * ② 地精坐标器 MITEGAUI 的常驻坐标横幅（<b>左上 y=2</b>，gui_mode==0 时）；③ 按 F3 后的整列调试文本
 * （<b>左上整列</b>，叠一起变乱码）。因此落点规则：</p>
 * <ul>
 *   <li><b>dev 模式（{@code Minecraft.inDevMode()}）或 F3 调试（{@code Debug.is_active}）激活</b>
 *       → 左上整列被调试文本占满，把 HUD <b>下移到底部左列</b>（热键栏在底部居中，左列是空的）；</li>
 *   <li><b>MITEGAUI 已安装</b>（Class.forName 尽力探测）→ 左上 y=2 有坐标横幅，HUD 下移 <b>1 行</b>（y=14）避让；
 *       ⚠ 限制：无法探测 MITEGAUI"是否真正开启了坐标显示"，只能按"装了就留 1 行缝"处理；</li>
 *   <li><b>都不激活</b> → 左上贴顶（y=2），贴近原版观感。</li>
 * </ul>
 *
 * <h3>绘制 API（javap + VineFlower 实证）</h3>
 * <ul>
 *   <li>{@code GuiIngame extends avk}（不是 GuiScreen=awe），自身字段 o/g/h/f 含义不同，不能套 GuiBlueprintList 的 this.o/this.g/this.h；</li>
 *   <li>fontRenderer 取 {@code Minecraft.w().l}（avi，即 FontRenderer）；</li>
 *   <li>左对齐绘制用 avk 继承来的 {@code b(avi,String,int,int,int)}（this.b(...)）；</li>
 *   <li>缩放后宽高取 {@code new awf(mc.u, mc.d, mc.e).a()/.b()}（与 MITE 自身做法一致，见 GuiIngame.a 第45-47行）。</li>
 * </ul>
 *
 * <h3>数据来源</h3>
 * <p>{@code SimData.running}（仅在城市开启时画，复刻原版 sim_is_running）、实时天数 {@code World.getDayOfWorld()}
 * （SimData.gameDay 只在读档赋值、无每日自增，故改用世界实时值）、{@code SimEconomy.money()}、
 * {@code SimWorldData.npcs().size()}。以上全是 static，单机集成服务端同 JVM 同 static，HUD 直接读，
 * 无需同步包（专用服务端场景见对比文档标注）。</p>
 *
 * <p><b>⚠ 整体兜底</b>：本注入在渲染主路径，任何未捕获异常会拖垮整帧渲染。Sim 侧一律只记日志不抛。</p>
 */
@Mixin(GuiIngame.class)
public abstract class GuiIngameHudMixin {

    /** 行高（GUI 像素，与 MITE 字体 10px 行高一致）。 */
    private static final int LINE_H = 10;

    /** MITEGAUI 可能的入口类名（尽力探测，命中其一即认为"装了地精坐标器"）。 */
    private static final String[] MITEGAUI_CANDIDATES = {
            "ga.mite.mitemod.gaui.trans.GuiOverlayTrans",
            "ga.mite.mitemod.gaui.GuiOverlayTrans",
            "gaui.mods.mite.GuiOverlayTrans"
    };

    /** 缓存 MITEGAUI 探测结果（一次探测，后续复用）。 */
    private static Boolean mitigauiPresentCache = null;

    // 注意：a 在 GuiIngame 上有多个重载（a()/a(String)/a(float,boolean,int,int)/...），
    // 必须带描述符 (FZII)V 才能唯一锁定 renderGameOverlay，否则会误注入到其它 a 方法。
    @Inject(method = "a(FZII)V", at = @At("RETURN"), remap = false, require = 1)
    private void sim$drawCityHud(float partialTicks, boolean flag, int par3, int par4, CallbackInfo ci) {
        try {
            Minecraft mc = Minecraft.w();
            if (mc == null) {
                return;
            }
            // 城市未开启不画（复刻原版 sim_is_running 判定）
            if (!SimData.running) {
                return;
            }
            // 与 MITE 自身一致：gui_mode != 0 时隐藏一切 HUD 元素（如纯净 HUD 模式）
            if (mc.u != null && mc.u.gui_mode != 0) {
                return;
            }

            // 缩放后屏幕宽高
            awf scaled = new awf(mc.u, mc.d, mc.e);
            int sh = scaled.b(); // 缩放后高度

            // 避让状态
            boolean dev = Minecraft.inDevMode();
            boolean debug = Debug.is_active; // F3 / 调试文本激活
            boolean mitigaui = isMitigauiPresent();

            // 计算起始 y
            int y;
            if (dev || debug) {
                // 调试整列占满左上 → 下移到底部左列（热键栏在底部居中，左列空）
                y = sh - 6 - 2 * LINE_H; // 3 行内容的顶部位置
            } else if (mitigaui) {
                // MITEGAUI 常驻坐标横幅在 y=2 → 留 1 行缝
                y = 14;
            } else {
                // 都不激活 → 贴顶
                y = 2;
            }

            // 文本内容（3 行）
            int day = (mc.f != null) ? mc.f.getDayOfWorld() : SimData.gameDay;
            String header = "§6[模拟城市] §a¥" + SimData.formatMoney(SimEconomy.money());
            String sub = "§b" + SimWorldData.npcs().size() + "§7 名市民 · 第 §e" + day + "§7 天";

            // 左对齐绘制（avi.b(String,int,int,int) = drawStringWithShadow，带阴影在繁忙背景上更可读）
            // ⚠ Mixin 类编译期不继承 GuiIngame，不能用 this.b(...)（avk 继承方法），
            //    直接调 mc.l（编译期类型 avi=FontRenderer）自己的绘制方法。
            mc.l.b(header, 2, y, 0xFFFFFF);
            mc.l.b(sub, 2, y + LINE_H, 0xFFFFFF);
            mc.l.b("§7运行中（/sim 查看详情）", 2, y + 2 * LINE_H, 0xAAAAAA);
        } catch (Throwable t) {
            // 渲染主路径：绝不外抛
            org.apache.logging.log4j.LogManager.getLogger("SimulatedTown")
                    .error("[Sim] 城市 HUD 绘制异常（已拦截）", t);
        }
    }

    /** 尽力探测 MITEGAUI 是否安装（无法探测其"是否开启坐标显示"，只能按是否安装判断）。 */
    private static boolean isMitigauiPresent() {
        if (mitigauiPresentCache != null) {
            return mitigauiPresentCache;
        }
        boolean found = false;
        for (String name : MITEGAUI_CANDIDATES) {
            try {
                Class.forName(name);
                found = true;
                break;
            } catch (Throwable ignored) {
                // 该类名不存在，试下一个
            }
        }
        mitigauiPresentCache = found;
        return found;
    }
}
