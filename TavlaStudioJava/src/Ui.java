import javax.swing.*;
import javax.swing.border.*;
import javax.swing.plaf.basic.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.font.TextAttribute;
import java.util.HashMap;
import java.util.Map;

/**
 * Shared look of the Tavla Studio window ("walnut table with antique gold"):
 * one small colour palette per board theme, the fonts, and the reusable
 * Swing pieces every screen is built from (gold buttons, dark cards, check
 * boxes, sliders, scroll areas, menus and dialogs).
 *
 * All styling is local to Tavla Studio components: nothing here changes the
 * global UIManager defaults. Components read the palette when they paint,
 * so a theme change only needs a repaint.
 */
public final class Ui {
    private Ui() {
    }

    // ----- colours ----------------------------------------------------------

    /** The eight shell colours of one theme. */
    public static final class Palette {
        public final Color bg;        // window interior and side rails
        public final Color panel;     // panels and inactive player cards
        public final Color raised;    // raised or hovered controls
        public final Color recessed;  // fields and history
        public final Color edge;      // edge between sections
        public final Color gold;      // active outline and focus
        public final Color text;      // primary text
        public final Color text2;     // secondary text

        Palette(int bg, int panel, int raised, int recessed, int edge, int gold, int text, int text2) {
            this.bg = new Color(bg);
            this.panel = new Color(panel);
            this.raised = new Color(raised);
            this.recessed = new Color(recessed);
            this.edge = new Color(edge);
            this.gold = new Color(gold);
            this.text = new Color(text);
            this.text2 = new Color(text2);
        }

        /** Warm, still readable text for disabled controls. */
        public Color disabledText() { return mix(text2, panel, 0.42); }

        /** Brighter gold used for the keyboard focus ring. */
        public Color focus() { return mix(gold, Color.WHITE, 0.35); }

        /** Dark text drawn on a gold (primary) button. */
        public Color onGold() { return bg; }
    }

    /**
     * Shell palettes in board-theme order. Royal Walnut uses the values of the
     * design brief; the others are dark shells tinted to match their board.
     * The board presets themselves (ThemePalette) are never changed.
     */
    private static final Palette[] SHELLS = {
        new Palette(0x181310, 0x30231B, 0x443125, 0x211914, 0x634C39, 0xD4AF67, 0xFFF4E5, 0xCDBDA9),
        new Palette(0x0E151C, 0x1A2733, 0x263848, 0x121C26, 0x3B5568, 0xE7BD65, 0xF6F1E5, 0xB8C4CB),
        new Palette(0x0B1B1C, 0x15302F, 0x204443, 0x0F2424, 0x2F6361, 0xD2AE68, 0xF1E5C9, 0xBFCBBF),
        new Palette(0x0A0E1C, 0x161C36, 0x232B4F, 0x0E1328, 0x3A447C, 0xFF6AA6, 0xF6F1E5, 0xB3BCD9),
        new Palette(0x161C22, 0x252F39, 0x334250, 0x1C242C, 0x4E6274, 0xD9B98F, 0xFFFDF7, 0xC2CBD2)
    };

    /** The palette of the applied theme. */
    public static Palette P = SHELLS[0];

    public static Palette palette(int themeIndex) {
        return SHELLS[Math.max(0, Math.min(SHELLS.length - 1, themeIndex))];
    }

    public static void useTheme(int themeIndex) {
        P = palette(themeIndex);
    }

    /** Linear mix: amount 0 gives a, 1 gives b. */
    public static Color mix(Color a, Color b, double amount) {
        double k = 1 - amount;
        return new Color((int) Math.round(a.getRed() * k + b.getRed() * amount),
            (int) Math.round(a.getGreen() * k + b.getGreen() * amount),
            (int) Math.round(a.getBlue() * k + b.getBlue() * amount));
    }

    public static Color alpha(Color c, int alpha) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), alpha);
    }

    // ----- fonts -------------------------------------------------------------

    public static final int RADIUS = 8;
    public static final int PAD = 14;

    private static boolean larger;
    private static final Map<String, Font> FONTS = new HashMap<String, Font>();

    /** Follows the existing "Larger Text" option. */
    public static void setLargerText(boolean on) {
        larger = on;
    }

    public static boolean isLargerText() {
        return larger;
    }

    /** Point size for a base size (base sizes are chosen for 1280 x 720). */
    public static int size(float base, boolean largerText) {
        return Math.round(largerText ? base * 1.15f : base);
    }

    public static Font plain(float base) { return font(base, Font.PLAIN, larger, false); }
    public static Font bold(float base) { return font(base, Font.BOLD, larger, false); }
    /** Headings: bold with a little letter spacing, like the welcome card. */
    public static Font display(float base) { return font(base, Font.BOLD, larger, true); }

    public static Font font(float base, int style, boolean largerText, boolean tracked) {
        int points = size(base, largerText);
        String key = points + "/" + style + "/" + tracked;
        Font f = FONTS.get(key);
        if (f == null) {
            // Logical SansSerif: Arial / Segoe on Windows, DejaVu on Linux; all
            // of them contain the Turkish letters (ç ğ ı İ ö ş ü).
            f = new Font("SansSerif", style, points);
            if (tracked) {
                Map<TextAttribute, Object> attributes = new HashMap<TextAttribute, Object>();
                attributes.put(TextAttribute.TRACKING, 0.05f);
                f = f.deriveFont(attributes);
            }
            FONTS.put(key, f);
        }
        return f;
    }

    public static void smooth(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    }

    // ----- text --------------------------------------------------------------

    public static final int TEXT = 0;
    public static final int TEXT2 = 1;
    public static final int GOLD = 2;
    public static final int DISABLED = 3;

    static Color role(int role, Palette p) {
        switch (role) {
            case TEXT2: return p.text2;
            case GOLD: return p.gold;
            case DISABLED: return p.disabledText();
            default: return p.text;
        }
    }

    /** A label whose colour and font follow the theme and Larger Text. */
    public static class Label extends JLabel {
        private final float base;
        private final int style;
        private final boolean tracked;
        private int colorRole;
        private boolean fixedSize;

        public Label(String text, float base, int style, int colorRole) {
            this(text, base, style, colorRole, false);
        }

        public void setColorRole(int role) {
            colorRole = role;
            repaint();
        }

        /** Keeps the size even with Larger Text (fixed-width welcome card). */
        public Label fixedSize() {
            fixedSize = true;
            return this;
        }

        public Label(String text, float base, int style, int colorRole, boolean tracked) {
            super(text);
            this.base = base;
            this.style = style;
            this.colorRole = colorRole;
            this.tracked = tracked;
        }

        public Font getFont() {
            return base > 0 ? font(base, style, larger && !fixedSize, tracked) : super.getFont();
        }

        public Color getForeground() {
            return base > 0 ? role(colorRole, P) : super.getForeground();
        }
    }

    /** Several lines of wrapping text (not editable, no frame). */
    public static class Paragraph extends JTextArea {
        private final float base;
        private final int style;
        private final int colorRole;

        public Paragraph(String text, float base, int style, int colorRole) {
            super(text);
            this.base = base;
            this.style = style;
            this.colorRole = colorRole;
            setEditable(false);
            setFocusable(false);
            setOpaque(false);
            setLineWrap(true);
            setWrapStyleWord(true);
            setHighlighter(null);
            setBorder(null);
            setAlignmentX(LEFT_ALIGNMENT);
            // the caret must never scroll a page down to the last paragraph
            ((javax.swing.text.DefaultCaret) getCaret()).setUpdatePolicy(javax.swing.text.DefaultCaret.NEVER_UPDATE);
        }

        public Font getFont() {
            return base > 0 ? font(base, style, larger, false) : super.getFont();
        }

        public Color getForeground() {
            return base > 0 ? role(colorRole, P) : super.getForeground();
        }

        /** Text that is only read never scrolls its page (e.g. to the last caret). */
        public void scrollRectToVisible(Rectangle r) {
        }

        /**
         * In a vertical box (a rail or a page column) the text gets the full
         * width of its column, so measure the wrapped height at that width.
         * A plain JTextArea reports a size based on its previous width, which
         * can be the whole unwrapped line, and then it is clipped.
         */
        public Dimension getPreferredSize() {
            int width = columnWidth();
            if (width <= 0 || getUI() == null) {
                return super.getPreferredSize();
            }
            Insets in = getInsets();
            javax.swing.text.View root = getUI().getRootView(this);
            root.setSize(Math.max(1, width - in.left - in.right), Integer.MAX_VALUE);
            int height = (int) Math.ceil(root.getPreferredSpan(javax.swing.text.View.Y_AXIS)) + in.top + in.bottom;
            return new Dimension(width, height);
        }

        public Dimension getMinimumSize() {
            return columnWidth() > 0 ? new Dimension(0, getPreferredSize().height) : super.getMinimumSize();
        }

        private int columnWidth() {
            Container parent = getParent();
            if (parent == null || parent.getWidth() <= 0 || !(parent.getLayout() instanceof BoxLayout)
                || ((BoxLayout) parent.getLayout()).getAxis() != BoxLayout.Y_AXIS) {
                return 0;
            }
            Insets p = parent.getInsets();
            return parent.getWidth() - p.left - p.right;
        }

        /** Never taller than its text, so box layouts do not stretch it. */
        public Dimension getMaximumSize() {
            return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
        }
    }

    // ----- panels ------------------------------------------------------------

    public static final int FILL_BG = 0;
    public static final int FILL_PANEL = 1;
    public static final int FILL_RECESSED = 2;
    public static final int FILL_NONE = 3;

    /** Panel painted in a palette colour, optionally rounded with an edge line. */
    public static class Surface extends JPanel {
        private final int fill;
        private final boolean rounded;
        private boolean edge;
        private Palette palette;

        public Surface(LayoutManager layout, int fill, boolean rounded) {
            super(layout);
            this.fill = fill;
            this.rounded = rounded;
            this.edge = rounded;
            setOpaque(!rounded && fill != FILL_NONE);
        }

        public void setEdge(boolean on) { edge = on; repaint(); }
        public void setPalette(Palette p) { palette = p; repaint(); }

        Palette pal() { return palette != null ? palette : P; }

        Color fillColor() {
            Palette p = pal();
            switch (fill) {
                case FILL_PANEL: return p.panel;
                case FILL_RECESSED: return p.recessed;
                case FILL_NONE: return null;
                default: return p.bg;
            }
        }

        public Color getBackground() {
            Color c = fill == FILL_NONE ? null : fillColor();
            return c != null ? c : super.getBackground();
        }

        protected void paintComponent(Graphics graphics) {
            Color c = fillColor();
            if (c == null) {
                return;
            }
            if (!rounded) {
                graphics.setColor(c);
                graphics.fillRect(0, 0, getWidth(), getHeight());
                return;
            }
            Graphics2D g = (Graphics2D) graphics.create();
            smooth(g);
            g.setColor(c);
            g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 2 * RADIUS, 2 * RADIUS);
            if (edge) {
                g.setColor(pal().edge);
                g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 2 * RADIUS, 2 * RADIUS);
            }
            g.dispose();
        }
    }

    // ----- buttons -----------------------------------------------------------

    /**
     * A real JButton drawn in the gold-outlined style. "Primary" buttons (the
     * next useful action) are filled with gold. Hover, pressed, keyboard
     * focus and disabled states are all drawn differently.
     */
    public static class GoldButton extends JButton {
        private float base;
        private boolean primary;
        private Palette palette;
        private Boolean largerOverride;

        public GoldButton(String text) {
            this(text, 15f);
        }

        public GoldButton(String text, float base) {
            super(text);
            this.base = base;
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setMargin(new Insets(8, 16, 8, 16));
            // Enter presses the focused button, as Space already does.
            getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0, false), "pressed");
            getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0, true), "released");
            addFocusListener(new FocusAdapter() {
                public void focusGained(FocusEvent e) { repaint(); }
                public void focusLost(FocusEvent e) { repaint(); }
            });
        }

        public void setPrimary(boolean on) {
            if (primary != on) {
                primary = on;
                repaint();
            }
        }

        public boolean isPrimary() { return primary; }

        /** Draw with another theme's colours (Settings previews only). */
        public void setPalette(Palette p) { palette = p; repaint(); }

        /** Draw at a chosen text size (Settings previews only). */
        public void setLargerOverride(Boolean on) { largerOverride = on; revalidate(); repaint(); }

        Palette pal() { return palette != null ? palette : P; }

        public Font getFont() {
            if (base <= 0) {
                return super.getFont();
            }
            return font(base, Font.BOLD, largerOverride != null ? largerOverride.booleanValue() : larger, false);
        }

        public Dimension getPreferredSize() {
            if (isPreferredSizeSet()) {
                return super.getPreferredSize();
            }
            FontMetrics fm = getFontMetrics(getFont());
            String text = getText() == null ? "" : getText();
            return new Dimension(fm.stringWidth(text) + 34, Math.max(36, fm.getHeight() + 16));
        }

        public Dimension getMinimumSize() {
            if (isMinimumSizeSet()) {
                return super.getMinimumSize();
            }
            Dimension d = getPreferredSize();
            return new Dimension(Math.min(d.width, 80), Math.min(d.height, 32));
        }

        public JToolTip createToolTip() {
            return tooltip(this);
        }

        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            smooth(g);
            Palette p = pal();
            ButtonModel m = getModel();
            boolean enabled = isEnabled();
            boolean pressed = m.isPressed() && m.isArmed();
            Color fill;
            Color edge;
            Color text;
            if (!enabled) {
                fill = p.recessed;
                edge = mix(p.edge, p.recessed, 0.25);
                text = p.disabledText();
            } else if (primary) {
                fill = pressed ? mix(p.gold, Color.BLACK, 0.18) : m.isRollover() ? mix(p.gold, Color.WHITE, 0.15) : p.gold;
                edge = mix(p.gold, Color.WHITE, 0.25);
                text = p.onGold();
            } else {
                fill = pressed ? p.recessed : m.isRollover() ? p.raised : p.panel;
                edge = p.gold;
                text = p.text;
            }
            int w = getWidth();
            int h = getHeight();
            int arc = 2 * RADIUS;
            g.setColor(fill);
            g.fillRoundRect(0, 0, w - 1, h - 1, arc, arc);
            g.setColor(edge);
            g.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);
            if (enabled && isFocusOwner()) {
                g.setStroke(new BasicStroke(2f));
                g.setColor(primary ? p.onGold() : p.focus());
                g.drawRoundRect(2, 2, w - 5, h - 5, arc - 4, arc - 4);
            }
            String label = getText() == null ? "" : getText();
            Font f = getFont();
            FontMetrics fm = g.getFontMetrics(f);
            while (fm.stringWidth(label) > w - 14 && f.getSize2D() > 10) {
                f = f.deriveFont(f.getSize2D() - 0.5f);
                fm = g.getFontMetrics(f);
            }
            g.setFont(f);
            g.setColor(text);
            int x = (w - fm.stringWidth(label)) / 2;
            int y = (h - fm.getHeight()) / 2 + fm.getAscent();
            BasicGraphicsUtils.drawStringUnderlineCharAt(this, g, label, getDisplayedMnemonicIndex(), x, y);
            g.dispose();
        }
    }

    /** Dark tooltip for Tavla Studio components. */
    public static JToolTip tooltip(JComponent owner) {
        JToolTip tip = new JToolTip();
        tip.setComponent(owner);
        tip.setBackground(P.raised);
        tip.setForeground(P.text);
        tip.setFont(plain(13));
        tip.setBorder(new CompoundBorder(new LineBorder(P.gold), new EmptyBorder(4, 8, 4, 8)));
        return tip;
    }

    // ----- check boxes and radio buttons -------------------------------------

    /** Check box / radio mark drawn from the button's state. */
    public static class ChoiceIcon implements Icon {
        private final boolean radio;
        private final int size;

        public ChoiceIcon(boolean radio) {
            this(radio, 18);
        }

        public ChoiceIcon(boolean radio, int size) {
            this.radio = radio;
            this.size = size;
        }

        public int getIconWidth() { return size; }
        public int getIconHeight() { return size; }

        public void paintIcon(Component c, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            smooth(g);
            boolean enabled = c.isEnabled();
            boolean selected = false;
            boolean rollover = false;
            boolean focus = false;
            if (c instanceof AbstractButton) {
                AbstractButton b = (AbstractButton) c;
                selected = b.isSelected();
                rollover = b.getModel().isRollover() || b.getModel().isArmed();
                focus = b.isFocusOwner() && !(c instanceof JMenuItem);
            }
            Palette p = P;
            int s = size - 2;
            Color ring = !enabled ? mix(p.edge, p.recessed, 0.2) : (focus || rollover) ? p.gold : mix(p.edge, p.text2, 0.45);
            g.setColor(enabled ? p.recessed : mix(p.recessed, p.panel, 0.5));
            if (radio) {
                g.fillOval(x + 1, y + 1, s, s);
            } else {
                g.fillRoundRect(x + 1, y + 1, s, s, 6, 6);
            }
            g.setColor(ring);
            g.setStroke(new BasicStroke(focus ? 2f : 1.3f));
            if (radio) {
                g.drawOval(x + 1, y + 1, s, s);
            } else {
                g.drawRoundRect(x + 1, y + 1, s, s, 6, 6);
            }
            if (selected) {
                Color mark = enabled ? p.gold : p.disabledText();
                g.setColor(mark);
                if (radio) {
                    int d = s / 2;
                    g.fillOval(x + 1 + (s - d) / 2, y + 1 + (s - d) / 2, d, d);
                } else {
                    g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g.drawPolyline(new int[]{x + 5, x + 8, x + s - 3},
                        new int[]{y + s / 2 + 1, y + s - 4, y + 5}, 3);
                }
            }
            g.dispose();
        }
    }

    /** Styles a JRadioButton or JCheckBox for the dark pages. */
    public static void styleChoice(AbstractButton b, float base) {
        final boolean radio = b instanceof JRadioButton;
        if (radio) {
            b.setUI(new BasicRadioButtonUI() {
                protected void paintText(Graphics g, AbstractButton button, Rectangle r, String text) {
                    choiceText(g, button, r, text);
                }

                protected void paintFocus(Graphics g, Rectangle t, Dimension d) {
                }
            });
        } else {
            b.setUI(new BasicCheckBoxUI() {
                protected void paintText(Graphics g, AbstractButton button, Rectangle r, String text) {
                    choiceText(g, button, r, text);
                }

                protected void paintFocus(Graphics g, Rectangle t, Dimension d) {
                }
            });
        }
        b.setIcon(new ChoiceIcon(radio));
        b.setOpaque(false);
        b.setFocusPainted(false);
        b.setRolloverEnabled(true);
        b.setIconTextGap(8);
        b.setForeground(P.text);
        b.setFont(plain(base));
    }

    private static void choiceText(Graphics graphics, AbstractButton b, Rectangle r, String text) {
        Graphics2D g = (Graphics2D) graphics;
        smooth(g);
        FontMetrics fm = g.getFontMetrics(b.getFont());
        g.setFont(b.getFont());
        g.setColor(b.isEnabled() ? P.text : P.disabledText());
        int index = b.isEnabled() ? b.getDisplayedMnemonicIndex() : -1;
        BasicGraphicsUtils.drawStringUnderlineCharAt(b, g, text, index, r.x, r.y + fm.getAscent());
    }

    // ----- text field and combo box --------------------------------------------

    public static Border fieldBorder(boolean focused) {
        return new CompoundBorder(new LineBorder(focused ? P.focus() : mix(P.edge, P.gold, 0.35), 1, true),
            new EmptyBorder(6, 8, 6, 8));
    }

    public static void styleField(final JTextField field, float base) {
        field.setFont(plain(base));
        field.setBackground(P.recessed);
        field.setForeground(P.text);
        field.setCaretColor(P.text);
        field.setDisabledTextColor(P.disabledText());
        field.setSelectionColor(mix(P.gold, P.recessed, 0.45));
        field.setSelectedTextColor(P.text);
        field.setBorder(fieldBorder(false));
        field.addFocusListener(new FocusAdapter() {
            public void focusGained(FocusEvent event) { field.setBorder(fieldBorder(true)); }
            public void focusLost(FocusEvent event) { field.setBorder(fieldBorder(false)); }
        });
    }

    /** Dark combo box: dark value area, gold arrow, dark drop-down list. */
    public static void styleCombo(final JComboBox<?> box, float base) {
        box.setUI(new BasicComboBoxUI() {
            protected JButton createArrowButton() {
                JButton arrow = new JButton() {
                    protected void paintComponent(Graphics graphics) {
                        Graphics2D g = (Graphics2D) graphics.create();
                        smooth(g);
                        g.setColor(box.isEnabled() ? P.gold : P.disabledText());
                        g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                        int cx = getWidth() / 2;
                        int cy = getHeight() / 2;
                        g.drawPolyline(new int[]{cx - 5, cx, cx + 5}, new int[]{cy - 2, cy + 3, cy - 2}, 3);
                        g.dispose();
                    }
                };
                arrow.setContentAreaFilled(false);
                arrow.setBorderPainted(false);
                arrow.setFocusable(false);
                arrow.setOpaque(false);
                return arrow;
            }

            protected javax.swing.plaf.basic.ComboPopup createPopup() {
                BasicComboPopup popup = new BasicComboPopup(comboBox);
                popup.setBorder(new LineBorder(P.gold));
                JList<?> list = popup.getList();
                list.setBackground(P.recessed);
                list.setForeground(P.text);
                list.setSelectionBackground(P.raised);
                list.setSelectionForeground(P.text);
                return popup;
            }

            public void paintCurrentValueBackground(Graphics g, Rectangle bounds, boolean hasFocus) {
                g.setColor(P.recessed);
                g.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
            }

            public void paintCurrentValue(Graphics g, Rectangle bounds, boolean hasFocus) {
                @SuppressWarnings("unchecked")
                ListCellRenderer<Object> renderer = (ListCellRenderer<Object>) comboBox.getRenderer();
                Component c = renderer.getListCellRendererComponent(listBox, comboBox.getSelectedItem(), -1, false, false);
                c.setFont(comboBox.getFont());
                c.setForeground(comboBox.isEnabled() ? P.text : P.disabledText());
                c.setBackground(P.recessed);
                currentValuePane.paintComponent(g, c, comboBox, bounds.x, bounds.y, bounds.width, bounds.height, false);
            }
        });
        box.setRenderer(new DefaultListCellRenderer() {
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean selected, boolean focused) {
                super.getListCellRendererComponent(list, value, index, selected, false);
                setBorder(new EmptyBorder(5, 8, 5, 8));
                setOpaque(true);
                setBackground(selected && index >= 0 ? P.raised : P.recessed);
                setForeground(P.text);
                return this;
            }
        });
        box.setFont(plain(base));
        box.setBackground(P.recessed);
        box.setForeground(P.text);
        box.setOpaque(true);
        box.setBorder(new LineBorder(mix(P.edge, P.gold, 0.35), 1, true));
        box.addFocusListener(new FocusAdapter() {
            public void focusGained(FocusEvent event) { box.setBorder(new LineBorder(P.focus(), 1, true)); }
            public void focusLost(FocusEvent event) { box.setBorder(new LineBorder(mix(P.edge, P.gold, 0.35), 1, true)); }
        });
    }

    // ----- slider --------------------------------------------------------------

    /** 0-255 slider with a coloured fill, used for the RGB highlight editor. */
    public static JSlider slider(int value, final Color channel) {
        final JSlider s = new JSlider(0, 255, value);
        s.setOpaque(false);
        s.setUI(new BasicSliderUI(s) {
            protected Dimension getThumbSize() {
                return new Dimension(18, 18);
            }

            public void paintTrack(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                smooth(g);
                Rectangle t = trackRect;
                int cy = t.y + t.height / 2;
                g.setColor(P.recessed);
                g.fillRoundRect(t.x, cy - 4, t.width, 8, 8, 8);
                int fillTo = thumbRect.x + thumbRect.width / 2;
                g.setColor(slider.isEnabled() ? channel : P.disabledText());
                g.fillRoundRect(t.x, cy - 4, Math.max(8, fillTo - t.x), 8, 8, 8);
                g.setColor(P.edge);
                g.drawRoundRect(t.x, cy - 4, t.width, 8, 8, 8);
                g.dispose();
            }

            public void paintThumb(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                smooth(g);
                Rectangle r = thumbRect;
                g.setColor(P.text);
                g.fillOval(r.x + 1, r.y + 1, r.width - 2, r.height - 2);
                g.setStroke(new BasicStroke(slider.isFocusOwner() ? 3f : 2f));
                g.setColor(slider.isFocusOwner() ? P.focus() : P.gold);
                g.drawOval(r.x + 1, r.y + 1, r.width - 3, r.height - 3);
                g.dispose();
            }

            public void paintFocus(Graphics g) {
            }
        });
        s.addFocusListener(new FocusAdapter() {
            public void focusGained(FocusEvent e) { s.repaint(); }
            public void focusLost(FocusEvent e) { s.repaint(); }
        });
        return s;
    }

    // ----- scrolling ---------------------------------------------------------------

    /** Scroll pane without a light frame, viewport or arrows. */
    public static JScrollPane scroll(JComponent view) {
        JScrollPane scroll = new JScrollPane(view, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
            ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setViewportBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        JScrollBar bar = scroll.getVerticalScrollBar();
        bar.setUI(new DarkScrollBarUI());
        bar.setOpaque(false);
        bar.setPreferredSize(new Dimension(10, 10));
        bar.setUnitIncrement(18);
        return scroll;
    }

    static class DarkScrollBarUI extends BasicScrollBarUI {
        protected JButton createDecreaseButton(int orientation) { return zeroButton(); }
        protected JButton createIncreaseButton(int orientation) { return zeroButton(); }

        private JButton zeroButton() {
            JButton b = new JButton();
            b.setPreferredSize(new Dimension(0, 0));
            b.setMinimumSize(new Dimension(0, 0));
            b.setMaximumSize(new Dimension(0, 0));
            return b;
        }

        protected void paintTrack(Graphics g, JComponent c, Rectangle r) {
        }

        protected void paintThumb(Graphics graphics, JComponent c, Rectangle r) {
            if (r.isEmpty() || !scrollbar.isEnabled()) {
                return;
            }
            Graphics2D g = (Graphics2D) graphics.create();
            smooth(g);
            g.setColor(isThumbRollover() || isDragging ? mix(P.edge, P.gold, 0.5) : P.edge);
            g.fillRoundRect(r.x + 2, r.y + 2, r.width - 4, r.height - 4, 6, 6);
            g.dispose();
        }
    }

    /**
     * Marks a component and everything inside it for a new layout. revalidate()
     * alone keeps the cached sizes of the children, which is wrong after the
     * text size changes.
     */
    public static void invalidateTree(Component c) {
        c.invalidate();
        if (c instanceof Container) {
            Component[] children = ((Container) c).getComponents();
            for (int i = 0; i < children.length; i++) {
                invalidateTree(children[i]);
            }
        }
    }

    /** Panel that keeps its width equal to the scroll viewport so text wraps. */
    public static class ScrollBody extends JPanel implements Scrollable {
        public ScrollBody(LayoutManager layout) {
            super(layout);
            setOpaque(false);
        }

        public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 18; }
        public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return Math.max(18, r.height - 40); }
        public boolean getScrollableTracksViewportWidth() { return true; }

        /** Keeps its preferred height, so box layouts never spread short pages out. */
        public boolean getScrollableTracksViewportHeight() { return false; }
    }

    // ----- menus -----------------------------------------------------------------

    /** Dark menu bar, menus, items, check marks and separators. */
    public static void styleMenuBar(JMenuBar bar) {
        bar.setUI(new BasicMenuBarUI());
        bar.setOpaque(true);
        bar.setBackground(P.bg);
        bar.setBorder(new CompoundBorder(new MatteBorder(0, 0, 1, 0, P.edge), new EmptyBorder(2, 6, 2, 6)));
        for (int i = 0; i < bar.getMenuCount(); i++) {
            JMenu menu = bar.getMenu(i);
            styleMenuItem(menu, true);
            JPopupMenu popup = menu.getPopupMenu();
            popup.setBackground(P.panel);
            popup.setBorder(new CompoundBorder(new LineBorder(P.gold), new EmptyBorder(4, 0, 4, 0)));
            Component[] items = menu.getMenuComponents();
            for (int j = 0; j < items.length; j++) {
                if (items[j] instanceof JMenuItem) {
                    styleMenuItem((JMenuItem) items[j], false);
                } else if (items[j] instanceof JSeparator) {
                    items[j].setForeground(P.edge);
                    items[j].setBackground(P.panel);
                }
            }
        }
    }

    private static void styleMenuItem(JMenuItem item, final boolean top) {
        if (item instanceof JMenu) {
            item.setUI(new BasicMenuUI() {
                protected void installDefaults() {
                    super.installDefaults();
                    selectionBackground = P.raised;
                    selectionForeground = P.text;
                    disabledForeground = P.disabledText();
                    acceleratorForeground = P.text2;
                    acceleratorSelectionForeground = P.text;
                }
            });
        } else if (item instanceof JCheckBoxMenuItem) {
            item.setUI(new BasicCheckBoxMenuItemUI() {
                protected void installDefaults() {
                    super.installDefaults();
                    selectionBackground = P.raised;
                    selectionForeground = P.text;
                    disabledForeground = P.disabledText();
                    acceleratorForeground = P.text2;
                    acceleratorSelectionForeground = P.text;
                    checkIcon = new ChoiceIcon(false, 16);
                }
            });
        } else if (item instanceof JRadioButtonMenuItem) {
            item.setUI(new BasicRadioButtonMenuItemUI() {
                protected void installDefaults() {
                    super.installDefaults();
                    selectionBackground = P.raised;
                    selectionForeground = P.text;
                    disabledForeground = P.disabledText();
                    acceleratorForeground = P.text2;
                    acceleratorSelectionForeground = P.text;
                    checkIcon = new ChoiceIcon(true, 16);
                }
            });
        } else {
            item.setUI(new BasicMenuItemUI() {
                protected void installDefaults() {
                    super.installDefaults();
                    selectionBackground = P.raised;
                    selectionForeground = P.text;
                    disabledForeground = P.disabledText();
                    acceleratorForeground = P.text2;
                    acceleratorSelectionForeground = P.text;
                }
            });
        }
        item.setOpaque(true);
        item.setBackground(top ? P.bg : P.panel);
        item.setForeground(P.text);
        item.setFont(top ? plain(14) : plain(14));
        item.setBorder(new EmptyBorder(top ? 4 : 6, top ? 10 : 10, top ? 4 : 6, 12));
    }

    // ----- pages -----------------------------------------------------------------

    /**
     * A full in-window page: header with title, subtitle and Back on the
     * right, a flexible middle and an optional fixed footer.
     */
    public static JPanel page(String title, String subtitle, JComponent back, JComponent body, JComponent footer) {
        Surface page = new Surface(new BorderLayout(), FILL_BG, false);
        JPanel header = new JPanel(new BorderLayout(16, 0));
        header.setOpaque(false);
        header.setBorder(new EmptyBorder(22, 32, 14, 32));
        JPanel titles = new JPanel();
        titles.setOpaque(false);
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
        Label heading = new Label(title, 30, Font.BOLD, TEXT, true);
        heading.setIcon(new MainMenuPanel.Emblem(34));
        heading.setIconTextGap(12);
        titles.add(heading);
        if (subtitle != null) {
            titles.add(Box.createVerticalStrut(4));
            Label sub = new Label(subtitle, 15, Font.PLAIN, GOLD);
            sub.setBorder(new EmptyBorder(0, 46, 0, 0));
            titles.add(sub);
        }
        header.add(titles, BorderLayout.CENTER);
        if (back != null) {
            JPanel holder = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
            holder.setOpaque(false);
            holder.add(back);
            header.add(holder, BorderLayout.EAST);
        }
        page.add(header, BorderLayout.NORTH);
        JPanel middle = new JPanel(new BorderLayout());
        middle.setOpaque(false);
        middle.setBorder(new EmptyBorder(0, 32, footer == null ? 22 : 0, 32));
        middle.add(body, BorderLayout.CENTER);
        page.add(middle, BorderLayout.CENTER);
        if (footer != null) {
            Surface foot = new Surface(new BorderLayout(), FILL_BG, false);
            foot.setBorder(new CompoundBorder(new MatteBorder(1, 0, 0, 0, P.edge), new EmptyBorder(12, 32, 16, 32)));
            foot.add(footer, BorderLayout.CENTER);
            page.add(foot, BorderLayout.SOUTH);
        }
        return page;
    }

    // ----- dialogs -----------------------------------------------------------------

    /**
     * Compact dark replacement for JOptionPane: heading, short explanation and
     * themed buttons. Returns the chosen option, or cancelIndex for Escape and
     * the window's close button.
     */
    public static int ask(Component parent, String title, String heading, String message,
                          String[] options, int primaryIndex, final int cancelIndex) {
        Window owner = parent == null ? null
            : parent instanceof Window ? (Window) parent : SwingUtilities.getWindowAncestor(parent);
        final JDialog dialog = new JDialog(owner, title, Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        final int[] result = {cancelIndex};
        Surface content = new Surface(new BorderLayout(0, 14), FILL_BG, false);
        content.setBorder(new CompoundBorder(new MatteBorder(3, 0, 0, 0, P.gold), new EmptyBorder(20, 24, 18, 24)));
        JPanel text = new JPanel();
        text.setOpaque(false);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        Label head = new Label(heading, 20, Font.BOLD, TEXT);
        head.setAlignmentX(Component.LEFT_ALIGNMENT);
        text.add(head);
        if (message != null && message.length() > 0) {
            text.add(Box.createVerticalStrut(8));
            Paragraph body = new Paragraph(message, 15, Font.PLAIN, TEXT2);
            body.setSize(new Dimension(400, 10));
            body.setPreferredSize(new Dimension(400, body.getPreferredSize().height));
            text.add(body);
        }
        content.add(text, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.setOpaque(false);
        GoldButton first = null;
        for (int i = 0; i < options.length; i++) {
            final int index = i;
            GoldButton b = new GoldButton(options[i], 15);
            b.setPrimary(i == primaryIndex);
            b.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    result[0] = index;
                    dialog.dispose();
                }
            });
            buttons.add(b);
            if (i == primaryIndex) {
                first = b;
            }
        }
        content.add(buttons, BorderLayout.SOUTH);
        dialog.getRootPane().registerKeyboardAction(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                result[0] = cancelIndex;
                dialog.dispose();
            }
        }, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.setContentPane(content);
        dialog.getRootPane().setBorder(new LineBorder(P.edge));
        dialog.pack();
        dialog.setResizable(false);
        dialog.setLocationRelativeTo(owner);
        if (first != null) {
            final GoldButton focus = first;
            dialog.addWindowListener(new WindowAdapter() {
                public void windowOpened(WindowEvent e) { focus.requestFocusInWindow(); }
            });
        }
        dialog.setVisible(true);
        return result[0];
    }

    // ----- layout helper ---------------------------------------------------------

    /**
     * Lays its children out in equal columns and wraps to more rows when the
     * width is small (used for the five theme cards).
     */
    public static class Columns extends JPanel {
        private final int minWidth;
        private final int gap;
        private final double aspect;
        private final int extraHeight;
        private int lastColumns = -1;

        public Columns(int minWidth, int gap, double aspect, int extraHeight) {
            super(null);
            this.minWidth = minWidth;
            this.gap = gap;
            this.aspect = aspect;
            this.extraHeight = extraHeight;
            setOpaque(false);
            setAlignmentX(LEFT_ALIGNMENT);
            addComponentListener(new ComponentAdapter() {
                public void componentResized(ComponentEvent e) {
                    if (columns(getWidth()) != lastColumns) {
                        revalidate();
                    }
                }
            });
        }

        private int columns(int width) {
            int n = getComponentCount();
            if (n == 0 || width <= 0) {
                return Math.max(1, n);
            }
            return Math.max(1, Math.min(n, (width + gap) / (minWidth + gap)));
        }

        private int cellWidth(int width, int cols) {
            return (width - (cols - 1) * gap) / cols;
        }

        private int cellHeight(int cellWidth) {
            return (int) Math.round(cellWidth * aspect) + extraHeight;
        }

        private int width() {
            int w = getWidth();
            if (w <= 0 && getParent() != null) {
                w = getParent().getWidth();
            }
            return w > 0 ? w : getComponentCount() * (minWidth + gap);
        }

        public Dimension getPreferredSize() {
            int w = width();
            int cols = columns(w);
            int rows = (getComponentCount() + cols - 1) / cols;
            int cw = cellWidth(w, cols);
            return new Dimension(minWidth, rows * cellHeight(cw) + (rows - 1) * gap);
        }

        public Dimension getMaximumSize() {
            return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
        }

        public void doLayout() {
            int w = getWidth();
            int cols = columns(w);
            lastColumns = cols;
            int cw = cellWidth(w, cols);
            int ch = cellHeight(cw);
            for (int i = 0; i < getComponentCount(); i++) {
                int col = i % cols;
                int row = i / cols;
                getComponent(i).setBounds(col * (cw + gap), row * (ch + gap), cw, ch);
            }
        }
    }
}
