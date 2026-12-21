package info.xcharlottex.sentinelanticheat;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Locale;

/** Draws a replay as a map seen from above plus height and speed graphs, for Sentinel-Database reports. */
final class ReplayImage {

    private static final Color BACKGROUND = new Color(0x0B, 0x12, 0x20);
    private static final Color PANEL = new Color(0x10, 0x1A, 0x2E);
    private static final Color GRID = new Color(0x22, 0x2E, 0x45);
    private static final Color BLUE = new Color(0x1E, 0x6F, 0xD9);
    private static final Color TEXT = new Color(0xE6, 0xEA, 0xF2);
    private static final Color MUTED = new Color(0x8A, 0x94, 0xA8);
    private static final Color OTHER = new Color(0x6B, 0x75, 0x88);
    private static final Color RED = new Color(0xE0, 0x48, 0x48);
    private static final Color ORANGE = new Color(0xF0, 0xA0, 0x30);
    private static final Color GREEN = new Color(0x3B, 0xA5, 0x5C);

    private static final int WIDTH = 1280;
    private static final int HEIGHT = 760;
    // fastest a normal player sprints, in blocks a second
    private static final double SPRINT = 5.6;

    private ReplayImage() {
    }

    /** The PNG bytes, or null if this server can't draw pictures. */
    static byte[] draw(Replays.Replay replay) {
        try {
            System.setProperty("java.awt.headless", "true");
            BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(BACKGROUND);
            g.fillRect(0, 0, WIDTH, HEIGHT);

            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 28));
            g.setColor(TEXT);
            g.drawString("Sentinel-AC movement replay", 32, 50);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 17));
            g.setColor(MUTED);
            double seconds = (replay.end() - replay.start()) / 1000.0;
            g.drawString(String.format(Locale.ROOT, "%s, last %.0f seconds before the %s flag (%s)",
                    replay.name(), seconds, replay.check(), replay.details()), 32, 78);

            drawMap(g, replay, 32, 100, 600, 610);
            drawGraph(g, replay, 664, 100, 584, 290, true);
            drawGraph(g, replay, 664, 420, 584, 290, false);

            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 15));
            g.setColor(MUTED);
            g.drawString("Blue: reported player.  Grey: others nearby.  Green dot: start, white dot: end.  Red X: hits.  "
                    + "Red: flags, orange: detections.  North is up.", 32, HEIGHT - 18);
            g.dispose();

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (Throwable e) {
            return null;
        }
    }

    private static void drawMap(Graphics2D g, Replays.Replay replay, int x, int y, int w, int h) {
        panel(g, x, y, w, h, "Path from above");
        int pad = 30;
        int top = y + 34;
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (Replays.Actor actor : replay.actors()) {
            for (Replays.Frame f : actor.frames()) {
                minX = Math.min(minX, f.x());
                maxX = Math.max(maxX, f.x());
                minZ = Math.min(minZ, f.z());
                maxZ = Math.max(maxZ, f.z());
            }
        }
        // keep blocks square, with at least 16 blocks shown
        double span = Math.max(16, Math.max(maxX - minX, maxZ - minZ)) * 1.1;
        double midX = (minX + maxX) / 2;
        double midZ = (minZ + maxZ) / 2;
        int size = Math.min(w - pad * 2, h - (top - y) - pad);
        int left = x + (w - size) / 2;
        int upper = top + (h - (top - y) - size) / 2;
        double scale = size / span;

        // a line every few blocks
        g.setColor(GRID);
        g.setStroke(new BasicStroke(1));
        int every = span > 120 ? 16 : span > 40 ? 8 : 4;
        for (double gx = Math.floor((midX - span / 2) / every) * every; gx <= midX + span / 2; gx += every) {
            int px = (int) (left + (gx - (midX - span / 2)) * scale);
            if (px >= left && px <= left + size) g.drawLine(px, upper, px, upper + size);
        }
        for (double gz = Math.floor((midZ - span / 2) / every) * every; gz <= midZ + span / 2; gz += every) {
            int pz = (int) (upper + (gz - (midZ - span / 2)) * scale);
            if (pz >= upper && pz <= upper + size) g.drawLine(left, pz, left + size, pz);
        }
        g.setColor(MUTED);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        g.drawString("Grid: " + every + " blocks", left, upper + size + 18);

        for (Replays.Actor actor : replay.actors()) {
            if (actor.suspect() || actor.type() != null) continue;
            drawPath(g, actor.frames(), OTHER, 2, left, upper, midX, midZ, span, scale);
        }
        Replays.Actor suspect = replay.suspect();
        drawPath(g, suspect.frames(), BLUE, 3, left, upper, midX, midZ, span, scale);
        List<Replays.Frame> frames = suspect.frames();
        if (!frames.isEmpty()) {
            dot(g, GREEN, px(frames.get(0).x(), left, midX, span, scale), pz(frames.get(0).z(), upper, midZ, span, scale), 6);
            Replays.Frame last = frames.get(frames.size() - 1);
            dot(g, TEXT, px(last.x(), left, midX, span, scale), pz(last.z(), upper, midZ, span, scale), 6);
        }
        for (Replays.Mark mark : replay.marks()) {
            int mx = px(mark.x(), left, midX, span, scale);
            int mz = pz(mark.z(), upper, midZ, span, scale);
            switch (mark.kind()) {
                case "hit" -> {
                    if (!mark.actor().equals(replay.player())) continue;
                    g.setColor(RED);
                    g.setStroke(new BasicStroke(2));
                    g.drawLine(mx - 5, mz - 5, mx + 5, mz + 5);
                    g.drawLine(mx - 5, mz + 5, mx + 5, mz - 5);
                }
                case "flag" -> dot(g, RED, mx, mz, 5);
                case "detect" -> dot(g, ORANGE, mx, mz, 3);
                default -> {
                }
            }
        }
    }

    private static void drawPath(Graphics2D g, List<Replays.Frame> frames, Color colour, float width,
                                 int left, int upper, double midX, double midZ, double span, double scale) {
        if (frames.size() < 2) return;
        Path2D path = new Path2D.Double();
        path.moveTo(px(frames.get(0).x(), left, midX, span, scale), pz(frames.get(0).z(), upper, midZ, span, scale));
        for (Replays.Frame f : frames) path.lineTo(px(f.x(), left, midX, span, scale), pz(f.z(), upper, midZ, span, scale));
        g.setColor(colour);
        g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(path);
    }

    /** Height or speed over time for the reported player. */
    private static void drawGraph(Graphics2D g, Replays.Replay replay, int x, int y, int w, int h, boolean height) {
        panel(g, x, y, w, h, height ? "Height (blocks above lowest point)" : "Speed across the ground (blocks a second)");
        List<Replays.Frame> frames = replay.suspect().frames();
        if (frames.size() < 2) return;
        int left = x + 50;
        int right = x + w - 20;
        int top = y + 44;
        int bottom = y + h - 34;
        long start = replay.start();
        long length = Math.max(1, replay.end() - start);

        double[] values = new double[frames.size()];
        double low = Double.MAX_VALUE;
        for (int i = 0; i < frames.size(); i++) low = Math.min(low, frames.get(i).y());
        for (int i = 0; i < frames.size(); i++) {
            Replays.Frame f = frames.get(i);
            if (height) {
                values[i] = f.y() - low;
            } else if (i == 0) {
                values[i] = 0;
            } else {
                Replays.Frame p = frames.get(i - 1);
                double dt = Math.max(1, f.t() - p.t()) / 1000.0;
                values[i] = Math.min(60, Math.hypot(f.x() - p.x(), f.z() - p.z()) / dt);
            }
        }
        if (!height) smooth(values);
        double max = height ? 4 : SPRINT * 1.5;
        for (double v : values) max = Math.max(max, v);
        max *= 1.1;

        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        g.setStroke(new BasicStroke(1));
        for (int i = 0; i <= 4; i++) {
            int gy = bottom - (bottom - top) * i / 4;
            g.setColor(GRID);
            g.drawLine(left, gy, right, gy);
            g.setColor(MUTED);
            g.drawString(String.format(Locale.ROOT, "%.0f", max * i / 4), x + 12, gy + 4);
        }
        for (int s = 0; s <= length / 1000; s += 5) {
            int gx = left + (int) ((right - left) * (s * 1000.0 / length));
            g.setColor(MUTED);
            g.drawString(s + "s", gx - 6, bottom + 18);
        }
        if (!height) {
            int sy = bottom - (int) ((bottom - top) * (SPRINT / max));
            g.setColor(GREEN);
            g.setStroke(new BasicStroke(1, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1, new float[] {6, 6}, 0));
            g.drawLine(left, sy, right, sy);
            g.drawString("normal sprint", right - 90, sy - 6);
        }
        for (Replays.Mark mark : replay.marks()) {
            if (!mark.kind().equals("flag")) continue;
            int fx = left + (int) ((right - left) * ((mark.t() - start) / (double) length));
            g.setColor(RED);
            g.setStroke(new BasicStroke(2));
            g.drawLine(fx, top, fx, bottom);
        }

        Path2D path = new Path2D.Double();
        for (int i = 0; i < frames.size(); i++) {
            double px = left + (right - left) * ((frames.get(i).t() - start) / (double) length);
            double py = bottom - (bottom - top) * (values[i] / max);
            if (i == 0) path.moveTo(px, py); else path.lineTo(px, py);
        }
        g.setColor(BLUE);
        g.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(path);
    }

    private static void smooth(double[] values) {
        double[] copy = values.clone();
        for (int i = 0; i < values.length; i++) {
            double sum = 0;
            int n = 0;
            for (int j = Math.max(0, i - 2); j <= Math.min(values.length - 1, i + 2); j++) {
                sum += copy[j];
                n++;
            }
            values[i] = sum / n;
        }
    }

    private static void panel(Graphics2D g, int x, int y, int w, int h, String title) {
        g.setColor(PANEL);
        g.fillRoundRect(x, y, w, h, 16, 16);
        g.setColor(TEXT);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        g.drawString(title, x + 16, y + 26);
    }

    private static void dot(Graphics2D g, Color colour, int x, int y, int r) {
        g.setColor(colour);
        g.fillOval(x - r, y - r, r * 2, r * 2);
    }

    private static int px(double worldX, int left, double midX, double span, double scale) {
        return (int) (left + (worldX - (midX - span / 2)) * scale);
    }

    private static int pz(double worldZ, int upper, double midZ, double span, double scale) {
        return (int) (upper + (worldZ - (midZ - span / 2)) * scale);
    }
}
