import java.util.ArrayList;
import java.util.List;

/**
 * One match of Tavla, independent of any user interface. It owns the live
 * GameState and handles rolling (including the opening roll), legal moves,
 * undo, confirming a turn, computer turns, hints, history and the result.
 *
 * The Swing GameFrame and the browser page are thin adapters around this
 * class: they draw the board, read clicks and run timers, but every rule
 * and AI decision comes from here, so both builds behave the same.
 */
public class TavlaMatch {
    public static final int EASY = 0;
    public static final int MEDIUM = 1;
    public static final int HARD = 2;
    public static final String[] DIFFICULTY_NAMES = {"Easy", "Medium (Strategic)", "Hard (Risk-aware)"};

    private final GameRules rules = new GameRules();
    private final GameState game = new GameState();
    private final GameState[] undoStack = new GameState[5];
    private int undoCount;
    private int historyAtTurnStart;
    private DiceSource dice;
    private boolean computerMode;
    private int computerSide = GameState.BLACK;
    private int humanSide = GameState.WHITE;
    private int difficulty = MEDIUM;
    private ComputerStrategy computer = new StrategicComputer();
    private final List<String> history = new ArrayList<String>();
    private final String[] names = {"White", "Black"};
    private boolean scriptedDemo;
    private String message = "Roll to begin.";

    public TavlaMatch() {
        this(new RandomDice());
    }

    public TavlaMatch(DiceSource dice) {
        this.dice = dice;
    }

    public void setDiceSource(DiceSource dice) {
        this.dice = dice;
    }

    /**
     * Starts a new game. When scripted31 is true, White starts with a fixed
     * 3-1 for the classroom demonstration; only this first roll is fixed and
     * every later roll uses the normal dice.
     */
    public void newGame(String white, String black, boolean computerMode,
                        int difficulty, boolean scripted31) {
        newGame(white, black, computerMode, difficulty, scripted31, GameState.WHITE);
    }

    /**
     * As above; humanSide chooses which colour the person plays against the
     * computer (the original C game offers "Human plays as White/Black").
     * It is ignored in local two-player games.
     */
    public void newGame(String white, String black, boolean computerMode,
                        int difficulty, boolean scripted31, int humanSide) {
        this.humanSide = humanSide == GameState.BLACK ? GameState.BLACK : GameState.WHITE;
        computerSide = 1 - this.humanSide;
        boolean computerWhite = computerMode && computerSide == GameState.WHITE;
        boolean computerBlack = computerMode && computerSide == GameState.BLACK;
        names[0] = clean(white, computerWhite ? "Computer" : "White");
        names[1] = clean(black, computerBlack ? "Computer" : "Black");
        this.computerMode = computerMode;
        this.difficulty = difficulty < EASY || difficulty > HARD ? MEDIUM : difficulty;
        computer = createComputer(this.difficulty);
        game.reset();
        undoCount = 0;
        history.clear();
        historyAtTurnStart = 0;
        scriptedDemo = scripted31;
        if (scripted31) {
            game.openingRoll = false;
            game.side = GameState.WHITE;
            setDice(3, 1);
            beginTurn();
            history.add("Demo: " + names[0] + " starts with a fixed 3-1");
            message = isComputerTurn() ? "Demo roll 3-1 for the computer (White)."
                : "Demo roll 3-1. Select point 8: points 5 and 7 are offered.";
        } else {
            message = "Roll to decide who starts.";
        }
    }

    /** Same players and settings, normal dice. */
    public void rematch() {
        newGame(names[0], names[1], computerMode, difficulty, false, humanSide);
    }

    public static ComputerStrategy createComputer(int difficulty) {
        if (difficulty == EASY) return new EasyComputer();
        if (difficulty == HARD) return new HardComputer();
        return new MediumComputer();
    }

    private static String clean(String name, String fallback) {
        if (name == null) return fallback;
        String trimmed = name.trim();
        if (trimmed.length() == 0) return fallback;
        return trimmed.length() > 20 ? trimmed.substring(0, 20) : trimmed;
    }

    // ----- state queries -------------------------------------------------

    public GameState getGame() { return game; }
    public GameRules getRules() { return rules; }
    public String getMessage() { return message; }
    public String getName(int side) { return names[side]; }
    public boolean isComputerMode() { return computerMode; }
    public int getComputerSide() { return computerSide; }
    /** The colour the person plays in a game against the computer. */
    public int getHumanSide() { return humanSide; }
    public int getDifficulty() { return difficulty; }
    public boolean isScriptedDemo() { return scriptedDemo; }
    public List<String> getHistory() { return history; }
    public int pips(int side) { return game.calculatePips(side); }
    public boolean isFinished() { return game.phase == GameState.FINISHED; }

    public boolean isRolled() {
        return game.phase == GameState.SELECT_SOURCE || game.phase == GameState.SELECT_TARGET
            || game.phase == GameState.COMPUTER_TURN;
    }

    public boolean isComputerTurn() {
        return computerMode && !isFinished() && game.side == computerSide && !game.openingRoll;
    }

    public boolean canRoll() {
        return game.phase == GameState.WAIT_ROLL && !isFinished();
    }

    /** True when a person (not the computer) may press Roll now. */
    public boolean canHumanRoll() {
        return canRoll() && !isComputerTurn();
    }

    public boolean canUndo() {
        return undoCount > 0 && !isFinished() && !isComputerTurn();
    }

    /** A turn may be confirmed only when no legal move is left. */
    public boolean canConfirm() {
        return isRolled() && !isFinished() && legalMoves().length == 0;
    }

    public boolean mustPass() {
        return isRolled() && undoCount == 0 && legalMoves().length == 0;
    }

    // ----- rolling --------------------------------------------------------

    public String roll() {
        if (!canRoll()) {
            return message;
        }
        if (game.openingRoll) {
            int white = dice.nextDie();
            int black = dice.nextDie();
            int ties = 0;
            while (white == black) {
                history.add("Opening tie " + white + "-" + black + ", roll again");
                ties++;
                white = dice.nextDie();
                black = dice.nextDie();
            }
            game.openingRoll = false;
            game.side = white > black ? GameState.WHITE : GameState.BLACK;
            setDice(Math.max(white, black), Math.min(white, black));
            beginTurn();
            history.add("Opening: " + names[0] + " " + white + ", " + names[1] + " " + black
                + " - " + names[game.side] + " starts");
            message = (ties > 0 ? "Tie" + (ties > 1 ? "s" : "") + " rerolled. " : "")
                + names[game.side] + " starts with " + diceText() + ".";
        } else {
            int first = dice.nextDie();
            int second = dice.nextDie();
            setDice(first, second);
            beginTurn();
            history.add(names[game.side] + " rolled " + diceText());
            message = names[game.side] + " rolled " + diceText() + ".";
        }
        if (legalMoves().length == 0) {
            message += " No legal move: " + (isComputerTurn() ? "the computer passes." : "press Confirm to pass.");
        }
        return message;
    }

    private void setDice(int first, int second) {
        for (int i = 0; i < 4; i++) {
            game.dice[i] = 0;
            game.dieUsed[i] = false;
        }
        if (first == second) {
            game.diceCount = 4;
            for (int i = 0; i < 4; i++) game.dice[i] = first;
        } else {
            game.diceCount = 2;
            game.dice[0] = first;
            game.dice[1] = second;
        }
    }

    private void beginTurn() {
        game.turnMoves = 0;
        game.phase = isComputerTurn() ? GameState.COMPUTER_TURN : GameState.SELECT_SOURCE;
        undoCount = 0;
        historyAtTurnStart = history.size();
    }

    public String diceText() {
        if (game.diceCount == 0) return "--";
        if (game.diceCount == 4) return game.dice[0] + "-" + game.dice[0] + " (double)";
        return game.dice[0] + "-" + game.dice[1];
    }

    // ----- moving ---------------------------------------------------------

    public Move[] legalMoves() {
        if (!isRolled() || isFinished()) {
            return new Move[0];
        }
        Move[] buffer = new Move[96];
        int count = rules.generateLegalMoves(game, buffer, 96);
        Move[] result = new Move[count];
        for (int i = 0; i < count; i++) result[i] = buffer[i];
        return result;
    }

    /** Legal moves starting at an array index, or at the bar when origin is -1. */
    public Move[] legalMovesFrom(int origin) {
        Move[] all = legalMoves();
        int count = 0;
        for (int i = 0; i < all.length; i++) if (all[i].origin == origin) count++;
        Move[] result = new Move[count];
        int n = 0;
        for (int i = 0; i < all.length; i++) if (all[i].origin == origin) result[n++] = all[i];
        return result;
    }

    /** Finds the legal move between two places; prefers the smaller die. */
    public Move findMove(int origin, int destination) {
        Move[] all = legalMoves();
        Move best = null;
        for (int i = 0; i < all.length; i++) {
            if (all[i].origin == origin && all[i].destination == destination
                && (best == null || all[i].die < best.die)) {
                best = all[i];
            }
        }
        return best == null ? null : best.copy();
    }

    /** Applies a move for the side to move, only if it is currently legal. */
    public boolean play(Move move) {
        if (move == null || !isRolled() || isFinished()) {
            return false;
        }
        Move legal = null;
        Move[] all = legalMoves();
        for (int i = 0; i < all.length; i++) {
            if (all[i].origin == move.origin && all[i].destination == move.destination
                && all[i].die == move.die) {
                legal = all[i].copy();
                break;
            }
        }
        if (legal == null || undoCount >= undoStack.length) {
            return false;
        }
        GameState before = new GameState(game);
        if (!rules.applyMove(game, legal)) {
            game.copyFrom(before);
            return false;
        }
        undoStack[undoCount++] = before;
        String text = names[before.side] + " " + rules.moveText(legal) + (legal.hit ? " hit" : "");
        history.add(text);
        if (isFinished()) {
            message = names[before.side] + " wins: " + resultName() + "!";
        } else if (legalMoves().length == 0) {
            message = text + ". Turn complete" + (isComputerTurn() ? "." : ": press Confirm.");
        } else {
            message = text + ".";
        }
        return true;
    }

    public boolean undo() {
        if (!canUndo()) {
            return false;
        }
        game.copyFrom(undoStack[--undoCount]);
        undoStack[undoCount] = null;
        if (history.size() > historyAtTurnStart) {
            history.remove(history.size() - 1);
        }
        message = "Move undone. The dice are unchanged.";
        return true;
    }

    public boolean confirm() {
        if (!canConfirm()) {
            return false;
        }
        if (game.turnMoves == 0) {
            history.add(names[game.side] + " cannot move and passes");
        }
        game.side = 1 - game.side;
        game.phase = GameState.WAIT_ROLL;
        game.turnMoves = 0;
        game.diceCount = 0;
        for (int i = 0; i < 4; i++) {
            game.dice[i] = 0;
            game.dieUsed[i] = false;
        }
        undoCount = 0;
        message = isComputerTurn() ? "Computer's turn." : names[game.side] + " to roll.";
        return true;
    }

    // ----- computer and hint --------------------------------------------

    /**
     * Chooses the computer's complete turn on a copy of the position. The
     * live game is not changed; the caller plays the returned moves one at
     * a time with play(). Returns null when there is no legal move.
     */
    public Turn planComputerTurn() {
        if (!isComputerTurn() || !isRolled()) {
            return null;
        }
        GameState copy = new GameState(game);
        Turn[] turns = new Turn[4096];
        int count = rules.generateTurns(copy, turns, 4096);
        return computer.choose(copy, turns, count);
    }

    /** Best next move for the person to move, using the Strategic heuristic. */
    public Move hint() {
        if (!isRolled() || isFinished() || isComputerTurn()) {
            return null;
        }
        GameState copy = new GameState(game);
        copy.phase = GameState.COMPUTER_TURN;
        Turn[] turns = new Turn[4096];
        int count = rules.generateTurns(copy, turns, 4096);
        Turn best = new StrategicComputer().choose(copy, turns, count);
        if (best == null || best.count == 0) {
            return null;
        }
        return best.moves[0].copy();
    }

    // ----- result ---------------------------------------------------------

    public int winner() {
        if (game.isWinner(GameState.WHITE)) return GameState.WHITE;
        if (game.isWinner(GameState.BLACK)) return GameState.BLACK;
        return -1;
    }

    public int winPoints() {
        int w = winner();
        return w < 0 ? 0 : game.calculateWinPoints(w);
    }

    public String resultName() {
        int points = winPoints();
        return points == 3 ? "backgammon (3 points)" : points == 2 ? "gammon (2 points)" : "single game (1 point)";
    }
}
