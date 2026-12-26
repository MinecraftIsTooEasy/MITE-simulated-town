package com.trhsy.sim.bank;

import com.trhsy.sim.item.SimItems;
import net.minecraft.Item;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 银行回收价与 ATM 商品池（对照 1.12.2 反编译源码忠实移植）。
 *
 * <h3>来源</h3>
 * <ul>
 *   <li>价格：{@code util/PricesForBlocks.java:22-29} 的 8 个 {@code bankPrice*}，逐字照抄。</li>
 *   <li>商品池：{@code util/items/CommodityAtm.java:setupAvailableItems()} 的 9 种物品。</li>
 *   <li>随机上架：{@code CommodityAtm.refreshAvailableCommoditities()}——
 *       每次 2~8 件 ({@code rand.nextInt(7)+2})，单价 300~{@code <700} 资金
 *       ({@code 300F + rand.nextInt(300) + rand.nextFloat()*100F})，数量 1~10。</li>
 * </ul>
 *
 * <p>原版把商品列表与钱都放在客户端（单机 mod 写法），主树是服务端权威架构：
 * 商品池与当前上架由服务端持有，随 ATM 打开请求下发快照；买入/卖出的扣款与物品转移
 * 全部在服务端执行（见 {@code C2SBankAtm}）。</p>
 */
public final class SimBank {

    /** 一行 ATM 商品，序列化时用 "itemId|damage|qty|price" 四段字符串。 */
    public static final class Commodity {
        public final int itemId;
        public final int damage;
        public final int quantity;
        public final float priceEach;

        public Commodity(int itemId, int damage, int quantity, float priceEach) {
            this.itemId = itemId;
            this.damage = damage;
            this.quantity = quantity;
            this.priceEach = priceEach;
        }

        public String serialize() {
            return itemId + "|" + damage + "|" + quantity + "|" + priceEach;
        }

        public static Commodity parse(String s) {
            if (s == null) {
                return null;
            }
            String[] p = s.split("\\|");
            if (p.length < 4) {
                return null;
            }
            try {
                return new Commodity(Integer.parseInt(p[0]), Integer.parseInt(p[1]),
                        Integer.parseInt(p[2]), Float.parseFloat(p[3]));
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }

    /** 原版 8 档银行回收价（PricesForBlocks:22-29）。 */
    public static float depositPrice(Item item) {
        if (item == Item.diamond) {
            return 10.23F;
        }
        if (item == Item.emerald) {
            return 9.34F;
        }
        if (item == Item.redstone) {
            return 3.75F;
        }
        if (item == Item.glowstone) {
            return 2.48F;
        }
        if (item == Item.ingotGold || item == SimItems.TIN_INGOT || item == Item.ingotCopper
                || item == Item.ingotIron) {
            return 5.12F;
        }
        return 0.0F;
    }

    /** 该物品是否为银行接受的回收品（原版 DEPOSIT 页的 8 档判定）。 */
    public static boolean isDepositable(Item item) {
        return depositPrice(item) > 0.0F;
    }

    private static final Random RANDOM = new Random();
    /** 当前上架商品（服务端权威，ATM 打开时按需刷新）。 */
    private static final List<Commodity> COMMODITIES = new ArrayList<>();

    /** 原版 setupAvailableItems() 的 9 种物品（1.6.4 物品名映射）。 */
    private static final int[] AVAILABLE = {
            Item.diamond.itemID, Item.redstone.itemID, Item.emerald.itemID,
            Item.enderPearl.itemID, Item.ingotIron.itemID, Item.ingotCopper.itemID,
            Item.ingotGold.itemID, SimItems.TIN_INGOT.itemID, Item.glowstone.itemID
    };

    /**
     * 原版 refreshAvailableCommoditities()：每次打开ATM若为空则刷新 2~8 件。
     * 这里改为每次打开都刷新（原版是静态列表、只在空时刷新；服务端为每玩家共享同一批，
     * 打开即刷新避免一人买空后其余玩家永远看到售罄）。
     */
    public static List<Commodity> refresh() {
        COMMODITIES.clear();
        int count = RANDOM.nextInt(7) + 2;
        for (int i = 0; i < count; i++) {
            int id = AVAILABLE[RANDOM.nextInt(AVAILABLE.length)];
            int qty = RANDOM.nextInt(10) + 1;
            float price = 300.0F + RANDOM.nextInt(300) + RANDOM.nextFloat() * 100.0F;
            COMMODITIES.add(new Commodity(id, 0, qty, price));
        }
        return COMMODITIES;
    }

    public static List<Commodity> current() {
        return COMMODITIES;
    }

    /** 按 itemId 找上架商品（服务端买入校验用）。 */
    public static Commodity find(int itemId) {
        for (Commodity c : COMMODITIES) {
            if (c.itemId == itemId) {
                return c;
            }
        }
        return null;
    }

    /** 上架商品被买走一件；数量归零则下架（原版购买后 remove）。 */
    public static void consume(int itemId) {
        for (int i = 0; i < COMMODITIES.size(); i++) {
            Commodity c = COMMODITIES.get(i);
            if (c.itemId == itemId) {
                if (c.quantity <= 1) {
                    COMMODITIES.remove(i);
                } else {
                    COMMODITIES.set(i, new Commodity(c.itemId, c.damage, c.quantity - 1, c.priceEach));
                }
                return;
            }
        }
    }

    /** 存档重置时清空（原版静态列表不随存档走，这里按主树 reset 口径统一）。 */
    public static void reset() {
        COMMODITIES.clear();
    }

    private SimBank() {
    }
}
