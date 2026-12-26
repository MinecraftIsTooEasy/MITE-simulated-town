package com.trhsy.sim.tileentity;

import com.trhsy.sim.SimData;
import com.trhsy.sim.data.SimEconomy;
import com.trhsy.sim.data.SimWorldData;
import com.trhsy.sim.npc.NpcData;
import com.trhsy.sim.npc.NpcState;
import com.trhsy.sim.npc.SimNpcText;
import net.minecraft.Block;
import net.minecraft.BlockBreakInfo;
import net.minecraft.IInventory;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import net.minecraft.TileEntity;

import java.util.List;
import java.util.UUID;

/**
 * 采矿箱（BlockMiningBox）的 TileEntity。
 *
 * <p>忠实原版 {@code npcCode/job/JobMiner.java:44-110}：
 * 人工指派工人到岗后，每 {@code 1500 - 100*skillMining} 毫秒开采一格非空气/非基岩/非流体方块，
 * 掉落物直接放入半径 5 格箱子（放不下时存 {@link #stuckItem}，每拍重试），
 * 每格扣 0.02 金钱并涨 skillMining；缺钱显示「没有钱付给我！」、无箱显示「附近没有箱子」、
 * 箱满显示「不行,箱子都满了」、开采显示「开采 <方块名>」。</p>
 *
 * <p>配置：{@code active}（是否启用采矿）、{@code radius}（采矿工作半径）。</p>
 */
public class TileEntityMine extends TileEntity {

    /** 工作箱类型常量（与 {@code NpcData.workBoxType} 对应）。 */
    public static final int TYPE = 1;
    /** 原版 {@code JobMiner.onUpdate:63} 的每次开采成本。 */
    private static final float ACTION_COST = 0.02F;

    public boolean active = false;
    public int radius = 8;

    /** 当前被派遣的市民 id（null 表示暂无工人；由玩家在界面手动指派）。 */
    private UUID workerId = null;
    /** 上次开采时刻（毫秒，对应原版 mineCheck）。 */
    private long lastDigMs = 0L;
    /** 箱子放不下时暂存的掉落物（对应原版 Job.stuckItem）。 */
    private ItemStack stuckItem = null;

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
        long period = Math.max(100L, 1500L - (long) (100.0F * npc.getSkillMining()));
        if (now - this.lastDigMs < period) {
            return;
        }
        // 先处理箱子满了留下的 stuckItem（原版 JobMiner:55-62）
        if (this.stuckItem != null) {
            npc.setJobStatus(SimNpcText.CHESTS_FULL);
            this.stuckItem = insertIntoChests(chests, this.stuckItem);
            this.lastDigMs = now;
            return;
        }
        this.lastDigMs = now;
        this.mine(npc, chests);
    }

    /** 扫描采矿范围，开采一格并把掉落放进箱子（原版 JobMiner.mine:81-110）。 */
    private void mine(NpcData npc, List<IInventory> chests) {
        int r = this.radius;
        outer:
        for (int y = -3; y <= 1; y++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    int x = this.xCoord + dx;
                    int yy = this.yCoord + y;
                    int z = this.zCoord + dz;
                    Block b = this.worldObj.getBlock(x, yy, z);
                    if (b == null || this.worldObj.getBlockId(x, yy, z) == 0 || b == Block.bedrock
                            || b == Block.waterStill || b == Block.waterMoving
                            || b == Block.lavaStill || b == Block.lavaMoving) {
                        continue;
                    }
                    npc.setJobStatus(SimNpcText.MINING + " " + b.getLocalizedName());
                    // 走 MITE 方块自己的掉落规则（不猜矿石产物），再把刚生成的 EntityItem 收进工作箱
                    int before = this.worldObj.loadedEntityList.size();
                    b.dropBlockAsEntityItem(new BlockBreakInfo(this.worldObj, x, yy, z));
                    for (int i = before; i < this.worldObj.loadedEntityList.size(); i++) {
                        Object e = this.worldObj.loadedEntityList.get(i);
                        if (e instanceof net.minecraft.EntityItem) {
                            net.minecraft.EntityItem ei = (net.minecraft.EntityItem) e;
                            ItemStack drop = ei.getEntityItem();
                            if (drop != null) {
                                ItemStack left = insertIntoChests(chests, drop);
                                if (left != null) {
                                    this.stuckItem = left;
                                }
                            }
                            ei.setDead();
                        }
                    }
                    this.worldObj.setBlockToAir(x, yy, z);
                    if (SimData.gameMode != 1) {
                        SimEconomy.expense(ACTION_COST, "采矿作业");
                    }
                    WorkBoxHelper.growSkill(npc, TYPE, 0.001F);
                    break outer;
                }
            }
        }
        if (this.stuckItem != null) {
            npc.setJobStatus(SimNpcText.CHESTS_FULL);
        }
    }

    /** 把一组掉落物尽量塞进箱子，返回剩余放不下的那一堆（null 表示全部放下）。 */
    private static ItemStack insertIntoChests(List<IInventory> chests, ItemStack stack) {
        if (stack == null) {
            return null;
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
        if (left <= 0) {
            return null;
        }
        ItemStack rest = stack.copy();
        rest.stackSize = left;
        return rest;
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
        String wid = nbt.getString("workerId");
        if (wid != null && !wid.isEmpty()) {
            try {
                this.workerId = UUID.fromString(wid);
            } catch (Exception ignored) {
                this.workerId = null;
            }
        }
        if (nbt.hasKey("stuckItem")) {
            this.stuckItem = ItemStack.loadItemStackFromNBT(nbt.getCompoundTag("stuckItem"));
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setBoolean("active", this.active);
        nbt.setInteger("radius", this.radius);
        if (this.workerId != null) {
            nbt.setString("workerId", this.workerId.toString());
        }
        if (this.stuckItem != null) {
            nbt.setCompoundTag("stuckItem", this.stuckItem.writeToNBT(new NBTTagCompound()));
        }
    }
}
