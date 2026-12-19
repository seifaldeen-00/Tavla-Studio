/**
 * V6 regression and scenario checks. Called from GameTests.main so the
 * single command "java -cp out GameTests" still runs every check and exits
 * non-zero on any failure. Plain Java only: no Swing, no files.
 */
public class V6Tests {
    private static void check(boolean condition, String name) {
        GameTests.check(condition, name);
    }

    /** Dice that return a fixed sequence, then repeat its last value. */
    static class ScriptedDice implements DiceSource {
        private int[] values;
        private int next;

        ScriptedDice(int... values) {
            this.values = values;
        }

        public int nextDie() {
            int v = values[Math.min(next, values.length - 1)];
            next++;
            return v;
        }
    }

    public static void run() {
        testGeometryAllPoints();
        testPoint24IsNotBar();
        testBackgammonUsesWinnersHome();
        testBarPriority();
        testCompulsoryMaximum();
        testWinningMoveAllowed();
        testScripted31Match();
        testScripted31UndoSeparateRun();
        testDemoRollDoesNotLeak();
        testOpeningTiesAndOrder();
        testPartialDouble();
        testForcedPassMatch();
        testBlackMirrors();
        testHintIsLegal();
        testAiPrefersWin();
        testAiMatchesCReferenceWeights();
        testHardRiskEstimate();
        testConfirmAndUndoGuards();
        testHumanPlaysBlack();
        testSimulatedGames();
    }

    private static GameState empty() {
        GameState g = new GameState();
        for (int i = 0; i < GameState.BOARD_POINTS; i++) g.board[i] = 0;
        return g;
    }

    private static boolean has(Move[] moves, int origin, int destination, int die) {
        for (int i = 0; i < moves.length; i++) {
            if (moves[i].origin == origin && moves[i].destination == destination && moves[i].die == die) return true;
        }
        return false;
    }

    private static Move[] legal(GameState g) {
        Move[] buf = new Move[96];
        int n = new GameRules().generateLegalMoves(g, buf, 96);
        Move[] r = new Move[n];
        for (int i = 0; i < n; i++) r[i] = buf[i];
        return r;
    }

    // ---- board geometry (desktop and browser share BoardGeometry) -------

    private static void testGeometryAllPoints() {
        int[][] sizes = {{806, 620}, {848, 590}, {1450, 900}, {640, 360}, {360, 260}, {1000, 520}};
        boolean allOk = true;
        String firstBad = "";
        for (int s = 0; s < sizes.length; s++) {
            BoardGeometry b = new BoardGeometry(sizes[s][0], sizes[s][1]);
            for (int p = 1; p <= 24; p++) {
                int x = b.pointCenterX(p);
                for (int i = 0; i < 5; i++) {
                    int y = b.checkerY(p, i, 5);
                    if (b.hitTest(x, y) != p) {
                        allOk = false;
                        firstBad = sizes[s][0] + "x" + sizes[s][1] + " point " + p;
                    }
                }
            }
            if (b.hitTest(b.barX(), b.barCheckerY(GameState.WHITE, 0)) != BoardGeometry.BAR) allOk = false;
            if (b.hitTest(b.trayX() + 4, b.trayCenterY(GameState.WHITE)) != BoardGeometry.WHITE_TRAY) allOk = false;
            if (b.hitTest(b.trayX() + 4, b.trayCenterY(GameState.BLACK)) != BoardGeometry.BLACK_TRAY) allOk = false;
            if (b.depth < 2 * b.radius * 3) allOk = false;
        }
        check(allOk, "geometry: every checker centre of all 24 points, bar and both trays hit-test correctly at 6 sizes " + firstBad);
        BoardGeometry b = new BoardGeometry(806, 620);
        check(b.pointCenterX(4) > b.pointCenterX(3) - b.pointWidth - 1 && b.pointCenterX(5) == b.pointCenterX(4) - b.pointWidth,
            "geometry: points 4 and 5 are adjacent columns one point-width apart");
        check(b.pointCenterX(6) > b.barRight && b.pointCenterX(7) < b.barLeft, "geometry: bar separates point 6 from point 7");
    }

    private static void testPoint24IsNotBar() {
        BoardGeometry b = new BoardGeometry(806, 620);
        check(b.hitTest(b.pointCenterX(24), b.checkerY(24, 0, 2)) == 24,
            "regression: clicking point 24 selects point 24, not the bar (old hitTest returned 24 for the bar)");
        check(BoardGeometry.BAR != 24, "regression: bar code differs from every point number");
    }

    // ---- rules regressions --------------------------------------------

    private static void testBackgammonUsesWinnersHome() {
        GameState g = empty();
        g.borneOff[0] = 15;
        g.board[20] = -15;
        check(g.calculateWinPoints(GameState.WHITE) == 2,
            "regression: Black checkers only in Black's own home = gammon (old code scored backgammon)");
        g.board[20] = -14;
        g.board[3] = -1;
        check(g.calculateWinPoints(GameState.WHITE) == 3, "Black checker left in White's home board = backgammon");
        GameState h = empty();
        h.borneOff[1] = 15;
        h.board[4] = 15;
        check(h.calculateWinPoints(GameState.BLACK) == 2, "mirror: White only in White's home when Black wins = gammon");
        h.board[4] = 14;
        h.board[22] = 1;
        check(h.calculateWinPoints(GameState.BLACK) == 3, "mirror: White checker in Black's home = backgammon");
        h.board[22] = 0;
        h.bar[0] = 1;
        check(h.calculateWinPoints(GameState.BLACK) == 3, "mirror: White checker on the bar = backgammon");
        h.bar[0] = 0;
        h.board[4] = 13;
        h.borneOff[0] = 2;
        check(h.calculateWinPoints(GameState.BLACK) == 1, "loser has borne off = single game");
    }

    private static void testBarPriority() {
        GameState g = new GameState();
        g.board[5] = 4;
        g.bar[0] = 1;
        g.phase = GameState.SELECT_SOURCE;
        g.diceCount = 2;
        g.dice[0] = 3;
        g.dice[1] = 1;
        check(!new GameRules().isValidMove(g, new Move(7, 4, 3, 0)),
            "regression: a board move is invalid while the player has a checker on the bar");
        Move[] moves = legal(g);
        boolean allBar = moves.length > 0;
        for (int i = 0; i < moves.length; i++) if (moves[i].origin != -1) allBar = false;
        check(allBar, "bar priority: every legal move enters from the bar");
        check(g.totalCheckers(0) == 15 && g.totalCheckers(1) == 15, "bar position keeps 15 checkers per side");
    }

    private static void testCompulsoryMaximum() {
        GameState g = empty();
        g.board[13] = 1;
        g.board[4] = 1;
        g.board[5] = 13;
        g.board[7] = -2;
        g.board[23] = -13;
        g.phase = GameState.SELECT_SOURCE;
        g.diceCount = 2;
        g.dice[0] = 6;
        g.dice[1] = 2;
        Move[] raw = new Move[96];
        int rawCount = new GameRules().generateMoves(g, raw, 96);
        boolean rawHasQ = false;
        for (int i = 0; i < rawCount; i++) if (raw[i].origin == 4) rawHasQ = true;
        Move[] moves = legal(g);
        check(rawHasQ, "max-dice setup: point 5 -> 3 is a single-step candidate");
        check(moves.length == 1 && has(moves, 13, 11, 2),
            "regression: only 14 -> 12 is legal because every other first move wastes the 6");
    }

    private static void testWinningMoveAllowed() {
        GameState g = empty();
        g.board[1] = 1;
        g.borneOff[0] = 14;
        g.board[23] = -15;
        g.phase = GameState.SELECT_SOURCE;
        g.diceCount = 2;
        g.dice[0] = 2;
        g.dice[1] = 1;
        Move[] moves = legal(g);
        check(has(moves, 1, -1, 2), "bearing off the last checker with one die is offered (game ends)");
        check(has(moves, 1, 0, 1), "playing the 1 first is still offered");
    }

    // ---- scripted 3-1 through TavlaMatch -------------------------------

    private static TavlaMatch scripted() {
        TavlaMatch m = new TavlaMatch(new ScriptedDice(6, 5));
        m.newGame("Ayse", "Emre", false, TavlaMatch.MEDIUM, true);
        return m;
    }

    private static void testScripted31Match() {
        TavlaMatch m = scripted();
        GameState g = m.getGame();
        check(g.totalCheckers(0) == 15 && g.totalCheckers(1) == 15, "3-1: 15 checkers per side at start");
        check(m.pips(0) == 167 && m.pips(1) == 167, "3-1: 167 pips per side at start");
        Move[] from8 = m.legalMovesFrom(7);
        check(from8.length == 2 && has(from8, 7, 4, 3) && has(from8, 7, 6, 1), "3-1: point 8 offers exactly points 5 and 7");
        check(m.play(m.findMove(7, 4)), "3-1: play 8 -> 5");
        check(m.pips(0) == 164, "3-1: pips 167 -> 164");
        check(!m.canConfirm(), "3-1: Confirm disabled while the 1 is unused");
        check(m.play(m.findMove(5, 4)), "3-1: play 6 -> 5");
        check(m.pips(0) == 163, "3-1: pips 164 -> 163");
        check(g.board[4] == 2, "3-1: point 5 holds 2 White checkers (protected)");
        check(m.canConfirm() && m.confirm(), "3-1: Confirm accepted after both dice");
        check(g.side == GameState.BLACK && g.phase == GameState.WAIT_ROLL && g.diceCount == 0,
            "3-1: turn passes to Black, waiting for a roll, dice cleared");
        check(m.getHistory().size() >= 3, "3-1: history records the demo and both moves");
    }

    private static void testScripted31UndoSeparateRun() {
        TavlaMatch m = scripted();
        GameState g = m.getGame();
        GameState start = new GameState(g);
        m.play(m.findMove(7, 4));
        m.play(m.findMove(5, 4));
        check(m.undo(), "undo run: undo 6 -> 5");
        check(m.pips(0) == 164 && g.board[5] == 5, "undo run: back to 164 pips, point 6 has 5 again");
        check(m.undo(), "undo run: undo 8 -> 5");
        boolean same = m.pips(0) == 167;
        for (int i = 0; i < 24; i++) if (g.board[i] != start.board[i]) same = false;
        check(same && !g.dieUsed[0] && !g.dieUsed[1], "undo run: opening board, 167 pips and both dice unused");
        check(!m.undo(), "undo run: nothing more to undo");
        check(g.dice[0] == 3 && g.dice[1] == 1, "undo run: dice unchanged by undo");
    }

    private static void testDemoRollDoesNotLeak() {
        TavlaMatch m = scripted();
        m.play(m.findMove(7, 4));
        m.play(m.findMove(5, 4));
        m.confirm();
        m.roll();
        GameState g = m.getGame();
        check(g.dice[0] == 6 && g.dice[1] == 5, "demo: the next roll comes from the normal dice, not 3-1");
        m.newGame("A", "B", false, TavlaMatch.MEDIUM, false);
        check(g.openingRoll && g.diceCount == 0 && g.phase == GameState.WAIT_ROLL && !m.isScriptedDemo(),
            "demo: a normal new game starts with an opening roll and no dice");
        m.rematch();
        check(g.openingRoll && !m.isScriptedDemo(), "demo: rematch never reuses the scripted roll");
    }

    private static void testOpeningTiesAndOrder() {
        TavlaMatch m = new TavlaMatch(new ScriptedDice(4, 4, 2, 2, 3, 5));
        m.newGame("W", "B", false, TavlaMatch.MEDIUM, false);
        m.roll();
        GameState g = m.getGame();
        check(g.side == GameState.BLACK && g.dice[0] == 5 && g.dice[1] == 3,
            "opening: two ties rerolled, then White 3 / Black 5 -> Black starts with 5-3");
        int ties = 0;
        for (int i = 0; i < m.getHistory().size(); i++) if (m.getHistory().get(i).startsWith("Opening tie")) ties++;
        check(ties == 2, "opening: both ties recorded in history");
        TavlaMatch w = new TavlaMatch(new ScriptedDice(5, 3));
        w.newGame("W", "B", false, TavlaMatch.MEDIUM, false);
        w.roll();
        check(w.getGame().side == GameState.WHITE && w.getGame().dice[0] == 5 && w.getGame().dice[1] == 3,
            "opening: White 5 / Black 3 -> White starts with 5-3");
        TavlaMatch c = new TavlaMatch(new ScriptedDice(1, 6));
        c.newGame("W", "B", true, TavlaMatch.EASY, false);
        c.roll();
        check(c.isComputerTurn() && c.getGame().phase == GameState.COMPUTER_TURN,
            "opening: when the computer wins the opening roll it moves first");
        check(c.canConfirm() == false && !c.canUndo(), "opening: person cannot confirm or undo the computer's turn");
        TavlaMatch d = new TavlaMatch(new ScriptedDice(2, 1, 1, 3));
        d.newGame("W", "B", false, TavlaMatch.MEDIUM, false);
        d.roll();
        GameState gd = d.getGame();
        check(has(d.legalMoves(), 7, 6, 1) && has(d.legalMoves(), 23, 21, 2), "dice order 2-1: both dice usable");
        TavlaMatch e = new TavlaMatch(new ScriptedDice(6, 5, 1, 2));
        e.newGame("W", "B", false, TavlaMatch.MEDIUM, false);
        e.roll();
        e.play(e.findMove(23, 17));
        e.play(e.findMove(17, 12));
        e.confirm();
        e.roll();
        check(gd.dice[0] == 2 && e.getGame().dice[0] == 1 && e.getGame().dice[1] == 2,
            "dice order: a later 1-2 roll is kept in the order rolled");
    }

    private static void testPartialDouble() {
        GameState g = empty();
        g.board[12] = 1;
        g.board[5] = 14;
        g.board[0] = -2;
        g.board[23] = -13;
        g.phase = GameState.SELECT_SOURCE;
        g.diceCount = 4;
        for (int i = 0; i < 4; i++) g.dice[i] = 6;
        GameRules rules = new GameRules();
        Turn[] turns = new Turn[64];
        int n = rules.generateTurns(g, turns, 64);
        check(n == 1 && turns[0].count == 1, "partial double: double 6 with only one playable 6 gives a 1-move turn");
        Move[] moves = legal(g);
        check(moves.length == 1 && has(moves, 12, 6, 6), "partial double: 13 -> 7 is the only legal move");
        GameState after = new GameState(g);
        rules.applyMove(after, moves[0].copy());
        check(legal(after).length == 0 && rules.unusedDice(after) == 3,
            "partial double: after it no move remains although three 6s are unused");
    }

    private static void testForcedPassMatch() {
        TavlaMatch m = new TavlaMatch(new ScriptedDice(6, 1, 6, 6));
        m.newGame("W", "B", false, TavlaMatch.MEDIUM, false);
        m.roll();
        GameState g = m.getGame();
        // White to move after 6-1; build a closed board for Black's next turn.
        m.play(m.findMove(12, 6));
        m.play(m.findMove(7, 6));
        m.confirm();
        for (int i = 0; i < 24; i++) g.board[i] = 0;
        g.board[0] = 2; g.board[1] = 2; g.board[2] = 2; g.board[3] = 2; g.board[4] = 2; g.board[5] = 5;
        g.bar[0] = 0;
        g.bar[1] = 1;
        g.board[23] = -14;
        m.roll();
        check(g.side == GameState.BLACK && m.legalMoves().length == 0 && m.mustPass(),
            "forced pass: Black on the bar against a closed board has no move");
        check(m.canConfirm() && m.confirm(), "forced pass: Confirm passes the turn");
        check(g.side == GameState.WHITE && m.getHistory().get(m.getHistory().size() - 1).indexOf("passes") >= 0,
            "forced pass: White to move and the pass is in the history");
    }

    private static void testBlackMirrors() {
        TavlaMatch m = new TavlaMatch(new ScriptedDice(1, 3));
        m.newGame("W", "B", false, TavlaMatch.MEDIUM, false);
        m.roll();
        GameState g = m.getGame();
        check(g.side == GameState.BLACK, "black 3-1: Black won the opening 1 vs 3");
        check(m.play(m.findMove(16, 19)) && m.play(m.findMove(18, 19)), "black 3-1: 17 -> 20 and 19 -> 20");
        check(m.pips(1) == 163 && g.board[19] == -2, "black 3-1: 167 -> 163 pips and point 20 protected");

        GameState h = empty();
        h.board[20] = -1;
        h.board[23] = -1;
        h.borneOff[1] = 13;
        h.board[0] = 15;
        h.side = GameState.BLACK;
        h.phase = GameState.SELECT_SOURCE;
        h.diceCount = 2;
        h.dice[0] = 5;
        h.dice[1] = 1;
        Move[] moves = legal(h);
        check(has(moves, 20, -1, 5) && has(moves, 23, -1, 1), "black bear-off: 21 off with a 5 (higher die), 24 off with a 1");
        check(!has(moves, 23, -1, 5), "black bear-off: a 5 cannot bear off from 24 while 21 is occupied");

        GameState k = empty();
        k.board[13] = -1;
        k.board[14] = 2;
        k.board[0] = 13;
        k.board[23] = -14;
        k.side = GameState.BLACK;
        k.phase = GameState.SELECT_SOURCE;
        k.diceCount = 2;
        k.dice[0] = 1;
        k.dice[1] = 3;
        Move[] hm = legal(k);
        boolean anyOne = false;
        for (int i = 0; i < hm.length; i++) if (hm[i].die == 1) anyOne = true;
        check(has(hm, 13, 16, 3) && !anyOne, "black higher die: blocked 1 is not offered, 14 -> 17 with the 3 is");
        GameState hit = empty();
        hit.board[10] = -1;
        hit.board[13] = 1;
        hit.board[0] = 14;
        hit.board[23] = -14;
        hit.side = GameState.BLACK;
        hit.phase = GameState.SELECT_SOURCE;
        hit.diceCount = 2;
        hit.dice[0] = 3;
        hit.dice[1] = 5;
        GameRules rules = new GameRules();
        check(rules.applyMove(hit, new Move(10, 13, 3, 0)) && hit.bar[0] == 1 && hit.board[13] == -1,
            "black hit: White blot on 14 goes to the bar");
        check(hit.totalCheckers(0) == 15 && hit.totalCheckers(1) == 15, "black hit: 15 checkers per side");
        Move[] entry = legal(new GameState(hit) {{ side = GameState.WHITE; dieUsed[0] = false; }});
        boolean barFirst = entry.length > 0;
        for (int i = 0; i < entry.length; i++) if (entry[i].origin != -1) barFirst = false;
        check(barFirst, "white after being hit must enter from the bar first");
    }

    private static void testHintIsLegal() {
        TavlaMatch m = scripted();
        Move hint = m.hint();
        check(hint != null && has(m.legalMoves(), hint.origin, hint.destination, hint.die), "hint: suggested move is legal");
        check(hint != null && ((hint.origin == 7 && hint.destination == 4) || (hint.origin == 5 && hint.destination == 4)),
            "hint: 3-1 hint makes point 5 (8/5 or 6/5)");
    }

    private static void testAiPrefersWin() {
        GameState g = empty();
        g.board[0] = 1;
        g.board[2] = 1;
        g.borneOff[0] = 13;
        g.board[23] = -15;
        g.phase = GameState.COMPUTER_TURN;
        g.diceCount = 2;
        g.dice[0] = 3;
        g.dice[1] = 1;
        GameRules rules = new GameRules();
        Turn[] turns = new Turn[64];
        int n = rules.generateTurns(g, turns, 64);
        ComputerStrategy[] ais = {new MediumComputer(), new HardComputer(), new StrategicComputer()};
        for (int a = 0; a < ais.length; a++) {
            Turn t = ais[a].choose(new GameState(g), turns, n);
            GameState end = new GameState(g);
            for (int i = 0; t != null && i < t.count; i++) rules.applyMove(end, t.moves[i].copy());
            check(end.isWinner(GameState.WHITE), "AI " + ais[a].getClass().getName() + " takes the winning bear-off");
        }
    }

    private static void testAiMatchesCReferenceWeights() {
        // Opening 3-1 for White: C Medium picks 8/5 6/5 (new point +10, pips +4, pair 5-6 +8).
        GameState g = new GameState();
        g.phase = GameState.COMPUTER_TURN;
        g.diceCount = 2;
        g.dice[0] = 3;
        g.dice[1] = 1;
        GameRules rules = new GameRules();
        Turn[] turns = new Turn[256];
        int n = rules.generateTurns(g, turns, 256);
        Turn t = new StrategicComputer().choose(g, turns, n);
        GameState end = new GameState(g);
        for (int i = 0; i < t.count; i++) rules.applyMove(end, t.moves[i].copy());
        check(end.board[4] == 2, "Medium AI answers the opening 3-1 by making point 5");
        StrategicComputer.Score s = StrategicComputer.evaluate(g, t);
        check(s.total == 4 + 10 + 8, "Medium score for 8/5 6/5 = 4 pips + 10 point + 8 pair = 22");
        // Hit bonus: the corrected scorer rewards hitting (old Hard penalised it).
        GameState h = empty();
        h.board[8] = 2;
        h.board[4] = -1;
        h.board[5] = 13;
        h.board[23] = -14;
        h.phase = GameState.COMPUTER_TURN;
        h.diceCount = 2;
        h.dice[0] = 4;
        h.dice[1] = 4;
        h.diceCount = 4;
        h.dice[2] = 4;
        h.dice[3] = 4;
        Turn[] ht = new Turn[512];
        int hn = rules.generateTurns(h, ht, 512);
        Turn hard = new HardComputer().choose(new GameState(h), ht, hn);
        GameState he = new GameState(h);
        for (int i = 0; i < hard.count; i++) rules.applyMove(he, hard.moves[i].copy());
        check(he.bar[1] == 1, "regression: Hard AI hits the lone blot when it is free to do so");
    }

    private static void testHardRiskEstimate() {
        GameState safe = new GameState();
        check(HardComputer.estimateRisk(safe, GameState.WHITE) == 0, "Hard risk: opening position has no White blots at risk");
        GameState blot = new GameState();
        blot.board[5] = 4;
        blot.board[4] = 1;
        int direct = HardComputer.estimateRisk(blot, GameState.WHITE);
        check(direct > 0, "Hard risk: a blot within reach of Black has positive risk (" + direct + " per 100 rolls)");
    }

    private static void testConfirmAndUndoGuards() {
        TavlaMatch m = new TavlaMatch(new ScriptedDice(5, 2));
        m.newGame("W", "B", false, TavlaMatch.MEDIUM, false);
        check(!m.canConfirm() && !m.canUndo(), "guards: Confirm and Undo disabled before rolling");
        m.roll();
        check(!m.canConfirm(), "guards: Confirm disabled while moves remain");
        check(!m.play(new Move(0, 5, 5, 0)), "guards: a move of the opponent's checker is rejected");
        check(!m.play(new Move(7, 0, 5, 0)), "guards: a wrong distance is rejected");
        check(m.roll().length() > 0 && m.getGame().dice[0] == 5, "guards: rolling twice in a turn changes nothing");
    }

    // ---- full automated games ----------------------------------------

    /** The original C game lets the person play Black; the computer is then White. */
    private static void testHumanPlaysBlack() {
        TavlaMatch m = new TavlaMatch(new ScriptedDice(new int[]{5, 2, 6, 4}));
        m.newGame("", "Ayse", true, TavlaMatch.MEDIUM, true, GameState.BLACK);
        check(m.getComputerSide() == GameState.WHITE && m.getHumanSide() == GameState.BLACK,
            "person as Black: the computer plays White");
        check(m.getName(0).equals("Computer"), "person as Black: a blank White name becomes \"Computer\"");
        check(m.getName(1).equals("Ayse"), "person as Black: the person's name is kept");
        check(m.isComputerTurn() && m.isRolled() && !m.canHumanRoll(),
            "person as Black + demo: the computer (White) owns the fixed 3-1 and the person cannot roll");
        check(m.hint() == null, "person as Black: no hint during the computer's turn");
        Turn t = m.planComputerTurn();
        boolean played = t != null && t.count == 2;
        for (int i = 0; played && i < t.count; i++) played = m.play(t.moves[i]);
        check(played && m.canConfirm() && m.confirm(), "person as Black: the computer plays and confirms its 3-1");
        check(m.getGame().side == GameState.BLACK && !m.isComputerTurn() && m.canHumanRoll(),
            "person as Black: after the computer's turn the person rolls");
        m.roll();
        check(m.legalMoves().length > 0 && m.getGame().side == GameState.BLACK && !m.isComputerTurn(),
            "person as Black: the person gets Black's legal moves");
        m.rematch();
        check(m.getComputerSide() == GameState.WHITE && !m.isScriptedDemo(), "person as Black: rematch keeps the colours, normal dice");
        TavlaMatch local = new TavlaMatch(new RandomDice(3));
        local.newGame("A", "B", false, TavlaMatch.MEDIUM, false, GameState.BLACK);
        check(!local.isComputerMode() && local.getName(0).equals("A"), "local game ignores the colour choice");
    }

    private static void testSimulatedGames() {
        String[] labels = {"Easy", "Medium", "Hard"};
        int totalGames = 0;
        for (int diff = 0; diff < 3; diff++) {
            for (int seed = 1; seed <= 6; seed++) {
                totalGames++;
                String result = simulate(true, diff, seed * 31 + diff);
                check(result.startsWith("OK"), "simulated full game vs " + labels[diff] + " AI seed " + seed + ": " + result);
            }
        }
        for (int seed = 1; seed <= 4; seed++) {
            totalGames++;
            String result = simulate(false, TavlaMatch.MEDIUM, 900 + seed);
            check(result.startsWith("OK"), "simulated local two-player game seed " + seed + ": " + result);
        }
        for (int diff = 0; diff < 3; diff++) {
            totalGames++;
            String result = simulate(true, diff, 700 + diff, GameState.BLACK);
            check(result.startsWith("OK"), "simulated full game, person plays Black vs " + labels[diff] + " AI (computer White): " + result);
        }
        check(totalGames == 25, "25 complete automated games were played");
    }

    /**
     * Plays one game to the end. The person's side picks a random legal move
     * each step; the computer side uses planComputerTurn. Every step checks
     * 15 checkers per side, that planning did not change the live game, and
     * that every computer move was accepted as legal.
     */
    static String simulate(boolean computerMode, int difficulty, long seed) {
        return simulate(computerMode, difficulty, seed, GameState.WHITE);
    }

    static String simulate(boolean computerMode, int difficulty, long seed, int humanSide) {
        TavlaMatch m = new TavlaMatch(new RandomDice(seed));
        java.util.Random pick = new java.util.Random(seed + 7);
        m.newGame("P", "Q", computerMode, difficulty, false, humanSide);
        GameState g = m.getGame();
        int turns = 0;
        int aiTurns = 0;
        while (!m.isFinished() && turns < 2000) {
            if (m.canRoll()) {
                m.roll();
                turns++;
            }
            if (m.isComputerTurn()) {
                if (g.side != m.getComputerSide()) return "FAIL computer moved the person's colour";
                GameState before = new GameState(g);
                Turn t = m.planComputerTurn();
                for (int i = 0; i < 24; i++) if (g.board[i] != before.board[i]) return "FAIL planning mutated the board";
                if (g.phase != before.phase || g.dieUsed[0] != before.dieUsed[0]) return "FAIL planning mutated dice/phase";
                aiTurns++;
                for (int i = 0; t != null && i < t.count; i++) {
                    if (!m.play(t.moves[i])) return "FAIL computer move rejected: " + new GameRules().moveText(t.moves[i]);
                    if (g.totalCheckers(0) != 15 || g.totalCheckers(1) != 15) return "FAIL checker count";
                }
            } else {
                Move[] moves = m.legalMoves();
                while (moves.length > 0 && !m.isFinished()) {
                    if (!m.play(moves[pick.nextInt(moves.length)])) return "FAIL legal move rejected";
                    if (g.totalCheckers(0) != 15 || g.totalCheckers(1) != 15) return "FAIL checker count";
                    moves = m.legalMoves();
                }
            }
            if (m.isFinished()) break;
            if (!m.confirm()) return "FAIL confirm refused at turn " + turns;
        }
        if (!m.isFinished()) return "FAIL no winner after " + turns + " turns";
        int w = m.winner();
        int points = m.winPoints();
        if (points < 1 || points > 3) return "FAIL points";
        return "OK winner=" + m.getName(w) + " " + points + "pt turns=" + turns + " aiTurns=" + aiTurns;
    }
}
