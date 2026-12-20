package rspsi.gui;

import java.awt.Component;
import java.awt.Cursor;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.function.Function;

import javax.swing.JComponent;
import javax.swing.SwingUtilities;

import com.l2fprod.common.propertysheet.PropertySheetTable;
import com.l2fprod.common.propertysheet.PropertySheetTableModel;

import client.IfType;
import client.Model;
import client.NPCType;
import client.ObjType;
import rspsi.Document;
import rspsi.Editor;
import rspsi.History;
import rspsi.IfTypeBean;
import rspsi.Interfaces;
import rspsi.Layers;
import rspsi.scene.SceneLayout;
import rspsi.Selected;
import rspsi.cache.MediaArchive;
import rspsi.library.Asset;
import rspsi.library.Category;
import rspsi.library.GameThread;
import rspsi.library.Library;

/**
 * Dragging from the Library into the editor (plain mouse handling, as for the Hierarchy: all of
 * it is in one window). What is under the mouse when it is let go decides what happens:
 * <ul>
 * <li>the Scene: a new component at that point, in the container under it: a sprite becomes an
 * image component, a model, item or NPC a model component (NPCs as chat heads), and an
 * interface becomes a layer as it is (as Interface > Insert > Existing Object does);</li>
 * <li>the Hierarchy: the same, into the container row under the mouse, or after the layer;</li>
 * <li>the Project tab: into the project (an interface to work on, anything else as a reference);</li>
 * <li>a field in the Inspector: a sprite onto an image name, a model, item or NPC onto a model
 * ID, a font onto a font ID, an animation onto an animation ID, for the selected component.</li>
 * </ul>
 * Each drop is one undoable step. Escape (or letting go anywhere else) drops nothing.
 */
final class LibraryDrag extends MouseAdapter {

    private static final int THRESHOLD = 6;
    /** The size of a new model component. */
    private static final int MODEL_SIZE = 64;

    private final Workspace workspace;
    private final JComponent source;
    private final Function<Point, Asset> assetAt;
    private Point pressed;
    private Asset dragging;
    /** What a click (pressing and letting go without dragging) on an asset does. */
    private java.util.function.Consumer<Asset> clicked;

    private LibraryDrag(Workspace workspace, JComponent source, Function<Point, Asset> assetAt) {
        this.workspace = workspace;
        this.source = source;
        this.assetAt = assetAt;
    }

    /**
     * Lets assets be dragged out of a list or table; a click on one (without dragging) calls
     * {@code clicked}.
     */
    static LibraryDrag install(Workspace workspace, JComponent source, Function<Point, Asset> assetAt,
                               java.util.function.Consumer<Asset> clicked) {
        LibraryDrag drag = new LibraryDrag(workspace, source, assetAt);
        drag.clicked = clicked;
        // Ahead of the component's own listeners, so a press is known before it selects.
        java.awt.event.MouseListener[] others = source.getMouseListeners();
        for (java.awt.event.MouseListener other : others) {
            source.removeMouseListener(other);
        }
        source.addMouseListener(drag);
        for (java.awt.event.MouseListener other : others) {
            source.addMouseListener(other);
        }
        source.addMouseMotionListener(drag);
        return drag;
    }

    /** Whether the mouse button is down on the source (a click or a drag may follow). */
    boolean isPressed() {
        return pressed != null;
    }

    /** Whether an asset is being dragged. */
    boolean isDragging() {
        return dragging != null;
    }

    /** Stops dragging without dropping. */
    void cancel() {
        dragging = null;
        pressed = null;
        clearHints();
    }

    @Override
    public void mousePressed(MouseEvent e) {
        pressed = SwingUtilities.isLeftMouseButton(e) ? e.getPoint() : null;
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        if (pressed == null) {
            return;
        }
        if (dragging == null) {
            if (pressed.distance(e.getPoint()) < THRESHOLD) {
                return;
            }
            dragging = assetAt.apply(pressed);
            if ((dragging == null) || !droppable(dragging)) {
                dragging = null;
                pressed = null;
                return;
            }
        }
        Drop drop = dropAt(e);
        showHint(drop);
        source.setCursor(Cursor.getPredefinedCursor((drop == null) ? Cursor.DEFAULT_CURSOR : Cursor.HAND_CURSOR));
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        if ((dragging == null) && (pressed != null) && (clicked != null)) {
            Asset asset = assetAt.apply(e.getPoint());
            if (asset != null) {
                clicked.accept(asset); // a click, not a drag
            }
        }
        if (dragging != null) {
            Drop drop = dropAt(e);
            Asset asset = dragging;
            cancel();
            source.setCursor(Cursor.getDefaultCursor());
            if (drop != null) {
                drop.apply(asset);
            }
        }
        pressed = null;
    }

    /** Whether anything can be dropped (everything can go into the project, at least). */
    private static boolean droppable(Asset asset) {
        return true;
    }

    /** Whether an asset can become a component (in the Scene or the Hierarchy). */
    private static boolean insertable(Asset asset) {
        return switch (asset.category()) {
            case SPRITES, MODELS, ITEMS, NPCS, INTERFACES -> true;
            default -> false;
        };
    }

    /* Where a drop would go */

    /** A place to drop: what to show while over it, and what dropping there does. */
    private interface Drop {
        void hint();

        void apply(Asset asset);
    }

    private Drop dropAt(MouseEvent e) {
        Component root = workspace.getWindow().getContentPane();
        Point at = SwingUtilities.convertPoint(source, e.getPoint(), root);
        Component under = SwingUtilities.getDeepestComponentAt(root, at.x, at.y);
        if (under == null) {
            return null;
        }
        Point local = SwingUtilities.convertPoint(root, at, under);
        if (under == workspace) {
            return sceneDrop(workspace.toGamePoint(local.x, local.y));
        }
        if (under == workspace.hierarchy.getTree()) {
            return treeDrop(local);
        }
        if (SwingUtilities.isDescendingFrom(under, workspace.projectPanel)) {
            return projectDrop();
        }
        PropertySheetTable sheet = workspace.propertyPanel.getSheet().getTable();
        if ((under == sheet) || SwingUtilities.isDescendingFrom(under, sheet)) {
            return fieldDrop(sheet, SwingUtilities.convertPoint(under, local, sheet));
        }
        return null;
    }

    /** Into the Scene: in the innermost container under the point, centred on it. */
    private Drop sceneDrop(Point point) {
        Document document = Editor.active();
        if ((point == null) || (document == null) || workspace.isPreview() || !insertable(dragging)) {
            return null;
        }
        SceneLayout layout = workspace.sceneLayout();
        if (!layout.root().visible().contains(point)) {
            return null;
        }
        SceneLayout.Placed into = null;
        for (SceneLayout.Placed hit : layout.hits(point)) {
            if (hit.isContainer()) {
                into = hit;
                break;
            }
        }
        IfType container = (into == null) ? document.root : into.selected().component();
        int containerLayer = (into == null) ? -1 : into.selected().layer();
        Rectangle box = (into == null) ? layout.root().bounds() : into.bounds();
        java.awt.Dimension size = size(dragging);
        int x = point.x - box.x - (size.width / 2);
        int y = (point.y - box.y - (size.height / 2)) + ((into == null) ? 0 : scroll(container));
        Rectangle ghost = new Rectangle(point.x - (size.width / 2), point.y - (size.height / 2), size.width, size.height);
        return new Drop() {
            @Override
            public void hint() {
                workspace.setDropPreview(ghost);
                workspace.hierarchy.setDropHint(null, false);
            }

            @Override
            public void apply(Asset asset) {
                insert(workspace, asset, document, container, containerLayer, container.childID.length, x, y);
            }
        };
    }

    /** Into the Hierarchy: into a container's row (on top, centred), or after a layer (at its place). */
    private Drop treeDrop(Point point) {
        if (!insertable(dragging)) {
            return null;
        }
        HierarchyPanel.LibraryTarget target = workspace.hierarchy.libraryTargetAt(point);
        if (target == null) {
            return null;
        }
        java.awt.Dimension size = size(dragging);
        return new Drop() {
            @Override
            public void hint() {
                workspace.setDropPreview(null);
                workspace.hierarchy.setDropHint(target.mark(), target.into());
            }

            @Override
            public void apply(Asset asset) {
                IfType container = target.container();
                int x = target.into() ? (container.width - size.width) / 2 : target.x();
                int y = target.into() ? (container.height - size.height) / 2 : target.y();
                insert(workspace, asset, target.document(), container, target.containerLayer(), target.index(), x, y);
            }
        };
    }

    /** Onto the Project tab: into the project (an interface to work on, anything else as a reference). */
    private Drop projectDrop() {
        return new Drop() {
            @Override
            public void hint() {
                workspace.setDropPreview(null);
                workspace.hierarchy.setDropHint(null, false);
            }

            @Override
            public void apply(Asset asset) {
                workspace.addToProject(asset);
            }
        };
    }

    /** Onto a field of the Inspector that takes what is dragged. */
    private Drop fieldDrop(PropertySheetTable sheet, Point point) {
        int row = sheet.rowAtPoint(point);
        Selected selected = Editor.firstSelected();
        if ((row < 0) || (selected == null)) {
            return null;
        }
        PropertySheetTableModel.Item item = sheet.getSheetModel().getPropertySheetElement(row);
        if ((item == null) || !item.isProperty()) {
            return null;
        }
        String field = item.getProperty().getName();
        boolean fits = switch (dragging.category()) {
            case SPRITES -> field.equals("imageName") || field.equals("activeImageName");
            case MODELS, ITEMS, NPCS -> field.equals("modelID") || field.equals("activeModelID");
            case FONTS -> field.equals("fontID");
            case ANIMATIONS -> field.equals("seqID") || field.equals("activeSeqID");
            default -> false;
        };
        if (!fits) {
            return null;
        }
        return new Drop() {
            @Override
            public void hint() {
                workspace.setDropPreview(null);
                workspace.hierarchy.setDropHint(null, false);
                sheet.changeSelection(row, 1, false, false);
            }

            @Override
            public void apply(Asset asset) {
                setField(asset, selected, field);
            }
        };
    }

    private void showHint(Drop drop) {
        if (drop == null) {
            clearHints();
        } else {
            drop.hint();
        }
    }

    private void clearHints() {
        workspace.setDropPreview(null);
        workspace.hierarchy.setDropHint(null, false);
    }

    /* What a drop does */

    /** The size of the component an asset would become. */
    static java.awt.Dimension size(Asset asset) {
        if (asset.category() == Category.SPRITES) {
            MediaArchive.Group group = Library.group(asset);
            if ((group != null) && (asset.id() < group.sprites.size())) {
                MediaArchive.Sprite sprite = group.sprites.get(asset.id());
                return new java.awt.Dimension(sprite.width, sprite.height);
            }
        }
        if (asset.category() == Category.INTERFACES) {
            IfType iface = Interfaces.get(asset.id());
            return (iface == null) ? new java.awt.Dimension(1, 1) : new java.awt.Dimension(iface.width, iface.height);
        }
        return new java.awt.Dimension(MODEL_SIZE, MODEL_SIZE);
    }

    static int scroll(IfType container) {
        return Math.max(0, Math.min(container.scrollPosition, container.scrollableHeight - container.height));
    }

    /** Inserts an asset into a container as a new (or, for an interface, existing) layer, and selects it. */
    static void insert(Workspace workspace, Asset asset, Document document, IfType container, int containerLayer, int index, int x, int y) {
        if (Editor.active() != document) {
            Editor.activate(document);
        }
        switch (asset.category()) {
            case INTERFACES -> {
                Selected added = Layers.insertExisting(container, containerLayer, index, asset.id(), x, y);
                if (added == null) {
                    workspace.showMessage("Interface " + asset.id() + " cannot go inside itself.");
                } else {
                    workspace.edited(List.of(added));
                }
            }
            case SPRITES -> {
                MediaArchive.Group group = Library.group(asset);
                if ((group == null) || (group.name == null)) {
                    workspace.showMessage("This sprite group's name is not known (only its hash), so an interface cannot name it.");
                    return;
                }
                String name = group.name;
                int sprite = asset.id();
                done(workspace, Layers.insertNew(document, container, containerLayer, index, IfType.TYPE_IMAGE, x, y,
                    "Insert sprite " + name + "," + sprite, made -> {
                        IfTypeBean bean = new IfTypeBean(made);
                        bean.setImageName(name);
                        bean.setImageIndex(sprite);
                        Interfaces.fitBounds(made);
                    }));
            }
            case MODELS, ITEMS, NPCS -> modelView(asset).thenAccept(view -> SwingUtilities.invokeLater(() ->
                done(workspace, Layers.insertNew(document, container, containerLayer, index, IfType.TYPE_MODEL, x, y,
                    "Insert " + asset.title(), made -> {
                        made.width = MODEL_SIZE;
                        made.height = MODEL_SIZE;
                        made.modelType = modelType(asset);
                        made.modelID = asset.id();
                        made.modelZoom = view[0];
                        made.modelPitch = view[1];
                        made.modelYaw = view[2];
                    }))));
            default -> {
            }
        }
    }

    static void done(Workspace workspace, Selected added) {
        if (added == null) {
            workspace.showMessage("There is no free interface ID left.");
        } else {
            workspace.edited(List.of(added));
        }
    }

    /** The interface model type that shows an asset: a model, an item, or an NPC's head. */
    private static int modelType(Asset asset) {
        return switch (asset.category()) {
            case ITEMS -> IfType.MODEL_TYPE_OBJ;
            case NPCS -> IfType.MODEL_TYPE_NPC;
            default -> IfType.MODEL_TYPE_NORMAL;
        };
    }

    /**
     * How a new model component looks at an asset (zoom, pitch, yaw): an item as its icon is
     * drawn (scaled to the component), anything else fitted to the component. Worked out on the
     * game thread, once the model has been read.
     */
    private static java.util.concurrent.CompletableFuture<int[]> modelView(Asset asset) {
        int id = asset.id();
        return GameThread.submitRetrying(() -> {
            Model model;
            switch (asset.category()) {
                case ITEMS -> {
                    ObjType obj = ObjType.get(id);
                    return new int[]{Math.max(1, (obj.iconZoom * 32) / MODEL_SIZE), obj.iconPitch, obj.iconYaw};
                }
                case NPCS -> model = NPCType.get(id).getHeadModel();
                default -> model = Model.tryGet(id);
            }
            if (model == null) {
                return null;
            }
            model.calculateBoundsCylinder();
            int extent = Math.max(model.radius, Math.max(model.maxY, model.minY));
            return new int[]{Math.max(64, (extent * 512 * 5) / (2 * MODEL_SIZE)), 0, 0};
        }, 100).thenApply(view -> (view != null) ? view : new int[]{1000, 0, 0});
    }

    /** Sets a field of the selected component from a dropped asset, as one undoable step. */
    private void setField(Asset asset, Selected selected, String field) {
        IfType component = selected.component();
        History.record("Set " + field + " to " + asset.title(), List.of(component.id), () -> {
            synchronized (Interfaces.LOCK) {
                IfTypeBean bean = new IfTypeBean(component);
                switch (field) {
                    case "imageName" -> {
                        MediaArchive.Group group = Library.group(asset);
                        if ((group != null) && (group.name != null)) {
                            bean.setImageName(group.name);
                            bean.setImageIndex(asset.id());
                        }
                    }
                    case "activeImageName" -> {
                        MediaArchive.Group group = Library.group(asset);
                        if ((group != null) && (group.name != null)) {
                            bean.setActiveImageName(group.name);
                            bean.setActiveImageIndex(asset.id());
                        }
                    }
                    case "modelID" -> {
                        bean.setModelType(modelType(asset));
                        bean.setModelID(asset.id());
                    }
                    case "activeModelID" -> {
                        bean.setActiveModelType(modelType(asset));
                        bean.setActiveModelID(asset.id());
                    }
                    case "fontID" -> bean.setFontID(asset.id());
                    case "seqID" -> bean.setSeqID(asset.id());
                    case "activeSeqID" -> bean.setActiveSeqID(asset.id());
                    default -> {
                    }
                }
            }
        });
        workspace.edited(null);
    }

}
