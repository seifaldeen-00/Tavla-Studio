import java.io.PrintStream;
import java.util.List;
import javax.swing.SwingUtilities;

/**
 * Records a deterministic text trace of real gameplay through the GameFrame
 * (the same methods the mouse and buttons call): the scripted White 3-1
 * opening played 8->5 and 6->5 with Undo in between, the computer's reply,
 * and several further turns. Running it before and after an interface change
 * and comparing the two files shows that rules, dice, pips, history and AI
 * choices did not change.
 *
 *   java -Dtavla.settings.dir=DIR -cp CLASSES GameplayTrace OUTPUT.txt
 */
public class GameplayTrace {
    private static GameFrame frame;
    private static PrintStream out;

    public static void main(String[] args) throws Exception {
        out = new PrintStream(args.length > 0 ? args[0] : "trace.txt", "UTF-8");
        SwingUtilities.invokeAndWait(new Runnable() {
            public void run() {
                frame = new GameFrame();
                frame.setTestOptions(1, true);
                frame.setAnimationEnabled(false);
                frame.setVisible(true);
            }
        });
        // Easy picks with Math.random (by design), so only the seeded Medium and
        // Hard opponents and a local game (d = -1) are compared move by move.
        for (int difficulty = -1; difficulty < 3; difficulty++) {
            if (difficulty == 0) continue;
            final int d = difficulty;
            edt(new Runnable() {
                public void run() {
                    frame.startMatch("Ayse", d < 0 ? "Emre" : "", d >= 0, Math.max(0, d), true, new RandomDice(77 + d));
                }
            });
            out.println("=== " + (d < 0 ? "local game" : "computer difficulty " + d) + ", scripted 3-1 ===");
            snapshot("start");
            click(8); click(5);
            snapshot("after 8->5");
            edt(new Runnable() { public void run() { frame.pressUndo(); } });
            snapshot("after undo");
            click(8); click(5); click(6); click(5);
            snapshot("after 8->5 6->5");
            edt(new Runnable() { public void run() { frame.pressConfirm(); } });
            for (int turn = 0; turn < 6; turn++) {
                waitForHuman();
                if (d < 0) {
                    // local game: the second person plays the hinted moves too
                    edt(new Runnable() { public void run() { frame.pressRoll(); } });
                    playHintedTurn();
                    edt(new Runnable() { public void run() { frame.pressConfirm(); } });
                }
                snapshot("computer replied (turn " + turn + ")");
                edt(new Runnable() { public void run() { frame.pressRoll(); } });
                playHintedTurn();
                snapshot("person played hinted moves (turn " + turn + ")");
                edt(new Runnable() { public void run() { frame.pressConfirm(); } });
            }
        }
        out.close();
        System.exit(0);
    }

    private static void click(final int place) {
        edt(new Runnable() { public void run() { frame.handleBoardClick(place); } });
    }

    private static void playHintedTurn() {
        for (int i = 0; i < 4; i++) {
            final boolean[] done = new boolean[1];
            edt(new Runnable() {
                public void run() {
                    TavlaMatch m = frame.getMatch();
                    if (!frame.isHumanMoving() || m.legalMoves().length == 0) { done[0] = true; return; }
                    Move h = m.hint();
                    if (h.origin >= 0) frame.handleBoardClick(h.origin + 1);
                    int side = m.getGame().side;
                    frame.handleBoardClick(h.destination == -1
                        ? (side == 0 ? BoardGeometry.WHITE_TRAY : BoardGeometry.BLACK_TRAY) : h.destination + 1);
                }
            });
            if (done[0]) return;
        }
    }

    private static void waitForHuman() {
        long end = System.currentTimeMillis() + 20000;
        while (System.currentTimeMillis() < end) {
            final boolean[] ready = new boolean[1];
            edt(new Runnable() {
                public void run() {
                    TavlaMatch m = frame.getMatch();
                    ready[0] = m.isFinished() || (!m.isComputerTurn() && m.canHumanRoll());
                }
            });
            if (ready[0]) return;
            try { Thread.sleep(20); } catch (InterruptedException e) { return; }
        }
        out.println("TIMEOUT waiting for the computer");
    }

    private static void snapshot(final String label) {
        edt(new Runnable() {
            public void run() {
                TavlaMatch m = frame.getMatch();
                GameState g = m.getGame();
                StringBuilder s = new StringBuilder();
                s.append("-- ").append(label).append('\n');
                s.append("side=").append(g.side).append(" phase=").append(g.phase)
                    .append(" dice=").append(m.diceText()).append(" used=");
                for (int i = 0; i < g.diceCount; i++) s.append(g.dieUsed[i] ? 'x' : '.');
                s.append(" pips=").append(m.pips(0)).append('/').append(m.pips(1))
                    .append(" bar=").append(g.bar[0]).append('/').append(g.bar[1])
                    .append(" off=").append(g.borneOff[0]).append('/').append(g.borneOff[1]).append('\n');
                s.append("board=");
                for (int i = 0; i < 24; i++) s.append(g.board[i]).append(i < 23 ? "," : "\n");
                s.append("buttons roll=").append(frame.getRollButton().isEnabled())
                    .append(" undo=").append(frame.getUndoButton().isEnabled())
                    .append(" confirm=").append(frame.getConfirmButton().isEnabled())
                    .append(" hint=").append(frame.getHintButton().isEnabled())
                    .append(" selected=").append(frame.getSelectedOrigin()).append('\n');
                s.append("status=").append(frame.getStatusText()).append('\n');
                List<String> h = m.getHistory();
                s.append("history(").append(h.size()).append(")=").append(h).append('\n');
                out.print(s);
            }
        });
    }

    private static void edt(Runnable r) {
        try {
            SwingUtilities.invokeAndWait(r);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
