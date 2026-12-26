package com.trhsy.sim.npc;

import com.trhsy.sim.SimData;
import com.trhsy.sim.building.SimBuilding;
import com.trhsy.sim.data.SimEconomy;
import com.trhsy.sim.data.SimWorldData;
import com.trhsy.sim.entity.EntityNpc;
import com.trhsy.sim.util.PricesForBlocks;
import net.minecraft.Block;
import net.minecraft.EntityItem;
import net.minecraft.EntityPlayer;
import net.minecraft.IInventory;
import net.minecraft.ItemStack;
import net.minecraft.TileEntity;
import net.minecraft.TileEntityFurnace;
import net.minecraft.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 建筑商（原版 Vocation11 / {@code JobBuildersMerchant}）的建材买卖服务端逻辑。
 *
 * <h3>原版依据</h3>
 * <ul>
 *   <li>右键分派：{@code EntityNpc.java:291-296} —— Vocation11=建筑商 且在岗
 *       （{@code isAtLocation(workPlace, 5)}）→ {@code PacketOpenMerchantGui} → {@code GuiMerchant}；</li>
 *   <li>商品：{@code GuiMerchant.java:85-128} 九种建材（橡木木板/橡木/圆石/石头/玻璃/羊毛/板砖/石砖/栏栅），
 *       以 64 个一包计价出售；</li>
 *   <li>买入：{@code Job.buyStuff:618-698} —— 找作业点附近 5 格的容器，没有则提示 Merchant12；
 *       每包 {@code new ItemStack(block, 64)} 放入容器并扣 {@code getPrice(block, true)}；
 *       每档买完 {@code adjustPrice(block, true)}；</li>
 *   <li>卖出：{@code Job.sellStuff:558-616} —— 取作业点附近 5 格第一个容器，
 *       只收 {@code stackSize == 64} 的整组建材，按 {@code getPrice(block, false)} 计价并清槽；
 *       没有容器提示 Merchant13，没有有效物品提示 Merchant14，有则 Merchant15+总额。</li>
 * </ul>
 *
 * <h3>与主树的架构差异（通道，不是行为）</h3>
 * <p>原版 {@code buyStuff/sellStuff} 在服务端直接改静态 {@code ModSimLoader.money} 并把物品塞进箱子。
 * 主树把余额收敛在 {@link SimEconomy}，并由 {@code C2SMerchantBuy}/{@code C2SMerchantSell}
 * 在服务端权威校验（距离、建筑工种、建筑商在岗、余额）后结算；创造模式冻结经济时不交易。
 * 容器放不下的部分掉落在建筑控制点上方（原版直接丢失），避免玩家花了钱拿不到货。</p>
 */
public final class SimMerchant {

    /** 原版一包数量（原版 {@code new ItemStack(block, 64)}）。 */
    public static final int PACK_SIZE = 64;
    /**
     * MITE 原始堆叠上限（对照反编译源码：Block 默认 4；BlockWood/BlockFence 8；BlockLog 继承默认 4）。
     * 下标与 {@link #blockForIndex(int)} 对齐：木板 8、原木 4、圆石 4、石头 4、玻璃 4、羊毛 4、板砖 4、石砖 4、栏栅 8。
     */
    private static final int[] MITE_STACK_LIMITS = {8, 4, 4, 4, 4, 4, 4, 4, 8};
    /** 原版 lang Merchant16..24，下标与 {@link #blockForIndex(int)} 一致。 */
    public static final String[] BLOCK_NAMES = {
            "橡木木板", "橡木", "圆石", "石头", "玻璃", "羊毛", "板砖", "石砖", "栏栅"
    };
    /** 单档单次购买包数上限（防恶意数量；原版靠余额不足自然挡住，正常游玩远达不到）。 */
    public static final int MAX_PACKS = 64;
    /** 作业点半径：原版 {@code inventoriesFindClosest(workPlace, 5)}（d=1..4 层）。 */
    public static final int CHEST_RADIUS = 5;

    /** 原版 zh_cn.lang 文案，逐字对齐。 */
    public static final String MSG_CARD_DECLINED = "商户：“对不起,您的卡被拒绝了,您可以试着少买一些。”"; // Merchant11
    public static final String MSG_BUY_NO_CHEST = "商人：请在下面放一个箱子,我会把你的东西放进去。"; // Merchant12
    public static final String MSG_SELL_NO_CHEST = "商人：请在这里放一个箱子,然后在里面放64个物品。"; // Merchant13

    /**
     * 非 64 一包时（配置 false 或未装原版堆叠模组）的"没有箱子"提示：
     * 原版 Merchant13 写死"64个"，此时改为逐种列出 MITE 堆叠上限，避免误导玩家。
     */
    private static String sellNoChestMessageByLimits() {
        StringBuilder sb = new StringBuilder("商人：请在这里放一个箱子,然后在里面放一组建材（");
        for (int i = 0; i < 9; i++) {
            if (i > 0) {
                sb.append("、");
            }
            sb.append(BLOCK_NAMES[i]).append(packSizeOf(i)).append("个");
        }
        return sb.append("）。").toString();
    }
    public static final String MSG_SELL_NO_GOODS = "商人：箱子里没有我想从你那里买的有效物品？！"; // Merchant14
    public static final String MSG_SELL_TOTAL_PREFIX = "售出所有有效的物品,总共"; // Merchant15

    private SimMerchant() {
    }

    /**
     * 九种建材对应的 1.6.4 方块（下标与 GUI 行号、原版 {@code Blocks.field_*} 顺序一致）。
     * 原版 lang Merchant16..24：橡木木板、橡木、圆石、石头、玻璃、羊毛、板砖、石砖、栏栅。
     */
    public static Block blockForIndex(int i) {
        switch (i) {
            case 0: return Block.planks;
            case 1: return Block.wood;
            case 2: return Block.cobblestone;
            case 3: return Block.stone;
            case 4: return Block.glass;
            case 5: return Block.cloth;
            case 6: return Block.brick;
            case 7: return Block.stoneBrick;
            case 8: return Block.fence;
            default: return null;
        }
    }

    /**
     * 某档建材一包的个数（收/卖共用的唯一口径）。
     *
     * <ul>
     *   <li>配置 {@code allowVanillaStacking=true} 且装载「作弊-原版堆叠」模组 → 64（对齐原版）；</li>
     *   <li>否则 → MITE 修改后的真实堆叠上限（木板/栏栅 8，其余 4）。</li>
     * </ul>
     */
    public static int packSizeOf(int index) {
        if (index < 0 || index >= 9) {
            return PACK_SIZE;
        }
        if (com.trhsy.sim.config.SimMerchantConfig.allowVanillaStacking()
                && com.trhsy.sim.config.SimMerchantConfig.isVanillaStackModLoaded()) {
            return PACK_SIZE;
        }
        return MITE_STACK_LIMITS[index];
    }

    /** 某种建材一包的个数；非九种建材返回 0。 */
    public static int packSize(Block block) {
        for (int i = 0; i < 9; i++) {
            if (blockForIndex(i) == block) {
                return packSizeOf(i);
            }
        }
        return 0;
    }

    /** 九档每包个数快照（随打开包下发给客户端显示）。 */
    public static int[] packSizes() {
        int[] out = new int[9];
        for (int i = 0; i < 9; i++) {
            out[i] = packSizeOf(i);
        }
        return out;
    }

    private static boolean allVanillaPacks() {
        for (int i = 0; i < 9; i++) {
            if (packSizeOf(i) != PACK_SIZE) {
                return false;
            }
        }
        return true;
    }

    /** 当前 9 档买入价（一包价），由服务端计算后随打开包下发给客户端显示。 */
    public static float[] buyPrices() {
        float[] out = new float[9];
        for (int i = 0; i < 9; i++) {
            out[i] = PricesForBlocks.getPrice(blockForIndex(i), true, packSizeOf(i));
        }
        return out;
    }

    /** 建筑商是否在岗：该建筑名下有工人实体位于控制点 5 格内（原版 {@code isAtLocation(workPlace, 5)}）。 */
    public static boolean isMerchantOnDuty(SimBuilding b) {
        if (b == null || b.workers == null || b.workers.isEmpty()) {
            return false;
        }
        Map<UUID, NpcData> npcs = SimWorldData.npcs();
        double bx = b.controlX + 0.5D;
        double bz = b.controlZ + 0.5D;
        for (UUID id : b.workers) {
            NpcData n = npcs.get(id);
            if (n == null) {
                continue;
            }
            EntityNpc e = n.getEntity();
            if (e == null || e.isDead) {
                continue;
            }
            if (Math.abs(e.posX - bx) < 5.0D && Math.abs(e.posZ - bz) < 5.0D) {
                return true;
            }
        }
        return false;
    }

    /**
     * 忠实原版 {@code Job.inventoriesFindClosest(workPlace, 5)}（{@code Job.java:182-214}）：
     * 先看作业点本身所在的方块实体（是容器且非熔炉就收，不限槽数），
     * 再按 d=1..4 层由近到远扫 ①槽位 > 9 的容器 ②排除熔炉 ③同容器不重复加入。
     */
    public static List<IInventory> findJobChests(World w, int cx, int cy, int cz, int searchDistance) {
        List<IInventory> out = new ArrayList<>();
        if (w == null || w.isRemote) {
            return out;
        }
        TileEntity te = w.getBlockTileEntity(cx, cy, cz);
        if (te instanceof IInventory && !(te instanceof TileEntityFurnace)) {
            out.add((IInventory) te);
        }
        for (int d = 1; d < searchDistance; d++) {
            for (int yo = -d; yo <= d; yo++) {
                for (int xo = -d; xo <= d; xo++) {
                    for (int zo = -d; zo <= d; zo++) {
                        TileEntity t = w.getBlockTileEntity(cx + xo, cy + yo, cz + zo);
                        if (t instanceof IInventory && !(t instanceof TileEntityFurnace)
                                && ((IInventory) t).getSizeInventory() > 9
                                && !alreadyGotChest(out, (IInventory) t)) {
                            out.add((IInventory) t);
                        }
                    }
                }
            }
        }
        return out;
    }

    private static boolean alreadyGotChest(List<IInventory> chests, IInventory chest) {
        for (IInventory ch : chests) {
            if (ch == chest) {
                return true;
            }
        }
        return false;
    }

    /**
     * 建筑商买入（原版 {@code Job.buyStuff}）。
     *
     * @param quantities 长度 9，每档要买的包数（每包个数由 {@link #packSizeOf(int)} 决定）
     */
    public static void buy(EntityPlayer player, SimBuilding b, int[] quantities) {
        World w = player.worldObj;
        if (w == null || w.isRemote || b == null || quantities == null) {
            return;
        }
        if (SimData.gameMode == SimData.MODE_CREATIVE) {
            player.addChatMessage("§c[模拟城市] §f创造模式下城市经济已冻结。");
            return;
        }
        // 清洗数量（容错负值/越界/恶意超大值）
        int[] q = new int[9];
        boolean any = false;
        for (int i = 0; i < 9; i++) {
            int v = quantities[i];
            if (v < 0) {
                v = 0;
            }
            if (v > MAX_PACKS) {
                v = MAX_PACKS;
            }
            q[i] = v;
            if (v > 0) {
                any = true;
            }
        }
        if (!any) {
            return;
        }
        // 原版：先找作业点附近容器，找不到 → Merchant12 并返回（不扣钱）
        List<IInventory> chests = findJobChests(w, b.controlX, b.controlY, b.controlZ, CHEST_RADIUS);
        if (chests.isEmpty()) {
            player.addChatMessage(MSG_BUY_NO_CHEST);
            return;
        }
        // 总价按当前买入价（每档调价在买完该档之后，与原版一致）
        float total = 0.0F;
        for (int i = 0; i < 9; i++) {
            if (q[i] > 0) {
                total += q[i] * PricesForBlocks.getPrice(blockForIndex(i), true, packSizeOf(i));
            }
        }
        if (Float.isNaN(total) || Float.isInfinite(total) || total <= 0.0F) {
            return;
        }
        if (!SimEconomy.has(total)) {
            player.addChatMessage(MSG_CARD_DECLINED);
            return;
        }
        SimEconomy.expense(total, "建筑商购买建筑材料");
        for (int i = 0; i < 9; i++) {
            if (q[i] <= 0) {
                continue;
            }
            Block block = blockForIndex(i);
            if (block == null) {
                continue;
            }
            int pack = packSizeOf(i);
            for (int c = 0; c < q[i]; c++) {
                placeInJobChests(w, chests, new ItemStack(block, pack), b);
            }
            PricesForBlocks.adjustPrice(block, true, pack);
        }
        player.addChatMessage("§a[模拟城市] §f购买建筑材料成功，花费 §e" + SimData.formatMoney(total));
    }

    /**
     * 把一包物品逐件放进容器列表（原版 {@code Job.placeInJobChest(ItemStack)}）：
     * 逐件找第一个可堆叠或空的槽位；一个箱子放不下时尝试下一个；全部放不下的部分
     * 掉落在建筑控制点上方（原版直接丢失，主树改为掉落以免花了钱拿不到货）。
     */
    private static void placeInJobChests(World w, List<IInventory> chests, ItemStack item, SimBuilding b) {
        if (item == null || item.stackSize <= 0) {
            return;
        }
        int remaining = item.stackSize;
        for (IInventory chest : chests) {
            if (remaining <= 0) {
                break;
            }
            remaining = placeInto(chest, item, remaining);
        }
        if (remaining > 0) {
            ItemStack drop = new ItemStack(item.getItem(), remaining, item.getItemDamage());
            w.spawnEntityInWorld(new EntityItem(w, b.controlX + 0.5D, b.controlY + 1.2D, b.controlZ + 0.5D, drop));
        }
    }

    /** 原版 {@code placeInJobChest(IInventory, ItemStack)} 的逐件放置，返回剩余放不下的件数。 */
    private static int placeInto(IInventory chest, ItemStack item, int count) {
        int left = count;
        int size = chest.getSizeInventory();
        for (int n = 0; n < count; n++) {
            boolean placed = false;
            for (int slot = 0; slot < size; slot++) {
                ItemStack is = chest.getStackInSlot(slot);
                if (is == null) {
                    ItemStack one = new ItemStack(item.getItem(), 1, item.getItemDamage());
                    chest.setInventorySlotContents(slot, one);
                    if (chest.getStackInSlot(slot) != null) {
                        placed = true;
                        break;
                    }
                } else if (is.getItem() == item.getItem()
                        && (!is.getHasSubtypes() || is.getItemDamage() == item.getItemDamage())
                        // 每包独立成组：不超过包的个数（原版 64 / MITE 上限），即使槽位上限更大也不混堆
                        && is.stackSize < Math.min(is.getMaxStackSize(), item.stackSize)) {
                    is.stackSize++;
                    chest.setInventorySlotContents(slot, is);
                    placed = true;
                    break;
                }
            }
            if (!placed) {
                // 这个箱子满了：剩下的交给下一个箱子
                break;
            }
            left--;
        }
        if (left < count) {
            chest.onInventoryChanged();
        }
        return left;
    }

    /**
     * 建筑商回收（原版 {@code Job.sellStuff}）：只收作业点附近 5 格<b>第一个</b>容器里
     * 整组（一组个数由 {@link #packSizeOf(int)} 决定：原版堆叠 64 或 MITE 堆叠上限）的九种建材之一，
     * 按回收价（基准价×每包个数）结算并清空对应槽位。
     */
    public static void sell(EntityPlayer player, SimBuilding b) {
        World w = player.worldObj;
        if (w == null || w.isRemote || b == null) {
            return;
        }
        if (SimData.gameMode == SimData.MODE_CREATIVE) {
            player.addChatMessage("§c[模拟城市] §f创造模式下城市经济已冻结。");
            return;
        }
        List<IInventory> chests = findJobChests(w, b.controlX, b.controlY, b.controlZ, CHEST_RADIUS);
        if (chests.isEmpty()) {
            player.addChatMessage(allVanillaPacks() ? MSG_SELL_NO_CHEST : sellNoChestMessageByLimits());
            return;
        }
        IInventory inv = chests.get(0);
        float total = 0.0F;
        for (int g = 0; g < inv.getSizeInventory(); g++) {
            ItemStack is = inv.getStackInSlot(g);
            if (is == null) {
                continue;
            }
            Block block = blockOfStack(is);
            int pack = packSize(block);
            if (pack > 0 && is.stackSize == pack) {
                float price = PricesForBlocks.getPrice(block, false, pack);
                if (price > 0.0F) {
                    total += price;
                    inv.setInventorySlotContents(g, null);
                    // 原版此处 adjustPrice(block=null, false) 因变量未赋值实际不生效（忠实不复刻其副作用）
                }
            }
        }
        if (total <= 0.0F) {
            player.addChatMessage(MSG_SELL_NO_GOODS);
            return;
        }
        inv.onInventoryChanged();
        SimEconomy.income(total, "建筑商出售建筑材料");
        player.addChatMessage(MSG_SELL_TOTAL_PREFIX + SimData.formatMoney(total));
    }

    /** 物品堆 → 方块（原版 {@code Block.getBlockFromItem}），非方块返回 null。 */
    private static Block blockOfStack(ItemStack is) {
        int id = is.itemID;
        if (id < 0 || id >= Block.blocksList.length) {
            return null;
        }
        return Block.blocksList[id];
    }
}
