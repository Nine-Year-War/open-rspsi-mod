package rspsi.gui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.util.Arrays;

import javax.swing.ImageIcon;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JPanel;

import client.Draw2D;
import client.Draw3D;
import client.DrawArea;
import client.Game;
import client.IfType;
import client.Image24;
import client.Signlink;
import rspsi.Editor;
import rspsi.Interfaces;
import rspsi.Log;
import rspsi.Media;
import rspsi.Selected;

/**
 * The editor window. It is also the game client, running offline from the editor's cache, and its
 * game screen shows the interface being edited.
 */
public class Workspace extends Game {

    /** Where the editor's cache lives, relative to the working directory. */
    public static final String CACHE_DIR = ".file_store/.cache/";
    /** The window icon. */
    private static final String ICON_FILE = ".file_store/media/Logo.png";

    /** {@link #promptForNumbers} kind: plain whole numbers. */
    public static final int INTEGER = 0;
    /** {@link #promptForNumbers} kind: whole numbers that may start with + or - (relative changes). */
    public static final int RELATIVE = 1;

    /** The game image size. */
    private static final int GAME_WIDTH = 765;
    private static final int GAME_HEIGHT = 503;
    /** The viewport size, which most screen interfaces are made for. */
    private static final int VIEWPORT_WIDTH = 512;
    private static final int VIEWPORT_HEIGHT = 334;

    /** Colour of the outline around the selected objects (View > Outline). */
    private static final int OUTLINE_COLOR = 0xeeeeee;
    /** How opaque the shading inside the outline is (View > Shaded), out of 256. */
    private static final int SHADE_ALPHA = 128;
    /** How opaque the reference image is (View > Reference), out of 256. */
    private static final int REFERENCE_ALPHA = 128;

    public final EditorMenuBar menuBar = new EditorMenuBar(this);
    public final LayerTree layerTree = new LayerTree(this);
    public final PropertyPanel propertyPanel = new PropertyPanel(this);
    public final ScriptEditor scriptEditor = new ScriptEditor(this);
    public final Magnifier magnifier = new Magnifier(this);

    /** The panel holding the game screen. */
    public final JPanel gamePanel = new JPanel(new BorderLayout());
    private final JFrame window = new JFrame("Main - Jar");

    /**
     * The interface shown over the whole game screen (the Fullscreen region), or -1. The client
     * has no such region, so the editor draws it (see {@link #draw}).
     */
    public volatile int fullscreenInterfaceID = -1;
    private DrawArea areaFullscreen;
    private int[] fullscreenLineOffsets;

    /** The last frame error reported, so a failure repeating every frame is logged once. */
    private String lastFrameError;

    public Workspace() {
        Editor.workspace = this;

        // The client runs offline, reading everything from the editor's own cache.
        Signlink.cacheDirectory = CACHE_DIR;
        Game.offline = true;
        Game.playMusic = false;
        Game.setDefaults();
        Signlink.startpriv();

        gamePanel.setPreferredSize(new Dimension(GAME_WIDTH, GAME_HEIGHT));
        gamePanel.add(this, BorderLayout.CENTER);

        JPanel westPanel = new JPanel(new BorderLayout());
        westPanel.add(gamePanel, BorderLayout.NORTH);
        westPanel.add(magnifier, BorderLayout.CENTER);
        westPanel.add(scriptEditor, BorderLayout.EAST);

        JPanel eastPanel = new JPanel(new BorderLayout());
        eastPanel.setPreferredSize(new Dimension(265, GAME_HEIGHT));
        eastPanel.add(menuBar, BorderLayout.NORTH);
        eastPanel.add(layerTree, BorderLayout.CENTER);
        eastPanel.add(propertyPanel, BorderLayout.SOUTH);

        window.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        window.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                menuBar.fileActions.exit();
            }
        });
        window.setIconImage(new ImageIcon(ICON_FILE).getImage());
        window.setMinimumSize(new Dimension(800, 380));
        window.setResizable(true);
        window.setLayout(new BorderLayout());
        window.getContentPane().add(westPanel, BorderLayout.LINE_START);
        window.getContentPane().add(eastPanel, BorderLayout.CENTER);

        initEmbedded(GAME_WIDTH, GAME_HEIGHT);
        window.pack();
        window.setVisible(true);
        window.setLocationRelativeTo(null);
    }

    /** The editor window. */
    public JFrame getWindow() {
        return window;
    }

    /* The game client */

    @Override
    public void load() throws IOException {
        super.load();
        if (errorLoading || errorStarted) {
            return;
        }

        // Room for new interfaces after the cache's own.
        IfType.instances = Arrays.copyOf(IfType.instances, IfType.instances.length + Interfaces.EXTRA_IDS);
        Media.init(fonts, archiveMedia);

        startOffline();
        localPlayer.name = "Command";
    }

    /**
     * Updates the game under {@link Interfaces#LOCK}. A failure (from interface data the editor
     * has left inconsistent) is logged and the tick skipped, instead of ending the game loop, which
     * would unload the client and leave the preview dead.
     */
    @Override
    public void update() throws IOException {
        synchronized (Interfaces.LOCK) {
            try {
                super.update();
            } catch (RuntimeException | StackOverflowError e) {
                reportFrameError("update", e);
            }
        }
    }

    /** Draws a frame under {@link Interfaces#LOCK}; see {@link #update} for how failures are handled. */
    @Override
    public void draw() throws IOException {
        synchronized (Interfaces.LOCK) {
            try {
                drawFrame();
            } catch (RuntimeException | StackOverflowError e) {
                reportFrameError("draw", e);
            }
        }
    }

    private void reportFrameError(String stage, Throwable e) {
        String message = stage + ": " + e;
        if (!message.equals(lastFrameError)) {
            lastFrameError = message;
            Log.error("Could not " + stage + " the preview; skipping the frame", e);
        }
    }

    /** Draws the Fullscreen region over the whole game screen when it has an interface open. */
    private void drawFrame() throws IOException {
        int fullscreenID = fullscreenInterfaceID;
        if (!ingame || (fullscreenID == -1) || errorLoading || errorStarted || errorHost) {
            super.draw();
            return;
        }

        if (areaFullscreen == null) {
            areaFullscreen = new DrawArea(GAME_WIDTH, GAME_HEIGHT);
            fullscreenLineOffsets = new int[GAME_HEIGHT];
            for (int row = 0; row < GAME_HEIGHT; row++) {
                fullscreenLineOffsets[row] = row * GAME_WIDTH;
            }
        }

        int[] lineOffset = Draw3D.lineOffset;
        areaFullscreen.bind();
        Draw3D.lineOffset = fullscreenLineOffsets;
        Draw2D.clear();
        drawFullscreenInterface(fullscreenID);
        if (viewportInterfaceID != -1) {
            drawFullscreenInterface(viewportInterfaceID);
        }
        Draw3D.lineOffset = lineOffset;
        blit(areaFullscreen, 0, 0);
    }

    private void drawFullscreenInterface(int id) {
        IfType iface = Interfaces.get(id);
        if (iface == null) {
            return;
        }
        // A viewport-sized parent is stretched over the whole game. A copy is drawn, so the
        // interface itself (and what is saved) keeps its size.
        if ((iface.width == VIEWPORT_WIDTH) && (iface.height == VIEWPORT_HEIGHT) && (iface.type == IfType.TYPE_PARENT)) {
            iface = Interfaces.copy(iface, iface.id);
            iface.width = GAME_WIDTH;
            iface.height = GAME_HEIGHT;
        }
        drawParentInterface(iface, 0, 10, 0);
    }

    /**
     * Draws the reference image, and the outline and shading of the selected objects. Interfaces
     * are matched by ID, since the parent drawn may be a stretched copy (see
     * {@link #drawFullscreenInterface}).
     */
    @Override
    protected void drawInterfaceOverlay(IfType parent, int x, int y, int scrollY) {
        Image24 reference = Editor.reference;
        IfType topParent = Editor.topParent;
        if (Editor.showReference && (reference != null) && (topParent != null) && (parent.id == topParent.id)) {
            reference.draw(x, y, REFERENCE_ALPHA);
        }

        if (!Editor.outline) {
            return;
        }

        for (Selected selected : Editor.selection) {
            IfType component = selected.component();
            if ((selected.parent() == null) || (selected.parent().id != parent.id) || (component == null)) {
                continue;
            }

            int left = x;
            int top = y;
            int layer = selected.layer();
            if ((layer >= 0) && (parent.childX != null) && (layer < parent.childX.length)) {
                left += parent.childX[layer] + component.x;
                top += (parent.childY[layer] - scrollY) + component.y;
            }

            Draw2D.drawRect(left - 1, top - 1, component.width + 2, component.height + 2, OUTLINE_COLOR);
            if (Editor.shaded) {
                Draw2D.fillRect(left, top, component.width, component.height, OUTLINE_COLOR, SHADE_ALPHA);
            }
        }
    }

    /** Chat commands starting with "/" are the editor's and are never sent. */
    @Override
    protected boolean handleClientCommand(String command) {
        if (!command.startsWith("/")) {
            return false;
        }
        if (command.equalsIgnoreCase("/lockmag")) {
            magnifier.setLocked(true, mouseX, mouseY);
        }
        return true;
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

    /* Dialogs */

    /** Shows a message. */
    public void showMessage(String message) {
        JOptionPane.showMessageDialog(this, message);
    }

    /**
     * Asks a question.
     *
     * @param optionType a {@link JOptionPane} option type, such as {@link JOptionPane#YES_NO_OPTION}.
     * @return the {@link JOptionPane} option chosen.
     */
    public int confirm(String message, int optionType) {
        return JOptionPane.showConfirmDialog(this, message, "", optionType);
    }

    /**
     * Asks for whole numbers, one prompt each, until each is a number or the user cancels.
     *
     * @param kind {@link #INTEGER}, or {@link #RELATIVE} to keep a leading + or - (as in "+5").
     * @return the numbers as typed (normalised), or null if cancelled.
     */
    public String[] promptForNumbers(String title, String[] labels, int kind) {
        String[] values = new String[labels.length];
        int index = 0;
        while (index < labels.length) {
            String input = JOptionPane.showInputDialog(this, labels[index], title, JOptionPane.QUESTION_MESSAGE);
            if (input == null) {
                return null;
            }
            if (input.isEmpty()) {
                showMessage("Input is required");
                continue;
            }
            try {
                values[index] = normalise(input, kind);
                index++;
            } catch (NumberFormatException e) {
                showMessage("Numeral characters only");
            }
        }
        return values;
    }

    private static String normalise(String input, int kind) {
        if (kind == RELATIVE) {
            if (input.startsWith("+")) {
                return "+" + Integer.parseInt(input.replace("+", ""));
            }
            if (input.startsWith("-")) {
                return "-" + Integer.parseInt(input.replace("-", ""));
            }
        }
        return Integer.toString(Integer.parseInt(input));
    }

    /**
     * Applies a number from {@link #promptForNumbers} with {@link #RELATIVE}: "+n" adds n, "-n"
     * subtracts it, and anything else replaces the value.
     */
    public static int applyRelative(int value, String change) {
        if (change.startsWith("+")) {
            return value + Integer.parseInt(change.substring(1));
        }
        if (change.startsWith("-")) {
            return value - Integer.parseInt(change.substring(1));
        }
        return Integer.parseInt(change);
    }

}
