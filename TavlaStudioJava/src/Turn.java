public class Turn {
    public Move[] moves = new Move[4];
    public int count;

    public Turn() {
    }

    public Turn copy() {
        Turn result = new Turn();
        result.count = count;
        for (int i = 0; i < count; i++) {
            result.moves[i] = moves[i].copy();
        }
        return result;
    }
}
