package com.trhsy.sim.entity;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 市民实体注册表：UUID → {@link EntityNpc}。
 *
 * <p><b>为什么需要它</b>：原版用 {@code getMinecraftServerInstance().getEntityFromUuid(uuid)}
 * 在加载存档时把 {@code NpcData} 绑回已有实体。MITE **没有这个方法**
 * （{@code World} 只暴露 {@code getEntityByID(int)}，且 int id 不跨存档稳定），
 * 因此自建这张表。遍历 {@code world.loadedEntityList} 也能实现，但每次存档都要全表扫描，不作首选。
 *
 * <p>维护时机：实体构造时登记、{@code setDead()} 时注销、从 NBT 反序列化后补登记。
 */
public final class NpcRegistry {

    private static final Map<UUID, EntityNpc> BY_UUID = new HashMap<>();

    private NpcRegistry() {
    }

    public static void register(EntityNpc npc) {
        if (npc == null) {
            return;
        }
        // 必须用 silent getter：构造期/客户端重建的实体往往还没有分配 UUID，
        // 直接调 getUniqueID() 会让 MITE 往日志里刷 "entity not expected to have a UUID"。
        // UUID 尚未分配时先不登记，等它在 writeToNBT/readFromNBT 时再补。
        UUID id = npc.getUniqueIDSilent();
        if (id == null) {
            return;
        }
        BY_UUID.put(id, npc);
    }

    public static void unregister(EntityNpc npc) {
        if (npc == null) {
            return;
        }
        UUID id = npc.getUniqueIDSilent();
        if (id != null) {
            BY_UUID.remove(id);
        }
    }

    /** 按 UUID 查找。找不到返回 null。 */
    public static EntityNpc get(UUID id) {
        return id == null ? null : BY_UUID.get(id);
    }

    public static boolean contains(UUID id) {
        return id != null && BY_UUID.containsKey(id);
    }

    public static Collection<EntityNpc> all() {
        return Collections.unmodifiableCollection(BY_UUID.values());
    }

    public static int size() {
        return BY_UUID.size();
    }

    /** 切换世界或卸载时清空。 */
    public static void clear() {
        BY_UUID.clear();
    }
}
