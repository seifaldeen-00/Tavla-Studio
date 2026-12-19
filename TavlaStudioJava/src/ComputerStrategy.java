public interface ComputerStrategy {
    Turn choose(GameState start, Turn[] turns, int turnCount);
}
