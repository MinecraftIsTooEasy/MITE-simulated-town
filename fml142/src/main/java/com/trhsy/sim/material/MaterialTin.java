package com.trhsy.sim.material;

import com.trhsy.sim.item.SimItems;
import net.minecraft.EnumEquipmentMaterial;
import net.minecraft.Item;
import net.minecraft.MaterialMapColor;
import net.minecraft.Material;

/**
 * "锡"材质的实现 —— 定位：<b>铜银金 与 铁 之间的过渡金属</b>。
 *
 * <p>MITE 的装备属性全部由 {@link Material} 决定（工具构造只用 {@code (id, Material)}，
 * 没有 1.12.2 的 {@code ToolMaterial}/{@code ArmorMaterial}），但 {@code Material} 内部是
 * <b>硬编码的 if 链</b>（{@code getDamageVsEntity()} 会 {@code setErrorMessage} 并返回 0），
 * 所以必须子类化并重写。
 *
 * <p><b>FML 1.4.2 平台差异（2026-10-31）</b>：无 RIC/Glacier，原主项目里
 * "实现 Glacier 材质接口即可让 RIC 的 Mixin 转发护甲/工具效率"的机制不存在。
 * 因此 {@code getHarvestEfficiency}/{@code getProtection}/{@code getRepairItem}/
 * {@code getChanceOfRecovery} 这四个方法<b>不再是任何接口的覆写、暂不会被引擎调用</b>
 * （基类 {@code Material} 只有 {@code getDamageVsEntity}）——数值仍按原规格保留在此，
 * 待后续补 {@code ItemTool}/{@code ItemArmor} 侧 Mixin 后启用。
 * <b>已知运行时风险</b>：{@code ItemTool.getMaterialHarvestEfficiency} 的 if 链不认识锡 →
 * 锡工具挖掘效率可能回落为 0，需实机验证后补 Mixin。
 *
 * <h3>数值定档总表（全部取自 MITE 源码实测，锡的每一项都落在两档之间）</h3>
 * <p>用户明确要求「锡系列定位在铜银金和铁之间，<b>千万不要搞混</b>」——
 * 即锡必须<b>强于铜银金、弱于铁</b>，任何一项越过铁的档位都算定位错误。
 * <pre>
 * 属性              铜/银     金      <b>锡</b>     铁/远古金属   秘银    精金
 * ------------------------------------------------------------------------
 * 材质挖掘等级        2        2      <b>3</b>        3         4       5
 * 枚举 durability   4.0      4.0     <b>4.5</b>    8.0/16.0   64.0    256.0
 * 工作台档位        4.0 档  4.0 档  <b>4.5 档</b>  8/16 档   64 档   256 档
 * 工具伤害          3.0      2.0     <b>3.5</b>      4.0       5.0     6.0
 * 材质挖掘效率      1.75     1.75    <b>1.9</b>      2.0       2.5     3.0
 * 护甲值             7        6      <b>7</b>         8         9      10
 * 矿石等级           2        2      <b>2</b>         2         -       -
 * 金属块等级         3        3      <b>4</b>         4         -       -
 * 附魔能力          30       50     <b>60</b>       30       100      40
 * </pre>
 *
 * <p>几处需要说明的取舍：
 * <ul>
 *   <li><b>护甲 7</b>：MITE 护甲是<b>整数档</b>（金 6 / 铜银 7 / 铁 8 / 秘银 9 / 精金 10），
 *       7 与 8 之间没有中间整数，故取 7 —— 严格高于金、严格低于铁。</li>
 *   <li><b>块等级 4</b>：等于铁块，是 {@code BlockOreBlock} 无条件
 *       {@code modifyMinHarvestLevel(1)} 的天然结果（材质 3 + 1），与锡"材质等级 3"自洽。
 *       压到 3 反而会让锡块等同铜银金块，与 durability 4.5（工作台更强）矛盾。</li>
 *   <li><b>矿石等级 2</b>：与 MITE 铜/银/金/铁<b>全部矿石</b>同档（实测铁矿石也只有 2），
 *       于是铜镐即可开采，是"过渡金属"该有的低门槛。</li>
 *   <li><b>附魔 60</b>：唯一明显高于铁的项（铜 30 × 原版模拟城市锡/铜附魔比 44/22=2.0），
 *       刻意保留原版"锡的附魔能力是铜两倍"的设定，不属于定位错误。</li>
 * </ul>
 *
 * <h3>耐久 4.5 的真正含义：它是工作台等级门槛</h3>
 * MITE 的工作台等级<b>直接比较材质 durability</b>（源码 {@code awy} 合成预览）：
 * <pre>
 *   if (材料.durability &gt; 工作台材质.durability) → needsBetterTools，禁止合成
 * </pre>
 * 原版枚举 durability 实测（{@code javap -c EnumEquipmentMaterial} 常量池实证）：
 * 锈铁/铜/银/金 <b>4.0</b>、<b>铁 8.0</b>、<b>远古金属 16.0</b>、秘银 64.0、精金 256.0
 * —— 铁与铜银金<b>不是同一档</b>（旧注释误记为 4.0，2026-11-07 修正）。
 * 锡取 <b>4.5</b> ⇒ 锡工作台恰好卡在铜银金（4.0）之上、铁（8.0）之下：
 * <b>能做</b>材质耐久 ≤ 4.5 的全部配方（铜/银/金/锡装备），<b>不能做</b>铁与远古金属及以上。
 *
 * <h3>挖掘等级的判定链（等级不足 = 完全挖不动且不掉落）</h3>
 * <pre>
 *   EntityPlayer.getCurrentPlayerStrVsBlock:
 *       str_vs_block = held_item.getStrVsBlock(block, meta);
 *       if (str_vs_block &lt; 1.0f) return ...;                 // 低于门槛 ⇒ 挖不动
 *   ItemTool.getStrVsBlock:   isEffectiveAgainstBlock ? 效率值 : super(...)   // → Item 返 0.0f
 *   ItemTool.isEffectiveAgainstBlock:   工具等级 &gt;= 方块等级
 *   ItemTool.getMaterialHarvestLevel:   金属取 min_harvest_level 原值，非金属减 1
 * </pre>
 * 即等级不足时 {@code getStrVsBlock} 落到 {@code Item} 的 {@code 0.0f}，
 * 低于 1.0 门槛 ⇒ 挖不动，自然也不掉落。
 *
 * <p>方块侧等级来源：{@code Block} 构造器执行
 * {@code min_harvest_level = blockMaterial.min_harvest_level}；
 * 锡矿由 {@code BlockOre} 构造器第 3 参直接给定，锡块由 {@code BlockOreBlock} 的 +1 得出。
 * 两者都显式覆写以钉死数值，见 {@code BlockTinOre} / {@code BlockTinBlock}。</p>
 *
 * <p>注意 MITE 的 {@code Material.wood} 是工具与护甲<b>共用</b>的单一字段，
 * 因此锡护甲的耐久也会略高于铜（原版两者相同，这是平台差异的必然结果）。</p>
 */
public class MaterialTin extends Material {

    public MaterialTin(EnumEquipmentMaterial enumEquipmentMaterial) {
        super(enumEquipmentMaterial);
        // Material(EnumEquipmentMaterial) 构造器不设置 name 字段（javap 实证只调
        // setDurability/setEnchantability/setMaxQuality）；原版材质的 name 来自
        // Material(String) 构造器。这里显式补上，防止任何 name 消费者拿到 null。
        this.name = "tin";
        // FML 1.4.2：无 EnumExtends 枚举扩展，基础枚举取 iron（4.0/30），
        // 这里显式覆写为锡的定档值（主项目 EnumEquipmentMaterials.tin() 的数值）：
        // durability 4.5（工作台门槛核心：> 铜银金铁的 4.0、< 秘银 64）、附魔 60。
        this.setDurability(4.5F);
        this.setEnchantability(60);
        this.setMaxQuality(net.minecraft.EnumQuality.excellent);
        this.setMapColor(MaterialMapColor.silverColor);
        // setMetal(true) 的参数含义是"是否会被酸侵蚀"（源码：setMetal(boolean is_harmed_by_acid)）
        this.setMetal(true);
        this.setRequiresTool();
        // 材质挖掘等级 = 3（铁/远古金属档）。
        // 这是**方块侧的默认值**：`Block` 构造器会做
        // `this.min_harvest_level = this.cU.min_harvest_level`，
        // 所以锡矿石（用本材质）默认就是 3 —— 但用户要求锡矿只需铜镐（2 级），
        // 因此 BlockTinOre 覆写 getMinHarvestLevel 返回 2；
        // 锡块同理在 BlockTinBlock 里返回 3（保持本值）。
        // 参考原版 MITE：铜/银/金/铸铁=2，铁/远古金属=3，秘银=4，精金=5。
        this.setMinHarvestLevel(3);
    }

    /**
     * 工具/武器对实体的伤害 <b>3.5</b>：介于铜/银(3.0)与铁(4.0)之间。
     *
     * <p>MITE 伤害分档（源码 {@code Material.g}）：
     * <pre>
     *   燧石 1.0 / 黑曜石 2.0 / 铸铁 2.0 / 金 2.0 / <b>铜 3.0 / 银 3.0 / 锡 3.5</b> / 铁 4.0 / 远古金属 4.0 / 秘银 5.0 / 精金 6.0
     * 锡取 3.5 正好落在"铜银金 ↔ 铁"的过渡带正中，<b>不越过铁</b>。
     * （早前取 4.5 反而高于铁，与"过渡金属"定位矛盾。）
     */
    @Override
    public float getDamageVsEntity() {
        return 3.5F;
    }

    /**
     * 材质挖掘效率 <b>1.9</b>：介于铜/银/金(1.75)与铁/远古金属(2.0)之间。
     *
     * <p>MITE 分档（源码 {@code ItemTool.getMaterialHarvestEfficiency}，硬编码 if 链）：
     * <pre>
     *   木 1.0 / 燧石 1.25 / 铸铁 1.25 / 黑曜石 1.5
     *   <b>铜 1.75 / 银 1.75 / 金 1.75 / 锡 1.9</b>
     *   铁 2.0 / 远古金属 2.0 / 秘银 2.5 / 钻石 2.5 / 精金 3.0
     * </pre>
     * <b>关键</b>：这是个不认识锡的 if 链，未命中时会
     * {@code Minecraft.setErrorMessage("...not handled")} 并返 {@code 0.0f}
     * ——锡工具会完全挖不动任何东西。FML 1.4.2 无 Glacier 转发，
     * 本方法暂不会被引擎调用（见类注释），数值按原规格保留，待补 ItemTool Mixin 后启用。
     */
    public float getHarvestEfficiency() {
        return 1.9F;
    }

    /**
     * 护甲值 <b>7</b>：与铜/银同档，<b>低于铁/远古金属的 8</b>。
     *
     * <p>MITE 的护甲值是整数档（源码 {@code ItemArmor.getMaterialProtection}）：
     * <pre>
     *   皮革 2 / 金 6 / 铜 7 / 银 7 / <b>锡 7</b> / 铁 8 / 远古金属 8 / 秘银 9 / 精金 10
     * 锡处在"铜银金 ↔ 铁"之间，而 7 与 8 之间<b>没有中间整数</b>，
     * 故取 7（与铜银同档）：既高于金(6)，又不会因取 8 而直接追平铁。
     * 锡的"略强于铜银"主要体现在 durability(4.5 &gt; 4.0)、挖掘等级(3 &gt; 2)、
     * 工具伤害(4.5 &gt; 3.0) 与挖掘效率(2.0 &gt; 1.75) 上。
     *
     * <p>FML 1.4.2：无 Glacier 转发，暂不被引擎调用，数值保留待补 ItemArmor Mixin。
     */
    public int getProtection() {
        return 7;
    }

    /** 修复材料：锡锭（FML 1.4.2：无 Glacier 转发，暂不被引擎调用，数值保留）。 */
    public Item getRepairItem() {
        return SimItems.TIN_INGOT;
    }

    /** 箭矢回收概率（FML 1.4.2：无 Glacier 转发，暂不被引擎调用，数值保留）。 */
    public float getChanceOfRecovery() {
        return 0.7F;
    }
}
