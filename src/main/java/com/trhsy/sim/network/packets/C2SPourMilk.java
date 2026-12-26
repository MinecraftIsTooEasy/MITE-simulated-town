package com.trhsy.sim.network.packets;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.registry.SimBlocks;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.Block;
import net.minecraft.EntityPlayer;
import net.minecraft.ItemBucketMilk;
import net.minecraft.ItemStack;
import net.minecraft.ItemVessel;
import net.minecraft.Material;
import net.minecraft.RaycastCollision;
import net.minecraft.ResourceLocation;
import net.minecraft.ServerPlayer;
import net.minecraft.World;

/**
 * C2S：按住 Ctrl + 右键奶桶，把牛奶倒成流体源块。
 *
 * <p>同时支持两种「牛奶桶」：MITE 原生 {@link ItemBucketMilk}（由
 * {@code mixin/ItemBucketMilkMixin} 触发）与本项目 {@code sim:bucket_milk}
 * （{@code com.trhsy.sim.item.ItemBucketMilk}，覆写 onItemRightClick 触发）。
 * 两者在 lang 里都叫「牛奶桶」，过去只认前者会导致拿错桶时完全无反应。</p>
 *
 * <p>客户端只发意图，服务端自行做射线、距离、目标格与手持物校验后放置
 * {@code SimBlocks.MILK} 源块，并把手持换成空桶（创造模式不消耗），
 * 目标格口径与 MITE {@code ItemBucket.onItemRightClick} 一致。</p>
 */
public class C2SPourMilk implements Packet {

    public C2SPourMilk() {
    }

    public C2SPourMilk(PacketByteBuf buf) {
    }

    @Override
    public void write(PacketByteBuf buf) {
    }

    @Override
    public void apply(EntityPlayer player) {
        if (player == null || !player.onServer() || !(player instanceof ServerPlayer sp)) {
            SimMod.LOGGER.info("[Sim][PourMilk] REJECT not-server-player player={}", player);
            return;
        }
        World world = sp.worldObj;
        if (world == null || world.isRemote) {
            SimMod.LOGGER.info("[Sim][PourMilk] REJECT world-null-or-remote");
            return;
        }
        ItemStack held = sp.getHeldItemStack();
        SimMod.LOGGER.info("[Sim][PourMilk] received player={} held={}",
                sp.getCommandSenderName(),
                held == null || held.getItem() == null ? "<null>" : held.getItem().getClass().getName());
        if (held == null || !(isMilkBucket(held.getItem()))) {
            SimMod.LOGGER.info("[Sim][PourMilk] REJECT held-not-milk-bucket");
            return;
        }
        RaycastCollision rc = sp.getSelectedObject(4.0F, true);
        if (rc == null || !rc.isBlock()) {
            SimMod.LOGGER.info("[Sim][PourMilk] REJECT raycast-null-or-not-block rc={}", rc);
            return;
        }
        // 与 MITE ItemBucket.onItemRightClick 同口径：命中液体或可替换方块时替换命中格，
        // 否则放到命中面的邻格。
        Block hit = rc.getBlockHit();
        boolean replaceHit = hit != null
                && (hit.isLiquid() || rc.isBlockHitReplaceableBy(SimBlocks.MILK, 0));
        int x = replaceHit ? rc.block_hit_x : rc.neighbor_block_x;
        int y = replaceHit ? rc.block_hit_y : rc.neighbor_block_y;
        int z = replaceHit ? rc.block_hit_z : rc.neighbor_block_z;
        double dx = sp.posX - (x + 0.5);
        double dy = sp.posY - (y + 0.5);
        double dz = sp.posZ - (z + 0.5);
        if (dx * dx + dy * dy + dz * dz > 25.0) {
            SimMod.LOGGER.info("[Sim][PourMilk] REJECT distance>5 target=({}, {}, {})", x, y, z);
            return;
        }
        if (sp.inCreativeMode() && !sp.canMineAndEditBlock(x, y, z)) {
            SimMod.LOGGER.info("[Sim][PourMilk] REJECT creative-cannot-edit target=({}, {}, {})", x, y, z);
            return;
        }
        if (y < 0 || y >= 256) {
            SimMod.LOGGER.info("[Sim][PourMilk] REJECT out-of-world-height y={}", y);
            return;
        }
        Material mat = world.getBlockMaterial(x, y, z);
        if (mat == null || mat.isSolid() || mat.isLiquid()) {
            SimMod.LOGGER.info("[Sim][PourMilk] REJECT target-material mat={} target=({}, {}, {})",
                    mat, x, y, z);
            return;
        }
        world.setBlock(x, y, z, SimBlocks.MILK.blockID, 0, 3);
        if (!sp.inCreativeMode()) {
            ItemVessel empty = ((ItemVessel) held.getItem()).getEmptyVessel();
            sp.convertOneOfHeldItem(empty == null ? null : new ItemStack(empty));
        }
        SimMod.LOGGER.info("[Sim][PourMilk] OK placed source milk at ({}, {}, {}) creative={}",
                x, y, z, sp.inCreativeMode());
    }

    /** MITE 原生奶桶与模拟城市奶桶都算牛奶桶。 */
    private static boolean isMilkBucket(net.minecraft.Item item) {
        return item instanceof ItemBucketMilk
                || item instanceof com.trhsy.sim.item.ItemBucketMilk;
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.POUR_MILK;
    }
}
