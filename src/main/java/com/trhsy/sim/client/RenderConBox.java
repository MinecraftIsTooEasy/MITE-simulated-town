package com.trhsy.sim.client;

import com.trhsy.sim.entity.EntityConBox;
import net.minecraft.Entity;
import net.minecraft.FontRenderer;
import net.minecraft.Minecraft;
import net.minecraft.ResourceLocation;
import net.minecraft.Tessellator;
import org.lwjgl.opengl.GL11;

/**
 * 悬浮构建箱渲染器（客户端专用，对应原版 {@code loader/render/RenderConBox}）。
 *
 * <p>原版用 {@code ModelConBox} + {@code textures/models/entity_con_box.png}，
 * 但该纹理在原版 jar 内并不存在；MITE 1.6.4 亦无 {@code ModelRenderer} 所需的新版顶点格式。
 * 这里改用 1.6.4 原生 Tessellator 绘制半透明金色立方体（悬浮 + 正弦摆动 + 绕 Y 轴自转），
 * 并按原版 offset 在上方 billboard 显示施工需求文字。</p>
 */
public class RenderConBox extends net.minecraft.Render {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation("sim", "textures/models/entity_con_box.png");

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTick) {
        if (!(entity instanceof EntityConBox box)) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null || this.renderManager == null) {
            return;
        }
        // 原版 RenderConBox:32-34：正弦摆动
        double ox = Math.sin(box.boxYaw / 20.0F) / 10.0;
        double oy = Math.sin(box.boxYaw / 10.0F) / 10.0;
        double oz = Math.cos(box.boxYaw / 20.0F) / 10.0;
        float px = (float) x + 0.5F;
        float py = (float) y + 1.5F;
        float pz = (float) z + 0.5F;

        GL11.glPushMatrix();
        GL11.glTranslatef(px + (float) ox, py + (float) oy, pz + (float) oz);
        GL11.glRotatef(box.boxYaw, 0.0F, 1.0F, 0.0F);
        drawCube(0.5F);
        GL11.glPopMatrix();

        String label = box.displayLabel();
        if (label != null && !label.isEmpty() && box.getDistanceToEntity(mc.thePlayer) < 24.0D) {
            displayText(label, 0.02F, 0xD0D0FF, px + 1.0F, (float) y + 2.5F, pz);
        }
    }

    /** 画一个中心在原点的半透明立方体（0.5 半边长，对应原版 scale 0.5 × 16 像素）。 */
    private static void drawCube(float r) {
        Tessellator tes = Tessellator.instance;
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDepthMask(false);
        tes.startDrawing(GL11.GL_QUADS);
        // 顶面
        quad(tes, -r, r, -r, -r, r, r, r, r, r, r, r, -r, 0.95F, 0.82F, 0.30F, 0.45F);
        // 底面
        quad(tes, -r, -r, r, -r, -r, -r, r, -r, -r, r, -r, r, 0.70F, 0.58F, 0.20F, 0.45F);
        // 北面
        quad(tes, -r, -r, -r, -r, r, -r, r, r, -r, r, -r, -r, 0.85F, 0.70F, 0.25F, 0.45F);
        // 南面
        quad(tes, r, -r, r, r, r, r, -r, r, r, -r, -r, r, 0.85F, 0.70F, 0.25F, 0.45F);
        // 西面
        quad(tes, -r, -r, r, -r, r, r, -r, r, -r, -r, -r, -r, 0.75F, 0.62F, 0.22F, 0.45F);
        // 东面
        quad(tes, r, -r, -r, r, r, -r, r, r, r, r, -r, r, 0.75F, 0.62F, 0.22F, 0.45F);
        tes.draw();
        GL11.glDepthMask(true);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
    }

    private static void quad(Tessellator tes,
                             double x1, double y1, double z1, double x2, double y2, double z2,
                             double x3, double y3, double z3, double x4, double y4, double z4,
                             float cr, float cg, float cb, float ca) {
        tes.setColorRGBA_F(cr, cg, cb, ca);
        tes.addVertex(x1, y1, z1);
        tes.addVertex(x2, y2, z2);
        tes.addVertex(x3, y3, z3);
        tes.addVertex(x4, y4, z4);
    }

    /** 按原版 RenderConBox.displayText 的 billboard 方式绘制施工进度文字。 */
    private void displayText(String s, float scale, int color, float x, float y, float z) {
        FontRenderer font = this.getFontRendererFromRenderManager();
        if (font == null) {
            return;
        }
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
        Tessellator tes = Tessellator.instance;
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        tes.startDrawing(GL11.GL_QUADS);
        tes.setColorRGBA_F(0.0F, 0.0F, 0.0F, 0.25F);
        tes.addVertex(-half - 1, -1.0, 0.0);
        tes.addVertex(-half - 1, 8.0, 0.0);
        tes.addVertex(half + 1, 8.0, 0.0);
        tes.addVertex(half + 1, -1.0, 0.0);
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

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TEXTURE;
    }
}
