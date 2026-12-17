package rspsi.gui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagLayout;
import java.awt.Rectangle;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.util.Arrays;

import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;

import client.Draw2D;
import client.Draw3D;
import client.DrawArea;
import client.Game;
import client.IfType;
import client.Image24;
import client.Signlink;
import rspsi.Document;
import rspsi.Editor;
import rspsi.History;
import rspsi.Interfaces;
import rspsi.Log;
import rspsi.Media;
import rspsi.Selected;
import rspsi.Settings;

/**
 * The editor window, laid out like a game-engine editor: menu bar and toolbar at the top, the
 * Hierarchy on the left, tabs (one per open interface) over the Scene in the middle, the
 * Inspector on the right, a dock along the bottom and a status bar.
 *
 * <p>It is also the game client, running offline from the editor's cache: the Scene is its game
 * screen, which shows the active interface.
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

    /** The window title. */
    private static final String TITLE = "RSPSi";
    /** The panels' first sizes. */
    private static final int HIERARCHY_WIDTH = 260;
    private static final int INSPECTOR_WIDTH = 330;
    /** The Inspector is never squeezed below this to make room for the game screen. */
    private static final int MIN_INSPECTOR_WIDTH = 250;
    private static final int DOCK_HEIGHT = 150;
    /** The dock is never squeezed below this to make room for the game screen. */
    private static final int MIN_DOCK_HEIGHT = 90;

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

    /** The Scene's zoom: the game screen drawn 1, 2 or 3 times its size. (Before the panels.) */
    private int zoom = Settings.zoom();

    public final EditorMenuBar menuBar = new EditorMenuBar(this);
    public final EditorToolBar toolBar = new EditorToolBar(this);
    public final DocumentTabs documentTabs = new DocumentTabs();
    public final LayerTree layerTree = new LayerTree(this);
    public final PropertyPanel propertyPanel = new PropertyPanel(this);
    public final ScriptEditor scriptEditor = new ScriptEditor(this);
    public final ConsolePanel console = new ConsolePanel();
    public final StatusBar statusBar = new StatusBar(this);

    /** Holds the game screen, centred, inside the Scene's scroll pane. */
    public final JPanel gamePanel = new JPanel(new GridBagLayout());
    private final JScrollPane scene = new JScrollPane(gamePanel);
    /** The Inspector (Properties, Scripts) and the bottom dock (Console; Library and Project to come). */
    private final JTabbedPane inspector = new JTabbedPane();
    private final JTabbedPane dock = new JTabbedPane();
    private final JFrame window = new JFrame(TITLE);

    /**
     * The interface shown over the whole game screen (the Fullscreen region), or -1. The client
     * has no such region, so the editor draws it (see {@link #draw}).
     */
    public volatile int fullscreenInterfaceID = -1;
    private DrawArea areaFullscreen;
    private int[] fullscreenLineOffsets;

    /** Whether the mouse is over the game screen (for the status bar). */
    public volatile boolean mouseOver;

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

        window.setJMenuBar(menuBar);
        window.getContentPane().setLayout(new BorderLayout());
        window.getContentPane().add(toolBar, BorderLayout.NORTH);
        window.getContentPane().add(layOutPanels(), BorderLayout.CENTER);
        window.getContentPane().add(statusBar, BorderLayout.SOUTH);
        window.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        window.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                menuBar.fileActions.exit();
            }
        });
        window.setIconImage(new ImageIcon(ICON_FILE).getImage());
        window.setMinimumSize(new Dimension(900, 600));

        initEmbedded(GAME_WIDTH, GAME_HEIGHT);
        addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseEntered(java.awt.event.MouseEvent e) {
                mouseOver = true;
            }

            @Override
            public void mouseExited(java.awt.event.MouseEvent e) {
                mouseOver = false;
            }
        });
        applyZoom();
        boolean firstLaunch = Settings.windowBounds() == null;
        sizeWindow();
        window.setVisible(true);
        if (firstLaunch) {
            SwingUtilities.invokeLater(this::fitScene);
        }
        rememberLayout();

        Shortcuts.install(this);
        History.addListener(this::historyChanged);
        documentsChanged();
    }

    /**
     * The panels: the Hierarchy on the left, the tabs and Scene in the middle, the Inspector on
     * the right, and the dock along the bottom, each resizable.
     */
    private JSplitPane layOutPanels() {
        gamePanel.add(this);
        scene.getViewport().setScrollMode(JViewport.SIMPLE_SCROLL_MODE); // the game screen is not a Swing component
        scene.setBorder(BorderFactory.createEmptyBorder());

        JPanel center = new JPanel(new BorderLayout());
        center.add(documentTabs, BorderLayout.NORTH);
        center.add(scene, BorderLayout.CENTER);

        inspector.addTab("Properties", propertyPanel);
        inspector.addTab("Scripts", scriptEditor);
        inspector.setPreferredSize(new Dimension(INSPECTOR_WIDTH, 400));
        dock.addTab("Console", console);
        dock.setPreferredSize(new Dimension(400, DOCK_HEIGHT));
        layerTree.setPreferredSize(new Dimension(HIERARCHY_WIDTH, 400));

        inspectorSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, center, inspector);
        inspectorSplit.setResizeWeight(1);
        hierarchySplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, layerTree, inspectorSplit);
        hierarchySplit.setResizeWeight(0);
        dockSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, hierarchySplit, dock);
        dockSplit.setResizeWeight(1);
        return dockSplit;
    }

    private JSplitPane hierarchySplit;
    private JSplitPane inspectorSplit;
    private JSplitPane dockSplit;

    /**
     * Sizes the window to fit every panel with the game screen at its zoom, or as it was last
     * time; never larger than the screen.
     */
    private void sizeWindow() {
        window.pack();
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        Rectangle saved = Settings.windowBounds();
        if ((saved != null) && screen.intersects(saved)) {
            window.setBounds(saved.intersection(screen));
        } else {
            window.setSize(Math.min(window.getWidth(), screen.width), Math.min(window.getHeight(), screen.height));
            window.setLocationRelativeTo(null);
        }
        window.validate();
        hierarchySplit.setDividerLocation(Settings.divider("hierarchy", HIERARCHY_WIDTH));
        inspectorSplit.setDividerLocation(Settings.divider("inspector",
            inspectorSplit.getWidth() - INSPECTOR_WIDTH - inspectorSplit.getDividerSize()));
        // The first time, leave the game screen room to show whole if the window allows.
        int fitScene = documentTabs.getPreferredSize().height + (GAME_HEIGHT * zoom) + 4;
        int maxDivider = dockSplit.getHeight() - MIN_DOCK_HEIGHT - dockSplit.getDividerSize();
        int dockDivider = Math.max(dockSplit.getHeight() - DOCK_HEIGHT - dockSplit.getDividerSize(), Math.min(fitScene, maxDivider));
        dockSplit.setDividerLocation(Settings.divider("dock", dockDivider));
    }

    /**
     * Moves the dock and Inspector dividers so the whole game screen shows, by however much it is
     * short once laid out (the panels' borders make that hard to predict), as far as the window
     * allows. Used the first time; after that the user's own layout is kept.
     */
    private void fitScene() {
        window.validate();
        int shortHeight = (getPreferredSize().height + scene.getInsets().top + scene.getInsets().bottom) - scene.getHeight();
        if (shortHeight > 0) {
            int maxDivider = dockSplit.getHeight() - MIN_DOCK_HEIGHT - dockSplit.getDividerSize();
            dockSplit.setDividerLocation(Math.min(dockSplit.getDividerLocation() + shortHeight, maxDivider));
        }
        int shortWidth = (getPreferredSize().width + scene.getInsets().left + scene.getInsets().right) - scene.getWidth();
        if (shortWidth > 0) {
            int maxDivider = inspectorSplit.getWidth() - MIN_INSPECTOR_WIDTH - inspectorSplit.getDividerSize();
            inspectorSplit.setDividerLocation(Math.min(inspectorSplit.getDividerLocation() + shortWidth, maxDivider));
        }
    }

    /** Saves the window's bounds and the panels' sizes whenever they change. */
    private void rememberLayout() {
        window.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                Settings.setWindowBounds(window.getBounds());
            }

            @Override
            public void componentMoved(ComponentEvent e) {
                Settings.setWindowBounds(window.getBounds());
            }
        });
        hierarchySplit.addPropertyChangeListener(JSplitPane.DIVIDER_LOCATION_PROPERTY,
            e -> Settings.setDivider("hierarchy", hierarchySplit.getDividerLocation()));
        inspectorSplit.addPropertyChangeListener(JSplitPane.DIVIDER_LOCATION_PROPERTY,
            e -> Settings.setDivider("inspector", inspectorSplit.getDividerLocation()));
        dockSplit.addPropertyChangeListener(JSplitPane.DIVIDER_LOCATION_PROPERTY,
            e -> Settings.setDivider("dock", dockSplit.getDividerLocation()));
    }

    /** The editor window. */
    public JFrame getWindow() {
        return window;
    }

    /* Keeping the panels in step with the editor */

    /**
     * After documents are opened, closed or switched between: refreshes the tabs, the Hierarchy,
     * the Inspector, the toolbar and the window title.
     */
    public void documentsChanged() {
        documentTabs.sync();
        layerTree.update();
        selectionChanged();
        toolBar.sync();
        updateWindowTitle();
    }

    /** After the selection changes: refreshes the Inspector and the outlines. */
    public void selectionChanged() {
        propertyPanel.update();
        scriptEditor.update();
        updateInterfaces();
    }

    /** After an edit, undo or redo; see {@link History#addListener}. */
    private void historyChanged(boolean restored) {
        Editor.resync();
        if (restored) {
            // Shows the active interface again and refreshes every panel (see documentsChanged).
            Editor.activate(Editor.active());
        } else {
            documentTabs.sync();
            updateInterfaces();
            updateWindowTitle();
        }
        toolBar.sync();
        menuBar.sync();
    }

    private void updateWindowTitle() {
        Document active = Editor.active();
        window.setTitle((active == null) ? TITLE : TITLE + " - " + (active.dirty ? "* " : "") + active.title());
    }

    /** The Scene's zoom (1, 2 or 3). */
    public int getZoom() {
        return zoom;
    }

    /** Draws the game screen 1, 2 or 3 times its size (pixel for pixel), scrolling if it does not fit. */
    public void setZoom(int zoom) {
        this.zoom = Math.clamp(zoom, 1, 3);
        Settings.setZoom(this.zoom);
        applyZoom();
        toolBar.sync();
        menuBar.sync();
    }

    private void applyZoom() {
        Dimension size = new Dimension(GAME_WIDTH * zoom, GAME_HEIGHT * zoom);
        setPreferredSize(size);
        setSize(size);
        gamePanel.revalidate();
        gamePanel.repaint();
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
        IfType topParent = Editor.topParent();
        if (Editor.showReference && (reference != null) && (topParent != null) && (parent.id == topParent.id)) {
            reference.draw(x, y, REFERENCE_ALPHA);
        }

        if (!Editor.outline) {
            return;
        }

        for (Selected selected : Editor.selection()) {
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
