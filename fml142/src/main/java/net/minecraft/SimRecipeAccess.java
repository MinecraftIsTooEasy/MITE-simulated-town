package net.minecraft;

/**
 * 配方注册桥（FML 1.4.2 移植专用，2026-10-31）。
 *
 * <h3>为什么需要这个类</h3>
 * MITE 的 {@code CraftingManager.addRecipe(ItemStack, boolean, Object...)} /
 * {@code addShapelessRecipe(ItemStack, boolean, Object...)} 重载是
 * <b>package-private</b>（javap 实证：无修饰符），而 public 版
 * {@code addRecipe(ItemStack, Object...)} 同样是 package-private——
 * 模组包（{@code com.trhsy.sim.*}）一律无法直接调用。
 *
 * <p>本类声明在 {@code net.minecraft} 包内，借同包可见性转发调用，
 * 固定传 {@code include=true}（原 public 语义转发也是 iconst_1，
 * 与主项目 {@code INCLUDE=true} 一致，无行为差异）。
 *
 * <p>不抛异常的普通包装：注册期失败直接抛出（fail-fast），由调用方日志兜底。
 *
 * <h3>配方数组容量（2026-11-07 无 ITF 端 AIOOBE: 65 修复）</h3>
 * R196 {@code Item.java:800} 是 {@code public IRecipe[] recipes = new IRecipe[65];}，
 * 而 {@code RecipeHelper.java:20} 直接写
 * {@code output_item.recipes[output_item.num_recipes++] = recipe;}——没有边界检查。
 * 这是<b>每个 Item 实例各一份</b>的数组，装 ITF 时 ITF 的
 * {@code item.recipes.*} 一族 mixin 改写了配方集合而不触发溢出；<b>无 ITF 端</b>
 * 原版配方先把某个产物（奶酪等）填到 65 条，本模组再加一条即
 * {@code ArrayIndexOutOfBoundsException: 65}，导致 {@code SimRecipes.register()}
 * 在 {@code registerBlocks()} 中途抛异常，后续食物 / 熔炼配方全部没注册
 * （实测配方扫描数：无 ITF 941 条 vs 有 ITF 1848 条）。
 *
 * <p>注意这与方块 ID、与「扩容到 4096」<b>毫无关系</b>：不是按 blockID 索引的静态表，
 * 不能靠 {@code SimIdTablePatch} 解决。正解是在构造 {@code ShapedRecipes} /
 * {@code ShapelessRecipes}（构造期即调 RecipeHelper）<b>之前</b>，把产物 Item 的
 * {@code recipes} 数组按需翻倍，{@code System.arraycopy} 保留已有配方。
 * 全程反射 + {@code java.lang.reflect.Array}，不依赖混淆的 {@code IRecipe} 类型。
 */
public final class SimRecipeAccess {

    private SimRecipeAccess() {
    }

    private static java.lang.reflect.Field recipesField;
    private static java.lang.reflect.Field numRecipesField;
    private static boolean capacityFieldsResolved;

    /**
     * 保证产物 Item 的 {@code recipes} 至少还能再放一条配方。
     * 反射失败时静默返回，让上层原有的异常与日志照常暴露问题，不掩盖故障。
     */
    private static void ensureRecipeCapacity(ItemStack output) {
        if (output == null) {
            return;
        }
        Item item = output.getItem();
        if (item == null) {
            return;
        }
        try {
            if (!capacityFieldsResolved) {
                recipesField = Item.class.getField("recipes");
                numRecipesField = Item.class.getField("num_recipes");
                capacityFieldsResolved = true;
            }
            Object current = recipesField.get(item);
            if (current == null) {
                return;
            }
            int length = java.lang.reflect.Array.getLength(current);
            int used = numRecipesField.getInt(item);
            if (used < length) {
                return;
            }
            int newLength = Math.max(length * 2, 128);
            Object grown = java.lang.reflect.Array.newInstance(
                    current.getClass().getComponentType(), newLength);
            System.arraycopy(current, 0, grown, 0, length);
            recipesField.set(item, grown);
        } catch (Throwable ignored) {
            // 保持原行为：若真的溢出，RecipeHelper 会抛 AIOOBE，由 SimEvent 的日志兜底
        }
    }

    /** 有序合成（原 {@code addRecipe(ItemStack, true, Object...)}）。 */
    public static ShapedRecipes addShaped(ItemStack output, Object... args) {
        ensureRecipeCapacity(output);
        return CraftingManager.getInstance().addRecipe(output, true, args);
    }

    /** 无序合成（原 {@code addShapelessRecipe(ItemStack, true, Object...)}）。 */
    public static ShapelessRecipes addShapeless(ItemStack output, Object... args) {
        ensureRecipeCapacity(output);
        return CraftingManager.getInstance().addShapelessRecipe(output, true, args);
    }
}
