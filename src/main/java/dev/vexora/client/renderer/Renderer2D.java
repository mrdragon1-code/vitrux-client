/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.renderer;

import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.vexora.client.gui.renderer.packer.TextureRegion;
import dev.vexora.client.utils.PreInit;
import dev.vexora.client.utils.render.color.Color;
import net.minecraft.client.Minecraft;

public class Renderer2D {
    /** Corners of a rounded shape; combine them to round only some. */
    public static final int TOP_LEFT = 1, TOP_RIGHT = 2, BOTTOM_RIGHT = 4, BOTTOM_LEFT = 8;
    public static final int TOP = TOP_LEFT | TOP_RIGHT, BOTTOM = BOTTOM_LEFT | BOTTOM_RIGHT, LEFT = TOP_LEFT | BOTTOM_LEFT, RIGHT = TOP_RIGHT | BOTTOM_RIGHT;
    public static final int ALL = TOP | BOTTOM;

    /** Half the width, in pixels, of the fade along the edge of a rounded shape. */
    private static final double FEATHER = 0.5;
    private static final int MIN_SEGMENTS = 3, MAX_SEGMENTS = 12;
    private static final int MAX_POINTS = 4 * (MAX_SEGMENTS + 1);

    /**
     * For each number of segments, the outward directions of the points around a shape, from the top left corner
     * downwards, as x and y pairs. Worked out once: every rounded shape of every frame needs them.
     */
    private static final double[][] DIRECTIONS = new double[MAX_SEGMENTS + 1][];

    static {
        // One segment cuts the corner straight
        for (int segments = 1; segments <= MAX_SEGMENTS; segments++) {
            double[] directions = new double[4 * (segments + 1) * 2];
            double[] from = {0, 270, 180, 90}; // 0 points up and 90 to the right

            for (int corner = 0, i = 0; corner < 4; corner++) {
                for (int step = 0; step <= segments; step++) {
                    double angle = Math.toRadians(from[corner] - 90.0 * step / segments);
                    directions[i++] = Math.sin(angle);
                    directions[i++] = -Math.cos(angle);
                }
            }

            DIRECTIONS[segments] = directions;
        }
    }

    /** Rounded shapes get corners cut straight instead. */
    public boolean notched;

    private final Outline outer = new Outline(), inner = new Outline();
    private final int[] bandFrom = new int[MAX_POINTS], bandTo = new int[MAX_POINTS];
    private final Color blend = new Color();
    // The shape being drawn: its colour runs from left to right, its texture repeats every tile pixels
    private Color left, right;
    private double originX, originWidth, originY, tile;

    public static Renderer2D COLOR;
    public static Renderer2D TEXTURE;

    private final boolean textured;

    public final MeshBuilder triangles;
    public final MeshBuilder lines;

    public Renderer2D(boolean textured) {
        this.textured = textured;

        triangles = new MeshBuilder(textured ? VexoraRenderPipelines.UI_TEXTURED : VexoraRenderPipelines.UI_COLORED);
        lines = new MeshBuilder(VexoraRenderPipelines.UI_COLORED_LINES);
    }

    @PreInit
    public static void init() {
        COLOR = new Renderer2D(false);
        TEXTURE = new Renderer2D(true);
    }

    public void setAlpha(double alpha) {
        triangles.alpha = alpha;
    }

    public void begin() {
        triangles.begin();
        lines.begin();
    }

    public void end() {
        triangles.end();
        lines.end();
    }

    public void render() {
        render(null, null, null);
    }

    public void render(GpuTextureView textureView, GpuSampler sampler) {
        if (!textured)
            throw new IllegalStateException("Tried to render with a texture with a non-textured Renderer2D");

        render("u_Texture", textureView, sampler);
    }

    public void render(String samplerName, GpuTextureView samplerView, GpuSampler sampler) {
        if (lines.isBuilding()) lines.end();
        if (triangles.isBuilding()) triangles.end();

        MeshRenderer.begin()
            .attachments(Minecraft.getInstance().gameRenderer.mainRenderTarget())
            .pipeline(VexoraRenderPipelines.UI_COLORED_LINES)
            .mesh(lines)
            .end();

        MeshRenderer.begin()
            .attachments(Minecraft.getInstance().gameRenderer.mainRenderTarget())
            .pipeline(textured ? VexoraRenderPipelines.UI_TEXTURED : VexoraRenderPipelines.UI_COLORED)
            .mesh(triangles)
            .sampler(samplerName, samplerView, sampler)
            .end();
    }

    // Tris
    public void triangle(double x1, double y1, double x2, double y2, double x3, double y3, Color color) {
        triangles.ensureTriCapacity();

        triangles.triangle(
            triangles.vec2(x1, y1).color(color).next(),
            triangles.vec2(x2, y2).color(color).next(),
            triangles.vec2(x3, y3).color(color).next()
        );
    }

    // Lines

    public void line(double x1, double y1, double x2, double y2, Color color) {
        lines.ensureLineCapacity();

        lines.line(
            lines.vec2(x1, y1).color(color).next(),
            lines.vec2(x2, y2).color(color).next()
        );
    }

    public void boxLines(double x, double y, double width, double height, Color color) {
        lines.ensureCapacity(4, 8);

        int i1 = lines.vec2(x, y).color(color).next();
        int i2 = lines.vec2(x, y + height).color(color).next();
        int i3 = lines.vec2(x + width, y + height).color(color).next();
        int i4 = lines.vec2(x + width, y).color(color).next();

        lines.line(i1, i2);
        lines.line(i2, i3);
        lines.line(i3, i4);
        lines.line(i4, i1);
    }

    // Quads

    public void quad(double x, double y, double width, double height, Color cTopLeft, Color cTopRight, Color cBottomRight, Color cBottomLeft) {
        triangles.ensureQuadCapacity();

        triangles.quad(
            triangles.vec2(x, y).color(cTopLeft).next(),
            triangles.vec2(x, y + height).color(cBottomLeft).next(),
            triangles.vec2(x + width, y + height).color(cBottomRight).next(),
            triangles.vec2(x + width, y).color(cTopRight).next()
        );
    }

    public void quad(double x, double y, double width, double height, Color color) {
        quad(x, y, width, height, color, color, color, color);
    }

    // Rounded shapes. A radius of 0 gives the plain square shape.

    public void roundedQuad(double x, double y, double width, double height, double radius, int corners, Color cLeft, Color cRight) {
        if (width <= 0 || height <= 0) return;

        if (radius <= 0 || corners == 0) {
            quad(x, y, width, height, cLeft, cRight, cRight, cLeft);
            return;
        }

        paint(x, y, width, cLeft, cRight, 0);
        fill(x, y, width, height, radius, corners);
    }

    /** A rounded shape filled with a texture that repeats every {@code tileSize} pixels. Only for a textured renderer. */
    public void roundedTexQuad(double x, double y, double width, double height, double radius, int corners, double tileSize, Color color) {
        if (width <= 0 || height <= 0) return;

        if (radius <= 0 || corners == 0) {
            texQuad(x, y, width, height, 0, 0, 0, width / tileSize, height / tileSize, color);
            return;
        }

        paint(x, y, width, color, color, tileSize);
        fill(x, y, width, height, radius, corners);
    }

    /** The edge of a rounded shape, drawn inwards. */
    public void roundedBorder(double x, double y, double width, double height, double radius, int corners, double thickness, Color color) {
        if (width <= 0 || height <= 0 || thickness <= 0) return;

        double t = Math.min(thickness, Math.min(width, height) / 2);

        if (radius <= 0 || corners == 0) {
            quad(x, y, width, t, color);
            quad(x, y + height - t, width, t, color);
            quad(x, y + t, t, height - t * 2, color);
            quad(x + width - t, y + t, t, height - t * 2, color);
            return;
        }

        paint(x, y, width, color, color, 0);

        int segments = segments(radius);
        double r = Math.min(radius, Math.min(width, height) / 2);
        outer.set(x, y, width, height, r, corners, segments);
        inner.set(x + t, y + t, width - t * 2, height - t * 2, Math.max(0, r - t), corners, segments);

        band(outer, FEATHER, 0, outer, -FEATHER, 1);
        band(outer, -FEATHER, 1, inner, FEATHER, 1);
        band(inner, FEATHER, 1, inner, -FEATHER, 0);
    }

    /** A soft shadow around a rounded shape. Nothing is drawn under the shape itself, which may be see-through. */
    public void shadow(double x, double y, double width, double height, double radius, int corners, double spread, Color color) {
        if (width <= 0 || height <= 0 || spread <= 0 || radius <= 0) return;

        paint(x, y, width, color, color, 0);

        outer.set(x, y, width, height, Math.min(radius, Math.min(width, height) / 2), corners, segments(radius));
        band(outer, spread, 0, outer, 0, 1);
    }

    private void paint(double x, double y, double width, Color cLeft, Color cRight, double tileSize) {
        originX = x;
        originY = y;
        originWidth = width;
        left = cLeft;
        right = cRight;
        tile = tileSize;
    }

    private void fill(double x, double y, double width, double height, double radius, int corners) {
        outer.set(x, y, width, height, Math.min(radius, Math.min(width, height) / 2), corners, segments(radius));
        int count = outer.count;

        triangles.ensureCapacity(count + 1, count * 3);

        int center = vertex(x + width / 2, y + height / 2, 1);
        for (int i = 0; i < count; i++) bandFrom[i] = vertex(outer.x(i, -FEATHER), outer.y(i, -FEATHER), 1);
        for (int i = 0; i < count; i++) triangles.triangle(center, bandFrom[i], bandFrom[(i + 1) % count]);

        band(outer, FEATHER, 0, outer, -FEATHER, 1);
    }

    /** A strip between two outlines of the same number of points, each moved along its normals and given its own opacity. */
    private void band(Outline a, double offsetA, double opacityA, Outline b, double offsetB, double opacityB) {
        int count = a.count;

        triangles.ensureCapacity(count * 2, count * 6);

        for (int i = 0; i < count; i++) {
            bandFrom[i] = vertex(a.x(i, offsetA), a.y(i, offsetA), opacityA);
            bandTo[i] = vertex(b.x(i, offsetB), b.y(i, offsetB), opacityB);
        }

        for (int i = 0; i < count; i++) {
            int j = (i + 1) % count;

            // The first outline is the outer one: this winding is the one of quad(), the other side is culled
            triangles.quad(bandTo[i], bandFrom[i], bandFrom[j], bandTo[j]);
        }
    }

    private int vertex(double x, double y, double opacity) {
        double f = left == right ? 0 : Math.max(0, Math.min(1, (x - originX) / originWidth));

        blend.r = (int) (left.r + (right.r - left.r) * f);
        blend.g = (int) (left.g + (right.g - left.g) * f);
        blend.b = (int) (left.b + (right.b - left.b) * f);
        blend.a = (int) ((left.a + (right.a - left.a) * f) * opacity);

        triangles.vec2(x, y);
        if (textured) triangles.vec2((x - originX) / tile, (y - originY) / tile);

        return triangles.color(blend).next();
    }

    private int segments(double radius) {
        if (notched) return 1;
        return Math.max(MIN_SEGMENTS, Math.min(MAX_SEGMENTS, (int) Math.ceil(radius / 2)));
    }

    /** The points around a rounded rectangle, from the top left corner downwards, each with the direction pointing out. */
    private static final class Outline {
        private final double[] px = new double[MAX_POINTS], py = new double[MAX_POINTS], nx = new double[MAX_POINTS], ny = new double[MAX_POINTS];
        private int count;

        void set(double x, double y, double width, double height, double radius, int corners, int segments) {
            count = 0;

            double[] directions = DIRECTIONS[segments];
            corner(x, y, 1, 1, (corners & TOP_LEFT) != 0, radius, directions, segments);
            corner(x, y + height, 1, -1, (corners & BOTTOM_LEFT) != 0, radius, directions, segments);
            corner(x + width, y + height, -1, -1, (corners & BOTTOM_RIGHT) != 0, radius, directions, segments);
            corner(x + width, y, -1, 1, (corners & TOP_RIGHT) != 0, radius, directions, segments);
        }

        private void corner(double x, double y, int sx, int sy, boolean round, double radius, double[] directions, int segments) {
            double r = round ? radius : 0;

            for (int i = 0; i <= segments; i++) {
                double dx = directions[count * 2], dy = directions[count * 2 + 1];

                if (r > 0) {
                    px[count] = x + sx * r + dx * r;
                    py[count] = y + sy * r + dy * r;
                    nx[count] = dx;
                    ny[count] = dy;
                } else {
                    // A square corner: every point sits on it and moves out along the diagonal
                    px[count] = x;
                    py[count] = y;
                    nx[count] = -sx;
                    ny[count] = -sy;
                }

                count++;
            }
        }

        double x(int i, double offset) {
            return px[i] + nx[i] * offset;
        }

        double y(int i, double offset) {
            return py[i] + ny[i] * offset;
        }
    }

    // Textured quads

    public void texQuad(double x, double y, double width, double height, Color color) {
        triangles.ensureQuadCapacity();

        triangles.quad(
            triangles.vec2(x, y).vec2(0, 0).color(color).next(),
            triangles.vec2(x, y + height).vec2(0, 1).color(color).next(),
            triangles.vec2(x + width, y + height).vec2(1, 1).color(color).next(),
            triangles.vec2(x + width, y).vec2(1, 0).color(color).next()
        );
    }

    public void texQuad(double x, double y, double width, double height, TextureRegion texture, Color color) {
        triangles.ensureQuadCapacity();

        triangles.quad(
            triangles.vec2(x, y).vec2(texture.x1, texture.y1).color(color).next(),
            triangles.vec2(x, y + height).vec2(texture.x1, texture.y2).color(color).next(),
            triangles.vec2(x + width, y + height).vec2(texture.x2, texture.y2).color(color).next(),
            triangles.vec2(x + width, y).vec2(texture.x2, texture.y1).color(color).next()
        );
    }

    public void texQuad(double x, double y, double width, double height, double rotation, double texX1, double texY1, double texX2, double texY2, Color color) {
        triangles.ensureQuadCapacity();

        double rad = Math.toRadians(rotation);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);

        double oX = x + width / 2;
        double oY = y + height / 2;

        double _x1 = ((x - oX) * cos) - ((y - oY) * sin) + oX;
        double _y1 = ((y - oY) * cos) + ((x - oX) * sin) + oY;
        int i1 = triangles.vec2(_x1, _y1).vec2(texX1, texY1).color(color).next();

        double _x2 = ((x - oX) * cos) - ((y + height - oY) * sin) + oX;
        double _y2 = ((y + height - oY) * cos) + ((x - oX) * sin) + oY;
        int i2 = triangles.vec2(_x2, _y2).vec2(texX1, texY2).color(color).next();

        double _x3 = ((x + width - oX) * cos) - ((y + height - oY) * sin) + oX;
        double _y3 = ((y + height - oY) * cos) + ((x + width - oX) * sin) + oY;
        int i3 = triangles.vec2(_x3, _y3).vec2(texX2, texY2).color(color).next();

        double _x4 = ((x + width - oX) * cos) - ((y - oY) * sin) + oX;
        double _y4 = ((y - oY) * cos) + ((x + width - oX) * sin) + oY;
        int i4 = triangles.vec2(_x4, _y4).vec2(texX2, texY1).color(color).next();

        triangles.quad(i1, i2, i3, i4);
    }

    public void texQuad(double x, double y, double width, double height, double rotation, TextureRegion region, Color color) {
        texQuad(x, y, width, height, rotation, region.x1, region.y1, region.x2, region.y2, color);
    }
}
