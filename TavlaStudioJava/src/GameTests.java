public class GameTests {
    private static int checks;
    private static int failures;

    public static void main(String[] args) {
        testOpening();
        testThreeOne();
        testBarAndBearingOff();
        testComputerDoesNotMutateStart();
        testBlackMirror();
        testHitsAndBlockedEntry();
        testDoublesAndMaximumMoves();
        testHigherDie();
        testScoring();
        V6Tests.run();
        System.out.println("Java tests: " + checks + " checks, " + failures + " failures");
        if (failures > 0) {
            System.exit(1);
        }
    }

    static void check(boolean condition, String name) {
        checks++;
        if (condition) {
            System.out.println("[PASS] " + name);
        } else {
            System.out.println("[FAIL] " + name);
            failures++;
        }
    }

    private static void testOpening() {
        GameState game = new GameState();
        check(game.board[23] == 2, "opening: 2 White on 24");
        check(game.board[12] == 5, "opening: 5 White on 13");
        check(game.board[7] == 3, "opening: 3 White on 8");
        check(game.board[5] == 5, "opening: 5 White on 6");
        check(game.isValid(), "opening: 15 checker invariant");
        check(game.calculatePips(GameState.WHITE) == 167,
            "opening: White 167 pips");
        check(game.calculatePips(GameState.BLACK) == 167,
            "opening: Black 167 pips");
    }

    private static void testThreeOne() {
        GameState game = new GameState();
        game.openingRoll = false;
        game.phase = GameState.SELECT_TARGET;
        game.diceCount = 2;
        game.dice[0] = 3;
        game.dice[1] = 1;

        GameRules rules = new GameRules();
        Move[] moves = new Move[96];
        int count = rules.generateMoves(game, moves, 96);
        boolean hasEightFive = false;
        boolean hasSixFive = false;
        for (int i = 0; i < count; i++) {
            if (moves[i].origin == 7 && moves[i].destination == 4 &&
                moves[i].die == 3) hasEightFive = true;
            if (moves[i].origin == 5 && moves[i].destination == 4 &&
                moves[i].die == 1) hasSixFive = true;
        }
        check(hasEightFive, "3-1 offers 8 -> 5");
        check(hasSixFive, "3-1 offers 6 -> 5");

        GameState before = new GameState(game);
        Move first = new Move(7, 4, 3, 0);
        check(rules.applyMove(game, first), "8 -> 5 applies");
        check(game.calculatePips(GameState.WHITE) == 164,
            "White pip count falls 167 to 164");

        Move second = new Move(5, 4, 1, 1);
        check(rules.applyMove(game, second), "6 -> 5 applies");
        check(game.board[4] == 2, "point 5 contains 2 White checkers");
        check(game.calculatePips(GameState.WHITE) == 163,
            "White pip count falls 164 to 163");

        game.copyFrom(before);
        check(game.calculatePips(GameState.WHITE) == 167,
            "independent snapshot restores 167 pips");
        check(!game.dieUsed[0] && !game.dieUsed[1],
            "snapshot restores both dice as unused");
    }

    private static void testBarAndBearingOff() {
        GameState game = new GameState();
        GameRules rules = new GameRules();
        for (int i = 0; i < GameState.BOARD_POINTS; i++) {
            game.board[i] = 0;
        }
        game.board[0] = 1;
        game.borneOff[0] = 14;
        game.borneOff[1] = 15;
        game.bar[0] = 0;
        game.phase = GameState.SELECT_TARGET;
        game.diceCount = 1;
        game.dice[0] = 1;
        game.dieUsed[0] = false;
        Move bear = new Move(0, -1, 1, 0);
        check(rules.isValidMove(game, bear), "exact bearing off is valid");
        check(rules.applyMove(game, bear), "last checker bears off");
        check(game.isWinner(GameState.WHITE), "bearing off all 15 records White win");

        game.reset();
        for (int i = 0; i < GameState.BOARD_POINTS; i++) {
            game.board[i] = 0;
        }
        game.bar[0] = 1;
        game.borneOff[0] = 14;
        game.borneOff[1] = 15;
        game.board[23] = -2;
        game.board[21] = -2;
        game.phase = GameState.SELECT_TARGET;
        game.diceCount = 2;
        game.dice[0] = 1;
        game.dice[1] = 3;
        Move[] moves = new Move[96];
        check(rules.generateMoves(game, moves, 96) == 0,
            "fully blocked bar entry produces no move");
    }

    private static void testComputerDoesNotMutateStart() {
        GameState start = new GameState();
        start.phase = GameState.COMPUTER_TURN;
        start.diceCount = 2;
        start.dice[0] = 3;
        start.dice[1] = 1;
        GameRules rules = new GameRules();
        Turn[] turns = new Turn[4096];
        int count = rules.generateTurns(start, turns, 4096);
        check(count > 0, "computer receives complete turn candidates");
        GameState before = new GameState(start);
        StrategicComputer computer = new StrategicComputer();
        Turn chosen = computer.choose(start, turns, count);
        check(chosen != null && chosen.count >= 1,
            "strategic computer chooses a non-empty turn");
        boolean unchanged = true;
        for (int i = 0; i < GameState.BOARD_POINTS; i++) {
            if (start.board[i] != before.board[i]) unchanged = false;
        }
        check(unchanged, "computer strategy leaves live board unchanged");
    }

    private static void testBlackMirror() {
        GameState game = new GameState();
        game.side = GameState.BLACK;
        game.phase = GameState.SELECT_TARGET;
        game.diceCount = 2;
        game.dice[0] = 3;
        game.dice[1] = 1;
        GameRules rules = new GameRules();
        Move[] moves = new Move[96];
        int count = rules.generateMoves(game, moves, 96);
        boolean has17To20 = false;
        boolean has17To18 = false;
        for (int i = 0; i < count; i++) {
            if (moves[i].origin == 16 && moves[i].destination == 19 &&
                moves[i].die == 3) has17To20 = true;
            if (moves[i].origin == 16 && moves[i].destination == 17 &&
                moves[i].die == 1) has17To18 = true;
        }
        check(has17To20, "Black 3-1 offers point 17 to 20");
        check(has17To18, "Black 3-1 offers point 17 to 18");
        check(game.calculatePips(GameState.BLACK) == 167,
            "Black opening pip count remains 167 before moves");
    }

    private static void testHitsAndBlockedEntry() {
        GameState game = new GameState();
        for (int i = 0; i < GameState.BOARD_POINTS; i++) game.board[i] = 0;
        game.board[0] = 1;
        game.board[4] = -1;
        game.board[8] = 1;
        game.borneOff[0] = 13;
        game.borneOff[1] = 13;
        game.bar[0] = 0;
        game.bar[1] = 1;
        game.side = GameState.WHITE;
        game.phase = GameState.SELECT_TARGET;
        game.diceCount = 1;
        game.dice[0] = 4;

        GameRules rules = new GameRules();
        Move hit = new Move(8, 4, 4, 0);
        check(rules.isValidMove(game, hit), "hit move on a lone Black blot validates");
        check(rules.applyMove(game, hit), "hit move applies");
        check(game.board[4] == 1 && game.bar[1] == 2,
            "hit sends Black blot from point 5 to bar");

        GameState blocked = new GameState();
        for (int i = 0; i < GameState.BOARD_POINTS; i++) blocked.board[i] = 0;
        blocked.board[23] = -2;
        blocked.board[21] = -2;
        blocked.bar[0] = 1;
        blocked.borneOff[0] = 14;
        blocked.borneOff[1] = 15;
        blocked.side = GameState.WHITE;
        blocked.phase = GameState.SELECT_TARGET;
        blocked.diceCount = 2;
        blocked.dice[0] = 1;
        blocked.dice[1] = 3;
        Move[] moves = new Move[96];
        check(rules.generateMoves(blocked, moves, 96) == 0,
            "blocked bar entry forces a pass");
    }

    private static void testDoublesAndMaximumMoves() {
        GameState game = new GameState();
        game.openingRoll = false;
        game.phase = GameState.SELECT_TARGET;
        game.diceCount = 4;
        for (int i = 0; i < 4; i++) game.dice[i] = 2;
        GameRules rules = new GameRules();
        Turn[] turns = new Turn[4096];
        int count = rules.generateTurns(game, turns, 4096);
        check(count > 0, "double 2 produces complete turn candidates");
        for (int i = 0; i < count; i++) {
            check(turns[i].count <= 4, "double-turn sequence never exceeds four moves");
            GameState copy = new GameState(game);
            boolean legal = true;
            for (int m = 0; m < turns[i].count; m++) {
                if (!rules.applyMove(copy, turns[i].moves[m])) legal = false;
            }
            check(legal, "generated double sequence reapplies legally");
        }
        check(game.isValid(), "turn generation leaves opening position valid");
    }

    private static void testHigherDie() {
        GameState game = new GameState();
        for (int i = 0; i < GameState.BOARD_POINTS; i++) game.board[i] = 0;
        game.board[10] = 1;
        game.board[9] = -2;
        game.borneOff[0] = 14;
        game.borneOff[1] = 13;
        game.side = GameState.WHITE;
        game.phase = GameState.SELECT_TARGET;
        game.diceCount = 2;
        game.dice[0] = 1;
        game.dice[1] = 3;
        GameRules rules = new GameRules();
        Move[] moves = new Move[96];
        int count = rules.generateMoves(game, moves, 96);
        boolean foundLow = false;
        boolean foundHigh = false;
        for (int i = 0; i < count; i++) {
            if (moves[i].die == 1) foundLow = true;
            if (moves[i].die == 3) foundHigh = true;
        }
        check(foundHigh, "higher die remains a mandatory playable option");
        check(!foundLow, "lower die is excluded when only the higher die can be used");
        check(game.isValid(), "higher-die setup preserves 15-piece invariant");
    }

    private static void testScoring() {
        GameState ordinary = new GameState();
        ordinary.borneOff[0] = 15;
        ordinary.borneOff[1] = 5;
        check(ordinary.calculateWinPoints(GameState.WHITE) == 1,
            "ordinary win scores one point");

        GameState gammon = new GameState();
        for (int i = 0; i < GameState.BOARD_POINTS; i++) gammon.board[i] = 0;
        gammon.board[11] = -15;
        gammon.borneOff[0] = 15;
        gammon.borneOff[1] = 0;
        check(gammon.calculateWinPoints(GameState.WHITE) == 2,
            "gammon scores two points");

        GameState backgammon = new GameState();
        backgammon.reset();
        backgammon.borneOff[0] = 15;
        backgammon.borneOff[1] = 0;
        backgammon.board[20] = -1;
        check(backgammon.calculateWinPoints(GameState.WHITE) == 3,
            "backgammon scores three points");
    }
}
