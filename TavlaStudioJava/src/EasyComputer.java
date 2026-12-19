public class EasyComputer implements ComputerStrategy {
    public Turn choose(GameState start, Turn[] turns, int turnCount) {
        if (turnCount == 0) {
            return null;
        }
        int choice = (int) (Math.random() * turnCount);
        if (choice < 0 || choice >= turnCount) {
            choice = 0;
        }
        return turns[choice].copy();
    }
}
