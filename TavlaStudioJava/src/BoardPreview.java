import javax.swing.*;
import java.awt.*;
import java.awt.geom.QuadCurve2D;

/**
 * A painted sample board for Settings and Learn to Play. It never touches
 * the live game: it draws its own GameState (the opening position) with the
 * read-only BoardGeometry and the same drawing style as BoardPanel.
 *
 * DETAILED: a full board with a selected checker on point 8 and its legal
 *           destinations (5 and 7) for a 3-1 roll.
 * LEARN:    the opening position with arrows for 8 -> 5 and 6 -> 5.
 * MINI:     a small two-row miniature for the theme cards (see paintMini).
 */
public class BoardPreview extends JComponent {
    public static final int DETAILED = 0;
    public static final int LEARN = 1;

    private final int mode;
    private Theme theme;
    private Color accent;
    private final GameState sample = new GameState();

    public BoardPreview(int mode, Theme theme, Color accent) {
        this.mode = mode;
        this.theme = theme;
        this.accent = accent;
        sample.dice[0] = 3;
        sample.dice[1] = 1;
        sample.diceCount = 2;
        setOpaque(false);
    }

    public void setTheme(Theme theme, Color accent) {
        this.theme = theme;
        this.accent = accent;
        repaint();
    }

    public Color getAccent() { return accent; }
    public Theme getTheme() { return theme; }

    public Dimension getPreferredSize() {
        return isPreferredSizeSet() ? super.getPreferredSize() : new Dimension(560, 300);
    }

    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        Ui.smooth(g);
        // keep a real board shape (at most 1.6 : 1) so stacks look as in the game
        int h = getHeight();
        int w = Math.min(getWidth(), Math.round(h * 1.6f));
        g.translate((getWidth() - w) / 2, 0);
        BoardGeometry b = new BoardGeometry(w, h);
        drawBoard(g, b);
        if (mode == DETAILED) {
            drawSelection(g, b);
        } else {
            drawArrow(g, b, 8, 5, "3");
            drawArrow(g, b, 6, 5, "1");
        }
        drawDice(g, b);
        g.dispose();
    }

    private void drawBoard(Graphics2D g, BoardGeometry b) {
        g.setColor(theme.frame);
        g.fillRoundRect(0, 0, b.width, b.height, 10, 10);
        g.setColor(theme.field);
        g.fillRect(b.fieldLeft, b.frame, b.fieldRight - b.fieldLeft, b.height - 2 * b.frame);
        g.setColor(theme.frame.darker());
        g.fillRect(b.barLeft, b.frame, b.barRight - b.barLeft, b.height - 2 * b.frame);
        g.setColor(accent);
        g.setStroke(new BasicStroke(2));
        g.drawRect(b.fieldLeft, b.frame, b.fieldRight - b.fieldLeft, b.height - 2 * b.frame);
        g.setFont(new Font("SansSerif", Font.BOLD, Math.max(9, Math.min(13, b.pointWidth / 4))));
        FontMetrics fm = g.getFontMetrics();
        Color label = Theme.readableOn(theme.field);
        for (int point = 1; point <= 24; point++) {
            int cx = b.pointCenterX(point);
            int half = b.pointWidth / 2;
            boolean top = b.isTopPoint(point);
            int base = top ? b.top : b.bottom;
            int tip = top ? b.top + b.depth : b.bottom - b.depth;
            int[] xs = {cx - half, cx + half, cx};
            int[] ys = {base, base, tip};
            g.setColor(point % 2 == 0 ? theme.pointLight : theme.pointDark);
            g.fillPolygon(xs, ys, 3);
            g.setColor(theme.pointDark);
            g.setStroke(new BasicStroke(1));
            g.drawPolygon(xs, ys, 3);
            String text = String.valueOf(point);
            g.setColor(label);
            g.drawString(text, cx - fm.stringWidth(text) / 2, top ? b.top - 3 : b.bottom + fm.getAscent());
        }
        for (int side = 0; side < 2; side++) {
            g.setColor(theme.frame.darker());
            g.fillRoundRect(b.trayX(), b.trayY(side), b.trayInnerWidth(), b.trayHeight(), 8, 8);
            g.setColor(accent);
            g.drawRoundRect(b.trayX(), b.trayY(side), b.trayInnerWidth(), b.trayHeight(), 8, 8);
        }
        for (int index = 0; index < 24; index++) {
            int count = sample.board[index];
            if (count == 0) {
                continue;
            }
            int drawn = Math.min(Math.abs(count), 6);
            for (int i = 0; i < drawn; i++) {
                drawChecker(g, b, b.pointCenterX(index + 1), b.checkerY(index + 1, i, drawn), count > 0);
            }
        }
    }

    private void drawChecker(Graphics2D g, BoardGeometry b, int x, int y, boolean white) {
        int r = b.radius;
        g.setColor(white ? theme.whiteChecker : theme.blackChecker);
        g.fillOval(x - r, y - r, 2 * r, 2 * r);
        g.setStroke(new BasicStroke(2));
        g.setColor(white ? theme.blackChecker : theme.accent);
        g.drawOval(x - r, y - r, 2 * r, 2 * r);
        g.setStroke(new BasicStroke(1));
        g.setColor(white ? new Color(0, 0, 0, 40) : new Color(255, 255, 255, 70));
        g.drawOval(x - r * 6 / 10, y - r * 6 / 10, r * 12 / 10, r * 12 / 10);
    }

    /** Selected checker on point 8 and its destinations for 3-1 (points 5 and 7). */
    private void drawSelection(Graphics2D g, BoardGeometry b) {
        int n = Math.abs(sample.board[7]);
        int sx = b.pointCenterX(8);
        int sy = b.checkerY(8, n - 1, n);
        g.setColor(accent);
        g.setStroke(new BasicStroke(4));
        g.drawOval(sx - b.radius - 4, sy - b.radius - 4, 2 * b.radius + 8, 2 * b.radius + 8);
        int[] destinations = {5, 7};
        Color glow = Ui.alpha(accent, 120);
        for (int i = 0; i < destinations.length; i++) {
            int point = destinations[i];
            int cx = b.pointCenterX(point);
            int half = b.pointWidth / 2;
            g.setColor(glow);
            g.fillPolygon(new int[]{cx - half, cx + half, cx}, new int[]{b.bottom, b.bottom, b.bottom - b.depth}, 3);
            int cy = b.checkerY(point, 0, 1);
            g.setColor(accent);
            g.fillOval(cx - b.radius / 2, cy - b.radius / 2, b.radius, b.radius);
        }
    }

    private void drawArrow(Graphics2D g, BoardGeometry b, int from, int to, String die) {
        int n = Math.abs(sample.board[from - 1]);
        int x1 = b.pointCenterX(from);
        int y1 = b.checkerY(from, Math.min(n, 6) - 1, Math.min(n, 6)) - b.radius;
        int x2 = b.pointCenterX(to);
        int y2 = b.checkerY(to, 0, 1) - b.radius / 2;
        int lift = Math.max(40, Math.abs(x2 - x1) / 2 + 30);
        int cx = (x1 + x2) / 2;
        int cy = Math.min(y1, y2) - lift;
        g.setColor(accent);
        g.setStroke(new BasicStroke(3, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new QuadCurve2D.Float(x1, y1, cx, cy, x2, y2));
        // arrow head pointing along the curve's last segment
        double angle = Math.atan2(y2 - cy, x2 - cx);
        int len = 12;
        int[] hx = {x2, (int) (x2 - len * Math.cos(angle - 0.45)), (int) (x2 - len * Math.cos(angle + 0.45))};
        int[] hy = {y2, (int) (y2 - len * Math.sin(angle - 0.45)), (int) (y2 - len * Math.sin(angle + 0.45))};
        g.fillPolygon(hx, hy, 3);
        int tx = (x1 + 2 * cx + x2) / 4;
        int ty = (y1 + 2 * cy + y2) / 4;
        g.setFont(new Font("SansSerif", Font.BOLD, 14));
        FontMetrics fm = g.getFontMetrics();
        int bw = fm.stringWidth(die) + 12;
        g.setColor(theme.frame);
        g.fillRoundRect(tx - bw / 2, ty - 11, bw, 22, 8, 8);
        g.setColor(Theme.readableOn(theme.frame));
        g.drawString(die, tx - fm.stringWidth(die) / 2, ty + fm.getAscent() / 2 - 2);
    }

    private void drawDice(Graphics2D g, BoardGeometry b) {
        int size = b.diceSize();
        for (int i = 0; i < 2; i++) {
            int x = b.diceX(i, 2);
            int y = b.diceY();
            g.setColor(theme.whiteChecker);
            g.fillRoundRect(x, y, size, size, size / 4, size / 4);
            g.setColor(accent);
            g.setStroke(new BasicStroke(2));
            g.drawRoundRect(x, y, size, size, size / 4, size / 4);
            g.setColor(theme.blackChecker);
            int d = Math.max(3, size / 6);
            int value = sample.dice[i];
            int[][] spots = value == 3 ? new int[][]{{1, 1}, {2, 2}, {3, 3}} : new int[][]{{2, 2}};
            for (int k = 0; k < spots.length; k++) {
                int px = x + spots[k][0] * size / 4;
                int py = y + spots[k][1] * size / 4;
                g.fillOval(px - d / 2, py - d / 2, d, d);
            }
        }
    }

    /**
     * Miniature for a theme card: two rows of points, the bar, several
     * checkers and one selected checker ringed in the accent colour.
     */
    public static void paintMini(Graphics2D g, Theme t, Color accent, int x, int y, int w, int h) {
        g.setColor(t.frame);
        g.fillRoundRect(x, y, w, h, 8, 8);
        int f = Math.max(4, Math.min(w, h) / 14);
        int fx = x + f;
        int fy = y + f;
        int fw = w - 2 * f;
        int fh = h - 2 * f;
        g.setColor(t.field);
        g.fillRect(fx, fy, fw, fh);
        int bar = Math.max(6, fw / 14);
        int pw = (fw - bar) / 12;
        int barX = fx + 6 * pw;
        g.setColor(t.frame.darker());
        g.fillRect(barX, fy, bar, fh);
        int depth = fh * 40 / 100;
        for (int i = 0; i < 12; i++) {
            int px = fx + i * pw + (i >= 6 ? bar : 0);
            g.setColor(i % 2 == 0 ? t.pointDark : t.pointLight);
            g.fillPolygon(new int[]{px, px + pw, px + pw / 2}, new int[]{fy, fy, fy + depth}, 3);
            g.setColor(i % 2 == 0 ? t.pointLight : t.pointDark);
            g.fillPolygon(new int[]{px, px + pw, px + pw / 2}, new int[]{fy + fh, fy + fh, fy + fh - depth}, 3);
        }
        int r = Math.max(3, Math.min(pw * 45 / 100, fh / 10));
        // a few checkers in the opening layout (columns counted from the left)
        int[][] stacks = {{0, 1, 3}, {4, 0, 2}, {6, 0, 3}, {11, 1, 2}, {0, 0, 3}, {4, 1, 2}, {6, 1, 3}, {11, 0, 2}};
        for (int s = 0; s < stacks.length; s++) {
            int col = stacks[s][0];
            boolean white = stacks[s][1] == 1;
            boolean top = s < 4;
            int cx = fx + col * pw + (col >= 6 ? bar : 0) + pw / 2;
            for (int i = 0; i < stacks[s][2]; i++) {
                int cy = top ? fy + r + 1 + i * 2 * r : fy + fh - r - 1 - i * 2 * r;
                g.setColor(white ? t.whiteChecker : t.blackChecker);
                g.fillOval(cx - r, cy - r, 2 * r, 2 * r);
                g.setColor(white ? t.blackChecker : t.accent);
                g.drawOval(cx - r, cy - r, 2 * r, 2 * r);
            }
        }
        int sx = fx + 4 * pw + pw / 2;
        int sy = fy + fh - r - 1 - 2 * r;
        g.setColor(accent);
        g.setStroke(new BasicStroke(2f));
        g.drawOval(sx - r - 2, sy - r - 2, 2 * r + 4, 2 * r + 4);
        g.setStroke(new BasicStroke(1f));
    }
}
