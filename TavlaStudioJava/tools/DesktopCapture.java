import java.io.File;
import javax.swing.*;

/**
 * Takes real screenshots of the running Swing game (java.awt.Robot screen
 * capture, device pixels). Every picture shows the actual program in a real
 * state; the game-over picture comes from a complete game played to the end.
 *
 * Usage (needs a display; on Linux: xvfb-run -s "-screen 0 1280x720x24"):
 *   java -Dtavla.settings.dir=DIR -cp CLASSES DesktopCapture OUTPUT_DIR [prefix]
 */
public class DesktopCapture {
    private static UiDriver ui;
    private static File dir;
    private static String prefix;

    public static void main(String[] args) throws Exception {
        dir = new File(args.length > 0 ? args[0] : "screenshots");
        prefix = args.length > 1 ? args[1] : "";
        java.awt.Dimension screen = java.awt.Toolkit.getDefaultToolkit().getScreenSize();
        ui = new UiDriver(screen.width, screen.height);
        UiDriver.pause(500);

        shot("01-main-menu");
        edt(new Runnable() {
            public void run() { ui.frame.openSetup(); }
        });
        shot("02-new-game");

        // Classroom demo: point 8 selected, then the full 3-1 opening
        start(false, 0, true, new RandomDice(3), 100);
        ui.clickPlace(8);
        UiDriver.pause(300);
        shot("03-game-point-8-selected");
        ui.clickPlace(5);
        ui.waitIdle(3000);
        ui.clickPlace(6);
        ui.clickPlace(5);
        ui.waitIdle(3000);
        UiDriver.pause(300);
        shot("04-game-after-3-1-opening");

        // Settings page, every tab, over the same live game
        page(SettingsPage.APPEARANCE);
        shot("05-settings-appearance");
        edt(new Runnable() {
            public void run() { ui.frame.getSettingsPage().getThemeCard(3).doClick(); }
        });
        scrollSettingsToBottom();
        shot("06-settings-appearance-preview-cyber");
        edt(new Runnable() {
            public void run() {
                SettingsPage p = ui.frame.getSettingsPage();
                p.getThemeCard(0).doClick();
                p.showTab(SettingsPage.HIGHLIGHTS);
                p.getSlider(0).setValue(64);
                p.getSlider(1).setValue(196);
                p.getSlider(2).setValue(255);
            }
        });
        shot("07-settings-highlights-rgb");
        edt(new Runnable() {
            public void run() { ui.frame.getSettingsPage().getCancelButton().doClick(); }
        });
        page(SettingsPage.GAMEPLAY);
        shot("08-settings-gameplay");
        edt(new Runnable() {
            public void run() {
                SettingsPage p = ui.frame.getSettingsPage();
                p.showTab(SettingsPage.DISPLAY);
                p.getLargerBox().doClick();
            }
        });
        shot("09-settings-display-larger-text");
        edt(new Runnable() {
            public void run() { ui.frame.getSettingsPage().getCancelButton().doClick(); }
        });

        edt(new Runnable() {
            public void run() { ui.frame.openLearnToPlay(); }
        });
        shot("10-learn-to-play");
        edt(new Runnable() {
            public void run() { ui.frame.openAbout(); }
        });
        shot("11-about-us");
        edt(new Runnable() {
            public void run() { ((AbstractButton) findText(ui.frame.getContentPane(), "Back to game")).doClick(); }
        });

        // a dark dialog: Game > Restart (closed without restarting)
        ui.later(new Runnable() {
            public void run() { findItem("Restart").doClick(); }
        });
        UiDriver.pause(900);
        shot("12-restart-dialog");
        ui.closeDialogs();

        // the computer moving (Hard)
        start(true, TavlaMatch.HARD, false, new V6Tests.ScriptedDice(1, 6, 4, 2, 5, 3), 100);
        ui.clickButton(ui.frame.getRollButton());
        UiDriver.pause(1100);
        shot("13-computer-turn");
        UiDriver.pause(3000);

        String[] names = {"royal-walnut", "midnight-emerald", "ottoman-heritage", "cyber-tavla", "scandinavian-minimal"};
        for (int t = 1; t < 5; t++) {
            final int index = t;
            edt(new Runnable() {
                public void run() { ui.frame.selectTheme(index); }
            });
            shot("14-theme-" + t + "-" + names[t]);
        }
        edt(new Runnable() {
            public void run() { ui.frame.selectTheme(0); }
        });

        // A complete real game against Medium, human side played by the Hint
        // move each time (fast timers), then the real result dialog.
        start(true, TavlaMatch.MEDIUM, false, new RandomDice(2026), 2);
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
                                ? (side == 0 ? BoardGeometry.WHITE_TRAY : BoardGeometry.BLACK_TRAY)
                                : h.destination + 1);
                        }
                    } else if (f.getConfirmButton().isEnabled()) {
                        f.pressConfirm();
                    }
                }
            });
            UiDriver.pause(15);
        }
        UiDriver.pause(1200);
        shot("15-result-dialog");
        ui.closeDialogs();
        UiDriver.pause(300);
        shot("16-result-board");
        System.exit(0);
    }

    private static void shot(String name) throws Exception {
        UiDriver.pause(350);
        ui.capture(new File(dir, prefix + name + ".png"));
    }

    private static void edt(Runnable r) {
        ui.onEdt(r);
        UiDriver.pause(300);
    }

    private static void page(final int tab) {
        ui.later(new Runnable() {
            public void run() { ui.frame.openSettingsTab(tab); }
        });
        UiDriver.pause(600);
    }

    private static void scrollSettingsToBottom() {
        edt(new Runnable() {
            public void run() {
                JScrollPane sp = (JScrollPane) SwingUtilities.getAncestorOfClass(JScrollPane.class,
                    ui.frame.getSettingsPage().getThemeCard(0));
                sp.getVerticalScrollBar().setValue(sp.getVerticalScrollBar().getMaximum());
            }
        });
    }

    private static java.awt.Component findText(java.awt.Container root, String text) {
        for (java.awt.Component c : root.getComponents()) {
            if (c instanceof AbstractButton && c.isShowing() && text.equals(((AbstractButton) c).getText())) return c;
            if (c instanceof java.awt.Container) {
                java.awt.Component f = findText((java.awt.Container) c, text);
                if (f != null) return f;
            }
        }
        return null;
    }

    private static JMenuItem findItem(String text) {
        JMenuBar bar = ui.frame.getJMenuBar();
        for (int i = 0; i < bar.getMenuCount(); i++) {
            JMenu m = bar.getMenu(i);
            for (int j = 0; j < m.getItemCount(); j++) {
                if (m.getItem(j) != null && text.equals(m.getItem(j).getText())) return m.getItem(j);
            }
        }
        return null;
    }

    private static void start(final boolean computer, final int difficulty,
                              final boolean scripted, final DiceSource dice, final int delay) {
        ui.onEdt(new Runnable() {
            public void run() {
                ui.frame.setTestOptions(delay, false);
                ui.frame.startMatch("Ayse", computer ? "" : "Emre", computer, difficulty, scripted, dice);
            }
        });
        UiDriver.pause(500);
    }
}
