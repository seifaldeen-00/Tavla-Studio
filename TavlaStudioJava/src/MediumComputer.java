/** Medium difficulty uses the StrategicComputer heuristic. */
public class MediumComputer implements ComputerStrategy {
    private StrategicComputer strategic = new StrategicComputer();

    public Turn choose(GameState start, Turn[] turns, int turnCount) {
        return strategic.choose(start, turns, turnCount);
    }
}
