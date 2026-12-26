package com.trhsy.sim.tileentity;

import com.trhsy.sim.SimData;
import com.trhsy.sim.data.SimEconomy;
import com.trhsy.sim.data.SimWorldData;
import com.trhsy.sim.npc.NpcData;
import com.trhsy.sim.npc.NpcState;
import com.trhsy.sim.npc.SimNpcText;
import net.minecraft.Block;
import net.minecraft.BlockBreakInfo;
import net.minecraft.BlockCrops;
import net.minecraft.IInventory;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import net.minecraft.TileEntity;
import net.minecraft.World;

import java.util.List;
import java.util.UUID;

/**
 * 农耕箱（BlockFarmingBox）的 TileEntity。
 *
 * <p>忠实原版 {@code npcCode/task/JobTaskFarmer.java:50-100} +
 * {@code JobTaskFarmerPlant/JobTaskFarmerGrow/JobTaskFarmerHarvest}：
 * 按 {@code 1000 - 100*skillFarming} 毫秒节拍（创造模式 901ms）循环
 * <b>锄地 → 播种 → 骨粉催熟/照料 → 收割</b>，每步扣 0.01 金钱并涨 skillFarming，
 * 产物与种子都从半径 5 格的箱子取放（原版 {@code placeInJobChest} / {@code inventoriesGet}）。</p>
 *
 * <p>原版 {@code FarmType} 共 9 种（{@code npcCode/enums/FarmType.java}）：
 * 小麦 / 胡萝卜 / 马铃薯 / 南瓜 / 西瓜 / 甜菜根 / 甘蔗 / 仙人掌 / 可可豆；
 * MITE 1.6.4 有前 5 种中的 { crops/carrot/potato } 与甘蔗、仙人掌，缺甜菜根与可可豆。</p>
 */
public class TileEntityFarm extends TileEntity {

    /** 工作箱类型常量（与 {@code NpcData.workBoxType} 对应）。 */
    public static final int TYPE = 0;
    /** 原版 {@code JobTaskFarmer.addFarmingLevel:79} 的每次农活成本。 */
    private static final float ACTION_COST = 0.01F;

    /** 原版 {@code FarmType} 的 9 种作物（中文名逐字对齐 zh_cn.lang:990-998）。 */
    public enum FarmType {
        WHEAT("小麦", Block.crops.blockID, Item.seeds.itemID),
        MELON("西瓜", Block.melon.blockID, Item.melonSeeds.itemID),
        PUMPKIN("南瓜", Block.pumpkin.blockID, Item.pumpkinSeeds.itemID),
        POTATO("马铃薯", Block.potato.blockID, Item.potato.itemID),
        CARROT("胡萝卜", Block.carrot.blockID, Item.carrot.itemID),
        BEETROOTS("甜菜根", -1, -1),
        SUGAR("甘蔗", Block.reed.blockID, -1),
        CACTUS("仙人掌", Block.cactus.blockID, -1),
        COCOA("可可豆", -1, -1);

        public final String label;
        public final int cropBlockId;
        public final int seedItemId;

        FarmType(String label, int cropBlockId, int seedItemId) {
            this.label = label;
            this.cropBlockId = cropBlockId;
            this.seedItemId = seedItemId;
        }

        public static FarmType byIndex(int index) {
            FarmType[] all = values();
            return index >= 0 && index < all.length ? all[index] : WHEAT;
        }
    }

    public boolean active = false;
    public int radius = 8;
    /** 原版 {@code FarmBox.farmType}：0=小麦 … 8=可可豆。 */
    public int farmType = 0;

    private UUID workerId = null;
    /** 上次农活时刻（毫秒，对应原版 harvestCheck）。 */
    private long lastWorkMs = 0L;

    @Override
    public void updateEntity() {
        if (this.worldObj == null || this.worldObj.isRemote) {
            return;
        }
        if (!SimData.running) {
            return;
        }
        if (!this.active) {
            this.releaseWorker();
            return;
        }
        if (this.workerId == null) {
            return;
        }
        NpcData npc = SimWorldData.npcs().get(this.workerId);
        if (npc == null || npc.isDead() || !npc.isAssignedToWorkBox()
                || npc.getWorkBoxX() != this.xCoord
                || npc.getWorkBoxY() != this.yCoord || npc.getWorkBoxZ() != this.zCoord) {
            this.workerId = null;
            return;
        }
        if (npc.getState() != NpcState.WORKING_BOX
                || !WorkBoxHelper.isWorkerNear(npc, this.xCoord, this.yCoord, this.zCoord)) {
            return;
        }
        if (SimData.gameMode != 1 && SimEconomy.money() < ACTION_COST) {
            npc.setJobStatus(SimNpcText.NO_MONEY);
            return;
        }
        List<IInventory> chests = WorkBoxHelper.findClosestInventories(this.worldObj,
                this.xCoord, this.yCoord, this.zCoord, 5);
        if (chests.isEmpty()) {
            npc.setJobStatus(SimNpcText.WAITING_FOR_CHEST);
            return;
        }
        long now = System.currentTimeMillis();
        long period = SimData.gameMode == 1
                ? 901L : Math.max(100L, 1000L - (long) (100.0F * npc.getSkillForWork(TYPE)));
        if (now - this.lastWorkMs < period) {
            return;
        }
        this.lastWorkMs = now;
        this.work(npc, chests, FarmType.byIndex(this.farmType));
    }

    /** 一轮农活：锄地 → 播种 → 骨粉催熟 → 收割（按原版 JobTaskFarmer 的 hoe 循环）。 */
    private void work(NpcData npc, List<IInventory> chests, FarmType type) {
        int r = this.radius;
        int seedId = type.seedItemId;
        // ① 锄地：把范围内的泥土/草方块翻成耕地
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int x = this.xCoord + dx;
                int y = this.yCoord;
                int z = this.zCoord + dz;
                Block b = this.worldObj.getBlock(x, y, z);
                if (b == Block.dirt || b == Block.grass) {
                    this.worldObj.setBlock(x, y, z, Block.tilledField.blockID, 0, 3);
                    npc.setJobStatus(SimNpcText.TILLING);
                    chargeAndGrow(npc);
                    return;
                }
            }
        }
        // ② 播种：耕地上方为空且箱子有对应种子时种下（仅支持 MITE 的 BlockCrops 作物）
        Block cropBlock = seedId >= 0 ? Block.blocksList[type.cropBlockId] : null;
        if (cropBlock instanceof BlockCrops && seedId >= 0 && takeItem(chests, seedId, 1)) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    int x = this.xCoord + dx;
                    int y = this.yCoord;
                    int z = this.zCoord + dz;
                    if (this.worldObj.getBlock(x, y, z) == Block.tilledField
                            && this.worldObj.getBlockId(x, y + 1, z) == 0) {
                        this.worldObj.setBlock(x, y + 1, z, type.cropBlockId, 0, 3);
                        npc.setJobStatus(SimNpcText.PLANTING);
                        chargeAndGrow(npc);
                        return;
                    }
                }
            }
        }
        // ③ 照料：箱子有骨粉时给未成熟作物施肥（原版 JobTaskFarmer.dye 提示玩家放骨粉）
        ItemStack bonemeal = findBonemeal(chests);
        if (bonemeal != null) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    int x = this.xCoord + dx;
                    int y = this.yCoord + 1;
                    int z = this.zCoord + dz;
                    Block b = this.worldObj.getBlock(x, y, z);
                    if (b instanceof BlockCrops) {
                        int meta = this.worldObj.getBlockMetadata(x, y, z);
                        if (!((BlockCrops) b).isMature(meta)
                                && ((BlockCrops) b).fertilize(this.worldObj, x, y, z, bonemeal)) {
                            chests.get(0).decrStackSize(findBonemealSlot(chests), 1);
                            npc.setJobStatus(SimNpcText.HARVESTING);
                            chargeAndGrow(npc);
                            return;
                        }
                    }
                }
            }
        }
        // ④ 收割：成熟作物真实掉落并收进箱子，随后重置为幼苗
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int x = this.xCoord + dx;
                int y = this.yCoord + 1;
                int z = this.zCoord + dz;
                Block b = this.worldObj.getBlock(x, y, z);
                if (b instanceof BlockCrops) {
                    BlockCrops bc = (BlockCrops) b;
                    int meta = this.worldObj.getBlockMetadata(x, y, z);
                    if (bc.isMature(meta)) {
                        int before = this.worldObj.loadedEntityList.size();
                        bc.dropBlockAsEntityItem(new BlockBreakInfo(this.worldObj, x, y, z));
                        for (int i = before; i < this.worldObj.loadedEntityList.size(); i++) {
                            Object e = this.worldObj.loadedEntityList.get(i);
                            if (e instanceof net.minecraft.EntityItem) {
                                net.minecraft.EntityItem ei = (net.minecraft.EntityItem) e;
                                ItemStack drop = ei.getEntityItem();
                                if (drop != null) {
                                    insertIntoChests(chests, drop);
                                }
                                ei.setDead();
                            }
                        }
                        this.worldObj.setBlock(x, y, z, bc.blockID, 0, 3);
                        npc.setJobStatus(SimNpcText.HARVESTING);
                        chargeAndGrow(npc);
                        return;
                    }
                }
            }
        }
        npc.setJobStatus(SimNpcText.ARRIVED_FARM);
    }

    private void chargeAndGrow(NpcData npc) {
        if (SimData.gameMode != 1) {
            SimEconomy.expense(ACTION_COST, "农耕作业");
        }
        WorkBoxHelper.growSkill(npc, TYPE, WorkBoxHelper.SKILL_GAIN);
    }

    private static boolean takeItem(List<IInventory> chests, int itemId, int count) {
        int left = count;
        for (IInventory inv : chests) {
            for (int i = 0; i < inv.getSizeInventory() && left > 0; i++) {
                ItemStack is = inv.getStackInSlot(i);
                if (is != null && is.itemID == itemId) {
                    int take = Math.min(left, is.stackSize);
                    inv.decrStackSize(i, take);
                    left -= take;
                }
            }
        }
        return left <= 0;
    }

    private static ItemStack findBonemeal(List<IInventory> chests) {
        int slot = findBonemealSlot(chests);
        return slot < 0 ? null : chests.get(0).getStackInSlot(slot);
    }

    private static int findBonemealSlot(List<IInventory> chests) {
        if (chests.isEmpty()) {
            return -1;
        }
        IInventory inv = chests.get(0);
        for (int i = 0; i < inv.getSizeInventory(); i++) {
            ItemStack is = inv.getStackInSlot(i);
            if (is != null && ((is.itemID == Item.dyePowder.itemID && is.getItemDamage() == 3)
                    || is.itemID == Item.bone.itemID)) {
                return i;
            }
        }
        return -1;
    }

    private static void insertIntoChests(List<IInventory> chests, ItemStack stack) {
        if (stack == null) {
            return;
        }
        int left = stack.stackSize;
        for (IInventory inv : chests) {
            for (int i = 0; i < inv.getSizeInventory() && left > 0; i++) {
                ItemStack is = inv.getStackInSlot(i);
                if (is == null) {
                    inv.setInventorySlotContents(i, new ItemStack(stack.itemID, left, stack.getItemDamage()));
                    left = 0;
                } else if (is.itemID == stack.itemID && is.getItemDamage() == stack.getItemDamage()
                        && is.stackSize < is.getMaxStackSize()) {
                    int put = Math.min(left, is.getMaxStackSize() - is.stackSize);
                    is.stackSize += put;
                    left -= put;
                }
            }
            if (left <= 0) {
                break;
            }
        }
    }

    public void releaseWorker() {
        if (this.workerId != null) {
            NpcData npc = SimWorldData.npcs().get(this.workerId);
            if (npc != null) {
                npc.clearWorkBox();
            }
            this.workerId = null;
            this.markChanged();
        }
    }

    /** 玩家在界面里把某市民指派到本箱时由 {@code C2SAssignWorkBox} 调用。 */
    public void setWorker(UUID id) {
        this.workerId = id;
        this.markChanged();
    }

    /** 当前被派遣市民的 id（供界面读取）。 */
    public UUID getWorkerId() {
        return this.workerId;
    }

    private void markChanged() {
        if (this.worldObj != null) {
            this.onInventoryChanged();
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        this.active = nbt.getBoolean("active");
        this.radius = nbt.getInteger("radius");
        if (this.radius <= 0) {
            this.radius = 8;
        }
        this.farmType = nbt.getInteger("farmType");
        if (this.farmType < 0 || this.farmType >= FarmType.values().length) {
            this.farmType = 0;
        }
        String wid = nbt.getString("workerId");
        if (wid != null && !wid.isEmpty()) {
            try {
                this.workerId = UUID.fromString(wid);
            } catch (Exception ignored) {
                this.workerId = null;
            }
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setBoolean("active", this.active);
        nbt.setInteger("radius", this.radius);
        nbt.setInteger("farmType", this.farmType);
        if (this.workerId != null) {
            nbt.setString("workerId", this.workerId.toString());
        }
    }
}
