package com.trhsy.sim.client;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.entity.EntityNpc;
import com.trhsy.sim.npc.SimNpcText;
import net.minecraft.Entity;
import net.minecraft.FontRenderer;
import net.minecraft.Minecraft;
import net.minecraft.Icon;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.ModelBiped;
import net.minecraft.RenderBiped;
import net.minecraft.RenderItem;
import net.minecraft.ResourceLocation;
import net.minecraft.Tessellator;
import net.minecraft.TextureMap;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;

/**
 * 市民渲染器（客户端专用）。
 *
 * <p>用 MITE 现成的 {@code RenderBiped} + {@code ModelBiped}，与玩家模型同形。</p>
 *
 * <p><b>皮肤</b>：直接用原版 jar 里 {@code assets/sim/skins/} 的 131 张（已全部迁入本项目），
 * 尺寸均为 **64×32**——正是 1.6.4 的玩家皮肤格式，**无需转换**。</p>
 *
 * <h3>路径必须带 {@code textures/} 前缀（2026-10-05 修正的关键坑）</h3>
 * MITE 的实体纹理路径约定与方块/物品<strong>不同</strong>，源码实证（{@code RenderPig}）：
 * <pre>
 *   this.setTexture(0, "textures/entity/pig/pig");   // ← 自带 textures/ 目录层
 *   this.setTexture(1, "textures/entity/pig/sick");
 * </pre>
 * 即 {@code ResourceLocation} 的 path 段是<strong>相对 {@code assets/<domain>/} 的完整路径</strong>。
 * 因此本类必须用 {@code new ResourceLocation("sim", "textures/skins/" + file)}。
 *
 * <h2>头顶信息（2026-11-08 按原版补齐）</h2>
 * <p>原版 {@code loader/render/RenderEntityFolk.java:75-166} 在 {@code doRender} 之后
 * 调 {@code doRenderFolk()}，按距离与年龄画 2/3/6 行文字；数据来自每秒同步一次的
 * {@code NpcIdentity}。本树把同一套数据放在 {@link EntityNpc} 的 DataWatcher 上
 * （见 {@code EntityNpc.syncDisplayFrom}），<b>显示规则逐条对齐原版</b>：</p>
 * <ul>
 *   <li>{@code dist < 20} 才显示；未成年（{@code age < maturityAge}）3 行；</li>
 *   <li>成年 {@code 4 <= dist < 20} 两行；{@code dist < 4} 六行
 *       （姓名+年龄 / 状态 / 职业 / 住房 / 关系 / 饥饿）；</li>
 *   <li>姓名行 0.03F 白色，其余 0.02F 黄色；行距 0.3F；billboard 双向旋转。</li>
 *   <li>状态/职业/住房/关系/饥饿 5 行文案在绘制前经 {@link SimNpcTextLocalizer}
 *       还原成原版 lang 键并本地化，对齐原版 {@code TextComponentTranslation}。</li>
 * </ul>
 *
 * <p>本类只能在客户端加载，注册动作放在 {@code SimClientEvent}。</p>
 */
public class RenderNpc extends RenderBiped {

    private static final String DEFAULT_SKIN = "default.png";

    /** 皮肤目录（MITE 约定：path 段自带 {@code textures/}，见类注释）。 */
    private static final String SKIN_PATH_PREFIX = "textures/skins/";

    /** 外观名 → ResourceLocation，避免每帧新建对象。 */
    private static final Map<String, ResourceLocation> SKIN_CACHE = new HashMap<>();

    /** 手持物图标绘制器（MITE 1.6.4 无 3D 手持模型，用图集图标绘制，对应原版 folk.holding）。 */
    private static final RenderItem HELD_ITEM_RENDER = new RenderItem();

    public RenderNpc() {
        super(new ModelBiped(0.0F), 0.5F);
    }

    /** MITE 要求实现；本渲染器改为动态取皮，故留空。 */
    @Override
    protected void setTextures() {
        // 不预注册：皮肤在 getEntityTexture 中按市民外观动态解析
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        String file = DEFAULT_SKIN;
        if (entity instanceof EntityNpc) {
            String skin = ((EntityNpc) entity).getSkinName();
            if (skin != null && !skin.isEmpty()) {
                file = skin.endsWith(".png") ? skin : skin + ".png";
            }
        }
        // verify=false：跳过 ResourceLocation 的存在性预检。
        ResourceLocation loc = SKIN_CACHE.computeIfAbsent(file,
                f -> new ResourceLocation("sim", SKIN_PATH_PREFIX + f, false));
        if (DEBUG_COUNT < 3) {
            DEBUG_COUNT++;
            SimMod.LOGGER.info("[Sim][诊断] 渲染市民: skinName={} -> ResourceLocation({})", file, loc.toString());
        }
        return loc;
    }

    /** 诊断日志打印次数上限，避免刷屏。 */
    private static int DEBUG_COUNT = 0;

    // ------------------------------------------------------------ 头顶信息

    /**
     * 覆写渲染入口：先画实体，再画头顶文字。
     *
     * <p>{@code RenderBiped.doRender(Entity,double,double,double,float,float)} 已由
     * javap 实证为 public，覆写后走 {@code super.doRender} 不改动原版模型/装备渲染。</p>
     */
    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTick) {
        // 摆臂：对应原版 RenderEntityFolk:117-122 按手持物设 armPose。
        // MITE 1.6.4 无 ArmPose，改用 ModelBiped.heldItemRight（ModelBiped:121-126 读它做持物摆臂）。
        // 主树没有锡工具物品，但"有职业/在岗"就代表手上有活计——据此摆出持物姿势，
        // 失业闲逛则空手正常摆臂。必须在 super.doRender（内部 model.render）之前设置。
        if (entity instanceof EntityNpc) {
            EntityNpc npc = (EntityNpc) entity;
            boolean busy = npc.getData() != null && npc.getData().hasActiveWork();
            this.modelBipedMain.heldItemRight = busy ? 1 : 0;
            this.modelBipedMain.heldItemLeft = 0;
        }
        super.doRender(entity, x, y, z, yaw, partialTick);
        if (entity instanceof EntityNpc) {
            try {
                this.renderHolding((EntityNpc) entity, x, y, z, yaw);
            } catch (Throwable t) {
                SimMod.LOGGER.warn("[Sim] 绘制市民手持物失败: {}", t.toString());
            }
            try {
                this.renderNpcInfo((EntityNpc) entity, x, y, z);
            } catch (Throwable t) {
                // 渲染期绝不能因为文案/数据异常把客户端拖崩（原版同样整体 try/catch）
                SimMod.LOGGER.warn("[Sim] 绘制市民头顶信息失败: {}", t.toString());
            }
        }
    }

    /**
     * 原版 {@code NpcData.holding} 的 1.6.4 绘制：按职业把工具图标画在市民右手处。
     *
     * <p>MITE 的 {@code RenderItem} 只有 {@code renderIcon}（2D 图集图标），没有 1.7+ 的
     * 3D 手持模型；这里取 {@code Item.getIconIndex} 并绑定 {@code getSpriteNumber()} 对应图集，
     * 用与头顶文字相同的 billboard 方式贴在右手位置，整体 try/catch 兜底。</p>
     */
    private void renderHolding(EntityNpc npc, double x, double y, double z, float yaw) {
        int itemId = npc.displayHolding();
        if (itemId < 0 || itemId >= Item.itemsList.length) {
            return;
        }
        Item item = Item.itemsList[itemId];
        if (item == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.getTextureManager() == null || this.renderManager == null) {
            return;
        }
        Icon icon = item.getIconIndex(new ItemStack(itemId, 1));
        if (icon == null) {
            return;
        }
        double rad = Math.toRadians(yaw);
        float right = (float) (Math.cos(rad) * 0.42D);
        float front = (float) (Math.sin(rad) * 0.42D);
        GL11.glPushMatrix();
        GL11.glTranslatef((float) x + right, (float) y + 1.15F, (float) z + front);
        GL11.glRotatef(-this.renderManager.playerViewY, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(this.renderManager.playerViewX, 1.0F, 0.0F, 0.0F);
        GL11.glScalef(-0.03F, -0.03F, 0.03F);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        mc.getTextureManager().bindTexture(item.getSpriteNumber() == 0
                ? TextureMap.locationBlocksTexture : TextureMap.locationItemsTexture);
        HELD_ITEM_RENDER.renderIcon(-8, -16, icon, 16, 16);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glPopMatrix();
    }

    /**
     * 原版 {@code RenderEntityFolk.doRenderFolk()} 的 1.6.4 实现。
     * 常量与坐标偏移全部照抄原版（见 {@link SimNpcText}）。
     */
    private void renderNpcInfo(EntityNpc npc, double x, double y, double z) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null || this.renderManager == null) {
            return;
        }
        double dist = npc.getDistanceToEntity(mc.thePlayer);
        if (dist >= SimNpcText.DISPLAY_DISTANCE) {
            return;
        }

        int age = npc.displayAge();
        int maturity = npc.displayMaturityAge();
        boolean child = age < maturity;

        // 原版 :88-90 → f2=1.6F, f3=0.01666667F*f2, f6=0.2F
        final float f3 = 0.01666667F * 1.6F;
        final float f6 = 0.2F;
        final float baseY = (float) y + f3 + f6;
        final float px = (float) x;
        final float pz = (float) z;
        String nameLine = npc.getEntityName() + " (" + age + ")";

        if (child) {
            // 原版 :100-103，未成年 3 行
            this.displayText(nameLine, SimNpcText.NAME_SCALE, SimNpcText.NAME_COLOR,
                    px, baseY - 0.4F, pz);
            this.displayText(SimNpcTextLocalizer.localize(npc.displayStatus()),
                    SimNpcText.LINE_SCALE, SimNpcText.LINE_COLOR, px, baseY - 0.7F, pz);
            this.displayText(SimNpcTextLocalizer.localize(npc.displayHunger()),
                    SimNpcText.LINE_SCALE, SimNpcText.LINE_COLOR, px, baseY - 1.0F, pz);
        } else if (dist >= SimNpcText.DETAIL_DISTANCE) {
            // 原版 :104-106，成年中距离 2 行
            this.displayText(nameLine, SimNpcText.NAME_SCALE, SimNpcText.NAME_COLOR,
                    px, baseY, pz);
            this.displayText(SimNpcTextLocalizer.localize(npc.displayStatus()),
                    SimNpcText.LINE_SCALE, SimNpcText.LINE_COLOR, px, baseY - 0.3F, pz);
        } else {
            // 原版 :107-113，成年近距离 6 行（步长 0.3F 自上而下）
            this.displayText(nameLine, SimNpcText.NAME_SCALE, SimNpcText.NAME_COLOR,
                    px, baseY + 1.5F, pz);
            this.displayText(SimNpcTextLocalizer.localize(npc.displayStatus()),
                    SimNpcText.LINE_SCALE, SimNpcText.LINE_COLOR, px, baseY + 1.2F, pz);
            this.displayText(SimNpcTextLocalizer.localize(npc.displayJob()),
                    SimNpcText.LINE_SCALE, SimNpcText.LINE_COLOR, px, baseY + 0.9F, pz);
            this.displayText(SimNpcTextLocalizer.localize(npc.displayHouse()),
                    SimNpcText.LINE_SCALE, SimNpcText.LINE_COLOR, px, baseY + 0.6F, pz);
            this.displayText(SimNpcTextLocalizer.localize(npc.displayRelation()),
                    SimNpcText.LINE_SCALE, SimNpcText.LINE_COLOR, px, baseY + 0.3F, pz);
            this.displayText(SimNpcTextLocalizer.localize(npc.displayHunger()),
                    SimNpcText.LINE_SCALE, SimNpcText.LINE_COLOR, px, baseY, pz);
        }
    }

    /**
     * 原版 {@code RenderEntityFolk.displayText()}（:130-166）的 1.6.4 等价实现：
     * 平移到实体头顶 → 双向 billboard 旋转 → 缩放 → 半透明黑底 → 文字画两遍（关/开深度）。
     *
     * <p>原版背景板 alpha=0（实际全透明），这里给 0.25 黑底以保证中文在亮背景下可读。</p>
     */
    private void displayText(String s, float scale, int color, float x, float y, float z) {
        if (s == null || s.isEmpty()) {
            return;
        }
        FontRenderer font = this.getFontRendererFromRenderManager();
        if (font == null) {
            return;
        }
        Tessellator tes = Tessellator.instance;
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y + 2.3F, z);
        GL11.glNormal3f(0.0F, 1.0F, 0.0F);
        GL11.glRotatef(-this.renderManager.playerViewY, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(this.renderManager.playerViewX, 1.0F, 0.0F, 0.0F);
        GL11.glScalef(-scale, -scale, scale);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDepthMask(false);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        int half = font.getStringWidth(s) / 2;
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        tes.startDrawingQuads();
        tes.setColorRGBA_F(0.0F, 0.0F, 0.0F, 0.25F);
        tes.addVertex((double) (-half - 1), -1.0D, 0.0D);
        tes.addVertex((double) (-half - 1), 8.0D, 0.0D);
        tes.addVertex((double) (half + 1), 8.0D, 0.0D);
        tes.addVertex((double) (half + 1), -1.0D, 0.0D);
        tes.draw();
        GL11.glEnable(GL11.GL_TEXTURE_2D);

        font.drawString(s, -half, 0, color);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(true);
        font.drawString(s, -half, 0, color);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glPopMatrix();
    }
}
