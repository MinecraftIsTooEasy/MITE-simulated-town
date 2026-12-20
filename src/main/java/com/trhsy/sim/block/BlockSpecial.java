package com.trhsy.sim.block;

import net.minecraft.Block;
import net.minecraft.BlockConstants;
import net.minecraft.Entity;
import net.minecraft.Material;
import net.minecraft.World;

/**
 * 模拟城市的"气体"占位方块（原版 simulated-1.12.2 的 {@code BlockSpecial} 继承 {@code BlockAir}）。
 *
 * <h3>它<b>不是</b>一个真正的方块（2026-10-05 修正）</h3>
 * 用户指出"自造空气纯属 bug 产物"，核实后确认判断正确：
 * <ul>
 *   <li>本方块<b>永远不会出现在世界里</b>——建造放置循环一律把它当空气处理
 *       （{@code BuildJob}：{@code world.setBlockToAir(wx, wy, wz)}；
 *        {@code BuildingPlacer}：直接 {@code continue}）。</li>
 *   <li>它存在的唯一作用是<b>充当蓝图字符的占位标记</b>：
 *       {@code BlueprintRegistry.bindModBlocks(...)} 把蓝图里的气体字符
 *       {@code 0}~{@code 9} 映射到本方块 id，解析期靠它识别"这格是气体"。</li>
 *   <li>玩家完全不需要、也不应该拿到它。原版 1.12.2 会注册物品形态，
 *       但那只是历史包袱——因为 {@code renderAsNormalBlock=false} 且不可见，
 *       物品形态在世界里只是个永远放不出来的图标。</li>
 * </ul>
 *
 * <p><b>本次修正</b>：
 * <ol>
 *   <li><b>移除物品形态</b>——不再调 {@code registerItemBlock}，因此不进创造栏、不可放置、
 *       物品栏里也不会出现那个紫黑图标（此前因缺贴图一直显示 MISSING_ICON）。</li>
 *   <li><b>补 {@code setTextureName}</b>——原类<b>从未调用</b>它，导致方块被注册时
 *       {@code Block} 找不到贴图名，日志刷
 *       {@code Missing resource: textures/blocks/MISSING_ICON_TILE_xxxx_blockSpecial.png}。
 *       虽然本方块不渲染（{@code getRenderType() = -1}）、理论上永远用不到图标，
 *       但注册阶段仍会解析一次，补上可消除日志噪音。</li>
 * </ol>
 *
 * <h3>为什么还留着这个类</h3>
 * 彻底删掉会牵连 {@code BlueprintRegistry} 的字符映射（需改成用 {@code null} 或
 * 空气 id 表示气体），改动面反而更大且易错。<b>保留一个不可见、不可获取的 id 作为
 * 蓝图占位标记</b>是改动面最小、语义最清晰的做法。
 *
 * <p>渲染与碰撞（保持原样）：{@code getRenderType() = -1} 完全不绘制；
 * {@link #getCollisionBounds} 返回 {@code null}，即使被放置也没有任何碰撞箱
 * ——不会出现"看不见却踩得到"的实心地板。</p>
 */
public class BlockSpecial extends Block {

    public BlockSpecial(int id) {
        super(id, Material.air, new BlockConstants());
        this.setHardness(0.0F);
        this.disableStats();
        this.setUnlocalizedName("blockSpecial");
        // 原类从未调用 setTextureName ⇒ 注册阶段解析不到贴图名，日志刷 MISSING_ICON。
        // 本方块不渲染（getRenderType() = -1），图标实际用不到，但补上可消除日志噪音。
        this.setTextureName("sim:block_special");
        // 刻意不设 setCreativeTab：没有物品形态，创意栏入口本就不存在。
    }

    /**
     * 气体完全不渲染（与原版 {@code BlockAir} 一致）。
     */
    @Override
    public int getRenderType() {
        return -1;
    }

    /**
     * 碰撞边界为 {@code null}，彻底消除隐形实心地板：玩家可直接穿过，也不会"踩在空气上"。
     *
     * <p>MITE 的碰撞与拾取不走 {@code isCollidable()}，而是走
     * {@code getCollisionBounds} / 自定义光线投射，故必须覆写本方法。</p>
     */
    @Override
    public Object getCollisionBounds(World world, int x, int y, int z, Entity entity) {
        return null;
    }

    /**
     * ⚠⚠ 2026-10-06 服务端崩溃修复（必读，删掉会立刻崩服务端）。
     *
     * <p><b>症状</b>：专用服务端一启动就崩，栈为
     * <pre>
     *   java.lang.NullPointerException: Cannot invoke "net.minecraft.Item.isBlock()"
     *     because the return value of "net.minecraft.ItemStack.getItem()" is null
     *   at net.minecraft.ItemStack.isBlock(ItemStack.java:2245)
     *   at net.minecraft.Block.validate(Block.java:904)
     *   at net.minecraft.Block.&lt;clinit&gt;(Block.java:4502)   ← 方块静态初始化阶段
     * </pre>
     *
     * <p><b>根因</b>：MITE 在<b>每个方块注册时</b>都会跑 {@code Block.validate()}，其中一段是
     * <pre>
     *   if (this.createStackedBlock(num_subtypes).isBlock()) { ... }
     * </pre>
     * 而 {@code createStackedBlock_(meta)} 的实现是
     * <pre>
     *   return this.canBeCarried() ? new ItemStack(this, 1, getItemSubtype(meta)) : null;
     * </pre>
     * 本类<b>刻意不注册物品形态</b>（见类注释），于是 {@code Item.itemsList[blockID-256]} 是 {@code null}，
     * {@code ItemStack.getItem()} 返回 null → {@code isBlock()} NPE。
     * <b>注意这不是"客户端代码拖累服务端"</b>：崩溃点在 common 的方块注册链路，
     * 客户端之所以没炸，只是因为客户端的方块静态初始化早于物品表填充（时序侥幸）。</p>
     *
     * <p><b>修法</b>：覆写 {@code canBeCarried()} 返回 {@code false}。
     * 运行时 jar 字节码实证 {@code Block.validate()} 对应片段是：
     * <pre>
     *   715: createStackedBlock(num_subtypes) → astore_2
     *   721: aload_2
     *   722: ifnonnull 764        ← stack != null 才调 isBlock()
     *   725: canBeCarried()
     *   729: ifeq 810             ← stack==null 且 不可携带 → 跳过整段校验
     *   764: aload_2
     *   765: ItemStack.isBlock()  ← 这里会 NPE
     * </pre>
     * 也就是说 MITE <b>有</b> null 短路保护：{@code createStackedBlock} 返回 null 且
     * {@code canBeCarried()} 为 false 时直接跳过。{@code ItemStack.isBlock()} 自身
     * （字节码：{@code getItem().isBlock()}）<b>不判空</b>，所以唯一安全的组合就是本覆写。
     * 另一条路是给它注册物品形态，但那会让这个隐形占位方块出现在创造栏里，与设计意图冲突。</p>
     */
    @Override
    public boolean canBeCarried() {
        return false;
    }
}
