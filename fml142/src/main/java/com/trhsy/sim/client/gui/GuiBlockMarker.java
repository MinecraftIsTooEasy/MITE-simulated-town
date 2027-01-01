package com.trhsy.sim.client.gui;

import com.trhsy.sim.building.BlueprintRegistry;
import com.trhsy.sim.data.SimWorldData;
import com.trhsy.sim.marker.BlueprintCopier;
import com.trhsy.sim.marker.Marker;
import com.trhsy.sim.marker.MarkerManager;
import net.minecraft.EntityPlayer;
import net.minecraft.aut;
import net.minecraft.awe;

import java.io.File;

/**
 * 标记棒管理界面（客户端）——右键标记棒方块后打开（T8 方块 GUI 批次收尾）。
 *
 * <p>与原版 simulated-1.12.2 的 {@code GuiBlockMarker} 对齐：登记 3 个标记点（角 / 长边 / 宽边）
 * 后「复制建筑」，把框定的长方体扫描成蓝图文件，供建筑箱蓝图列表读取并建造。
 * 因 MITE 1.6.4 无 {@code onBlockPlacedBy} 且 {@code onBlockAdded} 在区块重载时也会触发，
 * 标记点改为在 GUI 内登记玩家当前坐标（见 {@link MarkerManager} 说明）。</p>
 *
 * <p>坐标布局抽成常量、列表区与底部按钮行严格分离，避免重蹈蓝图列表按钮重叠的覆辙。</p>
 */
public class GuiBlockMarker extends awe {

    private final int boxX;
    private final int boxY;
    private final int boxZ;
    private final EntityPlayer player;

    /** 标记点按钮首行 y / 行高。 */
    private static final int MARK_TOP = 60;
    private static final int MARK_H = 24;

    public GuiBlockMarker(int x, int y, int z, EntityPlayer player) {
        this.boxX = x;
        this.boxY = y;
        this.boxZ = z;
        this.player = player;
    }

    @Override
    public void A_() {
        this.i.clear();
        int w = this.g / 2;
        int cx = w - 100; // 按钮宽 200，居中

        this.i.add(new aut(1, cx, MARK_TOP, 200, 20, "标记点 1（角）"));
        this.i.add(new aut(2, cx, MARK_TOP + MARK_H, 200, 20, "标记点 2（长边）"));
        this.i.add(new aut(3, cx, MARK_TOP + 2 * MARK_H, 200, 20, "标记点 3（宽边）"));
        this.i.add(new aut(4, cx, MARK_TOP + 3 * MARK_H + 8, 200, 20, "清空标记"));

        int bottomY = this.h - 52;
        // 复制（id 5）与完成（id 0）水平错开
        aut copy = new aut(5, cx, bottomY, 95, 20, "复制建筑");
        copy.h = MarkerManager.get().allSet();
        this.i.add(copy);
        this.i.add(new aut(0, cx + 105, bottomY, 95, 20, "完成"));
    }

    @Override
    public void a(int mouseX, int mouseY, float partialTick) {
        this.e();
        int w = this.g / 2;

        this.a(this.o, "§6模拟城市 §f— 标记 / 复制建筑", w, 14, 0xFFFFFF);
        this.a(this.o,
                "§7标记棒 §f" + boxX + ", " + boxY + ", " + boxZ, w, 32, 0xAAAAAA);

        // 三个标记点的当前坐标
        for (int i = 0; i < 3; i++) {
            Marker m = MarkerManager.get().get(i);
            String txt = (m != null) ? ("§f" + m) : "§8未设置";
            this.b(this.o, "§7标记点 " + (i + 1) + "：", w - 100, MARK_TOP + i * MARK_H + 5, 0xCCCCCC);
            this.b(this.o, txt, w - 20, MARK_TOP + i * MARK_H + 5, 0xFFFFFF);
        }

        this.a(this.o,
                "§8在 3 个角放置标记点（同一高度），「复制建筑」会把它框定的长方体扫成蓝图",
                w, this.h - 74, 0x888888);

        super.a(mouseX, mouseY, partialTick);
    }

    @Override
    protected void a(aut button) {
        if (button.g == 0) {
            this.f.a((awe) null);
            return;
        }
        if (button.g >= 1 && button.g <= 3) {
            int i = button.g - 1;
            int px = (int) Math.floor(player.posX);
            int py = (int) Math.floor(player.posY);
            int pz = (int) Math.floor(player.posZ);
            MarkerManager.get().set(i, px, py, pz, player.dimension);
            this.A_(); // 刷新（更新「复制建筑」可用状态）
            return;
        }
        if (button.g == 4) {
            MarkerManager.get().clear();
            this.A_();
            return;
        }
        if (button.g == 5) {
            Marker m0 = MarkerManager.get().get(0);
            Marker m1 = MarkerManager.get().get(1);
            Marker m2 = MarkerManager.get().get(2);
            if (m0 == null || m1 == null || m2 == null) {
                player.addChatMessage("§6[模拟城市] §c请先设置 3 个标记点");
                return;
            }
            File f = BlueprintCopier.copy(player.worldObj, new Marker[]{m0, m1, m2});
            if (f != null) {
                // 同 JVM 共享静态列表：客户端即时载入后，SP 服务端也能建造该蓝图
                BlueprintRegistry.loadRuntime(SimWorldData.getSimDir(player.worldObj));
                player.addChatMessage("§6[模拟城市] §f已复制建筑为蓝图：§e" + f.getName()
                        + "§f（建筑箱蓝图列表「其他」分类可找到并建造）");
                this.f.a((awe) null);
            } else {
                player.addChatMessage("§6[模拟城市] §c复制建筑失败，详见日志");
            }
        }
    }

    @Override
    public boolean f() {
        return false;
    }
}
