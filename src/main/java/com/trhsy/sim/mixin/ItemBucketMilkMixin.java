package com.trhsy.sim.mixin;

import com.trhsy.sim.registry.SimBlocks;
import net.minecraft.Block;
import net.minecraft.BlockBreakInfo;
import net.minecraft.BlockFluid;
import net.minecraft.EntityPlayer;
import net.minecraft.ItemBucket;
import net.minecraft.ItemBucketMilk;
import net.minecraft.ItemStack;
import net.minecraft.ItemVessel;
import net.minecraft.Material;
import net.minecraft.RaycastCollision;
import net.minecraft.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

/**
 * 覆盖 MITE 原生奶桶（{@link ItemBucketMilk}）的右键行为 —— 完全照搬 MITE 水桶
 * {@code ItemBucket.onItemRightClick} + {@code tryPlaceContainedLiquid}（水分支，见
 * 1.6.4-MITE 反编译 {@code net.minecraft.ItemBucket}），只把「水」换成「牛奶」
 * （{@code SimBlocks.MILK}/{@code SimBlocks.MILK_STILL}）：
 *
 * <ul>
 *   <li><b>准心未指向方块</b>：返回 {@code false}；配合 {@code ItemMixin} 把奶桶的
 *       {@code hasIngestionPriority} 置为 {@code false}（同 MITE 水碗 {@code ItemBowl} /
 *       水瓶 {@code ItemPotion} 的做法），{@code EntityPlayer.onPlayerRightClick} 随后走
 *       {@code checkForIngestion()} 进入原版饮用流程（32 tick 喝完，清药水效果 + 补饱食度）。</li>
 *   <li><b>右键方块</b>：按 MITE {@code tryPlaceContainedLiquid} 放入牛奶（meta 0 满格），
 *       非创造且未达成源头条件时用 {@code scheduleBlockChange} 在 16 tick 后把静止奶源降为
 *       meta 1 流动液体 —— 即 MITE 水桶「非源头位置只能倒出普通液体」的源头判定与延迟降级。</li>
 *   <li><b>Ctrl + 右键</b>：仅当创造模式或 {@code experience >= 100} 时由
 *       {@code ItemBucket.shouldContainedLiquidBePlacedAsSourceBlock} 判定为源头并扣 100 经验
 *       （{@code addExperience(-100)}）；经验不足时仍只放普通液体。</li>
 *   <li>保留 MITE 原版奶桶的灭火行为（邻居格是火：{@code douseFire} + 换空桶）。</li>
 *   <li>目标已是牛奶（命中或相邻材质为 {@code Material.milk}）且非创造：不放置，直接换空桶返回 true。</li>
 * </ul>
 *
 * <p>双端都加载本 mixin：客户端只做射线/判定并返回 true（{@code tryPlaceMilk} 内
 * {@code if (!world.isRemote)} 才改世界），服务端（{@code player.onServer()}）真正放方块并换桶，
 * 与 MITE 水桶的客户端预测方式一致，不再需要自定义网络包。</p>
 */
@Mixin(ItemBucketMilk.class)
public abstract class ItemBucketMilkMixin {

    @Overwrite
    public boolean onItemRightClick(EntityPlayer player, float partial_tick, boolean ctrl_is_down) {
        if (player == null) {
            return false;
        }
        RaycastCollision rc = player.getSelectedObject(partial_tick, true);
        if (rc == null || !rc.isBlock()) {
            // 准心未触及方块：交回饮用流程（正常喝奶）
            return false;
        }
        World world = rc.world;
        // MITE 原版奶桶：邻居格是火 → 灭火并消耗奶桶（保留原版行为）
        if (rc.getNeighborOfBlockHit() == Block.fire) {
            if (player.onServer()) {
                world.douseFire(rc.neighbor_block_x, rc.neighbor_block_y, rc.neighbor_block_z, null);
                if (!player.inCreativeMode()) {
                    player.convertOneOfHeldItem(new ItemStack(((ItemVessel) (Object) this).getContainerItem()));
                }
            }
            return true;
        }
        ItemVessel vessel = (ItemVessel) (Object) this;
        Material contents = vessel.getContents();
        // 与 MITE ItemBucket 同口径：创造 或 命中/相邻均非牛奶 → 走放置；否则（目标已是牛奶）直接换空桶
        if (player.inCreativeMode()
                || (rc.getBlockHitMaterial() != contents && rc.getNeighborOfBlockHitMaterial() != contents)) {
            int x;
            int y;
            int z;
            if (!rc.getBlockHit().isLiquid() && !rc.isBlockHitReplaceableBy(SimBlocks.MILK, 0)) {
                x = rc.neighbor_block_x;
                y = rc.neighbor_block_y;
                z = rc.neighbor_block_z;
            } else {
                x = rc.block_hit_x;
                y = rc.block_hit_y;
                z = rc.block_hit_z;
            }
            ItemStack held = player.getHeldItemStack();
            if (!player.canPlayerEdit(x, y, z, held)) {
                return false;
            }
            if (!tryPlaceMilk(world, player, x, y, z, ctrl_is_down)) {
                return false;
            }
            if (player.onServer() && !player.inCreativeMode()) {
                player.convertOneOfHeldItem(new ItemStack(vessel.getEmptyVessel()));
            }
            return true;
        } else {
            if (player.onServer()) {
                player.convertOneOfHeldItem(new ItemStack(vessel.getEmptyVessel()));
            }
            return true;
        }
    }

    /**
     * 同 MITE {@code ItemBucket.tryPlaceContainedLiquid} 的水分支（牛奶版）。
     * 客户端不改世界，仅返回 true 等待服务端同步。
     */
    private static boolean tryPlaceMilk(World world, EntityPlayer player, int x, int y, int z,
                                        boolean ctrl_is_down) {
        if (y < 0 || y >= 256) {
            return false;
        }
        Material target = world.getBlockMaterial(x, y, z);
        if (target == null || target.isSolid()) {
            return false;
        }
        boolean prevented = false;
        if (Material.milk.canDouseFire() && world.getBlock(x, y, z) == Block.fire) {
            if (!world.isRemote) {
                world.douseFire(x, y, z, null);
            }
            prevented = true;
        }
        if (!prevented) {
            if (player != null && !player.inCreativeMode() && Material.milk == target) {
                // 目标已是牛奶：不放置，外层会照常换空桶（同 MITE 水桶）
                return true;
            }
            if (!world.isRemote) {
                if (!target.isSolid() && !target.isLiquid() && !world.isAirBlock(x, y, z)) {
                    world.destroyBlock(new BlockBreakInfo(world, x, y, z)
                            .setFlooded((BlockFluid) SimBlocks.MILK), true);
                }
                boolean placeSource = ItemBucket.shouldContainedLiquidBePlacedAsSourceBlock(player, ctrl_is_down);
                if (player == null || !player.inCreativeMode()) {
                    if (placeSource) {
                        // MITE：Ctrl + 右键且经验 >= 100 才放源头，并扣 100 经验
                        if (player != null) {
                            player.addExperience(-100);
                        }
                    } else {
                        // MITE：非源头 → 16 tick 后把静止奶源降为 meta 1 流动液体
                        // （水：from=waterStill, to=waterMoving, meta 1, 16）
                        world.scheduleBlockChange(x, y, z,
                                SimBlocks.MILK_STILL.blockID, SimBlocks.MILK.blockID, 1, 16);
                    }
                }
                world.setBlock(x, y, z, SimBlocks.MILK.blockID, 0, 3);
            }
        }
        return true;
    }
}
