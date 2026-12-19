public class GameRules {
    public static final int MAX_MOVES = 4;

    public boolean canBearOff(GameState game, int player) {
        if (game.bar[player] != 0) {
            return false;
        }
        if (player == GameState.WHITE) {
            for (int i = 6; i < GameState.BOARD_POINTS; i++) {
                if (game.board[i] > 0) {
                    return false;
                }
            }
        } else {
            for (int i = 0; i < 18; i++) {
                if (game.board[i] < 0) {
                    return false;
                }
            }
        }
        return true;
    }

    public boolean isValidMove(GameState game, Move move) {
        if (move == null || game.diceCount < 1 || move.dieIndex < 0 ||
            move.dieIndex >= game.diceCount || game.dieUsed[move.dieIndex] ||
            game.dice[move.dieIndex] != move.die || move.die < 1 || move.die > 6) {
            return false;
        }
        if (move.origin < -1 || move.origin >= GameState.BOARD_POINTS ||
            move.destination < -1 || move.destination >= GameState.BOARD_POINTS) {
            return false;
        }
        int sign = game.side == GameState.WHITE ? 1 : -1;
        if (move.origin == -1) {
            if (game.bar[game.side] <= 0) {
                return false;
            }
            int expected = game.side == GameState.WHITE ? 24 - move.die : move.die - 1;
            if (move.destination != expected) {
                return false;
            }
        } else {
            if (game.bar[game.side] > 0) {
                return false;
            }
            if (game.board[move.origin] * sign <= 0) {
                return false;
            }
            if (move.destination == -1) {
                if (!canBearOff(game, game.side)) {
                    return false;
                }
                int distance = game.side == GameState.WHITE
                    ? move.origin + 1 : GameState.BOARD_POINTS - move.origin;
                if (move.die < distance) {
                    return false;
                }
                if (move.die > distance) {
                    if (game.side == GameState.WHITE) {
                        for (int i = move.origin + 1; i < GameState.BOARD_POINTS; i++) {
                            if (game.board[i] > 0) {
                                return false;
                            }
                        }
                    } else {
                        for (int i = 0; i < move.origin; i++) {
                            if (game.board[i] < 0) {
                                return false;
                            }
                        }
                    }
                }
                return true;
            }
            int expected = game.side == GameState.WHITE
                ? move.origin - move.die : move.origin + move.die;
            if (expected < 0 || expected >= GameState.BOARD_POINTS) {
                expected = -1;
            }
            if (move.destination != expected) {
                return false;
            }
        }

        if (move.destination == -1) {
            if (move.origin < 0 || !canBearOff(game, game.side)) {
                return false;
            }
            int distance = game.side == GameState.WHITE
                ? move.origin + 1 : GameState.BOARD_POINTS - move.origin;
            if (move.die < distance) {
                return false;
            }
            if (move.die > distance) {
                if (game.side == GameState.WHITE) {
                    for (int i = move.origin + 1; i < GameState.BOARD_POINTS; i++) {
                        if (game.board[i] > 0) {
                            return false;
                        }
                    }
                } else {
                    for (int i = 0; i < move.origin; i++) {
                        if (game.board[i] < 0) {
                            return false;
                        }
                    }
                }
            }
            return true;
        }

        int destinationValue = game.board[move.destination];
        return destinationValue * sign >= -1;
    }

    public boolean applyMove(GameState game, Move move) {
        if (!game.isValid() || game.phase != GameState.SELECT_TARGET &&
            game.phase != GameState.SELECT_SOURCE &&
            game.phase != GameState.COMPUTER_TURN) {
            return false;
        }
        if (!isValidMove(game, move)) {
            return false;
        }
        int sign = game.side == GameState.WHITE ? 1 : -1;
        if (move.origin == -1) {
            game.bar[game.side]--;
        } else {
            game.board[move.origin] -= sign;
        }
        if (move.destination == -1) {
            game.borneOff[game.side]++;
        } else {
            if (game.board[move.destination] == -sign) {
                game.board[move.destination] = 0;
                game.bar[1 - game.side]++;
                move.hit = true;
            }
            game.board[move.destination] += sign;
        }
        game.dieUsed[move.dieIndex] = true;
        game.turnMoves++;
        if (game.isWinner(game.side)) {
            game.phase = GameState.FINISHED;
        }
        return game.isValid();
    }

    public int generateMoves(GameState game, Move[] moves, int capacity) {
        Move[] raw = new Move[96];
        int rawCount = generateRawMoves(game, raw, 96);
        if (rawCount == 0) {
            return 0;
        }
        int remaining = 0;
        int first = 0;
        int second = 0;
        for (int i = 0; i < game.diceCount; i++) {
            if (game.dieUsed[i]) continue;
            if (remaining == 0) first = game.dice[i];
            else if (remaining == 1) second = game.dice[i];
            remaining++;
        }
        boolean enforceHigher = false;
        int highDie = 0;
        if (remaining == 2 && first != second) {
            highDie = first > second ? first : second;
            boolean highPlayable = false;
            boolean lowPlayable = false;
            for (int i = 0; i < rawCount; i++) {
                if (raw[i].die == highDie) highPlayable = true;
                else lowPlayable = true;
            }
            // Only one die can be used at all: the higher die is compulsory.
            enforceHigher = highPlayable && lowPlayable && bestRemainingRaw(game) == 1;
        }
        int result = 0;
        for (int i = 0; i < rawCount && result < capacity; i++) {
            if (!enforceHigher || raw[i].die == highDie) {
                moves[result++] = raw[i];
            }
        }
        return result;
    }

    /**
     * Moves a player may actually choose now: every move from generateMoves
     * that still allows the maximum possible number of dice to be used this
     * turn (the compulsory maximum rule). A move that wins the game is always
     * allowed. The board, menus and AI hint all use this list.
     */
    public int generateLegalMoves(GameState game, Move[] moves, int capacity) {
        Move[] candidates = new Move[96];
        int count = generateMoves(game, candidates, 96);
        if (count == 0) {
            return 0;
        }
        int best = bestRemainingMoves(game);
        int result = 0;
        for (int i = 0; i < count && result < capacity; i++) {
            GameState next = nextState(game);
            if (!applyMove(next, candidates[i].copy())) {
                continue;
            }
            if (usesAfter(game, next) == best) {
                moves[result++] = candidates[i];
            }
        }
        return result;
    }

    private GameState nextState(GameState game) {
        GameState next = new GameState(game);
        next.phase = game.phase == GameState.COMPUTER_TURN
            ? GameState.COMPUTER_TURN : GameState.SELECT_TARGET;
        return next;
    }

    /** Dice used by one move from before plus the best continuation after it. */
    private int usesAfter(GameState before, GameState after) {
        if (after.phase == GameState.FINISHED) {
            return unusedDice(before);
        }
        return 1 + bestRemainingMoves(after);
    }

    public int unusedDice(GameState game) {
        int count = 0;
        for (int i = 0; i < game.diceCount; i++) {
            if (!game.dieUsed[i]) count++;
        }
        return count;
    }

    private int generateRawMoves(GameState game, Move[] moves, int capacity) {
        if (moves == null || capacity <= 0) {
            return 0;
        }
        int count = 0;
        int sign = game.side == GameState.WHITE ? 1 : -1;
        for (int dieIndex = 0; dieIndex < game.diceCount; dieIndex++) {
            if (game.dieUsed[dieIndex]) {
                continue;
            }
            boolean duplicateDie = false;
            for (int earlier = 0; earlier < dieIndex; earlier++) {
                if (!game.dieUsed[earlier] && game.dice[earlier] == game.dice[dieIndex]) {
                    duplicateDie = true;
                }
            }
            if (duplicateDie) {
                continue;
            }
            int die = game.dice[dieIndex];
            if (game.bar[game.side] > 0) {
                int destination = game.side == GameState.WHITE ? 24 - die : die - 1;
                Move move = new Move(-1, destination, die, dieIndex);
                if (isValidMove(game, move) && count < capacity) {
                    moves[count++] = move;
                }
            } else {
                for (int origin = 0; origin < GameState.BOARD_POINTS; origin++) {
                    if (game.board[origin] * sign <= 0) {
                        continue;
                    }
                    int destination = game.side == GameState.WHITE
                        ? origin - die : origin + die;
                    if (destination < 0 || destination >= GameState.BOARD_POINTS) {
                        destination = -1;
                    }
                    Move move = new Move(origin, destination, die, dieIndex);
                    if (isValidMove(game, move) && count < capacity) {
                        moves[count++] = move;
                    }
                }
            }
        }
        return count;
    }

    public int generateTurns(GameState game, Turn[] turns, int capacity) {
        if (game == null || turns == null || capacity <= 0 || !game.isValid()) {
            return 0;
        }
        int targetUses = bestRemainingMoves(game);
        if (targetUses == 0) {
            return 0;
        }
        Turn path = new Turn();
        return collectTurns(game, path, turns, capacity, 0, targetUses);
    }

    private int collectTurns(GameState game, Turn path, Turn[] turns,
                             int capacity, int turnCount, int targetUses) {
        if (turnCount >= capacity) {
            return turnCount;
        }
        if (path.count == targetUses) {
            turns[turnCount++] = path.copy();
            return turnCount;
        }
        if (game.phase == GameState.FINISHED) {
            if (path.count > 0) {
                turns[turnCount++] = path.copy();
            }
            return turnCount;
        }

        int remainingBest = bestRemainingMoves(game);
        Move[] candidates = new Move[96];
        int candidateCount = generateMoves(game, candidates, 96);
        boolean higherRequired = path.count == 0 &&
            higherDieRequired(game, candidates, candidateCount, remainingBest);
        int highDie = 0;
        if (higherRequired) {
            for (int i = 0; i < game.diceCount; i++) {
                if (!game.dieUsed[i] && game.dice[i] > highDie) {
                    highDie = game.dice[i];
                }
            }
        }

        for (int i = 0; i < candidateCount && turnCount < capacity; i++) {
            if (higherRequired && candidates[i].die != highDie) {
                continue;
            }
            GameState next = nextState(game);
            if (!applyMove(next, candidates[i].copy())) {
                continue;
            }
            if (usesAfter(game, next) != remainingBest) {
                continue;
            }
            path.moves[path.count++] = candidates[i].copy();
            turnCount = collectTurns(next, path, turns, capacity, turnCount, targetUses);
            path.count--;
        }
        return turnCount;
    }

    private int bestRemainingRaw(GameState game) {
        if (game.phase == GameState.FINISHED) {
            return 0;
        }
        Move[] candidates = new Move[96];
        int count = generateRawMoves(game, candidates, 96);
        int best = 0;
        for (int i = 0; i < count; i++) {
            GameState next = nextState(game);
            if (!applyMove(next, candidates[i].copy())) {
                continue;
            }
            int length = 1 + bestRemainingRaw(next);
            if (length > best) {
                best = length;
            }
        }
        return best;
    }

    private int bestRemainingMoves(GameState game) {
        if (game.phase == GameState.FINISHED) {
            return 0;
        }
        Move[] candidates = new Move[96];
        int count = generateMoves(game, candidates, 96);
        int best = 0;
        for (int i = 0; i < count; i++) {
            GameState next = nextState(game);
            if (!applyMove(next, candidates[i].copy())) {
                continue;
            }
            int length = usesAfter(game, next);
            if (length > best) {
                best = length;
            }
        }
        return best;
    }

    private boolean higherDieRequired(GameState game, Move[] candidates,
                                      int candidateCount, int best) {
        int remaining = 0;
        int first = 0;
        int second = 0;
        for (int i = 0; i < game.diceCount; i++) {
            if (game.dieUsed[i]) continue;
            if (remaining == 0) first = game.dice[i];
            else if (remaining == 1) second = game.dice[i];
            remaining++;
        }
        if (best != 1 || remaining != 2 || first == second) {
            return false;
        }
        int high = first > second ? first : second;
        boolean highPlayable = false;
        boolean lowPlayable = false;
        for (int i = 0; i < candidateCount; i++) {
            if (candidates[i].die == high) highPlayable = true;
            else lowPlayable = true;
        }
        return highPlayable && lowPlayable;
    }

    public boolean allDiceUsed(GameState game) {
        for (int i = 0; i < game.diceCount; i++) {
            if (!game.dieUsed[i]) {
                return false;
            }
        }
        return true;
    }

    public String moveText(Move move) {
        String from = move.origin == -1 ? "bar" : String.valueOf(move.origin + 1);
        String to = move.destination == -1 ? "off" : String.valueOf(move.destination + 1);
        return from + " -> " + to + " (" + move.die + ")";
    }
}
