package com.trhsy.sim.building;

import net.minecraft.Block;

import java.util.HashMap;
import java.util.Map;

/**
 * 一栋建筑的可建造数据（对应原版 BuildingBlueprint 的解析产物）。
 *
 * <h3>文件格式（原版逐字语义，已核对 JobBuilder/BuildingBlueprint）</h3>
 * <pre>
 * 行1: 长x宽x高            （length x width x height）
 * 行2: 图例，分号分隔       A=minecraft:air,0;C=...;AU=作者;DIR=朝向;DESC=描述;JOB=职业
 * 行3+: height 行，每行 length*width 字符 —— 每行是一整层（y 自下而上）
 * </pre>
 *
 * <h3>索引换算（JobBuilder.java:542-553 实测）</h3>
 * 行内先 x 后 z：index = y*(length*width) + z*length + x。
 *
 * <h3>世界坐标（direction=0，JobBuilder.java:269-270 实测）</h3>
 * worldX = startX + x；worldY = startY + y；worldZ = startZ - z。
 * 其余三个朝向是这个基向量的旋转。
 *
 * <h3>特殊字符（BuildingBlueprint.java:107-296 实测）</h3>
 * <ul>
 *   <li>{@code $} = 控制箱（meta 按建筑类型：银行→1、其他/特殊→2、其余→0，
 *       对齐原版 {@code BuildingBlueprint.java:116-135,533-550}）</li>
 *   <li>{@code !} 及 {@code Ã€~Ã’}（UTF-8 双重编码缺陷字符）= 地毯 meta 0~7</li>
 *   <li>{@code *} / {@code +} / {@code -} = 灯箱 meta 0 / 3 / 5</li>
 *   <li>{@code 0-9} = 原版 BlockSpecial（已移植：{@code BlueprintRegistry} 解析为
 *       {@code SimBlocks.SPECIAL}，{@code BuildJob} 建造时按空气落位——原版它就是
 *       {@code BlockAir} 子类，不可见、无碰撞；meta 0-9 仅是不可见的状态变体，
 *       视觉/碰撞完全等价，故主树统一为 meta 0）</li>
 *   <li>其余字符查图例；图例也没有 → 空气</li>
 * </ul>
 */
public class Blueprint {

    /** 图例里的一项：符号 → 1.12.2 方块注册名 + meta。 */
    public static class Symbol {
        public final String blockName;
        public final int meta;

        Symbol(String blockName, int meta) {
            this.blockName = blockName;
            this.meta = meta;
        }
    }

    /** 解析后的一个方块槽位。 */
    public static class Cell {
        public final Block block;
        public final int meta;
        /**
         * 该格是否按原版 {@code BuildingBlueprint.isRequiredBlock()} 判定为「不需要玩家供料」。
         * 目前仅用于原版 {@code minecraft:ice}：1.12.2 冰不在建材列表（免费自动放置），
         * 但 MITE 1.6.4 冰会无条件融成流动水，故改映为淡蓝玻璃；此标记保证改映后仍不消耗玻璃材料。
         * 纯内存字段，不写入存档。
         */
        public final boolean freeSupply;

        Cell(Block block, int meta) {
            this(block, meta, false);
        }

        Cell(Block block, int meta, boolean freeSupply) {
            this.block = block;
            this.meta = meta;
            this.freeSupply = freeSupply;
        }
    }

    public String name;
    public String desc = "";
    public String author = "";
    /** 工作类型（蓝图行2 的 {@code JOB=} 字段；非空表示该蓝图是"工作建筑"，可被控制器招募）。 */
    public String job = "";
    /**
     * 是否"免费建造"（仅扣金钱、不消耗方块）。
     * 由蓝图行2 的 {@code FREE=1} 声明。
     * 默认 false —— 即绝大多数建筑需要从附近箱子取出材料才能建造；
     * 仅"1单元牢房"等少数特定建筑标记 FREE=1 走纯金钱路线。
     */
    public boolean free = false;
    /** 蓝图内床的数量（住宅类据此推导可入住人数）。 */
    public int bedCount = 0;
    /** 资源分类（资源文件夹名，如 residential / other / work）。 */
    public String category = "";
    /** 分类显示名（由 registry 填充，如 "住宅"）。 */
    public String categoryName = "未分类";
    public int direction = 0;
    public int length;
    public int width;
    public int height;

    public Cell[] cells;

    /**
     * 按依赖排序的格子访问顺序（由 {@link SimBlockPlacer#placementOrder} 生成）。
     * 不改动 cells 原索引语义，供 BuildingPlacer / BuildJob 共用；旧档直接构造 Blueprint 时
     * 若为 null，调用方回退到自然顺序。
     */
    public int[] placementOrder;

    /** 控制箱在蓝图内的偏移（放置时以此为锚点，保证点击的箱子就是控制箱）。 */
    public int controlX = -1;
    public int controlY = -1;
    public int controlZ = -1;

    /** 非空气方块数（计费用的"工作量"）。 */
    public int solidCount;

    /** 图例：符号 → 1.12.2 注册名+meta，供调试与后续扩大蓝图复用。 */
    public final Map<String, Symbol> legend = new HashMap<>();

    public int indexSize() {
        return this.length * this.width * this.height;
    }

    public int indexOf(int x, int y, int z) {
        return y * (this.length * this.width) + z * this.length + x;
    }
}
