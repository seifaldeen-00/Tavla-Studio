import java.awt.*;
import java.awt.event.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * The two pre-game screens in the style of the original C menu: a softly
 * dimmed, static tavla table with one centred card on top.
 *
 * The backdrop is drawn from its own GameState (the opening position) with
 * the read-only BoardGeometry, so it never touches the live match, the
 * BoardPanel, timers or input. Colours come from the shared Ui palette of
 * the applied theme; no global UIManager values are changed.
 */
public class MainMenuPanel extends JPanel {
    private Theme theme;
    private final GameState opening = new GameState();

    public MainMenuPanel(Theme theme, JComponent card) {
        super(new GridBagLayout());
        this.theme = theme;
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(10, 10, 10, 10);
        add(card, c);
    }

    /** Redraws the backdrop after the board theme was changed. */
    public void setTheme(Theme theme) {
        this.theme = theme;
        repaint();
    }

    public Color getBackground() {
        return Ui.mix(Ui.P.bg, Color.BLACK, 0.2);
    }

    // ----- backdrop -------------------------------------------------------

    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int w = getWidth();
        int h = getHeight();
        int leftWidth = Math.max(110, w * 14 / 100);
        int rightWidth = Math.max(140, w * 19 / 100);
        drawSidePanels(g, w, h, leftWidth, rightWidth);
        g.translate(leftWidth, 6);
        drawBoard(g, new BoardGeometry(Math.max(200, w - leftWidth - rightWidth), Math.max(200, h - 12)));
        g.translate(-leftWidth, -6);
        // warm near-black veil over the backdrop (about 77 % opacity)
        g.setColor(Ui.alpha(Ui.mix(Ui.P.bg, Color.BLACK, 0.3), 196));
        g.fillRect(0, 0, w, h);
        g.dispose();
    }

    /** Silhouettes of the player cards (left) and controls (right). */
    private void drawSidePanels(Graphics2D g, int w, int h, int leftWidth, int rightWidth) {
        Color fill = Ui.mix(Ui.P.panel, Color.WHITE, 0.06);
        Color line = Ui.mix(Ui.P.edge, Color.WHITE, 0.08);
        int cardHeight = h * 36 / 100;
        roundBox(g, 10, 40, leftWidth - 20, cardHeight, fill, line);
        roundBox(g, 10, 60 + cardHeight, leftWidth - 20, cardHeight, fill, line);
        int x = w - rightWidth + 10;
        int bw = (rightWidth - 30) / 2;
        roundBox(g, x, 40, bw, 28, fill, line);
        roundBox(g, x + bw + 10, 40, bw, 28, fill, line);
        roundBox(g, x, 76, bw, 28, fill, line);
        roundBox(g, x + bw + 10, 76, bw, 28, fill, line);
        roundBox(g, x, 120, rightWidth - 20, h - 160, fill, line);
    }

    private static void roundBox(Graphics2D g, int x, int y, int w, int h, Color fill, Color line) {
        g.setColor(fill);
        g.fillRoundRect(x, y, w, h, 12, 12);
        g.setColor(line);
        g.drawRoundRect(x, y, w, h, 12, 12);
    }

    /** A plain opening-position table in the current theme's colours. */
    private void drawBoard(Graphics2D g, BoardGeometry b) {
        g.setColor(theme.frame);
        g.fillRoundRect(0, 0, b.width, b.height, 14, 14);
        g.setColor(theme.field);
        g.fillRect(b.fieldLeft, b.frame, b.fieldRight - b.fieldLeft, b.height - 2 * b.frame);
        g.setColor(theme.frame.darker());
        g.fillRect(b.barLeft, b.frame, b.barRight - b.barLeft, b.height - 2 * b.frame);
        g.fillRect(b.trayX(), b.trayY(GameState.BLACK), b.trayInnerWidth(), b.trayHeight());
        g.fillRect(b.trayX(), b.trayY(GameState.WHITE), b.trayInnerWidth(), b.trayHeight());
        int half = b.pointWidth / 2;
        for (int point = 1; point <= 24; point++) {
            int cx = b.pointCenterX(point);
            int base = b.isTopPoint(point) ? b.top : b.bottom;
            int tip = b.isTopPoint(point) ? b.top + b.depth : b.bottom - b.depth;
            g.setColor(point % 2 == 0 ? theme.pointDark : theme.pointLight);
            g.fillPolygon(new int[]{cx - half, cx + half, cx}, new int[]{base, base, tip}, 3);
            int count = Math.abs(opening.board[point - 1]);
            int drawn = Math.min(count, 5);
            Color checker = opening.board[point - 1] > 0 ? theme.whiteChecker : theme.blackChecker;
            for (int i = 0; i < drawn; i++) {
                int cy = b.checkerY(point, i, drawn);
                g.setColor(checker);
                g.fillOval(cx - b.radius, cy - b.radius, 2 * b.radius, 2 * b.radius);
                g.setColor(checker.darker());
                g.drawOval(cx - b.radius, cy - b.radius, 2 * b.radius, 2 * b.radius);
            }
        }
    }

    // ----- building blocks for the cards -----------------------------------

    /** Header: emblem and title as one centred unit, then the smaller lines. */
    public static JComponent createHeader(String subtitle, String tagline) {
        JPanel box = new JPanel();
        box.setOpaque(false);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        box.setAlignmentX(Component.CENTER_ALIGNMENT);
        Ui.Label title = new Ui.Label("TAVLA STUDIO", 30, Font.BOLD, Ui.TEXT, true).fixedSize();
        title.setIcon(new Emblem(46));
        title.setIconTextGap(12);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        box.add(title);
        if (subtitle != null) {
            box.add(Box.createVerticalStrut(2));
            box.add(label(subtitle, 13.5f, Font.PLAIN, Ui.TEXT, true));
        }
        box.add(Box.createVerticalStrut(4));
        box.add(label(tagline, 15.5f, Font.BOLD, Ui.GOLD, true));
        return box;
    }

    public static JLabel label(String text, float size, int style, int colorRole, boolean centred) {
        Ui.Label label = new Ui.Label(text, size, style, colorRole).fixedSize();
        if (centred) {
            label.setAlignmentX(Component.CENTER_ALIGNMENT);
        }
        return label;
    }

    /** Lets Up/Down move between the buttons of a vertical menu column. */
    public static void addArrowNavigation(JComponent column) {
        InputMap keys = column.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
        keys.put(KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, 0), "menuNext");
        keys.put(KeyStroke.getKeyStroke(KeyEvent.VK_UP, 0), "menuPrevious");
        column.getActionMap().put("menuNext", new AbstractAction() {
            public void actionPerformed(ActionEvent event) {
                KeyboardFocusManager.getCurrentKeyboardFocusManager().focusNextComponent();
            }
        });
        column.getActionMap().put("menuPrevious", new AbstractAction() {
            public void actionPerformed(ActionEvent event) {
                KeyboardFocusManager.getCurrentKeyboardFocusManager().focusPreviousComponent();
            }
        });
    }

    // ----- card --------------------------------------------------------------

    /** Solid card with softly rounded corners and a fixed width. */
    public static class Card extends JPanel {
        private final int cardWidth;

        public Card(int cardWidth) {
            this.cardWidth = cardWidth;
            setOpaque(false);
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBorder(new EmptyBorder(24, 24, 26, 24));
        }

        public Dimension getPreferredSize() {
            return new Dimension(cardWidth, super.getPreferredSize().height);
        }

        public Dimension getMinimumSize() {
            return new Dimension(cardWidth, super.getMinimumSize().height);
        }

        public Dimension getMaximumSize() {
            return getPreferredSize();
        }

        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(Ui.P.panel);
            g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 18, 18);
            g.setColor(Ui.P.edge);
            g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 18, 18);
            g.dispose();
        }
    }

    // ----- buttons -------------------------------------------------------------

    /** Fixed-size gold-outlined button of the welcome column. */
    public static class MenuButton extends Ui.GoldButton {
        public MenuButton(String text, int width, int height) {
            super(text, 17f);
            setLargerOverride(Boolean.FALSE);
            Dimension size = new Dimension(width, height);
            setPreferredSize(size);
            setMaximumSize(size);
            setMinimumSize(new Dimension(width, Math.min(height, 32)));
            setAlignmentX(Component.CENTER_ALIGNMENT);
        }
    }

    // ----- emblem ---------------------------------------------------------------

    /** Small checker emblem: antique-gold ring, ivory face, dark brown centre. */
    public static class Emblem implements Icon {
        private final int size;

        public Emblem(int size) {
            this.size = size;
        }

        public int getIconWidth() { return size; }

        public int getIconHeight() { return size; }

        public void paintIcon(Component c, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(0xC9, 0xA2, 0x5C));
            g.fillOval(x, y, size, size);
            int ring = Math.max(4, size / 7);
            g.setColor(new Color(0xFA, 0xF0, 0xDC));
            g.fillOval(x + ring, y + ring, size - 2 * ring, size - 2 * ring);
            int inner = Math.max(2, size / 11);
            g.setColor(new Color(0xD8, 0xC6, 0xA6));
            g.drawOval(x + ring + inner, y + ring + inner, size - 2 * ring - 2 * inner, size - 2 * ring - 2 * inner);
            int dot = Math.max(5, size / 4);
            g.setColor(new Color(0x4A, 0x2A, 0x18));
            g.fillOval(x + (size - dot) / 2, y + (size - dot) / 2, dot, dot);
            g.dispose();
        }
    }
}
