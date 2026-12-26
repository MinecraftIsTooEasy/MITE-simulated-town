package com.trhsy.sim.entity;

import com.trhsy.sim.item.SimItems;
import java.util.Random;
import net.minecraft.Damage;
import net.minecraft.DamageSource;
import net.minecraft.Entity;
import net.minecraft.EntityLivingBase;
import net.minecraft.EntityThrowable;
import net.minecraft.EnumParticle;
import net.minecraft.Item;
import net.minecraft.RaycastCollision;
import net.minecraft.World;

/**
 * 空酒瓶投掷物，忠实对齐原版 1.12.2 {@code entity/EntityDinkEmpty.java}：
 * 重力 0.07F，命中实体造成 {@code rand.nextInt(99999) + 50} 点魔法伤害
 * （原版 {@code EntityDinkEmpty:34-42} 的随机伤害彩蛋，lang 亦写「0-99999 的随机伤害」），
 * 命中或落地均播 8 个雪球粒子并消失。
 */
public class EntityDinkEmpty extends EntityThrowable {

    public EntityDinkEmpty(World world) {
        super(world);
    }

    public EntityDinkEmpty(World world, EntityLivingBase thrower) {
        super(world, thrower);
    }

    public EntityDinkEmpty(World world, double x, double y, double z) {
        super(world, x, y, z);
    }

    @Override
    protected float getGravityVelocity() {
        return 0.07F;
    }

    /**
     * MITE 的 {@link EntityThrowable#getItemStack()} 固定 {@code new ItemStack(getModelItem())}，
     * 而 {@code Entity.getModelItem()} 默认返回 null；命中实体时 {@code DamageSource.getItemAttackedWith}
     * 会调用前者导致服务端 NPE。与 {@code EntitySnowball} 一致，覆写为对应的空酒瓶物品。
     */
    @Override
    public Item getModelItem() {
        return SimItems.DRINK_EMPTY;
    }

    @Override
    protected void onImpact(RaycastCollision result) {
        Entity hit = result.getEntityHit();
        if (hit != null) {
            int amount = new Random().nextInt(99999) + 50;
            DamageSource source = DamageSource.causeIndirectMagicDamage(this, this.getThrower());
            hit.attackEntityFrom(new Damage(source, (float) amount));
        }
        for (int i = 0; i < 8; i++) {
            this.worldObj.spawnParticle(EnumParticle.snowballpoof,
                    this.posX, this.posY, this.posZ, 0.0D, 0.0D, 0.0D);
        }
        if (!this.worldObj.isRemote) {
            this.setDead();
        }
    }
}
