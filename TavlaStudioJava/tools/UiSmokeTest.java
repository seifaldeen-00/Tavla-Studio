import java.awt.*;
import java.util.Random;
import javax.swing.*;

/**
 * Automated UI playthrough of the real Swing window. Board moves, Roll,
 * Confirm and Undo are performed with java.awt.Robot mouse clicks at the
 * positions where BoardPanel draws them; state is then checked through
 * TavlaMatch. Needs a display (on Linux: xvfb-run). Exits 1 on any failure.
 *
 * Usage: java -Dtavla.settings.dir=DIR -cp CLASSES UiSmokeTest [games]
 */
public class UiSmokeTest {
    private static int checks;
    private static int failures;
    private static UiDriver ui;

    static void check(boolean ok, String name) {
        checks++;
        if (!ok) failures++;
        System.out.println((ok ? "[PASS] " : "[FAIL] ") + name);
    }

    public static void main(String[] args) throws Exception {
        int games = args.length > 0 ? Integer.parseInt(args[0]) : 1;
        Dimension screen = Toolkit.getDefaultToolkit().getScreenSize();
        ui = new UiDriver(screen.width, screen.height);
        System.out.println("Screen " + screen.width + "x" + screen.height);
        testSetupScreenWithMouse();
        testPlayAsBlackWithMouse();
        testScripted31();
        testUndoSeparateRun();
        testDoubleClick();
        testThemeSwitchDuringAnimation();
        testHintAndButtons();
        testPointsAfterResize();
        testRestartDuringComputer();
        testRgbEditor();
        testLearnToPlay();
        for (int g = 0; g < games; g++) {
            playFullGame(true, TavlaMatch.EASY, 11 + g);
            playFullGame(true, TavlaMatch.MEDIUM, 21 + g);
            playFullGame(true, TavlaMatch.HARD, 31 + g);
            playFullGame(false, TavlaMatch.MEDIUM, 41 + g);
            playFullGame(true, TavlaMatch.MEDIUM, 51 + g, GameState.BLACK);
        }
        System.out.println("UI tests: " + checks + " checks, " + failures + " failures");
        System.exit(failures > 0 ? 1 : 0);
    }

    private static Component find(Container root, String text) {
        Component[] children = root.getComponents();
        for (int i = 0; i < children.length; i++) {
            Component c = children[i];
            if (c instanceof AbstractButton && text.equals(((AbstractButton) c).getText())) return c;
            if (c instanceof JLabel && text.equals(((JLabel) c).getText())) return c;
            if (c instanceof Container) {
                Component found = find((Container) c, text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static GameState state() {
        final GameState[] s = new GameState[1];
        ui.onEdt(new Runnable() {
            public void run() { s[0] = new GameState(ui.frame.getGame()); }
        });
        return s[0];
    }

    private static boolean enabled(final JButton b) {
        final boolean[] e = new boolean[1];
        ui.onEdt(new Runnable() {
            public void run() { e[0] = b.isEnabled(); }
        });
        return e[0];
    }

    private static int selected() {
        final int[] s = new int[1];
        ui.onEdt(new Runnable() {
            public void run() { s[0] = ui.frame.getSelectedOrigin(); }
        });
        return s[0];
    }

    private static void start(final boolean computer, final int difficulty, final boolean scripted,
                              final DiceSource dice, final int delay, final boolean dialogs) {
        start(computer, difficulty, scripted, dice, delay, dialogs, GameState.WHITE);
    }

    private static void start(final boolean computer, final int difficulty, final boolean scripted,
                              final DiceSource dice, final int delay, final boolean dialogs, final int human) {
        ui.onEdt(new Runnable() {
            public void run() {
                ui.frame.setTestOptions(delay, !dialogs);
                boolean aiWhite = computer && human == GameState.BLACK;
                ui.frame.startMatch(aiWhite ? "" : "Ayse", computer && !aiWhite ? "" : (aiWhite ? "Ayse" : "Emre"),
                    computer, difficulty, scripted, dice, human);
            }
        });
        UiDriver.pause(400);
    }

    // ------------------------------------------------------------------

    private static void testSetupScreenWithMouse() {
        // The program opens on the brown-and-gold main menu; New Game shows the setup card.
        final Component[] menu = new Component[1];
        ui.onEdt(new Runnable() {
            public void run() { menu[0] = find(ui.frame.getContentPane(), "New Game"); }
        });
        check(menu[0] != null && ui.frame.getJMenuBar() == null, "program opens on the main menu (New Game button)");
        if (menu[0] == null) return;
        ui.clickButton(asButton(menu[0]));
        UiDriver.pause(400);
        final Component[] parts = new Component[2];
        ui.onEdt(new Runnable() {
            public void run() {
                parts[0] = find(ui.frame.getContentPane(), "Classroom demo: White starts with 3-1");
                parts[1] = find(ui.frame.getContentPane(), "Start Game");
            }
        });
        check(parts[0] != null && parts[1] != null, "New Game shows the setup card with the demo option and Start Game");
        if (parts[0] == null || parts[1] == null) return;
        ui.clickButton(asButton(parts[0]));
        ui.clickButton(asButton(parts[1]));
        UiDriver.pause(600);
        GameState g = state();
        check(g.dice[0] == 3 && g.dice[1] == 1 && g.side == GameState.WHITE && !g.openingRoll,
            "mouse: ticking the demo box and clicking Start gives White a 3-1");
    }

    /** Setup by mouse: computer mode, "Black", demo box; the computer (White) plays the 3-1 itself. */
    private static void testPlayAsBlackWithMouse() {
        ui.onEdt(new Runnable() {
            public void run() {
                ui.frame.setTestOptions(30, true);
                ui.frame.openSetup();
            }
        });
        UiDriver.pause(400);
        final Component[] parts = new Component[4];
        ui.onEdt(new Runnable() {
            public void run() {
                Container root = ui.frame.getContentPane();
                parts[0] = find(root, "Play against the computer");
                parts[1] = find(root, "Black");
                parts[2] = find(root, "Classroom demo: White starts with 3-1");
                parts[3] = find(root, "Start Game");
            }
        });
        check(parts[0] != null && parts[1] != null && parts[2] != null && parts[3] != null,
            "setup screen offers \"You play as\" White/Black (as in the C game)");
        if (parts[0] == null || parts[1] == null || parts[2] == null || parts[3] == null) return;
        ui.clickButton(asButton(parts[0]));
        ui.clickButton(asButton(parts[1]));
        final boolean[] ticked = new boolean[1];
        ui.onEdt(new Runnable() {
            public void run() { ticked[0] = ((AbstractButton) parts[2]).isSelected(); }
        });
        if (!ticked[0]) ui.clickButton(asButton(parts[2]));
        ui.clickButton(asButton(parts[3]));
        long deadline = System.currentTimeMillis() + 15000;
        GameState g = state();
        while (System.currentTimeMillis() < deadline && !(g.side == GameState.BLACK && g.diceCount == 0)) {
            UiDriver.pause(100);
            g = state();
        }
        final String[] card = new String[1];
        final int[] aiSide = new int[1];
        ui.onEdt(new Runnable() {
            public void run() {
                aiSide[0] = ui.frame.getMatch().getComputerSide();
                card[0] = ui.frame.getMatch().getName(GameState.WHITE);
            }
        });
        check(aiSide[0] == GameState.WHITE && "Computer".equals(card[0]),
            "mouse: choosing Black makes the computer White (named Computer)");
        check(g.side == GameState.BLACK && g.calculatePips(GameState.WHITE) == 163 && enabled(ui.frame.getRollButton()),
            "mouse: the computer played the demo 3-1 by itself (White pips 163) and the person (Black) may roll");
    }

    private static JButton asButton(Component c) {
        if (c instanceof JButton) return (JButton) c;
        final AbstractButton b = (AbstractButton) c;
        JButton proxy = new JButton() {
            public Point getLocationOnScreen() { return b.getLocationOnScreen(); }
            public int getWidth() { return Math.min(30, b.getWidth()); }
            public int getHeight() { return b.getHeight(); }
        };
        return proxy;
    }

    private static void testScripted31() {
        start(false, TavlaMatch.MEDIUM, true, new RandomDice(5), 100, false);
        GameState g = state();
        check(g.calculatePips(0) == 167 && g.calculatePips(1) == 167 && g.totalCheckers(0) == 15 && g.totalCheckers(1) == 15,
            "UI 3-1: 15 checkers and 167 pips per side");
        ui.clickPlace(8);
        check(selected() == 7, "UI 3-1: mouse click on point 8 selects it");
        final Move[] from = new Move[1];
        final int[] count = new int[1];
        ui.onEdt(new Runnable() {
            public void run() {
                Move[] m = ui.frame.getMatch().legalMovesFrom(7);
                count[0] = m.length;
            }
        });
        check(count[0] == 2, "UI 3-1: two highlighted destinations (5 and 7)");
        ui.clickPlace(5);
        ui.waitIdle(3000);
        g = state();
        check(g.calculatePips(0) == 164 && g.board[4] == 1, "UI 3-1: mouse move 8 -> 5, pips 164");
        check(!enabled(ui.frame.getConfirmButton()), "UI 3-1: Confirm disabled while a die remains");
        ui.clickPlace(6);
        ui.clickPlace(5);
        ui.waitIdle(3000);
        g = state();
        check(g.calculatePips(0) == 163 && g.board[4] == 2, "UI 3-1: mouse move 6 -> 5, pips 163, point 5 protected");
        check(enabled(ui.frame.getConfirmButton()), "UI 3-1: Confirm enabled after both dice");
        ui.clickButton(ui.frame.getConfirmButton());
        UiDriver.pause(300);
        g = state();
        check(g.side == GameState.BLACK && g.phase == GameState.WAIT_ROLL && enabled(ui.frame.getRollButton()),
            "UI 3-1: Confirm hands the turn to Black, Roll enabled");
        ui.clickButton(ui.frame.getRollButton());
        UiDriver.pause(300);
        g = state();
        check(g.side == GameState.BLACK && g.diceCount >= 2 && g.phase == GameState.SELECT_SOURCE,
            "UI 3-1: Black rolls with the mouse (normal dice)");
    }

    private static void testUndoSeparateRun() {
        start(false, TavlaMatch.MEDIUM, true, new RandomDice(6), 100, false);
        ui.clickPlace(8);
        ui.clickPlace(5);
        ui.waitIdle(3000);
        ui.clickPlace(6);
        ui.clickPlace(5);
        ui.waitIdle(3000);
        check(state().calculatePips(0) == 163, "UI undo: both moves played");
        ui.clickButton(ui.frame.getUndoButton());
        UiDriver.pause(200);
        check(state().calculatePips(0) == 164, "UI undo: first Undo -> 164");
        ui.clickButton(ui.frame.getUndoButton());
        UiDriver.pause(200);
        GameState g = state();
        check(g.calculatePips(0) == 167 && g.board[7] == 3 && g.board[5] == 5 && !g.dieUsed[0] && !g.dieUsed[1],
            "UI undo: second Undo -> opening board, 167 pips, both dice unused");
        check(!enabled(ui.frame.getUndoButton()), "UI undo: Undo disabled when nothing is left");
    }

    private static void testDoubleClick() {
        start(false, TavlaMatch.MEDIUM, true, new RandomDice(7), 100, false);
        ui.clickPlace(8);
        Point p = ui.screenPoint(5);
        ui.robot.setAutoDelay(5);
        ui.click(p);
        ui.click(p);
        ui.robot.setAutoDelay(40);
        ui.waitIdle(3000);
        final int[] history = new int[1];
        ui.onEdt(new Runnable() {
            public void run() { history[0] = ui.frame.getMatch().getHistory().size(); }
        });
        GameState g = state();
        check(g.calculatePips(0) == 164 && history[0] == 2, "UI double-click on the destination applies the move once");
    }

    private static void testThemeSwitchDuringAnimation() {
        start(false, TavlaMatch.MEDIUM, true, new RandomDice(8), 500, false);
        ui.clickPlace(8);
        ui.clickPlace(5);
        final boolean[] wasAnimating = new boolean[1];
        ui.onEdt(new Runnable() {
            public void run() {
                wasAnimating[0] = ui.frame.isAnimating();
                ui.frame.selectTheme(3);
            }
        });
        ui.waitIdle(5000);
        GameState g = state();
        check(wasAnimating[0] && g.calculatePips(0) == 164 && g.board[4] == 1,
            "UI theme switch during an animated move: move applied exactly once [animating=" + wasAnimating[0]
            + " pips=" + g.calculatePips(0) + " p5=" + g.board[4] + "]");
        ui.onEdt(new Runnable() {
            public void run() { ui.frame.selectTheme(0); }
        });
    }

    private static void testHintAndButtons() {
        start(false, TavlaMatch.MEDIUM, false, new RandomDice(9), 100, false);
        check(enabled(ui.frame.getRollButton()) && !enabled(ui.frame.getUndoButton())
            && !enabled(ui.frame.getConfirmButton()) && !enabled(ui.frame.getHintButton()),
            "UI buttons before the opening roll: only Roll enabled");
        start(false, TavlaMatch.MEDIUM, true, new RandomDice(9), 100, false);
        ui.clickButton(ui.frame.getHintButton());
        UiDriver.pause(200);
        final String[] status = new String[1];
        final Move[] hint = new Move[1];
        ui.onEdt(new Runnable() {
            public void run() {
                status[0] = ui.frame.getStatusText();
                hint[0] = ui.frame.getHintMove();
            }
        });
        check(hint[0] != null && hint[0].destination == 4 && status[0].startsWith("Hint"),
            "UI Hint suggests making point 5 and selects the checker");
    }

    private static void testPointsAfterResize() {
        Dimension screen = Toolkit.getDefaultToolkit().getScreenSize();
        int[][] sizes = {{1280, 720}, {screen.width, screen.height}, {1000, 680}};
        for (int s = 0; s < sizes.length; s++) {
            final int w = Math.min(sizes[s][0], screen.width);
            final int h = Math.min(sizes[s][1], screen.height);
            ui.onEdt(new Runnable() {
                public void run() {
                    ui.frame.setSize(w, h);
                    ui.frame.validate();
                }
            });
            UiDriver.pause(500);
            start(false, TavlaMatch.MEDIUM, true, new RandomDice(10), 100, false);
            ui.clickPlace(6);
            boolean six = selected() == 5;
            ui.clickPlace(8);
            boolean eight = selected() == 7;
            ui.clickPlace(5);
            ui.waitIdle(3000);
            boolean moved = state().board[4] == 1;
            final boolean[] all = {true};
            ui.onEdt(new Runnable() {
                public void run() {
                    BoardGeometry b = ui.frame.getBoardPanel().geometry();
                    for (int p = 1; p <= 24; p++) {
                        if (b.hitTest(b.pointCenterX(p), b.checkerY(p, 0, 1)) != p) all[0] = false;
                    }
                }
            });
            boolean four = all[0];
            ui.clickPlace(24);
            boolean p24 = selected() == 23;
            check(six && eight && moved && four && p24,
                "UI " + w + "x" + h + ": mouse hits points 6, 8, 5 and 24; all 24 drawn centres (incl. 4, 5) map back on the live panel");
        }
        // back to the starting size, never larger than the screen (960x650 runs)
        final int w = Math.min(1280, screen.width);
        final int h = Math.min(720, screen.height);
        ui.onEdt(new Runnable() {
            public void run() { ui.frame.setSize(w, h); }
        });
        UiDriver.pause(400);
    }

    private static void testRestartDuringComputer() {
        start(true, TavlaMatch.HARD, false, new V6Tests.ScriptedDice(1, 6, 6, 6), 100, false);
        ui.clickButton(ui.frame.getRollButton());
        UiDriver.pause(250);
        final boolean[] aiTurn = new boolean[1];
        ui.onEdt(new Runnable() {
            public void run() {
                aiTurn[0] = ui.frame.getMatch().isComputerTurn();
                ui.frame.restartNow();
            }
        });
        UiDriver.pause(2500);
        GameState g = state();
        GameState fresh = new GameState();
        boolean opening = true;
        for (int i = 0; i < 24; i++) if (g.board[i] != fresh.board[i]) opening = false;
        check(aiTurn[0] && opening && g.openingRoll && g.phase == GameState.WAIT_ROLL,
            "UI restart while the computer is moving: no stale computer move lands on the new board [aiTurn="
            + aiTurn[0] + " opening=" + opening + " openingRoll=" + g.openingRoll + " phase=" + g.phase + "]");
    }

    private static Color accent() {
        final Color[] c = new Color[1];
        ui.onEdt(new Runnable() {
            public void run() { c[0] = GameFrame.themes()[0].accent; }
        });
        return c[0];
    }

    private static boolean gameShowing() {
        final boolean[] r = new boolean[1];
        ui.onEdt(new Runnable() {
            public void run() { r[0] = ui.frame.isGameShowing() && ui.frame.getJMenuBar() != null; }
        });
        return r[0];
    }

    /** Opens the Highlights tab from the game, as the Appearance menu does. */
    private static SettingsPage openHighlights() {
        ui.later(new Runnable() {
            public void run() { ui.frame.openRgbDialog(); }
        });
        UiDriver.pause(600);
        final SettingsPage[] p = new SettingsPage[1];
        ui.onEdt(new Runnable() {
            public void run() { p[0] = ui.frame.getSettingsPage(); }
        });
        return p[0];
    }

    private static void testRgbEditor() {
        start(false, TavlaMatch.MEDIUM, true, new RandomDice(12), 100, false);
        final Color def = GameFrame.themes()[0].defaultAccent;

        final SettingsPage page = openHighlights();
        final Object[] r = new Object[4];
        ui.onEdt(new Runnable() {
            public void run() {
                r[0] = page != null && page.isShowing() && page.getTab() == SettingsPage.HIGHLIGHTS;
                page.getSlider(0).setValue(10);
                r[1] = page.getPreviewAccent();
                r[2] = GameFrame.themes()[0].accent;
                r[3] = page.isDirty() && page.getApplyButton().isEnabled();
            }
        });
        check(Boolean.TRUE.equals(r[0]), "Appearance > Custom Highlight opens the Settings page on the Highlights tab");
        check(((Color) r[1]).getRed() == 10, "RGB: moving the red slider updates the example board at once");
        check(def.equals(r[2]), "RGB: the live game colour is not changed before Apply");
        check(Boolean.TRUE.equals(r[3]), "RGB: a change marks the page dirty and enables Apply");
        ui.clickButton(page.getCancelButton());
        UiDriver.pause(400);
        check(accent().equals(def) && gameShowing(), "RGB: Cancel discards the change and returns to the game with its menu bar");

        final SettingsPage page2 = openHighlights();
        ui.onEdt(new Runnable() {
            public void run() {
                r[0] = page2.getSlider(0).getValue() == def.getRed();
                page2.getSlider(0).setValue(20);
            }
        });
        check(Boolean.TRUE.equals(r[0]), "RGB: reopening after Cancel shows the applied colour again");
        ui.clickButton(page2.getApplyButton());
        UiDriver.pause(300);
        ui.onEdt(new Runnable() {
            public void run() {
                r[0] = !page2.isDirty() && !page2.getApplyButton().isEnabled();
                r[1] = page2.getMessage();
            }
        });
        check(accent().getRed() == 20 && Boolean.TRUE.equals(r[0]),
            "RGB: Apply uses the new colour and the page is clean again [" + r[1] + "]");
        ui.clickButton(page2.getBackButton());
        UiDriver.pause(400);
        check(gameShowing() && accent().getRed() == 20, "RGB: Back to game keeps the applied colour");

        final SettingsPage page3 = openHighlights();
        ui.onEdt(new Runnable() {
            public void run() { r[0] = find(page3, "Reset to Theme Color"); }
        });
        ui.clickButton(asButton((Component) r[0]));
        UiDriver.pause(200);
        ui.onEdt(new Runnable() {
            public void run() { r[1] = page3.getPreviewAccent(); }
        });
        check(def.equals(r[1]) && accent().getRed() == 20, "RGB: Reset to Theme Color previews the Royal Walnut default");
        ui.clickButton(page3.getApplyButton());
        UiDriver.pause(300);
        check(accent().equals(def), "RGB: Reset then Apply returns to the Royal Walnut default");
        ui.clickButton(page3.getBackButton());
        UiDriver.pause(400);
        check(gameShowing(), "RGB: back in the game after Reset");
    }

    private static void testLearnToPlay() {
        ui.later(new Runnable() {
            public void run() { ui.frame.openLearnToPlay(); }
        });
        UiDriver.pause(600);
        final Object[] r = new Object[3];
        ui.onEdt(new Runnable() {
            public void run() {
                JComponent page = ui.frame.getPageScreen();
                r[0] = page != null && page.isShowing() && find(page, "Learn to Play") != null
                    && find(page, "Bearing off") != null && ui.frame.getJMenuBar() == null;
                r[1] = page == null ? null : find(page, "Back to game");
                boolean dialog = false;
                Window[] w = Window.getWindows();
                for (int i = 0; i < w.length; i++) if (w[i] instanceof JDialog && w[i].isShowing()) dialog = true;
                r[2] = dialog;
            }
        });
        check(Boolean.TRUE.equals(r[0]) && Boolean.FALSE.equals(r[2]),
            "Learn to Play opens as a themed page (no dialog) with its rule sections");
        check(r[1] != null, "Learn to Play opened from the game offers Back to game");
        if (r[1] != null) ui.clickButton(asButton((Component) r[1]));
        UiDriver.pause(400);
        check(gameShowing(), "Learn to Play: Back returns to the live game");
    }

    // ------------------------------------------------------------------

    /** Plays a complete game; every human move is two Robot mouse clicks. */
    private static void playFullGame(boolean computer, int difficulty, long seed) {
        playFullGame(computer, difficulty, seed, GameState.WHITE);
    }

    private static void playFullGame(boolean computer, int difficulty, long seed, int human) {
        start(computer, difficulty, false, new RandomDice(seed), 3, false, human);
        ui.onEdt(new Runnable() {
            public void run() { ui.frame.setTestOptions(3, true); }
        });
        final Random pick = new Random(seed);
        final int before = ui.frame.getResultsShown();
        int clicks = 0;
        long deadline = System.currentTimeMillis() + 600000;
        String problem = null;
        while (System.currentTimeMillis() < deadline) {
            final Object[] snap = new Object[6];
            ui.onEdt(new Runnable() {
                public void run() {
                    TavlaMatch m = ui.frame.getMatch();
                    snap[0] = ui.frame.getResultsShown();
                    snap[1] = ui.frame.getRollButton().isEnabled();
                    snap[2] = ui.frame.isHumanMoving();
                    snap[3] = m.legalMoves();
                    snap[4] = ui.frame.getConfirmButton().isEnabled();
                    snap[5] = ui.frame.getSelectedOrigin();
                }
            });
            if ((Integer) snap[0] > before) break;
            Move[] legal = (Move[]) snap[3];
            if ((Boolean) snap[1]) {
                ui.clickButton(ui.frame.getRollButton());
            } else if ((Boolean) snap[2] && legal.length > 0) {
                Move m = legal[pick.nextInt(legal.length)];
                int sel = (Integer) snap[5];
                if (m.origin == -1) {
                    if (sel != -1) ui.clickPlace(BoardGeometry.BAR);
                } else if (sel != m.origin) {
                    ui.clickPlace(m.origin + 1);
                }
                int side = state().side;
                int dest = m.destination == -1
                    ? (side == GameState.WHITE ? BoardGeometry.WHITE_TRAY : BoardGeometry.BLACK_TRAY)
                    : m.destination + 1;
                ui.clickPlace(dest);
                clicks += 2;
                ui.waitIdle(2000);
                GameState g = state();
                if (g.totalCheckers(0) != 15 || g.totalCheckers(1) != 15) {
                    problem = "checker count";
                    break;
                }
            } else if ((Boolean) snap[4]) {
                ui.clickButton(ui.frame.getConfirmButton());
            } else {
                UiDriver.pause(20);
            }
        }
        final String[] result = new String[1];
        ui.onEdt(new Runnable() {
            public void run() { result[0] = ui.frame.getResultBanner(); }
        });
        String label = computer ? "vs " + TavlaMatch.DIFFICULTY_NAMES[difficulty]
            + (human == GameState.BLACK ? ", person plays Black" : "") : "local two-player";
        check(problem == null && result[0] != null && ui.frame.getResultsShown() > before,
            "UI full game " + label + " (seed " + seed + ", " + clicks + " board clicks): " + result[0]);
    }
}
