package rspsi.gui;

import java.awt.AWTException;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.image.BufferedImage;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import rspsi.Log;

/**
 * Tools > Magnifier: a zoomed view of the game screen around the mouse, or around a locked point
 * (the "/lockmag" chat command, or Lock Image to freeze the view). The screen is captured a few
 * times a second on the event dispatch thread. On macOS capturing needs the Screen Recording
 * permission; without it only the desktop is captured.
 */
public class Magnifier extends JPanel {

    /** How often the view is refreshed, in milliseconds. */
    private static final int REFRESH_DELAY = 100;
    private static final int MIN_ZOOM = 2;
    private static final int MAX_ZOOM = 10;

    private final Workspace workspace;
    private final JCheckBox lockImage = new JCheckBox("Lock Image");
    private final JPanel lens = new JPanel() {
        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (capture != null) {
                g.drawImage(capture, 0, 0, getWidth(), getHeight(), this);
            }
        }
    };

    private volatile boolean active;
    private volatile boolean locked;
    private volatile int lockX;
    private volatile int lockY;
    private int zoom = MIN_ZOOM;
    private Robot robot;
    private BufferedImage capture;

    public Magnifier(Workspace workspace) {
        super(new BorderLayout());
        this.workspace = workspace;

        lockImage.addActionListener(e -> setLocked(!locked, -1, -1));
        JButton zoomOut = new JButton("-");
        zoomOut.addActionListener(e -> zoom = Math.max(MIN_ZOOM, zoom - 1));
        JButton zoomIn = new JButton("+");
        zoomIn.addActionListener(e -> zoom = Math.min(MAX_ZOOM, zoom + 1));

        JPanel controls = new JPanel();
        controls.add(lockImage);
        controls.add(zoomOut);
        controls.add(zoomIn);

        lens.setPreferredSize(new Dimension(200, 200));
        add(controls, BorderLayout.NORTH);
        add(lens, BorderLayout.CENTER);
        setVisible(false);

        new Timer(REFRESH_DELAY, e -> capture()).start();
    }

    /** Shows or hides the magnifier (Tools > Magnifier). */
    public void setActive(boolean active) {
        this.active = active;
        setVisible(active);
    }

    /**
     * Locks the view on a game screen point, or unlocks it. Locking at -1, -1 freezes the view.
     * Safe to call from any thread.
     */
    public void setLocked(boolean locked, int x, int y) {
        lockX = x;
        lockY = y;
        this.locked = locked;
        SwingUtilities.invokeLater(() -> lockImage.setSelected(locked));
    }

    /** Captures the area around the mouse (or locked point): a lens-sized area divided by the zoom. */
    private void capture() {
        if (!active || !isShowing() || !workspace.gamePanel.isShowing()) {
            return;
        }

        int x = locked ? lockX : workspace.mouseX;
        int y = locked ? lockY : workspace.mouseY;
        if ((x < 0) || (y < 0)) {
            return; // not over the game (or frozen)
        }

        try {
            if (robot == null) {
                robot = new Robot();
            }
            int width = Math.max(1, lens.getWidth() / zoom);
            int height = Math.max(1, lens.getHeight() / zoom);
            Point origin = workspace.gamePanel.getLocationOnScreen();
            capture = robot.createScreenCapture(new Rectangle(origin.x + x - (width / 2), origin.y + y - (height / 2), width, height));
            lens.repaint();
        } catch (AWTException | SecurityException e) {
            Log.warn("The magnifier cannot capture the screen", e);
            active = false;
        }
    }

}
