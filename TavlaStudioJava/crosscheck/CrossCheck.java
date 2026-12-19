import java.io.*;
import java.util.*;

/**
 * Differential test against the original C engine. "dump N seed" writes N
 * real rolled positions from seeded random games. "eval file" prints, for
 * every position, the sorted set of end positions reachable by a legal
 * complete turn and the end positions chosen by Medium and Hard. The C
 * program crosscheck.c prints the same, so the two outputs can be diffed.
 */
public class CrossCheck {
    public static void main(String[] a) throws Exception {
        if (a[0].equals("dump")) dump(Integer.parseInt(a[1]), Long.parseLong(a[2]));
        else eval(a[1]);
    }

    static void dump(int n, long seed) {
        Random pick = new Random(seed);
        int written = 0;
        long s = seed;
        while (written < n) {
            TavlaMatch m = new TavlaMatch(new RandomDice(s++));
            m.newGame("W", "B", false, 1, false);
            GameState g = m.getGame();
            while (!m.isFinished() && written < n) {
                m.roll();
                System.out.println(line(g));
                written++;
                Move[] moves = m.legalMoves();
                while (moves.length > 0 && !m.isFinished()) {
                    m.play(moves[pick.nextInt(moves.length)]);
                    moves = m.legalMoves();
                }
                if (!m.isFinished()) m.confirm();
            }
        }
    }

    static String line(GameState g) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 24; i++) b.append(g.board[i]).append(' ');
        b.append(g.bar[0]).append(' ').append(g.bar[1]).append(' ')
         .append(g.borneOff[0]).append(' ').append(g.borneOff[1]).append(' ')
         .append(g.side).append(' ').append(g.diceCount);
        for (int i = 0; i < 4; i++) b.append(' ').append(g.dice[i]);
        return b.toString();
    }

    static String key(GameState g) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 24; i++) b.append(g.board[i]).append(',');
        b.append(g.bar[0]).append(',').append(g.bar[1]).append(',').append(g.borneOff[0]).append(',').append(g.borneOff[1]);
        return b.toString();
    }

    static GameState end(GameState start, Turn t) {
        GameState e = new GameState(start);
        GameRules r = new GameRules();
        for (int i = 0; i < t.count; i++) if (!r.applyMove(e, t.moves[i].copy())) throw new RuntimeException("illegal");
        return e;
    }

    static void eval(String file) throws Exception {
        BufferedReader in = new BufferedReader(new FileReader(file));
        String l;
        int idx = 0;
        while ((l = in.readLine()) != null) {
            String[] p = l.trim().split(" ");
            GameState g = new GameState();
            for (int i = 0; i < 24; i++) g.board[i] = Integer.parseInt(p[i]);
            g.bar[0] = Integer.parseInt(p[24]); g.bar[1] = Integer.parseInt(p[25]);
            g.borneOff[0] = Integer.parseInt(p[26]); g.borneOff[1] = Integer.parseInt(p[27]);
            g.side = Integer.parseInt(p[28]); g.diceCount = Integer.parseInt(p[29]);
            for (int i = 0; i < 4; i++) { g.dice[i] = Integer.parseInt(p[30 + i]); g.dieUsed[i] = false; }
            g.openingRoll = false;
            g.phase = GameState.COMPUTER_TURN;
            Turn[] turns = new Turn[20000];
            int n = new GameRules().generateTurns(g, turns, 20000);
            TreeSet<String> ends = new TreeSet<String>();
            for (int i = 0; i < n; i++) ends.add(key(end(g, turns[i])));
            Turn med = new StrategicComputer().choose(g, turns, n);
            Turn hard = new HardComputer().choose(g, turns, n);
            System.out.println("#" + idx++ + " ends=" + ends.size());
            for (String e : ends) System.out.println("  " + e);
            System.out.println("  medium " + (med == null ? "none" : key(end(g, med))));
            System.out.println("  hard " + (hard == null ? "none" : key(end(g, hard))));
        }
    }
}
