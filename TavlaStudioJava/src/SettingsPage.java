import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import java.awt.*;
import java.awt.event.*;

/**
 * Full-window Settings page with four tabs (Appearance, Highlights,
 * Gameplay, Display & Accessibility) built from a row of tab buttons and a
 * CardLayout.
 *
 * Opening the page copies the applied preferences into a Draft. Every tab
 * edits that one draft and only shows previews; nothing in the game changes
 * until Apply. Cancel throws the draft away. Back or Escape with unsaved
 * changes asks Apply / Discard / Stay.
 */
public class SettingsPage extends JPanel {
    public static final int APPEARANCE = 0;
    public static final int HIGHLIGHTS = 1;
    public static final int GAMEPLAY = 2;
    public static final int DISPLAY = 3;
    private static final String[] TAB_NAMES = {"Appearance", "Highlights", "Gameplay", "Display & Accessibility"};

    /** The values of every setting, as plain fields. */
    public static class Draft {
        public int theme;
        public Color[] accents;
        public boolean hints;
        public boolean animation;
        public boolean larger;

        public Draft copy() {
            Draft d = new Draft();
            d.theme = theme;
            d.accents = accents.clone();
            d.hints = hints;
            d.animation = animation;
            d.larger = larger;
            return d;
        }

        public boolean sameAs(Draft o) {
            if (theme != o.theme || hints != o.hints || animation != o.animation || larger != o.larger) {
                return false;
            }
            for (int i = 0; i < accents.length; i++) {
                if (!accents[i].equals(o.accents[i])) {
                    return false;
                }
            }
            return true;
        }
    }

    /** What the page needs from the window (implemented by GameFrame). */
    public interface Host {
        /** Applies and saves the draft; returns null when saved, else an error text. */
        String apply(Draft draft);
        Draft applied();
        Draft defaults();
        /** Leaves the page (back to the game or to the main menu). */
        void leave();
    }

    private final Host host;
    private final Theme[] themes;
    private Draft draft;
    private int tab;

    private final JPanel cards = new JPanel(new CardLayout());
    private final TabButton[] tabButtons = new TabButton[TAB_NAMES.length];
    private final Ui.Label message = new Ui.Label(" ", 14, Font.PLAIN, Ui.TEXT2);
    private final Ui.GoldButton applyButton = new Ui.GoldButton("Apply");
    private final Ui.GoldButton cancelButton = new Ui.GoldButton("Cancel");
    private final Ui.GoldButton defaultsButton = new Ui.GoldButton("Restore Defaults");
    private final Ui.GoldButton backButton;

    // controls that show the draft
    private ThemeCard[] themeCards;
    private BoardPreview appearancePreview;
    private BoardPreview highlightPreview;
    private PlayerCard samplePlayer;
    private Ui.GoldButton sampleRoll;
    private Ui.GoldButton sampleUndo;
    private Ui.Surface sampleArea;
    private Ui.Label previewTitle;
    private Ui.Label highlightTitle;
    private JSlider red;
    private JSlider green;
    private JSlider blue;
    private final Ui.Label[] sliderValues = new Ui.Label[3];
    private Swatch swatch;
    private JCheckBox hintBox;
    private JCheckBox animationBox;
    private JCheckBox largerBox;
    private PlayerCard largerSample;
    private Ui.GoldButton largerButton;
    private Ui.Paragraph largerText;
    private boolean syncing;

    public SettingsPage(Host host, Theme[] themes, int startTab, String backLabel) {
        super(new BorderLayout());
        this.host = host;
        this.themes = themes;
        this.draft = host.applied().copy();
        setOpaque(false);
        backButton = new Ui.GoldButton(backLabel);
        backButton.setMnemonic(KeyEvent.VK_B);
        backButton.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { requestBack(); }
        });

        JPanel body = new JPanel(new BorderLayout(0, 12));
        body.setOpaque(false);
        body.add(createTabRow(), BorderLayout.NORTH);
        cards.setOpaque(false);
        cards.add(Ui.scroll(createAppearanceTab()), TAB_NAMES[APPEARANCE]);
        cards.add(Ui.scroll(createHighlightsTab()), TAB_NAMES[HIGHLIGHTS]);
        cards.add(Ui.scroll(createGameplayTab()), TAB_NAMES[GAMEPLAY]);
        cards.add(Ui.scroll(createDisplayTab()), TAB_NAMES[DISPLAY]);
        body.add(cards, BorderLayout.CENTER);

        add(Ui.page("Settings", "Changes are previewed here and take effect when you press Apply.",
            backButton, body, createFooter()), BorderLayout.CENTER);

        // Escape behaves like Back
        getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "settingsBack");
        getActionMap().put("settingsBack", new AbstractAction() {
            public void actionPerformed(ActionEvent e) { requestBack(); }
        });
        showTab(startTab);
        showDraft();
    }

    // ----- structure ------------------------------------------------------------

    private JComponent createTabRow() {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0)) {
            protected void paintComponent(Graphics g) {
                g.setColor(Ui.P.edge);
                g.fillRect(0, getHeight() - 1, getWidth(), 1);
            }
        };
        row.setOpaque(false);
        for (int i = 0; i < TAB_NAMES.length; i++) {
            final int index = i;
            tabButtons[i] = new TabButton(TAB_NAMES[i]);
            tabButtons[i].addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) { showTab(index); }
            });
            row.add(tabButtons[i]);
        }
        // Left/Right arrows move between the tabs
        row.getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke(KeyEvent.VK_RIGHT, 0), "nextTab");
        row.getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, 0), "previousTab");
        row.getActionMap().put("nextTab", new AbstractAction() {
            public void actionPerformed(ActionEvent e) {
                showTab((tab + 1) % TAB_NAMES.length);
                tabButtons[tab].requestFocusInWindow();
            }
        });
        row.getActionMap().put("previousTab", new AbstractAction() {
            public void actionPerformed(ActionEvent e) {
                showTab((tab + TAB_NAMES.length - 1) % TAB_NAMES.length);
                tabButtons[tab].requestFocusInWindow();
            }
        });
        return row;
    }

    private JComponent createFooter() {
        JPanel footer = new JPanel(new BorderLayout(12, 0));
        footer.setOpaque(false);
        footer.add(message, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        buttons.setOpaque(false);
        defaultsButton.setMnemonic(KeyEvent.VK_R);
        cancelButton.setMnemonic(KeyEvent.VK_C);
        applyButton.setMnemonic(KeyEvent.VK_A);
        buttons.add(defaultsButton);
        buttons.add(cancelButton);
        buttons.add(applyButton);
        footer.add(buttons, BorderLayout.EAST);
        defaultsButton.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                draft = host.defaults().copy();
                showDraft();
                setMessage("Defaults restored in the preview. Press Apply to use them.", Ui.TEXT2);
            }
        });
        cancelButton.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                draft = host.applied().copy();
                host.leave();
            }
        });
        applyButton.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { applyDraft(); }
        });
        return footer;
    }

    public void showTab(int index) {
        tab = index;
        ((CardLayout) cards.getLayout()).show(cards, TAB_NAMES[index]);
        boolean tabFocused = false;
        for (int i = 0; i < tabButtons.length; i++) {
            tabFocused |= tabButtons[i].isFocusOwner();
            tabButtons[i].repaint();
        }
        if (tabFocused) {
            // keyboard focus follows the selected tab (its ring marks the open tab)
            tabButtons[index].requestFocusInWindow();
        }
    }

    public int getTab() { return tab; }
    public Draft getDraft() { return draft; }
    public JComponent initialFocus() { return tabButtons[tab]; }
    public JButton getApplyButton() { return applyButton; }
    public JButton getCancelButton() { return cancelButton; }
    public JButton getDefaultsButton() { return defaultsButton; }
    public JButton getBackButton() { return backButton; }
    public JButton getTabButton(int index) { return tabButtons[index]; }
    public JButton getThemeCard(int index) { return themeCards[index]; }
    public JSlider getSlider(int channel) { return channel == 0 ? red : channel == 1 ? green : blue; }
    public JCheckBox getHintBox() { return hintBox; }
    public JCheckBox getAnimationBox() { return animationBox; }
    public JCheckBox getLargerBox() { return largerBox; }
    public String getMessage() { return message.getText(); }
    public Color getPreviewAccent() { return highlightPreview.getAccent(); }

    public boolean isDirty() {
        return !draft.sameAs(host.applied());
    }

    // ----- actions ----------------------------------------------------------------

    private void applyDraft() {
        String error = host.apply(draft.copy());
        draft = host.applied().copy();
        showDraft();
        if (error == null) {
            setMessage("Settings applied and saved.", Ui.GOLD);
        } else {
            setMessage("Applied for this session, but not saved: " + error, Ui.TEXT);
        }
        repaintAll();
    }

    /** Back / Escape: asks first when there are unsaved changes. */
    public void requestBack() {
        if (!isDirty()) {
            host.leave();
            return;
        }
        int choice = Ui.ask(this, "Unsaved changes", "Apply your changes?",
            "You changed settings on this page. Apply them, discard them, or stay here.",
            new String[]{"Apply", "Discard", "Stay"}, 0, 2);
        if (choice == 0) {
            String error = host.apply(draft.copy());
            if (error != null) {
                draft = host.applied().copy();
                showDraft();
                setMessage("Applied for this session, but not saved: " + error, Ui.TEXT);
                return;
            }
            host.leave();
        } else if (choice == 1) {
            host.leave();
        }
    }

    private void setMessage(String text, int role) {
        message.setText(text);
        message.setColorRole(role);
    }

    private void changed() {
        showDraft();
        setMessage(isDirty() ? "Unsaved changes: Apply to use them, Cancel to discard." : " ", Ui.TEXT2);
    }

    /** Shows the draft in every control and preview of every tab. */
    private void showDraft() {
        syncing = true;
        Theme preview = previewTheme();
        Ui.Palette palette = Ui.palette(draft.theme);
        for (int i = 0; i < themeCards.length; i++) {
            themeCards[i].repaint();
        }
        appearancePreview.setTheme(preview, preview.accent);
        highlightPreview.setTheme(preview, preview.accent);
        previewTitle.setText("Preview: " + themes[draft.theme].name);
        highlightTitle.setText("Highlight colour for " + themes[draft.theme].name);
        samplePlayer.setTheme(preview);
        samplePlayer.setPreviewStyle(palette, Boolean.valueOf(draft.larger));
        sampleRoll.setPalette(palette);
        sampleUndo.setPalette(palette);
        sampleArea.setPalette(palette);
        Color c = draft.accents[draft.theme];
        red.setValue(c.getRed());
        green.setValue(c.getGreen());
        blue.setValue(c.getBlue());
        sliderValues[0].setText(String.valueOf(c.getRed()));
        sliderValues[1].setText(String.valueOf(c.getGreen()));
        sliderValues[2].setText(String.valueOf(c.getBlue()));
        swatch.repaint();
        hintBox.setSelected(draft.hints);
        animationBox.setSelected(draft.animation);
        largerBox.setSelected(draft.larger);
        largerSample.setPreviewStyle(null, Boolean.valueOf(draft.larger));
        largerButton.setLargerOverride(Boolean.valueOf(draft.larger));
        largerText.setFont(Ui.font(15, Font.PLAIN, draft.larger, false));
        largerText.setForeground(Ui.P.text2);
        applyButton.setEnabled(isDirty());
        applyButton.setPrimary(isDirty());
        syncing = false;
        revalidate();
        repaint();
    }

    private void repaintAll() {
        revalidate();
        repaint();
    }

    /** A fresh Theme for the draft's theme with the draft's highlight colour. */
    private Theme previewTheme() {
        Theme t = new Theme(draft.theme);
        t.accent = draft.accents[draft.theme];
        return t;
    }

    // ----- Appearance ---------------------------------------------------------------

    private JComponent createAppearanceTab() {
        Ui.ScrollBody page = column();
        page.add(sectionTitle("Board theme"));
        page.add(note("Choose a theme to preview it. Apply makes it the board and window theme."));
        page.add(Box.createVerticalStrut(12));
        Ui.Columns grid = new Ui.Columns(168, 14, 0.62, 56);
        themeCards = new ThemeCard[themes.length];
        for (int i = 0; i < themes.length; i++) {
            final int index = i;
            themeCards[i] = new ThemeCard(i);
            themeCards[i].addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    draft.theme = index;
                    changed();
                }
            });
            grid.add(themeCards[i]);
        }
        page.add(grid);
        page.add(Box.createVerticalStrut(20));
        previewTitle = sectionTitle("Preview");
        page.add(previewTitle);
        page.add(note("A sample position: the checker on point 8 is selected and points 5 and 7 are legal for a 3-1."));
        page.add(Box.createVerticalStrut(10));

        JPanel row = new JPanel(new BorderLayout(16, 0));
        row.setOpaque(false);
        row.setAlignmentX(LEFT_ALIGNMENT);
        appearancePreview = new BoardPreview(BoardPreview.DETAILED, themes[0], themes[0].accent);
        appearancePreview.setPreferredSize(new Dimension(520, 380));
        appearancePreview.setMinimumSize(new Dimension(360, 220));
        row.add(appearancePreview, BorderLayout.CENTER);

        sampleArea = new Ui.Surface(null, Ui.FILL_BG, true);
        sampleArea.setLayout(new BoxLayout(sampleArea, BoxLayout.Y_AXIS));
        sampleArea.setBorder(new EmptyBorder(12, 12, 12, 12));
        sampleArea.setPreferredSize(new Dimension(220, 380));
        samplePlayer = new PlayerCard(GameState.WHITE, themes[0]);
        samplePlayer.update("Ayse", "White", "Your turn", true, 167, 0, 0);
        sampleArea.add(samplePlayer);
        sampleArea.add(Box.createVerticalStrut(12));
        sampleRoll = new Ui.GoldButton("Roll");
        sampleRoll.setPrimary(true);
        sampleUndo = new Ui.GoldButton("Undo");
        JButton[] samples = {sampleRoll, sampleUndo};
        for (int i = 0; i < samples.length; i++) {
            samples[i].setFocusable(false);
            samples[i].setAlignmentX(LEFT_ALIGNMENT);
            samples[i].setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
            samples[i].setToolTipText("Sample only");
            sampleArea.add(samples[i]);
            sampleArea.add(Box.createVerticalStrut(8));
        }
        sampleArea.add(Box.createVerticalGlue());
        row.add(sampleArea, BorderLayout.EAST);
        page.add(row);
        return page;
    }

    /** One selectable theme: miniature board, name and Default / Applied / Preview tags. */
    private class ThemeCard extends JButton {
        private final int index;

        ThemeCard(int index) {
            super(themes[index].name);
            this.index = index;
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            addFocusListener(new FocusAdapter() {
                public void focusGained(FocusEvent e) { repaint(); }
                public void focusLost(FocusEvent e) { repaint(); }
            });
        }

        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            Ui.smooth(g);
            Ui.Palette p = Ui.P;
            int w = getWidth();
            int h = getHeight();
            boolean chosen = draft.theme == index;
            boolean applied = host.applied().theme == index;
            g.setColor(getModel().isRollover() ? p.raised : p.panel);
            g.fillRoundRect(0, 0, w - 1, h - 1, 16, 16);
            if (chosen) {
                g.setColor(p.gold);
                g.setStroke(new BasicStroke(3f));
                g.drawRoundRect(1, 1, w - 3, h - 3, 14, 14);
            } else {
                g.setColor(applied ? p.text2 : p.edge);
                g.setStroke(new BasicStroke(applied ? 1.5f : 1f));
                g.drawRoundRect(0, 0, w - 1, h - 1, 16, 16);
            }
            if (isFocusOwner()) {
                g.setColor(p.focus());
                g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[]{4, 3}, 0));
                g.drawRoundRect(5, 5, w - 11, h - 11, 10, 10);
            }
            Theme t = new Theme(index);
            t.accent = draft.accents[index];
            int boardH = h - 64;
            BoardPreview.paintMini(g, t, t.accent, 10, 10, w - 20, boardH);
            g.setFont(Ui.bold(14));
            FontMetrics fm = g.getFontMetrics();
            g.setColor(p.text);
            String name = themes[index].name;
            while (fm.stringWidth(name) > w - 20 && name.length() > 3) {
                name = name.substring(0, name.length() - 2);
            }
            g.drawString(name, 10, 10 + boardH + 8 + fm.getAscent());
            int tx = 10;
            int ty = 10 + boardH + 10 + fm.getHeight();
            if (chosen) {
                tx = tag(g, "Preview", tx, ty, p.gold, p.onGold());
            }
            if (applied) {
                tx = tag(g, "Applied", tx, ty, p.raised, p.text);
            }
            if (index == 0) {
                tag(g, "Default", tx, ty, p.recessed, p.text2);
            }
            g.dispose();
        }

        private int tag(Graphics2D g, String text, int x, int y, Color fill, Color color) {
            g.setFont(Ui.bold(11));
            FontMetrics fm = g.getFontMetrics();
            int w = fm.stringWidth(text) + 12;
            g.setColor(fill);
            g.fillRoundRect(x, y, w, fm.getHeight() + 2, 8, 8);
            g.setColor(Ui.P.edge);
            g.drawRoundRect(x, y, w, fm.getHeight() + 2, 8, 8);
            g.setColor(color);
            g.drawString(text, x + 6, y + 1 + fm.getAscent());
            return x + w + 6;
        }
    }

    // ----- Highlights ---------------------------------------------------------------

    private JComponent createHighlightsTab() {
        Ui.ScrollBody page = column();
        highlightTitle = sectionTitle("Highlight colour");
        page.add(highlightTitle);
        page.add(note("Used for the selected checker, legal destinations and hint rings on the board."));
        page.add(Box.createVerticalStrut(14));

        JPanel top = new JPanel(new BorderLayout(20, 0));
        top.setOpaque(false);
        top.setAlignmentX(LEFT_ALIGNMENT);
        JPanel sliders = new JPanel(new GridBagLayout());
        sliders.setOpaque(false);
        red = Ui.slider(0, new Color(0xD8, 0x4A, 0x3A));
        green = Ui.slider(0, new Color(0x4F, 0xB0, 0x5A));
        blue = Ui.slider(0, new Color(0x4A, 0x7F, 0xD8));
        JSlider[] all = {red, green, blue};
        String[] names = {"Red", "Green", "Blue"};
        ChangeListener listener = new ChangeListener() {
            public void stateChanged(ChangeEvent e) {
                if (syncing) {
                    return;
                }
                draft.accents[draft.theme] = new Color(red.getValue(), green.getValue(), blue.getValue());
                changed();
            }
        };
        for (int i = 0; i < 3; i++) {
            GridBagConstraints c = new GridBagConstraints();
            c.gridy = i;
            c.insets = new Insets(6, 0, 6, 12);
            c.anchor = GridBagConstraints.WEST;
            Ui.Label name = new Ui.Label(names[i], 15, Font.BOLD, Ui.TEXT);
            name.setLabelFor(all[i]);
            name.setDisplayedMnemonic(names[i].charAt(0));
            sliders.add(name, c);
            c.gridx = 1;
            c.weightx = 1;
            c.fill = GridBagConstraints.HORIZONTAL;
            all[i].getAccessibleContext().setAccessibleName(names[i] + " (0 to 255)");
            all[i].addChangeListener(listener);
            sliders.add(all[i], c);
            c.gridx = 2;
            c.weightx = 0;
            c.fill = GridBagConstraints.NONE;
            c.anchor = GridBagConstraints.EAST;
            sliderValues[i] = new Ui.Label("0", 15, Font.BOLD, Ui.TEXT);
            sliderValues[i].setHorizontalAlignment(SwingConstants.RIGHT);
            sliderValues[i].setPreferredSize(new Dimension(42, 24));
            sliders.add(sliderValues[i], c);
        }
        top.add(sliders, BorderLayout.CENTER);
        swatch = new Swatch();
        top.add(swatch, BorderLayout.EAST);
        page.add(top);
        page.add(Box.createVerticalStrut(10));

        Ui.GoldButton reset = new Ui.GoldButton("Reset to Theme Color");
        reset.setAlignmentX(LEFT_ALIGNMENT);
        reset.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                draft.accents[draft.theme] = themes[draft.theme].defaultAccent;
                changed();
            }
        });
        page.add(reset);
        page.add(Box.createVerticalStrut(18));
        page.add(sectionTitle("Example"));
        page.add(note("Selection ring on point 8; destination markers on points 5 and 7."));
        page.add(Box.createVerticalStrut(10));
        highlightPreview = new BoardPreview(BoardPreview.DETAILED, themes[0], themes[0].accent);
        highlightPreview.setPreferredSize(new Dimension(560, 350));
        highlightPreview.setMaximumSize(new Dimension(560, 350));
        highlightPreview.setAlignmentX(LEFT_ALIGNMENT);
        page.add(highlightPreview);
        return page;
    }

    /** Colour sample with its RGB and hex values. */
    private class Swatch extends JComponent {
        public Dimension getPreferredSize() { return new Dimension(170, 120); }

        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            Ui.smooth(g);
            Color c = draft.accents[draft.theme];
            g.setColor(Ui.P.panel);
            g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
            g.setColor(Ui.P.edge);
            g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
            g.setColor(c);
            g.fillRoundRect(12, 12, getWidth() - 24, getHeight() - 52, 10, 10);
            g.setColor(Ui.P.text);
            g.setFont(Ui.bold(14));
            String hex = String.format("#%02X%02X%02X", c.getRed(), c.getGreen(), c.getBlue());
            g.drawString(hex, 12, getHeight() - 22);
            g.setFont(Ui.plain(12));
            g.setColor(Ui.P.text2);
            boolean isDefault = c.equals(themes[draft.theme].defaultAccent);
            g.drawString(isDefault ? "Theme colour" : "Custom colour", 12, getHeight() - 8);
            g.dispose();
        }
    }

    // ----- Gameplay -----------------------------------------------------------------

    private JComponent createGameplayTab() {
        Ui.ScrollBody page = column();
        page.add(sectionTitle("Gameplay"));
        page.add(Box.createVerticalStrut(10));
        hintBox = new JCheckBox("Hint markers");
        hintBox.setMnemonic(KeyEvent.VK_H);
        page.add(option(hintBox, "Rings the checkers you can move and marks the legal destinations of the "
            + "selected checker while you play."));
        page.add(Box.createVerticalStrut(14));
        animationBox = new JCheckBox("Animation");
        animationBox.setMnemonic(KeyEvent.VK_N);
        page.add(option(animationBox, "Slides each checker to its new point. Turn it off for instant moves."));
        page.add(Box.createVerticalStrut(22));
        page.add(note("Player mode, side, computer difficulty and the classroom 3-1 demonstration are chosen "
            + "under New Game, so a running match is never changed from here."));
        ItemListener listener = new ItemListener() {
            public void itemStateChanged(ItemEvent e) {
                if (syncing) {
                    return;
                }
                draft.hints = hintBox.isSelected();
                draft.animation = animationBox.isSelected();
                changed();
            }
        };
        hintBox.addItemListener(listener);
        animationBox.addItemListener(listener);
        return page;
    }

    // ----- Display -----------------------------------------------------------------

    private JComponent createDisplayTab() {
        Ui.ScrollBody page = column();
        page.add(sectionTitle("Display & Accessibility"));
        page.add(Box.createVerticalStrut(10));
        largerBox = new JCheckBox("Larger Text");
        largerBox.setMnemonic(KeyEvent.VK_L);
        page.add(option(largerBox, "Enlarges the text of the player cards, buttons, move history, status line "
            + "and the Settings, Learn and About pages."));
        largerBox.addItemListener(new ItemListener() {
            public void itemStateChanged(ItemEvent e) {
                if (!syncing) {
                    draft.larger = largerBox.isSelected();
                    changed();
                }
            }
        });
        page.add(Box.createVerticalStrut(18));
        page.add(sectionTitle("Live example"));
        page.add(Box.createVerticalStrut(10));
        JPanel example = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        example.setOpaque(false);
        example.setAlignmentX(LEFT_ALIGNMENT);
        Ui.Surface box = new Ui.Surface(null, Ui.FILL_BG, true);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        box.setBorder(new EmptyBorder(14, 14, 14, 14));
        largerSample = new PlayerCard(GameState.BLACK, themes[0]);
        JPanel cardHolder = new JPanel(new BorderLayout()) {
            public Dimension getPreferredSize() {
                return new Dimension(230, largerSample.getPreferredSize().height);
            }
        };
        cardHolder.setOpaque(false);
        largerSample.update("Computer", "Black · Medium", "Waiting", false, 158, 1, 3);
        cardHolder.add(largerSample, BorderLayout.NORTH);
        largerButton = new Ui.GoldButton("Confirm Turn");
        largerButton.setFocusable(false);
        largerButton.setToolTipText("Sample only");
        // base size 0: this sample sets its own font from the draft (see showDraft)
        largerText = new Ui.Paragraph("Ayse 8 -> 5 (3)\nAyse 6 -> 5 (1)", 0, Font.PLAIN, Ui.TEXT2);
        JPanel inner = new JPanel(new BorderLayout(18, 0));
        inner.setOpaque(false);
        inner.add(cardHolder, BorderLayout.WEST);
        JPanel right = new JPanel();
        right.setOpaque(false);
        right.setLayout(new BoxLayout(right, BoxLayout.Y_AXIS));
        largerButton.setAlignmentX(LEFT_ALIGNMENT);
        right.add(largerButton);
        right.add(Box.createVerticalStrut(12));
        Ui.Label historyLabel = new Ui.Label("Move history sample", 12, Font.BOLD, Ui.GOLD, true);
        right.add(historyLabel);
        right.add(Box.createVerticalStrut(4));
        right.add(largerText);
        inner.add(right, BorderLayout.CENTER);
        box.add(inner);
        example.add(box);
        page.add(example);
        return page;
    }

    // ----- helpers -----------------------------------------------------------------

    private Ui.ScrollBody column() {
        Ui.ScrollBody page = new Ui.ScrollBody(null);
        page.setLayout(new BoxLayout(page, BoxLayout.Y_AXIS));
        page.setBorder(new EmptyBorder(4, 2, 16, 12));
        return page;
    }

    private static Ui.Label sectionTitle(String text) {
        Ui.Label label = new Ui.Label(text, 19, Font.BOLD, Ui.TEXT);
        label.setAlignmentX(LEFT_ALIGNMENT);
        label.setBorder(new EmptyBorder(0, 0, 4, 0));
        return label;
    }

    private static JComponent note(String text) {
        Ui.Paragraph p = new Ui.Paragraph(text, 14, Font.PLAIN, Ui.TEXT2);
        p.setMaximumSize(new Dimension(900, Integer.MAX_VALUE));
        return p;
    }

    /** A check box with a short explanation under it. */
    private static JComponent option(JCheckBox box, String explanation) {
        Ui.styleChoice(box, 16);
        box.setFont(Ui.bold(16));
        JPanel panel = new JPanel();
        panel.setOpaque(false);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setAlignmentX(LEFT_ALIGNMENT);
        box.setAlignmentX(LEFT_ALIGNMENT);
        panel.add(box);
        Ui.Paragraph p = new Ui.Paragraph(explanation, 14, Font.PLAIN, Ui.TEXT2);
        p.setBorder(new EmptyBorder(2, 30, 0, 0));
        p.setMaximumSize(new Dimension(900, Integer.MAX_VALUE));
        panel.add(p);
        panel.setMaximumSize(new Dimension(900, Integer.MAX_VALUE));
        return panel;
    }

    /** Tab button: gold text and underline when active. */
    private class TabButton extends JButton {
        TabButton(String text) {
            super(text);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            addFocusListener(new FocusAdapter() {
                public void focusGained(FocusEvent e) { repaint(); }
                public void focusLost(FocusEvent e) { repaint(); }
            });
        }

        boolean active() {
            for (int i = 0; i < tabButtons.length; i++) {
                if (tabButtons[i] == this) {
                    return i == tab;
                }
            }
            return false;
        }

        public Font getFont() { return Ui.bold(15); }

        public Dimension getPreferredSize() {
            FontMetrics fm = getFontMetrics(getFont());
            return new Dimension(fm.stringWidth(getText()) + 36, fm.getHeight() + 20);
        }

        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            Ui.smooth(g);
            boolean on = active();
            int w = getWidth();
            int h = getHeight();
            if (getModel().isRollover() && !on) {
                g.setColor(Ui.alpha(Ui.P.raised, 160));
                g.fillRoundRect(2, 2, w - 4, h - 6, 10, 10);
            }
            g.setFont(getFont());
            FontMetrics fm = g.getFontMetrics();
            g.setColor(on ? Ui.P.gold : getModel().isRollover() ? Ui.P.text : Ui.P.text2);
            int x = (w - fm.stringWidth(getText())) / 2;
            g.drawString(getText(), x, (h - 4 - fm.getHeight()) / 2 + fm.getAscent());
            if (on) {
                g.fillRoundRect(10, h - 4, w - 20, 3, 3, 3);
            }
            if (isFocusOwner()) {
                g.setColor(Ui.P.focus());
                g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[]{3, 3}, 0));
                g.drawRoundRect(3, 3, w - 7, h - 10, 8, 8);
            }
            g.dispose();
        }
    }
}
