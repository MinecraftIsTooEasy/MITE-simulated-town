package com.trhsy.sim.mixin;

/**
 * mixin 包标记——{@code InjectionConfig.Builder} 需要一个 {@link Package} 引用，
 * 加载器会把本包内所有 {@code @Mixin} 类注入目标。
 */
public final class PackageMarker {
    private PackageMarker() {
    }
}
