/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.utils.render;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.vitrux.client.systems.modules.Modules;
import dev.vitrux.client.systems.modules.render.Zoom;
import dev.vitrux.client.utils.Utils;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;
import org.joml.*;

import static dev.vitrux.client.VitruxClient.mc;

public class NametagUtils {
    private static final Vector4f vec4 = new Vector4f();
    private static final Vector4f mmMat4 = new Vector4f();
    private static final Vector4f pmMat4 = new Vector4f();
    private static final Vector3d camera = new Vector3d();
    private static final Vector3d cameraNegated = new Vector3d();
    private static final Matrix4f model = new Matrix4f();
    private static final Matrix4f projection = new Matrix4f();
    private static final Vector4f relative = new Vector4f();
    /** How far to the side and up the screen reaches at a depth of one block, with some room for view bobbing. */
    private static float halfWidth, halfHeight;
    private static double windowScale;

    public static double scale;

    private NametagUtils() {
    }

    public static void onRender(Matrix4fc modelView) {
        model.set(modelView);
        NametagUtils.projection.set(RenderUtils.projection);

        Utils.set(camera, mc.gameRenderer.mainCamera().position());
        cameraNegated.set(camera);
        cameraNegated.negate();

        windowScale = mc.getWindow().calculateScale(1, false);
        halfWidth = 1.2f / java.lang.Math.abs(projection.m00());
        halfHeight = 1.2f / java.lang.Math.abs(projection.m11());
    }

    /**
     * Whether something of this size around this point of the world can be on screen, to leave out drawing what cannot.
     * Errs on the side of drawing. Valid while the world is being rendered.
     */
    public static boolean inView(double x, double y, double z, float radius) {
        relative.set((float) (x - camera.x), (float) (y - camera.y), (float) (z - camera.z), 1).mul(model);
        float depth = -relative.z;
        return depth >= -radius
            && java.lang.Math.abs(relative.x) <= depth * halfWidth + radius * (1 + halfWidth)
            && java.lang.Math.abs(relative.y) <= depth * halfHeight + radius * (1 + halfHeight);
    }

    public static boolean to2D(Vector3d pos, double scale) {
        return to2D(pos, scale, true);
    }

    public static boolean to2D(Vector3d pos, double scale, boolean distanceScaling) {
        return to2D(pos, scale, distanceScaling, false);
    }

    public static boolean to2D(Vector3d pos, double scale, boolean distanceScaling, boolean allowBehind) {
        Zoom zoom = Modules.get().get(Zoom.class);
        NametagUtils.scale = scale * zoom.getScaling();
        if (distanceScaling) {
            NametagUtils.scale *= getScale(pos);
        }

        vec4.set(cameraNegated.x + pos.x, cameraNegated.y + pos.y, cameraNegated.z + pos.z, 1);

        vec4.mul(model, mmMat4);
        mmMat4.mul(projection, pmMat4);

        boolean behind = pmMat4.w <= 0.f;

        if (behind && !allowBehind) return false;

        toScreen(pmMat4);
        double x = pmMat4.x * mc.getWindow().getWidth();
        double y = pmMat4.y * mc.getWindow().getHeight();

        if (behind) {
            x = mc.getWindow().getWidth() - x;
            y = mc.getWindow().getHeight() - y;
        }

        if (Double.isInfinite(x) || Double.isInfinite(y)) return false;

        pos.set(x / windowScale, mc.getWindow().getHeight() - y / windowScale, allowBehind ? pmMat4.w : pmMat4.z);
        return true;
    }

    public static void begin(Vector3d pos) {
        Matrix4fStack matrices = RenderSystem.getModelViewStack();
        begin(matrices, pos);
    }

    public static void begin(Vector3d pos, GuiGraphicsExtractor graphics) {
        begin(pos);

        Matrix3x2fStack matrices = graphics.pose();
        matrices.pushMatrix();
        matrices.scale(1.0f / mc.getWindow().getGuiScale());
        matrices.translate((float) pos.x, (float) pos.y);
        matrices.scale((float) scale, (float) scale);
    }

    private static void begin(Matrix4fStack matrices, Vector3d pos) {
        matrices.pushMatrix();
        matrices.translate((float) pos.x, (float) pos.y, 0);
        matrices.scale((float) scale, (float) scale, 1);
    }

    public static void end() {
        RenderSystem.getModelViewStack().popMatrix();
    }

    public static void end(GuiGraphicsExtractor graphics) {
        end();
        graphics.pose().popMatrix();
    }

    private static double getScale(Vector3d pos) {
        double dist = camera.distance(pos);
        return Mth.clamp(1 - dist * 0.01, 0.5, Integer.MAX_VALUE);
    }

    private static void toScreen(Vector4f vec) {
        float newW = 1.0f / vec.w * 0.5f;

        vec.x = vec.x * newW + 0.5f;
        vec.y = vec.y * newW + 0.5f;
        vec.z = vec.z * newW + 0.5f;
        vec.w = newW;
    }
}
