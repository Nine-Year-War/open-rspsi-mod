package rspsi.gui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagLayout;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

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
import rspsi.Backups;
import rspsi.Document;
import rspsi.Editor;
import rspsi.History;
import rspsi.Interfaces;
import rspsi.Log;
import rspsi.Media;
import rspsi.scene.SceneLayout;
import rspsi.Selected;
import rspsi.Settings;
import rspsi.scene.Snap;
import rspsi.scene.Tool;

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
    private static final String TITLE = "RSPSi " + rspsi.Main.VERSION;
    /** The panels' first sizes. */
    private static final int HIERARCHY_WIDTH = 260;
    private static final int INSPECTOR_WIDTH = 330;
    /** The Inspector is never squeezed below this to make room for the game screen. */
    private static final int MIN_INSPECTOR_WIDTH = 250;
    private static final int DOCK_HEIGHT = 210;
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
    /** Outline colours: the selection's container (dim), and the component under the mouse (blue). */
    private static final int CONTAINER_COLOR = 0x808080;
    private static final int HOVER_COLOR = 0x3399ff;
    /** Snap guide lines, and the grid's dots while dragging. */
    private static final int GUIDE_COLOR = 0xff33cc;
    private static final int GRID_COLOR = 0xffffff;
    private static final int GRID_ALPHA = 70;
    /** How opaque the selection box's fill is, out of 256. */
    private static final int BOX_ALPHA = 48;
    /** How opaque the reference image is (View > Reference), out of 256. */
    private static final int REFERENCE_ALPHA = 128;

    /** The Scene's zoom: the game screen drawn 1, 2 or 3 times its size. (Before the panels.) */
    private int zoom = Settings.zoom();

    /* The Scene tools (see SceneMouse) */
    private volatile Tool tool = Settings.tool();
    private volatile boolean snap = Settings.snap();
    private volatile int gridSize = Settings.grid();
    private volatile boolean spaceDown;
    private volatile List<Snap.Guide> guides = List.of();
    /** While dragging with snapping on: the container whose grid is drawn, and its spacing. */
    private volatile Rectangle gridArea;
    private volatile int gridStep;
    /** Where something dragged from the Library would land in the Scene (game coordinates), or null. */
    private volatile Rectangle dropPreview;
    /** What a drag is doing, for the status bar ("Move +4, -2"), or null. */
    private volatile String dragInfo;

    public final EditorMenuBar menuBar = new EditorMenuBar(this);
    public final EditorToolBar toolBar = new EditorToolBar(this);
    public final DocumentTabs documentTabs = new DocumentTabs();
    public final HierarchyPanel hierarchy = new HierarchyPanel(this);
    public final PropertyPanel propertyPanel = new PropertyPanel(this);
    public final ScriptEditor scriptEditor = new ScriptEditor(this);
    public final ConsolePanel console = new ConsolePanel();
    /** The Library, in the bottom dock. */
    public final LibraryPanel libraryPanel = new LibraryPanel(this);
    /** Projects: the File menu's actions, and the Project tab in the bottom dock. */
    final ProjectActions projectActions = new ProjectActions(this);
    public final ProjectPanel projectPanel = new ProjectPanel(this);
    /** The Inspector's view of something chosen in the Library. */
    final AssetInspector assetInspector = new AssetInspector();
    /** The Properties tab: the selection's properties, or a Library asset. */
    private final java.awt.CardLayout propertiesCards = new java.awt.CardLayout();
    private final JPanel properties = new JPanel(propertiesCards);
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

    /** See {@link #isPreview}. */
    private volatile boolean preview;
    private volatile SceneLayout.Placed hovered;
    private volatile Rectangle selectionBox;

    /** The Scene's mouse handling. */
    final SceneMouse sceneMouse;

    /** Where the mouse is on the game screen, or null if it is not over it (for the status bar). */
    public volatile Point scenePoint;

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
        gameInput = false; // Edit mode: the editor has the mouse (see setPreview)
        sceneMouse = new SceneMouse(this);
        addMouseListener(sceneMouse);
        addMouseMotionListener(sceneMouse);
        addMouseWheelListener(sceneMouse);
        MouseAdapter tracker = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                scenePoint = toGamePoint(e.getX(), e.getY());
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                scenePoint = toGamePoint(e.getX(), e.getY());
            }

            @Override
            public void mouseExited(MouseEvent e) {
                scenePoint = null;
            }
        };
        addMouseListener(tracker);
        addMouseMotionListener(tracker);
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

        properties.add(propertyPanel, "selection");
        properties.add(assetInspector, "asset");
        inspector.addTab("Properties", properties);
        inspector.addTab("Scripts", scriptEditor);
        inspector.setPreferredSize(new Dimension(INSPECTOR_WIDTH, 400));
        dock.addTab("Library", libraryPanel);
        dock.addTab("Project", projectPanel);
        dock.addTab("Console", console);
        dock.setPreferredSize(new Dimension(400, DOCK_HEIGHT));
        hierarchy.setPreferredSize(new Dimension(HIERARCHY_WIDTH, 400));

        inspectorSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, center, inspector);
        inspectorSplit.setResizeWeight(1);
        hierarchySplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, hierarchy, inspectorSplit);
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
        hierarchy.update();
        selectionChanged();
        toolBar.sync();
        updateWindowTitle();
    }

    /** After the selection changes: refreshes the Inspector, the outlines, and what the toolbar and menus allow. */
    public void selectionChanged() {
        propertiesCards.show(properties, "selection");
        propertyPanel.update();
        scriptEditor.update();
        updateInterfaces();
        toolBar.sync();
        menuBar.sync();
    }

    /** Shows something from the Library in the Inspector (read-only). */
    public void inspectAsset(rspsi.library.Asset asset) {
        assetInspector.show(asset);
        propertiesCards.show(properties, "asset");
        inspector.setSelectedIndex(0);
    }

    /**
     * Before the open project is closed (exiting, say): offers to save its unsaved changes.
     * Returns false if the user cancels.
     */
    public boolean confirmCloseProject(String doing) {
        return projectActions.confirmClose(doing);
    }

    /** Adds something from the Library to the open project: an interface to work on, anything else as a reference. */
    public void addToProject(rspsi.library.Asset asset) {
        rspsi.project.Project project = rspsi.project.Project.current();
        if (asset.category() == rspsi.library.Category.INTERFACES) {
            if (Interfaces.get(asset.id()) != null) {
                project.addInterface(asset.id());
            }
        } else {
            project.addReference(new rspsi.project.Project.Reference(asset.category(), asset.id(), asset.group()));
        }
        dock.setSelectedComponent(projectPanel);
    }

    /** Shows the Library, browsing a category (and searching it). */
    public void showLibrary(rspsi.library.Category category, String query) {
        dock.setSelectedComponent(libraryPanel);
        libraryPanel.browse(category, query);
    }

    /**
     * After an edit to the layers: selects what it made (unless null, which keeps the selection),
     * and refreshes the Hierarchy and the Inspector.
     */
    public void edited(List<Selected> selection) {
        if ((selection != null) && (Editor.active() != null)) {
            Editor.select(selection);
        }
        hierarchy.update();
        hierarchy.showSelection();
        selectionChanged();
    }

    /** After an edit, undo or redo; see {@link History#addListener}. */
    private void historyChanged(boolean restored) {
        libraryPanel.interfacesChanged();
        if (History.undoName() != null || restored) {
            rspsi.project.Project.current().touch(); // its interfaces changed
        }
        projectPanel.interfacesChanged();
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
        hierarchy.repaint(); // its "*" for unsaved edits
        if (Editor.active() != null) {
            Backups.onChange(); // Tools > Backup Modifications, after every change
        }
    }

    /** The window's title: the project, and the interface being edited. */
    void updateWindowTitle() {
        if (window == null) {
            return; // still being built
        }
        Document active = Editor.active();
        rspsi.project.Project project = rspsi.project.Project.current();
        String projectName = project.name() + (project.isDirty() ? "*" : "");
        window.setTitle(TITLE + " - " + projectName + ((active == null) ? "" : " - " + (active.dirty ? "* " : "") + active.title()));
    }

    /** Notes where the Scene is scrolled to, for when the document's tab is chosen again. */
    public void rememberSceneScroll(Document document) {
        document.sceneScroll = scene.getViewport().getViewPosition();
    }

    /** Scrolls the Scene back to where it was when the document's tab was last left. */
    public void restoreSceneScroll(Document document) {
        Point saved = document.sceneScroll;
        SwingUtilities.invokeLater(() -> setScenePosition(saved));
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
        rspsi.project.Baseline.capture(); // the interfaces as the cache has them, for the Project to compare with
        SwingUtilities.invokeLater(libraryPanel::start); // the cache is loaded: the Library can read it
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
            GameContent content = GameContent.keep();
            try {
                drawFrame();
                rspsi.library.GameThread.runPending(8); // the Library's reading and drawing
            } catch (RuntimeException | StackOverflowError e) {
                reportFrameError("draw", e);
            } finally {
                content.putBack();
            }
        }
    }

    /**
     * What the game fills in while it draws components with a content type (the friends list's
     * names, the character design's model, a list's scroll height...), kept from before a frame
     * and put back after it. The Scene shows the game's values, but they are never saved, and
     * the editor (which edits under the same lock) never sees them.
     */
    private record GameContent(IfType[] components, String[] text, int[] color, client.Image24[] image, int[] optionType,
                               int[] scrollableHeight, int[] modelType, int[] modelID, int[] modelPitch, int[] modelYaw) {

        static GameContent keep() {
            IfType[] all = IfType.instances;
            int count = 0;
            for (IfType iface : all) {
                if ((iface != null) && (iface.contentType != 0)) {
                    count++;
                }
            }
            GameContent kept = new GameContent(new IfType[count], new String[count], new int[count], new client.Image24[count],
                new int[count], new int[count], new int[count], new int[count], new int[count], new int[count]);
            int i = 0;
            for (IfType iface : all) {
                if ((iface != null) && (iface.contentType != 0)) {
                    kept.components[i] = iface;
                    kept.text[i] = iface.text;
                    kept.color[i] = iface.color;
                    kept.image[i] = iface.image;
                    kept.optionType[i] = iface.optionType;
                    kept.scrollableHeight[i] = iface.scrollableHeight;
                    kept.modelType[i] = iface.modelType;
                    kept.modelID[i] = iface.modelID;
                    kept.modelPitch[i] = iface.modelPitch;
                    kept.modelYaw[i] = iface.modelYaw;
                    i++;
                }
            }
            return kept;
        }

        void putBack() {
            for (int i = 0; i < components.length; i++) {
                IfType iface = components[i];
                iface.text = text[i];
                iface.color = color[i];
                iface.image = image[i];
                iface.optionType = optionType[i];
                iface.scrollableHeight = scrollableHeight[i];
                iface.modelType = modelType[i];
                iface.modelID = modelID[i];
                iface.modelPitch = modelPitch[i];
                iface.modelYaw = modelYaw[i];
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
     * Draws the editor's marks over the active interface, once it and everything in it has been
     * drawn: the reference image, the selection (white, shaded if View > Shaded is on), the
     * selection's container (dim), the component under the mouse (blue) and the selection box.
     * Interfaces are matched by ID, since the one drawn may be a stretched copy (see
     * {@link #drawFullscreenInterface}).
     */
    @Override
    protected void drawInterfaceOverlay(IfType parent, int x, int y, int scrollY) {
        Document document = Editor.active();
        if ((document == null) || (parent.id != document.root.id)) {
            return;
        }

        Image24 reference = Editor.reference;
        if (Editor.showReference && (reference != null)) {
            reference.draw(x, y, REFERENCE_ALPHA);
        }

        if (preview) {
            return; // Preview shows the interface as a player sees it
        }

        SceneLayout layout = SceneLayout.of(document, this::isShownInScene);
        // Layout positions are on the game screen; this drawing area starts where the interface does.
        int dx = x - layout.root().bounds().x;
        int dy = y - layout.root().bounds().y;

        if (Editor.outline) {
            for (Selected selected : document.selection) {
                SceneLayout.Placed container = selected.isWhole() ? null : findContainer(layout, selected.parent());
                if (container != null) {
                    outline(container.bounds(), dx, dy, CONTAINER_COLOR);
                }
            }
            for (Selected selected : document.selection) {
                SceneLayout.Placed placed = layout.find(selected);
                if (placed != null) {
                    outline(placed.bounds(), dx, dy, OUTLINE_COLOR);
                    if (Editor.shaded) {
                        Rectangle r = placed.bounds();
                        Draw2D.fillRect(r.x + dx, r.y + dy, r.width, r.height, OUTLINE_COLOR, SHADE_ALPHA);
                    }
                }
            }
        }

        SceneLayout.Placed hover = hovered;
        if ((hover != null) && !document.selection.contains(hover.selected())) {
            SceneLayout.Placed placed = layout.find(hover.selected());
            if (placed != null) {
                outline(placed.bounds(), dx, dy, HOVER_COLOR);
            }
        }

        // The tool's handles, and while dragging the grid and snap guides, may reach past the
        // interface's own edges: draw them over the whole region.
        Draw2D.resetBounds();
        Rectangle grid = gridArea;
        int step = gridStep;
        if ((grid != null) && (step >= 4)) {
            for (int gy = grid.y; gy <= (grid.y + grid.height); gy += step) {
                for (int gx = grid.x; gx <= (grid.x + grid.width); gx += step) {
                    Draw2D.fillRect(gx + dx, gy + dy, 1, 1, GRID_COLOR, GRID_ALPHA);
                }
            }
        }
        Gizmo.draw(tool, layout, document.selection, dx, dy);
        for (Snap.Guide guide : guides) {
            if (guide.vertical()) {
                Draw2D.drawLineY(guide.position() + dx, guide.from() + dy, (guide.to() - guide.from()) + 1, GUIDE_COLOR);
            } else {
                Draw2D.drawLineX(guide.from() + dx, guide.position() + dy, (guide.to() - guide.from()) + 1, GUIDE_COLOR);
            }
        }

        Rectangle drop = dropPreview;
        if (drop != null) {
            Draw2D.fillRect(drop.x + dx, drop.y + dy, drop.width, drop.height, HOVER_COLOR, BOX_ALPHA);
            Draw2D.drawRect(drop.x + dx, drop.y + dy, drop.width, drop.height, 0xffffff);
        }

        Rectangle box = selectionBox;
        if (box != null) {
            Draw2D.fillRect(box.x + dx, box.y + dy, box.width, box.height, HOVER_COLOR, BOX_ALPHA);
            Draw2D.drawRect(box.x + dx, box.y + dy, box.width, box.height, HOVER_COLOR);
        }
    }

    /** Where a container is drawn (the first place, if it is used more than once). */
    private static SceneLayout.Placed findContainer(SceneLayout layout, IfType container) {
        if (layout.root().selected().component() == container) {
            return null; // the interface itself: no need to mark it
        }
        for (SceneLayout.Placed placed : layout.all()) {
            if (placed.selected().component() == container) {
                return placed;
            }
        }
        return null;
    }

    private static void outline(Rectangle bounds, int dx, int dy, int color) {
        Draw2D.drawRect(bounds.x + dx - 1, bounds.y + dy - 1, bounds.width + 2, bounds.height + 2, color);
    }

    /* Selecting in the Scene */

    /** The Scene tool in use (Q, W, E, R). */
    public Tool getTool() {
        return tool;
    }

    public void setTool(Tool tool) {
        this.tool = tool;
        Settings.setTool(tool);
        toolBar.sync();
        menuBar.sync();
        updateInterfaces();
    }

    /** Whether moving and resizing snap (Cmd/Ctrl held while dragging turns it off for the drag). */
    public boolean isSnap() {
        return snap;
    }

    public void setSnap(boolean snap) {
        this.snap = snap;
        Settings.setSnap(snap);
        toolBar.sync();
        menuBar.sync();
    }

    /** The snapping grid's spacing (1 for no grid). */
    public int getGridSize() {
        return gridSize;
    }

    public void setGridSize(int gridSize) {
        this.gridSize = Math.clamp(gridSize, 1, 64);
        Settings.setGrid(this.gridSize);
        toolBar.sync();
    }

    /** Whether Space is held in the Scene (dragging then pans it). */
    public boolean isSpaceDown() {
        return spaceDown;
    }

    public void setSpaceDown(boolean down) {
        if (spaceDown != down) {
            spaceDown = down;
            setCursor(java.awt.Cursor.getPredefinedCursor(down ? java.awt.Cursor.HAND_CURSOR : java.awt.Cursor.DEFAULT_CURSOR));
        }
    }

    /** The snap guide lines to draw (while dragging). */
    void setGuides(List<Snap.Guide> guides) {
        this.guides = List.copyOf(guides);
    }

    /** The grid to show while dragging: over a container's bounds, or none (null). */
    void setGrid(Rectangle area, int step) {
        gridArea = area;
        gridStep = step;
        updateInterfaces();
    }

    /** Shows (or, with null, hides) where something dragged from the Library would land. */
    void setDropPreview(Rectangle area) {
        dropPreview = area;
        updateInterfaces();
    }

    /** What a drag is doing, for the status bar, or null. */
    public String getDragInfo() {
        return dragInfo;
    }

    void setDragInfo(String info) {
        dragInfo = info;
    }

    /** Where the Scene is scrolled to. */
    public Point getScenePosition() {
        return scene.getViewport().getViewPosition();
    }

    /** Scrolls the Scene (as far as it can go). */
    public void setScenePosition(Point position) {
        JViewport viewport = scene.getViewport();
        Dimension view = viewport.getViewSize();
        Dimension extent = viewport.getExtentSize();
        viewport.setViewPosition(new Point(Math.clamp(position.x, 0, Math.max(0, view.width - extent.width)),
            Math.clamp(position.y, 0, Math.max(0, view.height - extent.height))));
    }

    /** Passes a mouse wheel turn over the game screen on to the Scene's scroll bars. */
    void scrollScene(java.awt.event.MouseWheelEvent event) {
        scene.dispatchEvent(SwingUtilities.convertMouseEvent(this, event, scene));
    }

    /** In Preview mode the game has the mouse and keyboard; in Edit mode (the default) the editor does. */
    public boolean isPreview() {
        return preview;
    }

    public void setPreview(boolean preview) {
        this.preview = preview;
        gameInput = preview;
        if (!preview) {
            mouseX = -1; // the game no longer sees the mouse
            mouseY = -1;
        }
        setHovered(null);
        setSelectionBox(null);
        toolBar.sync();
        menuBar.sync();
    }

    /** Selects the active interface itself, so no layer is selected (Escape). */
    public void deselect() {
        if (Editor.active() == null) {
            return;
        }
        setSelectionBox(null);
        Editor.select(java.util.List.of());
        hierarchy.showSelection();
        selectionChanged();
    }

    /** The active interface laid out as it is drawn now (see {@link SceneLayout}), or null if none is open. */
    public SceneLayout sceneLayout() {
        Document document = Editor.active();
        return (document == null) ? null : SceneLayout.of(document, this::isShownInScene);
    }

    /** The component under the mouse, outlined in blue, or null. */
    public SceneLayout.Placed getHovered() {
        return hovered;
    }

    public void setHovered(SceneLayout.Placed hovered) {
        SceneLayout.Placed old = this.hovered;
        this.hovered = hovered;
        if ((old == null) ? (hovered != null) : ((hovered == null) || !old.selected().equals(hovered.selected()))) {
            updateInterfaces(); // the sidebar and chat box are only redrawn when asked
        }
    }

    /** The selection box being dragged (game coordinates), or null. */
    public Rectangle getSelectionBox() {
        return selectionBox;
    }

    public void setSelectionBox(Rectangle box) {
        selectionBox = box;
        updateInterfaces();
    }

    /** Hides the active interface's hidden components (the Hierarchy's eye icons). */
    @Override
    protected boolean isInterfaceShown(IfType iface) {
        return isShownInScene(iface);
    }

    /** Whether a component is drawn: not hidden (with its eye) in any interface on the game screen. */
    private boolean isShownInScene(IfType iface) {
        for (Document document : Editor.displayed()) {
            if (document.hidden.contains(iface.id)) {
                return false;
            }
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
        synchronized (Interfaces.LOCK) { // as a frame is drawn: none sees half of this
            viewportInterfaceID = -1;
            viewportOverlayInterfaceID = -1;
            sidebarInterfaceID = -1;
            chatInterfaceID = -1;
            stickyChatInterfaceID = -1;
            fullscreenInterfaceID = -1;
            redrawTitleBackground = true; // redraw the frame the Fullscreen region covered
            updateInterfaces();
        }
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
