package com.trhsy.sim.key;

import com.trhsy.sim.SimMod;
import moddedmite.rustedironcore.api.event.Handlers;
import moddedmite.rustedironcore.api.event.listener.IKeybindingListener;
import moddedmite.rustedironcore.api.event.listener.ITickListener;
import net.minecraft.KeyBinding;
import net.minecraft.Minecraft;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 按键绑定（逐项对齐原版 {@code key/KeyboardManager.java:16-40}）。
 *
 * <p>原版只有 {@code SUMMON}（H 键，keyCode 47），按下时仅打印一条
 * {@code "加载所有建筑"} 日志——即空壳，不触发任何蓝图重载或 GUI。
 * 主树保持同样的空壳语义，不擅自扩展功能。</p>
 *
 * <h3>平台差异（实证）</h3>
 * <ul>
 *   <li>FML 3.4.2 自身没有 {@code KeyInputEvent}/{@code ClientRegistry}；
 *       但前置 RustedIronCore 1.5.5 提供 {@link Handlers#Keybinding}（由
 *       {@code GameSettingsMixin.onKeybindingsInit} 并入 {@code gameSettings.keyBindings}）
 *       与 {@link Handlers#Tick} 的 {@code onClientTick(Minecraft)}（由
 *       {@code MinecraftMixin} 每 tick 触发）。</li>
 *   <li>MITE {@code KeyBinding(String,int)} 只有描述键与键码两参，原版
 *       {@code ModKeyBinding} 的 {@code KeyConflictContext}/{@code KeyModifier}/
 *       分类 {@code "sim_mod"} 在此平台不存在；描述键直接沿用原版 lang 键
 *       {@code key.sim.activate_skill_simfiles_loading}，由
 *       {@code GameSettings.getKeyBindingDescription} 经 {@code I18n.getString} 翻译。</li>
 *   <li>MITE {@link KeyBinding#isPressed()} 是消费型（{@code pressTime>0} 时返回 true 并自减），
 *       每次按下由 {@code KeyBinding.onTick} 置 1，故在 {@code onClientTick} 里调用
 *       天然等价于原版一次 {@code KeyInputEvent}，无需额外边沿检测。</li>
 * </ul>
 *
 * <p>只从 {@code SimClient}（client 入口点）调用 {@link #init()}，服务端不加载本类。</p>
 */
public final class KeyboardManager {

    /** 对齐原版 {@code KeyboardManager.KEY_BINDINGS}。 */
    public static final List<KeyBinding> KEY_BINDINGS = new ArrayList<>();

    /** 原版 H 键（47）：{@code key.sim.activate_skill_simfiles_loading}。 */
    public static final KeyBinding SUMMON = new KeyBinding(
            "key.sim.activate_skill_simfiles_loading", 47);

    static {
        KEY_BINDINGS.add(SUMMON);
    }

    private KeyboardManager() {
    }

    /** 从客户端入口点调用：把按键交给 RIC 注册并挂上客户端 tick 回调。 */
    public static void init() {
        Handlers.Keybinding.register(new IKeybindingListener() {
            @Override
            public void onKeybindingRegister(Consumer<KeyBinding> registrar) {
                for (KeyBinding binding : KEY_BINDINGS) {
                    registrar.accept(binding);
                }
            }
        });
        Handlers.Tick.register(new ITickListener() {
            @Override
            public void onClientTick(Minecraft client) {
                onKeyPressed();
            }
        });
        SimMod.LOGGER.info("[Sim] 已注册 {} 个按键（H = 重新加载蓝图）", KEY_BINDINGS.size());
    }

    /** 对齐原版 {@code KeyboardManager.onKeyPressed(KeyInputEvent)}。 */
    private static void onKeyPressed() {
        try {
            if (SUMMON.isPressed()) {
                SimMod.LOGGER.info("[Sim] 加载所有建筑");
            }
        } catch (Throwable t) {
            // 输入回调不能拖垮客户端 tick
            SimMod.LOGGER.warn("[Sim] 按键处理异常：{}", t.toString());
        }
    }
}
