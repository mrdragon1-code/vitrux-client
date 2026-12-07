/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.renderer.text;

import dev.vitrux.client.renderer.MeshBuilder;
import dev.vitrux.client.renderer.MeshRenderer;
import dev.vitrux.client.renderer.VitruxRenderPipelines;
import dev.vitrux.client.utils.render.color.Color;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Iterator;
import java.util.LinkedHashMap;

public class CustomTextRenderer implements TextRenderer {
    public static final Color SHADOW_COLOR = new Color(60, 60, 60, 180);

    private final MeshBuilder mesh = new MeshBuilder(VitruxRenderPipelines.UI_TEXT);

    public final FontFace fontFace;

    /** Height of text at scale 1, in pixels. */
    private static final int BASE_HEIGHT = 18;
    /** Height of the glyphs of text that is scaled or moved after it is laid out, such as nametags in the world. */
    private static final int WORLD_HEIGHT = 36;
    private static final int MIN_HEIGHT = 6, MAX_HEIGHT = 128;
    private static final int KEPT_SIZES = 8;

    private final ByteBuffer buffer;
    /** The glyphs of the sizes in use, the least recently used first. */
    private final LinkedHashMap<Integer, Font> fonts = new LinkedHashMap<>(16, 0.75f, true);
    private Font font;

    private boolean building;
    private boolean scaleOnly;
    private boolean snap;
    private double scale = 1;

    public CustomTextRenderer(FontFace fontFace) throws IOException {
        this.fontFace = fontFace;
        this.buffer = fontFace.readToDirectByteBuffer();

        // Made now, so that a face that cannot be read fails here
        atHeight(BASE_HEIGHT);
    }

    private Font atHeight(int height) {
        Font font = fonts.get(height);
        if (font != null) return font;

        // Room is made before, so that the one asked for is never the one thrown away
        if (fonts.size() >= KEPT_SIZES) {
            Iterator<Font> eldest = fonts.values().iterator();
            eldest.next().texture.close();
            eldest.remove();
        }

        font = new Font(buffer, height);
        fonts.put(height, font);
        return font;
    }

    @Override
    public void setAlpha(double a) {
        mesh.alpha = a;
    }

    @Override
    public void begin(GuiGraphicsExtractor graphics, double scale, boolean scaleOnly, boolean big) {
        if (building) throw new RuntimeException("CustomTextRenderer.begin() called twice");

        if (!scaleOnly) mesh.begin();

        // Glyphs of the very size they are shown at are sharp; text under a transform has no one size on screen
        snap = Font.onPixels();
        int height = snap ? (int) Math.round(BASE_HEIGHT * scale) : WORLD_HEIGHT;
        font = atHeight(Math.clamp(height, MIN_HEIGHT, MAX_HEIGHT));

        this.building = true;
        this.scaleOnly = scaleOnly;
        this.scale = scale;
    }

    @Override
    public double getWidth(String text, int length, boolean shadow) {
        if (text.isEmpty()) return 0;

        Font font = building ? this.font : atHeight(BASE_HEIGHT);
        return (font.getWidth(text, length) * BASE_HEIGHT / font.getHeight() + (shadow ? 1 / 1.5 : 0)) * scale;
    }

    @Override
    public double getHeight(boolean shadow) {
        return (BASE_HEIGHT + (shadow ? 2 : 1) / 1.5) * scale;
    }

    @Override
    public double render(String text, double x, double y, Color color, boolean shadow) {
        if (!building) throw new RuntimeException("VanillaTextRenderer.render() called without calling begin()");

        double glyphScale = BASE_HEIGHT * scale / font.getHeight();

        double width;
        if (shadow) {
            int preShadowA = SHADOW_COLOR.a;
            SHADOW_COLOR.a = (int) (color.a / 255.0 * preShadowA);

            width = font.render(mesh, text, x + scale / 1.5, y + scale / 1.5, SHADOW_COLOR, glyphScale, snap);
            font.render(mesh, text, x, y, color, glyphScale, snap);

            SHADOW_COLOR.a = preShadowA;
        } else {
            width = font.render(mesh, text, x, y, color, glyphScale, snap);
        }

        return width;
    }

    @Override
    public boolean isBuilding() {
        return building;
    }

    @Override
    public void end() {
        if (!building) throw new RuntimeException("CustomTextRenderer.end() called without calling begin()");

        if (!scaleOnly) {
            mesh.end();

            MeshRenderer.begin()
                .attachments(Minecraft.getInstance().gameRenderer.mainRenderTarget())
                .pipeline(VitruxRenderPipelines.UI_TEXT)
                .mesh(mesh)
                .sampler("u_Texture", font.texture.getTextureView(), font.texture.getSampler())
                .end();
        }

        building = false;
        scale = 1;
    }

    public void destroy() {
        for (Font font : fonts.values()) font.texture.close();
        fonts.clear();
    }
}
