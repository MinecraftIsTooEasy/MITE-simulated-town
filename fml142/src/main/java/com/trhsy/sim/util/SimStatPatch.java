package com.trhsy.sim.util;

import com.trhsy.sim.SimMod;
import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.StatisticList;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * R196 的 {@code StatList.mineBlockStatArray} 只在 block id 0–255 范围内建表
 * （{@code initMinableStats} 里 {@code new StatBase[256]}），而本模组的方块 ID 从 1780 起。
 * 玩家在生存模式挖掉任一 Sim 方块（例如浅层锡矿石 {@code TIN_ORE = 1784}）时，
 * ITF 的 {@code ItemInWorldManager.tryHarvestBlock} 会执行
 * {@code addStat(StatList.mineBlockStatArray[block.blockID], 1)} →
 * {@code ArrayIndexOutOfBoundsException: 1784} 直接崩服务端。
 *
 * <p>同理 {@code objectUseStats}/{@code objectBreakStats} 容量虽为 32000，但高 ID 物品槽位
 * 若在 {@code StatList.initStats} 之后才注册（本模组即如此）会留 null，
 * 使用/损耗 Sim 物品时 {@code addStat(null)} 会 NPE。
 *
 * <p>修复：在 preInit 内容注册完成后——
 * <ol>
 *   <li>把 {@code mineBlockStatArray} 扩容到 {@code Block.blocksList.length}(4096)，
 *       并为所有 {@code id ≥ 原表长} 且 {@code blocksList[id] != null} 的方块补登记 stat；</li>
 *   <li>为 {@code objectUseStats}/{@code objectBreakStats} 中所有 null 槽位（对应真实物品）补登记。</li>
 * </ol>
 * 全部走反射：编译期 classpath 没有 {@code Statistic}/{@code CraftingStatistic}
 * （R16e 实际类名是 {@code CraftingStatistic}，旧反编译源叫 {@code StatCrafting}，二者都尝试），
 * 故不使用任何编译期签名，最大化兼容。实例化失败时借用一个安全的既有 stat，保证既不越界也不 NPE。
 */
public final class SimStatPatch {

    private SimStatPatch() {
    }

    public static void fixStatArrays() {
        try {
            Class<?> listClass = StatisticList.class;

            // 1) 方块挖掘统计：扩容到 blocksList 长度并补登记高位方块
            Field mineField = listClass.getDeclaredField("mineBlockStatArray");
            mineField.setAccessible(true);
            Object[] mine = patchTable(mineField, Block.blocksList.length, true, 0x1000000);
            if (mine != null) {
                SimMod.LOGGER.info("[Sim] 统计数组修补：mineBlockStatArray 已扩容至 {} 并补登记高位方块", mine.length);
            }

            // 2) 物品使用/损耗统计：容量已够，仅补 null 槽位
            patchTable(listClass.getDeclaredField("objectUseStats"), -1, false, 0x1020000);
            patchTable(listClass.getDeclaredField("objectBreakStats"), -1, false, 0x1030000);
        } catch (Throwable t) {
            SimMod.LOGGER.error("[Sim] 统计数组修补失败（不影响其它功能，但挖高位方块仍可能崩溃）", t);
        }
    }

    /**
     * 读取并（按需）扩容某张 Stat 数组，为所有 null 槽位（且对应 block/item 存在）补登记。
     *
     * @param forceSize  >0 时强制扩容到该长度（用于方块表）；<=0 时仅补 null 槽位不扩容
     * @param isBlockTable true=按 Block.blocksList 取材；false=按 Item.itemsList 取材
     * @param idBase        stat 的 id 基数（与 MITE 原逻辑一致：挖掘 0x1000000 / 使用 0x1020000 / 损耗 0x1030000）
     * @return 修补后的数组（可能为 null 表示无需处理/失败）
     */
    private static Object[] patchTable(Field field, int forceSize, boolean isBlockTable, int idBase) throws Exception {
        field.setAccessible(true);
        Object raw = field.get(null);
        if (!(raw instanceof Object[])) {
            return null;
        }
        Object[] cur = (Object[]) raw;

        int targetSize = cur.length;
        if (forceSize > cur.length) {
            targetSize = forceSize;
        }
        // 方块表还要保证覆盖 blocksList 的全部有效 id
        if (isBlockTable && Block.blocksList.length > targetSize) {
            targetSize = Block.blocksList.length;
        }

        Object[] result = cur;
        boolean resized = targetSize > cur.length;
        if (resized) {
            // ★ 必须保持数组的运行时组件类型（Statistic[] / StatBase[]），
            // 不能用 new Object[targetSize]：field.set(null, result) 会因类型不匹配
            // 抛 IllegalArgumentException（2026-11-06 日志「统计数组修补失败」的根因，
            // 报在 patchTable.java:117）。字段本身非 final，类型正确即可直接写回。
            result = (Object[]) Array.newInstance(cur.getClass().getComponentType(), targetSize);
            System.arraycopy(cur, 0, result, 0, cur.length);
        }

        boolean changed = resized;
        int filled = 0;
        for (int i = 0; i < targetSize; i++) {
            if (result[i] != null) {
                continue; // 已登记（MITE 原表或之前补过），跳过
            }
            Object subject = isBlockTable
                    ? (i < Block.blocksList.length ? Block.blocksList[i] : null)
                    : (i < Item.itemsList.length ? Item.itemsList[i] : null);
            if (subject == null) {
                continue; // 该 id 无任何方块/物品 → 槽位永不访问，留 null 即可
            }
            String name = isBlockTable
                    ? ((Block) subject).getLocalizedName()
                    : ((Item) subject).getStatName();
            Object stat = createStat(idBase + i, name, i);
            if (stat == null) {
                stat = borrowSafe(cur); // 兜底：借用一个安全的既有 stat，保证不 NPE
            }
            if (stat != null) {
                result[i] = stat;
                filled++;
                changed = true;
            }
        }

        if (changed) {
            field.set(null, result);
        }
        if (filled > 0) {
            SimMod.LOGGER.info("[Sim]   补登记 {} 个高位 {}", filled, isBlockTable ? "方块" : "物品");
        }
        return result;
    }

    /** 反射实例化 MITE 的 CraftingStatistic（或旧名 StatCrafting）：构造器 (int,String,int) + registerStat()。 */
    private static Object createStat(int id, String name, int subId) {
        String[] candidates = {"net.minecraft.CraftingStatistic", "net.minecraft.StatCrafting"};
        for (String cn : candidates) {
            try {
                Class<?> clazz = Class.forName(cn);
                java.lang.reflect.Constructor<?> ctor = clazz.getDeclaredConstructor(int.class, String.class, int.class);
                ctor.setAccessible(true);
                Object stat = ctor.newInstance(id, name, subId);
                // registerStat()：把 stat 登记进全局表并返回自身
                try {
                    Method reg = clazz.getMethod("registerStat");
                    reg.setAccessible(true);
                    reg.invoke(stat);
                } catch (Throwable ignored) {
                    // 即使登记失败，实例本身仍可被 addStat 正常使用
                }
                return stat;
            } catch (Throwable ignored) {
                // 尝试下一个候选类名
            }
        }
        return null;
    }

    /** 从已有数组里借一个非 null 的 stat 作兜底（例如 stone 的挖掘 stat）。 */
    private static Object borrowSafe(Object[] arr) {
        if (arr == null) {
            return null;
        }
        for (Object o : arr) {
            if (o != null) {
                return o;
            }
        }
        return null;
    }
}
