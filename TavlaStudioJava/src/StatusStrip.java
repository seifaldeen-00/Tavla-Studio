import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/**
 * The slim status line under the board. It is a JLabel (so the rest of the
 * program still uses setText/getText) that wraps long feedback onto a second
 * line. Its height is fixed, so a long message never resizes the board.
 */
public class StatusStrip extends JLabel {
    private static final int LINES = 2;

    public StatusStrip(String text) {
        super(text);
        setOpaque(false);
    }

    public Font getFont() {
        return Ui.bold(14);
    }

    public Dimension getPreferredSize() {
        FontMetrics fm = getFontMetrics(getFont());
        return new Dimension(200, LINES * fm.getHeight() + 14);
    }

    public Dimension getMinimumSize() {
        return getPreferredSize();
    }

    public JToolTip createToolTip() {
        return Ui.tooltip(this);
    }

    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        Ui.smooth(g);
        int w = getWidth();
        int h = getHeight();
        g.setColor(Ui.P.recessed);
        g.fillRoundRect(0, 0, w - 1, h - 1, 2 * Ui.RADIUS, 2 * Ui.RADIUS);
        g.setColor(Ui.P.edge);
        g.drawRoundRect(0, 0, w - 1, h - 1, 2 * Ui.RADIUS, 2 * Ui.RADIUS);
        g.setColor(Ui.P.gold);
        g.fillRoundRect(0, 0, 4, h - 1, 4, 4);
        g.setFont(getFont());
        FontMetrics fm = g.getFontMetrics();
        List<String> lines = wrap(getText() == null ? "" : getText(), fm, w - 28);
        boolean cut = lines.size() > LINES;
        setToolTipText(cut ? getText() : null);
        int shown = Math.min(LINES, lines.size());
        int y = (h - shown * fm.getHeight()) / 2 + fm.getAscent();
        g.setColor(Ui.P.text);
        for (int i = 0; i < shown; i++) {
            String line = lines.get(i);
            if (cut && i == shown - 1) {
                while (line.length() > 1 && fm.stringWidth(line + "...") > w - 28) {
                    line = line.substring(0, line.length() - 1);
                }
                line += "...";
            }
            g.drawString(line, 16, y);
            y += fm.getHeight();
        }
        g.dispose();
    }

    static List<String> wrap(String text, FontMetrics fm, int width) {
        List<String> lines = new ArrayList<String>();
        String[] words = text.split(" ");
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            String next = line.length() == 0 ? words[i] : line + " " + words[i];
            if (fm.stringWidth(next) > width && line.length() > 0) {
                lines.add(line.toString());
                line = new StringBuilder(words[i]);
            } else {
                line = new StringBuilder(next);
            }
        }
        if (line.length() > 0) {
            lines.add(line.toString());
        }
        return lines;
    }
}
