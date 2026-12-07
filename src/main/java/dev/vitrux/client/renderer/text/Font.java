/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.renderer.text;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import dev.vitrux.client.renderer.MeshBuilder;
import dev.vitrux.client.renderer.Texture;
import dev.vitrux.client.utils.Utils;
import dev.vitrux.client.utils.render.FontUtils;
import dev.vitrux.client.utils.render.color.Color;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.stb.*;
import org.lwjgl.system.MemoryStack;

import java.lang.ref.Reference;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;

public class Font {
    public final Texture texture;
    private final int height;
    private final float scale;
    private final float ascent;
    private final Int2ObjectOpenHashMap<CharData> charMap = new Int2ObjectOpenHashMap<>();
    private static final int MIN_SIZE = 256, MAX_SIZE = 4096;
    /** Width of the glyph texture, which is square: the smallest that holds the face at this height. */
    private int size;
    // stb reads the face through a bare address, so the buffer is held for as long as kerning is asked of it
    private final ByteBuffer face;
    private final STBTTFontinfo fontInfo = STBTTFontinfo.create();
    private final Int2IntOpenHashMap kerning = new Int2IntOpenHashMap();
    // Comfortaa lends Greek, Cyrillic and a few signs to the faces that lack them. Kept for good: stb reads it
    // through a bare address, which does not keep the buffer alive
    private static final ByteBuffer fallback = readBuiltin("Comfortaa");

    private static ByteBuffer readBuiltin(String name) {
        byte[] bytes = Utils.readBytes(FontUtils.builtinFontStream(name));
        return BufferUtils.createByteBuffer(bytes.length).put(bytes).flip();
    }

    public Font(ByteBuffer buffer, int height) {
        this.height = height;

        // Initialize font
        face = buffer;
        STBTruetype.stbtt_InitFont(fontInfo, buffer);
        kerning.defaultReturnValue(Integer.MIN_VALUE);

        // A first guess from the number of characters and the room each takes; doubled while some do not fit
        size = MIN_SIZE;
        while (size < MAX_SIZE && (double) size * size < 450.0 * height * height) size *= 2;

        ByteBuffer bitmap;
        STBTTPackedchar.Buffer[] cdata;
        STBTTPackRange.Buffer packRange;
        IntArrayList borrowed;
        STBTTPackedchar.Buffer borrowedData;

        while (true) {
            bitmap = BufferUtils.createByteBuffer(size * size);
            cdata = new STBTTPackedchar.Buffer[]{
                STBTTPackedchar.create(95), // Basic Latin
                STBTTPackedchar.create(96), // Latin 1 Supplement
                STBTTPackedchar.create(128), // Latin Extended-A
                STBTTPackedchar.create(144), // Greek and Coptic
                STBTTPackedchar.create(256), // Cyrillic
                STBTTPackedchar.create(1) // infinity symbol
            };

            // create and initialise packing context
            STBTTPackContext packContext = STBTTPackContext.create();
            STBTruetype.stbtt_PackBegin(packContext, bitmap, size, size, 0 ,1);
            // For a missing character stb copies a stand-in from the same position in its range. In a shorter range that
            // position lies outside the buffer, which can crash the game (Rajdhani, at the infinity symbol)
            STBTruetype.stbtt_PackSetSkipMissingCodepoints(packContext, true);

            // create the pack range, populate with the specific packing ranges
            // Glyphs are made at the size they are drawn and set on whole pixels, so they are not oversampled
            packRange = STBTTPackRange.create(cdata.length);
            packRange.put(STBTTPackRange.create().set(height, 32, null, 95, cdata[0], (byte) 1, (byte) 1));
            packRange.put(STBTTPackRange.create().set(height, 160, null, 96, cdata[1], (byte) 1, (byte) 1));
            packRange.put(STBTTPackRange.create().set(height, 256, null, 128, cdata[2], (byte) 1, (byte) 1));
            packRange.put(STBTTPackRange.create().set(height, 880, null, 144, cdata[3], (byte) 1, (byte) 1));
            packRange.put(STBTTPackRange.create().set(height, 1024, null, 256, cdata[4], (byte) 1, (byte) 1));
            packRange.put(STBTTPackRange.create().set(height, 8734, null, 1, cdata[5], (byte) 1, (byte) 1)); // lol
            packRange.flip();

            // write and finish
            STBTruetype.stbtt_PackFontRanges(packContext, buffer, 0, packRange);

            STBTTFontinfo fallbackInfo = STBTTFontinfo.create();
            STBTruetype.stbtt_InitFont(fallbackInfo, fallback);

            borrowed = new IntArrayList();
            for (int i = 0; i < cdata.length; i++) {
                int offset = packRange.get(i).first_unicode_codepoint_in_range();

                for (int codepoint = offset; codepoint < offset + cdata[i].capacity(); codepoint++) {
                    if (STBTruetype.stbtt_FindGlyphIndex(fontInfo, codepoint) == 0 && STBTruetype.stbtt_FindGlyphIndex(fallbackInfo, codepoint) != 0) {
                        borrowed.add(codepoint);
                    }
                }
            }

            IntBuffer borrowedCodepoints = BufferUtils.createIntBuffer(borrowed.size());
            borrowed.forEach(borrowedCodepoints::put);
            borrowedCodepoints.flip();
            borrowedData = STBTTPackedchar.create(borrowed.size());

            if (!borrowed.isEmpty()) {
                STBTTPackRange.Buffer borrowedRange = STBTTPackRange.create(1);
                borrowedRange.put(STBTTPackRange.create().set(matchingHeight(fontInfo, fallbackInfo, height), 0, borrowedCodepoints, borrowed.size(), borrowedData, (byte) 1, (byte) 1));
                borrowedRange.flip();
                STBTruetype.stbtt_PackFontRanges(packContext, fallback, 0, borrowedRange);
                // stb reaches the list of characters only through the address the range holds
                Reference.reachabilityFence(borrowedCodepoints);
                Reference.reachabilityFence(borrowedRange);
            }

            STBTruetype.stbtt_PackEnd(packContext);

            if (size >= MAX_SIZE || allPacked(fontInfo, packRange, cdata, borrowedData)) break;
            size *= 2;
        }

        // Create texture object and get font scale
        texture = new Texture(size, size, GpuFormat.R8_UNORM, FilterMode.LINEAR, FilterMode.LINEAR);
        texture.upload(bitmap);
        scale = STBTruetype.stbtt_ScaleForPixelHeight(fontInfo, height);

        // Get font vertical ascent
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer ascent = stack.mallocInt(1);
            STBTruetype.stbtt_GetFontVMetrics(fontInfo, ascent, null, null);
            this.ascent = ascent.get(0);
        }

        for (int i = 0; i < cdata.length; i++) {
            STBTTPackedchar.Buffer cbuf = cdata[i];
            int offset = packRange.get(i).first_unicode_codepoint_in_range();

            for (int j = 0; j < cbuf.capacity(); j++) {
                // A character the font does not have is not taken from it
                if (j + offset != ' ' && STBTruetype.stbtt_FindGlyphIndex(fontInfo, j + offset) == 0) continue;

                put(j + offset, cbuf.get(j));
            }
        }

        // What neither face has, or what did not fit the texture, is drawn as a space
        for (int i = 0; i < borrowed.size(); i++) {
            STBTTPackedchar packedChar = borrowedData.get(i);
            if (packedChar.xadvance() > 0) put(borrowed.getInt(i), packedChar);
        }
    }

    /** Whether every character the faces have got a place: one that did not fit is left all zeros. */
    private static boolean allPacked(STBTTFontinfo font, STBTTPackRange.Buffer ranges, STBTTPackedchar.Buffer[] cdata, STBTTPackedchar.Buffer borrowed) {
        for (int i = 0; i < cdata.length; i++) {
            int offset = ranges.get(i).first_unicode_codepoint_in_range();

            for (int j = 0; j < cdata[i].capacity(); j++) {
                if (unpacked(cdata[i].get(j)) && STBTruetype.stbtt_FindGlyphIndex(font, offset + j) != 0) return false;
            }
        }

        for (int i = 0; i < borrowed.capacity(); i++) {
            if (unpacked(borrowed.get(i))) return false;
        }

        return true;
    }

    private static boolean unpacked(STBTTPackedchar packedChar) {
        return packedChar.x1() == 0 && packedChar.y1() == 0 && packedChar.xadvance() == 0;
    }

    /** The pixel height at which the capitals of the fallback are as tall as those of the first face. */
    private static float matchingHeight(STBTTFontinfo font, STBTTFontinfo fallback, int height) {
        float own = capitalHeight(font, height);
        float other = capitalHeight(fallback, height);
        return own > 0 && other > 0 ? height * own / other : height;
    }

    private static float capitalHeight(STBTTFontinfo font, int height) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer top = stack.mallocInt(1);
            if (!STBTruetype.stbtt_GetCodepointBox(font, 'H', null, null, null, top)) return 0;
            return top.get(0) * STBTruetype.stbtt_ScaleForPixelHeight(font, height);
        }
    }

    private void put(int codepoint, STBTTPackedchar packedChar) {
        float ipw = 1f / size; // pixel width and height
        float iph = 1f / size;

        charMap.put(codepoint, new CharData(
            packedChar.xoff(),
            packedChar.yoff(),
            packedChar.xoff2(),
            packedChar.yoff2(),
            packedChar.x0() * ipw,
            packedChar.y0() * iph,
            packedChar.x1() * ipw,
            packedChar.y1() * iph,
            packedChar.xadvance()
        ));
    }

    public double getWidth(String string, int length) {
        double width = 0;
        int previous = 0;

        for (int i = 0; i < length; i++) {
            int cp = string.charAt(i);
            CharData c = charMap.get(cp);
            if (c == null) c = charMap.get(32);

            width += kern(previous, cp) + c.xAdvance;
            previous = cp;
        }

        return width;
    }

    /** What to add between two characters, in the pixels of this height. */
    private float kern(int left, int right) {
        if (left == 0) return 0;

        int pair = left << 16 | right;
        int units = kerning.get(pair);
        if (units == Integer.MIN_VALUE) {
            units = STBTruetype.stbtt_GetCodepointKernAdvance(fontInfo, left, right);
            kerning.put(pair, units);
        }
        return units * scale;
    }

    public int getHeight() {
        return height;
    }

    /**
     * @param scale what to draw the glyphs at, 1 being the height they were made at
     * @param snap  whether to set glyphs on whole pixels, which keeps them sharp; only where one unit is one pixel
     */
    public double render(MeshBuilder mesh, String string, double x, double y, Color color, double scale, boolean snap) {
        y += ascent * this.scale * scale;
        if (snap) y = Math.round(y);

        int length = string.length();
        mesh.ensureCapacity(length * 4, length * 6);
        int previous = 0;

        for (int i = 0; i < length; i++) {
            int cp = string.charAt(i);
            CharData c = charMap.get(cp);
            if (c == null) c = charMap.get(32);

            x += kern(previous, cp) * scale;
            previous = cp;

            double x0 = x + c.x0 * scale;
            double y0 = y + c.y0 * scale;
            if (snap) {
                x0 = Math.round(x0);
                y0 = Math.round(y0);
            }
            double x1 = x0 + (c.x1 - c.x0) * scale;
            double y1 = y0 + (c.y1 - c.y0) * scale;

            mesh.quad(
                mesh.vec2(x0, y0).vec2(c.u0, c.v0).color(color).next(),
                mesh.vec2(x0, y1).vec2(c.u0, c.v1).color(color).next(),
                mesh.vec2(x1, y1).vec2(c.u1, c.v1).color(color).next(),
                mesh.vec2(x1, y0).vec2(c.u1, c.v0).color(color).next()
            );

            x += c.xAdvance * scale;
        }

        return x;
    }

    /** Whether one unit of what is drawn now is one pixel, with nothing scaling or turning it. */
    public static boolean onPixels() {
        Matrix4f view = RenderSystem.getModelViewStack();
        return view.m00() == 1 && view.m11() == 1 && view.m01() == 0 && view.m10() == 0
            && view.m30() == Math.floor(view.m30()) && view.m31() == Math.floor(view.m31());
    }

    private record CharData(float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1, float xAdvance) {}
}
