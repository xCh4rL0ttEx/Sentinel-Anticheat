package info.xcharlottex.sentinelanticheat;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Draws a ban's detection log as a PNG, so it shows up as evidence on Sentinel-Database. */
final class EvidenceImage {

    private static final Color BACKGROUND = new Color(0x0B, 0x12, 0x20);
    private static final Color PANEL = new Color(0x00, 0x23, 0x4B);
    private static final Color ROW = new Color(0x10, 0x1A, 0x2E);
    private static final Color BLUE = new Color(0x57, 0x7B, 0xFF);
    private static final Color TEXT = new Color(0xE6, 0xEA, 0xF2);
    private static final Color MUTED = new Color(0x8A, 0x94, 0xA8);
    private static final Color RED = new Color(0xE0, 0x48, 0x48);
    private static final Color ORANGE = new Color(0xF0, 0xA0, 0x30);

    private static final int WIDTH = 1280;
    private static final int PAD = 32;
    private static final int ROW_HEIGHT = 26;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm 'UTC'").withZone(ZoneOffset.UTC);

    /** What goes at the top of the picture. */
    record Header(String player, String server, String check, int flags, String banLength) {
    }

    private EvidenceImage() {
    }

    /** The PNG bytes, or null if this server can't draw pictures. */
    static byte[] draw(Header header, Evidence.Snapshot proof) {
        try {
            System.setProperty("java.awt.headless", "true");
            List<Evidence.Entry> rows = proof.entries();
            int top = 270;
            int height = top + Math.max(1, rows.size()) * ROW_HEIGHT + 70;
            BufferedImage image = new BufferedImage(WIDTH, height, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            g.setColor(BACKGROUND);
            g.fillRect(0, 0, WIDTH, height);
            g.setColor(PANEL);
            g.fillRoundRect(PAD - 12, PAD - 12, WIDTH - (PAD - 12) * 2, 190, 18, 18);
            g.setColor(BLUE);
            g.fillRect(PAD - 12, PAD - 12, 6, 190);

            Font title = new Font(Font.SANS_SERIF, Font.BOLD, 30);
            Font body = new Font(Font.SANS_SERIF, Font.PLAIN, 18);
            Font bold = new Font(Font.SANS_SERIF, Font.BOLD, 18);
            Font mono = new Font(Font.MONOSPACED, Font.PLAIN, 16);
            Font monoBold = new Font(Font.MONOSPACED, Font.BOLD, 16);

            g.setFont(title);
            g.setColor(TEXT);
            g.drawString("Sentinel-AC detection log", PAD + 8, PAD + 30);
            g.setFont(bold);
            g.setColor(BLUE);
            g.drawString(header.player(), PAD + 8, PAD + 68);
            int nameWidth = g.getFontMetrics().stringWidth(header.player());
            g.setFont(body);
            g.setColor(MUTED);
            g.drawString("  on " + header.server() + ", " + DATE.format(Instant.now()), PAD + 8 + nameWidth, PAD + 68);

            g.setColor(TEXT);
            g.drawString("Banned for " + header.banLength() + " after the " + header.check() + " check ("
                    + header.flags() + " flag" + (header.flags() == 1 ? "" : "s") + " in the punishment window)", PAD + 8, PAD + 100);
            String client = proof.bedrock() == null ? proof.clientBrand() : proof.clientBrand() + " (" + proof.bedrock().describe() + ")";
            g.drawString("Client brand: " + client + "     Ping at ban: " + proof.ping() + "ms     Server TPS: "
                    + proof.tps(), PAD + 8, PAD + 128);
            g.setColor(MUTED);
            g.drawString("All-time flags on this server: " + totals(proof.totals()), PAD + 8, PAD + 156);

            int y = top - 30;
            g.setFont(monoBold);
            g.setColor(MUTED);
            String head = String.format("%-9s %-7s %-16s %-54s %-8s %-6s %s", "TIME", "TYPE", "CHECK", "DETAILS", "PING", "TPS", "WORLD");
            g.drawString(head, PAD + 8, y);

            g.setFont(mono);
            y = top;
            boolean shade = false;
            for (Evidence.Entry e : rows) {
                if (shade) {
                    g.setColor(ROW);
                    g.fillRect(PAD - 4, y - 18, WIDTH - (PAD - 4) * 2, ROW_HEIGHT);
                }
                shade = !shade;
                g.setColor(e.flag() ? RED : MUTED);
                g.drawString(String.format("%-9s %-7s", TIME.format(Instant.ofEpochMilli(e.time())), e.flag() ? "FLAG" : "detect"), PAD + 8, y);
                g.setColor(e.flag() ? TEXT : MUTED);
                boolean lag = e.ping() > 300 || e.tps() < 15;
                String rest = String.format("%-16s %-54s", cut(e.check().label, 16), cut(e.details(), 54));
                g.drawString(rest, PAD + 8 + charWidth(g) * 18, y);
                g.setColor(lag ? ORANGE : MUTED);
                g.drawString(String.format("%-8s %-6s %s", e.ping() + "ms", e.tps(), cut(e.world(), 14)), PAD + 8 + charWidth(g) * 90, y);
                y += ROW_HEIGHT;
            }
            if (rows.isEmpty()) {
                g.setColor(MUTED);
                g.drawString("No detections were saved before this ban.", PAD + 8, y);
                y += ROW_HEIGHT;
            }

            g.setFont(body);
            g.setColor(MUTED);
            g.drawString("A detection is one suspicious action. Several close together make a FLAG. Orange ping or TPS means lag could be involved.",
                    PAD + 8, height - 28);
            g.dispose();

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (Throwable e) {
            // some hosts have no fonts installed, the text log is sent instead
            return null;
        }
    }

    private static int charWidth(Graphics2D g) {
        return g.getFontMetrics().charWidth('M');
    }

    private static String cut(String text, int max) {
        if (text == null) return "";
        return text.length() <= max ? text : text.substring(0, max - 1) + "~";
    }

    private static String totals(Map<Check, Integer> totals) {
        if (totals.isEmpty()) return "none saved";
        return totals.entrySet().stream()
                .map(e -> e.getKey().label + " " + e.getValue())
                .collect(Collectors.joining(", "));
    }
}
