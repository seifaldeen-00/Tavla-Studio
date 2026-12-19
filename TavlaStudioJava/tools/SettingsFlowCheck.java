import java.awt.*;
import java.awt.event.KeyEvent;
import java.io.File;
import java.io.FileInputStream;
import java.util.Properties;
import javax.swing.*;

/**
 * Real-window checks for the Settings, Learn and About pages while a game is
 * running (java.awt.Robot mouse and keyboard). Every check compares the live
 * game before and after: board, dice, used dice, selection, history, turn.
 *
 * Usage (needs a display; on Linux: xvfb-run -s "-screen 0 1280x720x24"):
 *   java -Dtavla.settings.dir=DIR -cp CLASSES SettingsFlowCheck [OUTPUT_DIR] [saveerror]
 * With "saveerror" the settings folder must be a plain file, so saving fails.
 */
public class SettingsFlowCheck {
    private static int checks;
    private static int failures;
    private static UiDriver ui;
    private static String size;
    private static File out;

    private static void check(boolean ok, String name) {
        checks++;
        if (!ok) failures++;
        System.out.println((ok ? "[PASS] " : "[FAIL] ") + size + " " + name);
    }

    public static void main(String[] args) throws Exception {
        out = new File(args.length > 0 ? args[0] : "flow-shots");
        boolean saveError = args.length > 1 && args[1].equals("saveerror");
        Dimension screen = Toolkit.getDefaultToolkit().getScreenSize();
        ui = new UiDriver(screen.width, screen.height);
        size = screen.width + "x" + screen.height;
        UiDriver.pause(400);
        if (saveError) {
            saveErrorCheck();
        } else {
            selectionSurvivesSettings();
            oneDieUsedThenApply();
            computerTurnDefersPage();
            hiddenMnemonics();
            navigationLoops();
            escapeWithChanges();
            keyboardOnPage();
            largerTextAndLongNames();
            layoutInsideWindow();
            restoreDefaultsAndPersistence();
        }
        System.out.println("Settings flow checks: " + checks + " checks, " + failures + " failures");
        System.exit(failures > 0 ? 1 : 0);
    }

    // ----- helpers -----------------------------------------------------------

    private static void start(final String white, final String black, final boolean computer, final int difficulty,
                              final boolean scripted, final DiceSource dice, final int delay, final boolean animation) {
        ui.onEdt(new Runnable() {
            public void run() {
                ui.frame.setTestOptions(delay, false);
                ui.frame.setAnimationEnabled(animation);
                ui.frame.startMatch(white, black, computer, difficulty, scripted, dice);
            }
        });
        UiDriver.pause(500);
    }

    /** Everything a page must leave untouched. */
    private static String snapshot() {
        final String[] s = new String[1];
        ui.onEdt(new Runnable() {
            public void run() {
                GameFrame f = ui.frame;
                GameState g = f.getGame();
                StringBuilder b = new StringBuilder();
                b.append("side=").append(g.side).append(" phase=").append(g.phase)
                    .append(" dice=").append(g.dice[0]).append('-').append(g.dice[1]).append(" used=");
                for (int i = 0; i < g.diceCount; i++) b.append(g.dieUsed[i] ? 'x' : '.');
                b.append(" bar=").append(g.bar[0]).append('/').append(g.bar[1])
                    .append(" off=").append(g.borneOff[0]).append('/').append(g.borneOff[1]).append(" board=");
                for (int i = 0; i < 24; i++) b.append(g.board[i]).append(',');
                b.append(" selected=").append(f.getSelectedOrigin())
                    .append(" history=").append(f.getMatch().getHistory().size())
                    .append(" buttons=").append(f.getRollButton().isEnabled()).append(f.getUndoButton().isEnabled())
                    .append(f.getConfirmButton().isEnabled()).append(f.getHintButton().isEnabled());
                s[0] = b.toString();
            }
        });
        return s[0];
    }

    private static boolean gameShowing() {
        final boolean[] r = new boolean[1];
        ui.onEdt(new Runnable() {
            public void run() { r[0] = ui.frame.isGameShowing() && ui.frame.getBoardPanel().isShowing() && ui.frame.getJMenuBar() != null; }
        });
        return r[0];
    }

    private static SettingsPage page() {
        final SettingsPage[] p = new SettingsPage[1];
        ui.onEdt(new Runnable() {
            public void run() {
                SettingsPage s = ui.frame.getSettingsPage();
                p[0] = s != null && s.isShowing() ? s : null;
            }
        });
        return p[0];
    }

    private static void key(int... codes) {
        for (int i = 0; i < codes.length; i++) ui.robot.keyPress(codes[i]);
        for (int i = codes.length - 1; i >= 0; i--) ui.robot.keyRelease(codes[i]);
        UiDriver.pause(300);
    }

    private static JButton dialogButton(final String text) {
        final JButton[] r = new JButton[1];
        ui.onEdt(new Runnable() {
            public void run() {
                for (Window w : Window.getWindows()) {
                    if (w instanceof JDialog && w.isShowing()) {
                        JButton b = findButton(((JDialog) w).getContentPane(), text);
                        if (b != null) r[0] = b;
                    }
                }
            }
        });
        return r[0];
    }

    private static JButton findButton(Container root, String text) {
        for (Component c : root.getComponents()) {
            if (c instanceof JButton && c.isShowing() && text.equals(((JButton) c).getText())) return (JButton) c;
            if (c instanceof Container) {
                JButton b = findButton((Container) c, text);
                if (b != null) return b;
            }
        }
        return null;
    }

    private static JButton pageButton(String text) {
        return findButton(ui.frame.getContentPane(), text);
    }

    private static void waitFor(java.util.concurrent.Callable<Boolean> condition, long maxMs) throws Exception {
        long end = System.currentTimeMillis() + maxMs;
        while (System.currentTimeMillis() < end) {
            final boolean[] ok = new boolean[1];
            final java.util.concurrent.Callable<Boolean> c = condition;
            ui.onEdt(new Runnable() {
                public void run() {
                    try { ok[0] = c.call(); } catch (Exception e) { ok[0] = false; }
                }
            });
            if (ok[0]) return;
            UiDriver.pause(50);
        }
    }

    /**
     * Xvfb has no window manager, so after a modal dialog closes the frame is
     * not activated again (Windows does this itself). Print the focus state and,
     * if needed, click an empty spot of the page title row as a user would.
     */
    /**
     * Clicks a dialog button with the mouse. Without a window manager Xvfb can
     * report a stale on-screen position for a new dialog, so after two missed
     * clicks the dialog's own key is used (Escape = its cancel choice, Enter =
     * the focused primary button); the route taken is printed.
     */
    private static void answerDialog(String text, int key) {
        for (int attempt = 0; attempt < 2 && dialogButton(text) != null; attempt++) {
            UiDriver.pause(200);
            JButton b = dialogButton(text);
            if (b != null) ui.clickButton(b);
            UiDriver.pause(300);
        }
        if (dialogButton(text) != null) {
            System.out.println("    mouse missed the dialog (" + focusState() + "); answering " + text + " with its key");
            key(key);
            UiDriver.pause(300);
        } else {
            System.out.println("    answered " + text + " with the mouse");
        }
    }

    private static String focusState() {
        final String[] st = new String[1];
        ui.onEdt(new Runnable() {
            public void run() {
                KeyboardFocusManager k = KeyboardFocusManager.getCurrentKeyboardFocusManager();
                Component o = k.getFocusOwner();
                st[0] = "frame focused=" + ui.frame.isFocused() + ", owner="
                    + (o == null ? null : o.getClass().getSimpleName() + (o instanceof AbstractButton ? " '" + ((AbstractButton) o).getText() + "'" : "")
                    + " in " + SwingUtilities.getWindowAncestor(o).getClass().getSimpleName());
            }
        });
        return st[0];
    }

    private static void reactivate() {
        UiDriver.pause(300);
        System.out.println("    after dialog: " + focusState());
        for (int attempt = 0; attempt < 4 && !ui.frame.isFocused(); attempt++) {
            Point o = ui.frame.getContentPane().getLocationOnScreen();
            ui.click(new Point(o.x + ui.frame.getContentPane().getWidth() / 2, o.y + 8));
            UiDriver.pause(300);
        }
        System.out.println("    reactivated: " + focusState());
    }

    private static void capture(String name) throws Exception {
        ui.capture(new File(out, size + "-" + name + ".png"));
    }

    // ----- checks --------------------------------------------------------------

    /** Point 8 selected, Settings opened by mouse, tabs and a theme preview, Cancel. */
    private static void selectionSurvivesSettings() throws Exception {
        start("Ayse", "Emre", false, 0, true, new RandomDice(5), 100, true);
        ui.clickPlace(8);
        UiDriver.pause(200);
        String before = snapshot();
        ui.clickButton(ui.frame.getSettingsButton());
        UiDriver.pause(500);
        SettingsPage p = page();
        check(p != null && !gameShowing(), "Settings button opens the Settings page (game hidden, menu bar hidden)");
        if (p == null) return;
        for (int t = 1; t <= 3; t++) {
            ui.clickButton(p.getTabButton(t));
            UiDriver.pause(150);
        }
        ui.clickButton(p.getTabButton(0));
        ui.clickButton(p.getThemeCard(3));
        UiDriver.pause(200);
        final int[] theme = new int[2];
        ui.onEdt(new Runnable() {
            public void run() { theme[0] = ui.frame.getThemeIndex(); theme[1] = ui.frame.getSettingsPage().getDraft().theme; }
        });
        check(theme[0] == 0 && theme[1] == 3, "previewing Cyber Tavla changes only the draft (applied theme " + theme[0] + ")");
        ui.clickButton(p.getCancelButton());
        UiDriver.pause(400);
        String after = snapshot();
        check(gameShowing(), "Cancel returns to the live game");
        check(before.equals(after), "selected checker, board, dice and history unchanged after Settings + Cancel\n    "
            + before + "\n    " + after);
        ui.onEdt(new Runnable() {
            public void run() { theme[0] = ui.frame.getThemeIndex(); }
        });
        check(theme[0] == 0, "Cancel kept Royal Walnut");
        // the kept selection still works: 8 -> 5
        ui.clickPlace(5);
        ui.waitIdle(3000);
        final int[] five = new int[1];
        ui.onEdt(new Runnable() {
            public void run() { five[0] = ui.frame.getGame().board[4]; }
        });
        check(five[0] == 1, "after returning, the kept selection plays 8 -> 5 with one click");
    }

    /** One die used, Appearance menu item, Apply a theme, back, Undo still works. */
    private static void oneDieUsedThenApply() throws Exception {
        String before = snapshot();
        ui.later(new Runnable() {
            public void run() { findMenuItem(ui.frame.getJMenuBar(), "Appearance Settings...").doClick(); }
        });
        UiDriver.pause(600);
        SettingsPage p = page();
        check(p != null && p.getTab() == SettingsPage.APPEARANCE, "Appearance > Appearance Settings... opens the Appearance tab");
        if (p == null) return;
        ui.clickButton(p.getThemeCard(2));
        ui.clickButton(p.getApplyButton());
        UiDriver.pause(300);
        final Object[] r = new Object[3];
        ui.onEdt(new Runnable() {
            public void run() {
                r[0] = ui.frame.getThemeIndex();
                r[1] = ui.frame.getSettingsPage().getMessage();
                r[2] = ui.frame.getBoardPanel().getBackground().equals(GameFrame.themes()[2].frame) && Ui.P == Ui.palette(2);
            }
        });
        check(Integer.valueOf(2).equals(r[0]), "Apply makes Ottoman Heritage the theme while the page is open [" + r[1] + "]");
        check(String.valueOf(r[1]).startsWith("Settings applied and saved"), "Apply reports a real save: " + r[1]);
        check(Boolean.TRUE.equals(r[2]), "the hidden live board already uses the applied theme");
        capture("settings-applied-ottoman");
        ui.clickButton(p.getBackButton());
        UiDriver.pause(400);
        check(gameShowing() && before.equals(snapshot()), "Back to game: same position with one die used");
        capture("game-ottoman");
        ui.clickButton(ui.frame.getUndoButton());
        ui.waitIdle(3000);
        final int[] eight = new int[1];
        ui.onEdt(new Runnable() {
            public void run() { eight[0] = ui.frame.getGame().board[7]; }
        });
        check(eight[0] == 3, "Undo after the page still takes back 8 -> 5 (point 8 has " + eight[0] + ")");
        // restore Royal Walnut for the next checks
        ui.onEdt(new Runnable() {
            public void run() { ui.frame.selectTheme(0); }
        });
    }

    private static JMenuItem findMenuItem(JMenuBar bar, String text) {
        for (int i = 0; i < bar.getMenuCount(); i++) {
            JMenu m = bar.getMenu(i);
            for (int j = 0; j < m.getItemCount(); j++) {
                JMenuItem item = m.getItem(j);
                if (item != null && text.equals(item.getText())) return item;
            }
        }
        return null;
    }

    /** Settings pressed while the computer moves: the page waits for the move. */
    private static void computerTurnDefersPage() throws Exception {
        start("Ayse", "", true, TavlaMatch.HARD, false, new V6Tests.ScriptedDice(1, 6, 4, 2, 5, 3, 6, 6, 2, 1), 100, true);
        ui.clickButton(ui.frame.getRollButton());
        UiDriver.pause(250);
        final boolean[] busy = new boolean[1];
        ui.onEdt(new Runnable() {
            public void run() { busy[0] = ui.frame.getMatch().isComputerTurn(); }
        });
        int history = ui.frame.getMatch().getHistory().size();
        ui.clickButton(ui.frame.getSettingsButton());
        UiDriver.pause(100);
        final Object[] r = new Object[3];
        ui.onEdt(new Runnable() {
            public void run() {
                r[0] = ui.frame.isNavigationPending();
                r[1] = ui.frame.isGameShowing();
                r[2] = ui.frame.getStatusText();
            }
        });
        check(busy[0] && Boolean.TRUE.equals(r[0]) && Boolean.TRUE.equals(r[1]),
            "Settings during the computer's turn waits (pending, board still showing): " + r[2]);
        capture("computer-turn-pending");
        waitFor(new java.util.concurrent.Callable<Boolean>() {
            public Boolean call() { return ui.frame.getSettingsPage() != null && ui.frame.getSettingsPage().isShowing(); }
        }, 15000);
        String atOpen = snapshot();
        final Object[] s = new Object[3];
        ui.onEdt(new Runnable() {
            public void run() {
                s[0] = ui.frame.getMatch().isComputerTurn();
                s[1] = ui.frame.isAnimating();
                s[2] = ui.frame.getMatch().getHistory().size();
            }
        });
        check(page() != null && Boolean.FALSE.equals(s[0]) && Boolean.FALSE.equals(s[1]) && (Integer) s[2] > history,
            "the page opened after the computer finished its move (history " + history + " -> " + s[2] + ")");
        UiDriver.pause(1500);
        check(atOpen.equals(snapshot()), "nothing moves while the page is open");
        key(KeyEvent.VK_ESCAPE);
        UiDriver.pause(400);
        check(gameShowing() && atOpen.equals(snapshot()), "Escape on a clean Settings page returns to the same game");
    }

    /** Alt+R / Alt+U on a page must not reach the hidden game buttons. */
    private static void hiddenMnemonics() throws Exception {
        start("Ayse", "Emre", false, 0, false, new RandomDice(9), 100, false);
        final boolean[] canRoll = new boolean[1];
        ui.onEdt(new Runnable() {
            public void run() { canRoll[0] = ui.frame.getRollButton().isEnabled(); }
        });
        String before = snapshot();
        ui.later(new Runnable() {
            public void run() { ui.frame.openLearnToPlay(); }
        });
        UiDriver.pause(500);
        key(KeyEvent.VK_ALT, KeyEvent.VK_R);
        key(KeyEvent.VK_ALT, KeyEvent.VK_H);
        key(KeyEvent.VK_ALT, KeyEvent.VK_M);
        check(canRoll[0] && before.equals(snapshot()) && !ui.frame.isGameShowing(),
            "Alt+R, Alt+H, Alt+M on the Learn page do not roll, hint or leave (Roll was enabled underneath)");
        key(KeyEvent.VK_ALT, KeyEvent.VK_B);
        UiDriver.pause(300);
        check(gameShowing() && before.equals(snapshot()), "Alt+B (Back to game) returns to the untouched game");
        key(KeyEvent.VK_ALT, KeyEvent.VK_R);
        ui.waitIdle(2000);
        check(!before.equals(snapshot()), "Alt+R works again on the game screen");
    }

    /** Settings, Learn, About and Menu/Continue many times: nothing is duplicated. */
    private static void navigationLoops() throws Exception {
        final int[] first = counts();
        String before = snapshot();
        for (int loop = 0; loop < 6; loop++) {
            ui.clickButton(ui.frame.getSettingsButton());
            UiDriver.pause(250);
            ui.clickButton(pageButton("Back to game"));
            UiDriver.pause(250);
            ui.later(new Runnable() {
                public void run() { ui.frame.openAbout(); }
            });
            UiDriver.pause(250);
            ui.clickButton(pageButton("Back to game"));
            UiDriver.pause(250);
            ui.clickButton(ui.frame.getMenuButton());
            UiDriver.pause(300);
            ui.clickButton(pageButton("Continue Game"));
            UiDriver.pause(300);
        }
        int[] last = counts();
        check(java.util.Arrays.equals(first, last), "6 loops of Settings, About and Menu > Continue: listener and screen counts unchanged "
            + java.util.Arrays.toString(first) + " -> " + java.util.Arrays.toString(last));
        check(gameShowing() && before.equals(snapshot()), "after the loops the same game continues");
    }

    private static int[] counts() {
        final int[] c = new int[8];
        ui.onEdt(new Runnable() {
            public void run() {
                GameFrame f = ui.frame;
                c[0] = f.getRollButton().getActionListeners().length;
                c[1] = f.getSettingsButton().getActionListeners().length;
                c[2] = f.getMenuButton().getActionListeners().length;
                c[3] = f.getBoardPanel().getMouseListeners().length;
                c[4] = f.getWindowFocusListeners().length;
                c[5] = ((Container) f.getContentPane().getComponent(0)).getComponentCount();
                c[6] = f.getContentPane().getComponentCount();
                c[7] = f.getGameMenuBar().getMenuCount();
            }
        });
        return c;
    }

    /** Escape with unsaved changes: Stay keeps the draft, Apply applies and leaves. */
    private static void escapeWithChanges() throws Exception {
        String before = snapshot();
        ui.clickButton(ui.frame.getSettingsButton());
        UiDriver.pause(400);
        SettingsPage p = page();
        ui.clickButton(p.getThemeCard(1));
        key(KeyEvent.VK_ESCAPE);
        UiDriver.pause(400);
        JButton stay = dialogButton("Stay");
        check(stay != null && dialogButton("Apply") != null && dialogButton("Discard") != null,
            "Escape with an unsaved theme asks Apply / Discard / Stay");
        capture("unsaved-dialog");
        if (stay == null) return;
        answerDialog("Stay", KeyEvent.VK_ESCAPE);
        final Object[] r = new Object[2];
        ui.onEdt(new Runnable() {
            public void run() {
                SettingsPage s = ui.frame.getSettingsPage();
                boolean dialog = false;
                for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isShowing()) dialog = true;
                r[0] = !dialog && s != null && s.isShowing() && s.isDirty() && s.getDraft().theme == 1;
            }
        });
        ui.onEdt(new Runnable() {
            public void run() {
                SettingsPage s = ui.frame.getSettingsPage();
                System.out.println("    state: page=" + (s != null && s.isShowing()) + " dirty=" + (s != null && s.isDirty())
                    + " draft=" + (s == null ? -1 : s.getDraft().theme) + " theme=" + ui.frame.getThemeIndex()
                    + " game=" + ui.frame.isGameShowing());
            }
        });
        check(Boolean.TRUE.equals(r[0]), "Stay keeps the page and the unsaved draft");
        reactivate();
        key(KeyEvent.VK_ESCAPE);
        JButton apply = null;
        for (int i = 0; i < 20 && apply == null; i++) {
            UiDriver.pause(100);
            apply = dialogButton("Apply");
        }
        System.out.println("    second Escape: dialog " + (apply != null ? "shown" : "not shown") + "; " + focusState());
        if (apply != null) answerDialog("Apply", KeyEvent.VK_ENTER);
        UiDriver.pause(400);
        ui.onEdt(new Runnable() {
            public void run() { r[1] = ui.frame.getThemeIndex(); }
        });
        check(gameShowing() && Integer.valueOf(1).equals(r[1]) && before.equals(snapshot()),
            "Apply in the dialog applies Midnight Emerald and returns to the same game");
        capture("game-emerald");
    }

    /** Arrow keys switch tabs; Space toggles a check box; Escape leaves. */
    private static void keyboardOnPage() throws Exception {
        ui.later(new Runnable() {
            public void run() { ui.frame.openSettingsTab(SettingsPage.APPEARANCE); }
        });
        UiDriver.pause(500);
        reactivate();
        ui.onEdt(new Runnable() {
            public void run() { ui.frame.getSettingsPage().getTabButton(0).requestFocusInWindow(); }
        });
        UiDriver.pause(200);
        key(KeyEvent.VK_RIGHT);
        key(KeyEvent.VK_RIGHT);
        final Object[] r = new Object[2];
        ui.onEdt(new Runnable() {
            public void run() { r[0] = ui.frame.getSettingsPage().getTab(); }
        });
        check(Integer.valueOf(SettingsPage.GAMEPLAY).equals(r[0]), "Right arrow twice moves Appearance -> Gameplay (" + r[0] + ")");
        key(KeyEvent.VK_ALT, KeyEvent.VK_H);
        ui.onEdt(new Runnable() {
            public void run() { r[1] = ui.frame.getSettingsPage().getDraft().hints; }
        });
        check(Boolean.FALSE.equals(r[1]), "Alt+H toggles Hint markers in the draft");
        key(KeyEvent.VK_ALT, KeyEvent.VK_C);
        UiDriver.pause(300);
        final boolean[] hints = new boolean[1];
        ui.onEdt(new Runnable() {
            public void run() { hints[0] = ui.frame.isHintEnabled(); }
        });
        check(gameShowing() && hints[0], "Alt+C (Cancel) leaves without applying the hint change");
    }

    /** Larger Text with 20-character Turkish names on both cards. */
    private static void largerTextAndLongNames() throws Exception {
        start("Ayşe Nur Karadağlıoğ", "Çağrı Şükrü Öztürkoğ", false, 0, true, new RandomDice(4), 100, true);
        final float[] font = new float[2];
        ui.onEdt(new Runnable() {
            public void run() { font[0] = ui.frame.getRollButton().getFont().getSize2D(); }
        });
        capture("long-names");
        ui.later(new Runnable() {
            public void run() { ui.frame.openSettingsTab(SettingsPage.DISPLAY); }
        });
        UiDriver.pause(500);
        SettingsPage p = page();
        JCheckBox larger = p.getLargerBox();
        Point o = larger.getLocationOnScreen();
        ui.click(new Point(o.x + 8, o.y + larger.getHeight() / 2));
        UiDriver.pause(300);
        capture("settings-display-larger-preview");
        ui.clickButton(p.getApplyButton());
        ui.clickButton(p.getBackButton());
        UiDriver.pause(500);
        final Object[] r = new Object[4];
        ui.onEdt(new Runnable() {
            public void run() {
                font[1] = ui.frame.getRollButton().getFont().getSize2D();
                PlayerCard w = ui.frame.getPlayerCard(GameState.WHITE);
                PlayerCard b = ui.frame.getPlayerCard(GameState.BLACK);
                r[0] = w.getHeight() >= w.getPreferredSize().height && b.getHeight() >= b.getPreferredSize().height;
                r[1] = w.getWidth() + "x" + w.getHeight() + " pref " + w.getPreferredSize();
                r[2] = Ui.isLargerText();
            }
        });
        check(Boolean.TRUE.equals(r[2]) && font[1] > font[0], "Larger Text applied: Roll font " + font[0] + " -> " + font[1]);
        check(Boolean.TRUE.equals(r[0]), "player cards get their full height with long names and Larger Text (" + r[1] + ")");
        capture("long-names-larger");
    }

    /** Rails, board and status strip sit inside the window without overlapping. */
    private static void layoutInsideWindow() throws Exception {
        final java.util.List<String> problems = new java.util.ArrayList<String>();
        ui.onEdt(new Runnable() {
            public void run() {
                GameFrame f = ui.frame;
                Container root = f.getContentPane();
                Rectangle all = new Rectangle(root.getSize());
                JComponent[] parts = {f.getPlayerCard(GameState.WHITE), f.getPlayerCard(GameState.BLACK), f.getBoardPanel(),
                    f.getStatusStrip(), f.getRollButton(), f.getUndoButton(), f.getConfirmButton(), f.getHintButton(),
                    f.getSettingsButton(), f.getMenuButton()};
                Rectangle[] r = new Rectangle[parts.length];
                for (int i = 0; i < parts.length; i++) {
                    r[i] = SwingUtilities.convertRectangle(parts[i].getParent(), parts[i].getBounds(), root);
                    if (!parts[i].isShowing() || !all.contains(r[i]) || r[i].width < 20 || r[i].height < 20) {
                        problems.add(parts[i].getClass().getSimpleName() + " " + r[i]);
                    }
                    for (int j = 0; j < i; j++) {
                        if (r[i].intersects(r[j])) problems.add("overlap " + i + "/" + j);
                    }
                }
                AbstractButton[] buttons = {f.getRollButton(), f.getUndoButton(), f.getConfirmButton(), f.getHintButton(),
                    f.getSettingsButton(), f.getMenuButton()};
                for (int i = 0; i < buttons.length; i++) {
                    FontMetrics fm = buttons[i].getFontMetrics(buttons[i].getFont());
                    if (fm.stringWidth(buttons[i].getText()) > buttons[i].getWidth() - 8) problems.add(buttons[i].getText() + " label clipped");
                }
                // no label cut off ("...") and no paragraph clipped on the game screen
                java.util.List<Component> everything = new java.util.ArrayList<Component>();
                collect(f.getBoardPanel().getRootPane().getContentPane(), everything);
                for (Component c : everything) {
                    if (!c.isShowing() || c instanceof StatusStrip) continue;   // the strip shows full text as a tooltip
                    if (c instanceof JLabel && ((JLabel) c).getText() != null && ((JLabel) c).getText().length() > 0
                        && c.getWidth() < c.getPreferredSize().width) {
                        problems.add("label cut off: '" + ((JLabel) c).getText() + "' " + c.getWidth() + " < " + c.getPreferredSize().width);
                    }
                    if (c instanceof Ui.Paragraph && (c.getX() + c.getWidth() > c.getParent().getWidth()
                            || c.getY() + c.getHeight() > c.getParent().getHeight())) {
                        problems.add("text outside its panel: '" + ((Ui.Paragraph) c).getText() + "' " + c.getBounds()
                            + " in " + c.getParent().getSize());
                    }
                    if (c instanceof Ui.Paragraph && c.getHeight() < c.getPreferredSize().height) {
                        problems.add("text clipped: '" + ((Ui.Paragraph) c).getText() + "' " + c.getHeight() + " < " + c.getPreferredSize().height);
                    }
                }
                problems.add(0, "board " + f.getBoardPanel().getWidth() + "x" + f.getBoardPanel().getHeight()
                    + (f.isActionLayoutCompact() ? " compact actions" : " stacked actions"));
            }
        });
        String info = problems.remove(0);
        check(problems.isEmpty(), "game screen with Larger Text: cards, board, status and 6 buttons inside the window, no overlap ("
            + info + ") " + problems);
    }

    private static void collect(Container root, java.util.List<Component> out) {
        for (Component c : root.getComponents()) {
            out.add(c);
            if (c instanceof Container) collect((Container) c, out);
        }
    }

    /** Restore Defaults, Apply, then a second window reads the same file. */
    private static void restoreDefaultsAndPersistence() throws Exception {
        ui.later(new Runnable() {
            public void run() { ui.frame.openSettingsTab(SettingsPage.APPEARANCE); }
        });
        UiDriver.pause(500);
        SettingsPage p = page();
        ui.clickButton(p.getDefaultsButton());
        UiDriver.pause(200);
        final Object[] r = new Object[3];
        ui.onEdt(new Runnable() {
            public void run() {
                SettingsPage.Draft d = ui.frame.getSettingsPage().getDraft();
                r[0] = d.theme == 0 && d.hints && d.animation && !d.larger && ui.frame.getThemeIndex() == 1 && Ui.isLargerText();
            }
        });
        check(Boolean.TRUE.equals(r[0]), "Restore Defaults changes only the draft (Royal Walnut, hints, animation, normal text)");
        ui.clickButton(p.getApplyButton());
        UiDriver.pause(300);
        // now a non-default set to test persistence: Scandinavian, hints off
        ui.clickButton(p.getThemeCard(4));
        ui.clickButton(p.getTabButton(SettingsPage.GAMEPLAY));
        ui.clickButton(p.getTabButton(SettingsPage.APPEARANCE));
        ui.onEdt(new Runnable() {
            public void run() { ui.frame.getSettingsPage().getHintBox().doClick(); }
        });
        ui.clickButton(p.getApplyButton());
        UiDriver.pause(300);
        capture("settings-scandinavian");
        Properties saved = new Properties();
        FileInputStream in = new FileInputStream(new File(System.getProperty("tavla.settings.dir"), "settings.properties"));
        saved.load(in);
        in.close();
        check("4".equals(saved.getProperty("theme")) && "false".equals(saved.getProperty("hints")),
            "settings file holds theme=4 and hints=false after Apply " + saved);
        final Object[] second = new Object[3];
        ui.onEdt(new Runnable() {
            public void run() {
                GameFrame other = new GameFrame();
                second[0] = other.getThemeIndex();
                second[1] = other.isHintEnabled();
                second[2] = Ui.isLargerText();
                other.dispose();
            }
        });
        check(Integer.valueOf(4).equals(second[0]) && Boolean.FALSE.equals(second[1]) && Boolean.FALSE.equals(second[2]),
            "a new window (restart) reads Scandinavian Minimal, hints off, normal text");
        // leave the folder at the defaults
        ui.onEdt(new Runnable() {
            public void run() { ui.frame.getSettingsPage().getDefaultsButton().doClick(); }
        });
        ui.clickButton(p.getApplyButton());
        ui.clickButton(p.getBackButton());
        UiDriver.pause(300);
    }

    /** The settings folder is a plain file: Apply must say the change was not saved. */
    private static void saveErrorCheck() throws Exception {
        ui.later(new Runnable() {
            public void run() { ui.frame.openSettingsTab(SettingsPage.APPEARANCE); }
        });
        UiDriver.pause(500);
        SettingsPage p = page();
        ui.clickButton(p.getThemeCard(1));
        ui.clickButton(p.getApplyButton());
        UiDriver.pause(300);
        final Object[] r = new Object[2];
        ui.onEdt(new Runnable() {
            public void run() {
                r[0] = ui.frame.getSettingsPage().getMessage();
                r[1] = ui.frame.getThemeIndex();
            }
        });
        check(String.valueOf(r[0]).startsWith("Applied for this session, but not saved")
            && Integer.valueOf(1).equals(r[1]), "an unwritable settings folder is reported honestly: " + r[0]);
        capture("save-error");
    }
}
