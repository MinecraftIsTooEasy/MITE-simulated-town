package com.trhsy.sim.mixin;

import com.trhsy.sim.client.SimBlueprintPreview;
import net.minecraft.EntityRenderer;
import net.minecraft.Minecraft;
import net.minecraft.Tessellator;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 建筑蓝图占地 3D 预览线框（客户端，对齐原版 {@code EventLoader.onWorldRenderLast} /
 * {@code drawBoundingBox}：{@code loader/EventLoader.java:182-259}）。
 *
 * <p>FML 3.4.2 没有 {@code RenderWorldLastEvent}，故在 MITE {@code EntityRenderer.renderWorld}
 * RETURN 处绘制。此处相机旋转与平移（{@code setupCameraTransform → orientCamera}）仍在矩阵栈上，
 * 因此直接以世界坐标提交顶点即可；{@code Tessellator} 的 {@code xOffset/yOffset/zOffset}
 * 需临时归零，否则 {@code addVertex} 会再减一次玩家坐标。</p>
 *
 * <p>只放 {@code sim.mixins.json} 的 {@code client} 段，专用服不加载本类。</p>
 */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {

    @Shadow
    private Minecraft mc;

    @Inject(method = "renderWorld(FJ)V", at = @At("RETURN"))
    private void sim$drawBlueprintPreview(float partialTicks, long finishTimeNano, CallbackInfo ci) {
        if (!SimBlueprintPreview.active || mc == null || mc.thePlayer == null) {
            return;
        }
        try {
            double minX = SimBlueprintPreview.minX;
            double minY = SimBlueprintPreview.minY;
            double minZ = SimBlueprintPreview.minZ;
            double maxX = SimBlueprintPreview.maxX;
            double maxY = SimBlueprintPreview.maxY;
            double maxZ = SimBlueprintPreview.maxZ;

            GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glLineWidth(Math.max(1.0F, 5.0F));
            GL11.glColor4f(1.0F, 0.0F, 0.0F, 0.3F);

            Tessellator t = Tessellator.instance;
            double ox = t.xOffset;
            double oy = t.yOffset;
            double oz = t.zOffset;
            try {
                t.setTranslation(0.0D, 0.0D, 0.0D);
                t.startDrawing(GL11.GL_LINES);
                t.setColorRGBA_F(1.0F, 0.0F, 0.0F, 0.3F);
                // 底面四条边
                edge(t, minX, minY, minZ, maxX, minY, minZ);
                edge(t, minX, minY, maxZ, maxX, minY, maxZ);
                edge(t, minX, minY, minZ, minX, minY, maxZ);
                edge(t, maxX, minY, minZ, maxX, minY, maxZ);
                // 顶面四条边
                edge(t, minX, maxY, minZ, maxX, maxY, minZ);
                edge(t, minX, maxY, maxZ, maxX, maxY, maxZ);
                edge(t, minX, maxY, minZ, minX, maxY, maxZ);
                edge(t, maxX, maxY, minZ, maxX, maxY, maxZ);
                // 四条竖边
                edge(t, minX, minY, minZ, minX, maxY, minZ);
                edge(t, maxX, minY, minZ, maxX, maxY, minZ);
                edge(t, minX, minY, maxZ, minX, maxY, maxZ);
                edge(t, maxX, minY, maxZ, maxX, maxY, maxZ);
                t.draw();
            } finally {
                t.setTranslation(ox, oy, oz);
            }
        } catch (Throwable ignored) {
            // 渲染主路径兜底：任何异常都不能拖垮整帧
        } finally {
            GL11.glPopAttrib();
        }
    }

    private static void edge(Tessellator t, double x1, double y1, double z1,
                             double x2, double y2, double z2) {
        t.addVertex(x1, y1, z1);
        t.addVertex(x2, y2, z2);
    }
}
