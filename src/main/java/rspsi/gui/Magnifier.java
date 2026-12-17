package rspsi.gui;

import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.image.BufferedImage;

import javax.swing.*;

import rspsi.Main;

/**
 * Tools > Magnifier: a zoomed view of the game screen around the mouse (or a locked point).
 * The screen is captured a few times a second on the event dispatch thread. On macOS the
 * capture needs the Screen Recording permission, without which it shows only the desktop.
 */
public class Magnifier extends JPanel implements ActionListener {

	/** How often the view is refreshed, in milliseconds. */
	private static final int REFRESH_DELAY = 100;

	public Workspace workspace;
	public JPanel menuBar;
	public JPanel lensPanel;
	public JCheckBox lockImage;
	public JButton zoomOut;
	public JButton zoomIn;
	private volatile boolean locked;
	private volatile int lockX = 0, lockY = 0;
	private int scaleFactor = 2;
	private Robot robot;
	private BufferedImage capture;

	public Magnifier(Workspace workspace) {
		this.workspace = workspace;
        setLayout(new BorderLayout());

		lockImage = new JCheckBox("Lock Image");
		lockImage.addActionListener(this);

		zoomOut = new JButton("-");
		zoomOut.addActionListener(this);

		zoomIn = new JButton("+");
		zoomIn.addActionListener(this);

		menuBar = new JPanel();
		menuBar.add(lockImage);
		menuBar.add(zoomOut);
		menuBar.add(zoomIn);

		lensPanel = new JPanel() {
			@Override
			protected void paintComponent(Graphics g) {
				super.paintComponent(g);
				if (capture != null)
					g.drawImage(capture, 0, 0, getWidth(), getHeight(), this);
			}
		};
		lensPanel.setPreferredSize(new Dimension(200, 200));

		add(menuBar, BorderLayout.NORTH);
		add(lensPanel, BorderLayout.CENTER);

		setVisible(false);
        Main.magnifierOpen = false;

        new Timer(REFRESH_DELAY, e -> capture()).start();
	}

	/** Captures the area around the mouse (or locked point), a lens-size area divided by the zoom. */
	private void capture() {
		if (!Main.magnifierOpen || !isShowing() || !workspace.clientPanel.isShowing())
			return;

		try {
			if (robot == null)
				robot = new Robot();

			int width = Math.max(1, lensPanel.getWidth() / scaleFactor);
			int height = Math.max(1, lensPanel.getHeight() / scaleFactor);
			int x = locked ? lockX : workspace.mouseX;
			int y = locked ? lockY : workspace.mouseY;
			if (x < 0 || y < 0)
				return; // the mouse is not over the game

			Point origin = workspace.clientPanel.getLocationOnScreen();
			capture = robot.createScreenCapture(new Rectangle(origin.x + x - width / 2, origin.y + y - height / 2, width, height));
			lensPanel.repaint();
		} catch (AWTException | SecurityException e) {
			System.err.println("The magnifier cannot capture the screen: " + e);
		}
	}

    @Override
    public void actionPerformed(ActionEvent evt) {
        String cmd = evt.getActionCommand();
        if (cmd != null) {
        	if (cmd.equals("Lock Image")) {
        		setLocked(!locked, -1, -1);
        	}
        	if (cmd.equals("-")) {
        		if (scaleFactor > 2)
        			scaleFactor -= 1;
        	}
        	if (cmd.equals("+")) {
        		if (scaleFactor < 10)
        			scaleFactor += 1;
        	}
        }
    }

	public Magnifier getMagnifier() {
		return this;
	}

	public boolean isLocked() {
		return locked;
	}

	/** Locks the view on a game screen point (or unlocks it). Safe to call from any thread. */
	public void setLocked(boolean locked, int lockX, int lockY) {
		this.lockX = lockX;
		this.lockY = lockY;
		this.locked = locked;
		SwingUtilities.invokeLater(() -> lockImage.setSelected(locked));
	}
}
