package com.trhsy.sim.util;

/**
 * 运行时检测 MITE-ITF（R16e）是否加载。
 *
 * <p>用于「无 ITF 端」专属补丁的门控：ITF 自己已经把高位方块 ID 的读取端
 * （{@code ChunkMixin} / {@code WorldMixin}）和网络端
 * （{@code Packet97MultiBlockChangeMixin}）全部接管，本模组不能重复修，
 * 否则两个 mod 抢同一个协议/注入点会互相破坏。
 *
 * <p><b>为什么放在独立工具类而不是 mixin 类里</b>：mixin 类的可变静态字段会被
 * 合并进目标类，多个 mixin 目标共享同一份类名空间时容易串味；独立类有自己
 * 的类初始化，语义清晰。{@code Class.forName} 只在首次调用时执行一次。
 *
 * <p>候选类取三个不同作用域（方块注册 / 客户端入口 / 网络 mixin），任一存在
 * 即判定 ITF 存在，避免专用服务端缺少 client 包时误判。
 */
public final class SimItfDetector {

    private static final String[] ITF_MARKERS = {
            "net.oilcake.mitelros.block.Blocks",
            "net.oilcake.mitelros.client.MITEisTooFalseMod",
            "net.oilcake.mitelros.mixins.network.Packet97MultiBlockChangeMixin"
    };

    private static final boolean ITF_PRESENT = detect();

    private SimItfDetector() {
    }

    private static boolean detect() {
        ClassLoader loader = SimItfDetector.class.getClassLoader();
        if (loader == null) {
            loader = ClassLoader.getSystemClassLoader();
        }
        for (String marker : ITF_MARKERS) {
            try {
                // 只查 class 资源是否存在：Class.forName 默认 initialize=true，
                // 会触发 ITF 的 Blocks.<clinit> 提前注册方块，属于副作用，绝不能用。
                if (loader.getResource(marker.replace('.', '/') + ".class") != null) {
                    return true;
                }
            } catch (Throwable ignored) {
                // 继续尝试下一个标记类
            }
        }
        return false;
    }

    /** ITF 已加载时为 true（此时高位 ID 与 Packet97 由 ITF 负责）。 */
    public static boolean isItfPresent() {
        return ITF_PRESENT;
    }
}
