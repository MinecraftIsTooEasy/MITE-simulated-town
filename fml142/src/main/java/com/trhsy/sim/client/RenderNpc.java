package com.trhsy.sim.client;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.entity.EntityNpc;
import com.trhsy.sim.npc.SimNpcText;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.Entity;
import net.minecraft.Minecraft;
import net.minecraft.avi;
import net.minecraft.bbj;
import net.minecraft.bgl;
import net.minecraft.bgu;
import net.minecraft.bjo;
import org.lwjgl.opengl.GL11;

/**
 * 市民渲染器（客户端专用，FML 1.4.2 版——类名/方法名按 MITF 运行时命名体系）。
 *
 * <p>javap 实证（{@code fml142/libs/mite-mcp.jar}）：{@code bgu} = RenderBiped、
 * {@code bgm} = Render（字段 {@code b} = {@code bgl} RenderManager、{@code a()} =
 * getFontRendererFromRenderManager）、{@code bgl.j/k} = playerViewY / playerViewX、
 * {@code bbj} = ModelBiped、{@code bjo} = ResourceLocation、{@code avi} = FontRenderer
 * （{@code a(String)} = getStringWidth、{@code a(String,int,int,int)} = drawString）。</p>
 *
 * <p>纹理钩子是 {@code a(Entity)}（原 RIC 侧 {@code getEntityTexture}，MITF 运行时为混淆名）。
 * 皮肤路径必须带 {@code textures/} 前缀（MITE 的 ResourceLocation path 段
 * 是相对 {@code assets/<domain>/} 的完整路径，见 RIC 版排障记录）。</p>
 *
 * <h2>头顶信息（2026-11-08 按原版补齐）</h2>
 * <p>原版 {@code loader/render/RenderEntityFolk.java:75-166} 在 {@code doRender} 之后
 * 调 {@code doRenderFolk()}，按距离与年龄画 3/2/6 行文字；数据来自每秒同步一次的
 * {@code NpcIdentity}。本树把同一套数据放在 {@link EntityNpc} 的 DataWatcher 上
 * （见 {@code EntityNpc.syncDisplayFrom}），显示规则逐条对齐原版：</p>
 * <ul>
 *   <li>{@code dist < 20} 才显示；未成年（{@code age < maturityAge}）3 行；</li>
 *   <li>成年 {@code 4 <= dist < 20} 两行；{@code dist < 4} 六行
 *       （姓名+年龄 / 状态 / 职业 / 住房 / 关系 / 饥饿）；</li>
 *   <li>姓名行 0.03F 白色，其余 0.02F 黄色；行距 0.3F；billboard 双向旋转。</li>
 * </ul>
 *
 * <p><b>与主树的唯一实现差异</b>：fml142 的 {@code mite-mcp.jar} 没有可直接引用的
 * {@code Tessellator}（只有 {@code TessellatorMITE}），故不画主树那层 0.25 半透明黑底，
 * 文字的双遍绘制（关/开深度）仍保留，可读性由原版同样的双遍绘制保证。</p>
 *
 * <p>本类只能在客户端加载，注册动作放在 {@code SimClientEvent}。</p>
 */
public class RenderNpc extends bgu {

    private static final String DEFAULT_SKIN = "default.png";
    private static final String SKIN_PATH_PREFIX = "textures/skins/";

    /** 外观名 → bjo，避免每帧新建对象。 */
    private static final Map<String, bjo> SKIN_CACHE = new HashMap<String, bjo>();

    /** 诊断日志打印次数上限，避免刷屏。 */
    private static int DEBUG_COUNT = 0;

    public RenderNpc() {
        super(new bbj(0.0F), 0.5F);
    }

    /** RenderLiving 抽象方法；本渲染器动态取皮，留空。 */
    @Override
    protected void setTextures() {
    }

    @Override
    protected bjo a(Entity entity) {
        String file = DEFAULT_SKIN;
        if (entity instanceof EntityNpc) {
            String skin = ((EntityNpc) entity).getSkinName();
            if (skin != null && !skin.isEmpty()) {
                file = skin.endsWith(".png") ? skin : skin + ".png";
            }
        }
        bjo loc = SKIN_CACHE.get(file);
        if (loc == null) {
            loc = new bjo("minecraft", SKIN_PATH_PREFIX + file, false);
            SKIN_CACHE.put(file, loc);
        }
        if (DEBUG_COUNT < 3) {
            DEBUG_COUNT++;
            SimMod.LOGGER.info("[Sim][诊断] 渲染市民: skinName=" + file);
        }
        return loc;
    }

    // ------------------------------------------------------------ 头顶信息

    /**
     * 覆写渲染入口（{@code bgu.a(Entity,double,double,double,float,float)}，
     * javap 实证为 public）：先画实体，再画头顶文字。
     */
    @Override
    public void a(Entity entity, double x, double y, double z, float yaw, float partialTick) {
        super.a(entity, x, y, z, yaw, partialTick);
        if (entity instanceof EntityNpc) {
            try {
                this.renderNpcInfo((EntityNpc) entity, x, y, z);
            } catch (Throwable t) {
                // 渲染期绝不能因为文案/数据异常把客户端拖崩（原版同样整体 try/catch）
                SimMod.LOGGER.warn("[Sim] 绘制市民头顶信息失败: {}", t.toString());
            }
        }
    }

    /**
     * 原版 {@code RenderEntityFolk.doRenderFolk()} 的 1.6.4 实现。
     * 常量与坐标偏移全部照抄原版（见 {@link SimNpcText}）。
     */
    private void renderNpcInfo(EntityNpc npc, double x, double y, double z) {
        // ⚠ 不能写 this.b：混淆类 bgm 里同时存在「protected bgl b」和「float[] b」
        // 两个同名不同描述符的字段（javap 实证），Java 源码无法消歧，编译器会选到
        // 包级私有的 float[] b 并报「不是公共的」。改用 RenderManager 静态单例 bgl.a。
        bgl rm = net.minecraft.bgl.a;
        if (rm == null) {
            return;
        }
        // 原版用 npc.getDistanceToEntity(mc.thePlayer)；fml142 的 Minecraft.w().h
        // 即 thePlayer（javap: public net.minecraft.ClientPlayer h）。
        // 单例/玩家未就绪时退回渲染相对坐标（相机到实体的距离）。
        double dist;
        Minecraft mc = Minecraft.w();
        if (mc != null && mc.h != null) {
            dist = npc.getDistanceToEntity(mc.h);
        } else {
            dist = Math.sqrt(x * x + y * y + z * z);
        }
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
            this.displayText(npc.displayStatus(), SimNpcText.LINE_SCALE, SimNpcText.LINE_COLOR,
                    px, baseY - 0.7F, pz);
            this.displayText(npc.displayHunger(), SimNpcText.LINE_SCALE, SimNpcText.LINE_COLOR,
                    px, baseY - 1.0F, pz);
        } else if (dist >= SimNpcText.DETAIL_DISTANCE) {
            // 原版 :104-106，成年中距离 2 行
            this.displayText(nameLine, SimNpcText.NAME_SCALE, SimNpcText.NAME_COLOR,
                    px, baseY, pz);
            this.displayText(npc.displayStatus(), SimNpcText.LINE_SCALE, SimNpcText.LINE_COLOR,
                    px, baseY - 0.3F, pz);
        } else {
            // 原版 :107-113，成年近距离 6 行（步长 0.3F 自上而下）
            this.displayText(nameLine, SimNpcText.NAME_SCALE, SimNpcText.NAME_COLOR,
                    px, baseY + 1.5F, pz);
            this.displayText(npc.displayStatus(), SimNpcText.LINE_SCALE, SimNpcText.LINE_COLOR,
                    px, baseY + 1.2F, pz);
            this.displayText(npc.displayJob(), SimNpcText.LINE_SCALE, SimNpcText.LINE_COLOR,
                    px, baseY + 0.9F, pz);
            this.displayText(npc.displayHouse(), SimNpcText.LINE_SCALE, SimNpcText.LINE_COLOR,
                    px, baseY + 0.6F, pz);
            this.displayText(npc.displayRelation(), SimNpcText.LINE_SCALE, SimNpcText.LINE_COLOR,
                    px, baseY + 0.3F, pz);
            this.displayText(npc.displayHunger(), SimNpcText.LINE_SCALE, SimNpcText.LINE_COLOR,
                    px, baseY, pz);
        }
    }

    /**
     * 原版 {@code RenderEntityFolk.displayText()}（:130-166）的 1.6.4 等价实现：
     * 平移到实体头顶 → 双向 billboard 旋转 → 缩放 → 文字画两遍（关/开深度）。
     *
     * <p>{@code bgl.a.j} = playerViewY、{@code bgl.a.k} = playerViewX（javap 实证）。
     * 本树不画背景板，原因见类注释。</p>
     */
    private void displayText(String s, float scale, int color, float x, float y, float z) {
        if (s == null || s.isEmpty()) {
            return;
        }
        avi font = this.a();
        bgl rm = net.minecraft.bgl.a;
        if (font == null || rm == null) {
            return;
        }
        int half = font.a(s) / 2;
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y + 2.3F, z);
        GL11.glNormal3f(0.0F, 1.0F, 0.0F);
        GL11.glRotatef(-rm.j, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(rm.k, 1.0F, 0.0F, 0.0F);
        GL11.glScalef(-scale, -scale, scale);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDepthMask(false);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        font.a(s, -half, 0, color);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(true);
        font.a(s, -half, 0, color);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glPopMatrix();
    }
}
