/**
 * The five board palettes as plain RGB numbers, shared by the Swing
 * desktop game (through Theme) and the browser canvas. Royal Walnut is
 * index 0 and the default. Order of colours in each row:
 * frame, field, light point, dark point, white checker, black checker, accent.
 */
public class ThemePalette {
    public static final int FRAME = 0;
    public static final int FIELD = 1;
    public static final int POINT_LIGHT = 2;
    public static final int POINT_DARK = 3;
    public static final int WHITE_CHECKER = 4;
    public static final int BLACK_CHECKER = 5;
    public static final int ACCENT = 6;

    public static final String[] NAMES = {
        "Royal Walnut", "Midnight Emerald", "Ottoman Heritage",
        "Cyber Tavla", "Scandinavian Minimal"
    };

    private static final int[][][] COLORS = {
        {{89, 53, 34}, {250, 245, 235}, {255, 255, 255}, {96, 57, 31},
         {255, 252, 244}, {56, 32, 20}, {212, 175, 103}},
        {{24, 36, 51}, {18, 89, 75}, {225, 197, 148}, {7, 59, 51},
         {246, 241, 229}, {37, 41, 50}, {231, 189, 101}},
        {{18, 109, 114}, {241, 229, 201}, {198, 161, 91}, {96, 42, 45},
         {241, 229, 201}, {73, 51, 43}, {198, 161, 91}},
        {{20, 27, 53}, {13, 24, 45}, {0, 229, 255}, {180, 92, 255},
         {246, 241, 229}, {30, 35, 55}, {255, 71, 143}},
        {{213, 180, 140}, {255, 253, 247}, {213, 180, 140}, {86, 120, 141},
         {255, 253, 247}, {39, 53, 65}, {185, 96, 72}}
    };

    public static int count() {
        return NAMES.length;
    }

    /** Returns a fresh copy so callers can never change the defaults. */
    public static int[] rgb(int theme, int role) {
        int[] c = COLORS[theme][role];
        return new int[]{c[0], c[1], c[2]};
    }

    /** Perceived brightness 0-255, used to pick readable label colours. */
    public static int brightness(int[] rgb) {
        return (rgb[0] * 299 + rgb[1] * 587 + rgb[2] * 114) / 1000;
    }
}
