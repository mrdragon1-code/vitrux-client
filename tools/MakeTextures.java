import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Random;

/**
 * Draws Vitrux's own artwork for each style: menu background, rotating ring, panel overlay, wordmark, and an icon for
 * Discord, and the small Discord mark of the title screen. Everything is generated from this file and the images of the
 * client. Run from the repository root with JDK 25:
 * {@code java tools/MakeTextures.java}
 */
public class MakeTextures {
    record Style(String id, int top, int bottom, int line, int light, int deep, long seed) {
    }

    static final Style[] STYLES = {
        new Style("ink-gold", 0x1B150E, 0x090706, 0xC9A45C, 0xEFE5CC, 0x5C4524, 11),
        new Style("night-teal", 0x081620, 0x020507, 0x00C8AA, 0xE6F7F4, 0x0B4A48, 23),
        new Style("slate-red", 0x202126, 0x0C0D0F, 0xC9604A, 0xEAE0D5, 0x5A2C24, 37),
        new Style("sakura", 0x241C2A, 0x161416, 0xE8A0B8, 0xF2EDF0, 0x5B4266, 53),
        new Style("matcha-neko", 0x26301F, 0x14190F, 0xA8CC80, 0xF4F0E0, 0x4E6A34, 61),
        new Style("galaxy", 0x151033, 0x07061A, 0xAA92FF, 0xECE8FA, 0x3C2C78, 71),
        new Style("snowfall", 0x172A44, 0x0A111C, 0x96D0F4, 0xECF5FC, 0x2C5478, 83),
        new Style("ember", 0x24140C, 0x0E0806, 0xE8743A, 0xF6E6D8, 0x6A2A12, 97),
    };

    static final int W = 1920, H = 1080;

    public static void main(String[] args) throws Exception {
        File assets = new File("src/main/resources/assets/vitrux-client");
        BufferedImage logo = ImageIO.read(new File(assets, "textures/vitrux_large.png"));
        Font rajdhani = Font.createFont(Font.TRUETYPE_FONT, new File(assets, "fonts/Rajdhani Medium.ttf"));
        File icons = new File("tools/discord");
        icons.mkdirs();

        // The Discord mark, sized for the icon button of the title screen
        File sprites = new File(assets, "textures/gui/sprites");
        sprites.mkdirs();
        save(scaled(ImageIO.read(new File(assets, "textures/icons/gui/discord.png")), 30), sprites, "discord.png");

        // The ornaments of the styles, white so that they take any colour
        sprites(new File(assets, "textures/icons/gui"));

        Font fredoka = face(assets, "Fredoka"), garamond = face(assets, "EBGaramond"), comfortaa = face(assets, "Comfortaa");

        for (Style style : STYLES) {
            File folder = new File(assets, "textures/themes/" + style.id());
            folder.mkdirs();
            save(background(style, rajdhani), folder, "background.png");
            save(ring(style), folder, "ring.png");
            save(panel(style), folder, "panel.png");
            Font title = switch (style.id()) {
                case "sakura", "matcha-neko" -> fredoka;
                case "ink-gold", "snowfall" -> garamond;
                case "night-teal" -> comfortaa;
                default -> rajdhani;
            };
            save(wordmark(style, title), folder, "wordmark.png");
            for (String smooth : new String[]{"background.png", "ring.png", "wordmark.png"}) {
                Files.writeString(new File(folder, smooth + ".mcmeta").toPath(), "{\"texture\": {\"blur\": true, \"clamp\": true}}");
            }
            save(icon(style, logo), icons, "vitrux-" + style.id() + ".png");
        }
    }

    static Font face(File assets, String name) throws IOException, FontFormatException {
        return Font.createFont(Font.TRUETYPE_FONT, new File(assets, "fonts/" + name + ".ttf"));
    }

    static BufferedImage scaled(BufferedImage source, int size) {
        BufferedImage result = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = smooth(result);
        g.drawImage(source.getScaledInstance(size, size, Image.SCALE_AREA_AVERAGING), 0, 0, null);
        g.dispose();
        return result;
    }

    static void save(BufferedImage image, File folder, String name) throws IOException {
        ImageIO.write(image, "png", new File(folder, name));
    }

    static Color color(int rgb, int alpha) {
        return new Color((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, Math.max(0, Math.min(255, alpha)));
    }

    static Graphics2D smooth(BufferedImage image) {
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        return g;
    }

    /** Value noise on a lattice that repeats every {@code period} cells, so tiles join without seams. */
    static double noise(double x, double y, int period, long seed) {
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
        double fx = x - x0, fy = y - y0;
        double sx = fx * fx * (3 - 2 * fx), sy = fy * fy * (3 - 2 * fy);
        double top = lerp(hash(x0, y0, period, seed), hash(x0 + 1, y0, period, seed), sx);
        double bottom = lerp(hash(x0, y0 + 1, period, seed), hash(x0 + 1, y0 + 1, period, seed), sx);
        return lerp(top, bottom, sy);
    }

    static double hash(int x, int y, int period, long seed) {
        long h = Math.floorMod(x, period) * 374761393L + Math.floorMod(y, period) * 668265263L + seed * 1442695041L;
        h = (h ^ (h >>> 13)) * 1274126177L;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535.0;
    }

    static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    /** Paper-like mottling. */
    static void grain(BufferedImage image, long seed, double strength) {
        int w = image.getWidth(), h = image.getHeight();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double u = x / (double) w, v = y / (double) h;
                double mottled = noise(u * 8, v * 8, 8, seed) - 0.5 + (noise(u * 32, v * 32, 32, seed + 1) - 0.5) * 0.6;
                double delta = mottled * 7 * strength;
                int argb = image.getRGB(x, y);
                int r = clamp(((argb >> 16) & 0xFF) + delta);
                int g = clamp(((argb >> 8) & 0xFF) + delta);
                int b = clamp((argb & 0xFF) + delta);
                image.setRGB(x, y, (argb & 0xFF000000) | (r << 16) | (g << 8) | b);
            }
        }
    }

    static int clamp(double value) {
        return (int) Math.max(0, Math.min(255, Math.round(value)));
    }

    /** A hand-drawn looking stroke: one clean line and two faint ones beside it. */
    static void ink(Graphics2D g, Shape shape, int rgb, int alpha, float width, Random random) {
        g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(color(rgb, alpha));
        g.draw(shape);
        g.setStroke(new BasicStroke(width * 0.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(color(rgb, alpha / 3));
        for (int i = 0; i < 2; i++) {
            AffineTransform nudge = AffineTransform.getTranslateInstance(random.nextGaussian() * 1.4, random.nextGaussian() * 1.4);
            g.draw(nudge.createTransformedShape(shape));
        }
    }

    static Ellipse2D circle(double cx, double cy, double r) {
        return new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2);
    }

    static BufferedImage background(Style s, Font font) {
        BufferedImage image = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = smooth(image);
        Random random = new Random(s.seed());

        g.setPaint(new GradientPaint(0, 0, color(s.top(), 255), 0, H, color(s.bottom(), 255)));
        g.fillRect(0, 0, W, H);

        double cx = W / 2.0, cy = H * 0.50;
        g.setPaint(new RadialGradientPaint(new Point2D.Double(cx, cy), (float) (H * 0.85), new float[]{0f, 1f},
            new Color[]{color(s.deep(), 90), color(s.deep(), 0)}));
        g.fillRect(0, 0, W, H);

        switch (s.id()) {
            case "ink-gold" -> study(g, s, font, random);
            case "night-teal" -> aquarium(g, s, random);
            case "slate-red", "ember" -> workshop(g, s, font, random);
            case "matcha-neko" -> catCafe(g, s, random);
            case "galaxy" -> deepSky(g, s, random);
            case "snowfall" -> winter(g, s, random);
            default -> hanami(g, s, random);
        }

        // Vignette
        g.setPaint(new RadialGradientPaint(new Point2D.Double(cx, cy), (float) (W * 0.62), new float[]{0f, 0.55f, 1f},
            new Color[]{color(0, 0), color(0, 20), color(0, 205)}));
        g.fillRect(0, 0, W, H);
        g.dispose();

        grain(image, s.seed(), 1.0);
        return image;
    }

    /** Ink Gold, the study of a master: measured figures on dark paper, mended with gold. */
    static void study(Graphics2D g, Style s, Font font, Random random) {
        double cx = W / 2.0, cy = H * 0.50, r = H * 0.455;

        // Faint measuring grid, an eighth of the figure's height per cell
        double cell = r * 2 / 8;
        g.setStroke(new BasicStroke(1f));
        for (double x = cx % cell; x < W; x += cell) {
            g.setColor(color(s.line(), 13));
            g.draw(new Line2D.Double(x, 0, x, H));
        }
        for (double y = cy % cell; y < H; y += cell) {
            g.setColor(color(s.line(), 13));
            g.draw(new Line2D.Double(0, y, W, y));
        }

        // The circle and the square of the proportions, sharing their base line
        double side = r * 1.78;
        double base = cy + r;
        Rectangle2D square = new Rectangle2D.Double(cx - side / 2, base - side, side, side);
        ink(g, circle(cx, cy, r), s.line(), 118, 2.2f, random);
        ink(g, square, s.line(), 96, 1.9f, random);
        ink(g, circle(cx, cy, r * 1.075), s.line(), 40, 1.2f, random);
        ink(g, new Line2D.Double(square.getMinX(), square.getMinY(), square.getMaxX(), square.getMaxY()), s.line(), 26, 1f, random);
        ink(g, new Line2D.Double(square.getMaxX(), square.getMinY(), square.getMinX(), square.getMaxY()), s.line(), 26, 1f, random);

        // Proportion lines running to the edges, with numbered marks
        g.setFont(font.deriveFont(18f));
        String[] marks = {"I", "II", "III", "IV", "V", "VI", "VII"};
        for (int i = 1; i < 8; i++) {
            double y = square.getMinY() + side * i / 8;
            g.setColor(color(s.line(), 30));
            g.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[]{3, 9}, 0));
            g.draw(new Line2D.Double(120, y, W - 120, y));
            g.setColor(color(s.light(), 70));
            g.drawString(marks[i - 1], 82, (float) y + 6);
            g.drawString(marks[i - 1], W - 104, (float) y + 6);
        }

        // Compass arcs from the lower corners of the square
        for (int i = 1; i <= 3; i++) {
            double reach = side * (0.38 + i * 0.21);
            ink(g, new Arc2D.Double(square.getMinX() - reach, base - reach, reach * 2, reach * 2, 4, 74, Arc2D.OPEN), s.line(), 34 - i * 6, 1.1f, random);
            ink(g, new Arc2D.Double(square.getMaxX() - reach, base - reach, reach * 2, reach * 2, 102, 74, Arc2D.OPEN), s.line(), 34 - i * 6, 1.1f, random);
        }

        // Golden-section spirals in two opposite corners
        spiral(g, s, 305, 300, 215, 0, random);
        spiral(g, s, W - 305, H - 300, 215, Math.PI, random);

        // Ticks round the circle
        for (int degree = 0; degree < 360; degree += 3) {
            double a = Math.toRadians(degree);
            double inner = degree % 45 == 0 ? r * 1.075 - 22 : degree % 15 == 0 ? r * 1.075 - 13 : r * 1.075 - 6;
            g.setStroke(new BasicStroke(degree % 15 == 0 ? 1.6f : 1f));
            g.setColor(color(s.line(), degree % 15 == 0 ? 96 : 48));
            g.draw(new Line2D.Double(cx + Math.cos(a) * inner, cy + Math.sin(a) * inner, cx + Math.cos(a) * r * 1.075, cy + Math.sin(a) * r * 1.075));
        }

        // Points where the figures meet
        double[][] points = {{cx, cy - r}, {cx, base}, {square.getMinX(), square.getMinY()}, {square.getMaxX(), square.getMinY()},
            {square.getMinX(), base}, {square.getMaxX(), base}, {cx - r, cy}, {cx + r, cy}};
        for (double[] p : points) {
            g.setColor(color(s.line(), 45));
            g.fill(circle(p[0], p[1], 9));
            g.setColor(color(s.light(), 190));
            g.fill(circle(p[0], p[1], 2.6));
        }

        kintsugi(g, s, -20, H * 0.72, -0.45, 640, random);
        kintsugi(g, s, W + 20, H * 0.20, Math.PI - 0.35, 560, random);
    }

    /** A crack filled with gold: a wandering line that forks now and then and thins as it goes. */
    static void kintsugi(Graphics2D g, Style s, double x, double y, double heading, double length, Random random) {
        double travelled = 0, angle = heading;
        while (travelled < length) {
            double step = 18 + random.nextDouble() * 30;
            angle = heading + (angle - heading) * 0.5 + random.nextGaussian() * 0.45;
            double nx = x + Math.cos(angle) * step, ny = y + Math.sin(angle) * step;
            float width = (float) (0.8 + 3.4 * (1 - travelled / length));

            g.setStroke(new BasicStroke(width * 3, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(color(s.line(), 22));
            g.draw(new Line2D.Double(x, y, nx, ny));
            g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(color(s.line(), 190));
            g.draw(new Line2D.Double(x, y, nx, ny));

            if (length > 160 && random.nextDouble() < 0.16) kintsugi(g, s, nx, ny, angle + (random.nextBoolean() ? 0.9 : -0.9), length * 0.3, random);

            x = nx;
            y = ny;
            travelled += step;
        }
    }

    /** Night Teal, a night aquarium: light falling through water, jellyfish, weeds and bubbles. */
    static void aquarium(Graphics2D g, Style s, Random random) {
        for (int i = 0; i < 7; i++) {
            double top = 160 + i * 260 + random.nextDouble() * 90, wide = 50 + random.nextDouble() * 110, lean = 180 + random.nextDouble() * 160;
            Path2D ray = new Path2D.Double();
            ray.moveTo(top, -10);
            ray.lineTo(top + wide, -10);
            ray.lineTo(top + wide * 2.2 - lean, H * 0.85);
            ray.lineTo(top - lean, H * 0.85);
            ray.closePath();
            g.setPaint(new GradientPaint(0, 0, color(s.line(), 24), 0, (float) (H * 0.85), color(s.line(), 0)));
            g.fill(ray);
        }

        jellyfish(g, s, 310, 300, 130, 190, random);
        jellyfish(g, s, W - 380, 520, 170, 205, random);
        jellyfish(g, s, W - 190, 170, 60, 130, random);
        jellyfish(g, s, 560, 780, 48, 110, random);

        for (int weed = 0; weed < 34; weed++) {
            double x = weed < 17 ? random.nextDouble() * 520 : W - random.nextDouble() * 520;
            double height = 90 + random.nextDouble() * 250, sway = 14 + random.nextDouble() * 30;
            Path2D stem = new Path2D.Double();
            stem.moveTo(x, H + 10);
            stem.curveTo(x - sway, H - height * 0.35, x + sway, H - height * 0.65, x - sway * 0.4, H - height);
            g.setStroke(new BasicStroke(3 + random.nextFloat() * 7, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(color(s.deep(), 130 + random.nextInt(90)));
            g.draw(stem);
        }

        for (int i = 0; i < 110; i++) {
            bubble(g, s, random.nextDouble() * W, random.nextDouble() * H, 2 + Math.pow(random.nextDouble(), 3) * 18, 60 + random.nextInt(80));
        }
    }

    static void jellyfish(Graphics2D g, Style s, double x, double y, double radius, int alpha, Random random) {
        g.setPaint(new RadialGradientPaint(new Point2D.Double(x, y), (float) (radius * 2.4), new float[]{0f, 1f},
            new Color[]{color(s.line(), alpha / 4), color(s.line(), 0)}));
        g.fill(circle(x, y, radius * 2.4));

        Path2D bell = new Path2D.Double();
        bell.moveTo(x - radius, y);
        bell.curveTo(x - radius, y - radius * 1.25, x + radius, y - radius * 1.25, x + radius, y);
        for (int i = 4; i > 0; i--) {
            double from = x - radius + radius * 2 * i / 4, to = x - radius + radius * 2 * (i - 1) / 4;
            bell.quadTo((from + to) / 2, y - radius * 0.2, to, y);
        }
        bell.closePath();
        g.setPaint(new GradientPaint(0, (float) (y - radius), color(s.light(), alpha * 2 / 3), 0, (float) y, color(s.line(), alpha / 5)));
        g.fill(bell);
        g.setStroke(new BasicStroke(2f));
        g.setColor(color(s.line(), alpha));
        g.draw(bell);

        for (int i = 0; i < 9; i++) {
            double sx = x - radius * 0.8 + radius * 1.6 * i / 8, long_ = radius * (1.5 + random.nextDouble() * 1.4);
            double sway = radius * (0.16 + random.nextDouble() * 0.2) * (i % 2 == 0 ? 1 : -1);
            Path2D tentacle = new Path2D.Double();
            tentacle.moveTo(sx, y);
            tentacle.curveTo(sx + sway, y + long_ * 0.3, sx - sway, y + long_ * 0.65, sx + sway * 0.5, y + long_);
            g.setStroke(new BasicStroke(i % 3 == 0 ? 3f : 1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(color(s.line(), alpha / 2));
            g.draw(tentacle);
        }
    }

    static void bubble(Graphics2D g, Style s, double x, double y, double radius, int alpha) {
        g.setStroke(new BasicStroke((float) Math.max(1, radius * 0.12)));
        g.setColor(color(s.line(), alpha));
        g.draw(circle(x, y, radius));
        g.setColor(color(s.light(), alpha));
        g.fill(circle(x - radius * 0.35, y - radius * 0.35, radius * 0.18));
    }

    /** Slate Red, a tidy workshop: a pegboard, rulers along the edges and parts drawn to scale. */
    static void workshop(Graphics2D g, Style s, Font font, Random random) {
        g.setColor(color(0, 80));
        for (int x = 32; x < W; x += 48) {
            for (int y = 32; y < H; y += 48) g.fill(circle(x, y, 4));
        }

        gear(g, s, 290, 330, 170, 18, 120);
        gear(g, s, 478, 468, 82, 10, 90);
        gear(g, s, W - 320, H - 300, 200, 22, 120);
        gear(g, s, W - 128, H - 480, 66, 9, 90);

        for (int i = 0; i < 6; i++) {
            double x = i < 3 ? 140 + i * 120 : W - 440 + (i - 3) * 120, y = i < 3 ? H - 190 : 190;
            hexNut(g, s, x, y, 30 + i % 3 * 9, random.nextDouble() * 1.04);
        }

        g.setFont(font.deriveFont(18f));
        for (int x = 0; x <= W; x += 12) {
            int length = x % 120 == 0 ? 30 : x % 60 == 0 ? 18 : 9;
            g.setColor(color(s.light(), x % 120 == 0 ? 110 : 60));
            g.fillRect(x, H - length, 2, length);
            if (x % 120 == 0 && x > 0) g.drawString(String.valueOf(x / 12), x + 6, H - 24);
        }

        g.setColor(color(s.line(), 200));
        g.fillRect(0, 0, 12, H);
        for (int i = 0; i < 9; i++) {
            Path2D stripe = new Path2D.Double();
            double x = W - 360 + i * 44;
            stripe.moveTo(x, 40);
            stripe.lineTo(x + 20, 40);
            stripe.lineTo(x - 4, 64);
            stripe.lineTo(x - 24, 64);
            stripe.closePath();
            g.fill(stripe);
        }
    }

    static Shape gearShape(double x, double y, double radius, int teeth) {
        Path2D path = new Path2D.Double();
        for (int i = 0; i < teeth * 4; i++) {
            double angle = Math.PI * 2 * i / (teeth * 4);
            double r = i % 4 < 2 ? radius : radius * 0.86;
            if (i == 0) path.moveTo(x + Math.cos(angle) * r, y + Math.sin(angle) * r);
            else path.lineTo(x + Math.cos(angle) * r, y + Math.sin(angle) * r);
        }
        path.closePath();
        return path;
    }

    static void gear(Graphics2D g, Style s, double x, double y, double radius, int teeth, int alpha) {
        g.setStroke(new BasicStroke(2.5f));
        g.setColor(color(s.line(), alpha));
        g.draw(gearShape(x, y, radius, teeth));
        g.draw(circle(x, y, radius * 0.56));
        g.draw(circle(x, y, radius * 0.18));
        g.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[]{14, 6, 3, 6}, 0));
        g.setColor(color(s.light(), alpha / 2));
        g.draw(new Line2D.Double(x - radius * 1.25, y, x + radius * 1.25, y));
        g.draw(new Line2D.Double(x, y - radius * 1.25, x, y + radius * 1.25));
    }

    static void hexNut(Graphics2D g, Style s, double x, double y, double radius, double turn) {
        Path2D hex = new Path2D.Double();
        for (int i = 0; i < 6; i++) {
            double angle = turn + Math.PI / 3 * i;
            if (i == 0) hex.moveTo(x + Math.cos(angle) * radius, y + Math.sin(angle) * radius);
            else hex.lineTo(x + Math.cos(angle) * radius, y + Math.sin(angle) * radius);
        }
        hex.closePath();
        g.setStroke(new BasicStroke(2f));
        g.setColor(color(s.light(), 80));
        g.draw(hex);
        g.draw(circle(x, y, radius * 0.5));
    }

    /** Sakura, blossom viewing by night: a full moon, soft hills, boughs and falling petals. */
    static void hanami(Graphics2D g, Style s, Random random) {
        double moonX = W * 0.74, moonY = H * 0.24;
        g.setPaint(new RadialGradientPaint(new Point2D.Double(moonX, moonY), 420f, new float[]{0f, 1f},
            new Color[]{color(s.line(), 70), color(s.line(), 0)}));
        g.fill(circle(moonX, moonY, 420));
        g.setPaint(new GradientPaint((float) moonX, (float) (moonY - 120), color(0xFBEFF4, 235), (float) moonX, (float) (moonY + 120), color(s.line(), 205)));
        g.fill(circle(moonX, moonY, 118));

        for (int i = 0; i < 160; i++) {
            g.setColor(color(s.light(), 30 + random.nextInt(110)));
            g.fill(circle(random.nextDouble() * W, random.nextDouble() * H * 0.6, 0.6 + random.nextDouble() * 1.6));
        }

        int[] hills = {0x32263A, 0x261D2C, 0x1B151E};
        for (int layer = 0; layer < hills.length; layer++) {
            double base = H * (0.76 + layer * 0.08);
            Path2D hill = new Path2D.Double();
            hill.moveTo(0, H);
            hill.lineTo(0, base);
            for (int i = 0; i < 4; i++) {
                double x = W / 4.0 * i;
                hill.quadTo(x + W / 8.0, base - 60 - random.nextDouble() * 110 + layer * 20, x + W / 4.0, base + random.nextGaussian() * 20);
            }
            hill.lineTo(W, H);
            hill.closePath();
            g.setColor(color(hills[layer], 235));
            g.fill(hill);
        }

        blossoms(g, s, random);
    }

    /** Matcha Neko, a cat café after hours: cats on the shelves, a cup of tea, trailing leaves and paw prints. */
    static void catCafe(Graphics2D g, Style s, Random random) {
        for (int x = 40; x < W; x += 96) {
            for (int y = 40; y < H; y += 96) {
                g.setColor(color(s.light(), 12));
                g.fill(circle(x + (y / 96 % 2) * 48, y, 7));
            }
        }

        // Counter and shelves
        g.setPaint(new GradientPaint(0, H - 170, color(0x4A3526, 235), 0, H, color(0x241A12, 255)));
        g.fillRect(0, H - 170, W, 170);
        g.setColor(color(0x6B4C36, 255));
        g.fillRect(0, H - 176, W, 12);
        g.fill(new RoundRectangle2D.Double(90, 460, 430, 18, 12, 12));
        g.fill(new RoundRectangle2D.Double(W - 470, 360, 380, 18, 12, 12));

        cat(g, 0x11150D, 200, 460, 1.0, 1);
        cat(g, 0x1B2114, 400, 460, 0.75, -1);
        cat(g, 0x11150D, W - 300, 360, 0.9, -1);
        cat(g, 0x0B0E08, 1560, H - 176, 1.25, -1);

        // The cup, with steam
        double x = 330, y = H - 176;
        g.setColor(color(s.light(), 225));
        g.fill(new RoundRectangle2D.Double(x - 80, y - 120, 160, 120, 40, 70));
        g.setStroke(round(16f));
        g.draw(new Arc2D.Double(x + 52, y - 96, 62, 62, -90, 180, Arc2D.OPEN));
        g.setColor(color(s.line(), 255));
        g.fill(new Ellipse2D.Double(x - 68, y - 130, 136, 30));
        paw(g, x, y - 52, 48, s.line(), 255);
        g.setStroke(round(6f));
        g.setColor(color(s.light(), 90));
        for (int i = -1; i <= 1; i++) {
            Path2D steam = new Path2D.Double();
            steam.moveTo(x + i * 34, y - 142);
            steam.curveTo(x + i * 34 - 24, y - 180, x + i * 34 + 24, y - 205, x + i * 34, y - 245);
            g.draw(steam);
        }

        // Vines hanging from the ceiling
        for (int vine = 0; vine < 12; vine++) {
            double vx = vine < 6 ? 40 + vine * 74 : W - 40 - (vine - 6) * 74;
            double length = 120 + random.nextDouble() * 230;
            g.setStroke(round(3f));
            g.setColor(color(s.line(), 110));
            g.draw(new QuadCurve2D.Double(vx, -10, vx + random.nextGaussian() * 40, length * 0.6, vx + random.nextGaussian() * 20, length));
            for (int i = 0; i < 9; i++) {
                leaf(g, vx + random.nextGaussian() * 16, length * i / 9 + 12, 18 + random.nextDouble() * 16, random.nextDouble() * 6.3,
                    s.line(), 90 + random.nextInt(120));
            }
        }

        // A trail of prints crossing the room
        for (int i = 0; i < 14; i++) {
            AffineTransform before = g.getTransform();
            g.translate(620 + i * 82, H - 250 - Math.sin(i * 0.45) * 90 - (i % 2) * 38);
            g.rotate(1.35 - Math.cos(i * 0.45) * 0.4);
            paw(g, 0, 0, 30, s.light(), 26 + i * 4);
            g.setTransform(before);
        }
    }

    /** A sitting cat seen from behind, its feet at the given point. */
    static void cat(Graphics2D g, int rgb, double x, double y, double size, int tailSide) {
        g.setColor(color(rgb, 245));
        g.fill(new Ellipse2D.Double(x - 48 * size, y - 100 * size, 96 * size, 104 * size));
        double headY = y - 118 * size;
        g.fill(circle(x, headY, 36 * size));
        for (int side = -1; side <= 1; side += 2) {
            Path2D ear = new Path2D.Double();
            ear.moveTo(x + side * 34 * size, headY - 10 * size);
            ear.lineTo(x + side * 28 * size, headY - 54 * size);
            ear.lineTo(x + side * 4 * size, headY - 32 * size);
            ear.closePath();
            g.fill(ear);
        }
        Path2D tail = new Path2D.Double();
        tail.moveTo(x + tailSide * 30 * size, y - 12 * size);
        tail.curveTo(x + tailSide * 110 * size, y + 4 * size, x + tailSide * 108 * size, y - 70 * size, x + tailSide * 82 * size, y - 92 * size);
        g.setStroke(round((float) (17 * size)));
        g.draw(tail);
    }

    /** Galaxy, a night of stargazing: coloured clouds, a ringed planet, constellations and shooting stars. */
    static void deepSky(Graphics2D g, Style s, Random random) {
        int[] clouds = {0x5B3CC4, 0x2C5AC8, 0xB04CA8, 0x3C2C78};
        for (int i = 0; i < 26; i++) {
            double t = i / 25.0;
            double x = t * W + random.nextGaussian() * 120, y = H * (0.78 - t * 0.55) + random.nextGaussian() * 110;
            double r = 150 + random.nextDouble() * 220;
            int rgb = clouds[random.nextInt(clouds.length)];
            g.setPaint(new RadialGradientPaint(new Point2D.Double(x, y), (float) r, new float[]{0f, 1f},
                new Color[]{color(rgb, 48), color(rgb, 0)}));
            g.fill(circle(x, y, r));
        }

        for (int i = 0; i < 700; i++) {
            g.setColor(color(i % 5 == 0 ? s.line() : s.light(), 40 + random.nextInt(170)));
            g.fill(circle(random.nextDouble() * W, random.nextDouble() * H, 0.5 + Math.pow(random.nextDouble(), 4) * 2.6));
        }
        for (int i = 0; i < 18; i++) {
            g.setColor(color(s.light(), 130 + random.nextInt(100)));
            g.fill(sparkle(random.nextDouble() * W, random.nextDouble() * H, 6 + random.nextDouble() * 13));
        }

        ringedPlanet(g, s, W - 360, 280, 130);
        g.setPaint(new GradientPaint(210, H - 330, color(0xD8CCFF, 235), 330, H - 190, color(0x4A3A90, 235)));
        g.fill(circle(270, H - 260, 62));
        g.setColor(color(0x3C2C78, 110));
        g.fill(circle(250, H - 280, 15));
        g.fill(circle(296, H - 244, 10));

        double[][][] constellations = {
            {{150, 190}, {260, 150}, {330, 250}, {450, 230}, {520, 330}},
            {{W - 520, H - 190}, {W - 420, H - 300}, {W - 300, H - 240}, {W - 210, H - 360}, {W - 130, H - 290}},
        };
        for (double[][] points : constellations) {
            g.setStroke(new BasicStroke(1.2f));
            g.setColor(color(s.line(), 90));
            for (int i = 1; i < points.length; i++) g.draw(new Line2D.Double(points[i - 1][0], points[i - 1][1], points[i][0], points[i][1]));
            g.setColor(color(s.light(), 220));
            for (double[] p : points) g.fill(sparkle(p[0], p[1], 11));
        }

        for (int i = 0; i < 3; i++) {
            double x = 420 + i * 460 + random.nextDouble() * 120, y = 90 + random.nextDouble() * 120;
            g.setPaint(new GradientPaint((float) x, (float) y, color(s.light(), 220), (float) (x - 190), (float) (y - 80), color(s.light(), 0)));
            g.setStroke(round(2.4f));
            g.draw(new Line2D.Double(x, y, x - 190, y - 80));
        }
    }

    static void ringedPlanet(Graphics2D g, Style s, double x, double y, double r) {
        AffineTransform before = g.getTransform();
        g.rotate(-0.38, x, y);
        g.setStroke(new BasicStroke((float) (r * 0.12)));
        g.setColor(color(s.line(), 150));
        Ellipse2D ring = new Ellipse2D.Double(x - r * 1.75, y - r * 0.42, r * 3.5, r * 0.84);
        g.draw(new Arc2D.Double(ring.getBounds2D(), 0, 180, Arc2D.OPEN));
        g.setPaint(new GradientPaint((float) (x - r), (float) (y - r), color(0xC9B8FF, 255), (float) (x + r), (float) (y + r), color(0x35246E, 255)));
        g.fill(circle(x, y, r));
        g.setStroke(new BasicStroke((float) (r * 0.12)));
        g.setColor(color(s.line(), 205));
        g.draw(new Arc2D.Double(ring.getBounds2D(), 180, 180, Arc2D.OPEN));
        g.setTransform(before);
    }

    /** Snowfall, a winter night: northern lights over snowy peaks and pines. */
    static void winter(Graphics2D g, Style s, Random random) {
        for (int i = 0; i < 220; i++) {
            g.setColor(color(s.light(), 30 + random.nextInt(130)));
            g.fill(circle(random.nextDouble() * W, random.nextDouble() * H * 0.6, 0.5 + random.nextDouble() * 1.5));
        }

        int[] lights = {0x4CE0B0, 0x5AB8F0, 0x9A8CF0};
        for (int band = 0; band < lights.length; band++) {
            for (int x = 0; x < W; x += 7) {
                double top = 110 + band * 70 + Math.sin(x / 230.0 + band * 2) * 80 + Math.sin(x / 77.0 + band) * 22;
                double high = 170 + Math.sin(x / 130.0 + band) * 60 + random.nextDouble() * 40;
                g.setPaint(new LinearGradientPaint(0, (float) top, 0, (float) (top + high), new float[]{0f, 0.25f, 1f},
                    new Color[]{color(lights[band], 0), color(lights[band], 40), color(lights[band], 0)}));
                g.fill(new Rectangle2D.Double(x, top, 9, high));
            }
        }

        int[] rock = {0x2A4160, 0x1D2F48, 0x132236};
        for (int layer = 0; layer < rock.length; layer++) {
            double base = H * (0.70 + layer * 0.09);
            for (int i = -1; i < 6; i++) {
                double x = i * 380 + layer * 130 + random.nextDouble() * 90, wide = 330 + random.nextDouble() * 160;
                double peak = base - 130 - random.nextDouble() * 170 + layer * 50;
                Path2D mountain = new Path2D.Double();
                mountain.moveTo(x - wide, H);
                mountain.lineTo(x, peak);
                mountain.lineTo(x + wide, H);
                mountain.closePath();
                g.setColor(color(rock[layer], 255));
                g.fill(mountain);

                double snow = (H - peak) * 0.16, spread = wide * 0.16;
                Path2D cap = new Path2D.Double();
                cap.moveTo(x, peak);
                cap.lineTo(x + spread, peak + snow);
                cap.lineTo(x + spread * 0.35, peak + snow * 0.72);
                cap.lineTo(x - spread * 0.1, peak + snow * 1.12);
                cap.lineTo(x - spread * 0.55, peak + snow * 0.7);
                cap.lineTo(x - spread, peak + snow);
                cap.closePath();
                g.setColor(color(s.light(), 190 - layer * 40));
                g.fill(cap);
            }
        }

        for (int i = 0; i < 70; i++) {
            double x = i < 35 ? random.nextDouble() * 560 : W - random.nextDouble() * 560;
            pine(g, x, H + 10, 70 + random.nextDouble() * 150);
        }

        for (int i = 0; i < 130; i++) {
            double r = 2 + Math.pow(random.nextDouble(), 3) * 15;
            snowflake(g, random.nextDouble() * W, random.nextDouble() * H, r, s.light(), 50 + random.nextInt(120));
        }
    }

    static void pine(Graphics2D g, double x, double y, double high) {
        g.setColor(color(0x08121E, 245));
        for (int i = 0; i < 4; i++) {
            double top = y - high + i * high * 0.2, wide = high * (0.11 + i * 0.045);
            Path2D tier = new Path2D.Double();
            tier.moveTo(x, top);
            tier.lineTo(x + wide, top + high * 0.34);
            tier.lineTo(x - wide, top + high * 0.34);
            tier.closePath();
            g.fill(tier);
        }
        g.fill(new Rectangle2D.Double(x - high * 0.03, y - high * 0.2, high * 0.06, high * 0.2));
    }

    /** A paw print: the pad and four toes, within a square of the given size. */
    static void paw(Graphics2D g, double x, double y, double size, int rgb, int alpha) {
        g.setColor(color(rgb, alpha));
        Path2D pad = new Path2D.Double();
        pad.moveTo(x, y - size * 0.06);
        pad.curveTo(x + size * 0.22, y - size * 0.06, x + size * 0.42, y + size * 0.3, x + size * 0.24, y + size * 0.42);
        pad.curveTo(x + size * 0.1, y + size * 0.5, x + size * 0.04, y + size * 0.38, x, y + size * 0.38);
        pad.curveTo(x - size * 0.04, y + size * 0.38, x - size * 0.1, y + size * 0.5, x - size * 0.24, y + size * 0.42);
        pad.curveTo(x - size * 0.42, y + size * 0.3, x - size * 0.22, y - size * 0.06, x, y - size * 0.06);
        pad.closePath();
        g.fill(pad);
        g.fill(new Ellipse2D.Double(x - size * 0.49, y - size * 0.18, size * 0.22, size * 0.28));
        g.fill(new Ellipse2D.Double(x + size * 0.27, y - size * 0.18, size * 0.22, size * 0.28));
        g.fill(new Ellipse2D.Double(x - size * 0.25, y - size * 0.46, size * 0.22, size * 0.3));
        g.fill(new Ellipse2D.Double(x + size * 0.03, y - size * 0.46, size * 0.22, size * 0.3));
    }

    /** A pointed leaf with its stem end on the given point. */
    static void leaf(Graphics2D g, double x, double y, double length, double turn, int rgb, int alpha) {
        AffineTransform before = g.getTransform();
        g.translate(x, y);
        g.rotate(turn);
        Path2D leaf = new Path2D.Double();
        leaf.moveTo(0, 0);
        leaf.quadTo(-length * 0.5, -length * 0.45, 0, -length);
        leaf.quadTo(length * 0.5, -length * 0.45, 0, 0);
        leaf.closePath();
        g.setColor(color(rgb, alpha));
        g.fill(leaf);
        g.setTransform(before);
    }

    /** A star of four points with hollow sides. */
    static Shape sparkle(double x, double y, double r) {
        double c = r * 0.18;
        Path2D star = new Path2D.Double();
        star.moveTo(x, y - r);
        star.quadTo(x + c, y - c, x + r, y);
        star.quadTo(x + c, y + c, x, y + r);
        star.quadTo(x - c, y + c, x - r, y);
        star.quadTo(x - c, y - c, x, y - r);
        star.closePath();
        return star;
    }

    static void snowflake(Graphics2D g, double x, double y, double r, int rgb, int alpha) {
        g.setStroke(round((float) Math.max(1, r * 0.17)));
        g.setColor(color(rgb, alpha));
        for (int arm = 0; arm < 6; arm++) {
            double a = Math.PI / 3 * arm - Math.PI / 2;
            double dx = Math.cos(a), dy = Math.sin(a);
            g.draw(new Line2D.Double(x, y, x + dx * r, y + dy * r));
            if (r < 6) continue;
            for (int side = -1; side <= 1; side += 2) {
                double b = a + side * 0.75;
                g.draw(new Line2D.Double(x + dx * r * 0.58, y + dy * r * 0.58,
                    x + dx * r * 0.58 + Math.cos(b) * r * 0.3, y + dy * r * 0.58 + Math.sin(b) * r * 0.3));
            }
        }
    }

    /** A petal with its notch, its stem end on the origin and its tip upwards. */
    static Shape petal(double length) {
        double w = length * 0.42;
        Path2D path = new Path2D.Double();
        path.moveTo(0, 0);
        path.curveTo(-w * 1.3, -length * 0.25, -w * 1.15, -length * 0.85, -w * 0.42, -length);
        path.quadTo(-w * 0.12, -length * 0.94, 0, -length * 0.82);
        path.quadTo(w * 0.12, -length * 0.94, w * 0.42, -length);
        path.curveTo(w * 1.15, -length * 0.85, w * 1.3, -length * 0.25, 0, 0);
        path.closePath();
        return path;
    }

    static void loosePetal(Graphics2D g, double x, double y, double size, double turn, int rgb, int alpha) {
        AffineTransform before = g.getTransform();
        g.translate(x, y);
        g.rotate(turn);
        g.setColor(color(rgb, alpha));
        g.fill(petal(size));
        g.setTransform(before);
    }

    static void blossom(Graphics2D g, double x, double y, double size, double turn, int rgb, int heart, int alpha) {
        for (int i = 0; i < 5; i++) loosePetal(g, x, y, size, turn + Math.PI * 2 / 5 * i, rgb, alpha);
        g.setColor(color(heart, Math.min(255, alpha + 60)));
        g.fill(circle(x, y, size * 0.16));
    }

    /** A bough of cherry blossom reaching in from a corner: its branches and their flowers. */
    static void bough(Graphics2D g, Style s, double fromX, double fromY, int toRight, Random random) {
        for (int branch = 0; branch < 3; branch++) {
            double endX = fromX + toRight * (330 + branch * 150), endY = fromY + 300 - branch * 95;
            double midX = (fromX + endX) / 2 + toRight * 40, midY = (fromY + endY) / 2 - 70;
            g.setStroke(new BasicStroke(13 - branch * 3.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(color(0x6A4A5C, 215));
            g.draw(new QuadCurve2D.Double(fromX, fromY, midX, midY, endX, endY));

            for (int i = 0; i < 16 - branch * 2; i++) {
                double t = 0.25 + random.nextDouble() * 0.75, u = 1 - t;
                double x = u * u * fromX + 2 * u * t * midX + t * t * endX + random.nextGaussian() * 24;
                double y = u * u * fromY + 2 * u * t * midY + t * t * endY + random.nextGaussian() * 24;
                blossom(g, x, y, 15 + random.nextDouble() * 17, random.nextDouble() * 6.3,
                    random.nextBoolean() ? s.line() : 0xF3C6D6, 0xC9A0DC, 120 + random.nextInt(100));
            }
        }
    }

    static void blossoms(Graphics2D g, Style s, Random random) {
        bough(g, s, -30, -20, 1, random);
        bough(g, s, W + 30, H * 0.12, -1, random);

        for (int i = 0; i < 90; i++) {
            loosePetal(g, random.nextDouble() * W, H * 0.25 + random.nextDouble() * H * 0.75, 8 + random.nextDouble() * 14,
                random.nextDouble() * 6.3, i % 4 == 0 ? 0xC9A0DC : s.line(), 35 + random.nextInt(75));
        }
    }

    /** The panel pattern of Sakura: sparse, faint blossoms and petals that join without seams. */
    static BufferedImage blossomPanel(Style s) {
        int size = 256;
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = smooth(image);
        Random random = new Random(s.seed() + 100);
        for (int i = 0; i < 14; i++) {
            double x = random.nextInt(size), y = random.nextInt(size), turn = random.nextDouble() * 6.3;
            for (int dx = -size; dx <= size; dx += size) {
                for (int dy = -size; dy <= size; dy += size) {
                    if (i < 3) blossom(g, x + dx, y + dy, 11, turn, s.line(), s.light(), 17);
                    else loosePetal(g, x + dx, y + dy, 9, turn, s.line(), 22);
                }
            }
        }
        g.dispose();
        return image;
    }

    interface Drawing {
        void draw(Graphics2D g);
    }

    /** A 64 pixel ornament drawn in white. */
    static void sprite(File folder, String name, Drawing drawing) throws IOException {
        BufferedImage image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = smooth(image);
        g.setColor(Color.WHITE);
        drawing.draw(g);
        g.dispose();
        save(image, folder, name + ".png");
    }

    static Color white(int alpha) {
        return new Color(255, 255, 255, alpha);
    }

    static BasicStroke round(float width) {
        return new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    }

    static Path2D diamond(double x, double y, double wide, double high) {
        Path2D path = new Path2D.Double();
        path.moveTo(x, y - high);
        path.lineTo(x + wide, y);
        path.lineTo(x, y + high);
        path.lineTo(x - wide, y);
        path.closePath();
        return path;
    }

    static void sprites(File folder) throws IOException {
        sprite(folder, "petal", g -> {
            g.translate(32, 61);
            g.fill(petal(58));
        });
        sprite(folder, "flower", g -> {
            for (int i = 0; i < 5; i++) loosePetal(g, 32, 33, 31, Math.PI * 2 / 5 * i, 0xFFFFFF, 255);
            g.setComposite(AlphaComposite.Clear);
            g.fill(circle(32, 33, 6));
        });
        sprite(folder, "heart", g -> {
            Path2D heart = new Path2D.Double();
            heart.moveTo(32, 58);
            heart.curveTo(8, 42, 2, 30, 4, 20);
            heart.curveTo(8, 4, 27, 4, 32, 19);
            heart.curveTo(37, 4, 56, 4, 60, 20);
            heart.curveTo(62, 30, 56, 42, 32, 58);
            heart.closePath();
            g.fill(heart);
        });
        sprite(folder, "bow", g -> {
            for (int side = -1; side <= 1; side += 2) {
                Path2D loop = new Path2D.Double();
                loop.moveTo(32, 28);
                loop.curveTo(32 + side * 16, 6, 32 + side * 31, 10, 32 + side * 29, 28);
                loop.curveTo(32 + side * 31, 46, 32 + side * 16, 46, 32, 30);
                loop.closePath();
                g.fill(loop);

                Path2D tail = new Path2D.Double();
                tail.moveTo(32 + side * 3, 34);
                tail.lineTo(32 + side * 22, 56);
                tail.lineTo(32 + side * 13, 53);
                tail.lineTo(32 + side * 9, 61);
                tail.closePath();
                g.fill(tail);
            }
            g.setComposite(AlphaComposite.Clear);
            g.fill(circle(32, 30, 10));
            g.setComposite(AlphaComposite.SrcOver);
            g.fill(circle(32, 30, 8));
        });
        sprite(folder, "ear", g -> {
            Path2D ear = new Path2D.Double();
            ear.moveTo(6, 62);
            ear.quadTo(14, 20, 27, 8);
            ear.quadTo(32, 3, 37, 8);
            ear.quadTo(50, 20, 58, 62);
            ear.closePath();
            g.fill(ear);
            Path2D inner = new Path2D.Double();
            inner.moveTo(18, 62);
            inner.quadTo(23, 34, 32, 23);
            inner.quadTo(41, 34, 46, 62);
            inner.closePath();
            g.setComposite(AlphaComposite.Src);
            g.setColor(white(120));
            g.fill(inner);
        });
        sprite(folder, "sprig", g -> {
            g.setStroke(round(3.5f));
            g.setColor(white(170));
            g.draw(new QuadCurve2D.Double(2, 52, 28, 50, 60, 18));
            g.draw(new QuadCurve2D.Double(24, 47, 28, 34, 24, 24));
            blossom(g, 45, 29, 14, 0.2, 0xFFFFFF, 0xFFFFFF, 255);
            blossom(g, 23, 21, 11, 1.1, 0xFFFFFF, 0xFFFFFF, 220);
            blossom(g, 56, 14, 8, 0.7, 0xFFFFFF, 0xFFFFFF, 200);
            loosePetal(g, 40, 54, 9, 2.2, 0xFFFFFF, 190);
        });
        sprite(folder, "diamond", g -> g.fill(diamond(32, 32, 24, 30)));
        sprite(folder, "seal", g -> {
            g.fill(new RoundRectangle2D.Double(4, 4, 56, 56, 10, 10));
            g.setComposite(AlphaComposite.Clear);
            g.setStroke(new BasicStroke(5f));
            g.draw(new Rectangle2D.Double(13, 13, 38, 38));
            g.setStroke(new BasicStroke(4f));
            g.draw(diamond(32, 32, 9, 9));
        });
        sprite(folder, "flourish", g -> {
            g.setStroke(round(4f));
            g.draw(new Line2D.Double(4, 4, 56, 4));
            g.draw(new Line2D.Double(4, 4, 4, 56));
            g.setStroke(round(2.5f));
            g.draw(new Line2D.Double(14, 14, 40, 14));
            g.draw(new Line2D.Double(14, 14, 14, 40));
            g.draw(new Arc2D.Double(14, 14, 20, 20, 180, -270, Arc2D.OPEN));
            g.fill(diamond(46, 14, 4, 4));
            g.fill(diamond(14, 46, 4, 4));
        });
        sprite(folder, "wave", g -> {
            // One whole period from edge to edge, so that copies side by side join
            Path2D wave = new Path2D.Double();
            for (int x = -8; x <= 72; x++) {
                double y = 32 + Math.sin(x / 64.0 * Math.PI * 2) * 14;
                if (x == -8) wave.moveTo(x, y);
                else wave.lineTo(x, y);
            }
            g.setStroke(new BasicStroke(7f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
            g.draw(wave);
        });
        sprite(folder, "bubble", g -> {
            g.setColor(white(55));
            g.fill(circle(32, 32, 27));
            g.setColor(Color.WHITE);
            g.setStroke(round(5f));
            g.draw(circle(32, 32, 27));
            g.draw(new Arc2D.Double(14, 14, 36, 36, 105, 60, Arc2D.OPEN));
        });
        sprite(folder, "paw", g -> paw(g, 32, 33, 62, 0xFFFFFF, 255));
        sprite(folder, "leaf", g -> {
            leaf(g, 10, 54, 62, Math.PI / 4, 0xFFFFFF, 255);
            g.setComposite(AlphaComposite.Clear);
            g.setStroke(round(3f));
            g.draw(new Line2D.Double(16, 48, 42, 22));
        });
        sprite(folder, "star", g -> g.fill(sparkle(32, 32, 31)));
        sprite(folder, "planet", g -> {
            g.fill(circle(32, 32, 19));
            g.rotate(-0.4, 32, 32);
            g.setComposite(AlphaComposite.Clear);
            g.setStroke(new BasicStroke(11f));
            g.draw(new Arc2D.Double(2, 22, 60, 20, 180, 180, Arc2D.OPEN));
            g.setComposite(AlphaComposite.SrcOver);
            g.setStroke(round(4.5f));
            g.draw(new Ellipse2D.Double(2, 22, 60, 20));
        });
        sprite(folder, "snowflake", g -> snowflake(g, 32, 32, 29, 0xFFFFFF, 255));
        sprite(folder, "icicle", g -> {
            // Hangs from the top edge, and copies side by side join
            int[][] drops = {{0, 12, 34}, {12, 24, 18}, {24, 40, 54}, {40, 50, 24}, {50, 64, 40}};
            for (int[] drop : drops) {
                Path2D icicle = new Path2D.Double();
                icicle.moveTo(drop[0], 0);
                icicle.lineTo(drop[1], 0);
                icicle.lineTo((drop[0] + drop[1]) / 2.0, drop[2]);
                icicle.closePath();
                g.fill(icicle);
            }
            g.fillRect(0, 0, 64, 6);
        });
        sprite(folder, "glow", g -> {
            g.setPaint(new RadialGradientPaint(new Point2D.Double(32, 32), 32f, new float[]{0f, 0.45f, 1f},
                new Color[]{white(230), white(90), white(0)}));
            g.fillRect(0, 0, 64, 64);
        });
    }

    static void spiral(Graphics2D g, Style s, double cx, double cy, double size, double turn, Random random) {
        Path2D path = new Path2D.Double();
        double growth = Math.log(1.6180339887) / (Math.PI / 2);
        for (int i = 0; i <= 420; i++) {
            double t = i / 420.0 * Math.PI * 5;
            double radius = size * Math.exp(growth * (t - Math.PI * 5));
            double x = cx + Math.cos(t + turn) * radius, y = cy + Math.sin(t + turn) * radius;
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        ink(g, path, s.line(), 52, 1.3f, random);
        double box = size;
        for (int i = 0; i < 5; i++) {
            g.setColor(color(s.line(), 22));
            g.setStroke(new BasicStroke(1f));
            g.draw(new Rectangle2D.Double(cx - box / 2, cy - box / 2, box, box));
            box /= 1.6180339887;
        }
    }

    /** The transparent ring that turns slowly over the background. */
    static BufferedImage ring(Style s) {
        int size = 1024;
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = smooth(image);
        double c = size / 2.0;
        if (!s.id().equals("ink-gold")) {
            ringOf(g, s, c);
            g.dispose();
            return image;
        }
        g.setStroke(new BasicStroke(2f));
        g.setColor(color(s.line(), 90));
        g.draw(circle(c, c, 500));
        g.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[]{26, 14, 4, 14}, 0));
        g.setColor(color(s.line(), 110));
        g.draw(circle(c, c, 474));
        for (int degree = 0; degree < 360; degree += 30) {
            double a = Math.toRadians(degree);
            double x = c + Math.cos(a) * 487, y = c + Math.sin(a) * 487;
            double d = degree % 90 == 0 ? 9 : 5;
            Path2D diamond = new Path2D.Double();
            diamond.moveTo(x, y - d);
            diamond.lineTo(x + d, y);
            diamond.lineTo(x, y + d);
            diamond.lineTo(x - d, y);
            diamond.closePath();
            g.setColor(color(degree % 90 == 0 ? s.light() : s.line(), 170));
            g.fill(diamond);
        }
        g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(color(s.light(), 130));
        g.draw(new Arc2D.Double(c - 500, c - 500, 1000, 1000, 20, 36, Arc2D.OPEN));
        g.draw(new Arc2D.Double(c - 500, c - 500, 1000, 1000, 200, 36, Arc2D.OPEN));
        g.dispose();
        return image;
    }

    /** The rings of the other styles: petals going round, a string of bubbles, or a great gear. */
    static void ringOf(Graphics2D g, Style s, double c) {
        Random random = new Random(s.seed() + 200);
        switch (s.id()) {
            case "sakura" -> {
                for (int i = 0; i < 44; i++) {
                    double a = Math.PI * 2 * i / 44, r = 478 + random.nextGaussian() * 9;
                    double x = c + Math.cos(a) * r, y = c + Math.sin(a) * r;
                    if (i % 11 == 0) blossom(g, x, y, 22, a, s.line(), s.light(), 190);
                    else loosePetal(g, x, y, 12 + random.nextDouble() * 12, a + 1.9, s.line(), 80 + random.nextInt(100));
                }
            }
            case "night-teal" -> {
                g.setStroke(new BasicStroke(1.2f));
                g.setColor(color(s.line(), 60));
                g.draw(circle(c, c, 478));
                for (int i = 0; i < 40; i++) {
                    double a = Math.PI * 2 * i / 40 + random.nextGaussian() * 0.03;
                    bubble(g, s, c + Math.cos(a) * 478, c + Math.sin(a) * 478, i % 8 == 0 ? 20 : 4 + random.nextDouble() * 8, 150);
                }
            }
            case "matcha-neko" -> {
                for (int i = 0; i < 30; i++) {
                    double a = Math.PI * 2 * i / 30, r = i % 2 == 0 ? 466 : 490;
                    AffineTransform before = g.getTransform();
                    g.translate(c + Math.cos(a) * r, c + Math.sin(a) * r);
                    g.rotate(a + Math.PI);
                    paw(g, 0, 0, 34, s.line(), 140);
                    g.setTransform(before);
                }
            }
            case "galaxy" -> {
                g.setStroke(new BasicStroke(1.4f));
                g.setColor(color(s.line(), 100));
                g.draw(circle(c, c, 490));
                g.draw(circle(c, c, 440));
                ringedPlanet(g, s, c + 490 * Math.cos(0.6), c + 490 * Math.sin(0.6), 14);
                for (int i = 0; i < 26; i++) {
                    double a = random.nextDouble() * Math.PI * 2, r = i % 2 == 0 ? 490 : 440;
                    g.setColor(color(s.light(), 120 + random.nextInt(120)));
                    g.fill(sparkle(c + Math.cos(a) * r, c + Math.sin(a) * r, 4 + random.nextDouble() * 9));
                }
            }
            case "snowfall" -> {
                for (int i = 0; i < 36; i++) {
                    double a = Math.PI * 2 * i / 36;
                    snowflake(g, c + Math.cos(a) * 478, c + Math.sin(a) * 478, i % 6 == 0 ? 24 : 7 + random.nextDouble() * 6, s.light(), 150);
                }
            }
            default -> {
                g.setStroke(new BasicStroke(2.5f));
                g.setColor(color(s.line(), 120));
                g.draw(gearShape(c, c, 500, 48));
                g.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[]{4, 12}, 0));
                g.setColor(color(s.light(), 110));
                g.draw(circle(c, c, 400));
            }
        }
    }

    /** Seamless transparent overlay for panels and buttons, one pattern for each style. */
    static BufferedImage panel(Style s) {
        if (s.id().equals("sakura")) return blossomPanel(s);
        int size = 256;
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = smooth(image);
        Random random = new Random(s.seed() + 100);
        switch (s.id()) {
            case "ink-gold" -> {
                // Flecks of gold leaf on paper
                for (int i = 0; i < 1100; i++) {
                    g.setColor(color(i % 3 == 0 ? s.light() : s.line(), 8 + random.nextInt(24)));
                    g.fillRect(random.nextInt(size), random.nextInt(size), 1, 1);
                }
                g.setColor(color(s.line(), 40));
                for (int x = 32; x < size; x += 64) {
                    for (int y = 32; y < size; y += 64) g.fill(diamond(x, y, 3, 3));
                }
            }
            case "night-teal" -> {
                g.setStroke(new BasicStroke(1f));
                g.setColor(color(s.line(), 20));
                for (int row = 16; row < size; row += 32) {
                    Path2D wave = new Path2D.Double();
                    for (int x = -4; x <= size + 4; x += 4) {
                        double y = row + Math.sin(x / 64.0 * Math.PI * 2 + row) * 5;
                        if (x == -4) wave.moveTo(x, y);
                        else wave.lineTo(x, y);
                    }
                    g.draw(wave);
                }
                for (int i = 0; i < 18; i++) bubble(g, s, 8 + random.nextInt(size - 16), 8 + random.nextInt(size - 16), 2 + random.nextInt(4), 34);
            }
            case "matcha-neko" -> {
                for (int i = 0; i < 6; i++) {
                    AffineTransform before = g.getTransform();
                    g.translate(30 + i % 3 * 86 + (i / 3) * 40, 52 + (i / 3) * 128);
                    g.rotate(random.nextDouble() - 0.5);
                    paw(g, 0, 0, 24, s.line(), 24);
                    g.setTransform(before);
                }
            }
            case "galaxy" -> {
                for (int i = 0; i < 260; i++) {
                    g.setColor(color(i % 3 == 0 ? s.light() : s.line(), 14 + random.nextInt(46)));
                    g.fillRect(random.nextInt(size), random.nextInt(size), 1, 1);
                }
                for (int i = 0; i < 8; i++) {
                    g.setColor(color(s.light(), 40));
                    g.fill(sparkle(12 + random.nextInt(size - 24), 12 + random.nextInt(size - 24), 4 + random.nextInt(5)));
                }
            }
            case "snowfall" -> {
                for (int i = 0; i < 14; i++) {
                    snowflake(g, 16 + random.nextInt(size - 32), 16 + random.nextInt(size - 32), 4 + random.nextInt(9), s.light(), 26);
                }
            }
            default -> {
                // Perforated sheet
                for (int x = 8; x < size; x += 16) {
                    for (int y = 8; y < size; y += 16) {
                        g.setColor(color(0, 60));
                        g.fill(circle(x, y, 2.2));
                        g.setColor(color(s.light(), 14));
                        g.fill(circle(x, y + 1, 1.2));
                    }
                }
            }
        }
        g.dispose();
        return image;
    }

    static BufferedImage tinted(BufferedImage source, int rgb) {
        BufferedImage result = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < source.getHeight(); y++) {
            for (int x = 0; x < source.getWidth(); x++) result.setRGB(x, y, (source.getRGB(x, y) & 0xFF000000) | rgb);
        }
        return result;
    }

    /** The name that takes the place of the game's logo on the title screen. */
    static BufferedImage wordmark(Style s, Font font) {
        BufferedImage image = new BufferedImage(1024, 200, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = smooth(image);
        float tracking = switch (s.id()) {
            case "sakura" -> 0.10f;
            case "night-teal" -> 0.14f;
            case "matcha-neko" -> 0.10f;
            default -> 0.22f;
        };
        float points = 176f;
        java.awt.font.GlyphVector glyphs;
        Rectangle2D ink;
        do {
            // The faces differ in size at the same point size: shrink until the name has room around it
            g.setFont(font.deriveFont(java.util.Map.of(java.awt.font.TextAttribute.SIZE, points, java.awt.font.TextAttribute.TRACKING, tracking)));
            glyphs = g.getFont().createGlyphVector(g.getFontRenderContext(), "VITRUX");
            ink = glyphs.getVisualBounds();
            points -= 4;
        } while (ink.getWidth() > 760 || ink.getHeight() > 128);
        float x = (float) (512 - ink.getWidth() / 2 - ink.getX());
        float y = (float) (150 - ink.getMaxY());
        g.setColor(color(0, 170));
        g.drawGlyphVector(glyphs, x + 5, y + 6);
        g.setColor(color(s.light(), 255));
        g.drawGlyphVector(glyphs, x, y);
        g.setColor(color(s.line(), 235));
        underline(g, s, ink.getWidth() / 2);
        g.dispose();
        return image;
    }

    /** What each style draws under and beside its name; {@code half} is half the width of the name. */
    static void underline(Graphics2D g, Style s, double half) {
        switch (s.id()) {
            case "sakura" -> {
                g.fill(new RoundRectangle2D.Double(352, 173, 320, 6, 6, 6));
                blossom(g, 318, 176, 20, 0.3, s.line(), s.light(), 235);
                blossom(g, 706, 176, 20, 0.9, s.line(), s.light(), 235);
                blossom(g, 512 + half + 42, 56, 30, 0.2, s.line(), s.light(), 255);
                blossom(g, 512 - half - 38, 118, 22, 1.2, s.line(), s.light(), 235);
            }
            case "ink-gold" -> {
                g.fillRect(272, 170, 480, 3);
                g.fillRect(332, 180, 360, 1);
                g.fill(diamond(512, 175, 11, 11));
                g.fill(diamond(262, 172, 5, 5));
                g.fill(diamond(762, 172, 5, 5));
            }
            case "night-teal" -> {
                Path2D wave = new Path2D.Double();
                for (int x = 272; x <= 752; x += 4) {
                    double y = 176 + Math.sin((x - 272) / 80.0 * Math.PI * 2) * 6;
                    if (x == 272) wave.moveTo(x, y);
                    else wave.lineTo(x, y);
                }
                g.setStroke(round(5f));
                g.draw(wave);
                bubble(g, s, 512 + half + 36, 62, 15, 230);
                bubble(g, s, 512 + half + 58, 28, 8, 200);
            }
            case "matcha-neko" -> {
                g.fill(new RoundRectangle2D.Double(352, 173, 320, 6, 6, 6));
                paw(g, 320, 176, 34, s.line(), 235);
                paw(g, 704, 176, 34, s.line(), 235);
                leaf(g, 512 + half + 18, 66, 46, 0.7, s.line(), 255);
                leaf(g, 512 + half + 18, 66, 32, -0.5, s.line(), 220);
            }
            case "galaxy" -> {
                g.setPaint(new LinearGradientPaint(272, 0, 752, 0, new float[]{0f, 0.5f, 1f},
                    new Color[]{color(s.line(), 0), color(s.line(), 255), color(s.line(), 0)}));
                g.fillRect(272, 174, 480, 4);
                g.setColor(color(s.light(), 255));
                g.fill(sparkle(512, 176, 18));
                g.fill(sparkle(512 + half + 40, 46, 24));
                g.fill(sparkle(512 + half + 66, 90, 11));
                g.fill(sparkle(512 - half - 40, 122, 15));
            }
            case "snowfall" -> {
                g.fillRect(272, 174, 480, 4);
                for (int x = 288; x < 736; x += 32) {
                    Path2D drop = new Path2D.Double();
                    drop.moveTo(x, 177);
                    drop.lineTo(x + 12, 177);
                    drop.lineTo(x + 6, 184 + x % 3 * 5);
                    drop.closePath();
                    g.fill(drop);
                }
                snowflake(g, 512 + half + 44, 60, 28, s.light(), 255);
                snowflake(g, 512 - half - 40, 116, 18, s.light(), 230);
            }
            default -> {
                for (int x = 272; x < 752; x += 32) g.fillRect(x, 172, 24, 7);
                g.fillRect((int) (512 - half - 44), 22, 14, 128);
            }
        }
    }

    /** A square picture of the mark, to upload as the art of the Discord application. */
    static BufferedImage icon(Style s, BufferedImage logo) {
        int size = 1024;
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = smooth(image);
        g.setPaint(new GradientPaint(0, 0, color(s.top(), 255), 0, size, color(s.bottom(), 255)));
        g.fillRect(0, 0, size, size);
        g.setPaint(new RadialGradientPaint(new Point2D.Double(size / 2.0, size / 2.0), size * 0.62f, new float[]{0f, 1f},
            new Color[]{color(s.deep(), 190), color(s.deep(), 0)}));
        g.fillRect(0, 0, size, size);
        g.setStroke(new BasicStroke(10f));
        g.setColor(color(s.line(), 255));
        g.draw(circle(size / 2.0, size / 2.0, 452));
        int mark = 940;
        g.drawImage(tinted(logo, s.light()), (size - mark) / 2, (size - mark) / 2, mark, mark, null);
        g.dispose();
        return image;
    }
}
