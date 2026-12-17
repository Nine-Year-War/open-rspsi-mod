package rspsi.gui;

import java.awt.*;
import java.awt.event.*;
import java.io.IOException;
import java.util.Arrays;

import javax.swing.*;

import client.Draw2D;
import client.Draw3D;
import client.DrawArea;
import client.Game;
import client.IfType;
import client.Signlink;
import rspsi.Main;
import rspsi.Rspsi;
import rspsi.SplashScreen;

/**
 * The editor window. It is also the game client (running offline from the editor's cache), whose
 * screen shows the interfaces being edited.
 */
public class Workspace extends Game implements ActionListener {

	/** Where the editor's cache lives, relative to the working directory. */
	public static final String CACHE_DIR = ".file_store/.cache/";

	/** The game image size. */
	private static final int GAME_WIDTH = 765, GAME_HEIGHT = 503;

	/** Colour of the outline around the selected objects (View > Outline). */
	private static final int OUTLINE_COLOR = 0xeeeeee;

	public Menu menu = new Menu(this);
	public PropSheet propSheet = new PropSheet(this);
	public Tree tree = new Tree(this);
	public SplashScreen splashScreen = new SplashScreen(this);
	public Magnifier magnifier = new Magnifier(this);
	public ValuesEditor valuesEditor = new ValuesEditor(this);

	/**
	 * The interface shown over the whole game screen (the Fullscreen region), or -1. The client
	 * has no such region, so the editor draws it (see {@link #draw}).
	 */
	public volatile int fullscreenInterfaceID = -1;
	private DrawArea areaFullscreen;
	private int[] fullscreenLineOffsets;

    public static void main(String[] args) {
        new Workspace();
    }

    public Workspace() {
        super();
        try {
            initUI();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    JPanel clientPanel;

    public void initUI() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());

            // The client runs offline, reading everything from the editor's own cache.
            Signlink.cacheDirectory = CACHE_DIR;
            Game.offline = true;
            Game.setDefaults();
            Signlink.startpriv();

            clientPanel = new JPanel(new BorderLayout());
            clientPanel.setPreferredSize(new Dimension(GAME_WIDTH, GAME_HEIGHT));
            clientPanel.add(this, BorderLayout.CENTER);

            JPanel westPanel = new JPanel(new BorderLayout());
            westPanel.add(clientPanel, BorderLayout.NORTH);
            westPanel.add(magnifier.getMagnifier(), BorderLayout.CENTER);
            westPanel.add(valuesEditor.getEditorPane(), BorderLayout.EAST);

            JPanel eastPanel = new JPanel(new BorderLayout());
            eastPanel.setPreferredSize(new Dimension(265, GAME_HEIGHT));
            eastPanel.add(menu.getMenuBar(), BorderLayout.NORTH);
            eastPanel.add(tree.getTreePane(), BorderLayout.CENTER);
            eastPanel.add(propSheet.getPropPane(), BorderLayout.SOUTH);

            editorFrame = new JFrame(frameTitle);
            editorFrame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
            editorFrame.setIconImage(splashScreen.getIconImage());
            editorFrame.setMinimumSize(new Dimension(800, 380));
            editorFrame.setResizable(true);

            editorFrame.setLayout(new BorderLayout());
            editorFrame.getContentPane().add(westPanel, BorderLayout.LINE_START);
            editorFrame.getContentPane().add(eastPanel, BorderLayout.CENTER);

            initEmbedded(GAME_WIDTH, GAME_HEIGHT);
            editorFrame.pack();
            editorFrame.setVisible(true);
            editorFrame.setLocationRelativeTo(null);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /* The game client */

    @Override
    public void load() throws IOException {
        super.load();
        if (errorLoading || errorStarted)
            return;

        // Room for new interfaces after the cache's own.
        IfType.instances = Arrays.copyOf(IfType.instances, IfType.instances.length + Rspsi.EXTRA_IDS);
        Rspsi.init(fonts, archiveMedia);

        startOffline();
        localPlayer.name = "Command";
    }

    /**
     * Updates the game under {@link Rspsi#LOCK}. A failure (from interface data the editor has
     * left inconsistent) is logged and the tick skipped, instead of ending the game loop, which
     * would unload the client and leave the preview dead.
     */
    @Override
    public void update() throws IOException {
        synchronized (Rspsi.LOCK) {
            try {
                super.update();
            } catch (RuntimeException | StackOverflowError e) {
                reportFrameError("update", e);
            }
        }
    }

    /** The last frame error reported, so a failure repeating every frame is logged once. */
    private String lastFrameError;

    private void reportFrameError(String stage, Throwable e) {
        String message = stage + ": " + e;
        if (!message.equals(lastFrameError)) {
            lastFrameError = message;
            System.err.println("Could not " + stage + " the preview; skipping the frame.");
            e.printStackTrace();
        }
    }

    /** Chat commands starting with "/" are the editor's and are never sent. */
    @Override
    protected boolean handleClientCommand(String command) {
        if (!command.startsWith("/"))
            return false;
        if (command.equalsIgnoreCase("/lockmag") && magnifier != null)
            magnifier.setLocked(true, mouseX, mouseY);
        return true;
    }

    /** Draws the reference image, and the outline and shading of the selected objects. */
    @Override
    protected void drawInterfaceOverlay(IfType parent, int x, int y, int scrollY) {
        if (Main.showReference && Main.reference != null && parent == Main.topParent)
            Main.reference.draw(x, y, 128);

        IfType[] editing = Main.editing;
        IfType[] editingParents = Main.editingParents;
        int[] editingLayers = Main.editingLayers;
        if (!Main.outline || editing == null || editingParents == null || editingLayers == null)
            return;

        for (int i = 0; i < editing.length && i < editingParents.length && i < editingLayers.length; i++) {
            IfType selected = editing[i];
            if (editingParents[i] != parent || selected == null)
                continue;

            int left = x, top = y;
            int layer = editingLayers[i];
            if (layer >= 0 && parent.childX != null && layer < parent.childX.length) {
                left += parent.childX[layer] + selected.x;
                top += parent.childY[layer] - scrollY + selected.y;
            }

            Draw2D.drawRect(left - 1, top - 1, selected.width + 2, selected.height + 2, OUTLINE_COLOR);
            if (Main.shaded)
                Draw2D.fillRect(left, top, selected.width, selected.height, OUTLINE_COLOR, 128);
        }
    }

    /** Draws a frame under {@link Rspsi#LOCK}; see {@link #update} for how failures are handled. */
    @Override
    public void draw() throws IOException {
        synchronized (Rspsi.LOCK) {
            try {
                drawFrame();
            } catch (RuntimeException | StackOverflowError e) {
                reportFrameError("draw", e);
            }
        }
    }

    /** Draws the Fullscreen region over the whole game screen when it has an interface open. */
    private void drawFrame() throws IOException {
        int fullscreenID = fullscreenInterfaceID;
        if (!ingame || fullscreenID == -1 || errorLoading || errorStarted || errorHost) {
            super.draw();
            return;
        }

        if (areaFullscreen == null) {
            areaFullscreen = new DrawArea(GAME_WIDTH, GAME_HEIGHT);
            fullscreenLineOffsets = new int[GAME_HEIGHT];
            for (int row = 0; row < GAME_HEIGHT; row++)
                fullscreenLineOffsets[row] = row * GAME_WIDTH;
        }

        int[] lineOffset = Draw3D.lineOffset;
        areaFullscreen.bind();
        Draw3D.lineOffset = fullscreenLineOffsets;
        Draw2D.clear();
        drawFullscreenInterface(fullscreenID);
        if (viewportInterfaceID != -1)
            drawFullscreenInterface(viewportInterfaceID);
        Draw3D.lineOffset = lineOffset;
        blit(areaFullscreen, 0, 0);
    }

    private void drawFullscreenInterface(int id) {
        IfType rsi = IfType.instances[id];
        if (rsi == null)
            return;
        // As the editor always has: a screen-sized parent is stretched over the whole game.
        if (rsi.width == 512 && rsi.height == 334 && rsi.type == 0) {
            rsi.width = GAME_WIDTH;
            rsi.height = GAME_HEIGHT;
        }
        drawParentInterface(rsi, 0, 10, 0);
    }

    /** Redraws every interface area. */
    public void updateInterfaces() {
        redrawSidebar = true;
        redrawChatback = true;
    }

    /** Closes every interface region, including the editor's Fullscreen one. */
    public void clearAllInterfaces() {
        viewportInterfaceID = -1;
        viewportOverlayInterfaceID = -1;
        sidebarInterfaceID = -1;
        chatInterfaceID = -1;
        stickyChatInterfaceID = -1;
        fullscreenInterfaceID = -1;
        redrawTitleBackground = true; // redraw the frame the Fullscreen region covered
        updateInterfaces();
    }

    /** Shows a message in the chat box. */
    public void pushMessage(String message, int type, String name) {
        addMessage(type, name, message);
    }

    /* The editor window */

    public void promptForNotice(String subTitle) {
		JOptionPane.showMessageDialog(this, subTitle);
    }

    public int promptForConfirm(String subTitle, int optionType) {
		int option = JOptionPane.showConfirmDialog(this, subTitle, "", optionType);
		return option;
    }

    public String[] promptForInput(String frameTitle, String[] subTitles, int howMany, int type) {
		String[] values = new String[howMany];
        int stage = 0;
		stages: do {
			String input = JOptionPane.showInputDialog(this, subTitles[stage], frameTitle, 3);
			if (input == null)
				return null;
			else if (input.equalsIgnoreCase("")) {
				promptForNotice("Input is required");
				continue stages;
			} else
				try {
					if (type == 0)
						values[stage] = "" + Integer.parseInt(input);
					else if (type == 1) {
						if (input.startsWith("+"))
							values[stage] = "+" + Integer.parseInt(input.replace("+", ""));
						else if (input.startsWith("-"))
							values[stage] = "-" + Integer.parseInt(input.replace("-", ""));
						else
							values[stage] = "" + Integer.parseInt(input);
					}
					stage++;
					continue stages;
				} catch (NumberFormatException nfe) {
					promptForNotice("Numeral characters only");
					continue stages;
				}
		} while (stage != howMany);
		return values;
    }

    @Override
    public void actionPerformed(ActionEvent evt) {
        String cmd = evt.getActionCommand();
        if (cmd != null) {
        	//
        }

    }

	public JFrame getFrame() {
		return editorFrame;
	}

	public Tree getTree() {
		return tree;
	}

	public PropSheet getPropSheet() {
		return propSheet;
	}

	public Magnifier getMagnifier() {
		return magnifier;
	}

	public void setMagnifier(Magnifier magnifier) {
		this.magnifier = magnifier;
	}

	public ValuesEditor getValuesEditor() {
		return valuesEditor;
	}

    private String frameTitle = "Main - Jar";
    private JFrame editorFrame;
}
