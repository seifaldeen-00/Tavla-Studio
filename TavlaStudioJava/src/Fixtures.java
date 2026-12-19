/**
 * Fixed-position transcript used to compare the desktop JVM build with the
 * browser (TeaVM) build. Both run exactly this code; the outputs must be
 * identical. Dice come from a small linear congruential generator so the
 * sequence does not depend on the platform's java.util.Random.
 *
 * Desktop: java -cp CLASSES Fixtures      Browser: play/?selftest=1
 */
public class Fixtures {
    /** Platform-independent dice (64-bit LCG, Knuth's MMIX constants). */
    public static class LcgDice implements DiceSource {
        private long state;

        public LcgDice(long seed) {
            state = seed;
        }

        public int nextDie() {
            state = state * 6364136223846793005L + 1442695040888963407L;
            return (int) ((state >>> 33) % 6) + 1;
        }
    }

    public static void main(String[] args) {
        System.out.print(transcript());
    }

    public static String transcript() {
        StringBuilder out = new StringBuilder();
        out.append("TAVLA FIXTURES v1\n");
        scripted(out);
        for (int seed = 1; seed <= 3; seed++) {
            game(out, seed, TavlaMatch.HARD);
        }
        game(out, 4, TavlaMatch.MEDIUM);
        out.append("checksum ").append(checksum(out.toString())).append('\n');
        return out.toString();
    }

    private static void scripted(StringBuilder out) {
        TavlaMatch m = new TavlaMatch(new LcgDice(99));
        m.newGame("White", "Computer", true, TavlaMatch.MEDIUM, true);
        out.append("3-1 start pips ").append(m.pips(0)).append(' ').append(m.pips(1)).append('\n');
        out.append("3-1 from 8: ").append(moves(m.legalMovesFrom(7))).append('\n');
        m.play(m.findMove(7, 4));
        out.append("3-1 after 8/5 pips ").append(m.pips(0)).append('\n');
        m.play(m.findMove(5, 4));
        out.append("3-1 after 6/5 pips ").append(m.pips(0)).append(" point5=").append(m.getGame().board[4]).append('\n');
        m.confirm();
        m.roll();
        out.append("AI reply dice ").append(m.diceText()).append(": ");
        Turn t = m.planComputerTurn();
        for (int i = 0; t != null && i < t.count; i++) {
            m.play(t.moves[i]);
            out.append(m.getRules().moveText(t.moves[i])).append("; ");
        }
        out.append("pips ").append(m.pips(0)).append(' ').append(m.pips(1)).append('\n');
    }

    /** White plays the Hint move each time; Black is the computer. */
    private static void game(StringBuilder out, long seed, int difficulty) {
        TavlaMatch m = new TavlaMatch(new LcgDice(seed));
        m.newGame("White", "Computer", true, difficulty, false);
        int turns = 0;
        int legalSum = 0;
        while (!m.isFinished() && turns < 1000) {
            m.roll();
            turns++;
            if (m.isComputerTurn()) {
                Turn t = m.planComputerTurn();
                for (int i = 0; t != null && i < t.count; i++) m.play(t.moves[i]);
            } else {
                legalSum += m.legalMoves().length;
                Move h = m.hint();
                while (h != null && !m.isFinished()) {
                    m.play(h);
                    h = m.legalMoves().length > 0 ? m.hint() : null;
                }
            }
            if (turns <= 6 || m.isFinished()) {
                out.append("  g").append(seed).append(" t").append(turns).append(' ')
                    .append(m.getGame().side == 0 ? "W" : "B").append(' ').append(m.diceText())
                    .append(" pips ").append(m.pips(0)).append('/').append(m.pips(1)).append('\n');
            }
            if (!m.isFinished()) m.confirm();
        }
        out.append("game ").append(seed).append(' ').append(TavlaMatch.DIFFICULTY_NAMES[difficulty])
            .append(": turns=").append(turns).append(" legalSum=").append(legalSum)
            .append(" winner=").append(m.getName(m.winner())).append(" points=").append(m.winPoints())
            .append("\n  final ").append(board(m.getGame())).append('\n');
    }

    private static String moves(Move[] list) {
        StringBuilder b = new StringBuilder();
        GameRules r = new GameRules();
        for (int i = 0; i < list.length; i++) b.append(r.moveText(list[i])).append(i + 1 < list.length ? ", " : "");
        return b.toString();
    }

    private static String board(GameState g) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 24; i++) b.append(g.board[i]).append(i < 23 ? "," : "");
        b.append(" bar ").append(g.bar[0]).append('/').append(g.bar[1]);
        b.append(" off ").append(g.borneOff[0]).append('/').append(g.borneOff[1]);
        return b.toString();
    }

    private static int checksum(String text) {
        int h = 17;
        for (int i = 0; i < text.length(); i++) h = h * 31 + text.charAt(i);
        return h;
    }
}
