public class Move {
    public int origin;
    public int destination;
    public int die;
    public int dieIndex;
    public boolean hit;

    public Move() {
    }

    public Move(int origin, int destination, int die, int dieIndex) {
        this.origin = origin;
        this.destination = destination;
        this.die = die;
        this.dieIndex = dieIndex;
    }

    public Move copy() {
        return new Move(origin, destination, die, dieIndex);
    }
}
