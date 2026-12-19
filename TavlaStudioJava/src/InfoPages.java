import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;

/**
 * The two information pages, shown inside the main window:
 * Learn to Play (numbered rule sections and an opening diagram) and
 * About Us. Both are plain Swing panels built from the shared Ui pieces.
 */
public final class InfoPages {
    private InfoPages() {
    }

    /** Version of this desktop build (the project's VERSION file). */
    public static final String VERSION = "1.1.0";

    private static final String[][] RULES = {
        {"Direction",
            "White moves from point 24 toward point 1; its home board is points 1-6 (bottom right). "
            + "Black moves from point 1 toward point 24; its home board is points 19-24 (top right)."},
        {"Opening roll",
            "Press Opening Roll. Each player rolls one die and the higher die starts, playing both numbers. "
            + "If the two dice are equal they are rolled again."},
        {"Using both dice",
            "Each die is one separate move. Click one of your checkers, then a highlighted point. "
            + "You must use as many dice as possible; if only one die can be used, it must be the higher one "
            + "when possible."},
        {"Doubles",
            "A double (for example 4-4) gives four moves of that number."},
        {"Legal destinations",
            "After you select a checker its legal destinations are highlighted. With Hint markers on, the "
            + "checkers that can move are ringed before you choose."},
        {"Protection",
            "You cannot land on a point holding two or more opposing checkers. Two or more of your own "
            + "checkers on a point make it safe."},
        {"Hitting and the bar",
            "Landing on a single opposing checker (a blot) hits it: it goes to the bar. A checker on the bar "
            + "must re-enter before any other move."},
        {"Bearing off",
            "When all your checkers are in your home board you may bear them off: select a checker, then "
            + "click your tray at the right side of the board."},
        {"Passing",
            "If no move is possible, press Confirm Turn to pass."},
        {"Undo and Confirm",
            "Undo takes back moves of the current turn. When no move is left, press Confirm Turn to end it."},
        {"Scoring",
            "Single game 1 point; gammon (the loser bore off none) 2 points; backgammon (the loser bore off "
            + "none and still has a checker on the bar or in the winner's home board) 3 points."},
        {"Help while playing",
            "Hint suggests the Strategic opponent's choice; click the ringed point to play it. "
            + "Hint markers and Animation are in Settings > Gameplay."}
    };

    public static JPanel learnPage(JComponent back, Theme theme) {
        Ui.ScrollBody body = new Ui.ScrollBody(null);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setBorder(new EmptyBorder(4, 0, 20, 14));

        // opening diagram
        Ui.Surface diagram = new Ui.Surface(new BorderLayout(18, 0), Ui.FILL_PANEL, true);
        diagram.setBorder(new EmptyBorder(14, 16, 14, 16));
        diagram.setAlignmentX(Component.LEFT_ALIGNMENT);
        BoardPreview board = new BoardPreview(BoardPreview.LEARN, theme, theme.accent);
        board.setPreferredSize(new Dimension(440, 250));
        diagram.add(board, BorderLayout.WEST);
        JPanel caption = new JPanel();
        caption.setOpaque(false);
        caption.setLayout(new BoxLayout(caption, BoxLayout.Y_AXIS));
        caption.add(new Ui.Label("Example: the 3-1 opening", 18, Font.BOLD, Ui.GOLD));
        caption.add(Box.createVerticalStrut(8));
        caption.add(new Ui.Paragraph("White rolled 3 and 1. A strong opening plays 8 -> 5 with the 3 and "
            + "6 -> 5 with the 1. Two checkers on point 5 make a safe point in White's home board.\n\n"
            + "This is the position of the classroom demonstration under New Game.",
            15, Font.PLAIN, Ui.TEXT));
        diagram.add(caption, BorderLayout.CENTER);
        diagram.setMaximumSize(new Dimension(1100, 290));
        body.add(diagram);
        body.add(Box.createVerticalStrut(16));

        for (int i = 0; i < RULES.length; i++) {
            body.add(section(i + 1, RULES[i][0], RULES[i][1]));
            body.add(Box.createVerticalStrut(10));
        }
        return Ui.page("Learn to Play",
            "Goal: move all 15 of your checkers into your home board, then be the first to bear them all off.",
            back, Ui.scroll(body), null);
    }

    /** One numbered rule: badge on the left, heading over the text. */
    private static JComponent section(int number, String heading, String text) {
        Ui.Surface card = new Ui.Surface(new BorderLayout(14, 0), Ui.FILL_PANEL, true);
        card.setEdge(false);
        card.setBorder(new EmptyBorder(12, 14, 14, 16));
        card.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(new Badge(number), BorderLayout.WEST);
        JPanel words = new JPanel();
        words.setOpaque(false);
        words.setLayout(new BoxLayout(words, BoxLayout.Y_AXIS));
        Ui.Label title = new Ui.Label(heading, 18, Font.BOLD, Ui.GOLD);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        words.add(title);
        words.add(Box.createVerticalStrut(4));
        words.add(new Ui.Paragraph(text, 15, Font.PLAIN, Ui.TEXT));
        card.add(words, BorderLayout.CENTER);
        card.setMaximumSize(new Dimension(1100, Integer.MAX_VALUE));
        return card;
    }

    /** Gold circle with the section number. */
    private static class Badge extends JComponent {
        private final int number;

        Badge(int number) {
            this.number = number;
        }

        public Dimension getPreferredSize() { return new Dimension(32, 32); }

        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            Ui.smooth(g);
            g.setColor(Ui.P.gold);
            g.fillOval(0, 0, 30, 30);
            g.setColor(Ui.P.onGold());
            g.setFont(new Font("SansSerif", Font.BOLD, 14));
            FontMetrics fm = g.getFontMetrics();
            String s = String.valueOf(number);
            g.drawString(s, 15 - fm.stringWidth(s) / 2, 15 + fm.getAscent() / 2 - 2);
            g.dispose();
        }
    }

    public static JPanel aboutPage(JComponent back) {
        Ui.ScrollBody body = new Ui.ScrollBody(new GridBagLayout());
        JPanel card = new MainMenuPanel.Card(640);
        card.setBorder(new EmptyBorder(28, 34, 30, 34));
        Ui.Label title = new Ui.Label("TAVLA STUDIO", 30, Font.BOLD, Ui.TEXT, true);
        title.setIcon(new MainMenuPanel.Emblem(52));
        title.setIconTextGap(14);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        card.add(title);
        card.add(Box.createVerticalStrut(6));
        Ui.Label tagline = new Ui.Label("Play. Learn. Analyze.", 16, Font.BOLD, Ui.GOLD);
        tagline.setAlignmentX(Component.CENTER_ALIGNMENT);
        card.add(tagline);
        card.add(Box.createVerticalStrut(18));
        Ui.Paragraph about = new Ui.Paragraph("Tavla Studio is a backgammon (tavla) game for playing and learning. "
            + "Play a friend on the same computer or one of three computer opponents, with highlighted legal "
            + "moves, hints, move history and five board themes.", 15, Font.PLAIN, Ui.TEXT);
        about.setAlignmentX(Component.CENTER_ALIGNMENT);
        card.add(about);
        card.add(Box.createVerticalStrut(18));
        String[][] facts = {
            {"Version", VERSION + " (desktop)"},
            {"Built with", "Java Swing, Java SE 17 or newer"},
            {"Running on", "Java " + System.getProperty("java.version")},
            {"Course", "Java Visual Programming"},
            {"Rules and AI", "Follow the team's original C game engine"}
        };
        JPanel grid = new JPanel(new GridBagLayout());
        grid.setOpaque(false);
        grid.setAlignmentX(Component.CENTER_ALIGNMENT);
        for (int i = 0; i < facts.length; i++) {
            GridBagConstraints c = new GridBagConstraints();
            c.gridy = i;
            c.anchor = GridBagConstraints.WEST;
            c.insets = new Insets(4, 0, 4, 18);
            grid.add(new Ui.Label(facts[i][0], 15, Font.PLAIN, Ui.TEXT2), c);
            c.gridx = 1;
            c.weightx = 1;
            c.insets = new Insets(4, 0, 4, 0);
            grid.add(new Ui.Label(facts[i][1], 15, Font.BOLD, Ui.TEXT), c);
        }
        card.add(grid);
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(0, 0, 20, 0);
        body.add(card, c);
        return Ui.page("About Us", null, back, Ui.scroll(body), null);
    }
}
