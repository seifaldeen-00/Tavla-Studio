/**
 * Pixel layout of the board for a given panel size. Pure arithmetic with no
 * Swing or browser types, so the desktop BoardPanel and the browser canvas
 * draw and hit-test exactly the same board.
 *
 * Points are numbered 1-24 as players see them (array index = point - 1).
 * Points 13-18 are top-left, 19-24 top-right, 12-7 bottom-left and
 * 6-1 bottom-right. Both home boards are on the right, so both bear-off
 * trays are on the right: Black's tray at the top, White's at the bottom.
 */
public class BoardGeometry {
    public static final int NONE = -1;
    public static final int WHITE_TRAY = -2;
    public static final int BLACK_TRAY = -3;
    public static final int BAR = 25;

    public int width;
    public int height;
    public int frame;
    public int trayWidth;
    public int fieldLeft;
    public int fieldRight;
    public int left;
    public int right;
    public int barLeft;
    public int barRight;
    public int top;
    public int bottom;
    public int middle;
    public int pointWidth;
    public int depth;
    public int radius;

    public BoardGeometry(int width, int height) {
        this.width = width;
        this.height = height;
        frame = clamp(Math.min(width, height) / 36, 8, 18);
        trayWidth = clamp(width / 13, 34, 76);
        fieldLeft = frame;
        fieldRight = width - frame - trayWidth;
        int band = clamp(height / 32, 12, 20);
        top = frame + band;
        bottom = height - frame - band;
        middle = (top + bottom) / 2;
        int barWidth = clamp(width / 16, 28, 64);
        int innerLeft = fieldLeft + 6;
        int innerRight = fieldRight - 6;
        pointWidth = Math.max(8, (innerRight - innerLeft - barWidth) / 12);
        left = innerLeft;
        barLeft = left + 6 * pointWidth;
        barRight = barLeft + barWidth;
        right = barRight + 6 * pointWidth;
        int half = (bottom - top) / 2;
        radius = Math.max(4, Math.min(pointWidth * 46 / 100, half / 6));
        int gap = Math.max(2 * radius + 8, half / 6);
        depth = half - gap / 2;
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }

    public boolean isTopPoint(int point) {
        return point >= 13;
    }

    public int pointCenterX(int point) {
        if (point >= 13 && point <= 18) {
            return left + (point - 13) * pointWidth + pointWidth / 2;
        }
        if (point >= 19) {
            return barRight + (point - 19) * pointWidth + pointWidth / 2;
        }
        if (point >= 7) {
            return left + (12 - point) * pointWidth + pointWidth / 2;
        }
        return barRight + (6 - point) * pointWidth + pointWidth / 2;
    }

    /** Spacing between stacked checkers so that a stack fits in the point. */
    public int stackSpacing(int drawn) {
        if (drawn <= 1) {
            return 2 * radius;
        }
        int fit = (depth - 2 * radius) / (drawn - 1);
        return Math.min(2 * radius, fit);
    }

    /** Centre y of the i-th checker (0 = outer edge) on a point. */
    public int checkerY(int point, int i, int drawn) {
        int spacing = stackSpacing(drawn);
        if (isTopPoint(point)) {
            return top + radius + i * spacing;
        }
        return bottom - radius - i * spacing;
    }

    public int barX() {
        return (barLeft + barRight) / 2;
    }

    /** White waits on the upper half of the bar, Black on the lower half. */
    public int barCheckerY(int player, int i) {
        int step = Math.min(2 * radius, Math.max(6, (depth - 2 * radius) / 4));
        if (player == GameState.WHITE) {
            return middle - radius - 10 - i * step;
        }
        return middle + radius + 10 + i * step;
    }

    public int trayX() {
        return fieldRight + 4;
    }

    public int trayInnerWidth() {
        return trayWidth - 8;
    }

    public int trayY(int player) {
        return player == GameState.BLACK ? top : middle + 4;
    }

    public int trayHeight() {
        return middle - top - 4;
    }

    public int trayCenterY(int player) {
        return trayY(player) + trayHeight() / 2;
    }

    /** Dice are drawn in the gap of the right-hand half of the board. */
    public int diceSize() {
        int gap = 2 * ((bottom - top) / 2 - depth);
        return Math.max(12, Math.min(pointWidth - 4, gap - 8));
    }

    public int diceX(int index, int count) {
        int size = diceSize();
        int total = count * size + (count - 1) * (size / 4);
        int start = (barRight + right) / 2 - total / 2;
        return start + index * (size + size / 4);
    }

    public int diceY() {
        return middle - diceSize() / 2;
    }

    /**
     * Converts a click to a point 1-24, BAR, WHITE_TRAY, BLACK_TRAY or NONE.
     * The whole half-column of a point is clickable, which keeps touch
     * targets large.
     */
    public int hitTest(int x, int y) {
        if (y < top || y > bottom) {
            return NONE;
        }
        if (x >= fieldRight && x <= width - frame) {
            return y < middle ? BLACK_TRAY : WHITE_TRAY;
        }
        if (x >= barLeft && x < barRight) {
            return BAR;
        }
        boolean upper = y < middle;
        if (x >= left && x < barLeft) {
            int col = (x - left) / pointWidth;
            return upper ? 13 + col : 12 - col;
        }
        if (x >= barRight && x < right) {
            int col = (x - barRight) / pointWidth;
            return upper ? 19 + col : 6 - col;
        }
        return NONE;
    }
}
