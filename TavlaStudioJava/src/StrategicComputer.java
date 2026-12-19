/**
 * Medium ("Strategic") opponent. A Java port of computerChooseMediumTurn in
 * the original C engine (src/computer.c), with the same weights:
 * bear off +20, hit +15, new protected point +10, new adjacent pair +8,
 * +1 per pip advanced, new blot -8, broken home point -6.
 * It prefers an immediate win, then the highest score, then fewer blots,
 * then the first sequence in a fixed order, so the choice is repeatable.
 * Every candidate is replayed on a copy; the live game is never changed.
 */
public class StrategicComputer implements ComputerStrategy {
    public static final int SCORE_BEAR_OFF = 20;
    public static final int SCORE_HIT = 15;
    public static final int SCORE_NEW_POINT = 10;
    public static final int SCORE_NEW_PAIR = 8;
    public static final int SCORE_PIP = 1;
    public static final int SCORE_NEW_BLOT = -8;
    public static final int SCORE_BROKEN_HOME = -6;

    /** The evaluated result of one complete candidate turn. */
    public static class Score {
        public boolean legal;
        public boolean immediateWin;
        public int total;
        public int finalBlots;
        public int riskPer100Rolls;
        public int hardTotal;
        public GameState end;
    }

    public Turn choose(GameState start, Turn[] turns, int turnCount) {
        if (turnCount == 0) {
            return null;
        }
        Turn best = null;
        Score bestScore = null;
        for (int i = 0; i < turnCount; i++) {
            Score score = evaluate(start, turns[i]);
            if (!score.legal) {
                continue;
            }
            boolean better;
            if (best == null) {
                better = true;
            } else if (score.immediateWin != bestScore.immediateWin) {
                better = score.immediateWin;
            } else if (score.total != bestScore.total) {
                better = score.total > bestScore.total;
            } else if (score.finalBlots != bestScore.finalBlots) {
                better = score.finalBlots < bestScore.finalBlots;
            } else {
                better = comesFirst(turns[i], best);
            }
            if (better) {
                best = turns[i];
                bestScore = score;
            }
        }
        return best == null ? null : best.copy();
    }

    public static Score evaluate(GameState start, Turn turn) {
        Score result = new Score();
        GameRules rules = new GameRules();
        GameState end = new GameState(start);
        end.phase = GameState.COMPUTER_TURN;
        int side = start.side;
        int opponent = 1 - side;
        for (int m = 0; m < turn.count; m++) {
            if (end.phase == GameState.FINISHED || !rules.applyMove(end, turn.moves[m].copy())) {
                return result;
            }
        }
        result.legal = true;
        result.end = end;
        result.immediateWin = end.isWinner(side);
        int bornOff = end.borneOff[side] - start.borneOff[side];
        int hits = end.bar[opponent] - start.bar[opponent];
        int pips = start.calculatePips(side) - end.calculatePips(side);
        int newPoints = 0;
        int newBlots = 0;
        int brokenHome = 0;
        for (int point = 0; point < GameState.BOARD_POINTS; point++) {
            int before = count(start, side, point);
            int after = count(end, side, point);
            if (after == 1) result.finalBlots++;
            if (before < 2 && after >= 2) newPoints++;
            if (before != 1 && after == 1) newBlots++;
            if (isHomePoint(side, point) && before >= 2 && after < 2) brokenHome++;
        }
        int newPairs = 0;
        for (int point = 0; point < GameState.BOARD_POINTS - 1; point++) {
            boolean beforePair = count(start, side, point) >= 2 && count(start, side, point + 1) >= 2;
            boolean afterPair = count(end, side, point) >= 2 && count(end, side, point + 1) >= 2;
            if (!beforePair && afterPair) newPairs++;
        }
        result.total = bornOff * SCORE_BEAR_OFF + hits * SCORE_HIT
            + newPoints * SCORE_NEW_POINT + newPairs * SCORE_NEW_PAIR
            + pips * SCORE_PIP + newBlots * SCORE_NEW_BLOT
            + brokenHome * SCORE_BROKEN_HOME;
        return result;
    }

    public static int count(GameState state, int player, int point) {
        int value = state.board[point];
        if (player == GameState.WHITE) {
            return value > 0 ? value : 0;
        }
        return value < 0 ? -value : 0;
    }

    public static boolean isHomePoint(int player, int point) {
        return player == GameState.WHITE ? point < 6 : point >= 18;
    }

    /** Fixed ordering used only to break exact ties (same as the C engine). */
    public static boolean comesFirst(Turn a, Turn b) {
        int n = Math.min(a.count, b.count);
        for (int i = 0; i < n; i++) {
            Move x = a.moves[i];
            Move y = b.moves[i];
            if (x.origin != y.origin) return x.origin < y.origin;
            if (x.destination != y.destination) return x.destination < y.destination;
            if (x.die != y.die) return x.die < y.die;
        }
        return a.count < b.count;
    }
}
