package com.trhsy.sim.npc;

import com.trhsy.sim.bank.SimBank;
import com.trhsy.sim.item.SimItems;
import net.minecraft.Block;
import net.minecraft.Item;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 插花师（Vocation32）与杂货商（Vocation9）的商品池与回收价（服务端权威）。
 *
 * <h3>原版出处（反编译源码实证）</h3>
 * <ul>
 *   <li>{@code util/items/CommodityFlower.java:69-96}：商品池 15 种（蒲公英、虞美人 0..8、
 *       双高植物 0/1/4/5、花盆）；每次随机上架 {@code rand.nextInt(10)+2}（2~11）件，
 *       数量 {@code rand.nextInt(10)+1}，单价 {@code 10 + rand.nextInt(10) + rand.nextFloat()*10}。</li>
 *   <li>{@code util/items/Commodity.java:69-92}：商品池 7 种（末影珍珠、烈焰棒、骨头、
 *       火药、史莱姆球、线、蜘蛛眼）；每次随机上架 {@code rand.nextInt(5)+2}（2~6）件，
 *       数量 {@code rand.nextInt(10)+1}，单价 {@code 300 + rand.nextInt(300) + rand.nextFloat()*100}。</li>
 *   <li>{@code gui/npc/GuiFlower.java:98-502} / {@code gui/npc/GuiMerchants.java:73-262}：
 *       DEPOSIT 页把背包里的花/杂物按 8 档 {@code PricesForBlocks.bankPrice*} 回收，
 *       顺序依次是钻石、绿宝石、红石、萤石、金、铁、锡、锡……</li>
 * </ul>
 *
 * <h3>平台适配</h3>
 * <p>MITE 1.6.4 的 {@code Block.plantRed} 只有 6 种（0..5），且没有 1.12.2 的双高植物；
 * 花店商品池按 MITE 实有花种取蒲公英 + 红花 0..5 + 花盆，回收价沿用原版前 8 档顺序。
 * 杂货商 7 种在 MITE 全部存在，一一对应。</p>
 */
public final class SimCommodityStall {

    /** 插花师（花店）。 */
    public static final int FLOWER = 0;
    /** 杂货商（杂货铺）。 */
    public static final int MERCHANT = 1;

    private static final Map<Integer, List<SimBank.Commodity>> CURRENT = new HashMap<Integer, List<SimBank.Commodity>>();
    private static final Random RANDOM = new Random();

    /** 回收价档位（与 {@code PricesForBlocks.bankPrice*} 的 8 档一一对应）。 */
    private static final Item[] PRICE_TIERS = {
            Item.diamond, Item.emerald, Item.redstone, Item.glowstone,
            Item.ingotGold, Item.ingotIron, SimItems.TIN_INGOT, Item.ingotCopper
    };

    private static final int[][] FLOWER_ITEMS = {
            {Block.plantYellow.blockID, 0},
            {Block.plantRed.blockID, 0}, {Block.plantRed.blockID, 1},
            {Block.plantRed.blockID, 2}, {Block.plantRed.blockID, 3},
            {Block.plantRed.blockID, 4}, {Block.plantRed.blockID, 5},
            {Item.flowerPot.itemID, 0}
    };

    private static final int[][] MERCHANT_ITEMS = {
            {Item.enderPearl.itemID, 0}, {Item.blazeRod.itemID, 0},
            {Item.bone.itemID, 0}, {Item.gunpowder.itemID, 0},
            {Item.slimeBall.itemID, 0}, {Item.silk.itemID, 0},
            {Item.spiderEye.itemID, 0}
    };

    private SimCommodityStall() {
    }

    /** 切档 / 重启清空上架快照。 */
    public static void reset() {
        CURRENT.clear();
    }

    private static int[][] available(int type) {
        return type == FLOWER ? FLOWER_ITEMS : MERCHANT_ITEMS;
    }

    /** 原版 DEPOSIT 页可接受的花/杂物回收价（按档位顺序映射银行 8 档回收价）。 */
    public static float sellPrice(int type, Item item) {
        if (item == null) {
            return 0.0F;
        }
        int[][] pool = available(type);
        for (int i = 0; i < pool.length; i++) {
            if (Item.itemsList[pool[i][0]] == item) {
                return SimBank.depositPrice(PRICE_TIERS[Math.min(i, PRICE_TIERS.length - 1)]);
            }
        }
        return 0.0F;
    }

    public static boolean isSellable(int type, Item item) {
        return sellPrice(type, item) > 0.0F;
    }

    /** 按原版刷新规则重掷上架列表（仅在列表为空时调用，买卖后保留快照）。 */
    public static List<SimBank.Commodity> refresh(int type) {
        int[][] pool = available(type);
        int count = type == FLOWER ? RANDOM.nextInt(10) + 2 : RANDOM.nextInt(5) + 2;
        List<SimBank.Commodity> goods = new ArrayList<SimBank.Commodity>();
        for (int i = 0; i < count; i++) {
            int[] pick = pool[RANDOM.nextInt(pool.length)];
            int qty = RANDOM.nextInt(10) + 1;
            float price = type == FLOWER
                    ? 10.0F + RANDOM.nextInt(10) + RANDOM.nextFloat() * 10.0F
                    : 300.0F + RANDOM.nextInt(300) + RANDOM.nextFloat() * 100.0F;
            boolean exists = false;
            for (SimBank.Commodity c : goods) {
                if (c.itemId == pick[0] && c.damage == pick[1]) {
                    exists = true;
                    break;
                }
            }
            if (!exists) {
                goods.add(new SimBank.Commodity(pick[0], pick[1], qty, price));
            }
        }
        CURRENT.put(type, goods);
        return goods;
    }

    public static List<SimBank.Commodity> current(int type) {
        List<SimBank.Commodity> goods = CURRENT.get(type);
        return goods == null || goods.isEmpty() ? refresh(type) : goods;
    }

    public static SimBank.Commodity find(int type, int itemId, int damage) {
        for (SimBank.Commodity c : current(type)) {
            if (c.itemId == itemId && c.damage == damage) {
                return c;
            }
        }
        return null;
    }

    /** 售出一件后减库存；售罄则从快照移除（原版 GuiFlower/GuiMerchants 的移除逻辑）。 */
    public static void consume(int type, int itemId, int damage) {
        List<SimBank.Commodity> goods = current(type);
        for (int i = 0; i < goods.size(); i++) {
            SimBank.Commodity c = goods.get(i);
            if (c.itemId == itemId && c.damage == damage) {
                if (c.quantity <= 1) {
                    goods.remove(i);
                } else {
                    goods.set(i, new SimBank.Commodity(c.itemId, c.damage, c.quantity - 1, c.priceEach));
                }
                return;
            }
        }
    }
}
