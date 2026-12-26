package com.trhsy.sim.block;

import com.trhsy.sim.building.Blueprint;
import com.trhsy.sim.building.BlueprintRegistry;
import com.trhsy.sim.building.BuildJobManager;
import com.trhsy.sim.client.SimBlueprintPreview;
import com.trhsy.sim.data.SimWorldData;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.packets.S2COpenBlueprintGui;
import com.trhsy.sim.npc.NpcData;
import com.trhsy.sim.npc.SimPopulationGrowth;
import net.minecraft.EntityPlayer;
import net.minecraft.ServerPlayer;
import net.minecraft.World;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 建筑盒（对应原版 {@code com.trhsy.sim.block.BlockConstructorBox}）。
 *
 * <p>建筑系统的入口方块：一栋建筑的锚点。原版数值：`Material.WOOD` / 硬度 0.5。</p>
 *
 * <h3>交互（2026-11-08 按原版流程补齐）</h3>
 * <ul>
 *   <li><b>右键</b>：打开建筑盒界面 —— 选分类 → 选建筑 → <b>选市民当建筑师</b> → 确认页
 *       （材料清单 / 建筑师 / Sim 费用 / 占用坐标）→ 开建
 *       （{@link S2COpenBlueprintGui} → 客户端 GUI → {@code C2SBuildBlueprint}）</li>
 *   <li><b>Shift + 右键</b>：跳过界面，直接以"默认速度、无建筑师"建造第一个蓝图（测试快捷方式）</li>
 * </ul>
 *
 * <p>被点击的方块是<b>锚点</b>：建筑以其朝向为基准、从建筑盒前方一格起建，建筑盒本身永不被覆盖
 * （详见 {@link com.trhsy.sim.building.BuildingPlacer} 的锚点语义）。</p>
 */
public class BlockConstructorBox extends BlockSimBox {

    public BlockConstructorBox(int id) {
        super(id, "constructor_box", "sim:block_constructor_box", 0.5F);
    }

    @Override
    protected void onActivated(World world, int x, int y, int z, EntityPlayer player) {
        var blueprints = BlueprintRegistry.all();
        if (blueprints.isEmpty()) {
            player.addChatMessage("§c[建筑盒] §f没有可用蓝图。");
            return;
        }

        // Shift + 右键：直接开局建造第一个蓝图（快捷方式，走持久建造任务）
        if (player.isSneaking()) {
            Blueprint bp = blueprints.get(0);
            BuildJobManager.start(world, player, bp, x, y, z);
            return;
        }

        // 普通右键：打开建筑盒界面，随包下发"可选建筑师"名单（服务端权威市民数据）
        if (player instanceof ServerPlayer serverPlayer) {
            // 原版 BlockConstructorBox:96-97：挖掉或换一个建筑盒时清掉旧占地框
            if (SimBlueprintPreview.active && !SimBlueprintPreview.matches(x, y, z)) {
                SimBlueprintPreview.clear();
            }
            SimNetwork.sendToClient(serverPlayer,
                    new S2COpenBlueprintGui(x, y, z, candidateBuilders(), false,
                            SimWorldData.getConstructorArchitect(x, y, z)));
        }
    }

    /** 挖掉建筑盒清掉占地预览（原版 BlockConstructorBox.func_176206_d:96-97）。 */
    @Override
    public void breakBlock(World world, int x, int y, int z, int id, int meta) {
        if (SimBlueprintPreview.matches(x, y, z)) {
            SimBlueprintPreview.clear();
        }
        SimWorldData.removeConstructorArchitect(x, y, z);
        super.breakBlock(world, x, y, z, id, meta);
    }

    /**
     * 可选建筑师名单（按建造熟练度从高到低）。
     *
     * <p>只列<b>存活 + 成年</b>的市民；编码为 {@code "uuid|姓名|熟练度"}，客户端只做展示与选择。
     * 服务端收到 {@code C2SBuildBlueprint} 后会重新按 UUID 校验（可能已被删除或已在别的工地）。</p>
     */
    private static List<String> candidateBuilders() {
        List<NpcData> list = new ArrayList<>();
        for (NpcData n : SimWorldData.npcs().values()) {
            if (!n.isDead() && n.getAge() >= n.getMaturityAge()) {
                list.add(n);
            }
        }
        // 熟练度高者在前（玩家最先看到的往往是最合适的建筑师）
        list.sort(Comparator.comparingDouble(NpcData::getSkillBuilding).reversed());
        List<String> out = new ArrayList<>();
        for (NpcData n : list) {
            out.add(n.getId() + "|" + n.getFullName()
                    + "|" + String.format(Locale.ROOT, "%.0f", n.getSkillBuilding()));
        }
        return out;
    }
}
