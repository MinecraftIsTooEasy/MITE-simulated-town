package com.trhsy.sim.building;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.registry.SimBlocks;
import net.minecraft.Block;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 蓝图加载与解析。
 *
 * <p>蓝图以 UTF-8 文本随 jar 发布在 {@code assets/sim/buildings/} 下，
 * {@code index.txt} 每行一个相对路径（测试期只收录"1单元牢房"），
 * 解析语义 100% 照抄原版 BuildingBlueprint / JobBuilder（见 {@link Blueprint} 类注释）。</p>
 *
 * <p>1.12.2 → 1.6.4 方块名对照只列实际用到的；后续扩大蓝图清单时按需补充。
 * 不做注册表字符串查找——MITE 的注册名与 1.12.2 不一致（如 iron_bars → fenceIron），
 * 硬编码常量引用比字符串猜测可靠。</p>
 */
public final class BlueprintRegistry {

    /** 1.12.2 注册名 → MITE 1.6.4 方块常量。 */
    private static final Map<String, Block> BLOCK_MAP = new LinkedHashMap<>();
    /** 控制箱 / 地毯 / 灯箱 / 气体在 MITE 侧的对应物。 */
    private static Block controlBox;
    private static Block carpet;
    private static Block lightBox;
    private static Block special;

    /** Block → 1.12.2 注册名（反向映射，供「复制建筑」还原方块名）。 */
    private static final Map<Block, String> REVERSE = new HashMap<>();
    private static int reverseBuiltSize = -1;

    private static final List<Blueprint> BLUEPRINTS = new ArrayList<>();

    private BlueprintRegistry() {
    }

    /** 引用本 mod 的方块（由 SimBlocks 注册后调用，避免初始化顺序问题）。 */
    public static void bindModBlocks(Block controlBoxBlock, Block carpetLike, Block lightBoxBlock, Block specialBlock) {
        controlBox = controlBoxBlock;
        carpet = carpetLike;
        lightBox = lightBoxBlock;
        special = specialBlock;
        // 原版 1.12.2 蓝图里出现的 sim: 域方块名 → 本 mod 对应方块
        BLOCK_MAP.put("sim:block_control_box", controlBox);
        BLOCK_MAP.put("sim:block_light_box", lightBox);
        BLOCK_MAP.put("sim:block_composite_brick", SimBlocks.COMPOSITE_BRICK);
        BLOCK_MAP.put("sim:block_living", Block.carpet);
        BLOCK_MAP.put("sim:block_copper", Block.blockCopper);
        BLOCK_MAP.put("sim:block_mining_box", SimBlocks.MINING_BOX);
    }

    static {
        // 1.12.2 注册名 → MITE 1.6.4 方块常量（字段名全部以 R196 反编译源码 Block.java 核实）。
        // 蓝图里未在本表出现的方块名会按"空气"处理并打日志（见 decode）。
        BLOCK_MAP.put("minecraft:air", null);

        // 自然 / 基础
        BLOCK_MAP.put("minecraft:stone", Block.stone);
        BLOCK_MAP.put("minecraft:grass", Block.grass);
        BLOCK_MAP.put("minecraft:dirt", Block.dirt);
        BLOCK_MAP.put("minecraft:coarse_dirt", Block.dirt);
        BLOCK_MAP.put("minecraft:cobblestone", Block.cobblestone);
        BLOCK_MAP.put("minecraft:gravel", Block.gravel);
        BLOCK_MAP.put("minecraft:sand", Block.sand);
        BLOCK_MAP.put("minecraft:sandstone", Block.sandStone);
        BLOCK_MAP.put("minecraft:clay", Block.blockClay);
        BLOCK_MAP.put("minecraft:hardened_clay", Block.hardenedClay);
        BLOCK_MAP.put("minecraft:stained_hardened_clay", Block.stainedClay);
        BLOCK_MAP.put("minecraft:netherrack", Block.netherrack);
        BLOCK_MAP.put("minecraft:soul_sand", Block.slowSand);
        BLOCK_MAP.put("minecraft:obsidian", Block.obsidian);
        BLOCK_MAP.put("minecraft:bedrock", Block.bedrock);
        BLOCK_MAP.put("minecraft:snow", Block.blockSnow);
        BLOCK_MAP.put("minecraft:snow_layer", Block.snow);
        BLOCK_MAP.put("minecraft:glowstone", Block.glowStone);
        BLOCK_MAP.put("minecraft:cactus", Block.cactus);
        BLOCK_MAP.put("minecraft:vine", Block.vine);
        BLOCK_MAP.put("minecraft:fire", Block.fire);
        BLOCK_MAP.put("minecraft:water", Block.waterStill);
        BLOCK_MAP.put("minecraft:lava", Block.lavaStill);
        BLOCK_MAP.put("minecraft:web", Block.web);
        BLOCK_MAP.put("minecraft:sponge", Block.sponge);
        BLOCK_MAP.put("minecraft:deadbush", Block.deadBush);
        BLOCK_MAP.put("minecraft:tallgrass", Block.tallGrass);
        BLOCK_MAP.put("minecraft:sapling", Block.sapling);
        BLOCK_MAP.put("minecraft:leaves", Block.leaves);
        BLOCK_MAP.put("minecraft:log", Block.wood);
        BLOCK_MAP.put("minecraft:log2", Block.wood);
        BLOCK_MAP.put("minecraft:hay_block", Block.hay);

        // 木制品
        BLOCK_MAP.put("minecraft:planks", Block.planks);
        BLOCK_MAP.put("minecraft:wooden_slab", Block.woodSingleSlab);
        BLOCK_MAP.put("minecraft:double_wooden_slab", Block.woodDoubleSlab);
        BLOCK_MAP.put("minecraft:bookshelf", Block.bookShelf);
        BLOCK_MAP.put("minecraft:crafting_table", Block.workbench);
        BLOCK_MAP.put("minecraft:chest", Block.chest);
        BLOCK_MAP.put("minecraft:trapped_chest", Block.chestTrapped);
        BLOCK_MAP.put("minecraft:ender_chest", Block.enderChest);
        BLOCK_MAP.put("minecraft:ladder", Block.ladder);
        BLOCK_MAP.put("minecraft:wooden_door", Block.doorWood);
        BLOCK_MAP.put("minecraft:iron_door", Block.doorIron);
        BLOCK_MAP.put("minecraft:trapdoor", Block.trapdoor);
        BLOCK_MAP.put("minecraft:fence", Block.fence);
        BLOCK_MAP.put("minecraft:fence_gate", Block.fenceGate);
        BLOCK_MAP.put("minecraft:wooden_pressure_plate", Block.pressurePlatePlanks);
        BLOCK_MAP.put("minecraft:wooden_button", Block.woodenButton);
        BLOCK_MAP.put("minecraft:bed", Block.bed);
        BLOCK_MAP.put("minecraft:reeds", Block.reed);
        BLOCK_MAP.put("minecraft:wheat", Block.crops);
        BLOCK_MAP.put("minecraft:carrots", Block.carrot);
        BLOCK_MAP.put("minecraft:potatoes", Block.potato);
        BLOCK_MAP.put("minecraft:farmland", Block.tilledField);
        BLOCK_MAP.put("minecraft:melon_block", Block.melon);
        BLOCK_MAP.put("minecraft:pumpkin", Block.pumpkin);
        BLOCK_MAP.put("minecraft:lit_pumpkin", Block.pumpkinLantern);
        BLOCK_MAP.put("minecraft:pumpkin_stem", Block.pumpkinStem);
        BLOCK_MAP.put("minecraft:melon_stem", Block.melonStem);
        BLOCK_MAP.put("minecraft:waterlily", Block.waterlily);
        BLOCK_MAP.put("minecraft:red_flower", Block.plantRed);
        BLOCK_MAP.put("minecraft:yellow_flower", Block.plantYellow);
        BLOCK_MAP.put("minecraft:flower_pot", Block.flowerPot);
        BLOCK_MAP.put("minecraft:brown_mushroom", Block.mushroomBrown);
        BLOCK_MAP.put("minecraft:red_mushroom", Block.mushroomRed);
        BLOCK_MAP.put("minecraft:cake", Block.cake);

        // 石制品 / 楼梯 / 墙
        BLOCK_MAP.put("minecraft:stone_slab", Block.stoneSingleSlab);
        BLOCK_MAP.put("minecraft:double_stone_slab", Block.stoneDoubleSlab);
        BLOCK_MAP.put("minecraft:stone_stairs", Block.stairsCobblestone);
        BLOCK_MAP.put("minecraft:cobblestone_wall", Block.cobblestoneWall);
        BLOCK_MAP.put("minecraft:mossy_cobblestone", Block.cobblestoneMossy);
        BLOCK_MAP.put("minecraft:brick_block", Block.brick);
        BLOCK_MAP.put("minecraft:brick_stairs", Block.stairsBrick);
        BLOCK_MAP.put("minecraft:stonebrick", Block.stoneBrick);
        BLOCK_MAP.put("minecraft:stone_brick_stairs", Block.stairsStoneBrick);
        BLOCK_MAP.put("minecraft:sandstone_stairs", Block.stairsSandStone);
        BLOCK_MAP.put("minecraft:oak_stairs", Block.stairsWoodOak);
        BLOCK_MAP.put("minecraft:spruce_stairs", Block.stairsWoodSpruce);
        BLOCK_MAP.put("minecraft:birch_stairs", Block.stairsWoodBirch);
        BLOCK_MAP.put("minecraft:jungle_stairs", Block.stairsWoodJungle);
        BLOCK_MAP.put("minecraft:nether_brick", Block.netherBrick);
        BLOCK_MAP.put("minecraft:nether_brick_fence", Block.netherFence);
        BLOCK_MAP.put("minecraft:nether_brick_stairs", Block.stairsNetherBrick);
        BLOCK_MAP.put("minecraft:quartz_block", Block.blockNetherQuartz);
        BLOCK_MAP.put("minecraft:quartz_stairs", Block.stairsNetherQuartz);

        // 玻璃与织物
        BLOCK_MAP.put("minecraft:glass", Block.glass);
        // 原版 1.12.2 蓝图用冰做淡蓝玻璃幕墙（如世贸中心v2 9877 格）；MITE 1.6.4 BlockIce.updateTick
        // 在非结冰群系下不看光照、随机 tick 无条件融成流动水（整栋楼变水楼）。故改映 MITE 原生淡蓝玻璃；
        // 放在 minecraft:glass 之后，保证反向映射 nameOf(Block.glass) 仍返回 minecraft:glass。
        // 原版 BuildingBlueprint.isRequiredBlock():652-665 不含 Blocks.ICE，故对应 Cell 标 freeSupply=true。
        BLOCK_MAP.put("minecraft:ice", Block.glass);
        BLOCK_MAP.put("minecraft:glass_pane", Block.thinGlass);
        BLOCK_MAP.put("minecraft:iron_bars", Block.fenceIron);
        BLOCK_MAP.put("minecraft:wool", Block.cloth);
        BLOCK_MAP.put("minecraft:carpet", Block.carpet);

        // 金属 / 矿石
        BLOCK_MAP.put("minecraft:gold_block", Block.blockGold);
        BLOCK_MAP.put("minecraft:iron_block", Block.blockIron);
        BLOCK_MAP.put("minecraft:diamond_block", Block.blockDiamond);
        BLOCK_MAP.put("minecraft:emerald_block", Block.blockEmerald);
        BLOCK_MAP.put("minecraft:lapis_block", Block.blockLapis);
        BLOCK_MAP.put("minecraft:coal_block", Block.coalBlock);
        BLOCK_MAP.put("minecraft:redstone_block", Block.blockRedstone);
        BLOCK_MAP.put("minecraft:gold_ore", Block.oreGold);
        BLOCK_MAP.put("minecraft:iron_ore", Block.oreIron);
        BLOCK_MAP.put("minecraft:diamond_ore", Block.oreDiamond);
        BLOCK_MAP.put("minecraft:emerald_ore", Block.oreEmerald);
        BLOCK_MAP.put("minecraft:lapis_ore", Block.oreLapis);
        BLOCK_MAP.put("minecraft:redstone_ore", Block.oreRedstone);
        BLOCK_MAP.put("minecraft:coal_ore", Block.oreCoal);

        // 红石 / 机械
        BLOCK_MAP.put("minecraft:redstone_wire", Block.redstoneWire);
        BLOCK_MAP.put("minecraft:redstone_torch", Block.torchRedstoneIdle);
        BLOCK_MAP.put("minecraft:unlit_redstone_torch", Block.torchRedstoneIdle);
        BLOCK_MAP.put("minecraft:redstone_lamp", Block.redstoneLampIdle);
        BLOCK_MAP.put("minecraft:lit_redstone_lamp", Block.redstoneLampActive);
        BLOCK_MAP.put("minecraft:unpowered_repeater", Block.redstoneRepeaterIdle);
        BLOCK_MAP.put("minecraft:powered_repeater", Block.redstoneRepeaterActive);
        BLOCK_MAP.put("minecraft:rail", Block.rail);
        BLOCK_MAP.put("minecraft:golden_rail", Block.railPowered);
        BLOCK_MAP.put("minecraft:detector_rail", Block.railDetector);
        BLOCK_MAP.put("minecraft:lever", Block.lever);
        BLOCK_MAP.put("minecraft:stone_button", Block.stoneButton);
        BLOCK_MAP.put("minecraft:stone_pressure_plate", Block.pressurePlateStone);
        BLOCK_MAP.put("minecraft:heavy_weighted_pressure_plate", Block.pressurePlateIron);
        BLOCK_MAP.put("minecraft:light_weighted_pressure_plate", Block.pressurePlateGold);
        BLOCK_MAP.put("minecraft:noteblock", Block.music);
        BLOCK_MAP.put("minecraft:jukebox", Block.jukebox);
        BLOCK_MAP.put("minecraft:dispenser", Block.dispenser);
        BLOCK_MAP.put("minecraft:dropper", Block.dropper);
        BLOCK_MAP.put("minecraft:sticky_piston", Block.pistonStickyBase);
        BLOCK_MAP.put("minecraft:piston", Block.pistonBase);
        BLOCK_MAP.put("minecraft:piston_head", Block.pistonExtension);
        BLOCK_MAP.put("minecraft:tnt", Block.tnt);
        BLOCK_MAP.put("minecraft:anvil", Block.anvil);
        BLOCK_MAP.put("minecraft:cauldron", Block.cauldron);
        BLOCK_MAP.put("minecraft:brewing_stand", Block.brewingStand);
        BLOCK_MAP.put("minecraft:enchanting_table", Block.enchantmentTable);
        BLOCK_MAP.put("minecraft:skull", Block.skull);
        BLOCK_MAP.put("minecraft:standing_sign", Block.signPost);
        BLOCK_MAP.put("minecraft:wall_sign", Block.signWall);
        BLOCK_MAP.put("minecraft:torch", Block.torchWood);
        BLOCK_MAP.put("minecraft:furnace", Block.furnaceIdle);
        BLOCK_MAP.put("minecraft:lit_furnace", Block.furnaceBurning);

        // 1.12.2 有、1.6.4 无对应方块（按空气处理，不映射）：
        // frosted_ice / end_gateway / chain_command_block / purpur_double_slab /
        // jungle_door / monster_egg / beacon / hopper / slime_block 等。
    }

    /** 读取 index.txt 并解析全部蓝图（当前仅测试用的一栋）。 */
    public static void loadAll() {
        BLUEPRINTS.clear();
        List<String> paths = readLines("/assets/sim/buildings/index.txt");
        for (String p : paths) {
            Blueprint bp = parseResource("/assets/sim/buildings/" + p);
            if (bp != null) {
                BLUEPRINTS.add(bp);
                SimMod.LOGGER.info("[Sim] 蓝图已载入：{}（{}x{}x{}，{} 个实体方块）",
                        bp.name, bp.length, bp.width, bp.height, bp.solidCount);
            }
        }
        SimMod.LOGGER.info("[Sim] 蓝图总数 {}", BLUEPRINTS.size());
    }

    public static List<Blueprint> all() {
        return BLUEPRINTS;
    }

    /**
     * 确保蓝图已加载（客户端与服务端都会用到；重复调用无副作用）。
     *
     * <p>客户端也要加载——蓝图选择界面需要名称/尺寸/费用。</p>
     */
    public static void ensureLoaded() {
        if (!BLUEPRINTS.isEmpty()) {
            return;
        }
        bindModBlocks(SimBlocks.CONTROL_BOX, Block.carpet, SimBlocks.LIGHT_BOX, SimBlocks.SPECIAL);
        loadAll();
    }

    public static Blueprint byName(String name) {
        for (Blueprint bp : BLUEPRINTS) {
            if (bp.name.equals(name)) {
                return bp;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- 反向映射 / 运行时蓝图

    /** 构建 Block → 注册名 反向映射（BLOCK_MAP 增长时自动重建）。 */
    private static void buildReverse() {
        if (reverseBuiltSize == BLOCK_MAP.size()) {
            return;
        }
        REVERSE.clear();
        for (Map.Entry<String, Block> e : BLOCK_MAP.entrySet()) {
            if (e.getValue() != null && !REVERSE.containsKey(e.getValue())) {
                REVERSE.put(e.getValue(), e.getKey());
            }
        }
        reverseBuiltSize = BLOCK_MAP.size();
    }

    /** 由 MITE 方块反查 1.12.2 注册名；本 mod 未登记的方块返回 null（复制时按空气跳过）。 */
    public static String nameOf(Block b) {
        if (b == null) {
            return null;
        }
        buildReverse();
        return REVERSE.get(b);
    }

    /**
     * 载入运行时蓝图：读取 {@code <simDir>/blueprints} 下所有 {@code *.txt}（按子文件夹分类，扁平文件归 other），
     * 解析后并入 {@link #all()}（按名称去重，避免重复世界进入时叠加）。
     */
    public static void loadRuntime(File simDir) {
        if (simDir == null || !simDir.isDirectory()) {
            return;
        }
        File bpDir = new File(simDir, "blueprints");
        if (!bpDir.isDirectory()) {
            return;
        }
        buildReverse();
        List<File> files = new ArrayList<>();
        collectTxt(bpDir, files);
        int added = 0;
        for (File f : files) {
            Blueprint bp = parseFile(f, bpDir);
            if (bp != null && byName(bp.name) == null) {
                BLUEPRINTS.add(bp);
                added++;
            }
        }
        if (added > 0) {
            SimMod.LOGGER.info("[Sim] 运行时蓝图已载入 {} 份（来自 {}）", added, bpDir);
        }
    }

    private static void collectTxt(File dir, List<File> out) {
        File[] children = dir.listFiles();
        if (children == null) {
            return;
        }
        for (File c : children) {
            if (c.isDirectory()) {
                collectTxt(c, out);
            } else if (c.getName().endsWith(".txt")) {
                out.add(c);
            }
        }
    }

    private static Blueprint parseFile(File f, File base) {
        try {
            List<String> lines = Files.readAllLines(f.toPath(), StandardCharsets.UTF_8);
            List<String> nonEmpty = new ArrayList<>();
            for (String l : lines) {
                if (!l.isEmpty()) {
                    nonEmpty.add(l);
                }
            }
            if (nonEmpty.size() < 3) {
                SimMod.LOGGER.warn("[Sim] 运行时蓝图格式不完整，跳过：{}", f);
                return null;
            }
            String fileName = f.getName();
            String name = fileName.endsWith(".txt")
                    ? fileName.substring(0, fileName.length() - 4) : fileName;
            // 分类 = 相对 base 的第一段文件夹名（扁平文件归 other）
            String rel = base.toURI().relativize(f.toURI()).getPath();
            String cat = rel.contains("/") ? rel.substring(0, rel.indexOf('/')) : "other";
            Blueprint bp = parse(nonEmpty, name, cat);
            return bp;
        } catch (Exception e) {
            SimMod.LOGGER.error("[Sim] 运行时蓝图解析失败：{}", f, e);
            return null;
        }
    }

    // ---------------------------------------------------------------- 解析

    private static Blueprint parseResource(String path) {
        try (InputStream in = BlueprintRegistry.class.getResourceAsStream(path)) {
            if (in == null) {
                SimMod.LOGGER.warn("[Sim] 蓝图资源缺失：{}", path);
                return null;
            }
            List<String> lines = readAll(in);
            String fileName = path.substring(path.lastIndexOf('/') + 1);
            String name = fileName.endsWith(".txt")
                    ? fileName.substring(0, fileName.length() - 4) : fileName;
            // 分类 = 资源路径里 buildings/ 之后的那一段文件夹名
            // （原版 1.12.2 也是按文件夹名决定建筑类型：residential / commercial / industrial / decorative / other / special）
            String[] parts = path.split("/");
            String cat = "";
            for (int i = 0; i < parts.length - 1; i++) {
                if ("buildings".equals(parts[i])) {
                    cat = parts[i + 1];
                    break;
                }
            }
            Blueprint bp = parse(lines, name, cat);
            return bp;
        } catch (Exception e) {
            SimMod.LOGGER.error("[Sim] 蓝图解析失败：{}", path, e);
            return null;
        }
    }

    /** 分类文件夹名 → 中文显示名（与原版 6 类一一对应，未知分类回退为原名）。 */
    private static String catName(String key) {
        return switch (key) {
            case "residential" -> "住宅";
            case "commercial" -> "商业";
            case "industrial" -> "工业";
            case "decorative" -> "装饰";
            case "special" -> "特殊";
            case "other" -> "其他";
            default -> key.isEmpty() ? "未分类" : key;
        };
    }

    /** 全部分类键（按出现顺序，与 index.txt 一致）。 */
    public static List<String> categoryKeys() {
        List<String> keys = new ArrayList<>();
        for (Blueprint bp : BLUEPRINTS) {
            if (!keys.contains(bp.category)) {
                keys.add(bp.category);
            }
        }
        return keys;
    }

    /** 分类 → 该分类下的蓝图（按全局顺序）。 */
    public static Map<String, List<Blueprint>> grouped() {
        Map<String, List<Blueprint>> map = new LinkedHashMap<>();
        for (Blueprint bp : BLUEPRINTS) {
            map.computeIfAbsent(bp.category, k -> new ArrayList<>()).add(bp);
        }
        return map;
    }

    private static Blueprint parse(List<String> lines, String name, String category) {
        Blueprint bp = new Blueprint();
        bp.name = name;
        bp.category = category;
        bp.categoryName = catName(category);

        // 控制箱 meta 判定要用到 bp.name / bp.category，需在 decode 之前定好。

        // 行1：尺寸
        String[] dim = lines.get(0).trim().split("x");
        bp.length = Integer.parseInt(dim[0]);
        bp.width = Integer.parseInt(dim[1]);
        bp.height = Integer.parseInt(dim[2]);
        bp.cells = new Blueprint.Cell[bp.length * bp.width * bp.height];

        // 行2：图例
        for (String entry : lines.get(1).split(";")) {
            String[] kv = entry.split("=", 2);
            if (kv.length < 2) {
                continue;
            }
            String key = kv[0].trim();
            String value = kv[1].trim();
            switch (key) {
                case "AU":
                    bp.author = value;
                    continue;
                case "DIR":
                    bp.direction = Integer.parseInt(value);
                    continue;
                case "DESC":
                    bp.desc = value;
                    continue;
                case "JOB":
                    bp.job = value;
                    continue;
                case "FREE":
                    bp.free = "1".equals(value) || Boolean.parseBoolean(value);
                    continue;
                default:
                    break;
            }
            if (key.length() != 1) {
                continue; // JOB 等本实现暂不用的元数据
            }
            String[] bm = value.split(",");
            bp.legend.put(key, new Blueprint.Symbol(bm[0], bm.length > 1 ? Integer.parseInt(bm[1]) : 0));
        }

        // 行3+：逐层字符画，行内先 x 后 z
        int index = 0;
        for (int y = 0; y < bp.height; y++) {
            String layer = lines.get(2 + y);
            for (int z = 0; z < bp.width; z++) {
                for (int x = 0; x < bp.length; x++) {
                    int idx = z * bp.length + x;
                    // 防御：某一层行宽不足时按空气处理，避免越界崩解析（原版格式应满宽）
                    char c = idx < layer.length() ? layer.charAt(idx) : ' ';
                    Blueprint.Cell cell = decode(bp, c, x, y, z);
                    bp.cells[index++] = cell;
                    // 气体是空气状占位区，不计入"实体方块数"（否则会凭空抬高建造费用）
                    if (cell.block != null && cell.block != special) {
                        bp.solidCount++;
                    }
                }
            }
        }

        // 依赖排序：先支撑/门框，再双格伴侣，最后挂载方块（火把/梯子/活板门等）
        bp.placementOrder = SimBlockPlacer.placementOrder(bp);
        return bp;
    }

    /**
     * 控制箱 metadata：对齐原版 {@code BuildingBlueprint.java:116-135,533-550}。
     * <ul>
     *   <li>{@code container.sim.ATMs}（zh_cn=银行）→ meta 1</li>
     *   <li>{@code sim_gui_BC_Other}（其他）/ {@code sim_gui_BC_special}（特殊）→ meta 2</li>
     *   <li>其余（住宅/商业/工业/装饰）→ meta 0</li>
     * </ul>
     * 主树资源按文件夹分类（{@code assets/sim/buildings/<category>/<name>.txt}），
     * 银行判据同时兼容"分类=金融/ ATM"与"名字=银行/ATM/自动取款机"。
     */
    private static int controlBoxMeta(Blueprint bp) {
        String n = bp.name == null ? "" : bp.name;
        String cat = bp.category == null ? "" : bp.category;
        if ("银行".equals(n) || "ATM".equalsIgnoreCase(n) || "自动取款机".equals(n)
                || "atm".equalsIgnoreCase(cat) || "bank".equalsIgnoreCase(cat)) {
            return 1;
        }
        if ("other".equalsIgnoreCase(cat) || "special".equalsIgnoreCase(cat)
                || "其他".equals(n) || "特殊".equals(n)) {
            return 2;
        }
        return 0;
    }

    private static Blueprint.Cell decode(Blueprint bp, char c, int x, int y, int z) {
        // 控制箱：meta 按建筑类型（原版 BuildingBlueprint.java:116-135,533-550）
        if (c == '$') {
            bp.controlX = x;
            bp.controlY = y;
            bp.controlZ = z;
            return new Blueprint.Cell(controlBox, controlBoxMeta(bp));
        }
        // 地毯：原版 '!' 及其 UTF-8 双重编码缺陷字符（U+00C0..U+00D2 八个），meta 0~7
        // （用 Unicode 转义书写，避免源码编码问题；映射关系照抄原版 BuildingBlueprint.java:218-229）
        int carpetMeta = -1;
        if (c == '!') {
            carpetMeta = 0;
        } else if (c == 'À') {
            carpetMeta = 0;
        } else if (c == 'Æ') {
            carpetMeta = 1;
        } else if (c == 'Ç') {
            carpetMeta = 2;
        } else if (c == 'È') {
            carpetMeta = 3;
        } else if (c == 'Ì') {
            carpetMeta = 4;
        } else if (c == 'Í') {
            carpetMeta = 5;
        } else if (c == 'Ñ') {
            carpetMeta = 6;
        } else if (c == 'Ò') {
            carpetMeta = 7;
        }
        if (carpetMeta >= 0) {
            return new Blueprint.Cell(carpet, carpetMeta);
        }
        // 灯箱
        if (c == '*') {
            return new Blueprint.Cell(lightBox, 0);
        }
        if (c == '+') {
            return new Blueprint.Cell(lightBox, 3);
        }
        if (c == '-') {
            return new Blueprint.Cell(lightBox, 5);
        }
        // 原版 BlockSpecial（气体）：落成一个气体方块（不可见 / 无碰撞占位），不再按空气处理
        if (c >= '0' && c <= '9') {
            return new Blueprint.Cell(special, 0);
        }
        // 图例
        Blueprint.Symbol sym = bp.legend.get(String.valueOf(c));
        if (sym != null) {
            Block b = BLOCK_MAP.get(sym.blockName);
            if (b == null && !"minecraft:air".equals(sym.blockName)) {
                SimMod.LOGGER.warn("[Sim] 未登记的 1.12.2 方块名 {}，按空气处理", sym.blockName);
            }
            if (b == Block.bed) {
                bp.bedCount++;
            }
            return new Blueprint.Cell(b, sym.meta, "minecraft:ice".equals(sym.blockName));
        }
        // 未知字符 → 空气（原版行为一致）
        return new Blueprint.Cell(null, 0);
    }

    // ---------------------------------------------------------------- IO

    private static List<String> readAll(InputStream in) {
        List<String> lines = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (!line.isEmpty()) {
                    lines.add(line);
                }
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return lines;
    }

    private static List<String> readLines(String path) {
        try (InputStream in = BlueprintRegistry.class.getResourceAsStream(path)) {
            return in != null ? readAll(in) : new ArrayList<String>();
        } catch (Exception e) {
            return new ArrayList<String>();
        }
    }
}
