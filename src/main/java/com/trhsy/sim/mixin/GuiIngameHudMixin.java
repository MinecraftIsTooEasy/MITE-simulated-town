package com.trhsy.sim.mixin;

import com.trhsy.sim.SimData;
import com.trhsy.sim.data.SimEconomy;
import com.trhsy.sim.data.SimWorldData;
import net.minecraft.GuiIngame;
import net.minecraft.Minecraft;
import net.minecraft.ScaledResolution;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 城市 HUD（主树 / RIC 1.5.5 + FishModLoader 3.4.2 / MITE 1.6.4 deobf 版）。
 *
 * <p>与 fml142 树（FML 1.4.2 / MITF R16e）的 {@code GuiIngameHudMixin} 完全等价，
 * 仅命名风格不同（本树走 RIC 全 deobf：{@code GuiIngame}/{@code Minecraft}/
 * {@code ScaledResolution}/{@code FontRenderer}，字段 {@code fontRenderer}/{@code gameSettings} 等均为可读名；
 * fml142 树则走半 deobf 的混淆名 {@code a/avk/avi} 与 {@code Minecraft.w().l}）。
 *
 * <h3>渲染注入点</h3>
 * <p>{@code GuiIngame.renderGameOverlay(float, boolean, int, int)} RETURN 处追加绘制，
 * 与 fml142 同一方法（deobf 名为 renderGameOverlay，4 参：par3/par4 为缩放后宽高，
 * 但本实现改为用 {@code ScaledResolution} 现算，更稳）。</p>
 *
 * <h3>取 Minecraft 实例</h3>
 * <p>本树 deobf 的 {@code Minecraft} 没有公开的静态 {@code getMinecraft()}（只有私有静态字段
 * {@code theMinecraft}），故用 {@link Shadow} 直接取 {@code GuiIngame} 自身的
 * {@code private final Minecraft mc} 字段，最稳。</p>
 *
 * <h3>落点：左下角常驻 + 智能避让（2026-11-08 用户要求，主树与 fml142 分叉）</h3>
 * <ul>
 *   <li>默认常驻<b>左下角贴底</b>，从根本上避开左上角密集区
 *       （F3 调试、MITEGAUI 坐标、其它 mod 的 HUD 都偏好画在左上）；</li>
 *   <li>仅当 MITEGAUI 已安装且 F3 未开 → 其坐标横幅在左上 y=2，临时留在左上并下移 1 行（y=14）避让横幅；</li>
 *   <li>聊天输入框打开（{@code currentScreen} 为 Chat 类）→ 聊天框盖住左下，整体上移 chatH 像素避让；</li>
 *   <li>F3 调试激活时左上整列被占，但本 HUD 已在左下，无需额外处理。</li>
 * </ul>
 * <p>⚠ fml142 树（FML 1.4.2 / MITF R16e）维持原左上角设计，按用户要求<b>保持不动</b>；
 * 两树在此处已分叉，后续各自维护。</p>
 * <p>⚠ 本树无 fml142 的 {@code Minecraft.inDevMode()}/{@code Debug.is_active}/{@code gui_mode}
 * （它们是 MITF R16e 特供），故 dev 态避让依赖 F3 的 {@code showDebugInfo} 近似覆盖。</p>
 *
 * <h3>数据来源</h3>
 * <p>{@code SimData.running}（城市开启才画）、实时天数 {@code World.getDayOfWorld()}、
 * {@code SimEconomy.money()}、{@code SimWorldData.npcs().size()}。单机集成服务端同 JVM 同 static，直接读。</p>
 *
 * <p><b>⚠ 整体兜底</b>：渲染主路径，任何未捕获异常只记日志不抛，避免拖垮整帧。</p>
 */
@Mixin(GuiIngame.class)
public abstract class GuiIngameHudMixin {

    /** GuiIngame 自带的 Minecraft 实例字段（deobf 名 mc）。 */
    @Shadow
    private net.minecraft.Minecraft mc;

    /** 行高（GUI 像素）。 */
    private static final int LINE_H = 10;

    /** MITEGAUI 可能的入口类名（尽力探测）。 */
    private static final String[] MITEGAUI_CANDIDATES = {
            "ga.mite.mitemod.gaui.trans.GuiOverlayTrans",
            "ga.mite.mitemod.gaui.GuiOverlayTrans",
            "gaui.mods.mite.GuiOverlayTrans"
    };

    private static Boolean mitigauiPresentCache = null;

    @Inject(method = "renderGameOverlay(FZII)V", at = @At("RETURN"))
    private void sim$drawCityHud(float partialTicks, boolean flag, int width, int height, CallbackInfo ci) {
        try {
            if (mc == null) {
                return;
            }
            // 配置开关：true=原版数据 UI，false=自造左下角 UI。dev 客户端没装 ManyLib，
            // 故走独立文件 config/sim-hud.properties（SimHudConfig 每次渲染读文件，改完即生效）。
            if (com.trhsy.sim.config.SimHudConfig.useOriginalHud()) {
                drawOriginalHud();
                return;
            }

            // 城市未开启不画（复刻原版 sim_is_running 判定）
            if (!SimData.running) {
                return;
            }

            // 缩放后屏幕高度
            ScaledResolution scaled = new ScaledResolution(mc.gameSettings, mc.displayWidth, mc.displayHeight);
            int sh = scaled.getScaledHeight();

            // 避让状态（反射探测，避免 GameSettings/聊天字段名随映射版本漂移导致编译失败）
            boolean debug = isDebugOverlayActive(mc);
            boolean mitigaui = isMitigauiPresent();
            boolean chatOpen = isChatOpen();
            int chatH = chatOpen ? getChatBoxHeight() : 0;

            int y;
            if (mitigaui && !debug) {
                // MITEGAUI 坐标横幅常驻左上 y=2 → 留 1 行缝（仍留左上避让横幅）
                y = 14;
            } else {
                // 默认左下角贴底：避让左上角各类信息显示（调试/坐标/其它 mod HUD 都在左上密集）
                // 若聊天输入框打开，聊天框会盖住左下 → 整体上移 chatH 像素避开
                int bottomY = sh - 4 - 3 * LINE_H;
                y = (chatH > 0) ? (bottomY - chatH - 4) : bottomY;
                if (y < 2) {
                    y = 2;
                }
            }

            // 文本内容（3 行）：原版 ClientProxy:78-138 显示 天数(星期)/人口(可雇佣)/金钱
            int day = (mc.theWorld != null) ? mc.theWorld.getDayOfWorld() : SimData.gameDay;
            String header = "§6[模拟城市] §a¥" + SimData.formatMoney(SimEconomy.money());
            // 专用服上客户端 SimWorldData 永远为空，人数须读服务端推送的镜像；
            // 单机集成服同 JVM 时 SimWorldData 有真实数据，镜像也由 SimNetwork 推送覆盖，二者一致。
            String sub = "§b" + SimData.clientHireable + "§7 待雇 · §b" + SimData.clientCitizens
                    + "§7 市民 · 第 §e" + day + "§7 天 §7(" + SimData.weekdayName() + ")";

            // 左对齐 + 阴影（带阴影在繁忙背景上更可读）
            mc.fontRenderer.drawStringWithShadow(header, 2, y, 0xFFFFFF);
            mc.fontRenderer.drawStringWithShadow(sub, 2, y + LINE_H, 0xFFFFFF);
            mc.fontRenderer.drawStringWithShadow("§7运行中（/sim 查看详情）", 2, y + 2 * LINE_H, 0xAAAAAA);
        } catch (Throwable t) {
            org.apache.logging.log4j.LogManager.getLogger("SimulatedTown")
                    .error("[Sim] 城市 HUD 绘制异常（已拦截）", t);
        }
    }

    /**
     * 原版数据 UI（config/sim-hud.properties useOriginalHud=true）。
     *
     * <p>逐行对应原版 {@code ClientProxy.java:55-145} / {@code GuiHud.java}：
     * 顶部居中 y=2；gamemode==999 或未开启时显示 {@code container.sim.trhsy5}（加载中）；
     * F3 调试开启时不画；下界（dimension==1）整体 +20；
     * 创造模式（gamemode==1）只显示人口，其余模式追加资金。
     * 数据全部读服务端推送的客户端镜像（{@link SimData}/{@link SimEconomy}）。</p>
     */
    private void drawOriginalHud() {
        try {
            // F3 调试开启时不画（原版 !gameSettings.showDebugInfo）
            if (isDebugOverlayActive(mc)) {
                return;
            }
            ScaledResolution scaled = new ScaledResolution(mc.gameSettings, mc.displayWidth, mc.displayHeight);
            int centerX = scaled.getScaledWidth() / 2;

            String loading = net.minecraft.I18n.getString("container.sim.trhsy5");
            if (SimData.gameMode == SimData.MODE_NOT_STARTED || !SimData.running) {
                mc.fontRenderer.drawStringWithShadow(loading, centerX, 2, 0xFFFFFF);
                return;
            }

            // 世界名：集成服取文件夹名，专用服显示 "Server"（原版 ClientProxy:65-70）
            String worldName = "Server";
            try {
                net.minecraft.server.MinecraftServer srv = mc.getIntegratedServer();
                if (srv != null) {
                    String folder = srv.getFolderName();
                    if (folder != null && !folder.isEmpty()) {
                        worldName = folder;
                    }
                }
            } catch (Throwable ignored) {
                // 专用服没有集成服，保持 "Server"
            }

            int offset = (mc.thePlayer != null && mc.thePlayer.dimension == 1) ? 20 : 0;
            String weekday = net.minecraft.I18n.getString(weekdayKey(SimData.dayOfWeek));
            String days = net.minecraft.I18n.getStringParams("container.sim.title_days", SimData.gameDay);
            String pop = net.minecraft.I18n.getString("container.sim.trhsy3");
            // 专用服本地 SimWorldData 为空，人数读服务端推送的镜像（与自造 UI 同源）。
            int population = SimData.clientHireable;

            String text;
            if (SimData.gameMode == SimData.MODE_CREATIVE) {
                text = worldName + " " + days + " (" + weekday + ") - " + pop + ": " + population;
            } else {
                String credits = net.minecraft.I18n.getString("container.sim.trhsy4");
                text = worldName + " " + days + " (" + weekday + ") - " + pop + ": " + population
                        + "   " + credits + ": " + SimData.formatMoney(SimEconomy.money());
            }
            mc.fontRenderer.drawStringWithShadow(text, centerX, 2 + offset, 0xFFFFFF);
        } catch (Throwable t) {
            org.apache.logging.log4j.LogManager.getLogger("SimulatedTown")
                    .error("[Sim] 原版数据 UI 绘制异常（已拦截）", t);
        }
    }

    /** 原版 lang 的星期键（container.sim.simSun..simSat），越界回退周日。 */
    private static String weekdayKey(int dayOfWeek) {
        String[] keys = {"container.sim.simSun", "container.sim.simMon", "container.sim.simTue",
                "container.sim.simWed", "container.sim.simThu", "container.sim.simFri", "container.sim.simSat"};
        int i = (dayOfWeek >= 0 && dayOfWeek < keys.length) ? dayOfWeek : 0;
        return keys[i];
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

    /** 聊天输入框是否打开（此时聊天框会盖住左下角，需要上移避让）。 */
    private boolean isChatOpen() {
        if (mc == null || mc.currentScreen == null) {
            return false;
        }
        String name = mc.currentScreen.getClass().getName();
        return name.contains("Chat") || name.contains("chat");
    }

    /**
     * 反射取聊天框（GuiNewChat）的占用高度，用于上移避让。
     *
     * <p>{@code GuiIngame} 的聊天字段名随映射版本漂移（{@code chatGUI}/
     * {@code persistantChatGUI}/{@code theChat}/{@code field_73841_b}），
     * {@code GuiNewChat} 的高度字段同样漂移（{@code field_73838_b}/{@code chatHeight}），
     * 故全部走反射容错，取不到返回 0。</p>
     */
    private int getChatBoxHeight() {
        try {
            Object chat = getFieldReflect(this, "chatGUI", "persistantChatGUI", "theChat", "field_73841_b");
            if (chat == null) {
                return 0;
            }
            Integer h = getIntFieldReflect(chat, "field_73838_b", "chatHeight", "field_96134_q");
            return (h != null) ? h : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    /** 沿类层级反射取任一候选字段（含父类），失败返回 null。 */
    private static Object getFieldReflect(Object obj, String... names) {
        if (obj == null) {
            return null;
        }
        Class<?> c = obj.getClass();
        while (c != null && c != Object.class) {
            for (String n : names) {
                try {
                    java.lang.reflect.Field f = c.getDeclaredField(n);
                    f.setAccessible(true);
                    return f.get(obj);
                } catch (Throwable ignored) {
                    // 该字段名不存在，试下一个
                }
            }
            c = c.getSuperclass();
        }
        return null;
    }

    /** 沿类层级反射取任一候选 int 字段（含父类），失败返回 null。 */
    private static Integer getIntFieldReflect(Object obj, String... names) {
        if (obj == null) {
            return null;
        }
        Class<?> c = obj.getClass();
        while (c != null && c != Object.class) {
            for (String n : names) {
                try {
                    java.lang.reflect.Field f = c.getDeclaredField(n);
                    f.setAccessible(true);
                    return f.getInt(obj);
                } catch (Throwable ignored) {
                    // 该字段名不存在，试下一个
                }
            }
            c = c.getSuperclass();
        }
        return null;
    }

    /**
     * 反射判定 F3/调试覆盖层是否激活（左上整列会被占满）。
     *
     * <p>不同映射版本下 {@code GameSettings} 的调试字段名可能漂移（如 {@code showDebugInfo}/
     * {@code hideGUI}/{@code debug}），直接按名访问会在编译期失败。
     * 这里走反射，对所有候选布尔字段名逐一尝试，命中其一为真即视为激活。</p>
     */
    private static boolean isDebugOverlayActive(net.minecraft.Minecraft mc) {
        if (mc == null || mc.gameSettings == null) {
            return false;
        }
        return getBooleanField(mc.gameSettings, "showDebugInfo", "hideGUI", "debug", "showDebugProfilerChart");
    }

    /** 反射读取某对象上任一候选布尔字段，命中且为真返回 true。 */
    private static boolean getBooleanField(Object obj, String... names) {
        for (String n : names) {
            try {
                java.lang.reflect.Field f = obj.getClass().getDeclaredField(n);
                f.setAccessible(true);
                if (Boolean.TRUE.equals(f.get(obj))) {
                    return true;
                }
            } catch (Throwable ignored) {
                // 该字段名不存在或不可读，试下一个
            }
        }
        return false;
    }
}
