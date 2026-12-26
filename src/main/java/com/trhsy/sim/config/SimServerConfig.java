package com.trhsy.sim.config;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.npc.NpcNames;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

/**
 * 服务端权威配置（对齐原版 1.12.2 {@code ConfigLoader.Gameplay} + {@code ConfigLoader.Nameplay}）。
 *
 * <p>原版把游戏性配置与 3 张可配姓名表放在 Forge 配置文件中，玩家登录时由
 * {@code SimConfigSync} + {@code ConfigSyncPacket} 从服务端下发到客户端并落盘。
 * 主树原先把配置全挂在可选的 ManyLib 客户端菜单里，专用服务端只能读默认值；
 * 本类补上服务端侧文件 {@code config/sim-server.properties}，由
 * {@link com.trhsy.sim.network.packets.S2CSimConfigSync} 在玩家登录时下发，
 * 姓名表亦接入 {@link NpcNames} 的实际取名逻辑。</p>
 */
public final class SimServerConfig {

    public static final String FILE_NAME = "config/sim-server.properties";

    private static final String[] KEYS = {
            "npcNameStyle", "populationLimit", "lumberArea", "folkTalking",
            "expensiveRecipes", "materialReminder", "stopRain",
            "maleNames", "femaleNames", "surnames"
    };

    private static final Properties PROPS = new Properties();
    private static boolean loaded = false;

    private SimServerConfig() {
    }

    /** 首次访问时从磁盘读取；不存在则写入一份注释默认值。 */
    public static synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        File f = new File(FILE_NAME);
        try {
            if (f.isFile()) {
                try (InputStreamReader in = new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8)) {
                    PROPS.load(in);
                }
            } else {
                PROPS.setProperty("npcNameStyle", "auto");
                PROPS.setProperty("populationLimit", "0");
                PROPS.setProperty("lumberArea", "60");
                PROPS.setProperty("folkTalking", "true");
                PROPS.setProperty("expensiveRecipes", "false");
                PROPS.setProperty("materialReminder", "3");
                PROPS.setProperty("stopRain", "false");
                PROPS.setProperty("maleNames", "");
                PROPS.setProperty("femaleNames", "");
                PROPS.setProperty("surnames", "");
                f.getParentFile().mkdirs();
                try (OutputStreamWriter out = new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8)) {
                    PROPS.store(out, "Simulated Town server-authoritative config (synced to clients on login)");
                }
            }
            // 服务端自身 JVM 也用这份权威值（专用服无客户端 ManyLib）
            SimConfig.applyServerSync(snapshot());
            SimMod.LOGGER.info("[Sim] 已加载服务端配置 {}", FILE_NAME);
        } catch (Throwable t) {
            SimMod.LOGGER.warn("[Sim] 服务端配置读取失败，使用默认值: {}", t.toString());
        }
    }

    public static String[] snapshot() {
        load();
        String[] out = new String[KEYS.length];
        for (int i = 0; i < KEYS.length; i++) {
            String v = PROPS.getProperty(KEYS[i]);
            out[i] = v == null ? "" : v;
        }
        return out;
    }

    /** 服务端生效的门控（自然人口增长读此值而非客户端 ManyLib 默认值）。 */
    public static int populationLimit() {
        return parseInt("populationLimit", 0);
    }

    public static boolean folkTalking() {
        return parseBool("folkTalking", true);
    }

    public static boolean stopRain() {
        return parseBool("stopRain", false);
    }

    public static String npcNameStyle() {
        load();
        String v = PROPS.getProperty("npcNameStyle", "auto");
        return v == null || v.trim().isEmpty() ? "auto" : v.trim().toLowerCase(java.util.Locale.ROOT);
    }

    /** 自定义姓名表（逗号分隔；空数组 = 用原版默认表）。 */
    public static String[] maleNames() {
        return parseNames("maleNames");
    }

    public static String[] femaleNames() {
        return parseNames("femaleNames");
    }

    public static String[] surnames() {
        return parseNames("surnames");
    }

    private static String[] parseNames(String key) {
        load();
        String raw = PROPS.getProperty(key, "");
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        String[] parts = raw.split("[,，;；]");
        java.util.List<String> list = new java.util.ArrayList<String>();
        for (String p : parts) {
            String s = p.trim();
            if (!s.isEmpty()) {
                list.add(s);
            }
        }
        return list.isEmpty() ? null : list.toArray(new String[0]);
    }

    private static int parseInt(String key, int def) {
        load();
        try {
            return Integer.parseInt(PROPS.getProperty(key, String.valueOf(def)).trim());
        } catch (Throwable t) {
            return def;
        }
    }

    private static boolean parseBool(String key, boolean def) {
        load();
        String v = PROPS.getProperty(key);
        return v == null ? def : Boolean.parseBoolean(v.trim());
    }
}
