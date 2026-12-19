import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.util.List;

/**
 * Main window (JFrame). Shows the screens of Tavla Studio in one window
 * (welcome menu, New Game, the game, Settings, Learn to Play, About Us),
 * builds the menus, and connects buttons, mouse clicks and Swing Timers to
 * the UI-independent TavlaMatch, which holds all rules and AI decisions.
 *
 * The game screen is kept while Settings, Learn or About are shown (a
 * CardLayout), so returning shows exactly the same live game.
 */
public class GameFrame extends JFrame {
    private static Theme[] themes;
    private Theme theme;
    private int themeIndex;
    private final Settings settings;

    private final TavlaMatch match = new TavlaMatch();
    private int selectedOrigin = -2;
    private Move hintMove;
    private BoardPanel boardPanel;
    private String resultBanner;

    // Game screen pieces. Created once; every new game puts them in a new screen.
    private final StatusStrip statusLabel = new StatusStrip("Roll to begin.");
    private final Ui.Paragraph instructionText = new Ui.Paragraph(" ", 13, Font.PLAIN, Ui.TEXT2);
    private final Ui.Label turnHeading = new Ui.Label(" ", 15, Font.BOLD, Ui.GOLD, true);
    private final Ui.Label diceLabel = new Ui.Label("No roll yet", 13, Font.PLAIN, Ui.TEXT2);
    private final DiceView diceView = new DiceView();
    private final JTextArea historyArea = new HistoryArea();
    private final Ui.GoldButton rollButton = new Ui.GoldButton("Roll");
    private final Ui.GoldButton undoButton = new Ui.GoldButton("Undo");
    private final Ui.GoldButton confirmButton = new Ui.GoldButton("Confirm Turn");
    private final Ui.GoldButton hintButton = new Ui.GoldButton("Hint");
    private final Ui.GoldButton settingsButton = new Ui.GoldButton("Settings");
    private final Ui.GoldButton menuButton = new Ui.GoldButton("Menu");
    private final JCheckBoxMenuItem hintCheck = new JCheckBoxMenuItem("Hint markers", true);
    private final JCheckBoxMenuItem animationCheck = new JCheckBoxMenuItem("Animation", true);
    private final JCheckBoxMenuItem largerCheck = new JCheckBoxMenuItem("Larger Text");
    private JRadioButtonMenuItem[] themeItems;
    private PlayerCard whiteCard;
    private PlayerCard blackCard;
    private JPanel railTop;
    private JPanel actionGrid;
    private JPanel railNav;

    // Screens: the live game and one page (menu, setup, settings, learn,
    // about) as two cards of a CardLayout. The in-game menu bar is shown
    // with the game only.
    private final JPanel screens = new JPanel(new CardLayout());
    private JComponent gameScreen;
    private JComponent pageScreen;
    private JMenuBar menuBar;
    private JMenuItem aboutItem;
    private JMenuItem exitItem;
    private MainMenuPanel menuPanel;
    private SettingsPage settingsPage;
    private Runnable pendingNavigation;
    private Component returnFocus;
    private boolean batchingSettings;

    private JTextField whiteField;
    private JTextField blackField;
    private JRadioButton localButton;
    private JRadioButton computerButton;
    private JRadioButton humanWhiteButton;
    private JRadioButton humanBlackButton;
    private JComboBox<String> difficultyBox;
    private JCheckBox testModeBox;

    // Timers: one for computer steps, one for checker animation. Every
    // scheduled action carries the generation it was created in; starting a
    // new game or restarting increases the generation, so stale timer
    // callbacks do nothing.
    private Timer aiTimer;
    private Timer animationTimer;
    private int generation;
    private boolean animating;
    private Turn aiTurn;
    private int aiMoveIndex;

    // Speed and dialogs can be changed by the automated UI test only.
    private int delayScale = 100;
    private boolean suppressDialogs;
    private int resultsShown;

    public GameFrame() {
        super("Tavla Studio");
        settings = new Settings();
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout());
        themes = themes();
        loadSettings();
        theme = themes[themeIndex];
        Ui.useTheme(themeIndex);
        Ui.setLargerText(largerCheck.isSelected());
        screens.setOpaque(false);
        getContentPane().setBackground(Ui.P.bg);
        getContentPane().add(screens, BorderLayout.CENTER);
        bindButtons();
        createMenuBar();
        showMainMenu();
        setMinimumSize(new Dimension(960, 640));
        setSize(1280, 760);
        setLocationRelativeTo(null);
    }

    public static Theme[] themes() {
        if (themes == null) {
            themes = new Theme[ThemePalette.count()];
            for (int i = 0; i < themes.length; i++) {
                themes[i] = new Theme(i);
            }
        }
        return themes;
    }

    private void loadSettings() {
        themeIndex = settings.getInt("theme", 0);
        if (themeIndex < 0 || themeIndex >= themes.length) {
            themeIndex = 0;
        }
        for (int i = 0; i < themes.length; i++) {
            int rgb = settings.getInt("accent." + i, -1);
            if (rgb >= 0) {
                themes[i].accent = new Color(rgb);
            }
        }
        hintCheck.setSelected(settings.getBoolean("hints", true));
        animationCheck.setSelected(settings.getBoolean("animation", true));
        largerCheck.setSelected(settings.getBoolean("largerText", false));
    }

    /** Stores the applied settings (same keys as before); false if writing failed. */
    private boolean saveSettings() {
        if (batchingSettings) {
            return true;
        }
        settings.set("theme", themeIndex);
        for (int i = 0; i < themes.length; i++) {
            if (themes[i].accent.equals(themes[i].defaultAccent)) {
                settings.remove("accent." + i);
            } else {
                settings.set("accent." + i, themes[i].accent.getRGB() & 0xFFFFFF);
            }
        }
        settings.set("hints", hintCheck.isSelected());
        settings.set("animation", animationCheck.isSelected());
        settings.set("largerText", largerCheck.isSelected());
        return settings.save();
    }

    // ----- menus ----------------------------------------------------------

    private void createMenuBar() {
        JMenuBar bar = new JMenuBar();
        JMenu gameMenu = new JMenu("Game");
        gameMenu.setMnemonic(KeyEvent.VK_G);
        JMenuItem newGame = new JMenuItem("New Game...");
        JMenuItem restart = new JMenuItem("Restart");
        JMenuItem exit = new JMenuItem("Exit");
        newGame.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_N, InputEvent.CTRL_DOWN_MASK));
        newGame.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent event) {
                leaveGame(new Runnable() {
                    public void run() { showSetup(); }
                });
            }
        });
        restart.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent event) { confirmRestart(); }
        });
        exit.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent event) {
                saveSettings();
                System.exit(0);
            }
        });
        gameMenu.add(newGame);
        gameMenu.add(restart);
        gameMenu.addSeparator();
        gameMenu.add(exit);

        // Appearance and Options: shortcuts that stay in step with Settings,
        // plus entries that open the matching Settings tab.
        JMenu appearanceMenu = new JMenu("Appearance");
        appearanceMenu.setMnemonic(KeyEvent.VK_A);
        appearanceMenu.add(settingsItem("Appearance Settings...", SettingsPage.APPEARANCE));
        appearanceMenu.addSeparator();
        ButtonGroup group = new ButtonGroup();
        themeItems = new JRadioButtonMenuItem[themes.length];
        for (int i = 0; i < themes.length; i++) {
            final int index = i;
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(themes[i].name + (i == 0 ? " (default)" : ""));
            item.setSelected(i == themeIndex);
            group.add(item);
            appearanceMenu.add(item);
            themeItems[i] = item;
            item.addItemListener(new ItemListener() {
                public void itemStateChanged(ItemEvent event) {
                    if (event.getStateChange() == ItemEvent.SELECTED) {
                        applyTheme(index);
                    }
                }
            });
        }
        appearanceMenu.addSeparator();
        appearanceMenu.add(settingsItem("Custom Highlight (RGB)...", SettingsPage.HIGHLIGHTS));
        appearanceMenu.add(settingsItem("Theme Previews...", SettingsPage.APPEARANCE));
        largerCheck.addItemListener(new ItemListener() {
            public void itemStateChanged(ItemEvent event) {
                applyLargerText();
                saveSettings();
            }
        });
        appearanceMenu.add(largerCheck);

        JMenu optionsMenu = new JMenu("Options");
        optionsMenu.setMnemonic(KeyEvent.VK_O);
        optionsMenu.add(settingsItem("Gameplay Settings...", SettingsPage.GAMEPLAY));
        optionsMenu.addSeparator();
        ItemListener optionListener = new ItemListener() {
            public void itemStateChanged(ItemEvent event) {
                saveSettings();
                refresh();
            }
        };
        hintCheck.addItemListener(optionListener);
        animationCheck.addItemListener(optionListener);
        optionsMenu.add(hintCheck);
        optionsMenu.add(animationCheck);

        JMenu helpMenu = new JMenu("Help");
        helpMenu.setMnemonic(KeyEvent.VK_H);
        JMenuItem learn = new JMenuItem("Learn to Play");
        JMenuItem about = new JMenuItem("About Us");
        learn.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent event) { openFromCurrentScreen(PAGE_LEARN); }
        });
        about.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent event) { openFromCurrentScreen(PAGE_ABOUT); }
        });
        helpMenu.add(learn);
        helpMenu.add(about);
        aboutItem = about;
        exitItem = exit;
        bar.add(gameMenu);
        bar.add(appearanceMenu);
        bar.add(optionsMenu);
        bar.add(helpMenu);
        Ui.styleMenuBar(bar);
        menuBar = bar;
        setJMenuBar(bar);
    }

    private JMenuItem settingsItem(String text, final int tab) {
        JMenuItem item = new JMenuItem(text);
        item.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent event) { openSettings(tab); }
        });
        return item;
    }

    // ----- screens and safe navigation -------------------------------------

    private static final int PAGE_LEARN = 0;
    private static final int PAGE_ABOUT = 1;

    /** True while the live game screen is the visible screen. */
    public boolean isGameShowing() {
        return gameScreen != null && pageScreen == null;
    }

    /** A started game that is not finished can be continued from the menu. */
    public boolean hasGameInProgress() {
        return gameScreen != null && !match.isFinished();
    }

    /** No computer step, timer or checker animation is pending. */
    private boolean isIdle() {
        return !animating && !match.isComputerTurn() && (aiTimer == null || !aiTimer.isRunning());
    }

    /**
     * Leaves the game screen for a page. While the computer is moving or a
     * checker is animating, the page opens right after that step instead,
     * so no timer runs while the board is hidden and no move is lost.
     */
    private void leaveGame(Runnable target) {
        if (!isGameShowing() || isIdle()) {
            Component owner = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
            returnFocus = owner != null && gameScreen != null && SwingUtilities.isDescendingFrom(owner, gameScreen)
                ? owner : null;
            target.run();
            return;
        }
        pendingNavigation = target;
        setStatus("The computer is finishing its turn; the page opens right after.");
    }

    /** Called from refresh(): opens a page that had to wait for the computer. */
    private void runPendingNavigation() {
        if (pendingNavigation != null && isIdle()) {
            final Runnable target = pendingNavigation;
            pendingNavigation = null;
            SwingUtilities.invokeLater(new Runnable() {
                public void run() { leaveGame(target); }
            });
        }
    }

    /** True while a page is showing whose Back button returns to the game. */
    private boolean pageFromGame;

    private boolean returnsToGame() {
        return isGameShowing() || (pageScreen != null && pageFromGame && gameScreen != null);
    }

    public boolean isNavigationPending() {
        return pendingNavigation != null;
    }

    /** A tooltip from the screen being left would otherwise float over the next one. */
    private static void hideToolTip() {
        ToolTipManager tips = ToolTipManager.sharedInstance();
        if (tips.isEnabled()) {
            tips.setEnabled(false);
            tips.setEnabled(true);
        }
    }

    /** Shows a page (menu, setup, settings, learn, about) in place of the game. */
    private void showPage(JComponent page, final JComponent focus) {
        hideToolTip();
        if (getJMenuBar() != null) {
            setJMenuBar(null);
        }
        getRootPane().setDefaultButton(null);
        if (pageScreen != null) {
            screens.remove(pageScreen);
        }
        pageScreen = page;
        pageFromGame = false;
        screens.add(page, "page");
        ((CardLayout) screens.getLayout()).show(screens, "page");
        screens.revalidate();
        screens.repaint();
        if (focus != null) {
            SwingUtilities.invokeLater(new Runnable() {
                public void run() { focus.requestFocusInWindow(); }
            });
            if (!isFocused()) {
                // e.g. coming back from the result dialog: focus the control
                // once the window is active again
                addWindowFocusListener(new WindowAdapter() {
                    public void windowGainedFocus(WindowEvent e) {
                        removeWindowFocusListener(this);
                        if (focus.isShowing()) {
                            focus.requestFocusInWindow();
                        }
                    }
                });
            }
        }
    }

    /** Back to the same live game: nothing is rebuilt or restarted. */
    private void showGameScreen() {
        if (gameScreen == null) {
            return;
        }
        hideToolTip();
        if (getJMenuBar() != menuBar) {
            setJMenuBar(menuBar);
        }
        getRootPane().setDefaultButton(null);
        ((CardLayout) screens.getLayout()).show(screens, "game");
        if (pageScreen != null) {
            screens.remove(pageScreen);
            pageScreen = null;
        }
        settingsPage = null;
        menuPanel = null;
        screens.revalidate();
        screens.repaint();
        final Component focus = returnFocus;
        returnFocus = null;
        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                if (focus != null && focus.isShowing()) {
                    focus.requestFocusInWindow();
                } else if (boardPanel != null) {
                    boardPanel.requestFocusInWindow();
                }
            }
        });
    }

    /** Escape on a page acts like its Back button. */
    private static void escapeClicks(JComponent page, final AbstractButton back) {
        page.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
            .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "pageBack");
        page.getActionMap().put("pageBack", new AbstractAction() {
            public void actionPerformed(ActionEvent event) { back.doClick(); }
        });
    }

    // ----- welcome menu (style of the original C menu) -----------------------

    private static final int MENU_NEW = 0;
    private static final int MENU_CONTINUE = 1;
    private static final int MENU_LEARN = 2;
    private static final int MENU_SETTINGS = 5;
    private static final int MENU_ABOUT = 6;

    private void showMainMenu() {
        showMainMenu(MENU_NEW);
    }

    /** Main menu: one card with the old button order over a dimmed table. */
    private void showMainMenu(int focusIndex) {
        if (!hasGameInProgress()) {
            stopTimers();
            resultBanner = null;
        }
        MainMenuPanel.Card card = new MainMenuPanel.Card(380);
        card.add(MainMenuPanel.createHeader("Interactive Backgammon Simulator", "Play. Learn. Analyze."));
        card.add(Box.createVerticalStrut(16));
        JPanel column = new JPanel();
        column.setOpaque(false);
        column.setLayout(new BoxLayout(column, BoxLayout.Y_AXIS));
        column.setAlignmentX(Component.CENTER_ALIGNMENT);
        String[] labels = {"New Game", "Continue Game", "Learn to Play", "Challenges (coming later)",
            "Statistics (coming later)", "Settings", "About Us", "Exit"};
        final MainMenuPanel.MenuButton[] buttons = new MainMenuPanel.MenuButton[labels.length];
        for (int i = 0; i < labels.length; i++) {
            buttons[i] = new MainMenuPanel.MenuButton(labels[i], 284, 44);
            if (i > 0) {
                column.add(Box.createVerticalStrut(5));
            }
            column.add(buttons[i]);
        }
        buttons[MENU_NEW].addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent event) { showSetup(); }
        });
        // Continue returns to the live game that the menu was opened from.
        buttons[MENU_CONTINUE].setEnabled(hasGameInProgress());
        if (hasGameInProgress()) {
            buttons[MENU_CONTINUE].addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent event) { showGameScreen(); }
            });
        } else {
            buttons[MENU_CONTINUE].setToolTipText("No game in progress to continue.");
        }
        buttons[MENU_LEARN].addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent event) { showLearnToPlay(false); }
        });
        buttons[3].setEnabled(false);
        buttons[4].setEnabled(false);
        buttons[MENU_SETTINGS].addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent event) { showSettings(SettingsPage.APPEARANCE, false); }
        });
        buttons[MENU_ABOUT].addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent event) { showAbout(false); }
        });
        buttons[7].addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent event) { exitItem.doClick(); }
        });
        MainMenuPanel.addArrowNavigation(column);
        card.add(column);
        int focus = focusIndex >= 0 && focusIndex < buttons.length && buttons[focusIndex].isEnabled() ? focusIndex : MENU_NEW;
        showMenuCard(card, buttons[focus]);
    }

    /** Shows a card over the dimmed table; the menu bar returns with the game. */
    private void showMenuCard(JComponent card, final JComponent focus) {
        menuPanel = new MainMenuPanel(theme, card);
        showPage(menuPanel, focus);
    }

    // ----- Settings, Learn to Play and About Us pages -------------------------

    /** From the game's menu bar or rail; waits for the computer if needed. */
    private void openSettings(final int tab) {
        leaveGame(new Runnable() {
            public void run() { showSettings(tab, returnsToGame()); }
        });
    }

    private void openFromCurrentScreen(final int which) {
        leaveGame(new Runnable() {
            public void run() {
                boolean fromGame = returnsToGame();
                if (which == PAGE_LEARN) {
                    showLearnToPlay(fromGame);
                } else {
                    showAbout(fromGame);
                }
            }
        });
    }

    private void showSettings(int tab, final boolean fromGame) {
        SettingsPage page = new SettingsPage(new SettingsPage.Host() {
            public String apply(SettingsPage.Draft draft) { return applySettingsDraft(draft); }
            public SettingsPage.Draft applied() { return appliedDraft(); }
            public SettingsPage.Draft defaults() { return defaultDraft(); }
            public void leave() {
                if (fromGame && gameScreen != null) {
                    showGameScreen();
                } else {
                    showMainMenu(MENU_SETTINGS);
                }
            }
        }, themes, tab, fromGame ? "Back to game" : "Back to menu");
        showPage(page, page.initialFocus());
        pageFromGame = fromGame;
        settingsPage = page;
    }

    private void showLearnToPlay(final boolean fromGame) {
        Ui.GoldButton back = backButton(fromGame, MENU_LEARN);
        JPanel page = InfoPages.learnPage(back, theme);
        escapeClicks(page, back);
        showPage(page, back);
        pageFromGame = fromGame;
    }

    private void showAbout(final boolean fromGame) {
        Ui.GoldButton back = backButton(fromGame, MENU_ABOUT);
        JPanel page = InfoPages.aboutPage(back);
        escapeClicks(page, back);
        showPage(page, back);
        pageFromGame = fromGame;
    }

    private Ui.GoldButton backButton(final boolean fromGame, final int menuFocus) {
        Ui.GoldButton back = new Ui.GoldButton(fromGame ? "Back to game" : "Back to menu");
        back.setMnemonic(KeyEvent.VK_B);
        back.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent event) {
                if (fromGame && gameScreen != null) {
                    showGameScreen();
                } else {
                    showMainMenu(menuFocus);
                }
            }
        });
        return back;
    }

    private SettingsPage.Draft appliedDraft() {
        SettingsPage.Draft d = new SettingsPage.Draft();
        d.theme = themeIndex;
        d.accents = new Color[themes.length];
        for (int i = 0; i < themes.length; i++) {
            d.accents[i] = themes[i].accent;
        }
        d.hints = hintCheck.isSelected();
        d.animation = animationCheck.isSelected();
        d.larger = largerCheck.isSelected();
        return d;
    }

    private SettingsPage.Draft defaultDraft() {
        SettingsPage.Draft d = new SettingsPage.Draft();
        d.theme = 0;
        d.accents = new Color[themes.length];
        for (int i = 0; i < themes.length; i++) {
            d.accents[i] = themes[i].defaultAccent;
        }
        d.hints = true;
        d.animation = true;
        d.larger = false;
        return d;
    }

    /**
     * Applies a Settings draft through the same menu items and methods the
     * menus use (so check marks stay in step), then saves once.
     * Returns null when saved, else the reason the file could not be written.
     */
    private String applySettingsDraft(SettingsPage.Draft d) {
        batchingSettings = true;
        try {
            for (int i = 0; i < themes.length; i++) {
                themes[i].accent = d.accents[i];
            }
            applyTheme(d.theme);
            hintCheck.setSelected(d.hints);
            animationCheck.setSelected(d.animation);
            largerCheck.setSelected(d.larger);
            applyLargerText();
        } finally {
            batchingSettings = false;
        }
        boolean saved = saveSettings();
        if (boardPanel != null) {
            boardPanel.repaint();
        }
        repaint();
        return saved ? null : settings.getLastError();
    }

    // ----- setup screen ---------------------------------------------------

    private void showSetup() {
        if (!hasGameInProgress()) {
            stopTimers();
            resultBanner = null;
        }
        getRootPane().setDefaultButton(null);
        whiteField = new JTextField(setupName(GameState.WHITE));
        blackField = new JTextField(setupName(GameState.BLACK));
        localButton = new JRadioButton("Local two-player", !match.isComputerMode());
        computerButton = new JRadioButton("Play against the computer", match.isComputerMode());
        ButtonGroup modeGroup = new ButtonGroup();
        modeGroup.add(localButton);
        modeGroup.add(computerButton);
        // As in the original C game: the person chooses White or Black.
        humanWhiteButton = new JRadioButton("White", match.getHumanSide() == GameState.WHITE);
        humanBlackButton = new JRadioButton("Black", match.getHumanSide() == GameState.BLACK);
        ButtonGroup sideGroup = new ButtonGroup();
        sideGroup.add(humanWhiteButton);
        sideGroup.add(humanBlackButton);
        difficultyBox = new JComboBox<String>(TavlaMatch.DIFFICULTY_NAMES);
        difficultyBox.setSelectedIndex(match.getDifficulty());
        testModeBox = new JCheckBox("Classroom demo: White starts with 3-1", false);
        ItemListener modeListener = new ItemListener() {
            public void itemStateChanged(ItemEvent event) {
                updateSetupEnabled();
            }
        };
        computerButton.addItemListener(modeListener);
        humanWhiteButton.addItemListener(modeListener);
        updateSetupEnabled();

        // Presentation: the same controls on a matching dark card.
        Ui.styleField(whiteField, 15);
        Ui.styleField(blackField, 15);
        AbstractButton[] choices = {localButton, computerButton, humanWhiteButton, humanBlackButton, testModeBox};
        for (int i = 0; i < choices.length; i++) {
            Ui.styleChoice(choices[i], 15);
        }
        Ui.styleCombo(difficultyBox, 15);

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        form.setAlignmentX(Component.CENTER_ALIGNMENT);
        JPanel modeRow = new JPanel();
        modeRow.setOpaque(false);
        modeRow.setLayout(new BoxLayout(modeRow, BoxLayout.X_AXIS));
        modeRow.add(localButton);
        modeRow.add(Box.createHorizontalStrut(14));
        modeRow.add(computerButton);
        JPanel sideRow = new JPanel();
        sideRow.setOpaque(false);
        sideRow.setLayout(new BoxLayout(sideRow, BoxLayout.X_AXIS));
        sideRow.add(humanWhiteButton);
        sideRow.add(Box.createHorizontalStrut(14));
        sideRow.add(humanBlackButton);
        addSetupRow(form, 0, "White player name", whiteField);
        addSetupRow(form, 1, "Black player name", blackField);
        addSetupRow(form, 2, "Game mode", modeRow);
        addSetupRow(form, 3, "You play as", sideRow);
        addSetupRow(form, 4, "Computer difficulty", difficultyBox);
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 5;
        c.gridwidth = 2;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(8, 0, 0, 0);
        form.add(testModeBox, c);
        c.gridy = 6;
        c.insets = new Insets(0, 26, 0, 0);
        form.add(new Ui.Label("(only the first roll is fixed)", 13, Font.PLAIN, Ui.TEXT2), c);

        final MainMenuPanel.MenuButton back = new MainMenuPanel.MenuButton("Back", 170, 44);
        back.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent event) { showMainMenu(); }
        });
        MainMenuPanel.MenuButton start = new MainMenuPanel.MenuButton("Start Game", 220, 44);
        start.setPrimary(true);
        start.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent event) { startGame(); }
        });
        JPanel buttonRow = new JPanel();
        buttonRow.setOpaque(false);
        buttonRow.setLayout(new BoxLayout(buttonRow, BoxLayout.X_AXIS));
        buttonRow.setAlignmentX(Component.CENTER_ALIGNMENT);
        buttonRow.add(back);
        buttonRow.add(Box.createHorizontalStrut(14));
        buttonRow.add(start);

        MainMenuPanel.Card card = new MainMenuPanel.Card(Ui.isLargerText() ? 680 : 600);
        card.add(MainMenuPanel.createHeader(null, "New Game"));
        card.add(Box.createVerticalStrut(16));
        card.add(form);
        card.add(Box.createVerticalStrut(20));
        card.add(buttonRow);
        escapeClicks(card, back);
        showMenuCard(card, null);
        getRootPane().setDefaultButton(start);
    }

    private void addSetupRow(JPanel form, int row, String text, JComponent control) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = row;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(5, 0, 5, 16);
        Ui.Label label = new Ui.Label(text, 15, Font.BOLD, Ui.TEXT);
        label.setLabelFor(control);
        form.add(label, c);
        c.gridx = 1;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(5, 0, 5, 0);
        form.add(control, c);
    }

    /** Name shown in the setup form; the computer's side shows the colour name. */
    private String setupName(int side) {
        if (match.isComputerMode() && side == match.getComputerSide()) {
            return side == GameState.WHITE ? "White" : "Black";
        }
        return match.getName(side);
    }

    /** Difficulty and colour only matter against the computer, whose name field is unused. */
    private void updateSetupEnabled() {
        boolean computer = computerButton.isSelected();
        difficultyBox.setEnabled(computer);
        humanWhiteButton.setEnabled(computer);
        humanBlackButton.setEnabled(computer);
        whiteField.setEnabled(!computer || humanWhiteButton.isSelected());
        blackField.setEnabled(!computer || humanBlackButton.isSelected());
    }

    private void startGame() {
        boolean computer = computerButton.isSelected();
        int human = humanBlackButton.isSelected() ? GameState.BLACK : GameState.WHITE;
        // Against the computer its side is always called "Computer".
        String white = computer && human == GameState.BLACK ? "" : whiteField.getText();
        String black = computer && human == GameState.WHITE ? "" : blackField.getText();
        startMatch(white, black, computer, difficultyBox.getSelectedIndex(),
            testModeBox.isSelected(), new RandomDice(), human);
    }

    /** Starts a match; also used by the screenshot tool and the UI test. */
    public void startMatch(String white, String black, boolean computer, int difficulty,
                           boolean scripted31, DiceSource dice) {
        startMatch(white, black, computer, difficulty, scripted31, dice, GameState.WHITE);
    }

    /** Starts a match in which the person plays humanSide against the computer. */
    public void startMatch(String white, String black, boolean computer, int difficulty,
                           boolean scripted31, DiceSource dice, int humanSide) {
        stopTimers();
        match.setDiceSource(dice);
        match.newGame(white, black, computer, difficulty, scripted31, humanSide);
        selectedOrigin = -2;
        hintMove = null;
        resultBanner = null;
        showGame();
        refresh();
        if (match.isComputerTurn() && match.isRolled()) {
            // Classroom demo with the computer as White: it plays the fixed 3-1 itself.
            schedule(700, new Runnable() {
                public void run() { afterRoll(); }
            });
        }
    }

    // ----- game screen ----------------------------------------------------

    private void showGame() {
        boardPanel = new BoardPanel(this);
        boardPanel.setTheme(theme);
        Ui.Surface root = new Ui.Surface(new BorderLayout(10, 0), Ui.FILL_BG, false);
        root.setBorder(new EmptyBorder(10, 10, 10, 10));
        root.add(createPlayerRail(), BorderLayout.WEST);
        JPanel center = new JPanel(new BorderLayout(0, 8));
        center.setOpaque(false);
        center.add(boardPanel, BorderLayout.CENTER);
        center.add(statusLabel, BorderLayout.SOUTH);
        root.add(center, BorderLayout.CENTER);
        root.add(createControlRail(), BorderLayout.EAST);
        if (gameScreen != null) {
            screens.remove(gameScreen);
        }
        gameScreen = root;
        screens.add(root, "game");
        returnFocus = null;
        showGameScreen();
        applyLargerText();
    }

    /** Side rail whose width follows the window: compressed first when space is tight. */
    private class Rail extends JPanel {
        private final double share;
        private final int min;
        private final int max;

        Rail(double share, int min, int max) {
            this.share = share;
            this.min = min;
            this.max = max;
            setOpaque(false);
        }

        public Dimension getPreferredSize() {
            int window = GameFrame.this.getContentPane().getWidth();
            if (window <= 0) {
                window = 1280;
            }
            int extra = Ui.isLargerText() ? 18 : 0;
            int width = Math.max(min + extra, Math.min(max + extra, (int) (window * share)));
            return new Dimension(width, super.getPreferredSize().height);
        }
    }

    private static Ui.Label railHeading(String text) {
        Ui.Label label = new Ui.Label(text, 12, Font.BOLD, Ui.GOLD, true);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        return label;
    }

    /** Left rail: PLAYERS heading, the two player cards and one short instruction. */
    private JComponent createPlayerRail() {
        Rail rail = new Rail(0.155, 160, 210);
        rail.setLayout(new BoxLayout(rail, BoxLayout.Y_AXIS));
        rail.add(railHeading("PLAYERS"));
        rail.add(Box.createVerticalStrut(10));
        whiteCard = new PlayerCard(GameState.WHITE, theme);
        blackCard = new PlayerCard(GameState.BLACK, theme);
        rail.add(whiteCard);
        rail.add(Box.createVerticalStrut(12));
        rail.add(blackCard);
        rail.add(Box.createVerticalStrut(16));
        instructionText.setAlignmentX(Component.LEFT_ALIGNMENT);
        rail.add(instructionText);
        rail.add(Box.createVerticalGlue());
        return rail;
    }

    /** Right rail: title, side to move, dice, actions, move history, Settings and Menu. */
    private JComponent createControlRail() {
        final Rail rail = new Rail(0.178, 196, 240);
        rail.setLayout(new BorderLayout(0, 10));
        railTop = new JPanel();
        railTop.setOpaque(false);
        railTop.setLayout(new BoxLayout(railTop, BoxLayout.Y_AXIS));
        Ui.Label title = new Ui.Label("TAVLA STUDIO", 15, Font.BOLD, Ui.TEXT, true);
        title.setIcon(new MainMenuPanel.Emblem(24));
        title.setIconTextGap(8);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        railTop.add(title);
        railTop.add(Box.createVerticalStrut(12));
        turnHeading.setAlignmentX(Component.LEFT_ALIGNMENT);
        railTop.add(turnHeading);
        railTop.add(Box.createVerticalStrut(8));
        railTop.add(diceView);
        railTop.add(Box.createVerticalStrut(4));
        diceLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        railTop.add(diceLabel);
        railTop.add(Box.createVerticalStrut(12));
        actionGrid = new JPanel(new GridLayout(4, 1, 0, 6));
        actionGrid.setOpaque(false);
        actionGrid.setAlignmentX(Component.LEFT_ALIGNMENT);
        actionGrid.add(rollButton);
        actionGrid.add(undoButton);
        actionGrid.add(confirmButton);
        actionGrid.add(hintButton);
        railTop.add(actionGrid);
        rail.add(railTop, BorderLayout.NORTH);

        JPanel history = new JPanel(new BorderLayout(0, 6));
        history.setOpaque(false);
        history.add(railHeading("MOVE HISTORY"), BorderLayout.NORTH);
        Ui.Surface box = new Ui.Surface(new BorderLayout(), Ui.FILL_RECESSED, true);
        box.add(Ui.scroll(historyArea), BorderLayout.CENTER);
        history.add(box, BorderLayout.CENTER);
        rail.add(history, BorderLayout.CENTER);

        railNav = new JPanel(new GridLayout(1, 2, 8, 0));
        railNav.setOpaque(false);
        railNav.add(settingsButton);
        railNav.add(menuButton);
        rail.add(railNav, BorderLayout.SOUTH);
        rail.addComponentListener(new ComponentAdapter() {
            public void componentResized(ComponentEvent event) { updateActionLayout(rail); }
        });
        return rail;
    }

    /** Vertical action stack; paired rows only when the window is too low for it. */
    private void updateActionLayout(JComponent rail) {
        int button = rollButton.getPreferredSize().height;
        int grid = actionGrid.getPreferredSize().height;
        int stacked = 4 * button + 3 * 6;
        int needed = railTop.getPreferredSize().height - grid + stacked
            + 10 + 150 + 10 + railNav.getPreferredSize().height;
        boolean compact = rail.getHeight() > 0 && rail.getHeight() < needed;
        GridLayout layout = (GridLayout) actionGrid.getLayout();
        boolean isCompact = layout.getColumns() == 2;
        if (compact != isCompact) {
            actionGrid.setLayout(compact ? new GridLayout(2, 2, 6, 6) : new GridLayout(4, 1, 0, 6));
            actionGrid.revalidate();
        }
    }

    public boolean isActionLayoutCompact() {
        return actionGrid != null && ((GridLayout) actionGrid.getLayout()).getColumns() == 2;
    }

    /** Move history text: dark, with a short note while it is empty. */
    private static class HistoryArea extends JTextArea {
        HistoryArea() {
            setEditable(false);
            setLineWrap(true);
            setWrapStyleWord(true);
            setOpaque(false);
            setBorder(new EmptyBorder(8, 10, 8, 8));
            getAccessibleContext().setAccessibleName("Move history");
        }

        public Font getFont() { return Ui.plain(13); }
        public Color getForeground() { return Ui.P.text; }
        public Color getCaretColor() { return new Color(0, 0, 0, 0); }   // read-only: no visible caret
        public Color getSelectionColor() { return Ui.mix(Ui.P.gold, Ui.P.recessed, 0.5); }
        public Color getSelectedTextColor() { return Ui.P.text; }

        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            if (getDocument().getLength() == 0) {
                Graphics2D g = (Graphics2D) graphics;
                Ui.smooth(g);
                g.setFont(Ui.font(13, Font.ITALIC, Ui.isLargerText(), false));
                g.setColor(Ui.P.text2);
                g.drawString("Moves will appear here.", 10, 8 + g.getFontMetrics().getAscent());
            }
        }
    }

    /** Button listeners are attached exactly once (constructor). */
    private void bindButtons() {
        rollButton.setMnemonic(KeyEvent.VK_R);
        undoButton.setMnemonic(KeyEvent.VK_U);
        confirmButton.setMnemonic(KeyEvent.VK_C);
        hintButton.setMnemonic(KeyEvent.VK_H);
        settingsButton.setMnemonic(KeyEvent.VK_S);
        menuButton.setMnemonic(KeyEvent.VK_M);
        rollButton.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent event) { rollDice(); }
        });
        undoButton.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent event) { undoMove(); }
        });
        confirmButton.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent event) { confirmTurn(); }
        });
        hintButton.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent event) { showHint(); }
        });
        settingsButton.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent event) { openSettings(SettingsPage.APPEARANCE); }
        });
        menuButton.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent event) {
                leaveGame(new Runnable() {
                    public void run() { showMainMenu(MENU_CONTINUE); }
                });
            }
        });
    }

    // ----- player actions -------------------------------------------------

    private void rollDice() {
        if (animating || !match.canHumanRoll()) {
            return;
        }
        match.roll();
        afterRoll();
    }

    private void afterRoll() {
        selectedOrigin = -2;
        hintMove = null;
        GameState game = match.getGame();
        if (!match.isComputerTurn() && game.bar[game.side] > 0 && match.legalMoves().length > 0) {
            selectedOrigin = -1;
        }
        refresh();
        if (match.isComputerTurn()) {
            playComputerTurn();
        }
    }

    public void handleBoardClick(int hit) {
        if (!isHumanMoving()) {
            return;
        }
        GameState game = match.getGame();
        if (hit == BoardGeometry.BAR) {
            if (game.bar[game.side] > 0) {
                selectedOrigin = -1;
                setStatus("Bar selected. Choose a highlighted entry point.");
            }
            return;
        }
        if (hit == BoardGeometry.WHITE_TRAY || hit == BoardGeometry.BLACK_TRAY) {
            int ownTray = game.side == GameState.WHITE ? BoardGeometry.WHITE_TRAY : BoardGeometry.BLACK_TRAY;
            Move move = selectedOrigin >= 0 && hit == ownTray ? match.findMove(selectedOrigin, -1) : null;
            if (move != null) {
                animateAndPlay(move);
            } else {
                setStatus(selectedOrigin < 0 ? "Select a checker first, then its tray to bear off."
                    : "That checker cannot bear off with these dice.");
            }
            return;
        }
        if (hit < 1 || hit > 24) {
            return;
        }
        int index = hit - 1;
        if (selectedOrigin != -2) {
            Move move = match.findMove(selectedOrigin, index);
            if (move != null) {
                animateAndPlay(move);
                return;
            }
        }
        int sign = game.side == GameState.WHITE ? 1 : -1;
        if (game.bar[game.side] > 0) {
            setStatus("A checker on the bar must enter first.");
            return;
        }
        if (game.board[index] * sign > 0) {
            if (index == selectedOrigin) {
                selectedOrigin = -2;
                setStatus("Selection cleared.");
            } else if (match.legalMovesFrom(index).length > 0) {
                selectedOrigin = index;
                setStatus("Point " + hit + " selected. Choose a highlighted destination.");
            } else {
                setStatus("The checker on point " + hit + " has no legal move with these dice.");
            }
            boardPanel.repaint();
        } else {
            setStatus(selectedOrigin == -2 ? "Point " + hit + " has none of your checkers."
                : "That move is blocked or does not match a die.");
        }
    }

    /** Animates one checker (if enabled), then applies the move exactly once. */
    private void animateAndPlay(final Move move) {
        if (animating) {
            return;
        }
        final int side = match.getGame().side;
        if (!animationCheck.isSelected()) {
            playNow(move);
            return;
        }
        animating = true;
        refresh();
        boardPanel.startAnimation(move, side);
        final int myGeneration = generation;
        final long start = System.currentTimeMillis();
        final int duration = Math.max(1, 260 * delayScale / 100);
        animationTimer = new Timer(15, new ActionListener() {
            public void actionPerformed(ActionEvent event) {
                if (myGeneration != generation) {
                    ((Timer) event.getSource()).stop();
                    return;
                }
                double t = (System.currentTimeMillis() - start) / (double) duration;
                if (t < 1) {
                    boardPanel.setAnimationProgress(t * (2 - t));
                    return;
                }
                ((Timer) event.getSource()).stop();
                boardPanel.clearAnimation();
                animating = false;
                playNow(move);
            }
        });
        animationTimer.start();
    }

    private void playNow(Move move) {
        boolean computerMove = match.isComputerTurn();
        if (!match.play(move)) {
            setStatus("That move is no longer legal.");
            refresh();
            return;
        }
        GameState game = match.getGame();
        hintMove = null;
        selectedOrigin = !computerMove && game.bar[game.side] > 0 && match.legalMoves().length > 0 ? -1 : -2;
        refresh();
        if (match.isFinished()) {
            stopTimers();
            showResult();
        } else if (computerMove) {
            nextComputerStep();
        }
    }

    private void undoMove() {
        if (animating || !match.undo()) {
            return;
        }
        GameState game = match.getGame();
        selectedOrigin = game.bar[game.side] > 0 ? -1 : -2;
        hintMove = null;
        refresh();
    }

    private void confirmTurn() {
        if (animating || match.isComputerTurn() || !match.confirm()) {
            return;
        }
        selectedOrigin = -2;
        hintMove = null;
        refresh();
        if (match.isComputerTurn()) {
            schedule(700, new Runnable() {
                public void run() {
                    match.roll();
                    afterRoll();
                }
            });
        }
    }

    private void showHint() {
        if (!isHumanMoving()) {
            return;
        }
        Move hint = match.hint();
        if (hint == null) {
            setStatus("No legal move: press Confirm to pass.");
            return;
        }
        hintMove = hint;
        selectedOrigin = hint.origin;
        setStatus("Hint: " + match.getRules().moveText(hint)
            + " (the Strategic opponent's choice). Click the ringed point to play it.");
        boardPanel.repaint();
    }

    // ----- computer turn --------------------------------------------------

    private void playComputerTurn() {
        aiTurn = match.planComputerTurn();
        aiMoveIndex = 0;
        if (aiTurn == null) {
            setStatus("Computer rolled " + match.diceText() + " and cannot move.");
            schedule(1200, new Runnable() {
                public void run() { finishComputerTurn(); }
            });
            return;
        }
        setStatus("Computer rolled " + match.diceText() + " and is moving...");
        nextComputerStep();
    }

    private void nextComputerStep() {
        if (aiTurn != null && aiMoveIndex < aiTurn.count) {
            final Move move = aiTurn.moves[aiMoveIndex++];
            schedule(650, new Runnable() {
                public void run() { animateAndPlay(move); }
            });
        } else {
            schedule(700, new Runnable() {
                public void run() { finishComputerTurn(); }
            });
        }
    }

    private void finishComputerTurn() {
        if (match.isComputerTurn() && match.canConfirm()) {
            match.confirm();
            setStatus("Computer finished its turn. " + match.getName(match.getGame().side) + " to roll.");
            refresh();
        }
    }

    private void schedule(int delay, final Runnable action) {
        if (aiTimer != null) {
            aiTimer.stop();
        }
        final int myGeneration = generation;
        aiTimer = new Timer(Math.max(1, delay * delayScale / 100), new ActionListener() {
            public void actionPerformed(ActionEvent event) {
                ((Timer) event.getSource()).stop();
                if (myGeneration == generation) {
                    action.run();
                }
            }
        });
        aiTimer.setRepeats(false);
        aiTimer.start();
    }

    private void stopTimers() {
        generation++;
        if (aiTimer != null) aiTimer.stop();
        if (animationTimer != null) animationTimer.stop();
        animating = false;
        aiTurn = null;
        if (boardPanel != null) boardPanel.clearAnimation();
    }

    // ----- state shown to BoardPanel ----------------------------------------

    public GameState getGame() { return match.getGame(); }
    public TavlaMatch getMatch() { return match; }
    public int getSelectedOrigin() { return selectedOrigin; }
    public Move getHintMove() { return hintMove; }
    public String getResultBanner() { return resultBanner; }
    public boolean isHintEnabled() { return hintCheck.isSelected(); }
    public boolean isAnimating() { return animating; }
    public BoardPanel getBoardPanel() { return boardPanel; }
    public int getResultsShown() { return resultsShown; }
    public JButton getRollButton() { return rollButton; }
    public JButton getUndoButton() { return undoButton; }
    public JButton getConfirmButton() { return confirmButton; }
    public JButton getHintButton() { return hintButton; }
    public String getStatusText() { return statusLabel.getText(); }

    public boolean isHumanMoving() {
        return !animating && match.isRolled() && !match.isFinished() && !match.isComputerTurn();
    }

    public Move[] getHighlightMoves() {
        return match.legalMoves();
    }

    private void setStatus(String text) {
        statusLabel.setText(text);
    }

    private void refresh() {
        GameState game = match.getGame();
        updatePlayerCards(game);
        if (match.isFinished()) {
            turnHeading.setText("GAME OVER");
        } else if (game.openingRoll) {
            turnHeading.setText("OPENING ROLL");
        } else {
            turnHeading.setText((game.side == GameState.WHITE ? "WHITE" : "BLACK") + " TO MOVE");
        }
        instructionText.setText(instruction(game));
        diceView.show(game);
        diceLabel.setText(game.diceCount == 0 ? "No roll yet" : "Dice: " + match.diceText());
        if (!animating) {
            statusLabel.setText(match.getMessage());
        }
        rollButton.setEnabled(!animating && match.canHumanRoll());
        undoButton.setEnabled(!animating && match.canUndo());
        confirmButton.setEnabled(!animating && !match.isComputerTurn() && match.canConfirm());
        hintButton.setEnabled(isHumanMoving() && match.legalMoves().length > 0);
        rollButton.setText(game.openingRoll ? "Opening Roll" : "Roll");
        // the next useful action is filled with gold
        rollButton.setPrimary(rollButton.isEnabled());
        confirmButton.setPrimary(confirmButton.isEnabled());
        StringBuilder text = new StringBuilder();
        List<String> history = match.getHistory();
        for (int i = 0; i < history.size(); i++) {
            text.append(history.get(i)).append('\n');
        }
        historyArea.setText(text.toString());
        historyArea.setCaretPosition(historyArea.getDocument().getLength());
        if (boardPanel != null) {
            boardPanel.repaint();
        }
        runPendingNavigation();
    }

    /** Fills both player cards from the match; the cards keep their places. */
    private void updatePlayerCards(GameState game) {
        if (whiteCard == null) {
            return;
        }
        for (int side = 0; side < 2; side++) {
            PlayerCard card = side == GameState.WHITE ? whiteCard : blackCard;
            String sideName = side == GameState.WHITE ? "White" : "Black";
            String name = match.getName(side);
            boolean computer = match.isComputerMode() && match.getComputerSide() == side;
            String detail;
            if (computer) {
                String level = TavlaMatch.DIFFICULTY_NAMES[match.getDifficulty()];
                int space = level.indexOf(' ');
                detail = sideName + " · " + (space > 0 ? level.substring(0, space) : level) + " AI";
            } else if (match.isComputerMode()) {
                detail = name.equalsIgnoreCase(sideName) ? "You" : sideName + " · You";
            } else {
                detail = name.equalsIgnoreCase(sideName) ? "Local player" : sideName;
            }
            String status;
            boolean active;
            if (match.isFinished()) {
                active = match.winner() == side;
                status = active ? "Winner" : "Game over";
            } else if (game.openingRoll) {
                active = false;
                status = "Opening roll";
            } else if (game.side == side) {
                active = true;
                status = computer ? "Thinking..." : match.isComputerMode() ? "Your turn" : "To move";
            } else {
                active = false;
                status = "Waiting";
            }
            card.update(name, detail, status, active, game.calculatePips(side), game.bar[side], game.borneOff[side]);
        }
    }

    /** One short contextual line under the player cards (not the status text). */
    private String instruction(GameState game) {
        if (match.isFinished()) {
            return "Game over. Game > Restart plays again; Game > New Game changes the players.";
        }
        if (game.openingRoll) {
            return "Opening roll: each side rolls one die. The higher die starts and plays both numbers.";
        }
        String name = match.getName(game.side);
        return game.side == GameState.WHITE
            ? name + " moves from point 24 toward point 1. Home board: points 1-6."
            : name + " moves from point 1 toward point 24. Home board: points 19-24.";
    }

    // ----- appearance -----------------------------------------------------

    private void applyTheme(int index) {
        themeIndex = index;
        theme = themes[index];
        Ui.useTheme(index);
        if (themeItems != null && !themeItems[index].isSelected()) {
            themeItems[index].setSelected(true);
        }
        if (boardPanel != null) {
            boardPanel.setTheme(theme);
        }
        if (whiteCard != null) {
            whiteCard.setTheme(theme);
            blackCard.setTheme(theme);
        }
        if (menuPanel != null) {
            menuPanel.setTheme(theme);
        }
        if (menuBar != null) {
            Ui.styleMenuBar(menuBar);
        }
        getContentPane().setBackground(Ui.P.bg);
        saveSettings();
        repaint();
    }

    /** Larger Text: every Tavla Studio font reads the option when it paints. */
    private void applyLargerText() {
        Ui.setLargerText(largerCheck.isSelected());
        // every label measures its text again, also on the hidden game screen
        Ui.invalidateTree(getContentPane());
        revalidate();
        repaint();
    }

    // ----- restart and result -----------------------------------------------

    private void confirmRestart() {
        int choice = Ui.ask(this, "Restart", "Restart this game?",
            "The same players start again from the opening position. The current game will be lost.",
            new String[]{"Restart", "Cancel"}, 0, 1);
        if (choice == 0) {
            restartNow();
        }
    }

    /** Restart without asking; cancels any computer step or animation. */
    public void restartNow() {
        stopTimers();
        // a page that was waiting for the old game's computer move is not opened
        pendingNavigation = null;
        match.setDiceSource(new RandomDice());
        match.rematch();
        selectedOrigin = -2;
        hintMove = null;
        resultBanner = null;
        if (boardPanel == null) {
            showGame();
        }
        refresh();
    }

    private void showResult() {
        int winner = match.winner();
        String name = match.getName(winner);
        resultBanner = name + " wins - " + match.resultName();
        resultsShown++;
        setStatus(resultBanner + ". Game > Restart plays again.");
        refresh();
        if (suppressDialogs) {
            return;
        }
        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                int choice = Ui.ask(GameFrame.this, "Game Result", resultBanner + ".",
                    "Pip counts: " + match.getName(0) + " " + match.pips(0)
                    + ", " + match.getName(1) + " " + match.pips(1) + ".",
                    new String[]{"Rematch", "Main Menu", "Close"}, 0, 2);
                if (choice == 0) {
                    restartNow();
                } else if (choice == 1) {
                    showMainMenu();
                }
            }
        });
    }

    // ----- hooks for the screenshot tool and the automated UI test ----------

    public void setTestOptions(int delayPercent, boolean suppressDialogs) {
        this.delayScale = delayPercent;
        this.suppressDialogs = suppressDialogs;
    }

    public void setAnimationEnabled(boolean on) {
        animationCheck.setSelected(on);
    }

    public void selectTheme(int index) {
        applyTheme(index);
    }

    /** The highlight editor now lives on the Settings page (Highlights tab). */
    public void openRgbDialog() {
        openSettings(SettingsPage.HIGHLIGHTS);
    }

    /** The theme previews now live on the Settings page (Appearance tab). */
    public void openThemePreviews() {
        openSettings(SettingsPage.APPEARANCE);
    }

    public void openSettingsTab(int tab) {
        if (settingsPage != null && settingsPage.isShowing()) {
            settingsPage.showTab(tab);
        } else if (returnsToGame()) {
            openSettings(tab);
        } else {
            showSettings(tab, false);
        }
    }

    public void openSetup() { showSetup(); }

    public void openMainMenu() { showMainMenu(); }

    public void openLearnToPlay() {
        openFromCurrentScreen(PAGE_LEARN);
    }

    public void openAbout() {
        openFromCurrentScreen(PAGE_ABOUT);
    }

    public int getThemeIndex() { return themeIndex; }
    public SettingsPage getSettingsPage() { return settingsPage; }
    public JComponent getPageScreen() { return pageScreen; }
    public JComponent getGameScreen() { return gameScreen; }
    public JButton getSettingsButton() { return settingsButton; }
    public JButton getMenuButton() { return menuButton; }
    public PlayerCard getPlayerCard(int side) { return side == GameState.WHITE ? whiteCard : blackCard; }
    public StatusStrip getStatusStrip() { return statusLabel; }
    public JTextArea getHistoryArea() { return historyArea; }
    public JMenuBar getGameMenuBar() { return menuBar; }

    public void pressRoll() { rollDice(); }
    public void pressUndo() { undoMove(); }
    public void pressConfirm() { confirmTurn(); }
    public void pressHint() { showHint(); }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                GameFrame frame = new GameFrame();
                frame.setVisible(true);
            }
        });
    }
}
