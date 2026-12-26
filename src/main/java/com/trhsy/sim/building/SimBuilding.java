package com.trhsy.sim.building;

import com.trhsy.sim.SimMod;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

/**
 * 一栋已落成的建筑实例（对应原版 {@code npcCode.build.Building} 的精简版）。
 *
 * <p>原版把每栋建筑存成单独的 {@code <id>.sk2} 文件，本实现改为挂在城市主存档的
 * {@code buildings} 列表里（与市民共用单文件，见 {@link com.trhsy.sim.data.SimWorldData}）。
 *
 * <h3>建筑分类（决定 NPC 能否接入）</h3>
 * <ul>
 *   <li>{@code residential} 住宅 —— 提供<b>居住槽位</b>，NPC 自动寻找并入住。</li>
 *   <li>{@code work} 工作建筑（工厂 / 牧场 / 工坊…）—— 提供<b>工人槽位</b>，由控制器招募。</li>
 *   <li>{@code decorative} 装饰 —— 既不入住也不招工（路灯 / 火炬 / 角落等）。</li>
 * </ul>
 *
 * 分类由蓝图文件夹名推导（见 {@link #deriveType}，与原版 1.12.2 一致）：
 * 住宅(residential) → 可入住；商业(commercial)/工业(industrial) → 可招募员工；
 * 装饰(decorative)/其他(other)/特殊(special) → 不接入市民。
 *
 * <h3>控制箱坐标 = 建筑锚点</h3>
 * 蓝图里的 {@code $} 在世界上生成的 {@code BlockControlBox} 坐标即本建筑的身份锚点，
 * 既用于玩家右键打开管理界面，也用于把坐标反查回建筑实例。
 */
public final class SimBuilding {

    /** 建筑唯一 id。 */
    public UUID id;
    /** 蓝图名字（对应 {@link Blueprint#name}）。 */
    public String blueprintName = "";
    /** 蓝图原始分类（residential / work / other…）。 */
    public String category = "";
    /** 推导出的类型：residential / work / decorative。 */
    public String type = "decorative";
    /** 工作类型显示名（仅 work 有值，如"工坊""牧场"）。 */
    public String workType = "";

    /** 控制箱（建筑锚点）世界坐标。 */
    public int controlX;
    public int controlY;
    public int controlZ;

    /** 施工锚点（控制箱所在格）与朝向，用于拆除时按蓝图精确清结构方块；-1=旧档无此信息。 */
    public int anchorX = -1;
    public int anchorY = -1;
    public int anchorZ = -1;
    public int dir = -1;

    /** 建筑包围盒（放置时统计），用于判定"NPC 是否在建筑内"。 */
    public int minX;
    public int minY;
    public int minZ;
    public int maxX;
    public int maxY;
    public int maxZ;

    /** 住宅：最大居民数；工作：最大工人数。 */
    public int maxResidents;
    public int maxWorkers;

    /**
     * 住宅每日租金（2026-12-18 补缺口 C）。原版 {@code JobBuilder.java:693}：
     * {@code build.rent = blueprint.structure.length * 0.01F}（按蓝图的方块数计价，
     * 房子越大租越贵）。主树用 {@link Blueprint#indexSize()}（非空/全部格子数）等价换算，
     * 由 {@code BuildingPlacer} / {@code BuildJob} 在落成时填入；旧存档读档时缺省 0，
     * 由 {@link BuildingManager#register} 兜底重算，不会漏收租。
     */
    public float rent = 0.0F;

    /** 居民 id（residential）。 */
    public final List<UUID> residents = new ArrayList<>();
    /** 工人 id（work）。 */
    public final List<UUID> workers = new ArrayList<>();

    /** 空构造（反序列化用）。 */
    public SimBuilding() {
        this.id = UUID.randomUUID();
    }

    /** 放置时构造。坐标与边界由 {@link BuildingPlacer} 计算后回填。 */
    public SimBuilding(String blueprintName, String category, String workType, int cx, int cy, int cz) {
        this.id = UUID.randomUUID();
        this.blueprintName = blueprintName;
        this.category = category;
        this.workType = workType;
        this.controlX = cx;
        this.controlY = cy;
        this.controlZ = cz;
        this.type = deriveType(category, workType);
    }

    /** 由分类推导建筑类型（与原版保持一致：按文件夹分类决定 home / work / decorative）。 */
    /**
     * 拆除建筑结构方块（原版 {@code Building.demolish:256-262} 的 removeStructure 分支）。
     *
     * <p>新档按 {@link #anchorX}/{@link #dir} 与 {@link Blueprint#cells} 的落块公式逐格清空，
     * 与 {@link BuildJob#tick} 的放置坐标严格对称；旧档（无锚点）按包围盒兜底。</p>
     *
     * @return 实际清掉的非空气方块数
     */
    public int demolishStructure(net.minecraft.World world) {
        if (world == null || world.isRemote) {
            return 0;
        }
        int cleared = 0;
        Blueprint bp = BlueprintRegistry.byName(this.blueprintName);
        if (bp != null && bp.cells != null && this.anchorX >= 0 && this.dir >= 0
                && this.dir < BuildingPlacer.FORWARD.length) {
            int[] f = BuildingPlacer.FORWARD[this.dir];
            int[] r = BuildingPlacer.RIGHT[this.dir];
            int baseX = this.anchorX + f[0];
            int baseZ = this.anchorZ + f[1];
            int len = bp.length;
            int wid = bp.width;
            for (int idx = 0; idx < bp.cells.length; idx++) {
                int y = idx / (len * wid);
                int rem = idx % (len * wid);
                int z = rem / len;
                int x = rem % len;
                int wx = baseX + x * f[0] + z * r[0];
                int wy = this.anchorY + y;
                int wz = baseZ + x * f[1] + z * r[1];
                if (world.getBlockId(wx, wy, wz) != 0) {
                    world.setBlockToAir(wx, wy, wz);
                    cleared++;
                }
            }
        } else {
            for (int x = this.minX; x <= this.maxX; x++) {
                for (int y = this.minY; y <= this.maxY; y++) {
                    for (int z = this.minZ; z <= this.maxZ; z++) {
                        if (world.getBlockId(x, y, z) != 0) {
                            world.setBlockToAir(x, y, z);
                            cleared++;
                        }
                    }
                }
            }
        }
        if (world.getBlockId(this.controlX, this.controlY, this.controlZ) != 0) {
            world.setBlockToAir(this.controlX, this.controlY, this.controlZ);
            cleared++;
        }
        return cleared;
    }

    public static String deriveType(String category, String workType) {
        if ("residential".equals(category)) {
            return "residential";
        }
        // 原版：商业(commercial) / 工业(industrial) 建筑可作为市民的工作场所（控制器招募员工）
        if ("commercial".equals(category) || "industrial".equals(category)) {
            return "work";
        }
        return "decorative";
    }

    public boolean isResidential() {
        return "residential".equals(this.type);
    }

    public boolean isWork() {
        return "work".equals(this.type);
    }

    /**
     * 建筑所在世界。
     *
     * <p>建筑数据只存坐标不存世界引用（存档里不该存 {@code World}），统一取主世界 {@code 0}。
     * 当前模拟城市只支持主世界，这样取即可；若将来支持多世界，需要在这里按控制箱所在维度判断。</p>
     */
    public net.minecraft.World world() {
        if (net.minecraft.Minecraft.getMinecraft() == null
                || net.minecraft.Minecraft.getMinecraft().theWorld == null) {
            return null;
        }
        return net.minecraft.Minecraft.getMinecraft().theWorld;
    }

    public boolean hasFreeResidentSlot() {
        return isResidential() && this.residents.size() < this.maxResidents;
    }

    public boolean hasFreeWorkerSlot() {
        return isWork() && this.workers.size() < this.maxWorkers;
    }

    /** 建筑中心点（控制箱上方一格，NPC 站立/通勤的目标）。 */
    public double centerX() {
        return this.controlX + 0.5;
    }

    public double centerY() {
        return this.controlY + 1.0;
    }

    public double centerZ() {
        return this.controlZ + 0.5;
    }

    /** 建筑内判定半径（水平方向）。 */
    public static final double WITHIN_RADIUS = 9.0D;

    /** NPC 是否"在建筑内"（用于回家/上班到达判定）。 */
    public boolean contains(double x, double z) {
        // 用控制箱周边一个矩形范围近似"建筑内"
        double dx = x - centerX();
        double dz = z - centerZ();
        double r = Math.max(WITHIN_RADIUS, Math.max(maxX - minX, maxZ - minZ) / 2.0 + 2.0);
        return dx * dx + dz * dz <= r * r;
    }

    // ------------------------------------------------------------ 持久化

    public NBTTagCompound toNbt() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("id", this.id.toString());
        tag.setString("name", this.blueprintName);
        tag.setString("category", this.category);
        tag.setString("type", this.type);
        tag.setString("workType", this.workType);
        tag.setInteger("anchorX", this.anchorX);
        tag.setInteger("anchorY", this.anchorY);
        tag.setInteger("anchorZ", this.anchorZ);
        tag.setInteger("dir", this.dir);
        tag.setInteger("cx", this.controlX);
        tag.setInteger("cy", this.controlY);
        tag.setInteger("cz", this.controlZ);
        tag.setInteger("minX", this.minX);
        tag.setInteger("minY", this.minY);
        tag.setInteger("minZ", this.minZ);
        tag.setInteger("maxX", this.maxX);
        tag.setInteger("maxY", this.maxY);
        tag.setInteger("maxZ", this.maxZ);
        tag.setInteger("maxRes", this.maxResidents);
        tag.setInteger("maxWork", this.maxWorkers);
        tag.setFloat("rent", this.rent);

        NBTTagList res = new NBTTagList();
        for (UUID u : this.residents) {
            NBTTagCompound c = new NBTTagCompound();
            c.setString("u", u.toString());
            res.appendTag(c);
        }
        tag.setTag("residents", res);

        NBTTagList wk = new NBTTagList();
        for (UUID u : this.workers) {
            NBTTagCompound c = new NBTTagCompound();
            c.setString("u", u.toString());
            wk.appendTag(c);
        }
        tag.setTag("workers", wk);
        return tag;
    }

    public void readFromNbt(NBTTagCompound tag) {
        this.id = UUID.fromString(tag.getString("id"));
        this.blueprintName = tag.getString("name");
        this.category = tag.getString("category");
        this.type = tag.getString("type");
        this.workType = tag.getString("workType");
        this.anchorX = tag.getIntegerWithDefault("anchorX", -1);
        this.anchorY = tag.getIntegerWithDefault("anchorY", -1);
        this.anchorZ = tag.getIntegerWithDefault("anchorZ", -1);
        this.dir = tag.getIntegerWithDefault("dir", -1);
        this.controlX = tag.getInteger("cx");
        this.controlY = tag.getInteger("cy");
        this.controlZ = tag.getInteger("cz");
        this.minX = tag.getInteger("minX");
        this.minY = tag.getInteger("minY");
        this.minZ = tag.getInteger("minZ");
        this.maxX = tag.getInteger("maxX");
        this.maxY = tag.getInteger("maxY");
        this.maxZ = tag.getInteger("maxZ");
        this.maxResidents = tag.getInteger("maxRes");
        this.maxWorkers = tag.getInteger("maxWork");
        // 坏档防御：租金会按天累加进城市金库，NaN/Infinity 一旦进来会污染余额并写回存档，
        // 且 rent>0 的常规判断挡不住 NaN。与 NpcData 的 hunger/skill/money 同一口径。
        float loadedRent = tag.hasKey("rent") ? tag.getFloat("rent") : 0.0F;
        this.rent = (Float.isNaN(loadedRent) || Float.isInfinite(loadedRent) || loadedRent < 0.0F)
                ? 0.0F : loadedRent;
        if (tag.hasKey("residents")) {
            NBTTagList res = tag.getTagList("residents");
            for (int i = 0; i < res.tagCount(); i++) {
                this.residents.add(UUID.fromString(((NBTTagCompound) res.tagAt(i)).getString("u")));
            }
        }
        if (tag.hasKey("workers")) {
            NBTTagList wk = tag.getTagList("workers");
            for (int i = 0; i < wk.tagCount(); i++) {
                this.workers.add(UUID.fromString(((NBTTagCompound) wk.tagAt(i)).getString("u")));
            }
        }
    }

    public void logPlacement() {
        // 旧存档兼容：住宅 rent 缺省 0 时按包围盒体积粗算（原版 1 格 = 0.01）。
        // 只在 register 时补一次，之后随存档持久化，不会每天重复重算。
        if (this.isResidential() && this.rent <= 0.0F) {
            int volume = Math.max(1, (this.maxX - this.minX + 1)
                    * (this.maxY - this.minY + 1) * (this.maxZ - this.minZ + 1));
            this.rent = volume * 0.01F;
        }
        SimMod.LOGGER.info("[Sim] 登记建筑 {} 类型={} 锚点({},{},{}) 居民槽={} 工人槽={} 租金={}",
                this.blueprintName, this.type, this.controlX, this.controlY, this.controlZ,
                this.maxResidents, this.maxWorkers, String.format("%.2f", this.rent));
    }
}
