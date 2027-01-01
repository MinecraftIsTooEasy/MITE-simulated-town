#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""从三个 .lang 文件生成内联三语种的 SimLang.java。"""
import os

BASE = r"E:\fish-example-mod-main\fml142"
LANG_DIR = os.path.join(BASE, "src", "main", "resources", "assets", "sim", "lang")
OUT = os.path.join(BASE, "src", "main", "java", "com", "trhsy", "sim", "SimLang.java")


def load_map(path):
    m = {}
    with open(path, "r", encoding="utf-8") as f:
        for line in f:
            s = line.strip()
            if not s or s.startswith("#"):
                continue
            idx = s.find("=")
            if idx < 0:
                continue
            m[s[:idx].strip()] = s[idx + 1:].strip()
    return m


def to_java_literal(text):
    # 每行：转义反斜杠与双引号，并附 "\\n"，多行用 " + " 拼接
    parts = []
    for ln in text.split("\n"):
        esc = ln.replace("\\", "\\\\").replace('"', '\\"')
        parts.append('            "' + esc + '\\n"')
    return " +\n".join(parts)


def build_const(name, mapping):
    body = "\n".join("{}={}".format(k, v) for k, v in mapping.items())
    return "    private static final String {} =\n{};\n".format(name, to_java_literal(body))


zh_cn = load_map(os.path.join(LANG_DIR, "zh_CN.lang"))
zh_tw = load_map(os.path.join(LANG_DIR, "zh_TW.lang"))
en_us = load_map(os.path.join(LANG_DIR, "en_US.lang"))

print("counts: zh_CN={} zh_TW={} en_US={}".format(len(zh_cn), len(zh_tw), len(en_us)))

CONSTS = build_const("ZH_CN", zh_cn) + build_const("ZH_TW", zh_tw) + build_const("EN_US", en_us)

HEADER = '''package com.trhsy.sim;

import com.google.common.eventbus.Subscribe;
import net.xiaoyu233.fml.reload.event.LanguageResourceReloadEvent;
import net.xiaoyu233.fml.reload.event.MITEEvents;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.Timer;
import java.util.TimerTask;

/**
 * 模拟城市 —— 翻译注入（FML 1.4.2 专用）。
 *
 * <p><b>根因</b>：FML 1.4.2 的 {@code Translations} 静态表<b>游戏根本不读</b>
 * （全项目零引用），是张死表；而 MITE 的翻译链是
 * {@code Translator → bu(LocaleI18n) → bv(LocaleLanguage)}，实时表在 {@code bv} 的实例字段 {@code d}。
 * 运行时混淆名已在 1.6.4-MITE.jar 字节码核实：{@code bu.a} 持有 {@code bv} 单例，{@code bv.d} 是翻译 Map。</p>
 *
 * <p><b>解法（双通道 + 确定性重注入）</b>：
 * <ol>
 *   <li><b>官方通道</b>：订阅 {@link LanguageResourceReloadEvent}（FML 在加载每种语言时 post，
 *       携带该语言的翻译 Map 与 languageKey），把本 mod 对应语言条目 putAll 进事件表；</li>
 *   <li><b>实时通道</b>：同一时刻直接反射灌进 {@code bu.a.d}（MITE 实时翻译表）。
 *       FML 1.4.2 的注入回调 {@code a(List)} 是空壳，事件表未必回流到 {@code bv.d}，
 *       故必须直接注入才能保证物品/方块名真正显示；</li>
 *   <li><b>确定性重注入</b>：游戏启动后（locale 完全就绪）用 Timer 再灌一次，并按<b>实时表里
 *       已加载的原版键</b>推断当前语言，避免事件时序/被后续加载覆盖导致串语言或漏注入。</li>
 * </ol>
 * 每次注入都按当前语言选对应语种，绝不串语言。</p>
 *
 * <p><b>注意</b>：{@code bv.a(Map)} 是 clear+putAll，会清空原版翻译，<b>禁用</b>；
 * 这里只 {@code putAll} 进 {@code bv.d}，绝不 clear。</p>
 */
public final class SimLang {

'''

TAIL = '''
    private SimLang() {
    }

    /** 在 postInit 调用：订阅语言重载事件 + 调度确定性延迟重注入。 */
    public static void init() {
        MITEEvents.MITE_EVENT_BUS.register(new LangHandler());
        scheduleReinject();
    }

    /** 语言重载事件处理器——FML 在加载每种语言时 post，附带来语言 key 与实时翻译表。 */
    public static final class LangHandler {
        @Subscribe
        public void onLanguageReload(LanguageResourceReloadEvent event) {
            String key = event.getLanguageKey();
            Map<String, String> map = mapForLocale(key);
            if (map == null || map.isEmpty()) {
                return;
            }
            // 官方通道：写入事件携带的翻译表（FML 设计意图）
            try {
                event.getTranslation().putAll(map);
            } catch (Throwable ignored) {
            }
            // 实时通道：直接灌进 MITE 实时翻译表（bu.a.d）
            injectLive(key, map);
            SimMod.LOGGER.info("[Sim] 已注入翻译 {} 条（locale={}）", map.size(), key);
            // 事件可能在基础翻译加载之前触发，稍后确定性重注入以兜底
            scheduleDelayedReinject();
        }
    }

    /** 立即按事件语言 key 选对应语种。 */
    private static Map<String, String> mapForLocale(String key) {
        if (key == null) {
            return parse(ZH_CN);
        }
        if (key.startsWith("zh_TW") || key.contains("TW")) {
            return parse(ZH_TW);
        }
        if (key.startsWith("zh")) {
            return parse(ZH_CN);
        }
        if (key.startsWith("en")) {
            return parse(EN_US);
        }
        return parse(ZH_CN);
    }

    /** 读实时翻译表，按当前已加载的原版键推断语言（zh_CN/zh_TW/en_US）。 */
    private static Map<String, String> mapForLiveLocale() {
        String locale = detectLocaleFromLive();
        if ("en_US".equals(locale)) {
            return parse(EN_US);
        }
        if ("zh_TW".equals(locale)) {
            return parse(ZH_TW);
        }
        return parse(ZH_CN);
    }

    /** 确定性重注入：游戏启动后、locale 完全就绪时再灌一次，规避事件时序/被覆盖。 */
    private static void ensureInjected() {
        try {
            Map<String, String> live = getLiveMap();
            if (live == null) {
                return;
            }
            Map<String, String> map = mapForLiveLocale();
            live.putAll(map);
            SimMod.LOGGER.info("[Sim] 延迟重注入翻译 {} 条", map.size());
        } catch (ClassNotFoundException cnfe) {
            // 服务端 / 无客户端翻译类：无需翻译，静默跳过。
        } catch (Throwable t) {
            SimMod.LOGGER.warn("[Sim] 延迟重注入跳过: {}", t.getMessage());
        }
    }

    private static void scheduleReinject() {
        try {
            Timer timer = new Timer("SimLang-reinject", true);
            timer.schedule(new TimerTask() {
                @Override
                public void run() {
                    ensureInjected();
                }
            }, 1500L);
            timer.schedule(new TimerTask() {
                @Override
                public void run() {
                    ensureInjected();
                }
            }, 4000L);
        } catch (Throwable t) {
            SimMod.LOGGER.warn("[Sim] 翻译重注入调度失败: {}", t.getMessage());
        }
    }

    private static void scheduleDelayedReinject() {
        try {
            Timer timer = new Timer("SimLang-delayed", true);
            timer.schedule(new TimerTask() {
                @Override
                public void run() {
                    ensureInjected();
                }
            }, 800L);
        } catch (Throwable ignored) {
        }
    }

    /**
     * 直接注入 MITE 实时翻译表（bu.a.d）。
     * 运行时混淆名（已在 1.6.4-MITE.jar 字节码核实）：
     *   bu = LocaleI18n，静态字段 a 持有 bv(LocaleLanguage) 实例；
     *   bv = LocaleLanguage（源自 StringTranslate.java），实例字段 d 是翻译 Map。
     */
    private static void injectLive(String localeKey, Map<String, String> map) {
        try {
            injectIntoLive(map);
        } catch (ClassNotFoundException cnfe) {
            // 服务端 / 无客户端翻译类：无需翻译，静默跳过。
        } catch (Throwable t) {
            SimMod.LOGGER.warn("[Sim] 实时翻译注入跳过(locale={}): {}", localeKey, t.getMessage());
        }
    }

    private static void injectIntoLive(Map<String, String> map) throws Exception {
        Object bvInstance = getLiveInstance();
        if (bvInstance == null) {
            return;
        }
        Field fd = bvInstance.getClass().getDeclaredField("d");
        fd.setAccessible(true);
        Object d = fd.get(bvInstance);
        if (d instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, String> live = (Map<String, String>) d;
            live.putAll(map);
        }
    }

    /** 取实时翻译 Map（bu.a.d）；取不到返回 null。 */
    @SuppressWarnings("unchecked")
    private static Map<String, String> getLiveMap() throws Exception {
        Object bvInstance = getLiveInstance();
        if (bvInstance == null) {
            return null;
        }
        Field fd = bvInstance.getClass().getDeclaredField("d");
        fd.setAccessible(true);
        Object d = fd.get(bvInstance);
        return (d instanceof Map) ? (Map<String, String>) d : null;
    }

    private static Object getLiveInstance() throws Exception {
        Class<?> bu = Class.forName("bu");
        Field fa = bu.getDeclaredField("a");
        fa.setAccessible(true);
        Object bvInstance = fa.get(null);
        if (bvInstance == null) {
            Class<?> bv = Class.forName("bv");
            Method gi = bv.getDeclaredMethod("a");
            gi.setAccessible(true);
            bvInstance = gi.invoke(null);
        }
        return bvInstance;
    }

    /** 依据实时表里某个稳定原版键的值推断当前语言（中文/英文；默认简中）。 */
    private static String detectLocaleFromLive() {
        try {
            Map<String, String> live = getLiveMap();
            if (live == null) {
                return "zh_CN";
            }
            for (String probe : new String[]{"tile.stone.name", "item.paper.name", "tile.dirt.name"}) {
                String v = live.get(probe);
                if (v == null) {
                    continue;
                }
                String lower = v.toLowerCase();
                if (lower.contains("stone") || lower.contains("paper") || lower.contains("dirt")) {
                    return "en_US";
                }
                // 非英文即视为中文（简中；繁中用户会显示简中，影响极小）
                return "zh_CN";
            }
        } catch (Throwable ignored) {
        }
        return "zh_CN";
    }

    private static Map<String, String> parse(String text) {
        Map<String, String> m = new HashMap<String, String>();
        for (String raw : text.split("\\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            int idx = line.indexOf('=');
            if (idx < 0) {
                continue;
            }
            m.put(line.substring(0, idx).trim(), line.substring(idx + 1).trim());
        }
        return m;
    }
}
'''

content = HEADER + CONSTS + TAIL

with open(OUT, "w", encoding="utf-8") as f:
    f.write(content)

print("written:", OUT, "bytes=", len(content.encode("utf-8")))
