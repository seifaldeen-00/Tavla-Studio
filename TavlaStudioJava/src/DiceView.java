import javax.swing.*;
import java.awt.*;

/**
 * The current roll in the right rail: rounded ivory dice with dark pips.
 * Used dice are dimmed; a double shows four dice. The values are copied
 * from the GameState in show(); this view never rolls or changes anything.
 */
public class DiceView extends JComponent {
    private final int[] dice = new int[4];
    private final boolean[] used = new boolean[4];
    private int count;

    private static final Color FACE = new Color(0xFB, 0xF4, 0xE6);
    private static final Color PIP = new Color(0x2B, 0x1C, 0x13);

    public DiceView() {
        setOpaque(false);
        setAlignmentX(LEFT_ALIGNMENT);
    }

    public void show(GameState game) {
        count = game.diceCount;
        for (int i = 0; i < 4; i++) {
            dice[i] = game.dice[i];
            used[i] = game.dieUsed[i];
        }
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < count; i++) {
            text.append(i == 0 ? "" : ", ").append(dice[i]).append(used[i] ? " (used)" : "");
        }
        getAccessibleContext().setAccessibleName(count == 0 ? "No dice rolled" : "Dice " + text);
        repaint();
    }

    public Dimension getPreferredSize() {
        return new Dimension(180, 52);
    }

    public Dimension getMaximumSize() {
        return new Dimension(Integer.MAX_VALUE, 52);
    }

    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        Ui.smooth(g);
        int h = getHeight();
        int gap = 8;
        int shown = count == 0 ? 2 : count;
        int size = Math.min(h - 4, (getWidth() - (shown - 1) * gap) / shown);
        size = Math.min(size, 46);
        int y = (h - size) / 2;
        for (int i = 0; i < shown; i++) {
            int x = i * (size + gap);
            if (count == 0) {
                // no roll yet: empty outlines, no values are invented
                g.setColor(Ui.P.recessed);
                g.fillRoundRect(x, y, size, size, size / 4, size / 4);
                g.setColor(Ui.P.edge);
                g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[]{4, 4}, 0));
                g.drawRoundRect(x, y, size, size, size / 4, size / 4);
                continue;
            }
            int alpha = used[i] ? 80 : 255;
            g.setColor(Ui.alpha(FACE, alpha));
            g.fillRoundRect(x, y, size, size, size / 4, size / 4);
            g.setStroke(new BasicStroke(1.5f));
            g.setColor(used[i] ? Ui.P.edge : Ui.P.gold);
            g.drawRoundRect(x, y, size, size, size / 4, size / 4);
            g.setColor(Ui.alpha(PIP, used[i] ? 90 : 255));
            drawPips(g, x, y, size, dice[i]);
        }
        g.dispose();
    }

    private static void drawPips(Graphics2D g, int x, int y, int size, int value) {
        int d = Math.max(4, size / 6);
        int a = x + size / 4;
        int b = x + size / 2;
        int c = x + size * 3 / 4;
        int top = y + size / 4;
        int mid = y + size / 2;
        int bot = y + size * 3 / 4;
        boolean[] spots = new boolean[9];
        switch (value) {
            case 1: spots[4] = true; break;
            case 2: spots[0] = spots[8] = true; break;
            case 3: spots[0] = spots[4] = spots[8] = true; break;
            case 4: spots[0] = spots[2] = spots[6] = spots[8] = true; break;
            case 5: spots[0] = spots[2] = spots[4] = spots[6] = spots[8] = true; break;
            case 6: spots[0] = spots[2] = spots[3] = spots[5] = spots[6] = spots[8] = true; break;
            default: break;
        }
        int[] xs = {a, b, c};
        int[] ys = {top, mid, bot};
        for (int i = 0; i < 9; i++) {
            if (spots[i]) {
                g.fillOval(xs[i % 3] - d / 2, ys[i / 3] - d / 2, d, d);
            }
        }
    }

    /** A plain JComponent has no accessible context, so give this view one. */
    public javax.accessibility.AccessibleContext getAccessibleContext() {
        if (accessibleContext == null) {
            accessibleContext = new AccessibleJComponent() {
                public javax.accessibility.AccessibleRole getAccessibleRole() {
                    return javax.accessibility.AccessibleRole.LABEL;
                }
            };
        }
        return accessibleContext;
    }
}
