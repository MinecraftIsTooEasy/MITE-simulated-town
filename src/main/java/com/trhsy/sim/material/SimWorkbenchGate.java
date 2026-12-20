package com.trhsy.sim.material;

import com.trhsy.sim.SimMod;
import net.minecraft.Block;
import net.minecraft.BlockWorkbench;
import net.minecraft.CraftingManager;
import net.minecraft.IRecipe;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.Material;
import net.minecraft.RecipeHelper;

import java.util.List;

/**
 * 锡工作台强制过渡：让「锡」成为 铜/银/金 → 铁 之间的唯一必经档。
 *
 * <h3>为什么不能靠 Mixin 注入 {@code RecipeHelper.addRecipe}（2026-10-06 实测失败）</h3>
 * <p>早期实现是 Mixin 注入 {@code RecipeHelper.addRecipe} 的 {@code @At("TAIL")}。日志实证
 * （{@code latest.log} 第 938 行）显示 Mixin <b>确实被 mixin 进类</b>：
 * <pre>
 *   Mixing SimWorkbenchGateMixin from sim.mixins.json into net.minecraft.RecipeHelper
 * </pre>
 * 但整个日志里 <b>一行 {@code [SIM] 工作台门槛改写} 都没有</b>——注入体<b>从未执行</b>。
 * 根因（源码实证）：{@code RecipeHelper.addRecipe} 只被 {@code ShapedRecipes} /
 * {@code ShapelessRecipes} 的<b>构造器</b>调用（见 {@code ShapedRecipes.java:40}、
 * {@code ShapelessRecipes.java:32}），即调用发生在<b>对象构造期间</b>；此时
 * FishModLoader(FML) 的 Intrinsic 机制（见日志第 931 行
 * {@code Skipping Intrinsic mixin method addRecipe(...)}）接管了该调用路径，
 * 导致 Mixin 注入体被跳过。注入点再正确也无效。
 *
 * <h3>本方案（零依赖，100% 可靠）</h3>
 * <p>放弃注入，改在 <b>Initialization(postInit) 阶段</b>——此时所有配方已由
 * {@code CraftingManager} 注册完毕——直接遍历 {@link CraftingManager#getRecipeList()}
 * 拿到已注册配方，把铁/远古金属工作台的门槛由 flint 改写为锡。不依赖任何注入点，
 * 也不受其它 mod 的 mixin 干扰。
 *
 * <h3>改写规则（与原生 {@code RecipeHelper.addRecipe} 语义严格对齐）</h3>
 * <p>原生逻辑（{@code RecipeHelper.java:96-113}）：当输出是工作台方块时，取
 * {@code tool_material = BlockWorkbench.getToolMaterial(subtype)}，再从
 * {@code BlockWorkbench.tool_materials} 里挑出 durability 严格小于本档的最大者作为门槛。
 * <b>真实 durability 阶梯（{@code EnumEquipmentMaterial} 源码实证，勿再想当然）</b>：
 * <pre>
 *   flint 1.0 &lt; copper/silver/gold 4.0 &lt; iron 8.0 &lt; ancient_metal 16.0
 *          &lt; mithril 64.0 &lt; adamantium 256.0        （锡 4.5 由本模组插入）
 * </pre>
 * 于是原生门槛为：铁工作台(7)→<b>copper 4.0</b>、远古金属工作台(8)→<b>iron 8.0</b>
 * （诊断日志实证：{@code subtype=7 门槛=copper}、{@code subtype=8 门槛=iron}）。
 * 锡 durability=4.5 恰好卡在 copper(4.0) 与 iron(8.0) 之间 →
 * 铜/银/金工作台（4.0 &lt; 4.5）合成铁工作台时会被判 {@code needsBetterTools} 拦下，
 * <b>锡工作台成为铜银金 → 铁 的唯一必经过渡档</b>；锡台(4.5) 放行。
 *
 * <p><b>不与其它 mod 冲突</b>：只在门槛弱于锡（空/燧石/铜/银/金）时才改写，
 * 已是 iron 及以上（含其它 mod 自建材质）的一律保持原样，绝不降级，
 * 因此其它修改材质等级的 mod 照常生效、不会崩溃。
 *
 * <h3>⚠ 判定输出方块必须用 itemID，不能用 {@code instanceof ItemBlock}</h3>
 * <p>MITE 的方块物品注册在 {@code Item.itemsList[blockID - 256]}（见 {@code ItemBlock} 构造器
 * {@code super(block.blockID - 256, ...)}），而 {@code new ItemStack(Block.workbench, 1, 7)}
 * 存的 {@code itemID} 是 <b>{@code blockID}（58）</b>，{@code getItem()} 读的是
 * {@code itemsList[58]}——与真正的方块物品条目<b>不是同一个</b>。
 * 因此 {@code instanceof ItemBlock} 对工作台配方<b>永远为 false</b>
 * （2026-10-06 实测：日志"扫描 945 条配方，改写 0 条"）。
 * 必须与 MITE 原生 {@code RecipeHelper.java:96} 一致，用
 * {@code out.itemID == Block.workbench.blockID} 直接比较。
 */
public final class SimWorkbenchGate {

    private SimWorkbenchGate() {
    }

    /**
     * 该门槛是否"弱于锡"，即应被抬升到 {@link SimMaterials#TIN}。
     *
     * <p><b>为什么必须用引用白名单而不是比数值</b>：{@code Material.durability} 是
     * {@code protected}，跨包不可读；而 MITE 的 {@code Material} 没有公开的比较器。
     * 好在真实阶梯（{@code EnumEquipmentMaterial} 源码实证）只有 9 档，白名单完全够用：
     * <pre>
     *   flint 1.0 &lt; copper/silver/gold 4.0 &lt; iron 8.0 &lt; ancient_metal 16.0
     *        &lt; mithril 64.0 &lt; adamantium 256.0   （锡 = 4.5，由本模组插入）
     * </pre>
     *
     * <p><b>不降级其它 mod 的设定</b>：若门槛已是 iron(8.0)/ancient_metal/mithril/adamantium
     * 或任何未知材质（别的 mod 自建），一律保持原样，绝不覆盖。
     */
    private static boolean isWeakerThanTin(Material gate) {
        return gate == null
                || gate == Material.flint
                || gate == Material.copper
                || gate == Material.silver
                || gate == Material.gold;
    }

    /**
     * 在 postInit 阶段调用：遍历已注册配方，抬高铁/远古金属工作台的门槛。
     *
     * <p>必须在所有配方注册完成之后调用，否则会漏改后来注册的配方。
     */
    public static void apply() {
        List recipes;
        try {
            recipes = CraftingManager.getInstance().getRecipeList();
        } catch (Throwable t) {
            SimMod.LOGGER.warn("[Sim] 工作台门槛修正跳过：无法取得配方列表（{}）", t);
            return;
        }
        if (recipes == null || recipes.isEmpty()) {
            SimMod.LOGGER.warn("[Sim] 工作台门槛修正跳过：配方列表为空");
            return;
        }

        int scanned = 0;
        int rewritten = 0;
        // ---- 诊断计数：定位"改写 0 条"卡在哪一层（2026-10-06 排障用，可长期保留） ----
        int cntWithOutput = 0;
        int cntWorkbenchItemID = 0;
        int cntTargetMaterial = 0;
        int cntGateOpen = 0;
        for (Object o : recipes) {
            if (!(o instanceof IRecipe)) {
                continue;
            }
            IRecipe recipe = (IRecipe) o;
            scanned++;

            ItemStack out;
            try {
                out = recipe.getRecipeOutput();
            } catch (Throwable t) {
                continue;
            }
            if (out == null) {
                continue;
            }
            cntWithOutput++;
            Item item = out.getItem();
            // ⚠ 判定用 itemID 直接比较（与 MITE 原生 RecipeHelper:96 完全一致）。
            // 不可用 `instanceof ItemBlock`：MITE 里方块物品注册在 itemsList[blockID-256]，
            // 而 new ItemStack(Block,...) 存的 itemID 是 blockID，两者不是同一条目。
            if (item == null || out.itemID != Block.workbench.blockID) {
                continue;
            }
            cntWorkbenchItemID++;
            // 只处理铁(4.0) 与远古金属(4.0)，二者同属"4.0 基础金属组"。
            Material toolMaterial = BlockWorkbench.getToolMaterial(out.getItemSubtype());
            if (toolMaterial != Material.iron && toolMaterial != Material.ancient_metal) {
                continue;
            }
            cntTargetMaterial++;
            // ⚠⚠ 白名单必须按**真实 durability 阶梯**列，不能想当然（2026-10-06 第四次踩坑）。
            // MITE EnumEquipmentMaterial 实际值：
            //   flint 1.0 < copper/silver/gold 4.0 < iron 8.0 < ancient_metal 16.0
            //   < mithril 64.0 < adamantium 256.0
            // 原生门槛 = tool_materials 中 durability 严格小于本档的最大者，故：
            //   铁工作台(7) 原生门槛 = copper(4.0)；远古金属工作台(8) = iron(8.0)
            // （诊断日志实证：subtype=7 门槛=copper、subtype=8 门槛=iron）
            // 锡 durability=4.5，正好卡在 copper(4.0) 与 iron(8.0) 之间 → 天然的强制过渡档：
            //   铜/银/金(4.0) < 4.5 → 被挡；锡(4.5) 放行。
            Material current = recipe.getMaterialToCheckToolBenchHardnessAgainst();
            if (isWeakerThanTin(current)) {
                cntGateOpen++;
                recipe.setMaterialToCheckToolBenchHardnessAgainst(SimMaterials.TIN);
                rewritten++;
                SimMod.LOGGER.info("[Sim] 工作台门槛改写: 产出subtype={} tool={} 门槛={} -> {}",
                        out.getItemSubtype(), toolMaterial, current, SimMaterials.TIN);
            } else {
                SimMod.LOGGER.info("[Sim] 门槛={} 强于锡，保留不改（不降级其它 mod 的设定）", current);
            }
        }
        // 诊断汇总：一眼看出漏斗在哪一层断掉
        SimMod.LOGGER.info(
                "[Sim][诊断] 漏斗：扫描 {} → 有产出 {} → itemID 命中工作台 {} → 目标材质(铁/远古) {} → 门槛可改写 {} → 实际改写 {}",
                scanned, cntWithOutput, cntWorkbenchItemID, cntTargetMaterial, cntGateOpen, rewritten);
        SimMod.LOGGER.info("[Sim] 工作台门槛修正完成：扫描 {} 条配方，改写 {} 条（铁/远古金属工作台 -> 锡 {}）；"
                        + "Block.workbench.blockID={}, tool_materials={}",
                scanned, rewritten, SimMaterials.TIN, Block.workbench.blockID,
                java.util.Arrays.toString(BlockWorkbench.tool_materials));
    }
}
