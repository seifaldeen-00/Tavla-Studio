import java.awt.*;
import java.awt.event.InputEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import javax.swing.*;

/** Helpers shared by DesktopCapture and UiSmokeTest (needs a display). */
public class UiDriver {
    public final GameFrame frame;
    public final Robot robot;

    public UiDriver(final int width, final int height) throws Exception {
        final GameFrame[] holder = new GameFrame[1];
        SwingUtilities.invokeAndWait(new Runnable() {
            public void run() {
                holder[0] = new GameFrame();
                holder[0].setSize(width, height);
                holder[0].setLocation(0, 0);
                holder[0].setVisible(true);
            }
        });
        frame = holder[0];
        robot = new Robot();
        robot.setAutoDelay(40);
        pause(800);
    }

    public static void pause(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public void onEdt(Runnable r) {
        try {
            SwingUtilities.invokeAndWait(r);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public void later(Runnable r) {
        SwingUtilities.invokeLater(r);
    }

    /** Screen position of a board place, from the live panel size. */
    public Point screenPoint(final int place) {
        final Point[] p = new Point[1];
        onEdt(new Runnable() {
            public void run() {
                BoardPanel panel = frame.getBoardPanel();
                BoardGeometry b = panel.geometry();
                GameState g = frame.getGame();
                int x;
                int y;
                if (place == BoardGeometry.BAR) {
                    x = b.barX();
                    y = b.barCheckerY(g.side, 0);
                } else if (place == BoardGeometry.WHITE_TRAY || place == BoardGeometry.BLACK_TRAY) {
                    x = b.trayX() + b.trayInnerWidth() / 2;
                    y = b.trayCenterY(place == BoardGeometry.WHITE_TRAY ? 0 : 1);
                } else {
                    x = b.pointCenterX(place);
                    y = b.checkerY(place, 0, 1);
                }
                Point origin = panel.getLocationOnScreen();
                p[0] = new Point(origin.x + x, origin.y + y);
            }
        });
        return p[0];
    }

    public void click(Point p) {
        robot.mouseMove(p.x, p.y);
        robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
        robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
        // Robot.waitForIdle() can wait forever on X11 while Swing timers keep
        // the event queue busy (computer turn, animation), so use a pause.
        pause(60);
    }

    public void clickPlace(int place) {
        click(screenPoint(place));
    }

    public void clickButton(final JButton button) {
        final Point[] p = new Point[1];
        onEdt(new Runnable() {
            public void run() {
                Point o = button.getLocationOnScreen();
                p[0] = new Point(o.x + button.getWidth() / 2, o.y + button.getHeight() / 2);
            }
        });
        click(p[0]);
    }

    public void waitIdle(long maxMs) {
        long end = System.currentTimeMillis() + maxMs;
        while (System.currentTimeMillis() < end) {
            final boolean[] busy = new boolean[1];
            onEdt(new Runnable() {
                public void run() { busy[0] = frame.isAnimating(); }
            });
            if (!busy[0]) break;
            pause(30);
        }
        pause(60);
    }

    public void capture(File file) throws Exception {
        pause(150);
        Rectangle screen = new Rectangle(Toolkit.getDefaultToolkit().getScreenSize());
        // device pixels: with display scaling the largest variant is the real screen
        java.awt.image.MultiResolutionImage multi = robot.createMultiResolutionScreenCapture(screen);
        java.util.List<Image> variants = multi.getResolutionVariants();
        Image best = variants.get(variants.size() - 1);
        BufferedImage image = new BufferedImage(best.getWidth(null), best.getHeight(null), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.drawImage(best, 0, 0, null);
        g.dispose();
        file.getParentFile().mkdirs();
        ImageIO.write(image, "png", file);
        System.out.println("Captured " + file.getPath() + " (" + image.getWidth() + "x" + image.getHeight() + ")");
    }

    public void closeDialogs() {
        onEdt(new Runnable() {
            public void run() {
                Window[] windows = Window.getWindows();
                for (int i = 0; i < windows.length; i++) {
                    if (windows[i] instanceof JDialog && windows[i].isShowing()) {
                        windows[i].dispose();
                    }
                }
            }
        });
        pause(300);
    }
}
