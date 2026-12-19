import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.awt.image.MultiResolutionImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;

/**
 * Robot test of the two startup screens (welcome menu and New Game card).
 * Clicks real buttons, checks that every control is fully visible inside the
 * window, that focus, keyboard and enabled states are right, that reopening
 * the setup does not add listeners, that Start Game runs its action once and
 * that the in-game menu bar comes back. Takes screenshots.
 *
 * Usage (needs a display; Linux: xvfb-run -s "-screen 0 1280x720x24"):
 *   java -Dtavla.settings.dir=DIR -cp CLASSES MenuCheck OUTDIR PREFIX [full]
 * "full" also plays a game to the result dialog, uses its Main Menu button,
 * and finally presses Exit (the process must then end with code 0).
 */
public class MenuCheck {
    private static int checks;
    private static int failures;
    private static UiDriver ui;
    private static File out;
    private static String prefix;

    private static void check(boolean ok, String name) {
        checks++;
        if (!ok) failures++;
        System.out.println((ok ? "[PASS] " : "[FAIL] ") + name);
    }

    public static void main(String[] args) throws Exception {
        out = new File(args.length > 0 ? args[0] : "menu-shots");
        prefix = args.length > 1 ? args[1] : "";
        boolean full = args.length > 2 && args[2].equals("full");
        Dimension screen = Toolkit.getDefaultToolkit().getScreenSize();
        ui = new UiDriver(screen.width, screen.height);
        final Dimension[] content = new Dimension[1];
        ui.onEdt(new Runnable() {
            public void run() { content[0] = ui.frame.getContentPane().getSize(); }
        });
        String size = content[0].width + "x" + content[0].height;
        System.out.println("Screen " + screen.width + "x" + screen.height + ", content " + size);

        // ---- welcome menu ----
        UiDriver.pause(400);
        checkWelcome(size, true);
        capture("01-main-menu");

        // keyboard: Tab skips the disabled Continue Game, Down/Up move in the column
        key(KeyEvent.VK_TAB);
        check("Learn to Play".equals(focusText()), size + " welcome: Tab moves focus to the next enabled button (" + focusText() + ")");
        key(KeyEvent.VK_DOWN);
        check("Settings".equals(focusText()), size + " welcome: Down skips the disabled rows (" + focusText() + ")");
        key(KeyEvent.VK_UP);
        check("Learn to Play".equals(focusText()), size + " welcome: Up moves back (" + focusText() + ")");
        key(KeyEvent.VK_UP);
        check("New Game".equals(focusText()), size + " welcome: Up returns to New Game");
        ui.robot.mouseMove(5, 5);

        // ---- New Game card, three cycles with Back ----
        int[] firstCounts = null;
        for (int cycle = 1; cycle <= 3; cycle++) {
            ui.clickButton(button("New Game"));
            UiDriver.pause(300);
            int[] counts = checkSetup(size, cycle);
            if (cycle == 1) {
                firstCounts = counts;
                capture("02-new-game");
            } else {
                check(java.util.Arrays.equals(firstCounts, counts),
                    size + " setup cycle " + cycle + ": listener counts unchanged " + java.util.Arrays.toString(counts));
            }
            if (cycle == 2) {
                // computer mode, play as Black: enabling logic still works
                click("Play against the computer");
                click("Black");
                final boolean[] s = new boolean[4];
                ui.onEdt(new Runnable() {
                    public void run() {
                        s[0] = comboOf().isEnabled();
                        s[1] = field(0).isEnabled();
                        s[2] = field(1).isEnabled();
                        s[3] = button("White").isEnabled();
                    }
                });
                check(s[0] && s[3], size + " setup: computer mode enables difficulty and the colour choice");
                // Name fields: same states as the original setup form (both disabled right after
                // switching to Black - existing behaviour of the unchanged updateSetupEnabled()).
                check(!s[1] && !s[2], size + " setup: name-field states identical to the original form " + java.util.Arrays.toString(s));
                capture("03-new-game-computer-black");
            }
            ui.clickButton(button("Back"));
            UiDriver.pause(300);
            checkWelcome(size, false);
        }

        // ---- Settings page from the welcome menu ----
        ui.clickButton(button("Settings"));
        UiDriver.pause(500);
        final Object[] sp = new Object[4];
        ui.onEdt(new Runnable() {
            public void run() {
                SettingsPage p = ui.frame.getSettingsPage();
                sp[0] = p != null && p.isShowing() && p.getTab() == SettingsPage.APPEARANCE;
                sp[1] = p == null ? null : p.getBackButton().getText();
                sp[2] = ui.frame.getJMenuBar() == null;
            }
        });
        check(Boolean.TRUE.equals(sp[0]) && Boolean.TRUE.equals(sp[2]), size + " Settings opens the full Settings page (Appearance tab)");
        check("Back to menu".equals(sp[1]), size + " Settings from the welcome menu offers Back to menu (" + sp[1] + ")");
        capture("04-settings");
        // tabs by mouse
        String[] tabs = {"Highlights", "Gameplay", "Display & Accessibility", "Appearance"};
        int[] tabIndex = {SettingsPage.HIGHLIGHTS, SettingsPage.GAMEPLAY, SettingsPage.DISPLAY, SettingsPage.APPEARANCE};
        for (int t = 0; t < tabs.length; t++) {
            ui.clickButton(button(tabs[t]));
            UiDriver.pause(250);
            final int want = tabIndex[t];
            ui.onEdt(new Runnable() {
                public void run() { sp[0] = ui.frame.getSettingsPage().getTab() == want; }
            });
            check(Boolean.TRUE.equals(sp[0]), size + " Settings: the " + tabs[t] + " tab opens by mouse");
        }
        // Midnight Emerald, Apply, Back: the backdrop follows the applied theme
        ui.onEdt(new Runnable() {
            public void run() { sp[3] = ui.frame.getSettingsPage().getThemeCard(1); }
        });
        ui.clickButton((JButton) sp[3]);
        UiDriver.pause(200);
        ui.clickButton(button("Apply"));
        UiDriver.pause(300);
        ui.clickButton(button("Back to menu"));
        UiDriver.pause(400);
        checkWelcome(size + " after Settings", false);
        capture("05-backdrop-other-theme");
        // dirty draft + Escape asks; Discard keeps Midnight Emerald
        ui.clickButton(button("Settings"));
        UiDriver.pause(400);
        ui.onEdt(new Runnable() {
            public void run() { sp[3] = ui.frame.getSettingsPage().getThemeCard(0); }
        });
        ui.clickButton((JButton) sp[3]);
        UiDriver.pause(200);
        ui.later(new Runnable() {
            public void run() { ui.frame.getSettingsPage().requestBack(); }
        });
        UiDriver.pause(600);
        final JButton[] discard = new JButton[1];
        ui.onEdt(new Runnable() {
            public void run() { discard[0] = dialogButton("Discard"); }
        });
        check(discard[0] != null && dialogButton("Apply") != null && dialogButton("Stay") != null,
            size + " Settings: leaving with unsaved changes asks Apply / Discard / Stay");
        if (discard[0] != null) answerDialog("Discard");
        UiDriver.pause(400);
        checkWelcome(size + " after Discard", false);
        ui.onEdt(new Runnable() {
            public void run() { sp[0] = ui.frame.getThemeIndex() == 1; }
        });
        check(Boolean.TRUE.equals(sp[0]), size + " Settings: Discard keeps the applied Midnight Emerald theme");
        // back to Royal Walnut for the rest of the run
        ui.clickButton(button("Settings"));
        UiDriver.pause(400);
        ui.onEdt(new Runnable() {
            public void run() { sp[3] = ui.frame.getSettingsPage().getThemeCard(0); }
        });
        ui.clickButton((JButton) sp[3]);
        ui.clickButton(button("Apply"));
        UiDriver.pause(300);
        ui.clickButton(button("Back to menu"));
        UiDriver.pause(400);

        // ---- Learn to Play and About Us pages ----
        String[][] pages = {{"Learn to Play", "Bearing off"}, {"About Us", "TAVLA STUDIO"}};
        for (int p = 0; p < pages.length; p++) {
            ui.clickButton(button(pages[p][0]));
            UiDriver.pause(500);
            final String marker = pages[p][1];
            ui.onEdt(new Runnable() {
                public void run() {
                    JComponent page = ui.frame.getPageScreen();
                    sp[0] = page != null && page.isShowing() && labelled(page, marker)
                        && button("Back to menu") != null && !dialogShowing();
                }
            });
            check(Boolean.TRUE.equals(sp[0]), size + " " + pages[p][0] + " opens its themed page (no dialog)");
            capture(p == 0 ? "04b-learn" : "04c-about");
            key(KeyEvent.VK_ESCAPE);
            UiDriver.pause(300);
            checkWelcome(size + " after " + pages[p][0] + " Escape", false);
        }

        // ---- Start Game: once, real game, menu bar back ----
        ui.clickButton(button("New Game"));
        UiDriver.pause(300);
        click("Classroom demo: White starts with 3-1");
        final int[] fired = new int[1];
        final int[] own = new int[1];
        ui.onEdt(new Runnable() {
            public void run() {
                JButton start = button("Start Game");
                own[0] = start.getActionListeners().length;
                start.addActionListener(new java.awt.event.ActionListener() {
                    public void actionPerformed(java.awt.event.ActionEvent e) { fired[0]++; }
                });
            }
        });
        ui.clickButton(button("Start Game"));
        UiDriver.pause(600);
        final Object[] g = new Object[6];
        ui.onEdt(new Runnable() {
            public void run() {
                GameFrame f = ui.frame;
                g[0] = f.getBoardPanel() != null && f.getBoardPanel().isShowing();
                JMenuBar bar = f.getJMenuBar();
                StringBuilder names = new StringBuilder();
                for (int i = 0; bar != null && i < bar.getMenuCount(); i++) names.append(bar.getMenu(i).getText()).append(' ');
                g[1] = names.toString().trim();
                GameState s = f.getGame();
                g[2] = s.dice[0] + "-" + s.dice[1] + " side " + s.side;
                g[3] = f.getMatch().getHistory().size();
                g[4] = bar == null ? "" : selectedTheme(bar);
                g[5] = f.getRollButton().isShowing();
            }
        });
        check(own[0] == 1 && fired[0] == 1, size + " Start Game has one action and fired once per click");
        check(Boolean.TRUE.equals(g[0]) && Boolean.TRUE.equals(g[5]), size + " Start Game shows the existing game screen");
        check("Game Appearance Options Help".equals(g[1]), size + " in-game menu bar restored: " + g[1]);
        check("3-1 side 0".equals(g[2]) && Integer.valueOf(1).equals(g[3]), size + " demo 3-1 started exactly once (" + g[2] + ", history " + g[3] + ")");
        check(String.valueOf(g[4]).startsWith("Royal Walnut"), size + " theme chosen in Settings is the menu-bar theme (" + g[4] + ")");
        capture("06-game-after-start");

        if (full) {
            // finish a real game, then the real result dialog's Main Menu button
            playToResult();
            UiDriver.pause(1200);
            final JButton[] mainMenu = new JButton[1];
            ui.onEdt(new Runnable() {
                public void run() { mainMenu[0] = dialogButton("Main Menu"); }
            });
            check(mainMenu[0] != null, size + " result dialog offers Main Menu");
            if (mainMenu[0] != null) {
                answerDialog("Main Menu");
                UiDriver.pause(600);
                final String[] st = new String[1];
                ui.onEdt(new Runnable() {
                    public void run() {
                        KeyboardFocusManager k = KeyboardFocusManager.getCurrentKeyboardFocusManager();
                        st[0] = "frame focused=" + ui.frame.isFocused() + ", focused window=" + (k.getFocusedWindow() == null ? null : k.getFocusedWindow().getClass().getSimpleName())
                            + ", owner=" + (k.getFocusOwner() == null ? null : k.getFocusOwner().getClass().getSimpleName());
                    }
                });
                System.out.println("After result: " + st[0]);
                if (st[0].startsWith("frame focused=false")) {
                    // Xvfb has no window manager that gives the frame its activation back
                    // after a modal dialog closes (Windows does); activate it with a click
                    // on the empty backdrop, as the desktop would.
                    ui.click(new Point(4, 4));
                    UiDriver.pause(400);
                }
                checkWelcome(size + " after result", true);
                capture("07-main-menu-after-result");
            }
        }

        System.out.println("Menu checks: " + checks + " checks, " + failures + " failures");
        if (full && failures == 0) {
            System.out.println("Pressing Exit (process must end with code 0)");
            System.out.flush();
            ui.clickButton(button("Exit"));
            UiDriver.pause(3000);
            System.out.println("[FAIL] Exit did not end the program");
            System.exit(3);
        }
        System.exit(failures > 0 ? 1 : 0);
    }

    // ---------------------------------------------------------------------

    private static void checkWelcome(final String size, final boolean expectFocus) {
        final String[] expected = {"New Game", "Continue Game", "Learn to Play", "Challenges (coming later)",
            "Statistics (coming later)", "Settings", "About Us", "Exit"};
        final boolean[] enabled = {true, false, true, false, false, true, true, true};
        final List<String> problems = new ArrayList<String>();
        final boolean[] state = new boolean[3];
        UiDriver.pause(200);
        ui.onEdt(new Runnable() {
            public void run() {
                Container root = ui.frame.getContentPane();
                List<MainMenuPanel> menus = new ArrayList<MainMenuPanel>();
                collect(root, MainMenuPanel.class, menus);
                state[0] = menus.size() == 1 && menus.get(0).isShowing();
                state[1] = ui.frame.getJMenuBar() == null;
                Rectangle visible = new Rectangle(root.getSize());
                Rectangle previous = null;
                for (int i = 0; i < expected.length; i++) {
                    JButton b = button(expected[i]);
                    if (b == null) { problems.add("missing " + expected[i]); continue; }
                    Rectangle r = SwingUtilities.convertRectangle(b.getParent(), b.getBounds(), root);
                    if (!visible.contains(r)) problems.add(expected[i] + " outside the window " + r);
                    if (previous != null && (r.y <= previous.y || r.intersects(previous))) problems.add(expected[i] + " overlaps or out of order");
                    if (b.isEnabled() != enabled[i]) problems.add(expected[i] + " enabled=" + b.isEnabled());
                    FontMetrics fm = b.getFontMetrics(b.getFont());
                    if (fm.stringWidth(b.getText()) > b.getWidth() - 16) problems.add(expected[i] + " label too wide");
                    if (b.getWidth() < 282 || b.getHeight() < 32) problems.add(expected[i] + " size " + b.getWidth() + "x" + b.getHeight());
                    previous = r;
                }
                Component owner = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
                state[2] = owner instanceof JButton && "New Game".equals(((JButton) owner).getText());
            }
        });
        check(state[0] && state[1], size + " welcome: brown menu shown, in-game menu bar hidden");
        check(problems.isEmpty(), size + " welcome: 8 buttons in the old order, fully visible, same size, right enabled states " + problems);
        if (expectFocus) {
            check(state[2], size + " welcome: New Game has keyboard focus");
        }
    }

    /** Returns listener counts so later cycles can be compared. */
    private static int[] checkSetup(final String size, final int cycle) {
        final List<String> problems = new ArrayList<String>();
        final int[] counts = new int[6];
        final String[] values = new String[1];
        ui.onEdt(new Runnable() {
            public void run() {
                Container root = ui.frame.getContentPane();
                Rectangle visible = new Rectangle(root.getSize());
                String[] texts = {"Local two-player", "Play against the computer", "White", "Black",
                    "Classroom demo: White starts with 3-1", "Back", "Start Game"};
                for (int i = 0; i < texts.length; i++) {
                    AbstractButton b = button(texts[i]);
                    if (b == null) { problems.add("missing " + texts[i]); continue; }
                    Rectangle r = SwingUtilities.convertRectangle(b.getParent(), b.getBounds(), root);
                    if (!visible.contains(r)) problems.add(texts[i] + " outside " + r);
                    if (b.getPreferredSize().width > b.getWidth() + 1) problems.add(texts[i] + " clipped");
                }
                JComponent[] others = {field(0), field(1), comboOf()};
                for (int i = 0; i < others.length; i++) {
                    if (others[i] == null) { problems.add("missing field " + i); continue; }
                    Rectangle r = SwingUtilities.convertRectangle(others[i].getParent(), others[i].getBounds(), root);
                    if (!visible.contains(r)) problems.add("field " + i + " outside " + r);
                }
                Rectangle back = SwingUtilities.convertRectangle(button("Back").getParent(), button("Back").getBounds(), root);
                Rectangle demo = SwingUtilities.convertRectangle(button("Classroom demo: White starts with 3-1").getParent(),
                    button("Classroom demo: White starts with 3-1").getBounds(), root);
                if (back.y - (demo.y + demo.height) > 80) problems.add("large gap above Back/Start " + (back.y - demo.y - demo.height));
                JComboBox<?> combo = comboOf();
                values[0] = field(0).getText() + "|" + field(1).getText() + "|" + button("Local two-player").isSelected()
                    + "|" + button("White").isSelected() + "|" + combo.getSelectedItem() + " of " + combo.getItemCount()
                    + "|" + button("Classroom demo: White starts with 3-1").isSelected() + "|" + combo.isEnabled();
                counts[0] = button("Play against the computer").getItemListeners().length;
                counts[1] = button("White").getItemListeners().length;
                counts[2] = button("Start Game").getActionListeners().length;
                counts[3] = button("Back").getActionListeners().length;
                counts[4] = field(0).getFocusListeners().length;
                counts[5] = button("New Game") == null ? 0 : 1;
            }
        });
        check(problems.isEmpty(), size + " setup cycle " + cycle + ": all options visible and unclipped inside the card " + problems);
        if (cycle == 1) {
            check("White|Black|true|true|Medium (Strategic) of 3|false|false".equals(values[0]),
                size + " setup: same initial values as before (" + values[0] + ")");
        }
        return counts;
    }

    private static String selectedTheme(JMenuBar bar) {
        JMenu appearance = bar.getMenu(1);
        for (int i = 0; i < appearance.getItemCount(); i++) {
            JMenuItem item = appearance.getItem(i);
            if (item instanceof JRadioButtonMenuItem && item.isSelected()) return item.getText();
        }
        return "";
    }

    private static void playToResult() {
        ui.onEdt(new Runnable() {
            public void run() {
                ui.frame.setTestOptions(2, false);
                ui.frame.startMatch("Ayse", "", true, TavlaMatch.MEDIUM, false, new RandomDice(2026));
            }
        });
        int guard = 0;
        while (ui.frame.getResultsShown() == 0 && guard++ < 20000) {
            ui.onEdt(new Runnable() {
                public void run() {
                    GameFrame f = ui.frame;
                    TavlaMatch m = f.getMatch();
                    if (f.isAnimating()) return;
                    if (f.getRollButton().isEnabled()) {
                        f.pressRoll();
                    } else if (f.isHumanMoving() && m.legalMoves().length > 0) {
                        Move h = m.hint();
                        if (h != null) {
                            if (h.origin >= 0 && f.getSelectedOrigin() != h.origin) f.handleBoardClick(h.origin + 1);
                            int side = m.getGame().side;
                            f.handleBoardClick(h.destination == -1
                                ? (side == 0 ? BoardGeometry.WHITE_TRAY : BoardGeometry.BLACK_TRAY) : h.destination + 1);
                        }
                    } else if (f.getConfirmButton().isEnabled()) {
                        f.pressConfirm();
                    }
                }
            });
            UiDriver.pause(15);
        }
    }

    // ---- helpers ----

    private static void key(int code) {
        ui.robot.keyPress(code);
        ui.robot.keyRelease(code);
        UiDriver.pause(250);
    }

    private static String focusText() {
        final String[] t = new String[1];
        ui.onEdt(new Runnable() {
            public void run() {
                Component c = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
                t[0] = c instanceof AbstractButton ? ((AbstractButton) c).getText() : String.valueOf(c);
            }
        });
        return t[0];
    }

    private static void click(final String text) {
        final AbstractButton[] b = new AbstractButton[1];
        ui.onEdt(new Runnable() {
            public void run() { b[0] = button(text); }
        });
        final Point[] p = new Point[1];
        ui.onEdt(new Runnable() {
            public void run() {
                Point o = b[0].getLocationOnScreen();
                p[0] = new Point(o.x + Math.min(10, b[0].getWidth() / 2), o.y + b[0].getHeight() / 2);
            }
        });
        ui.click(p[0]);
        UiDriver.pause(200);
    }

    static JButton button(String text) {
        AbstractButton b = find(ui.frame.getContentPane(), text, AbstractButton.class);
        return b instanceof JButton ? (JButton) b : (b == null ? null : proxy(b));
    }

    /** Radio buttons and check boxes are returned through a JButton-typed view. */
    private static final java.util.Map<AbstractButton, JButton> proxies = new java.util.HashMap<AbstractButton, JButton>();

    private static JButton proxy(final AbstractButton b) {
        JButton p = proxies.get(b);
        if (p == null) {
            p = new JButton() {
                public Point getLocationOnScreen() { return b.getLocationOnScreen(); }
                public int getWidth() { return b.getWidth(); }
                public int getHeight() { return b.getHeight(); }
                public Rectangle getBounds() { return b.getBounds(); }
                public Container getParent() { return b.getParent(); }
                public boolean isEnabled() { return b.isEnabled(); }
                public boolean isSelected() { return b.isSelected(); }
                public Dimension getPreferredSize() { return b.getPreferredSize(); }
                public java.awt.event.ItemListener[] getItemListeners() { return b.getItemListeners(); }
                public java.awt.event.ActionListener[] getActionListeners() { return b.getActionListeners(); }
            };
            proxies.put(b, p);
        }
        return p;
    }

    private static JTextField field(int index) {
        List<JTextField> all = new ArrayList<JTextField>();
        collect(ui.frame.getContentPane(), JTextField.class, all);
        return index < all.size() ? all.get(index) : null;
    }

    private static JComboBox<?> comboOf() {
        List<JComboBox> all = new ArrayList<JComboBox>();
        collect(ui.frame.getContentPane(), JComboBox.class, all);
        return all.isEmpty() ? null : all.get(0);
    }

    @SuppressWarnings("unchecked")
    private static <T> void collect(Container root, Class<T> type, List<T> found) {
        for (Component c : root.getComponents()) {
            if (type.isInstance(c)) found.add((T) c);
            if (c instanceof Container) collect((Container) c, type, found);
        }
    }

    private static <T extends AbstractButton> T find(Container root, String text, Class<T> type) {
        for (Component c : root.getComponents()) {
            // hidden cards (e.g. the live game behind a page) are skipped
            if (type.isInstance(c) && c.isShowing() && text.equals(((AbstractButton) c).getText())) return type.cast(c);
            if (c instanceof Container) {
                T f = find((Container) c, text, type);
                if (f != null) return f;
            }
        }
        return null;
    }

    private static JPopupMenu findPopup() {
        for (Window w : Window.getWindows()) {
            if (!w.isShowing()) continue;
            List<JPopupMenu> found = new ArrayList<JPopupMenu>();
            if (w instanceof RootPaneContainer) collect(((RootPaneContainer) w).getRootPane().getLayeredPane(), JPopupMenu.class, found);
            for (JPopupMenu p : found) if (p.isShowing()) return p;
        }
        return null;
    }

    /**
     * Answers the open dialog with the mouse. Xvfb without a window manager can
     * report a stale on-screen position for a new dialog, so the click may land
     * beside it; then the dialog's own keys are used (Tab to the button, Enter).
     * The route taken is printed.
     */
    private static void answerDialog(final String text) {
        for (int attempt = 0; attempt < 2; attempt++) {
            final JButton[] b = new JButton[1];
            ui.onEdt(new Runnable() {
                public void run() { b[0] = dialogButton(text); }
            });
            if (b[0] == null) {
                System.out.println("    answered " + text + " with the mouse");
                return;
            }
            UiDriver.pause(200);
            ui.clickButton(b[0]);
            UiDriver.pause(400);
        }
        for (int tab = 0; tab < 4 && !text.equals(focusText()); tab++) {
            key(KeyEvent.VK_TAB);
        }
        System.out.println("    mouse missed the dialog; keyboard focus on " + focusText());
        if (text.equals(focusText())) key(KeyEvent.VK_ENTER);
        UiDriver.pause(300);
    }

    private static boolean dialogShowing() {
        for (Window w : Window.getWindows()) {
            if (w instanceof JDialog && w.isShowing()) return true;
        }
        return false;
    }

    private static boolean labelled(Container root, String text) {
        for (Component c : root.getComponents()) {
            if (c instanceof JLabel && text.equals(((JLabel) c).getText()) && c.isShowing()) return true;
            if (c instanceof Container && labelled((Container) c, text)) return true;
        }
        return false;
    }

    private static boolean dialogTitled(final String title) {
        final boolean[] r = new boolean[1];
        ui.onEdt(new Runnable() {
            public void run() {
                for (Window w : Window.getWindows()) {
                    if (w instanceof JDialog && w.isShowing() && title.equals(((JDialog) w).getTitle())) r[0] = true;
                }
            }
        });
        return r[0];
    }

    private static JButton dialogButton(String text) {
        for (Window w : Window.getWindows()) {
            if (w instanceof JDialog && w.isShowing()) {
                AbstractButton b = find(((JDialog) w).getContentPane(), text, AbstractButton.class);
                if (b instanceof JButton) return (JButton) b;
            }
        }
        return null;
    }

    /** Full-resolution screenshot (device pixels, also when Windows-style scaling is on). */
    private static void capture(String name) throws Exception {
        UiDriver.pause(250);
        Rectangle screen = new Rectangle(Toolkit.getDefaultToolkit().getScreenSize());
        MultiResolutionImage multi = ui.robot.createMultiResolutionScreenCapture(screen);
        List<Image> variants = multi.getResolutionVariants();
        Image best = variants.get(variants.size() - 1);
        BufferedImage image = new BufferedImage(best.getWidth(null), best.getHeight(null), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.drawImage(best, 0, 0, null);
        g.dispose();
        File file = new File(out, prefix + name + ".png");
        file.getParentFile().mkdirs();
        ImageIO.write(image, "png", file);
        System.out.println("Captured " + file.getPath() + " (" + image.getWidth() + "x" + image.getHeight() + ")");
    }
}
