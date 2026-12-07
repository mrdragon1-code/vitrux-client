import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Random;

/**
 * Draws Vexora's own artwork for each style: menu background, rotating ring, panel overlay, wordmark, and an icon for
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
    };

    static final int W = 1920, H = 1080;

    public static void main(String[] args) throws Exception {
        File assets = new File("src/main/resources/assets/vexora-client");
        BufferedImage logo = ImageIO.read(new File(assets, "textures/vexora_large.png"));
        Font rajdhani = Font.createFont(Font.TRUETYPE_FONT, new File(assets, "fonts/Rajdhani Medium.ttf"));
        File icons = new File("tools/discord");
        icons.mkdirs();

        // The Discord mark, sized for the icon button of the title screen
        File sprites = new File(assets, "textures/gui/sprites");
        sprites.mkdirs();
        save(scaled(ImageIO.read(new File(assets, "textures/icons/gui/discord.png")), 30), sprites, "discord.png");

        // The petal of the Sakura style, white so that it takes any colour
        save(petalIcon(), new File(assets, "textures/icons/gui"), "petal.png");

        for (Style style : STYLES) {
            File folder = new File(assets, "textures/themes/" + style.id());
            folder.mkdirs();
            save(background(style, rajdhani), folder, "background.png");
            save(ring(style), folder, "ring.png");
            save(style.id().equals("sakura") ? blossomPanel(style) : panel(style), folder, "panel.png");
            save(wordmark(style, rajdhani), folder, "wordmark.png");
            for (String smooth : new String[]{"background.png", "ring.png", "wordmark.png"}) {
                Files.writeString(new File(folder, smooth + ".mcmeta").toPath(), "{\"texture\": {\"blur\": true, \"clamp\": true}}");
            }
            save(icon(style, logo), icons, "vexora-" + style.id() + ".png");
        }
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

        double cx = W / 2.0, cy = H * 0.50, r = H * 0.455;
        g.setPaint(new RadialGradientPaint(new Point2D.Double(cx, cy), (float) (H * 0.85), new float[]{0f, 1f},
            new Color[]{color(s.deep(), 90), color(s.deep(), 0)}));
        g.fillRect(0, 0, W, H);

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

        if (s.id().equals("sakura")) blossoms(g, s, random);

        // Vignette
        g.setPaint(new RadialGradientPaint(new Point2D.Double(cx, cy), (float) (W * 0.62), new float[]{0f, 0.55f, 1f},
            new Color[]{color(0, 0), color(0, 20), color(0, 205)}));
        g.fillRect(0, 0, W, H);
        g.dispose();

        grain(image, s.seed(), 1.0);
        return image;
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

    static BufferedImage petalIcon() {
        BufferedImage image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = smooth(image);
        g.translate(32, 61);
        g.setColor(Color.WHITE);
        g.fill(petal(58));
        g.dispose();
        return image;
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

    /** Seamless transparent overlay for panels and buttons: a diagonal hatch, small crosses and circles, and speckles. */
    static BufferedImage panel(Style s) {
        int size = 256;
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = smooth(image);
        Random random = new Random(s.seed() + 100);
        for (int i = 0; i < 1400; i++) {
            g.setColor(color(i % 3 == 0 ? s.light() : s.line(), 8 + random.nextInt(22)));
            g.fillRect(random.nextInt(size), random.nextInt(size), 1, 1);
        }
        g.setStroke(new BasicStroke(1f));
        g.setColor(color(s.line(), 17));
        for (int offset = -size; offset <= size; offset += 16) g.drawLine(offset, size, offset + size, 0);
        g.setColor(color(s.line(), 62));
        for (int x = 0; x <= size; x += 64) {
            for (int y = 0; y <= size; y += 64) {
                g.drawLine(x - 4, y, x + 4, y);
                g.drawLine(x, y - 4, x, y + 4);
            }
        }
        g.setColor(color(s.line(), 24));
        for (int x = 32; x < size; x += 64) {
            for (int y = 32; y < size; y += 64) g.draw(circle(x, y, 13));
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
        g.setFont(font.deriveFont(java.util.Map.of(java.awt.font.TextAttribute.SIZE, 176f, java.awt.font.TextAttribute.TRACKING, 0.22f)));
        var glyphs = g.getFont().createGlyphVector(g.getFontRenderContext(), "VEXORA");
        Rectangle2D ink = glyphs.getVisualBounds();
        float x = (float) (512 - ink.getWidth() / 2 - ink.getX());
        float y = (float) (150 - ink.getMaxY());
        g.setColor(color(0, 170));
        g.drawGlyphVector(glyphs, x + 5, y + 6);
        g.setColor(color(s.light(), 255));
        g.drawGlyphVector(glyphs, x, y);
        g.setColor(color(s.line(), 235));
        g.fillRect(272, 174, 480, 5);
        g.dispose();
        return image;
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
