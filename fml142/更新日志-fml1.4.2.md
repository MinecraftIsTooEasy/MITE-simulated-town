# 模拟城市移植 · fml1.4.2 树更新日志

本文件只记录 **fml142 子项目**的变更。主树（FML 3.4.2 + RIC）的变更见仓库根目录 `../模拟城市移植更新日志.md`。

> fml142 树与主树功能代码同源（差异仅 loader 胶水层），两树同步迭代；本日志记录 fml142 特有的坑与差异，同步落地的功能在条目内标注"与主树同步"。

---

## 2026-11-08 · 第九轮：市民头顶信息 / 工作闭环同步（与主树同源）

> 需求：市民名与状态不显示在头顶、工作机制玩不到；核实原版源码后补全。
> 完整源码依据、主树改动清单与逐条文案对齐表见根目录 `../模拟城市移植更新日志.md`「第九轮」；
> 本条只记 fml142 侧的同步内容与半混淆环境特有的坑。

### 一、同步进 fml142 的文件

- 新增 `npc/SimNpcText.java`、`npc/SimNpcLifecycle.java`（由主树复制、CRLF→LF 归一）。
- `entity/EntityNpc.java`：插入 `DW_STATUS..DW_MATURITY` 常量、`entityInit()` 注册、
  `syncDisplayFrom(NpcData)`、`display*` getter、`onSendToClient()` 服务端分支（510 行）。
- `npc/NpcData.java`：同步为 1201→1218 行；**保留 fml142 专有的 `d()`**，
  并保留 `getState()` 别名供 `SimShop.workersOnDuty()` 等主树同名业务类调用。
- `npc/SimShop.java`：工厂增加「工人在岗」门槛、工资 / 技能 / 产出倍率结算。
- `data/SimSaveScheduler.java`：日界挂 `SimNpcLifecycle.onNewDay(world, day)`。
- `command/SimCommandHandler.java`：`/sim npcs` 增强。
- `client/RenderNpc.java`：**重写**，60 → 215 行（原版式 3/2/6 行 billboard 文字）。
- 末轮源码复核再同步 `npc/NpcState.java`、`npc/SimNpcText.java`、`npc/SimShopRegistry.java`、
  `npc/NpcData.java`、`npc/SimNpcLifecycle.java`（状态 / 职业 / 饥饿文案对齐 + 挨饿掉血与全服警告）。

### 二、fml142 半混淆渲染 API（javap 实证，编译一次通过）

```
bgu.a(Entity,double,double,double,float,float)  = doRender（public，可覆写）
bgm.a()                                          = getFontRendererFromRenderManager
avi.a(String)                                    = getStringWidth
avi.a(String,int,int,int)                        = drawString
bgl.a（静态单例）.j / .k                         = playerViewY / playerViewX
Minecraft.w().h                                  = thePlayer（ClientPlayer）
```

### 三、两个新踩的坑（重要）

1. ⚠⚠ **`bgm` 中同名不同描述符字段冲突**：javap 同时列出
   `protected net.minecraft.bgl b;`（RenderManager）与包级私有 `float[] b;`。
   Java 源码写 `this.b.j` 无法消歧，编译器选到 `float[] b` 并报
   `错误: b在bgm中不是公共的; 无法从外部程序包中对其进行访问` +
   `找不到符号 变量 j 位置: 类型为float[]的变量 b`（连同 GL11 共 30 个错误）。
   **修法**：改用 `net.minecraft.bgl.a`（RenderManager 静态单例，static init 中
   `new bgl(); putstatic a`），完全绕开字段；`SimClientEvent.registerNpcRenderer()`
   原本已按「字段类型 == bgl」反射补 `setRenderManager`，`bgm.a()` 仍可用。

2. ⚠ **编译期缺 LWJGL**：`mite-mcp.jar` 的字节码自己引用 `org/lwjgl/opengl/GL11`，但
   `build.gradle` 只依赖 `mite-mcp.jar` + `FishModLoader-v1.4.2.jar`，写 GL11 直接
   `程序包org.lwjgl.opengl不存在`。
   **修法**：从 `D:\MITE-SIM\.minecraft\libraries\org\lwjgl\lwjgl\lwjgl\2.9.0\` 复制
   `lwjgl-2.9.0.jar` 到 `fml142/libs/`，`build.gradle` 加 `compileOnly files('libs/lwjgl-2.9.0.jar')`。
   运行时由启动器提供，**绝不打进产出 jar**（已校验 jar 内无 lwjgl 条目）。

3. 其他差异：fml142 没有可直接引用的 `Tessellator`（只有 `TessellatorMITE`），
   故不画主树那层 0.25 半透明黑底——原版本来就是 `setColorRGBA_F(0,0,0,0)` 全透明，反而更贴近原版；
   距离优先 `npc.getDistanceToEntity(Minecraft.w().h)`，单例未就绪退回渲染相对坐标。

### 四、产物

- `[模拟城市]simulated-town-1.1.0-fml1.4.2.jar`：**751 entries / testzip OK /
  MD5 `15770801d9c342869911df3204be8e44`**；`build/libs` 与 `D:\MITF R16e 客户端`、
  `D:\MITE-SIM` 三端 MD5 一致，三 mods 各仅 1 个 sim jar。
- 备份 `sim_backup/simulated-town-20261108_133001.jar`（两端同名）。`mod_version` 未升。
- 上一次本树产物 `956a59ff9ee6c308fc24d9643b97d94f`（749 entries）为第八轮。

### 五、待实机复测

头顶 6/2/3 行显示与 billboard、状态/职业文案随工作变化、工厂必须工人在岗、
跨日饥饿与挨饿警告、`/sim npcs`；以及早前累积的死区块、建筑补料续建、锡系、入住。

---

## 2026-11-08 · 掉落物渲染崩溃修复 + 建筑盒 UI 按原版骨架重写（1.1.0-fml1.4.2）

> 实机反馈：①建筑时崩在 `RenderBlocks.setRenderBoundsForNonStandardFormBlock`，掉落物是「地毯 x 1」；
> ②建筑盒的流程与 UI 仍不像原版 sim。

### 一、崩溃根因：`RenderBlocks.minecraftRB` 为 null（字节码实证）

```
java.lang.NullPointerException
  at net.minecraft.bfr.setRenderBoundsForNonStandardFormBlock(RenderBlocks.java:379)
  at net.minecraft.bfr.a(RenderBlocks.java:9328)     // renderBlockAsItem(Block,int,float)
  at net.minecraft.bgw.a(RenderItem.java:149)        // RenderItem 渲染掉落方块
  at net.minecraft.bgw.a(RenderItem.java:620)
  Entity Name: EntityItem: 地毯 x 1 / 床 x 1
```

**只有非标准形态方块的掉落物会崩**：地毯、床这类走 `setRenderBoundsForNonStandardFormBlock`
（内部读 `this.minecraftRB.gameSettings.ambientOcclusion`），普通整方块走
`setRenderBoundsForStandardFormBlock`（完全不碰该字段）—— 这正是「平时不崩、偶尔崩一次」的原因。

**行号定位**（`javap -l` 的 LineNumberTable）：

```
line 372:8  373:21  374:34  375:47  376:60  377:73  379:86  380:163
```

379 行 = pc 86 起的那段：

```
86: aload_0
88: getfield bfr.o:Latv        // minecraftRB
91: getfield atv.u:Laul        // gameSettings
94: getfield aul.k:I           // ambientOcclusion
```

NPE 只可能落在 pc 88（`o` 为 null）或 pc 91（`o.u` 为 null）。排除 `block` 为 null：
`block.minX[]` 的读取在 372~377 行（pc 8~85），与 379 无关。

**`o` 为什么会是 null**：

- `RenderItem`（运行时 `net.minecraft.bgw`）构造器里 `this.i = new bfr()` —— 渲染器自己 new 了一个 RenderBlocks；
- `bfr` 的两个构造器（`bfr()` 与 `bfr(IBlockAccess)`）都执行 `this.o = atv.w()`，
  而 `atv.w()` 整个方法体只有 `getstatic atv.O; areturn`；
- `o` 是 `private final`，构造之后没有任何代码再写它 ⇒ **创建那一刻 `atv.O` 若还是 null，就永久 null**。

**目标类必须写 `net.minecraft.bfr`**（FML v1.4.2 自带映射表，`FishModLoader-v1.4.2.jar` 实证）：

```
class.mapping:  bfr : net/minecraft/bfr        ← 类名不变，只加包前缀
                aqz : net/minecraft/Block      ← Block 被 remap 成可读名
                atv : net/minecraft/Minecraft
                aul : net/minecraft/aul        ← GameSettings 类名同样不变
field.mapping:  bfr.oLatv; : net/minecraft/bfr.o   ← 字段名 o、类型 atv 都不变
```

所以运行时真实类名就是 `net.minecraft.bfr`（与崩溃栈一致）；写 `@Mixin(RenderBlocks.class)`
在 `remap=false` 的本环境下找不到目标。字段也不能 `@Shadow`（描述符 `Latv;` 与 `Minecraft` 不符），
一律走反射。

### 二、修复实现

| 文件 | 作用 |
|---|---|
| `util/SimRenderBlocksPatch.java` | 反射：按名 `o` 找字段 → `o.getType()` 拿 `atv` 的 Class（**不硬编码任何 deobf 名**）→ 在该 Class 上找「静态 + 类型等于自身」的字段（即 `public static atv O`）→ 把 null 的 `o` 写回。Java 8 的 `Field.set` 可改实例 final；失败退 `sun.misc.Unsafe.putObject`。 |
| `mixin/SimRenderBlocksNullMcMixin.java` | `@Mixin(targets = "net.minecraft.bfr", remap = false)`，在 `setRenderBoundsForNonStandardFormBlock` / `XXXsetRenderBoundsFromBlock` / `overrideBlockBounds` 三个读 `minecraftRB` 的方法 HEAD 各注入一次。`require = 0`，方法名对不上就静默跳过（宁可少修，不能起不来）。 |

JIT 安全性：JDK 8 默认 `-XX:-TrustFinalNonStaticFields`，实例 final 字段不会被折叠成常量，
写入后原方法体内的 `getfield bfr.o` 能读到新值。

**验证点**：启动日志出现
`Mixing SimRenderBlocksNullMcMixin from SimulatedTown into net.minecraft.bfr`
→ 注入成功；首次修复时会打
`[Sim] 已修正 RenderBlocks.minecraftRB（null → net.minecraft.Minecraft@…）`。
按 `grep -c "Mixing SimRenderBlocksNullMcMixin"` 与 `grep "已修正 RenderBlocks"` 各查一次即可。

### 三、建筑盒 UI 按原版骨架重写（`client/gui/GuiBlueprintList.java`，421 → 590 行）

原版实测结构（`/tmp/simdec/com/trhsy/sim/gui/block/GuiBlockConstructorBlock.java`，994 行）：

| 原版页 | 内容 | 本实现 |
|---|---|---|
| page 0 主页 | Done(2,12,50,20) / Choose building(g/2-60,150) / Hire(g/2-180,150) / Fire(g/2+60,150) / Show Employees(g/2+60,170) | `PAGE_HOME`：关闭 / 选择建筑 / 雇佣建筑师 / 取消指派 / 市民名录，位置照抄 |
| page 1 分类 | 住宅·商业·工业·其它 四个 100 宽按钮在 y=150，特殊·装饰 两个在 y=180 | `PAGE_CATEGORY`：同样的 4+2 两行排布，按钮带该类蓝图数量 |
| page 4..10 列表 | 每栋占 4 行 120×20（名字 / 长宽高 / 费用 / 作者），起点 (10,60)，放不下 `x=10, y+=71`；左右翻页 501(5,h-20) / 500(w-80,h-20) | `PAGE_LIST`：卡片 120×71，名字做成按钮、下面三行用文字画（尺寸 / `¥费用` / 作者），左右翻页按钮位置与原版一致 |
| page 11 预览 | Go Back / Preview / requirements -> | 未做 3D 预览，信息并入材料页 |
| page 12 需求 | Go Back / Build it | `PAGE_REQUIRE`：左材料清单（分页）、右建筑师/费用/占地/锚点，底部 返回 / **建造** |
| page 2 雇人 | 失业市民 110×20 网格，底部 Cancel/OK | `PAGE_HIRE`：候选市民网格，点名字即指派，底部 取消指派 / 确定 |

**与原版的两处有意差异**：①原版把已雇建筑师存进建筑箱 TileEntity（关界面再开仍在），
本模组建筑盒没有该字段，建筑师随建造包一次性提交，关界面即重置；
②原版有 3D 预览与整地（Terraform），本实现未做预览渲染。

**产物**：`[模拟城市]simulated-town-1.1.0-fml1.4.2.jar` MD5 **`956a59ff9ee6c308fc24d9643b97d94f`**
（749 entries、testzip OK、BUILD / MITF R16e / MITE-SIM 三处一致、三个 mods 各 1 个 sim jar）；
旧 jar 备份 `sim_backup/simulated-town-20261108_112820.jar`（= 上一版）。`mod_version` 未升。

---

## 2026-11-07 · 锡系贴图改用材质包换色（1.1.0-fml1.4.2）

> 反馈：锡锁链 / 锡币是**纯自绘**、锁链甲与锡砧用的是 vanilla 底稿，与 MITE 官方素材画风不一致。
> 指正：E 盘 `MITE Resource Pack 1.6.4` 里各类贴图都有，找原贴图换色即可。

### 一、材质包实证（`E:/MITE Resource Pack 1.6.4`）

目录里**已有**这次需要的全部底稿，之前只查了运行 jar（jar 内确实没有 `textures/items/coins/`，但材质包有）：

| 类型 | 材质包路径 |
|---|---|
| 锁链 | `items/chains/{copper,silver,iron,gold,ancient_metal,adamantium,mithril,rusted_iron}.png` |
| 金属币 | `items/coins/{copper,silver,iron,gold,ancient_metal,adamantium,mithril}.png` |
| 锁链甲图标 | `items/armor/<metal>_chainmail_{helmet,chestplate,leggings,boots}.png` |
| 护甲模型层 | `models/armor/<metal>_chainmail_layer_{1,2}.png`（+ 非锁链 `<metal>_layer_*`） |
| 砧 | `blocks/anvil/<metal>/{base,top_damaged_0..2}.png` |
| 工具 / 锭 / 粒 / 方块 / 矿 | `items/tools/<metal>_*`、`items/ingots|nuggets/<metal>.png`、`blocks/<metal>_{block,ore}.png` |

**各金属是同一张亮度结构图 × 该金属基色**（实测，2026-11-07）：

- `copper` 与 `silver` 的 alpha 掩码**逐像素完全相同**（chains / coins / armor / layer / anvil 五类全过）；
- 独特色数完全相同：chains 73、coins 7、锁链甲 8~10、layer1 67、anvil 27；
- 逐像素亮度比近似常数：layer1 铜/银 = 0.542 ± 0.024，anvil = 0.543 ± 0.009。

⇒ MITE 官方金属之间的差异**就是乘性换色**，因此模组只需对 `silver` 乘一个系数，即与官方同构。

### 二、锡的换色参数

```python
TIN_SCALE = 0.74                     # 银 #C0C0C0(192) → 142 亮度档
TIN_TINT  = (0.96, 1.00, 1.07)       # 冷偏：R −4%、B +7%
# 192*0.74 = 142 → (136, 142, 152) = #888E98
```

- 结果基色 `#888E98`：**比铁（`#989898`）更暗**、B 比 R 高 15~22，是哑光锡灰。
  （第一版取 `0.88` 得 `#A4A9B3`，用户实看反馈「仍偏银亮」→ 压到 0.74。）
- 12 张全部走同一条 `tint()`（纯乘法，alpha 原样保留），**零手绘像素**。
- 锡砧三档磨损由底稿继承：独特色数与平均色随档位变化见 `_tin_showcase/v2.html` 实测表。

### 三、改动文件

- `fml142/_gen_tin_textures.py` 重写：删除 `gen_chain()` / `gen_coin()` 自绘函数与 `recolor()` 亮度重映射，
  改为统一 `tint(src, TIN_SCALE, TIN_TINT)`；底稿常量 `PACK` 指向材质包（可用环境变量 `MITE_PACK` 覆盖）。
- 输出 12 张（路径不变，游戏侧无需改代码）：`items/chains/tin.png`、`items/coins/tin.png`、
  `items/armor/tin_chainmail_*.png`×4、`models/armor/tin_chainmail_layer_*.png`×2、`blocks/anvil/tin/*.png`×4。
- 展示页 `_tin_showcase/index.html` + `collect.py`（铜/银/锡三列同结构对照 + 亮度色值实测表）。

**产物**：`[模拟城市]simulated-town-1.1.0-fml1.4.2.jar` MD5 **`f5f221c381be3cfdf25fa65efc90f81d`**（746 entries、testzip OK、双端三处一致、两 mods 各 1 个 sim jar、12 张贴图与磁盘逐字节 match）；旧 jar 备份 `sim_backup/simulated-town-20261107_221632.jar`（= 上一版 `df8ad7da…`，银 ×0.88 那一版）。

### 四、同一轮的两项附带工作

1. **主树同步**：`src/`（FML 3.4.2 + RIC）补齐同批内容 —— 新增 `block/BlockTinAnvil.java`，`SimItems` 加 5 个字段/子类/注册，`SimBlocks` 加 `TIN_ANVIL`（物品形态必须手动 `new ItemAnvilBlock(...)`，`registerItemBlock` 只造普通 `ItemBlock` 会丢磨损 metadata），`SimRecipes` 加 6+10 条配方，三语各 +10 条翻译。主树编译期砧物品类名是 **`ItemAnvilBlock`**（源文件名），fml142 运行期是 `ItemAnvil`（半混淆运行时名），写混直接"找不到符号"。资源域也不同：主树放 `assets/sim/`，砧 4 张**双域**各放一份（`BlockAnvil.registerIcons` 硬编码 `"anvil/"+name+"/base"` 无域前缀）。详见根目录 `../模拟城市移植更新日志.md` 第七轮。
2. **锡砧修复等级限制核实**：MITE 的等级限制在 `ContainerRepair`（混淆类 `va`）—— `item.getMaterialForRepairs().durability > anvil.getMetalType().durability` 时 `repair_fail_condition = 2`（`javap -c` 实证，`onUpdate()` 里两处，偏移 135-176 / 241-284）。锡砧传的是 `SimMaterials.TIN`（4.5、`setMetal(true)`）⇒ **自动生效、无需代码**：能修燧石/黑曜石/锈铁/铜/银/金/锡，不能修铁 8.0 及以上。边界是 `>` 故锡砧能修锡装备。顺带纠正：`EnumEquipmentMaterial` 实测**铁 = 8.0、远古 = 16.0**（旧注释「全是 4.0」是错的），`MaterialTin` / `BlockTinWorkbench` 的注释已改，并订正「锡工作台能做铁装备」这一错误结论 —— 实际做不了。

**待办**：其余 24 张早期锡贴图（工具 12、普通护甲 4、模型层 2、锭/粒/块 3、锡矿、工作台 2、锡矿）同样是早前自绘，材质包均有对应 silver 底稿，可按同一 `tint()` 统一；矿石类需保留石头底色，要单独的「金属像素掩码」处理。

---

## 2026-11-07 · 锡币（1.1.0-fml1.4.2）

> 需求：给锡加一种「金属币」，继承 MITE 的 `ItemCoin`；MITE **没有原生铁币**，等级要自行按 R196 源码推算。

### 一、R196 实证（源码实读，不是推测）

`ItemCoin.java`（R196 原样）：

```java
public ItemCoin(int id, Material material) {
   super(id, material, "coins/" + material.name);   // 贴图 coins/<材质名>
   this.setMaxStackSize(64);
   this.setCraftingDifficultyAsComponent(25.0F);
   this.setCreativeTab(CreativeModeTab.tabMisc);
}
public int getExperienceValue() {                   // 面值 = 合成时扣的经验
   ... ancient_metal 500 / mithril 2500 / adamantium 10000
   ... copper ? 5 : (silver ? 25 : (gold ? 100 : 0))
}
public Item getNuggetPeer() { ... 同上 if 链 ... }
```

- 六种币在 `Item.java:712-714 / 761-763`，全是 `new ItemCoin(id, Material.X)`，无子类。
- 配方在 `RecipesMITE.java:387-397`：`j 枚币 → j 个粒`（j=1..9）+ `1 个粒 → 1 枚币`，**粒:币 = 1:1**（不是 9:1）。
- 经验门槛在 `SlotCrafting.java:160-165`（经验不够不能合成）、扣除在 `ItemCoin.onCreated`（`addExperience(-value)`）。
- **铁无币**：`Item.java` 有 `ironNugget`(702) 但**没有** `coinIron`；`getExperienceValue()` 对铁落到 `else` 返回 **0** ⇒ 即使硬造铁币也是「免费币」。

### 二、面值推算（11）

ITF 面对同样问题（新金属无原生币）的做法，反编译 `net.oilcake.mitelros.mixins.item.ItemCoinMixin`：

| ITF 金属 | durability | 币面值 | 与 R196 阶梯的关系 |
|---|---|---|---|
| 镍 nickel | 8.0 | **50** | = √(25 × 100)，银与金的几何中点 |
| 钨 tungsten | 128.0 | **5000** | = √(2500 × 10000)，秘银与精金的几何中点 |

两点都精确命中几何中点 ⇒ ITF 的插入规则 = **取相邻两档的几何中点**。

锡的落位：durability **4.5**、quality **excellent**（与铜/银同档，低于金 superb），是贱金属；
币价按「金属贵贱」而非「工具强度」排（反证：ITF 镍强度 8.0 > 金 4.0，币价却 50 < 金 100）。
锡紧贴铜之上、银之下 ⇒ √(5 × 25) = 11.18 → **11**。

最终阶梯（单调无空档）：

```
铜 5 < 锡 11 < 银 25 < 镍 50(ITF) < 金 100 < 远古 500 < 秘银 2500 < 钨 5000(ITF) < 精金 10000
```

**不造铁币**：R196 没有；ITF 也把镍放在银与金之间而非铁档。若按 √(100×500)≈224 造铁币会高于金币，破坏单调性。

### 三、改动

- `item/SimItems.java`：新增 `TIN_COIN`（`new TinItemCoin(id(), TIN)`）+ 内部子类 `TinItemCoin`，覆写
  - `getExperienceValue()` → `11`（否则基类对锡返回 0 ⇒ 白嫖）
  - `getNuggetPeer()` → `TIN_NUGGET`（否则基类返回 null ⇒ 注册配方时 `ItemStack(null)` NPE）
- `recipe/SimRecipes.java`：照抄 R196 币循环——`j 枚币 → j 粒`（j=1..9）+ `1 粒 → 1 币`，共 10 条无序。
- 语言：`item.tinCoin.name` = 锡币 / 錫幣 / Tin Coin（三个 `.lang` + `SimLang` 三语硬编码兜底）。
- 纹理：`assets/minecraft/textures/items/coins/tin.png`（16×16，`_gen_tin_textures.py` 的 `gen_coin()` 自绘：
  外圈凸缘 + 内圈铸印 + 左上高光，锡色阶 `RAMP_BLOCK`）。

> **踩坑**：MITE 本体**没有** `textures/items/coins/` 目录——游戏 jar、MITF 客户端、MITE-SIM 实例三处全查过，
> 只有 ITF 给镍/钨补了两张（且是 Adam7 交错调色板 PNG）。所以锡币没有可换色的原生底稿，只能自绘。

### 四、产物

- `[模拟城市]simulated-town-1.1.0-fml1.4.2.jar`｜**746 entries**｜`testzip()` OK｜MD5 `c86c97505f2f01a2b7ebc91fea4308b1`
- 构建 + `D:\MITF R16e 客户端` + `D:\MITE-SIM` 三处一致，两 mods 各 1 个 sim jar。`mod_version` 未升。

---

## 2026-11-07 · 锡系补齐：锡锁链 / 锡锁链护甲 / 锡砧（1.1.0-fml1.4.2）

> 需求：给「锡」这个过渡金属补齐 MITE 的**新物品类型**——锡全套锁链装备、锡锁链、锡砧等，定位必须仍是「铜银金 → 铁」之间。参考对象是 ITF（MITE-ITF R16e）的钨钢：它同样是全新金属、同样配了 chain/chainmail/anvil 这些类型。

### 一、先核 R196 源码（不猜，全部有出处）

- **锁链** `ItemChain.java`：`protected ItemChain(int, Material)`，纹理 `chains/<material.name>`，`maxStackSize 8`。
  原版八种：`Item.java:537-544`（chainCopper/Silver/Gold/Iron/Mithril/Adamantium/RustedIron/AncientMetal）。**没有锡，因为 MITE 本身没有锡。**
- **锁链护甲** `ItemArmor.java:23` 构造器第 4 参 `is_chain_mail`；纹理自动拼 `armor/<material>_chainmail_<type>`。
  `getMultipliedDurability()` 里**锁链不 ×2**；`getMaterialProtection()` 末尾 `if (is_chain_mail) protection -= 2`。
- **砧** `BlockAnvil.java:13` 本来就带材质参数：`protected BlockAnvil(int, Material metal_type)`，纹理动态拼 `anvil/<metal_type.name>/base` 与 `top_damaged_{0,1,2}`。
  MITE 六种砧（`Block.java:869-954`）全是 `new BlockAnvil(id, Material.X)`，**没有任何额外分支**。
- **配方**：`RecipesMITE.java:14-27` 粒→锁链（`" ? ","? ?"," ? "`）；`61-70` 锁链→4 粒；`266-276` 砧 = `"III"/" i "/"iii"`（金属块 + 金属锭）；`RecipesArmor.java:6-30` 四件套形状。

### 二、关键数值纠正（旧文档写错，以此为准）

`EnumEquipmentMaterial` 真实阶梯：**铁 = 8.0，不是 4.0**。

| | 铜/银/金 | **锡** | 铁 | 远古金属 |
|---|---|---|---|---|
| material.durability | 4.0 | **4.5** | 8.0 | 16.0 |
| 锁链护甲保护 | 5 (7-2) | **5** | 6 (8-2) | 6 |
| 锁链盔耐久 | 20 | **22** | 40 | 80 |
| 砧耐久 (1600×31×d) | 198,400 | **223,200** | 396,800 | 793,600 |

全部落在铜与铁之间，过渡定位成立，**无需任何覆写**（数值全部由父类从材质推导）。

### 三、改动清单

| 文件 | 改动 |
|---|---|
| `block/BlockTinAnvil.java` | 新增，`extends BlockAnvil`；`setStepSound` 是 protected（javap 实证）**必须挪进子类构造** |
| `item/SimItems.java` | 新增 `TIN_CHAIN` + 四件 `is_chain_mail=true` 护甲 + 5 个内部子类（父类构造器 protected） |
| `registry/SimBlocks.java` | 新增 `TIN_ANVIL`（blockID 1793），物品形态用 **`ItemAnvil`**（见坑） |
| `mixin/ItemArmorProtectionMixin.java` | 锁链复现原版 `-2`：锡板甲 7 / 锡锁链 5 |
| `recipe/SimRecipes.java` | 锁链 1 条 + 反向 1 条 + 锁链护甲 4 条 + 锡砧 1 条 |
| 三份 `.lang` + `SimLang.java` | `tinChain` / `tinChain*` / `tinAnvil`（三档磨损子键） |
| `_gen_tin_textures.py` | 新增纹理生成器（纯 Python PNG 编解码，本机无 pillow） |

### 四、踩到的两个坑

1. **`ItemAnvilBlock` 在运行时叫 `net.minecraft.ItemAnvil`**。R196 反编译源文件名为 `ItemAnvilBlock.java`，但类声明与 jar 内实际都是 `ItemAnvil`（`javap` 实证：`public class net.minecraft.ItemAnvil extends net.minecraft.ItemMultiTexture`）。按源码名写 `import net.minecraft.ItemAnvilBlock` 直接编译失败。
2. **`Block.setStepSound` 是 protected**。`Block.java:869` 那批金属砧写在 `Block` 类内部所以调得动，模组在外部调用编译不过 → 必须挪进 `BlockTinAnvil` 构造器。

### 五、ID 冲突实证

- ITF 用 `Constant.nextBlockID`（起始 **384**，36 个方块 → 384–419）、`nextItemID`（起始 **1284**，226 个物品 → 1284–1509）。
- 本模组方块 1780–1793 → itemID 1524–1537，**与 ITF 留了 27 个 ID 余量**，双端都不会互相覆盖。

### 六、产物

- `[模拟城市]simulated-town-1.1.0-fml1.4.2.jar`｜**743 entries**｜`testzip()` OK｜MD5 **`a394652d3b8155404e4e8cae3d55b1a9`**
- 构建产物 + `D:\MITF R16e 客户端`(有 ITF) + `D:\MITE-SIM`(无 ITF) 三处一致，两 mods 各仅 1 个 sim jar。
- 旧 jar 备份 `sim_backup/simulated-town-20261107_213020.jar`。`mod_version` 未升（待实机复测）。

### 七、待实机复测

1. 4 锡粒 → 锡锁链；锁链 → 4 锡粒（双向）。
2. 锁链合四件套，穿上后护甲值应显示为锡锁链档（比铁锁链低 1）。
3. 锡块×3 + 锡锭×6 → 锡砧；放下后右键能开原版砧 GUI；三档磨损贴图正常（`anvil/tin/*`）。
4. 创造页：锁链在材料页、护甲在战斗页、砧在装饰方块页。

---

## 2026-11-07 · 缺料提示只报一次 / 建筑流程缺建筑师与确认页 / 市民不入住（1.1.0-fml1.4.2）

> 玩家反馈三件事：①缺料只在料刚用完时报一次，之后补料只能靠猜要补什么，体验极差；②建筑流程缺了原版 sim 的关键步骤（选分类→选建筑→**选市民当建筑师**→确认页看材料/建筑师/费用/坐标），且建筑是瞬间完成、没有职业等级影响速度；③市民始终不入住住房，导致无家可归、人口无法增长。

### 一、缺料提示（重写 `BuildJob` 缺料分支）

- 旧实现 `reportedShortfall` 一旦置 true 就不再重报（"同一段缺料只提示一次"），且提示里**不含**"还缺什么、缺多少"。
- 新增 `BuildingPlacer.remainingNeeds(bp, nextIndex)`：按**剩余格子**聚合需求（item+meta → 数量），跳过模组方块/控制箱/气体/空气。
- 新增 `BuildingPlacer.shortfalls(...)`：**剩余需求 − 附近箱子现有存量** = 真实缺口；`describeShortfalls` 折叠成一行（最多 5 项 + "等 N 种"）。
- `BuildJob.reportShortfall`：缺口集合变化 → **立即重报**；持续缺料 → 每 10 秒重复提醒（`SHORTFALL_REMIND_TICKS=200`），既不刷屏也不静默；一旦有进展（补料生效）即清空缺口签名 ⇒ **下次再缺料立刻重报**（满足"每次消耗完、且仍需要该材料都报一次"）。
- 提示内直接写进度（已放/总块数）与缺口清单，并同步 `[Sim] 缺料暂停：…缺口 …` 到服务端日志，便于事后排查。
- 新增 `consumeFor(...)`：**变体容错** —— 先按 `itemID+meta` 精确取，不足且是木板/原木/羊毛时再按同 `itemID` 任意 meta 补齐（1.12.2 蓝图的 meta 与 MITE 1.6.4 变体并不一一对应，旧严格匹配会让"整箱橡木木板"永远判缺料）。

### 二、建筑流程（`BlockConstructorBox` / `GuiBlueprintList` / `S2COpenBlueprintGui` / `C2SBuildBlueprint`）

- 流程改为与原版一致：**右键建筑盒 → 分类 → 选建筑 → 确认页（材料清单 / 建筑师 / 费用 / 占地坐标）→ 选建筑师 → 开始建造**。
- `S2COpenBlueprintGui` 新增随包下发**建筑师候选名单**（`uuid|姓名|熟练度`，服务端按熟练度降序、只含存活成年市民）。
- `C2SBuildBlueprint` 新增 `builderId` 字段；服务端重校验（不存在/已死亡/已在别的工地 → 拒绝）。
- 确认页显示：该蓝图完整材料清单（分页）、当前建筑师与其等级、`costOf(bp)` 费用、尺寸与锚点坐标；不再"点一下立刻开建"。

### 三、建筑师与建造速度（`BuildJob` / `NpcData`）

- `BuildJob` 记录 `builderId/builderName`，每 tick 放置预算 `BUDGET_BASE(2) + 等级×2`（等级 0~5 由 `skillBuilding/20` 换算，即 2~12 块/tick）；无建筑师按 6 块/tick。建筑不再瞬间完成。
- 等级职称：学徒 / 工匠 / 熟练工匠 / 资深建筑师 / 建筑师 / 大师建筑师（`BuildJob.levelOf/levelTitle`）。
- `NpcData` 新增工地派遣 `buildSiteX/Y/Z`（持久化键 `bsx/bsy/bsz`）：白天建筑师走向工地待命（`GOING_WORK`→`WORKING`），夜里照常回家；`BuildJob.completeBuilding` 完工时 `growSkillForWork(2, +2)` 并解除派遣；`BuildJobManager` 每 5 秒清理"无对应任务却挂着工地"的孤儿派遣。
- 起始时同一市民不能同时负责两个工地（`start()` 校验）。

### 四、市民不入住（新增 `SimHousing` + `BuildingManager.register` 兜底）

- 根因一：入住只发生在 `NpcData.onMinute()`（现实 60 秒一次，且要求实体已加载），住宅刚落成时毫无动静。
- 根因二：旧存档/旧版本的住宅 `maxResidents` 可能为 0，`hasFreeResidentSlot()` 永远 false ⇒ `getEmptyHome()` 永远 null，表现为"住宅造好了也不住人"。
- 修复：`BuildingManager.register` 就地修正 `isResidential() && maxResidents<=0 → 1`；新增 `SimHousing.fillVacancies`，**住宅落成时立即**把无家可归的成年市民安排入住并提示玩家，`SimSaveScheduler` 每 5 秒兜底扫一次；提供 `SimHousing.diagnose()` 文本（无住宅/已住满/有空位三种结论）。

### 产物

- MD5 `10ace3b1cd985ca29cfd549e2fcd36b1`（723 entries、`testzip()` OK、双端三处一致、两 mods 各 1 个 sim jar）。`mod_version` 未升（待实机复测）。旧 jar 备份 `sim_backup/simulated-town-20261107_191211.jar`（=上一版 `6a3d5354…`；`…191404`/`…191522` 为本次改动的中间构建）。
- 复测判据：①缺料时聊天框明确列出"还缺 X×n"，补料续建后再缺料**仍然**会提示；②建筑盒界面出现确认页（材料/建筑师/费用/坐标），选建筑师后建筑逐块长高、不同等级速度不同；③住宅落成后立刻有市民入住，人口开始增长。

## 2026-11-07 · 建筑补料后不续建 / 双建筑器抢料 —— 只认「最近一个箱子」取料（1.1.0-fml1.4.2）

> 玩家反馈：材料不够导致的暂停不会复建；往箱子补料后**大部分**建筑停下不再建造（状态仍显示"建筑中"），仅少部分继续；并伴随"双建筑器同时建筑"问题。

### 根因（fml142 代码审查，非猜测）

- `BuildJobManager.tickAll()` 挂在 `SimSaveScheduler.onServerTick()`，**每个服务端 tick 都跑**，排除"推进频率太低"；缺料时 `nextIndex--` 回退到本格的续建逻辑本身正确。
- 真正原因：`BuildingPlacer.findNearbyInventory()` 只取「半径 4 内离建筑箱**最近的那一个**箱子」（外加与它相邻的那一个组成大箱子）。玩家把料补到附近**另一个**箱子、或最近的箱子恰好是空的时，`consumeFromInventory` 永远取不到料 → 任务永久卡在缺料、不再续建。
- 这同时解释「仅有少部分继续」（只有最近箱子正好是被填满那个的建筑才会动）与「双建筑器同时建筑」（相邻建筑盒各认一个空箱，一个动一个不动、互相抢料）。
- 入口唯一：`BlockConstructorBox`（右键/Shift+右键）与 `C2SBuildBlueprint` 都走 `BuildJobManager.start()`，旧 `BuildingPlacer.build()` 是死代码 → 排除"开两份任务"导致的重复建造。

### 修复

- `BuildingPlacer.findNearbyInventory` → `findNearbyInventories`：聚合半径 4 内**所有**箱子；相邻双箱用 `findAdjacentChestIn`（同 y、曼哈顿距离 1）合并成 `InventoryLargeChest`，并登记 `used` 防重复计数。
- `consumeFromInventory(IInventory,…)` → `consumeFromInventory(List<IInventory>,…)`：跨所有箱子依次取料，任意箱子有对应材料即可续建。
- `BuildJob.tick` 与 `BuildingPlacer.build` 改用列表；缺料暂停后本 tick 又有进展时，新增「材料已充足，继续建造中……」提示（在 `reportedShortfall` 复位前判定）。
- 精确匹配不变：仍按 `itemID + getItemDamage()` 匹配，蓝图用哪种木板/原木/羊毛变体就需放同一种（发料提示已含变体名）。

### 产物

- MD5 `6a3d53543871ce8bca2722577803589c`（720 entries、`testzip()` OK、双端三处一致、两 mods 各 1 个 sim jar）。`mod_version` 未升（待实机复测）。旧 jar 备份 `sim_backup/simulated-town-20261107_184834.jar`。
- 复测判据：往任意附近箱子补料后**所有**暂停的建筑都续建并弹出「继续建造中」；相邻两个建筑箱都能量产；缺料提示只报一次、续建时不重复刷。

---

## 2026-11-07 · 第六轮·修正：`SimPlayerChunkPacketMixin` 启动即崩（NoClassDefFoundError）

> 17:04 部署第六轮 build（`a57b3194…`）后无 ITF 端 `[Server thread/FATAL] Mixin apply failed ...:SimPlayerChunkPacketMixin -> net.minecraft.PlayerChunk`，根因 `Failed parsing @At("INVOKE").target descriptor "Lnet/minecraft/MITEConstant;usePacket97MultiBlockChange:()Z"` —— `@At` 的 `usePacket97MultiBlockChange` 与 `()Z` 之间**多了一个冒号 `:`**。Mixin 解析注入点失败 → `PlayerChunk` 转换失败 → 后续 `NoClassDefFoundError`。

### 修正

- `@At(target=...usePacket97MultiBlockChange:()Z)` → `...usePacket97MultiBlockChange()Z`（去冒号，Mixin `Lowner;method(descriptor)` 格式）。`javap` 复核 `PlayerChunk` 调用方是 `public void onUpdate()`、调用 `invokestatic ...MITEConstant.usePacket97MultiBlockChange:()Z`，方法名/描述符均吻合。
- 重建 MD5 `044fbf638994d4ffbddaf87e2e69b406`（720 entries、`testzip()` OK、三处一致、两 mods 各 1 个 sim jar）。`mod_version` 未升。

---

## 2026-11-07 · 第六轮：建筑箱变「硬化黏土熔炉」且右键崩溃 —— Packet97 单字节 ID 截断（1.1.0-fml1.4.2）

> 16:39 无 ITF 端日志 971 行：第五轮两个 ID mixin 都已 Mixing（第 134 / 703 行），`invalid metadata value` 与 `info.block!=this` **归零**；但放下 sim 建筑箱变成「硬化黏土熔炉」，右键 16:42:58 NPE 崩溃于 `BlockFurnace.onBlockActivated(BlockFurnace.java:257)`。

### 根因（fml142 半混淆运行时 javap 实证）

R196 `Block.java:933-942` 里 `furnaceHardenedClayIdle=250` / `furnaceHardenedClayBurning=251`；建筑箱 ID 1787 = `0x6FB`，低 8 位 `0xFB` = **251**，指纹完全吻合「ID 被截断成 1 字节」。客户端按熔炉写入但 metadata 不是合法熔炉方向 → `getDirectionFacing(...)` 返回 null → `onBlockActivated` NPE。

逐段排除：`ChunkSection.setExtBlockID` 写 LSB + MSB nibble ✅；`World.setBlock → Chunk.setBlockIDWithMetadata` 传完整 ID ✅；`Packet53BlockChange.type` 用 `writeShort/readShort` ✅；`Packet52MultiBlockChange` 用 `(id&4095)<<4`、客户端 `(short>>4)&4095` ✅（**原生 12 位 ID**）；**只有 `Packet97MultiBlockChange` ❌**：每条记录 5 字节 `x,y,z,(byte)id,(byte)metadata`，构造器偏移 152 `i2b; bastore` 砍掉高 4 位，客户端 `handleMultiBlockChange(Packet97)` 也按 `byte[3]&255` 解码。

`PlayerChunk.onUpdate()` 偏移 309 由 `MITEConstant.usePacket97MultiBlockChange()`（恒 `true`）选包：0 个变更不发、1 个发 `Packet53`、恰好 64 个发整区块包，只有 **2–63 个变更**走 97/52 分支；放方块连带邻居与光照更新通常 >1 → 走 97 → 1787 变 251。ITF 的 `Packet97MultiBlockChangeMixin.injectHead` 把记录改成 **6 字节**（`id>>8` + `id-high*256`）并配套改 `NetClientHandlerMixin` 解码，故有 ITF 端从无此问题。

### 修复

- 新增 `mixin/SimPlayerChunkPacketMixin.java`：`@Mixin(targets = "net.minecraft.PlayerChunk", priority = 900)`（**该类是包私有 `class net.minecraft.PlayerChunk`，源文件 PlayerInstance.java，不能 import，只能用 `targets` 按名指定**），`@Redirect(method="onUpdate()V", at=@At(value="INVOKE", target="Lnet/minecraft/MITEConstant;usePacket97MultiBlockChange:()Z"), remap=false, require=1)`，无 ITF 端返回 `false` → 改发 MITE 自带的官方降级路径 `Packet52`。客户端零改动、协议格式不变；`onUpdate` 已保证不会触发 52 构造器的 `size>=64` 压缩分支。
- 新增 `util/SimItfDetector.java`：三个 ITF 标记类用 `ClassLoader.getResource(...)` 探测（**禁用 `Class.forName`**：默认 `initialize=true` 会触发 ITF `Blocks.<clinit>` 提前注册方块）。有 ITF 时保持 `true` —— ITF 已把 97 修成 6 字节，且 ITF 把 `Packet52` 解码改成 `var9>>8`，此时发 52 会被误读。ITF 没有 mixin `PlayerChunk`，无抢注入点风险。
- **不照抄 ITF 改 97 格式**：需同时改服务端构造器与客户端解码、改变线上包格式，且会与 ITF 的 `injectHead` 抢同一构造器。改走 52 只动一处发包开关。
- handler **非 static**（`PlayerChunk.onUpdate()` 是实例方法，Mixin 0.8.1 `checkTargetModifiers` 比包含注入点的方法）。`SimChunkExtendedIdMixin` / `SimWorldExtendedIdMixin` 不动 —— 本轮是网络发包端，与读取端互补。

### 产物

720 entries、`testzip()` OK、MD5 `a57b319437a4fa69b43df1b54dea8e98`，构建产物 + 双客户端三处一致、两 mods 各 1 个 sim jar；备份 `165854` = 第五轮 `96f0a4e3…`、`165937` = `8ef25b61…`（`Class.forName` 检测版，弃用）。离线核对：`@Mixin targets` / `@Redirect` 注解值、handler 非 static、detector 无 `Class.forName`、`onUpdate()` 内注入点唯一。首次编译曾因直接 import 包私有 `PlayerChunk` 失败，已改用 `targets`。`mod_version` 未升、主树未动。

复测：放建筑箱应保持建筑箱、右键不崩、`BlockFurnace.onBlockActivated` 消失；有 ITF 端行为不变。`Packet52` 构造器会打 `Packet52 created?` 单参诊断日志，量小，刷屏再单独静音。

---

## 2026-11-07 · 第五轮：渲染正常但逻辑仍错 —— World.getBlockId 内联读取漏修（1.1.0-fml1.4.2）

> 16:19 无 ITF 端复测：「渲染正常 实际不正常 放下灯箱仍变成树苗 走着走着摔死了」。`D:/MITE-SIM/.../logs/latest.log` 81KB / 814 行：两条静音通道都生效、`SimChunkExtendedIdMixin` 已 Mixing 进 `Chunk`、启动无崩溃，但 `Block: invalid metadata value of 7 for Block[6]` 仍有 9 条、`dropBlockAsEntityItem: info.block!=this` 4 条。

### 根因（fml142 半混淆运行时 javap 实证）

全局扫描 `libs/mite-mcp.jar`，引用 `ChunkSection.blockLSBArray / blockMSBArray` 的类只有 3 个：`Chunk`、`ChunkSection`、`World`。第四轮修的是 `Chunk`，**漏了 `World.getBlockId(III)I` 这份内联副本**：

- `World.getBlockId` 为性能把 chunk 查找与取 ID 整段内联（318 行字节码，直接 `getfield Chunk.storageArrays` → `blockLSBArray / blockMSBArray`），**不调用 `Chunk.getBlockID`**；MSB 分支（437–496）同样只 `ireturn` 高位 nibble，无 MSB 分支只返回 `LSB & 255`。
- 路径分叉：渲染 = `ChunkCache.getBlockId → Chunk.getBlockID`（已修 → 黑块消失）；逻辑 = `World.getBlockId`（未修 → 1780 读成 6 sapling、石头 1 读成 0 空气）→ 放灯箱变树苗、踩空摔死。
- 残留 ERROR 走 `Minecraft.setErrorMessage(String)` **单参**，`Debug` 通道的 `SimDiagnosticLogMixin` 拦不到；属真实逻辑错误。`CallbackInfoReturnable.setReturnValue` 在本环境会自动 `cancel()`（javap 实证），故第四轮注入确实生效。

### 修复

新增 `src/main/java/com/trhsy/sim/mixin/SimWorldExtendedIdMixin.java`：`@Mixin(value = World.class, priority = 900)`，`@At("HEAD")` + `cancellable` 注入 `getBlockId(III)I`，保留 `isWithinBlockDomain` / `(y & -256)` / chunk 不存在返回 0，用 `getChunkFromBlockCoordsIfItExists` 取 chunk 后返回 `chunk.getBlockID(x&15, y, z&15)`。服务端 `ChunkProviderServer.id2ChunkMap`、客户端 `bdb`(ChunkProviderClient) 都实现 `IChunkProvider.getChunkIfItExists`（javap 实证），语义等价、不加载区块、不递归。`Chunk.getBlockID` 无 ITF 端由 `SimChunkExtendedIdMixin` 修、有 ITF 端由 ITF `ChunkMixin @Overwrite` 修，**两端统一**。

**为何不照抄 ITF 注入点**：ITF `WorldMixin.injectGetBlockId` 用 `@At(value="FIELD", target="Lnet/minecraft/Chunk;storageArrays:...", shift=AFTER)` + `LocalCapture.CAPTURE_FAILHARD` 捕获 `var4 : Chunk`（本 jar LocalVariableTable 实证 slot 4，作用域 20–564，覆盖偏移 371）。但两个 `CAPTURE_FAILHARD` 打在同一 FIELD 时，后应用者会因前一个注入新增的回调局部变量在**类转换期**失配 → `InvalidInjectionException` → `World` 加载失败 → 有 ITF 端启动崩溃（第三轮同类坑）。HEAD 注入先 cancel，ITF 的 FIELD 注入体永不执行，零冲突且不依赖局部变量表。

同步把 `SimChunkExtendedIdMixin` 注释从「真正根因」改为「根因之一」，注明必须配套本类。

### 产物

- `[模拟城市]simulated-town-1.1.0-fml1.4.2.jar`：**718 entries**、`testzip()` OK、MD5 `96f0a4e383d3fd9a4a4733986f48947a`，构建产物 + 双客户端三处一致；两 mods 各 1 个 sim jar；主树未改动、未部署；`mod_version` 未升。
- 备份：`163213` = 第四轮 `3c73e3c3…`，`163648` = `af010e99…`（ITF 同款 FIELD 注入版，弃用）。
- 复测判据：两类 ERROR 归零；放灯箱不变成树苗、地面不消失、行走不摔死；有 ITF 端能正常启动。

---

## 2026-11-07 · 「死区块」真正根因：Chunk.getBlockID 丢高位 ID（1.1.0-fml1.4.2）

> 15:51 无 ITF 端复测：静音已生效（106KB / 1104 行、`chunk was empty` 归零），黑块反而更严重。**更正前几轮结论**：不是「MITE 原生完整支持高位 ID、数据层无需接管」——错在只查了写入/存盘/发包/接收，漏了**读取端**。

### 根因

`libs/mite-mcp.jar`（fml142 运行时）javap：`Chunk.getBlockID(III)I` 在 `blockMSBArray != null` 分支里 `ireturn` 的是**高位 nibble 本身**（`data[idx>>1] & 15` 或 `>>4 & 15`），LSB 没拼回去；`getBlockIDOptimized(II)I` 只读 `& 0xFF`。所以只要某 section 因写入 ID>255 方块（本模组 1780+、锡矿 1784=0x6F8）建立了 MSB 数组，**该 section 内所有方块**的 ID 都变成 0–15：石头→0（空气）、锡矿→6（sapling）→ 整片区块黑洞；`Block.lightOpacity[getBlockID]` 与 `BlockBreakInfo.block` 同步取错。

日志指纹完全对上：160 条 `Block: invalid metadata value of 5/7 for Block[6]`（sapling 只接受 0–3/8–11，`Block[6]` = MSB nibble 6，metadata 5/7 是原方块的）+ 139 条 `dropBlockAsEntityItem: info.block!=this`。

ITF 实证：`MITE-ITF R16e.jar` 的 `ChunkMixin` 正是 `@Overwrite` 覆写这两个方法、改调 `ChunkSection.getExtBlockID(III)I`（`MSB << 8 | LSB`）—— 这才是「有 ITF 端无死区块」的原因。`NoConsoleLogManager` 全局吞日志只解释日志量差异。另一个 AI 当初「脱离 ITF 必须接管 Chunk 读写（MSB）」方向正确，前几轮否定它是错的。

### 修复

新增 `src/main/java/com/trhsy/sim/mixin/SimChunkExtendedIdMixin.java`：`@Mixin(value = Chunk.class, priority = 900)`，HEAD + `cancellable` 注入两个方法，返回 `ChunkSection.getExtBlockID(x&15, y&15, z&15)`（`xzIndex = z<<4|x`）；`Chunk.isEmpty()` / 越界返回 0；metadata 通道正常不动。

- 不用 `@Overwrite`（与 ITF 硬冲突）。`priority=900` 先应用：无 ITF 时本类生效；有 ITF 时 ITF 的 `@Overwrite` 后应用接管方法体。`MixinApplicatorStandard.mergeMethod` 的 @Overwrite 检查只针对「mixin 内定义同名方法」，注入体不触发。
- handler 非 static（0.8.1 `checkTargetModifiers` 铁律）。
- 按 ID 索引的表均 4096（`Block.java:23-28`，`is_normal_cube_lookup` 已扩），返回 1784 不会越界。

### 产物与复测

- 717 entries、`testzip()` OK、MD5 `3c73e3c3b4734f3f6c97a6bf58494203`（构建产物 + 双客户端三处一致）；主树 `compileJava` UP-TO-DATE；备份 `sim_backup\simulated-town-20261107_160758.jar`；两 mods 各 1 个 sim jar。
- 复测：无 ITF 端新建世界 → `Block: invalid metadata value` 与 `dropBlockAsEntityItem: info.block!=this` 归零、黑块消失；有 ITF 端不变。若仍有黑块，转查 `RenderBlocks` 取 ID 的其它路径。

---

## 2026-11-07 · 修复启动崩溃：World Mixin handler 的 static 修饰符（1.1.0-fml1.4.2）

> 10:16 无 ITF 端实机日志：上一轮新增的 `SimWorldLightLogMixin` **注入即失败**，游戏根本没进世界。09:59 的黑块截图是上一版 jar（`417b10a6…`）的，两件事不是同一阶段。

### 根因

`InvalidInjectionException: 'static' modifier of handler method does not match target in net/minecraft/World::sim$silenceChunkEmptyDiagnostic`。

Mixin 0.8.1 `Injector.checkTargetModifiers` 字节码（`FishModLoader-v1.4.2.jar`）比较 `Target.isStatic` 与 handler 的 `isStatic`；比较的是**包含注入点的方法** `World.computeLightValue`（`private int`，实例方法），不是那个 `INVOKESTATIC`。旧 handler 写成 `private static`，与 instance target 不匹配 → `World` 类变换失败并被永久标记为 `NoClassDefFoundError` → `Block.<clinit>`（由 `SimIdTablePatch.apply()` 首句触发）连锁 → 方块/物品/配方/实体/TileEntity/渲染器/BlueprintRegistry 全注册失败 → `Cannot run post init for sim` → 主线程退出。

实证补充：崩溃栈停在 `RedirectInjector.inject → checkTargetModifiers`，说明 `@Redirect(method="computeLightValue(IIILnet/minecraft/EnumSkyBlock;)I", target="Lnet/minecraft/Minecraft;setErrorMessage(Ljava/lang/String;Z)V")` **已在运行时定位到 INVOKE、`require=1` 已满足**；`mite-mcp.jar` 反汇编偏移 184 确有该 INVOKE；FML `fix.WorldTrans` 仅 `@Shadow provider`，未覆写目标方法。ITF 的 `ChunkSectionMixin.deletePrintBlockIdMessage(String)` 是实例方法且在有 ITF 端实机生效 —— 同类「static INVOKE → 非 static handler」先例。

### 修复

`src/main/java/com/trhsy/sim/mixin/SimWorldLightLogMixin.java`：`private static void` → `private void`，铁律写入类注释。`SimDiagnosticLogMixin` 注入 static 的 `Debug.setErrorMessage(String)`，保持 static，两者不可互换。只改 fml142 一个文件。

### 产物与复测

- `clean build -x test` → 双目标部署；主树 `compileJava` UP-TO-DATE。
- 716 entries、`testzip()` OK、MD5 `2612c7025ee1934fc54a788d1c42d430`（构建产物 + 双客户端三处一致）；handler 反汇编 `private void` 无 ACC_STATIC；备份 `sim_backup\simulated-town-20261107_102025.jar`；两 mods 各 1 个 sim jar。
- 复测：启动无 `InvalidMixin` / 无 `NoClassDefFoundError: net/minecraft/World`；出现 `Mixing SimWorldLightLogMixin ... into net.minecraft.World` 与 `[Sim] 已静音 MITE 空区块光照诊断日志…`；进世界后 `chunk was empty` 归零、日志百 KB 级、黑块消失。**日志归零但黑块仍在 → 转查 `Packet51MapChunk`。**

---

## 2026-11-07 · 无 ITF 端「死区块」第二轮：补齐客户端诊断通道（1.1.0-fml1.4.2）

> 用户复测「还是有问题」。**方案 B 生效但只堵住了服务端通道，客户端还有一条独立的日志出口。**

### 根因（09:58 无 ITF 端 `latest.log` 实证）

- 方案 B 已生效：`setExtBlockID:` 206510 → 1、`AIOOBE` → 0、配方/工作台门槛/ID 表/渲染器 setter 全部正常；日志 21MB → 2MB。
- 残留 `computeLightValue: chunk was empty at X,Z` **22348 条**，09:58:33 单秒 **21253 条且该秒客户端其它事件 0 条** → 主线程被同步日志 I/O 独占、区块包排队、视距边缘 `EmptyChunk` → 黑块。坐标 38 个全在 `z=-96` 区块边界。
- **FML 1.4.2 专属坑**：`net.xiaoyu233.fml.reload.transform.MinecraftTrans` 用 `@Overwrite` 把 `Minecraft.setErrorMessage(String,boolean)` 改成无条件 `FishModLoader.LOGGER.error(text)`（javap：偏移 0 即 LOGGER.error，忽略 `echo_to_err`）。R196 `World.java:3640` 在 `chunk.isEmpty()` 分支**直接调这个双参方法**，不经过 `Debug.setErrorMessage(String)` → 方案 B 的 `@Mixin(Debug.class)` 拦不到。
- 有 ITF 端同类记录 0 条：ITF `NoConsoleLogManager` 所有 log 方法空 `return`（javap 实证），是全局吞日志，不是修区块。
- `Packet51MapChunk` 原生带 `chunkHasAddSectionFlag` / MSB 段，`ChunkRegionLoader` 存 `"Add"` —— 高位 ID 数据层无需接管。

### 改动

| 文件 | 变更 |
| --- | --- |
| `mixin/SimDiagnosticLogMixin.java` | Debug 通道前缀扩到 `setExtBlockID:` / `updateLightByType: chunk was empty` / `computeLightValue: chunk was empty` / `dropBlockAsEntityItem:` |
| `mixin/SimWorldLightLogMixin.java`（新增） | `@Mixin(World.class)`，`@Redirect` `computeLightValue(IIILnet/minecraft/EnumSkyBlock;)I` 内偏移 184 的 `Minecraft.setErrorMessage:(Ljava/lang/String;Z)V` INVOKE，仅静音空区块前缀、其它文本回调原方法；`remap=false, require=1` |

不注入 `Minecraft` 本体：该双参方法已被 FML `@Overwrite`，再 `@Inject` 会受 mixin priority 顺序影响；`@Redirect` 到 `World` 调用点零冲突，也避开 devhack `DevMinecraft`。ITF 无 `World` mixin，有 ITF 端空转无害。

### 产物

`clean build -x test` → 双目标部署；主树 `compileJava` UP-TO-DATE（本轮未改主树）。**716 entries**、`testzip()` OK、MD5 `92df487a4d303c34e12a1e9cb3abb005`（构建产物 + 双客户端三处一致）；jar 内 `@Redirect` 注解 `method/target/require=1` 已核对。回滚点 `sim_backup\simulated-town-20261107_100915.jar` / `100916.jar`。

### 复测

新建世界 → `Mixing SimWorldLightLogMixin ... into net.minecraft.World` + `[Sim] 已静音 MITE 空区块光照诊断日志…`；`chunk was empty` 归零、日志回百 KB 级、黑块消失。若日志归零而黑块仍在 → 是区块包真没送达，转查 `Packet51MapChunk`，勿再叠加日志静音。

---

## 2026-11-07 · 无 ITF 端「死区块」+ 配方 AIOOBE: 65 修复（方案 B，1.1.0-fml1.4.2）

> 用户拍板 B。**fml142 专属修复**：主树 `src/` 无 `SimRecipeAccess`、也没复现该现象，未同步（主树 `compileJava` 已验证无破坏）。

### 现象与根因

无 ITF 端（`D:\MITE-SIM`，mods 无 ITF jar、日志 `for MITE-ITF` 命中 0 行；窗口标题 "MITE-ITF" 只是启动器版本名）新建世界中央整块黑。

| 对比项 | 无 ITF | 有 ITF |
| --- | --- | --- |
| `latest.log` | 261680 行 / 21MB | 1583 行 / 157KB |
| `setExtBlockID: blockMSBArray was not null` | 206510 次 | 0 |
| `computeLightValue: chunk was empty` | 52156 次 | 0 |
| 配方注册 | `AIOOBE: 65` 中断，扫描 941 条 | 成功，扫描 1848 条 |

时间线：09:13:42 ID 表扩容成功 → 09:13:42 配方 AIOOBE: 65 → 09:13:56 锡矿 mixin 注入 → 09:13:57 `Preparing start region` 后立刻 `setExtBlockID: condition was true`（写入锡矿 1784）→ 09:14 / 09:15 刷 8.7 万 / 15.8 万行 → 09:15:38 客户端空区块。

**MITE 原生已支持 12 位 ID**（`ChunkSection` LSB+MSB、`ChunkRegionLoader` 存 NBT `"Add"`、`Chunk.getBlockID→getExtBlockID`），崩的不是读写逻辑，是 dev 诊断日志：`ChunkSection.setExtBlockID` 在该 section 有 `blockMSBArray` 时每次写方块都 `Debug.setErrorMessage(...)`，dev 模式下同步 `System.err.println` → 服务端区块生成/发包被 I/O 拖死 → 客户端拿 `EmptyChunk` → 整块不渲染。ITF 靠 `ChunkSectionMixin` 的 `@Redirect`（空方法 `deletePrintBlockIdMessage`）静音；其 `ChunkMixin` / `ChunkRegionLoaderMixin` 分别是早退优化和校验和，不是高位 ID 补丁。

`AIOOBE: 65` 独立原因：`Item.java:800 public IRecipe[] recipes = new IRecipe[65]`（每 Item 实例一份）+ `RecipeHelper.java:20 recipes[num_recipes++]` 无边界检查；原版配方先填满某产物（奶酪），本模组第 66 条触发。与方块 ID、与扩容到 4096 无关。

### 改动文件

- **新增** `mixin/SimDiagnosticLogMixin.java`：`@Mixin(Debug.class)`，`setErrorMessage(String)` 的 HEAD 注入，仅 cancel `setExtBlockID:` 前缀；`remap=false, require=1`；首次命中打一条生效日志；mixin 类零字段（系统属性做一次性门控）。
  - ⚠ **不照抄 ITF 的 Redirect**：有 ITF 端日志显示 SimulatedTown 的 mixin 注册（第 82 行）早于 ITF（第 166 行起），两个 mod 抢同一个 `Debug.setErrorMessage` INVOKE 会让后者的注入点找不到目标。注入 `Debug` 本体则与 ITF 改的是不同类/不同注入点，天然共存；有 ITF 时 ITF 已重定向调用、本类永不命中。
- **改** `net/minecraft/SimRecipeAccess.java`：`addShaped` / `addShapeless` 在构造配方（构造期即调 RecipeHelper）前 `ensureRecipeCapacity(output)`，反射扩容产物 Item 的 `recipes` 数组并 `arraycopy` 保留已有配方；全程不依赖混淆的 `IRecipe` 类型。

### 产物与校验

`clean build -x test` → 双目标部署。**715 entries**、`testzip()` OK、MD5 `417b10a6424e7f7ce63af5ef19fc457f`（构建产物 + 两客户端三处一致）；备份 `sim_backup\simulated-town-20261107_093605.jar`；两 mods 各 1 个 sim jar。字节码核对：新 mixin 含 `setExtBlockID:` / `startsWith` / `cancel`、无 `@Unique` 字段；`SimRecipeAccess` 含 `ensureRecipeCapacity` / `newInstance` / `arraycopy`。运行时 `1.6.4-MITE.jar` 的 `Debug.class` 确有 `setErrorMessage(String)`，与 ITF Redirect 目标描述符一致。

### 复测步骤

1. 无 ITF 端新建世界 → 日志出现 `[Sim] 已静音 MITE 高位方块 ID 诊断日志…`；`setExtBlockID:` 与 `chunk was empty` 计数应为 0，`latest.log` 回到百 KB 级，死区块消失。
2. 日志应出现 `[Sim] 已注册配方：锡系 11 合成 + 2 无序…`，工作台扫描配方数由 941 回到 ~1848（食物 / 熔炼配方恢复）。
3. 有 ITF 端：不应有任何行为变化（本类不命中），召唤市民、世界生成照常。

---

## 2026-11-07 · 补齐人口自然增长（方案 A，1.1.0-fml1.4.2）

> 用户拍板选 A：按原版 `checkAndSpawnNewNpc` 忠实移植，不是开城送人的简化版。**主树 `src/` 同步落地**（同一份 `SimPopulationGrowth.java`，MD5 一致）。

### 原版判定（`/tmp/simdec` 反编译源码）

- `loader/SimmodeStart.java:651-670`：`serverSimModupdate → manageNpcEntities`，`npcSpawnCheckTimer > 60000L` ⇒ **每现实 60 秒**检查一次。
- `SimmodeStart.java:613-630`：只要存在「存活 + 有实体 + 成年 + 无住宅」的市民就 `spawnNew=false` break；「死亡/无实体 + 有住宅」→ 清住宅；全部通过才 `new NpcData(world, false)` 生成 **1 名**。
- `npcCode/NpcData.java:149-178`：新市民性别/皮肤随机、`age = race.maturity`（直接成年）、落玩家附近、广播、存档、登记。`RaceHuman/RaceOrc.maturity = 18`，与移植树 `NpcData.onMinute()` 的 `age >= 18` 对齐。
- `zh_cn.lang:252`：`container.sim.folk_data_just=刚刚进入该地区。`

### 闭合链（不会无限刷人）

新市民默认无住宅 → 下轮检查停住；`EntityNpc.onUpdate():196 → NpcData.onUpdate() → onMinute()` 让无家成年人自动入住 `BuildingManager.getEmptyHome()`（`NpcData.java:403`）。**只有玩家盖出新空住宅才继续长人**。无任何住宅时空城最多 1 人，这是原版「先有房、再长人」的节奏。

### 改动文件

| 文件 | 变更 |
| --- | --- |
| `npc/SimPopulationGrowth.java` | **新增**：60 秒节拍、原版判定、生成成年市民、登记 `city.dat`、全服广播 |
| `data/SimWorldData.java` | `findSafeSpawn` `private → public`（复用已验证的「绝不悬空」落点，不重造 1.12.2 `RandomPositionGenerator`） |
| `data/SimSaveScheduler.java` | `checkDailyIncome(world)` 后挂 `SimPopulationGrowth.onServerTick(world)` |

平台适配：fml142 无 RIC tick 总线，`SimSaveScheduler` 由 `MinecraftServerMixin` 在 `updateTimeLightAndEntities` HEAD 注入；补「`SimData.running` / 非 remote / 有在线玩家」守卫，并按世界弱标识（`System.identityHashCode`）自动重建时间基线（切档不误触发，且不强引用旧 World）。名字/皮肤在 `spawnEntityInWorld` **之前**赋值 —— MITE `Packet24MobSpawn` 不带 NBT，晚一步首帧会闪默认皮。

### 构建校验与复测

- `clean build -x test` → 双目标部署，旧 jar 备份 `sim_backup\simulated-town-20261107_090031.jar`；主树只跑 `compileJava` 验证，未部署。
- 产物 **714 entries**、`testzip()` OK、MD5 `5c555e1aa1e2486b616e32bc607c4ab6`（三处一致）；jar 内含新类且调度钩子存在；两 mods 各 1 个 sim jar。
- 复测：卷轴开启 → 等 60 秒 → 日志 `所有成年市民均有住宅，生成 1 名新市民` + 聊天「XXX 刚刚进入该地区。」；再建一栋空住宅，下一周期再生成 1 名。

---

## 2026-11-07 · 市民渲染器漏绑 RenderManager（召唤市民即崩，1.1.0-fml1.4.2）

> fml142 专项。主树 `src/` 不受影响：FML 3.4.2 的 `EntityRendererRegisterMixin` 字节码内含 `setRenderManager`，`event.register(...)` 会自动绑定；fml142 用的是 FML 1.4.2，**没有任何渲染器注册事件**，只能手写反射，这一步正是漏掉的地方。

### 崩溃与根因

实机（有 ITF 客户端）`/sim spawn` 后：

```
ReportedException: Rendering entity in world
  Entity Type: SimNpc (com.trhsy.sim.entity.EntityNpc)
Caused by: java.lang.NullPointerException
  at net.minecraft.bhb.b(RendererLivingEntity.java:590)
  at net.minecraft.bhe.b(RenderLiving.java:18 / 157)
  at net.minecraft.bgu.a(RenderBiped.java:146 / 320)
  at net.minecraft.bgl.a(RenderManager.java:323)
```

`bgl` = RenderManager、`bgm` = Render、`bgm.b` = `renderManager`。`javap -c -p libs/mite-mcp.jar net.minecraft.bgl` 的私有构造器末尾：

```
2008: invokeinterface Map.values
2018: astore_1  ... 2034: checkcast #520 // class net/minecraft/bgm
2038: aload_2 / 2039: aload_0
2040: invokevirtual #523 // Method net/minecraft/bgm.a:(Lnet/minecraft/bgl;)V
2043: goto 2019
2046: return
```

`bgm.a(bgl)` 方法体只有 `putfield #136 // Field b:Lnet/minecraft/bgl;`。原版在构造完 `q` 后**统一给所有渲染器注入 RenderManager**；我们的 `SimClientEvent.registerNpcRenderer()` 之后才 `entityRenderMap.put(EntityNpc.class, new RenderNpc())`，`bgm.b` 永远为 null。渲染时 `Render.java:109`（`this.renderManager.renderEngine.bindTexture(shadowTextures)`）和 `RendererLivingEntity.java:590` 读 `renderManager` 直接 NPE。

### 修复（`client/SimClientEvent.java`）

1. `put` 之后补原版等价步骤：`Class.forName("net.minecraft.bgm").getMethod("a", renderManagerClass).invoke(renderer, renderManager)`。
2. 兜底校验：遍历 `bgm.getDeclaredFields()`，取 **`f.getType() == renderManagerClass`** 的字段读回；仍为 null 才直写。
3. 注册日志输出 `setter=true/false` 与 `RenderManager 已绑定=true/false`，便于下次一眼定位。

⚠ **同名不同描述符字段陷阱**：`javap -p -s` 显示 `bgm` 里有两个 `b` —— `protected net.minecraft.bgl b;`（描述符 `Lnet/minecraft/bgl;`）和 `float[] b;`（`[F`）。混淆器产物（JVM 允许，Java 源码不允许）。因此**不能** `getDeclaredField("b")`，必须按类型匹配。

`bgm.<init>` 已 `new bjo[16]` 分配 `textures` / `textures_glowing`，`RenderNpc` 的空 `setTextures()` 不是 NPE 源，保持不变。

### 市民不会自己生成？（核查结论，未改逻辑）

| 入口 | 原版反编译源 | fml142 |
| --- | --- | --- |
| 人口自然增长 | `SimmodeStart.java:268`、`:631` `new NpcData(world, false)`（所有成年 NPC 都有住宅 / 跨天） | ❌ 无 |
| 手动生成 | `CommandGenerateFolk.java:51`、`PacketNewFolk.java:60` | ✅ `/sim spawn [n]` |
| 读档 | `SimmodeStart.java:140` 从 `npc/*.sk2` | ✅ `city.dat` 的 `npcs` 段 |
| 补实体 | — | ✅ `SimNpcRebuildScheduler` → `rebuildMissingNpcs`（只补实体不造人） |

日志「补出 0 个实体」= 新档 `npcs` 为空；`00:09:35` 的 4 条「市民命名」= `/sim spawn` 的 `SimCommandHandler.java:262`。**当前移植树确实不会自然长出新市民**，属于功能缺口，不是本次崩溃的原因。

### 部署与复测

- `./gradlew clean build -x test` → `deployTest` 双目标部署，旧 jar 备份 `sim_backup\simulated-town-20261107_083211.jar`，mods 内各只剩 1 个 sim jar。
- 产物 713 entries、`testzip()` OK、MD5 `8b29adee2ea1e94a0dca1bc295f859ad`（构建产物与两个客户端三处一致）；jar 内 `SimClientEvent.class` 与 `build/classes` 逐字节一致（含 `getMethod` / `Method.invoke` / `Field.set` 字节码）。
- 复测：有 ITF 客户端进存档 → `/sim spawn 1` → 应见 `[Sim] 已注册市民渲染器 RenderNpc（setter=true，RenderManager 已绑定=true）`，不再有 `Rendering entity in world`；无 ITF 客户端同样验证（ID 表补丁仍在）。

---

## 2026-11-06 · 无 ITF 客户端 ID 表扩容 + 移除 dev 门控（1.1.0-fml1.4.2）

> 本条为 **fml142 树专项**，主树 `src/` 未改（主树用 `IdUtil.getNextBlockID()` 从 4095 递减，部署端有 RIC/ModernMITE 等扩容，实机已在跑）。

### 一、玩家反馈「启动卷轴还要 dev 才行」

| 断言 | 结论 | 证据 |
| --- | --- | --- |
| 「之前修复把 sim 系指令全改成 dev 专属」 | ✅ 成立 | `command/SimCommandHandler.java:60-67` 的 gate 拦截**全部** `/sim` 子命令；`DevModDetector` 扫 mods 找「创造破解」+dev jar。备份 `src_bak_20261031_181319/` 无此类、无门控 → 10-31 之后新增 |
| 「卷轴调用 /sim 开始指令所以失效」 | ❌ 不成立 | `item/ItemSimULoader.java:39-60` 右键**直接** `SimData.running = true`，全树零 `DevModDetector` 引用 |

真实因果：卷轴成功提示写着「输入 `/sim status` 查看状态」（`ItemSimULoader.java:52`），非 dev 客户端一执行就被拦截并提示「需要装载创造破解[dev]」→ 玩家归因到卷轴；再叠加下面第二节的崩服，卷轴即使置了 `running`，方块/配方/蓝图全挂，看起来就是「没生效」。

**修复**：删掉 `SimCommandHandler.handle()` 开头的 dev 门控与 import，`/sim` 全系恢复所有客户端可用（贴合原版 sim 无此限制）。`DevModDetector.java` **保留但不调用**，随时可回退。

### 二、实机日志 `ArrayIndexOutOfBoundsException: 1780`

**根因链（全部字节码/源码实证）**：

1. 客户端混淆 `Block` 类（`aqz`）`<clinit>` 里按 blockID 索引的数组：`blocksList` / `opaqueCubeLookup` / `lightValue` / `canHaveLightValue` / `useNeighborBrightness` 全是 **4096**，**唯独** `static final boolean[256]`（`is_normal_cube_lookup`，混淆名 `x`）。
2. `Block.<init>` 客户端 `Block.java:781` → 行号表对应字节码 858 → `getstatic [Z` + `bastore`（按 blockID 索引）。
3. `registry/SimBlocks.java:37` 固定 `nextId = 1780` → 第一个方块 `COMPOSITE_BRICK(1780)` 构造即 AIOOBE。
4. **为什么旧客户端能跑**：`MITE-ITF R16e.jar` 的 `net.oilcake.mitelros.block.Blocks.<clinit>` 反射 `getDeclaredField("is_normal_cube_lookup")` → `setAccessible(true)` → 改 `Field.modifiers` 去 FINAL → `field.set(null, new boolean[4096])`（ITF 字节码 1338–1388 实证）。用户这次从 **`D:\MITE-SIM`** 启动，mods 里**没有 ITF**。
5. 连锁：`SimBlocks.<clinit>` 炸 → 类初始化永久失败 → 配方 `NoClassDefFoundError` → `SimClient.register → BlueprintRegistry.ensureLoaded` 失败 → 创世界时 `WorldGenMinableMixin.tinVeinHeight` 读 `SimBlocks.TIN_ORE` → `ReportedException` 崩服。`MISSING_ICON_TILE_1780_null.png` 也吻合（构造中断前 `blocksList[1780]` 已写入、贴图名还没初始化）。

**修复**：新增 `util/SimIdTablePatch.java`，在 `SimEvent.registerAll()` **第一句**（编译后字节码偏移 11，早于 `SimBlocks.registerItemBlocks()` 的 14）：

- 遍历 `Block` 的 `static` 一维基本类型数组，把长度仍为 256 的表扩到 `Block.blocksList.length`(4096)，`System.arraycopy` **保留原 0–255 值**（比 ITF 直接换新数组更保守，不必重算原版方块标记）。
- 幂等：ITF 已扩到 4096 时跳过，不重复覆盖；`len < 256` 的语义表（按 metadata/方向索引）跳过。
- **不硬编码字段名**：按类型+长度筛选，混淆名 `x` / deobf 名都能命中。
- 写回：普通反射（`Field.modifiers` 去 FINAL，ITF 同款）优先，`sun.misc.Unsafe.staticFieldBase/staticFieldOffset/putObjectVolatile` 兜底；全程反射调 Unsafe，编译期不依赖内部类。

**顺带修** `util/SimStatPatch.java:117`：日志「统计数组修补失败 / Can not set static [Lnet.minecraft.Statistic; field mineBlockStatArray」根因是 `result = new Object[targetSize]` 与字段 `Statistic[]` 类型不匹配（`StatisticList.mineBlockStatArray` **非 final**）。改为 `Array.newInstance(cur.getClass().getComponentType(), targetSize)` 保持组件类型。

### 三、离线验证（不靠"应该没问题"）

- `FinalArrayTest` harness（JDK 17）：筛选命中 2 张 256 表、正确跳过 4096 与 16 长表；JDK 17 屏蔽了 `Field.modifiers`，普通反射报 `IllegalAccessException` → **Unsafe 兜底 256→4096 成功**，`RESULT selected=2 grown=2`。Java 8（实机）走 ITF 同款 modifiers 路径。
- `javap SimEvent.class`：`SimIdTablePatch.apply()` (11) < `SimBlocks.registerItemBlocks()` (14) ✅。
- jar 校验：两个客户端各只剩 1 个 sim jar，`testzip()` OK，713 entries，`SimIdTablePatch.class` 已编入，`SimCommandHandler.class` 已无 `DevModDetector` 常量，`SimStatPatch.class` 含 `java/lang/reflect/Array`。

### 四、部署

- `fml142/build.gradle` 的 `deployTest` 从单目标 `Copy` 改为遍历 **双目标**：`D:\MITF R16e 客户端`（有 ITF）+ `D:\MITE-SIM`（无 ITF，玩家实际环境）。两处旧 jar 均备份到各自 `sim_backup\simulated-town-20261106_235841.jar` 后移出 mods。
- 产物：`[模拟城市]simulated-town-1.1.0-fml1.4.2.jar`，MD5 `3765d8145d32e43a9017a5ece06d1a02`（两客户端一致）。

### 五、复测清单

1. **`D:\MITE-SIM` 客户端启动**：日志出现 `[Sim] ID 表扩容：... 256 -> 4096`；不再有 `AIOOBE: 1780` /「方块物品形态注册失败」/「配方注册失败」/「Cannot run post init for sim」。
2. 新建世界正常进入，创造栏可见 sim 方块、贴图非紫黑。
3. 启动卷轴右键 → 「城市玩法已开启」；`/sim status` 正常返回，**不再提示需要 dev**。
4. 挖锡矿石不崩，日志出现「mineBlockStatArray 已扩容至 4096」。
5. 顺带复测此前功能：睡觉跨夜的每日收支提示、灯箱发光、HUD 智能避让。

---

## 2026-11-01 · 灯箱不发光修复 + 每日收支提示（1.1.0-fml1.4.2）

### 灯箱不发光（与主树同步）

- 根因：1.12.2 `setLightLevel(3.0F)` 实为 `(int)(15*3)=45` → 饱和 15 级满亮；移植误算成 `setLightValue(0.2F)`（光级 3）。详见主树日志。
- 修复：`fml142/src/main/java/com/trhsy/sim/block/BlockLightBox.java` 改 `setLightValue(1.0F)`。
- ⚠ 通用教训：1.12.2 → 1.6.4 亮度不需要换算，数值直接同传。

### 每日收支提示（与主树同步）

- `SimSaveScheduler.checkDailyIncome(world)`：以 `World.getDayOfWorld()` 整数自增为锚点（R196 `WorldServer.java:322/567` 实证），每服务端 tick 检测日界，新一天第一刻向在线玩家发 4 行收支汇总。
- fml142 驱动链：`MinecraftServerMixin` 注入 `updateTimeLightAndEntities` HEAD → `SimSaveScheduler.INSTANCE.onServerTick(server)`（FML 1.4.2 无 RIC Tick 总线）。
- 主树有 `reset()` 由 `SimEventRIC.onServerStarted` 重置基线；fml142 无此调用方，靠方法内防御分支（天数回退 / 累计回退 → 重建基线）兜底。

**产物**：`[模拟城市]simulated-town-1.1.0-fml1.4.2.jar` MD5 `c1e177847fdf7444ec2e102ede96e1d0`（testzip OK，已部署 MITF R16e 客户端）。

---

## 2026-11-01 · fml142 树落地能力盘点（创刊条目）

截至本日，fml142 树已落地（均源码实证，详见根目录 `MEMORY.md` fml142 铁律各条）：

- **资源域**：mod 贴图/皮肤全部落 `assets/minecraft/` 域（FML 1.4.2 的 `TextureMap` 只缝合 `minecraft` 域，`assets/sim/` 永不可见）；翻译不走 `assets/minecraft/lang`，走 `SimLang` 从 `assets/sim/lang/` 读的 FML `Translations` API 加法注入。
- **锡工作台**：`ContainerWorkbench.canInteractWith` + `BlockWorkbench.getToolMaterial` 双 Mixin 接管，metadata 哨兵 998 → TIN；门槛改写走 `SimWorkbenchGate.apply()`。
- **网络包**：自定义包 ID 210-219（S2C 210/212/215/217，C2S 211/213/214/216/218/219），公共无参构造 + 覆写 `read(SimBuf)`；离线 harness 走生产解码路径 10/10 DECODE OK 验证。
- **客户端发包**：`SimPacket.sendToServer` 用 `NetClientHandler.c(Packet)`（`b(Packet)` 是 quitWithPacket，发包即自杀）。
- **市民实体**：`implements IAnimals`、DataWatcher 20/21/22 同步、`SimNpcRebuildScheduler` 等玩家进世界后补生成。
- **HUD**：左上角智能避让（F3/dev/MITEGAUI 探测下移），`GuiIngameHudMixin` 注入 `a(FZII)V` RETURN。
- **核心变动**：从**FishModLoader3.4.2**+**RIC**+**ManyLib** 到**纯FishModLoader1.4.2**
- 今日新增：灯箱亮度修复 + 每日收支提示（见上条）。
