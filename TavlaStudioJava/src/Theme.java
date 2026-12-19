import java.awt.Color;

/** AWT colours for one board palette, built from the shared ThemePalette. */
public class Theme {
    public String name;
    public int index;
    public Color frame;
    public Color field;
    public Color pointLight;
    public Color pointDark;
    public Color whiteChecker;
    public Color blackChecker;
    public Color accent;
    public Color defaultAccent;

    public Theme(int index) {
        this.index = index;
        name = ThemePalette.NAMES[index];
        frame = color(index, ThemePalette.FRAME);
        field = color(index, ThemePalette.FIELD);
        pointLight = color(index, ThemePalette.POINT_LIGHT);
        pointDark = color(index, ThemePalette.POINT_DARK);
        whiteChecker = color(index, ThemePalette.WHITE_CHECKER);
        blackChecker = color(index, ThemePalette.BLACK_CHECKER);
        defaultAccent = color(index, ThemePalette.ACCENT);
        accent = defaultAccent;
    }

    private static Color color(int index, int role) {
        int[] c = ThemePalette.rgb(index, role);
        return new Color(c[0], c[1], c[2]);
    }

    /** Dark text on light colours, light text on dark colours. */
    public static Color readableOn(Color background) {
        int brightness = (background.getRed() * 299 + background.getGreen() * 587
            + background.getBlue() * 114) / 1000;
        return brightness > 140 ? new Color(40, 28, 20) : new Color(250, 245, 235);
    }
}
