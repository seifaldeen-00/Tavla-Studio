import java.util.Random;

/** Normal dice for real matches. Works on the desktop and in the browser. */
public class RandomDice implements DiceSource {
    private Random random;

    public RandomDice() {
        random = new Random();
    }

    /** Repeatable dice for simulations and tests. */
    public RandomDice(long seed) {
        random = new Random(seed);
    }

    public int nextDie() {
        return 1 + random.nextInt(6);
    }
}
