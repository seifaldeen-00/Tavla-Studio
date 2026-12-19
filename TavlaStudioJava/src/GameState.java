public class GameState {
    public static final int WHITE = 0;
    public static final int BLACK = 1;
    public static final int BOARD_POINTS = 24;
    public static final int CHECKERS = 15;

    public static final int OPENING = 0;
    public static final int WAIT_ROLL = 1;
    public static final int SELECT_SOURCE = 2;
    public static final int SELECT_TARGET = 3;
    public static final int ANIMATING = 4;
    public static final int CONFIRM_TURN = 5;
    public static final int COMPUTER_TURN = 6;
    public static final int FINISHED = 7;

    public int[] board = new int[BOARD_POINTS];
    public int[] bar = new int[2];
    public int[] borneOff = new int[2];
    public int side = WHITE;
    public int[] dice = new int[4];
    public boolean[] dieUsed = new boolean[4];
    public int diceCount;
    public int phase = WAIT_ROLL;
    public boolean openingRoll = true;
    public int turnMoves;

    public GameState() {
        reset();
    }

    public GameState(GameState source) {
        copyFrom(source);
    }

    public void reset() {
        for (int i = 0; i < BOARD_POINTS; i++) {
            board[i] = 0;
        }
        bar[0] = 0;
        bar[1] = 0;
        borneOff[0] = 0;
        borneOff[1] = 0;
        side = WHITE;
        diceCount = 0;
        openingRoll = true;
        turnMoves = 0;
        for (int i = 0; i < 4; i++) {
            dice[i] = 0;
            dieUsed[i] = false;
        }
        board[23] = 2;
        board[12] = 5;
        board[7] = 3;
        board[5] = 5;
        board[0] = -2;
        board[11] = -5;
        board[16] = -3;
        board[18] = -5;
        phase = WAIT_ROLL;
    }

    public void copyFrom(GameState source) {
        for (int i = 0; i < BOARD_POINTS; i++) {
            board[i] = source.board[i];
        }
        bar[0] = source.bar[0];
        bar[1] = source.bar[1];
        borneOff[0] = source.borneOff[0];
        borneOff[1] = source.borneOff[1];
        side = source.side;
        diceCount = source.diceCount;
        for (int i = 0; i < 4; i++) {
            dice[i] = source.dice[i];
            dieUsed[i] = source.dieUsed[i];
        }
        phase = source.phase;
        openingRoll = source.openingRoll;
        turnMoves = source.turnMoves;
    }

    public boolean isValid() {
        for (int player = 0; player < 2; player++) {
            int total = bar[player] + borneOff[player];
            if (bar[player] < 0 || bar[player] > CHECKERS ||
                borneOff[player] < 0 || borneOff[player] > CHECKERS) {
                return false;
            }
            for (int i = 0; i < BOARD_POINTS; i++) {
                if (board[i] < -CHECKERS || board[i] > CHECKERS) {
                    return false;
                }
                if (player == WHITE && board[i] > 0) {
                    total += board[i];
                } else if (player == BLACK && board[i] < 0) {
                    total -= board[i];
                }
            }
            if (total != CHECKERS) {
                return false;
            }
        }
        return true;
    }

    public int calculatePips(int player) {
        int pip = 0;
        if (player == WHITE) {
            for (int i = 0; i < BOARD_POINTS; i++) {
                if (board[i] > 0) {
                    pip += (i + 1) * board[i];
                }
            }
            pip += bar[player] * 25;
        } else {
            for (int i = 0; i < BOARD_POINTS; i++) {
                if (board[i] < 0) {
                    pip += (25 - (i + 1)) * (-board[i]);
                }
            }
            pip += bar[player] * 25;
        }
        return pip;
    }

    /** Checkers of one player on the board, on the bar and borne off. */
    public int totalCheckers(int player) {
        int total = bar[player] + borneOff[player];
        for (int i = 0; i < BOARD_POINTS; i++) {
            if (player == WHITE && board[i] > 0) total += board[i];
            if (player == BLACK && board[i] < 0) total -= board[i];
        }
        return total;
    }

    public boolean isWinner(int player) {
        return borneOff[player] == CHECKERS;
    }

    public int calculateWinPoints(int winner) {
        int loser = 1 - winner;
        if (borneOff[loser] > 0) {
            return 1;
        }
        if (bar[loser] > 0) {
            return 3;
        }
        // Backgammon: the loser still has a checker in the WINNER's home board.
        // White's home board is points 1-6 (indices 0-5); Black's is 19-24.
        if (winner == WHITE) {
            for (int i = 0; i < 6; i++) {
                if (board[i] < 0) {
                    return 3;
                }
            }
        } else {
            for (int i = 18; i < BOARD_POINTS; i++) {
                if (board[i] > 0) {
                    return 3;
                }
            }
        }
        return 2;
    }
}
