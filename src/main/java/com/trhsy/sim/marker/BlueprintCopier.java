package com.trhsy.sim.marker;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.building.BlueprintRegistry;
import com.trhsy.sim.data.SimWorldData;
import net.minecraft.Block;
import net.minecraft.World;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 复制建筑：把玩家用 3 个标记点框定的<b>轴对齐长方体</b>扫描为世界方块，
 * 生成一份本 mod 蓝图格式（{@code length x width x height} / 图例 / 逐层字符画）的
 * {@code .txt}，写入 {@code <世界目录>/sim/blueprints/other/}，使其能被建筑箱蓝图列表读取并建造。
 *
 * <p>蓝图格式 100% 复用 {@link BlueprintRegistry} 的解析器；方块名通过
 * {@link BlueprintRegistry#nameOf}（本 mod 反向映射，已以 R196 {@code Block.java} 真名核对）
 * 还原为 1.12.2 注册名，原版无对应方块的格子按空气跳过。</p>
 */
public final class BlueprintCopier {

    private BlueprintCopier() {
    }

    /**
     * 复制建筑。成功返回生成的文件，失败返回 {@code null}（原因已记入日志）。
     *
     * @param world 当前世界（提供方块读取）
     * @param pts   3 个标记点（角 / 长边端点 / 宽边端点），顺序无关（取包围盒）
     */
    public static File copy(World world, Marker[] pts) {
        if (pts == null || pts.length < 3 || world == null) {
            SimMod.LOGGER.warn("[Sim] 复制建筑：参数不足");
            return null;
        }
        try {
            // 取 3 点包围盒（x/z 平面）；高度从基准 y 向上扫描至首层全空气。
            int xMin = Integer.MAX_VALUE, xMax = Integer.MIN_VALUE;
            int zMin = Integer.MAX_VALUE, zMax = Integer.MIN_VALUE;
            int y = pts[0].y;
            for (Marker m : pts) {
                xMin = Math.min(xMin, m.x);
                xMax = Math.max(xMax, m.x);
                zMin = Math.min(zMin, m.z);
                zMax = Math.max(zMax, m.z);
            }
            int length = xMax - xMin + 1;
            int width = zMax - zMin + 1;
            if (length <= 0 || width <= 0) {
                SimMod.LOGGER.warn("[Sim] 复制建筑：包围盒非法（length={}, width={}）", length, width);
                return null;
            }
            if (length > 256 || width > 256) {
                SimMod.LOGGER.warn("[Sim] 复制建筑：单轴过长（{}x{}），请缩小选区", length, width);
                return null;
            }

            // 扫描层，构造图例
            Map<String, Integer> legend = new LinkedHashMap<>(); // "name,meta" -> 字符码
            List<String> layers = new ArrayList<>();
            char nextChar = 'A';
            int height = 0;
            boolean overflow = false;
            for (int ly = 0; ly < 2000 && !overflow; ly++) {
                StringBuilder row = new StringBuilder();
                boolean allAir = true;
                for (int z = 0; z < width; z++) {
                    for (int x = 0; x < length; x++) {
                        int wx = xMin + x;
                        int wy = y + ly;
                        int wz = zMin + z;
                        int id = world.getBlockId(wx, wy, wz);
                        Block b = (id > 0 && id < Block.blocksList.length) ? Block.blocksList[id] : null;
                        if (b == null) {
                            row.append(' ');
                            continue;
                        }
                        int meta = world.getBlockMetadata(wx, wy, wz);
                        String name = BlueprintRegistry.nameOf(b);
                        if (name == null) {
                            // 本 mod 未登记该方块（多为 1.12.2 后版本独有方块）→ 按空气跳过
                            row.append(' ');
                            continue;
                        }
                        allAir = false;
                        String key = name + "," + meta;
                        Integer ci = legend.get(key);
                        if (ci == null) {
                            if (nextChar > 'z') {
                                SimMod.LOGGER.warn("[Sim] 复制建筑：方块种类过多（>52），已截断");
                                overflow = true;
                                break;
                            }
                            ci = (int) nextChar;
                            legend.put(key, ci);
                            if (nextChar == 'Z') {
                                nextChar = 'a'; // Z 之后接小写 a
                            } else {
                                nextChar++;
                            }
                        }
                        row.append((char) (int) ci);
                    }
                    if (overflow) {
                        break;
                    }
                }
                if (overflow) {
                    break;
                }
                if (allAir) {
                    break; // 遇到全空气层即停止（原版语义一致）
                }
                layers.add(row.toString());
                height++;
            }

            if (height == 0) {
                SimMod.LOGGER.warn("[Sim] 复制建筑：未扫描到任何非空气方块");
                return null;
            }

            // 写出蓝图文件
            File dir = new File(SimWorldData.getSimDir(world), "blueprints/other");
            if (!dir.exists() && !dir.mkdirs()) {
                SimMod.LOGGER.warn("[Sim] 复制建筑：无法创建目录 {}", dir);
                return null;
            }
            String ts = String.valueOf(System.currentTimeMillis());
            ts = ts.substring(Math.max(0, ts.length() - 6));
            File out = new File(dir, "MyBuild_" + ts + ".txt");
            writeBlueprint(out, length, width, height, legend, layers);
            SimMod.LOGGER.info("[Sim] 复制建筑完成：{}（{}x{}x{}，{} 种方块，{} 层）",
                    out.getName(), length, width, height, legend.size(), height);
            return out;
        } catch (Exception e) {
            SimMod.LOGGER.error("[Sim] 复制建筑失败", e);
            return null;
        }
    }

    private static void writeBlueprint(File out, int length, int width, int height,
                                       Map<String, Integer> legend, List<String> layers) throws IOException {
        try (BufferedWriter w = new BufferedWriter(new FileWriter(out))) {
            w.write(length + "x" + width + "x" + height + "\r\n");
            StringBuilder lg = new StringBuilder();
            for (Map.Entry<String, Integer> e : legend.entrySet()) {
                lg.append((char) (int) e.getValue()).append('=').append(e.getKey()).append(';');
            }
            w.write(lg.toString() + "\r\n");
            for (String layer : layers) {
                w.write(layer + "\r\n");
            }
        }
    }
}
