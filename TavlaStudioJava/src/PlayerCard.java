import javax.swing.*;
import java.awt.*;

/**
 * One player card of the left rail, drawn with paintComponent: a small
 * checker of the player's colour, the name, the side, a status line
 * ("To move", "Thinking", "Waiting"...) and aligned Pips / On bar /
 * Borne off values. The active player gets a gold edge and a gold status.
 * The card only displays values that GameFrame passes to update().
 */
public class PlayerCard extends JComponent {
    private final int side;
    private Theme theme;
    private Ui.Palette palette;          // null: the applied theme's palette
    private Boolean largerOverride;      // null: the Larger Text option

    private String name = "";
    private String detail = "";
    private String status = "";
    private boolean active;
    private String[] values = {"167", "0", "0 / 15"};
    private static final String[] LABELS = {"Pips", "On bar", "Borne off"};

    public PlayerCard(int side, Theme theme) {
        this.side = side;
        this.theme = theme;
        setOpaque(false);
        setAlignmentX(LEFT_ALIGNMENT);
    }

    public void setTheme(Theme theme) {
        this.theme = theme;
        repaint();
    }

    /** Settings previews only: draw with another palette or text size. */
    public void setPreviewStyle(Ui.Palette palette, Boolean larger) {
        this.palette = palette;
        this.largerOverride = larger;
        revalidate();
        repaint();
    }

    public void update(String name, String detail, String status, boolean active,
                       int pips, int bar, int borneOff) {
        String[] v = {String.valueOf(pips), String.valueOf(bar), borneOff + " / 15"};
        boolean changed = !name.equals(this.name) || !detail.equals(this.detail);
        this.name = name;
        this.detail = detail;
        this.status = status;
        this.active = active;
        this.values = v;
        setToolTipText(name + " (" + (side == GameState.WHITE ? "White" : "Black") + ")");
        getAccessibleContext().setAccessibleName(name + ", " + (side == GameState.WHITE ? "White" : "Black")
            + ", " + status + ", pips " + pips + ", on bar " + bar + ", borne off " + borneOff + " of 15");
        if (changed) {
            revalidate();
        }
        repaint();
    }

    public String getStatus() { return status; }
    public boolean isActive() { return active; }

    public JToolTip createToolTip() {
        return Ui.tooltip(this);
    }

    private Ui.Palette pal() { return palette != null ? palette : Ui.P; }
    private boolean larger() { return largerOverride != null ? largerOverride.booleanValue() : Ui.isLargerText(); }

    private Font nameFont() { return Ui.font(16, Font.BOLD, larger(), false); }
    private Font smallFont() { return Ui.font(13, Font.PLAIN, larger(), false); }
    private Font statusFont() { return Ui.font(13, Font.BOLD, larger(), false); }
    private Font valueFont() { return Ui.font(14, Font.BOLD, larger(), false); }
    private Font labelFont() { return Ui.font(14, Font.PLAIN, larger(), false); }

    private static final int PAD = 12;

    public Dimension getPreferredSize() {
        int width = getParent() != null && getParent().getWidth() > 0 ? getParent().getWidth() : 190;
        return new Dimension(width, layoutHeight(width));
    }

    public Dimension getMaximumSize() {
        return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
    }

    public Dimension getMinimumSize() {
        return new Dimension(120, getPreferredSize().height);
    }

    private int layoutHeight(int width) {
        FontMetrics nm = getFontMetrics(nameFont());
        FontMetrics sm = getFontMetrics(smallFont());
        FontMetrics vm = getFontMetrics(valueFont());
        int nameLines = nameLines(nm, width).length;
        return PAD + nameLines * nm.getHeight() + sm.getHeight() + 6 + sm.getHeight()
            + 10 + 1 + 8 + 3 * (vm.getHeight() + 3) + PAD - 2;
    }

    /** Name in one line if it fits, else two lines (long names are not cut). */
    private String[] nameLines(FontMetrics fm, int width) {
        int avail = width - 2 * PAD - 24;
        if (fm.stringWidth(name) <= avail) {
            return new String[]{name};
        }
        int split = name.lastIndexOf(' ');
        if (split > 0 && fm.stringWidth(name.substring(0, split)) <= avail
            && fm.stringWidth(name.substring(split + 1)) <= avail) {
            return new String[]{name.substring(0, split), name.substring(split + 1)};
        }
        int cut = name.length();
        while (cut > 1 && fm.stringWidth(name.substring(0, cut)) > avail) {
            cut--;
        }
        return new String[]{name.substring(0, cut), name.substring(cut)};
    }

    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        Ui.smooth(g);
        Ui.Palette p = pal();
        int w = getWidth();
        int h = getHeight();
        int arc = 2 * Ui.RADIUS;
        g.setColor(active ? p.raised : p.panel);
        g.fillRoundRect(0, 0, w - 1, h - 1, arc, arc);
        if (active) {
            g.setColor(p.gold);
            g.setStroke(new BasicStroke(2f));
            g.drawRoundRect(1, 1, w - 3, h - 3, arc - 2, arc - 2);
            g.setStroke(new BasicStroke(1f));
        } else {
            g.setColor(p.edge);
            g.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);
        }

        FontMetrics nm = g.getFontMetrics(nameFont());
        FontMetrics sm = g.getFontMetrics(smallFont());
        int y = PAD;
        // checker of the player's colour
        int r = 9;
        int cy = y + nm.getAscent() / 2 + 2;
        Color face = side == GameState.WHITE ? theme.whiteChecker : theme.blackChecker;
        g.setColor(face);
        g.fillOval(PAD, cy - r, 2 * r, 2 * r);
        g.setColor(side == GameState.WHITE ? theme.blackChecker : theme.accent);
        g.setStroke(new BasicStroke(1.5f));
        g.drawOval(PAD, cy - r, 2 * r, 2 * r);
        g.setStroke(new BasicStroke(1f));

        int tx = PAD + 2 * r + 8;
        g.setFont(nameFont());
        g.setColor(p.text);
        String[] lines = nameLines(nm, w);
        for (int i = 0; i < lines.length; i++) {
            g.drawString(lines[i], tx, y + nm.getAscent());
            y += nm.getHeight();
        }
        g.setFont(smallFont());
        g.setColor(p.text2);
        g.drawString(fit(detail, sm, w - tx - PAD), tx, y + sm.getAscent());
        y += sm.getHeight() + 6;

        // status line: gold with a marker for the active player
        g.setFont(statusFont());
        FontMetrics stm = g.getFontMetrics();
        if (active) {
            g.setColor(p.gold);
            g.fillOval(PAD + 1, y + (stm.getAscent() - 8) / 2 + 1, 8, 8);
            g.drawString(fit(status, stm, w - 2 * PAD - 14), PAD + 14, y + stm.getAscent());
        } else {
            g.setColor(p.text2);
            g.drawString(fit(status, stm, w - 2 * PAD), PAD, y + stm.getAscent());
        }
        y += stm.getHeight() + 10;
        g.setColor(p.edge);
        g.drawLine(PAD, y, w - PAD, y);
        y += 9;

        FontMetrics lm = g.getFontMetrics(labelFont());
        FontMetrics vm = g.getFontMetrics(valueFont());
        for (int i = 0; i < LABELS.length; i++) {
            g.setFont(labelFont());
            g.setColor(p.text2);
            g.drawString(LABELS[i], PAD, y + vm.getAscent());
            g.setFont(valueFont());
            g.setColor(p.text);
            g.drawString(values[i], w - PAD - vm.stringWidth(values[i]), y + vm.getAscent());
            y += vm.getHeight() + 3;
        }
        g.dispose();
    }

    private static String fit(String text, FontMetrics fm, int width) {
        if (fm.stringWidth(text) <= width) {
            return text;
        }
        String s = text;
        while (s.length() > 1 && fm.stringWidth(s + "...") > width) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "...";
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
