/**
 * Hard opponent. A Java port of computerChooseHardTurn in the original C
 * engine: the Medium score minus a risk penalty. The risk is how many of
 * our blots the opponent could hit, counted over all 36 ordered dice rolls
 * (per 100 rolls), weighted by 25 and divided by 100. Ties prefer lower
 * risk, then the Medium score, then fewer blots, then a fixed order.
 * This is a bounded heuristic, not a search engine or a perfect player.
 */
public class HardComputer implements ComputerStrategy {
    public static final int RISK_WEIGHT = 25;

    public Turn choose(GameState start, Turn[] turns, int turnCount) {
        if (turnCount == 0) {
            return null;
        }
        Turn best = null;
        StrategicComputer.Score bestScore = null;
        for (int i = 0; i < turnCount; i++) {
            StrategicComputer.Score score = StrategicComputer.evaluate(start, turns[i]);
            if (!score.legal) {
                continue;
            }
            score.riskPer100Rolls = score.immediateWin ? 0 : estimateRisk(score.end, start.side);
            score.hardTotal = score.total - (score.riskPer100Rolls * RISK_WEIGHT + 50) / 100;
            boolean better;
            if (best == null) {
                better = true;
            } else if (score.immediateWin != bestScore.immediateWin) {
                better = score.immediateWin;
            } else if (score.hardTotal != bestScore.hardTotal) {
                better = score.hardTotal > bestScore.hardTotal;
            } else if (score.riskPer100Rolls != bestScore.riskPer100Rolls) {
                better = score.riskPer100Rolls < bestScore.riskPer100Rolls;
            } else if (score.total != bestScore.total) {
                better = score.total > bestScore.total;
            } else if (score.finalBlots != bestScore.finalBlots) {
                better = score.finalBlots < bestScore.finalBlots;
            } else {
                better = StrategicComputer.comesFirst(turns[i], best);
            }
            if (better) {
                best = turns[i];
                bestScore = score;
            }
        }
        return best == null ? null : best.copy();
    }

    /** Exposed blots summed over the 36 ordered rolls, scaled to 100 rolls. */
    public static int estimateRisk(GameState position, int side) {
        int exposed = 0;
        for (int d1 = 1; d1 <= 6; d1++) {
            for (int d2 = 1; d2 <= 6; d2++) {
                for (int point = 0; point < GameState.BOARD_POINTS; point++) {
                    if (canHit(position, side, point, d1, d2)) {
                        exposed++;
                    }
                }
            }
        }
        return (exposed * 100 + 18) / 36;
    }

    private static boolean canHit(GameState position, int side, int target, int d1, int d2) {
        int opponent = 1 - side;
        int direction = opponent == GameState.WHITE ? -1 : 1;
        if (StrategicComputer.count(position, side, target) != 1) {
            return false;
        }
        if (position.bar[opponent] > 0) {
            int[] dice = {d1, d2};
            for (int i = 0; i < 2; i++) {
                int entry = opponent == GameState.WHITE ? 24 - dice[i] : dice[i] - 1;
                if (entry == target) {
                    return true;
                }
                if (position.bar[opponent] == 1
                    && StrategicComputer.count(position, side, entry) < 2
                    && entry + direction * dice[1 - i] == target) {
                    return true;
                }
            }
            return false;
        }
        for (int source = 0; source < GameState.BOARD_POINTS; source++) {
            if (StrategicComputer.count(position, opponent, source) == 0) {
                continue;
            }
            int distance = direction * (target - source);
            if (distance == d1 || distance == d2) {
                return true;
            }
            if (distance != d1 + d2) {
                continue;
            }
            int m1 = source + direction * d1;
            int m2 = source + direction * d2;
            if ((m1 >= 0 && m1 < GameState.BOARD_POINTS && StrategicComputer.count(position, side, m1) < 2)
                || (m2 >= 0 && m2 < GameState.BOARD_POINTS && StrategicComputer.count(position, side, m2) < 2)) {
                return true;
            }
        }
        return false;
    }
}
