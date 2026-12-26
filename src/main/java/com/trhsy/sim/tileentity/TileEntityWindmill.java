package com.trhsy.sim.tileentity;

import com.trhsy.sim.SimMod;
import net.minecraft.Block;
import net.minecraft.EntityPlayer;
import net.minecraft.FurnaceRecipes;
import net.minecraft.ISidedInventory;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.TileEntity;

/**
 * 风车 TileEntity（忠实移植原版 1.12.2 {@code entity/TileEntityWindmill.java}）。
 *
 * <p>原版风车是 2 格自动熔炼器（slot 0 输入、slot 1 输出），<b>无燃料槽</b>：
 * 每 200 tick 完成一次熔炼，固定 burnTime=200 驱动燃烧态；
 * 除熔炉配方产物外，铜/锡/金/铁矿还额外产出 9 粒（原版 {@code smeltItem:241-270}）。
 * 主树按 MITE 实有粒类映射（铜 {@code Item.copperNugget}、锡 {@code SimItems.TIN_NUGGET}、
 * 金 {@code Item.goldNugget}、铁 {@code Item.ironNugget}）。</p>
 */
public class TileEntityWindmill extends TileEntity implements ISidedInventory {

    private static final int[] SLOTS_TOP = {0};
    private static final int[] SLOTS_SIDE = {1};
    private static final int COOK_TIME = 200;

    /** 2 格：0=输入，1=输出（原版 furnaceItemStacks）。 */
    public final ItemStack[] items = new ItemStack[2];
    /** 燃烧倒计时（原版 furnaceBurnTime，固定 200）。 */
    public int burnTime;
    /** 当前熔炼进度（原版 cookTime）。 */
    public int cookTime;
    /** 总熔炼时间（原版 totalCookTime，固定 200）。 */
    public int totalCookTime = COOK_TIME;

    public TileEntityWindmill() {
        this.items[0] = null;
        this.items[1] = null;
    }

    public boolean isBurning() {
        return this.burnTime > 0;
    }

    @Override
    public void updateEntity() {
        if (this.worldObj == null || this.worldObj.isRemote) {
            return;
        }
        boolean wasBurning = this.isBurning();
        if (this.isBurning()) {
            this.burnTime--;
        }
        if (this.canSmelt()) {
            if (!this.isBurning()) {
                this.burnTime = this.totalCookTime = COOK_TIME;
            }
            this.cookTime++;
            if (this.cookTime >= this.totalCookTime) {
                this.cookTime = 0;
                this.smeltItem();
            }
        } else {
            this.cookTime = 0;
        }
        if (wasBurning != this.isBurning()) {
            this.onInventoryChanged();
            com.trhsy.sim.block.BlockWindmill.setState(this.isBurning(), this.worldObj,
                    this.xCoord, this.yCoord, this.zCoord);
        }
    }

    private boolean canSmelt() {
        ItemStack input = this.items[0];
        if (input == null) {
            return false;
        }
        ItemStack result = FurnaceRecipes.smelting().getSmeltingResult(input, 0);
        if (result == null) {
            return false;
        }
        ItemStack output = this.items[1];
        if (output == null) {
            return true;
        }
        if (!(output.itemID == result.itemID && output.getItemDamage() == result.getItemDamage())) {
            return false;
        }
        int limit = Math.min(this.getInventoryStackLimit(), output.getMaxStackSize());
        return output.stackSize + result.stackSize <= limit;
    }

    /** 原版 TileEntityWindmill.smeltItem:227-270。 */
    public void smeltItem() {
        if (!this.canSmelt()) {
            return;
        }
        ItemStack input = this.items[0];
        ItemStack result = FurnaceRecipes.smelting().getSmeltingResult(input, 0);
        if (result == null) {
            return;
        }
        ItemStack output = this.items[1];
        if (output == null) {
            this.items[1] = result.copy();
        } else if ((output.itemID == result.itemID && output.getItemDamage() == result.getItemDamage())) {
            output.stackSize += result.stackSize;
        }

        Item inputItem = input.getItem();
        int additionalCount = 9;
        try {
            if (inputItem == Item.itemsList[Block.oreCopper.blockID]) {
                updateOutputStack(Item.copperNugget, additionalCount);
            } else if (inputItem == Item.itemsList[com.trhsy.sim.registry.SimBlocks.TIN_ORE.blockID]) {
                updateOutputStack(com.trhsy.sim.item.SimItems.TIN_NUGGET, additionalCount);
            } else if (inputItem == Item.itemsList[Block.oreGold.blockID]) {
                updateOutputStack(Item.goldNugget, additionalCount);
            } else if (inputItem == Item.itemsList[Block.oreIron.blockID]) {
                updateOutputStack(Item.ironNugget, additionalCount);
            }
        } catch (Throwable t) {
            SimMod.LOGGER.warn("[Sim] 风车额外粒产出失败: {}", t.toString());
        }
        this.decrStackSize(0, 1);
        this.onInventoryChanged();
    }

    /** 原版 updateOutputStack：已有同粒则 +9，否则把刚放进去的 1 个锭替换为 8 粒（合计 9 粒）。 */
    private void updateOutputStack(Item granule, int additionalCount) {
        ItemStack output = this.items[1];
        if (output != null && output.getItem() == granule) {
            output.stackSize += additionalCount;
        } else {
            ItemStack newStack = new ItemStack(granule);
            newStack.stackSize = additionalCount - 1;
            this.items[1] = newStack;
        }
    }

    // ------------------------------------------------------------ IInventory

    @Override
    public int getSizeInventory() {
        return this.items.length;
    }

    @Override
    public ItemStack getStackInSlot(int index) {
        return index >= 0 && index < this.items.length ? this.items[index] : null;
    }

    @Override
    public ItemStack decrStackSize(int index, int count) {
        if (index < 0 || index >= this.items.length) {
            return null;
        }
        ItemStack stack = this.items[index];
        if (stack == null) {
            return null;
        }
        if (stack.stackSize <= count) {
            this.items[index] = null;
            this.onInventoryChanged();
            return stack;
        }
        ItemStack split = stack.splitStack(count);
        if (this.items[index].stackSize <= 0) {
            this.items[index] = null;
        }
        this.onInventoryChanged();
        return split;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int index) {
        if (index < 0 || index >= this.items.length) {
            return null;
        }
        ItemStack stack = this.items[index];
        if (stack != null) {
            this.items[index] = null;
        }
        return stack;
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        if (index < 0 || index >= this.items.length) {
            return;
        }
        ItemStack old = this.items[index];
        boolean same = stack != null && old != null
                && stack.itemID == old.itemID
                && stack.getItemDamage() == old.getItemDamage()
                && ItemStack.areItemStackTagsEqual(stack, old);
        this.items[index] = stack;
        if (stack != null && stack.stackSize > this.getInventoryStackLimit()) {
            stack.stackSize = this.getInventoryStackLimit();
        }
        // 原版 TileEntityWindmill.setInventorySlotContents:86-90：换输入时重置总时长与进度
        if (index == 0 && !same) {
            this.totalCookTime = COOK_TIME;
            this.cookTime = 0;
        }
        this.onInventoryChanged();
    }

    @Override
    public String getUnlocalizedInvName() {
        // 原版 func_70005_c_()：有 CustomName 时返回自定义名，否则 tile.windmill.name。
        // MITE 的 TileEntity 基类已自动读写 CustomName，并通过
        // getCustomInvNameOrTranslated() 优先返回自定义名，此处保持标准名即可。
        return "tile.windmill.name";
    }

    @Override
    public int getInventoryStackLimit() {
        return 64;
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return this.worldObj != null && this.worldObj.getBlockTileEntity(this.xCoord, this.yCoord, this.zCoord) == this
                && player.getDistanceSq(this.xCoord + 0.5, this.yCoord + 0.5, this.zCoord + 0.5) <= 64.0;
    }

    @Override
    public void openChest() {
    }

    @Override
    public void closeChest() {
    }

    @Override
    public boolean isItemValidForSlot(int index, ItemStack stack) {
        return index == 0;
    }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        return side == 1 ? SLOTS_TOP : SLOTS_SIDE;
    }

    @Override
    public boolean canInsertItem(int index, ItemStack stack, int side) {
        return index == 0 && this.isItemValidForSlot(index, stack);
    }

    @Override
    public boolean canExtractItem(int index, ItemStack stack, int side) {
        // 原版 TileEntityWindmill.func_180461_b:301-310：DOWN 面输出槽只允许空桶/水桶接取
        // （Items.BUCKET / Items.WATER_BUCKET；MITE 对应所有材质的空桶与水桶）。
        if (side == 0 && index == 1) {
            net.minecraft.Item item = stack == null ? null : stack.getItem();
            if (!(item instanceof net.minecraft.ItemVessel vessel)
                    || (!vessel.isEmpty() && vessel.getContents() != net.minecraft.Material.water)) {
                return false;
            }
        }
        return index == 1;
    }

    @Override
    public void destroyInventory() {
        for (int i = 0; i < this.items.length; i++) {
            this.items[i] = null;
        }
    }

    // ------------------------------------------------------------ NBT

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        NBTTagList list = tag.getTagList("Items");
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound slot = (NBTTagCompound) list.tagAt(i);
            int idx = slot.getByte("Slot") & 255;
            if (idx >= 0 && idx < this.items.length) {
                this.items[idx] = ItemStack.loadItemStackFromNBT(slot);
            }
        }
        this.burnTime = tag.getShort("BurnTime");
        this.cookTime = tag.getShort("CookTime");
        // 原版 readFromNBT:119 读 CookTimeTotal；旧档缺键或非法值时回落 200
        int total = tag.hasKey("CookTimeTotal") ? tag.getShort("CookTimeTotal") : COOK_TIME;
        this.totalCookTime = total > 0 ? total : COOK_TIME;
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setShort("BurnTime", (short) this.burnTime);
        tag.setShort("CookTime", (short) this.cookTime);
        // 原版 writeToNBT:130 写 CookTimeTotal
        tag.setShort("CookTimeTotal", (short) this.totalCookTime);
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < this.items.length; i++) {
            if (this.items[i] != null) {
                NBTTagCompound slot = new NBTTagCompound();
                slot.setByte("Slot", (byte) i);
                this.items[i].writeToNBT(slot);
                list.appendTag(slot);
            }
        }
        tag.setTag("Items", list);
    }
}
