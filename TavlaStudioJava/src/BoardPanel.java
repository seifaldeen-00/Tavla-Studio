import javax.swing.*;
import java.awt.*;
import java.awt.event.*;

/**
 * Draws the board with paintComponent/Graphics2D and turns mouse presses
 * into board places. All positions come from BoardGeometry, the same class
 * the browser version uses, so drawing and clicking always agree.
 */
public class BoardPanel extends JPanel {
    private GameFrame frame;
    private Theme theme;

    // Checker animation: the moving checker is drawn between its origin and
    // destination; the move itself is applied once, after the animation.
    private Move animMove;
    private int animSide;
    private double animProgress;

    public BoardPanel(GameFrame frame) {
        this.frame = frame;
        setPreferredSize(new Dimension(820, 600));
        setMinimumSize(new Dimension(480, 340));
        setBackground(new Color(70, 45, 30));
        addMouseListener(new MouseAdapter() {
            public void mousePressed(MouseEvent event) {
                if (SwingUtilities.isLeftMouseButton(event)) {
                    BoardPanel.this.frame.handleBoardClick(geometry().hitTest(event.getX(), event.getY()));
                }
            }
        });
    }

    public BoardGeometry geometry() {
        return new BoardGeometry(getWidth(), getHeight());
    }

    public void setTheme(Theme theme) {
        this.theme = theme;
        setBackground(theme.frame);
        repaint();
    }

    public void startAnimation(Move move, int side) {
        animMove = move;
        animSide = side;
        animProgress = 0;
        repaint();
    }

    public void setAnimationProgress(double progress) {
        animProgress = progress;
        repaint();
    }

    public void clearAnimation() {
        animMove = null;
        repaint();
    }

    public boolean isAnimating() {
        return animMove != null;
    }

    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        if (theme == null) {
            theme = GameFrame.themes()[0];
        }
        BoardGeometry b = geometry();
        GameState game = frame.getGame();

        g.setColor(theme.frame);
        g.fillRect(0, 0, b.width, b.height);
        g.setColor(theme.field);
        g.fillRect(b.fieldLeft, b.frame, b.fieldRight - b.fieldLeft, b.height - 2 * b.frame);
        g.setColor(theme.frame.darker());
        g.fillRect(b.barLeft, b.frame, b.barRight - b.barLeft, b.height - 2 * b.frame);
        g.setColor(theme.accent);
        g.setStroke(new BasicStroke(2));
        g.drawRect(b.fieldLeft, b.frame, b.fieldRight - b.fieldLeft, b.height - 2 * b.frame);

        drawPoints(g, b);
        drawTrays(g, b, game);
        drawHighlights(g, b, game);
        drawCheckers(g, b, game);
        drawDice(g, b, game);
        drawAnimation(g, b, game);
        drawResultBanner(g, b);
    }

    private void drawPoints(Graphics2D g, BoardGeometry b) {
        Color labelColor = Theme.readableOn(theme.field);
        g.setFont(new Font("SansSerif", Font.BOLD, Math.max(10, Math.min(14, b.pointWidth / 4))));
        FontMetrics fm = g.getFontMetrics();
        for (int point = 1; point <= 24; point++) {
            int cx = b.pointCenterX(point);
            int half = b.pointWidth / 2;
            boolean top = b.isTopPoint(point);
            int base = top ? b.top : b.bottom;
            int tip = top ? b.top + b.depth : b.bottom - b.depth;
            int[] xs = {cx - half, cx + half, cx};
            int[] ys = {base, base, tip};
            Color fill = point % 2 == 0 ? theme.pointLight : theme.pointDark;
            g.setColor(fill);
            g.fillPolygon(xs, ys, 3);
            g.setColor(theme.pointDark);
            g.setStroke(new BasicStroke(1));
            g.drawPolygon(xs, ys, 3);
            String label = String.valueOf(point);
            g.setColor(labelColor);
            int ly = top ? b.top - 4 : b.bottom + fm.getAscent();
            g.drawString(label, cx - fm.stringWidth(label) / 2, ly);
        }
    }

    private void drawTrays(Graphics2D g, BoardGeometry b, GameState game) {
        for (int side = 0; side < 2; side++) {
            int x = b.trayX();
            int y = b.trayY(side);
            int w = b.trayInnerWidth();
            int h = b.trayHeight();
            g.setColor(theme.frame.darker());
            g.fillRoundRect(x, y, w, h, 8, 8);
            g.setColor(theme.accent);
            g.drawRoundRect(x, y, w, h, 8, 8);
            int slab = Math.max(3, Math.min(8, (h - 30) / 15));
            Color c = side == GameState.WHITE ? theme.whiteChecker : theme.blackChecker;
            for (int i = 0; i < game.borneOff[side]; i++) {
                int sy = side == GameState.WHITE ? y + h - 4 - (i + 1) * slab : y + 4 + i * slab;
                g.setColor(c);
                g.fillRect(x + 4, sy, w - 8, slab - 1);
                g.setColor(theme.accent);
                g.drawRect(x + 4, sy, w - 8, slab - 1);
            }
            g.setFont(new Font("SansSerif", Font.BOLD, 11));
            g.setColor(Theme.readableOn(theme.frame.darker()));
            String text = "OFF " + game.borneOff[side];
            FontMetrics fm = g.getFontMetrics();
            if (fm.stringWidth(text) > w - 4) {
                text = String.valueOf(game.borneOff[side]);
            }
            int ty = side == GameState.WHITE ? y + 14 : y + h - 6;
            g.drawString(text, x + (w - fm.stringWidth(text)) / 2, ty);
        }
    }

    private void drawHighlights(Graphics2D g, BoardGeometry b, GameState game) {
        if (!frame.isHintEnabled() || !frame.isHumanMoving()) {
            return;
        }
        int selected = frame.getSelectedOrigin();
        Color glow = new Color(theme.accent.getRed(), theme.accent.getGreen(), theme.accent.getBlue(), 120);
        g.setStroke(new BasicStroke(3));
        if (selected == -2) {
            // Nothing selected yet: outline every checker that can move.
            Move[] moves = frame.getHighlightMoves();
            for (int i = 0; i < moves.length; i++) {
                int origin = moves[i].origin;
                if (origin >= 0) {
                    int n = Math.abs(game.board[origin]);
                    int drawn = Math.min(n, 6);
                    g.setColor(theme.accent);
                    int cy = b.checkerY(origin + 1, drawn - 1, drawn);
                    int cx = b.pointCenterX(origin + 1);
                    g.drawOval(cx - b.radius - 2, cy - b.radius - 2, 2 * b.radius + 4, 2 * b.radius + 4);
                }
            }
            return;
        }
        int sx;
        int sy;
        if (selected == -1) {
            sx = b.barX();
            sy = b.barCheckerY(game.side, Math.max(0, game.bar[game.side] - 1));
        } else {
            int n = Math.abs(game.board[selected]);
            int drawn = Math.max(1, Math.min(n, 6));
            sx = b.pointCenterX(selected + 1);
            sy = b.checkerY(selected + 1, drawn - 1, drawn);
        }
        g.setColor(theme.accent);
        g.setStroke(new BasicStroke(4));
        g.drawOval(sx - b.radius - 4, sy - b.radius - 4, 2 * b.radius + 8, 2 * b.radius + 8);

        Move[] moves = frame.getHighlightMoves();
        Move hint = frame.getHintMove();
        for (int i = 0; i < moves.length; i++) {
            Move move = moves[i];
            if (move.origin != selected) {
                continue;
            }
            if (move.destination == -1) {
                g.setColor(glow);
                g.fillRoundRect(b.trayX(), b.trayY(game.side), b.trayInnerWidth(), b.trayHeight(), 8, 8);
                continue;
            }
            int point = move.destination + 1;
            int cx = b.pointCenterX(point);
            int half = b.pointWidth / 2;
            boolean top = b.isTopPoint(point);
            int base = top ? b.top : b.bottom;
            int tip = top ? b.top + b.depth : b.bottom - b.depth;
            g.setColor(glow);
            g.fillPolygon(new int[]{cx - half, cx + half, cx}, new int[]{base, base, tip}, 3);
            int n = Math.abs(game.board[move.destination]);
            int sign = game.side == GameState.WHITE ? 1 : -1;
            int landing = game.board[move.destination] * sign > 0 ? Math.min(n, 5) : 0;
            int cy = b.checkerY(point, landing, Math.max(1, Math.min(n + 1, 6)));
            g.setColor(theme.accent);
            g.fillOval(cx - b.radius / 2, cy - b.radius / 2, b.radius, b.radius);
            if (hint != null && hint.origin == move.origin && hint.destination == move.destination) {
                g.setStroke(new BasicStroke(3, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[]{6, 5}, 0));
                g.drawOval(cx - b.radius - 3, cy - b.radius - 3, 2 * b.radius + 6, 2 * b.radius + 6);
                g.setStroke(new BasicStroke(3));
            }
        }
    }

    private void drawCheckers(Graphics2D g, BoardGeometry b, GameState game) {
        g.setFont(new Font("SansSerif", Font.BOLD, Math.max(10, b.radius * 3 / 4)));
        for (int index = 0; index < GameState.BOARD_POINTS; index++) {
            int count = game.board[index];
            if (animMove != null && animMove.origin == index) {
                count -= animSide == GameState.WHITE ? 1 : -1;
            }
            if (count == 0) {
                continue;
            }
            boolean white = count > 0;
            int amount = Math.abs(count);
            int drawn = Math.min(amount, 6);
            int point = index + 1;
            int cx = b.pointCenterX(point);
            for (int i = 0; i < drawn; i++) {
                drawChecker(g, b, cx, b.checkerY(point, i, drawn), white);
            }
            if (amount > drawn) {
                int cy = b.checkerY(point, drawn - 1, drawn);
                String text = String.valueOf(amount);
                g.setColor(white ? theme.blackChecker : theme.whiteChecker);
                FontMetrics fm = g.getFontMetrics();
                g.drawString(text, cx - fm.stringWidth(text) / 2, cy + fm.getAscent() / 2 - 1);
            }
        }
        for (int side = 0; side < 2; side++) {
            int count = game.bar[side];
            if (animMove != null && animMove.origin == -1 && animSide == side) {
                count--;
            }
            for (int i = 0; i < count && i < 4; i++) {
                drawChecker(g, b, b.barX(), b.barCheckerY(side, i), side == GameState.WHITE);
            }
            if (count > 4) {
                g.setColor(theme.accent);
                g.drawString("x" + count, b.barX() - 8, b.barCheckerY(side, 4));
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

    private void drawDice(Graphics2D g, BoardGeometry b, GameState game) {
        int count = game.diceCount;
        if (count == 0) {
            return;
        }
        int size = b.diceSize();
        Color face = game.side == GameState.WHITE ? theme.whiteChecker : theme.blackChecker;
        Color pip = game.side == GameState.WHITE ? theme.blackChecker : theme.whiteChecker;
        for (int i = 0; i < count; i++) {
            int x = b.diceX(i, count);
            int y = b.diceY();
            boolean used = game.dieUsed[i];
            g.setColor(used ? new Color(face.getRed(), face.getGreen(), face.getBlue(), 90) : face);
            g.fillRoundRect(x, y, size, size, size / 4, size / 4);
            g.setColor(theme.accent);
            g.setStroke(new BasicStroke(2));
            g.drawRoundRect(x, y, size, size, size / 4, size / 4);
            g.setColor(used ? new Color(pip.getRed(), pip.getGreen(), pip.getBlue(), 90) : pip);
            drawPips(g, x, y, size, game.dice[i]);
        }
    }

    private void drawPips(Graphics2D g, int x, int y, int size, int value) {
        int d = Math.max(3, size / 6);
        int a = x + size / 4;
        int c = x + size / 2;
        int e = x + size * 3 / 4;
        int t = y + size / 4;
        int m = y + size / 2;
        int bo = y + size * 3 / 4;
        int[][] spots;
        switch (value) {
            case 1: spots = new int[][]{{c, m}}; break;
            case 2: spots = new int[][]{{a, t}, {e, bo}}; break;
            case 3: spots = new int[][]{{a, t}, {c, m}, {e, bo}}; break;
            case 4: spots = new int[][]{{a, t}, {e, t}, {a, bo}, {e, bo}}; break;
            case 5: spots = new int[][]{{a, t}, {e, t}, {c, m}, {a, bo}, {e, bo}}; break;
            default: spots = new int[][]{{a, t}, {e, t}, {a, m}, {e, m}, {a, bo}, {e, bo}}; break;
        }
        for (int i = 0; i < spots.length; i++) {
            g.fillOval(spots[i][0] - d / 2, spots[i][1] - d / 2, d, d);
        }
    }

    private void drawAnimation(Graphics2D g, BoardGeometry b, GameState game) {
        if (animMove == null) {
            return;
        }
        int[] from = place(b, game, animMove.origin, true);
        int[] to = place(b, game, animMove.destination, false);
        double t = animProgress;
        int x = (int) Math.round(from[0] + (to[0] - from[0]) * t);
        int y = (int) Math.round(from[1] + (to[1] - from[1]) * t);
        drawChecker(g, b, x, y, animSide == GameState.WHITE);
    }

    private int[] place(BoardGeometry b, GameState game, int index, boolean origin) {
        if (index == -1) {
            if (origin) {
                return new int[]{b.barX(), b.barCheckerY(animSide, Math.max(0, game.bar[animSide] - 1))};
            }
            return new int[]{b.trayX() + b.trayInnerWidth() / 2, b.trayCenterY(animSide)};
        }
        int n = Math.abs(game.board[index]);
        int sign = animSide == GameState.WHITE ? 1 : -1;
        boolean own = game.board[index] * sign > 0;
        int slot = origin ? n - 1 : (own ? n : 0);
        int drawn = Math.max(1, Math.min(origin ? n : n + 1, 6));
        return new int[]{b.pointCenterX(index + 1), b.checkerY(index + 1, Math.min(slot, drawn - 1), drawn)};
    }

    private void drawResultBanner(Graphics2D g, BoardGeometry b) {
        String text = frame.getResultBanner();
        if (text == null) {
            return;
        }
        // Largest font (up to height/20) whose text fits in 75% of the board width.
        int size = Math.max(14, b.height / 20);
        g.setFont(new Font("Serif", Font.BOLD, size));
        FontMetrics fm = g.getFontMetrics();
        while (size > 12 && fm.stringWidth(text) + 40 > b.width * 3 / 4) {
            size--;
            g.setFont(new Font("Serif", Font.BOLD, size));
            fm = g.getFontMetrics();
        }
        int w = fm.stringWidth(text) + 40;
        int h = fm.getHeight() + 20;
        int x = (b.width - w) / 2;
        int y = b.middle - h / 2;
        g.setColor(new Color(0, 0, 0, 205));
        g.fillRoundRect(x, y, w, h, 18, 18);
        g.setColor(theme.accent);
        g.drawRoundRect(x, y, w, h, 18, 18);
        g.setColor(Color.WHITE);
        g.drawString(text, x + 20, y + 10 + fm.getAscent());
    }
}
