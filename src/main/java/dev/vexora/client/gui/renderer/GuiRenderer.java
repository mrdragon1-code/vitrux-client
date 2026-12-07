/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.gui.renderer;

import dev.vexora.client.gui.utils.Animation;
import it.unimi.dsi.fastutil.Stack;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import dev.vexora.client.VexoraClient;
import dev.vexora.client.gui.GuiTheme;
import dev.vexora.client.gui.VexoraStyle;
import dev.vexora.client.gui.renderer.operations.TextOperation;
import dev.vexora.client.gui.renderer.packer.GuiTexture;
import dev.vexora.client.gui.renderer.packer.TexturePacker;
import dev.vexora.client.gui.widgets.WWidget;
import dev.vexora.client.renderer.Renderer2D;
import dev.vexora.client.renderer.Texture;
import dev.vexora.client.utils.PostInit;
import dev.vexora.client.utils.misc.Pool;
import dev.vexora.client.utils.render.RenderUtils;
import dev.vexora.client.utils.render.color.Color;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.List;

import static dev.vexora.client.VexoraClient.mc;
import static dev.vexora.client.utils.Utils.getWindowHeight;
import static dev.vexora.client.utils.Utils.getWindowWidth;

public class GuiRenderer {
    private static final Color WHITE = new Color(255, 255, 255);
    private static final Color SHADOW = new Color(0, 0, 0, 90);

    private static final TexturePacker TEXTURE_PACKER = new TexturePacker();
    private static Texture TEXTURE;

    public static GuiTexture CIRCLE;
    public static GuiTexture TRIANGLE;
    public static GuiTexture EDIT;
    public static GuiTexture RESET;
    public static GuiTexture FAVORITE_NO, FAVORITE_YES;
    public static GuiTexture COPY, PASTE;
    public static GuiTexture VEXORA;
    public static GuiTexture DISCORD;
    public static GuiTexture PETAL;
    // Ornaments of the styles
    public static GuiTexture FLOWER, HEART, BOW, EAR, SPRIG, DIAMOND, SEAL, FLOURISH, WAVE, BUBBLE, GLOW;
    public static GuiTexture PAW, LEAF, STAR, PLANET, SNOWFLAKE, ICICLE;

    public GuiTheme theme;
    /** The frame time as animations see it, in seconds. */
    public double delta;
    /** How long the screen being drawn has been on show, in the same time. */
    public double entrance;
    private int windows;

    // Opacity of what is being drawn: that of the groups it is part of, times its own
    private double groupAlpha = 1, alpha = 1;

    /** Under the pattern: the backgrounds of the patterned panels. */
    private final Renderer2D rBack = new Renderer2D(false);
    private final Renderer2D r = new Renderer2D(false);
    private final Renderer2D rTex = new Renderer2D(true);
    private final Renderer2D rPattern = new Renderer2D(true);

    private final Pool<Scissor> scissorPool = new Pool<>(Scissor::new);
    private final Stack<Scissor> scissorStack = new ObjectArrayList<>();

    private final Pool<TextOperation> textPool = new Pool<>(TextOperation::new);
    private final List<TextOperation> texts = new ObjectArrayList<>();

    private final List<Runnable> postTasks = new ObjectArrayList<>();

    public String tooltip, lastTooltip;
    public WWidget tooltipWidget;
    private double tooltipAnimProgress;

    private GuiGraphicsExtractor graphics;

    public static GuiTexture addTexture(Identifier id) {
        return TEXTURE_PACKER.add(id);
    }

    @PostInit
    public static void init() {
        CIRCLE = addTexture(VexoraClient.identifier("textures/icons/gui/circle.png"));
        TRIANGLE = addTexture(VexoraClient.identifier("textures/icons/gui/triangle.png"));
        EDIT = addTexture(VexoraClient.identifier("textures/icons/gui/edit.png"));
        RESET = addTexture(VexoraClient.identifier("textures/icons/gui/reset.png"));
        FAVORITE_NO = addTexture(VexoraClient.identifier("textures/icons/gui/favorite_no.png"));
        FAVORITE_YES = addTexture(VexoraClient.identifier("textures/icons/gui/favorite_yes.png"));

        COPY = addTexture(VexoraClient.identifier("textures/icons/gui/copy.png"));
        PASTE = addTexture(VexoraClient.identifier("textures/icons/gui/paste.png"));
        VEXORA = addTexture(VexoraClient.identifier("textures/icons/gui/vexora.png"));
        DISCORD = addTexture(VexoraClient.identifier("textures/icons/gui/discord.png"));
        PETAL = addTexture(VexoraClient.identifier("textures/icons/gui/petal.png"));
        FLOWER = addTexture(VexoraClient.identifier("textures/icons/gui/flower.png"));
        HEART = addTexture(VexoraClient.identifier("textures/icons/gui/heart.png"));
        BOW = addTexture(VexoraClient.identifier("textures/icons/gui/bow.png"));
        EAR = addTexture(VexoraClient.identifier("textures/icons/gui/ear.png"));
        SPRIG = addTexture(VexoraClient.identifier("textures/icons/gui/sprig.png"));
        DIAMOND = addTexture(VexoraClient.identifier("textures/icons/gui/diamond.png"));
        SEAL = addTexture(VexoraClient.identifier("textures/icons/gui/seal.png"));
        FLOURISH = addTexture(VexoraClient.identifier("textures/icons/gui/flourish.png"));
        WAVE = addTexture(VexoraClient.identifier("textures/icons/gui/wave.png"));
        BUBBLE = addTexture(VexoraClient.identifier("textures/icons/gui/bubble.png"));
        GLOW = addTexture(VexoraClient.identifier("textures/icons/gui/glow.png"));
        PAW = addTexture(VexoraClient.identifier("textures/icons/gui/paw.png"));
        LEAF = addTexture(VexoraClient.identifier("textures/icons/gui/leaf.png"));
        STAR = addTexture(VexoraClient.identifier("textures/icons/gui/star.png"));
        PLANET = addTexture(VexoraClient.identifier("textures/icons/gui/planet.png"));
        SNOWFLAKE = addTexture(VexoraClient.identifier("textures/icons/gui/snowflake.png"));
        ICICLE = addTexture(VexoraClient.identifier("textures/icons/gui/icicle.png"));

        TEXTURE = TEXTURE_PACKER.pack();
    }

    public void begin(GuiGraphicsExtractor graphics) {
        this.graphics = graphics;
        this.graphics.nextStratum();
        windows = 0;

        var matrices = graphics.pose();
        matrices.pushMatrix();
        matrices.scale(1.0f / mc.getWindow().getGuiScale());

        scissorStart(0, 0, getWindowWidth(), getWindowHeight());
    }

    public void end() {
        scissorEnd();

        for (Runnable task : postTasks) task.run();
        postTasks.clear();

        graphics.pose().popMatrix();
        graphics.nextStratum();
    }

    public void beginRender() {
        boolean notched = theme.skin().notched;
        rBack.notched = notched;
        r.notched = notched;
        rPattern.notched = notched;

        rBack.begin();
        r.begin();
        rPattern.begin();
        rTex.begin();
    }

    public void endRender() {
        endRender(null);
    }

    public void endRender(Scissor scissor) {
        if (scissor != null) scissor.push();

        rBack.end();
        r.end();
        rPattern.end();
        rTex.end();

        rBack.render();
        Texture pattern = VexoraStyle.current().panelTexture();
        rPattern.render("u_Texture", pattern.getTextureView(), pattern.getSampler());
        r.render();
        rTex.render("u_Texture", TEXTURE.getTextureView(), TEXTURE.getSampler());

        // Normal text
        theme.textRenderer().begin(graphics, theme.scale(1));
        for (TextOperation text : texts) {
            if (!text.title) text.run(textPool);
        }
        theme.textRenderer().end();

        // Title text
        theme.titleTextRenderer().begin(graphics, theme.scale(GuiTheme.TITLE_TEXT_SCALE));
        for (TextOperation text : texts) {
            if (text.title) text.run(textPool);
        }
        theme.titleTextRenderer().end();
        applyAlpha(alpha);

        texts.clear();

        if (scissor != null) scissor.pop();
    }

    /**
     * The body of a window: its background and over it the pattern of the current style, repeating at its own size. Both
     * lie under everything else of the layer, so call it at the start of one.
     */
    public void patternedPanel(double x, double y, double width, double height, double radius, int corners, Color background) {
        rBack.roundedQuad(x, y, width, height, radius, corners, background, background);
        rPattern.roundedTexQuad(x, y, width, height, radius, corners, theme.scale(256), WHITE);
    }

    /** Draws what is queued, so that all that follows lies on top of it, texts included. */
    public void newLayer() {
        endRender(scissorStack.top());
        beginRender();
    }

    public void scissorStart(double x, double y, double width, double height) {
        if (!scissorStack.isEmpty()) {
            Scissor parent = scissorStack.top();

            if (x < parent.x) x = parent.x;
            else if (x + width > parent.x + parent.width) width -= (x + width) - (parent.x + parent.width);

            if (y < parent.y) y = parent.y;
            else if (y + height > parent.y + parent.height) height -= (y + height) - (parent.y + parent.height);

            endRender(parent);
        }

        scissorStack.push(scissorPool.get().set(x, y, width, height));
        graphics.enableScissor((int) x, (int) y, (int) (x + width), (int) (y + height));

        beginRender();
    }

    public void scissorEnd() {
        Scissor scissor = scissorStack.pop();

        endRender(scissor);

        scissor.push();
        for (Runnable task : scissor.postTasks) task.run();
        scissor.pop();

        graphics.disableScissor();
        if (!scissorStack.isEmpty()) beginRender();

        scissorPool.free(scissor);
    }

    public boolean renderTooltip(GuiGraphicsExtractor graphics, double mouseX, double mouseY, double delta) {
        this.delta = theme.animationDelta(delta);
        tooltipAnimProgress += (tooltip != null ? 1 : -1) * this.delta * 8;
        tooltipAnimProgress = Mth.clamp(tooltipAnimProgress, 0, 1);

        boolean toReturn = false;

        if (tooltipAnimProgress > 0) {
            if (tooltip != null && !tooltip.equals(lastTooltip)) {
                tooltipWidget = theme.tooltip(tooltip);
                tooltipWidget.init();
            }

            double deltaX = -tooltipWidget.x + mouseX + 12;
            double deltaY = -tooltipWidget.y + mouseY + 12;

            if (mouseX + 12 + tooltipWidget.width > getWindowWidth())
                deltaX = -tooltipWidget.x + getWindowWidth() - tooltipWidget.width;
            if (mouseY + 12 + tooltipWidget.height > getWindowHeight())
                deltaY = -tooltipWidget.y + getWindowHeight() - tooltipWidget.height;

            tooltipWidget.move(deltaX, deltaY);

            setAlpha(tooltipAnimProgress);

            begin(graphics);
            tooltipWidget.render(this, mouseX, mouseY, delta);
            end();

            setAlpha(1);

            lastTooltip = tooltip;
            toReturn = true;
        }

        tooltip = null;
        return toReturn;
    }

    /** The opacity of what follows, within the group it is drawn in. */
    public void setAlpha(double a) {
        alpha = groupAlpha * a;
        applyAlpha(alpha);
    }

    /** Fades a whole group of what follows. @return what to hand to {@link #popAlpha} when the group ends */
    public double pushAlpha(double a) {
        double previous = groupAlpha;
        groupAlpha *= a;
        setAlpha(1);
        return previous;
    }

    public void popAlpha(double previous) {
        groupAlpha = previous;
        setAlpha(1);
    }

    /** How far the next window of the screen has come into view, 0 to 1: they follow each other in the order drawn. */
    public double nextEntrance() {
        double delay = Math.min(windows++ * Animation.STAGGER, Animation.MAX_STAGGER);
        return Animation.easeOut((entrance - delay) / Animation.ENTRANCE);
    }

    private void applyAlpha(double a) {
        rBack.setAlpha(a);
        r.setAlpha(a);
        rPattern.setAlpha(a);
        rTex.setAlpha(a);

        theme.textRenderer().setAlpha(a);
        theme.titleTextRenderer().setAlpha(a);
    }

    public void tooltip(String text) {
        tooltip = text;
    }

    public void roundedQuad(double x, double y, double width, double height, double radius, int corners, Color color) {
        r.roundedQuad(x, y, width, height, radius, corners, color, color);
    }

    public void roundedQuad(double x, double y, double width, double height, double radius, int corners, Color colorLeft, Color colorRight) {
        r.roundedQuad(x, y, width, height, radius, corners, colorLeft, colorRight);
    }

    public void roundedBorder(double x, double y, double width, double height, double radius, int corners, double thickness, Color color) {
        r.roundedBorder(x, y, width, height, radius, corners, thickness, color);
    }

    /** The soft shadow under a floating panel. */
    public void shadow(double x, double y, double width, double height, double radius, int corners) {
        r.shadow(x, y, width, height, radius, corners, theme.scale(10), SHADOW);
    }

    public void quad(double x, double y, double width, double height, Color cTopLeft, Color cTopRight, Color cBottomRight, Color cBottomLeft) {
        r.quad(x, y, width, height, cTopLeft, cTopRight, cBottomRight, cBottomLeft);
    }

    public void quad(double x, double y, double width, double height, Color colorLeft, Color colorRight) {
        quad(x, y, width, height, colorLeft, colorRight, colorRight, colorLeft);
    }

    public void quad(double x, double y, double width, double height, Color color) {
        quad(x, y, width, height, color, color);
    }

    public void quad(WWidget widget, Color color) {
        quad(widget.x, widget.y, widget.width, widget.height, color);
    }

    public void fill(WWidget widget, Color color) {
        graphics.fill((int) widget.x, (int) widget.y, (int) (widget.x + widget.width), (int) (widget.y + widget.height), color.getPacked());
    }

    public void quad(double x, double y, double width, double height, GuiTexture texture, Color color) {
        rTex.texQuad(x, y, width, height, texture.get(width, height), color);
    }

    public void rotatedQuad(double x, double y, double width, double height, double rotation, GuiTexture texture, Color color) {
        rTex.texQuad(x, y, width, height, rotation, texture.get(width, height), color);
    }

    public void triangle(double x1, double y1, double x2, double y2, double x3, double y3, Color color) {
        r.triangle(x1, y1, x2, y2, x3, y3, color);
    }

    public void text(String text, double x, double y, Color color, boolean title) {
        texts.add(getOp(textPool, x, y, color).set(text, title ? theme.titleTextRenderer() : theme.textRenderer(), title, alpha));
    }

    public void texture(double x, double y, double width, double height, double rotation, Texture texture) {
        post(() -> {
            rTex.begin();
            rTex.texQuad(x, y, width, height, rotation, 0, 0, 1, 1, WHITE);
            rTex.end();

            rTex.render(texture.getTextureView(), texture.getSampler());
        });
    }

    public void post(Runnable task) {
        scissorStack.top().postTasks.add(task);
    }

    public void item(ItemStack itemStack, int x, int y, float scale, boolean overlay) {
        RenderUtils.drawItem(graphics, itemStack, x, y, scale, overlay, null, false);
    }

    public void absolutePost(Runnable task) {
        postTasks.add(task);
    }

    private <T extends GuiRenderOperation<T>> T getOp(Pool<T> pool, double x, double y, Color color) {
        T op = pool.get();
        op.set(x, y, color);
        return op;
    }
}
