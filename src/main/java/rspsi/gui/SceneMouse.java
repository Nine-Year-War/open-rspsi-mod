package rspsi.gui;

import java.awt.Cursor;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.InputEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import javax.swing.SwingUtilities;

import client.IfType;
import rspsi.Document;
import rspsi.Editor;
import rspsi.History;
import rspsi.Interfaces;
import rspsi.Layers;
import rspsi.scene.SceneLayout;
import rspsi.scene.SceneLayout.Placed;
import rspsi.Selected;
import rspsi.scene.Snap;
import rspsi.scene.Tool;

/**
 * The mouse in the Scene (in Edit mode; in Preview mode the game has it).
 *
 * <p>Selecting, with any tool:
 * <ul>
 * <li>hovering outlines the component under the mouse;</li>
 * <li>a click selects the topmost component (not a container) under the mouse, or the innermost
 * container if there is only that; on empty space, the interface itself;</li>
 * <li>Shift- or Cmd/Ctrl-click adds or removes a component;</li>
 * <li>Alt-click cycles through everything under the mouse, topmost first;</li>
 * <li>dragging on empty space (or with the Select tool) draws a selection box;</li>
 * <li>a click on another interface kept shown beside the active one switches to it;</li>
 * <li>a right-click selects what is under the mouse (unless it is selected already) and opens
 * the component menu (see {@link ComponentMenu}), whose Add puts things at the mouse.</li>
 * </ul>
 *
 * <p>With the Move and Resize tools, dragging the selection (or something not selected, which
 * selects it first) moves it; the Move tool's arrows move along one axis, and the Resize tool's
 * handles resize. With the Rotate tool, dragging a selected model turns it and the mouse wheel
 * zooms it. Moving and resizing snap (see {@link Snap}) unless snapping is off or Cmd/Ctrl is
 * held; Shift keeps a move to one axis, or a corner resize to the same shape. Each drag is one
 * undoable step; Escape cancels it. The middle button, or Space with the left, pans the Scene.
 */
final class SceneMouse extends MouseAdapter {

    /** How far (game pixels) the mouse must move with the button down to start a drag. */
    private static final int DRAG_THRESHOLD = 3;
    /** How much a model turns per pixel dragged (of 2048 for a whole turn). */
    private static final int TURN_PER_PIXEL = 4;

    /** What a press turns into. */
    private enum Mode {
        NONE, CLICK, BOX, MOVE, RESIZE, ROTATE, PAN
    }

    /** A dragged component's state when the drag began. */
    private record Item(Selected selected, Rectangle bounds, int x, int y, int yaw, int pitch) {

        static Item of(Selected selected, Rectangle bounds) {
            IfType c = selected.component();
            boolean layer = !selected.isWhole();
            return new Item(selected, bounds, layer ? selected.parent().childX[selected.layer()] : 0,
                layer ? selected.parent().childY[selected.layer()] : 0, c.modelYaw, c.modelPitch);
        }
    }

    private final Workspace workspace;

    /** What the press will do once the mouse moves far enough, and what it is doing now. */
    private Mode pending = Mode.NONE;
    private Mode mode = Mode.NONE;
    /** Where the button went down (game coordinates), or null. */
    private Point pressed;
    /** The handle pressed (for a move, MOVE_FREE unless an arrow). */
    private Gizmo.Part part = Gizmo.Part.MOVE_FREE;
    /** A press on the selection with Move/Resize: if no drag follows, select what was under it. */
    private Placed clickedInSelection;

    /* The drag going on */
    private History.Session session;
    private List<Item> items = List.of();
    private Rectangle startBounds;
    private Snap.Targets targets;
    private boolean changed;

    /* Panning */
    private Point panFrom;
    private Point panView;

    SceneMouse(Workspace workspace) {
        this.workspace = workspace;
    }

    private boolean editing() {
        return !workspace.isPreview() && (Editor.active() != null);
    }

    private SceneLayout layout() {
        return workspace.sceneLayout();
    }

    /** Whether a tool drag (move, resize, rotate) is going on. */
    boolean isDragging() {
        return session != null;
    }

    /* Hover */

    @Override
    public void mouseMoved(MouseEvent event) {
        if (!editing()) {
            workspace.setHovered(null);
            return;
        }
        Point point = workspace.toGamePoint(event.getX(), event.getY());
        SceneLayout layout = layout();
        workspace.setDragInfo(null); // a model zoom's readout, once the mouse moves on
        workspace.setHovered((point == null) ? null : layout.pick(point));
        workspace.setCursor(Cursor.getPredefinedCursor(cursorAt(layout, point)));
    }

    private int cursorAt(SceneLayout layout, Point point) {
        if (workspace.isSpaceDown()) {
            return Cursor.HAND_CURSOR;
        }
        if (point == null) {
            return Cursor.DEFAULT_CURSOR;
        }
        Tool tool = workspace.getTool();
        Gizmo.Handle handle = Gizmo.at(Gizmo.handles(tool, layout, Editor.selection()), point);
        if (handle != null) {
            return handle.part().cursor;
        }
        if (((tool == Tool.MOVE) || (tool == Tool.RESIZE)) && (inSelection(layout, point) != null)) {
            return Cursor.MOVE_CURSOR;
        }
        return Cursor.DEFAULT_CURSOR;
    }

    @Override
    public void mouseExited(MouseEvent event) {
        workspace.setHovered(null);
    }

    /* Pressing */

    @Override
    public void mousePressed(MouseEvent event) {
        workspace.requestFocusInWindow(); // so shortcuts and Escape reach the editor
        if ((session != null) || (mode != Mode.NONE)) {
            return; // another button during a drag
        }
        if ((event.isPopupTrigger() || SwingUtilities.isRightMouseButton(event)) && !workspace.isSpaceDown()) {
            if (editing()) {
                showMenu(event);
            }
            return;
        }
        boolean left = SwingUtilities.isLeftMouseButton(event);
        if (!workspace.isPreview() && (SwingUtilities.isMiddleMouseButton(event) || (left && workspace.isSpaceDown()))) {
            mode = Mode.PAN;
            panFrom = event.getLocationOnScreen();
            panView = workspace.getScenePosition();
            workspace.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
            return;
        }
        if (!editing() || !left) {
            return;
        }
        Point point = workspace.toGamePoint(event.getX(), event.getY());
        if (point == null) {
            return;
        }
        pressed = point;
        clickedInSelection = null;
        SceneLayout layout = layout();
        List<Selected> selection = Editor.selection();
        Tool tool = workspace.getTool();

        Gizmo.Handle handle = Gizmo.at(Gizmo.handles(tool, layout, selection), point);
        if (handle != null) {
            part = handle.part();
            if (part.resizes() && (event.getClickCount() == 2)) {
                fitContent(selection);
                pressed = null;
                return;
            }
            pending = (part == Gizmo.Part.ROTATE) ? Mode.ROTATE : (part.resizes() ? Mode.RESIZE : Mode.MOVE);
            return;
        }

        part = Gizmo.Part.MOVE_FREE;
        boolean modifiers = (event.getModifiersEx() & (InputEvent.SHIFT_DOWN_MASK | EditorMenuBar.MENU_MASK | InputEvent.ALT_DOWN_MASK)) != 0;
        if ((tool == Tool.SELECT) || modifiers) {
            pending = Mode.CLICK;
            return;
        }

        if (inSelection(layout, point) != null) {
            // On the selection: a drag moves it (Move, Resize); a click selects what is under the mouse.
            clickedInSelection = layout.pick(point);
            pending = (tool == Tool.ROTATE) ? Mode.CLICK : Mode.MOVE;
            return;
        }
        Placed hit = layout.pick(point);
        if (hit == null) {
            pending = Mode.CLICK; // empty space: click or box
            return;
        }
        // Something not selected: select it now, so a drag moves (or turns) it straight away.
        select(layout, List.of(hit.selected()));
        if (tool == Tool.ROTATE) {
            pending = (hit.selected().component().type == IfType.TYPE_MODEL) ? Mode.ROTATE : Mode.NONE;
        } else {
            pending = Mode.MOVE;
        }
    }

    /* The component menu */

    /**
     * A right-click: selects what is under the mouse, unless it is part of the selection, and opens
     * the component menu, adding at the mouse in the innermost container under it.
     */
    private void showMenu(MouseEvent event) {
        Point point = workspace.toGamePoint(event.getX(), event.getY());
        if (point == null) {
            return;
        }
        SceneLayout layout = layout();
        if (!layout.root().visible().contains(point)) {
            // On another interface kept shown beside this one: switch to it.
            for (Document other : Editor.shownWith(Editor.active())) {
                SceneLayout otherLayout = SceneLayout.of(other, iface -> !other.hidden.contains(iface.id));
                if (otherLayout.root().visible().contains(point)) {
                    Editor.activate(other);
                    layout = layout();
                    break;
                }
            }
        }
        Placed hit = layout.pick(point);
        if (inSelection(layout, point) == null) {
            select(layout, (hit == null) ? List.of() : List.of(hit.selected()));
        }

        Document document = Editor.active();
        ComponentMenu.Place place = null;
        if (layout.root().visible().contains(point)) {
            Placed into = null;
            for (Placed under : layout.hits(point)) {
                if (under.isContainer()) {
                    into = under;
                    break;
                }
            }
            IfType container = (into == null) ? document.root : into.selected().component();
            Rectangle box = (into == null) ? layout.root().bounds() : into.bounds();
            if (container.childID != null) {
                place = new ComponentMenu.Place(document, container, (into == null) ? -1 : into.selected().layer(),
                    container.childID.length, point.x - box.x, (point.y - box.y) + ((into == null) ? 0 : LibraryDrag.scroll(container)),
                    false);
            }
        }
        ComponentMenu.show(workspace, event.getComponent(), event.getX(), event.getY(), place);
    }

    /** The selected layer whose visible part is under a point, or null. */
    private static Placed inSelection(SceneLayout layout, Point point) {
        for (Selected selected : Layers.movable(Editor.selection())) {
            Placed placed = layout.find(selected);
            if ((placed != null) && placed.visible().contains(point)) {
                return placed;
            }
        }
        return null;
    }

    /* Dragging */

    @Override
    public void mouseDragged(MouseEvent event) {
        if (mode == Mode.PAN) {
            Point now = event.getLocationOnScreen();
            workspace.setScenePosition(new Point(panView.x - (now.x - panFrom.x), panView.y - (now.y - panFrom.y)));
            return;
        }
        if ((pressed == null) || !editing()) {
            return;
        }
        Point point = workspace.toGamePointAnywhere(event.getX(), event.getY());
        if (mode == Mode.NONE) {
            if ((pending == Mode.NONE) || (pressed.distance(point) < DRAG_THRESHOLD)) {
                return;
            }
            start(pending);
        }
        boolean shift = (event.getModifiersEx() & InputEvent.SHIFT_DOWN_MASK) != 0;
        boolean snap = workspace.isSnap() && ((event.getModifiersEx() & EditorMenuBar.MENU_MASK) == 0);
        switch (mode) {
            case BOX -> workspace.setSelectionBox(box(pressed, point));
            case MOVE -> moveTo(point, shift, snap);
            case RESIZE -> resizeTo(point, shift, snap);
            case ROTATE -> rotateTo(point, shift);
            default -> {
            }
        }
    }

    /** Begins what the press was waiting for, now that the mouse has moved. */
    private void start(Mode what) {
        SceneLayout layout = layout();
        workspace.setHovered(null);
        List<Selected> selection = Editor.selection();
        switch (what) {
            case CLICK -> mode = Mode.BOX;
            case MOVE -> begin(layout, Layers.movable(selection), "Move", Mode.MOVE);
            case RESIZE -> begin(layout, Gizmo.targets(selection), "Resize", Mode.RESIZE);
            case ROTATE -> begin(layout, Layers.movable(selection).stream()
                .filter(selected -> selected.component().type == IfType.TYPE_MODEL).toList(), "Rotate", Mode.ROTATE);
            default -> {
            }
        }
        if (mode == Mode.NONE) {
            pending = Mode.NONE; // nothing to drag
        }
    }

    private void begin(SceneLayout layout, List<Selected> selected, String name, Mode as) {
        if (selected.isEmpty()) {
            return;
        }
        List<Item> started = new ArrayList<>();
        Rectangle union = null;
        Set<Integer> ids = new LinkedHashSet<>();
        for (Selected item : selected) {
            Placed placed = layout.find(item);
            Rectangle bounds = (placed != null) ? new Rectangle(placed.bounds()) : null;
            started.add(Item.of(item, bounds));
            if (bounds != null) {
                if (union == null) {
                    union = new Rectangle(bounds);
                } else {
                    union.add(bounds);
                }
            }
            ids.add(item.component().id);
            if (!item.isWhole()) {
                ids.add(item.parent().id);
            }
        }
        if ((union == null) && (as != Mode.ROTATE)) {
            return; // nothing of it is drawn
        }
        items = started;
        startBounds = union;
        targets = targetsFor(layout, selected);
        session = History.begin(name, ids);
        changed = false;
        mode = as;
        if ((as != Mode.ROTATE) && workspace.isSnap()) {
            workspace.setGrid(targets.container(), targets.grid());
        }
    }

    /** What the dragged components snap to: their container, and the other components in it. */
    private Snap.Targets targetsFor(SceneLayout layout, List<Selected> selected) {
        Selected first = selected.get(0);
        Rectangle container;
        IfType parent;
        if (first.isWhole()) {
            container = SceneLayout.area(Editor.active().region); // the interface's region
            parent = null;
        } else {
            parent = first.parent();
            container = Layers.containerBounds(layout, parent);
        }
        List<Rectangle> others = new ArrayList<>();
        if (parent != null) {
            for (Placed placed : layout.all()) {
                if ((placed.selected().parent() == parent) && !placed.visible().isEmpty() && !selected.contains(placed.selected())) {
                    others.add(placed.bounds());
                }
            }
        }
        int distance = Math.max(2, 5 / workspace.getZoom());
        return new Snap.Targets(container, others, workspace.getGridSize(), distance);
    }

    private void moveTo(Point point, boolean shift, boolean snap) {
        int dx = point.x - pressed.x;
        int dy = point.y - pressed.y;
        boolean holdX = part == Gizmo.Part.MOVE_Y;
        boolean holdY = part == Gizmo.Part.MOVE_X;
        if (shift && !holdX && !holdY) {
            if (Math.abs(dx) >= Math.abs(dy)) {
                holdY = true;
            } else {
                holdX = true;
            }
        }
        List<Snap.Guide> guides = new ArrayList<>();
        if (snap) {
            Snap.Move snapped = Snap.move(startBounds, dx, dy, targets);
            dx = snapped.dx();
            dy = snapped.dy();
            for (Snap.Guide guide : snapped.guides()) {
                if (guide.vertical() ? !holdX : !holdY) {
                    guides.add(guide);
                }
            }
        }
        int moveX = holdX ? 0 : dx;
        int moveY = holdY ? 0 : dy;
        synchronized (Interfaces.LOCK) {
            for (Item item : items) {
                item.selected().parent().childX[item.selected().layer()] = Interfaces.position(item.x() + moveX);
                item.selected().parent().childY[item.selected().layer()] = Interfaces.position(item.y() + moveY);
            }
        }
        changed = (moveX != 0) || (moveY != 0);
        workspace.setGuides(guides);
        Item first = items.get(0);
        workspace.setDragInfo("Move " + signed(moveX) + ", " + signed(moveY) + "  (at " + (first.x() + moveX) + ", "
            + (first.y() + moveY) + ")");
        workspace.updateInterfaces();
    }

    private void resizeTo(Point point, boolean shift, boolean snap) {
        int dx = point.x - pressed.x;
        int dy = point.y - pressed.y;
        Rectangle u = startBounds;
        int left = u.x;
        int top = u.y;
        int right = u.x + u.width;
        int bottom = u.y + u.height;
        List<Snap.Guide> guides = new ArrayList<>();
        if (part.left()) {
            left = snap ? Snap.edge(true, left + dx, u, targets, guides) : left + dx;
        }
        if (part.right()) {
            right = snap ? Snap.edge(true, right + dx, u, targets, guides) : right + dx;
        }
        if (part.top()) {
            top = snap ? Snap.edge(false, top + dy, u, targets, guides) : top + dy;
        }
        if (part.bottom()) {
            bottom = snap ? Snap.edge(false, bottom + dy, u, targets, guides) : bottom + dy;
        }
        if (shift && part.corner() && (u.width > 0) && (u.height > 0)) {
            // Keep the shape: scale both sides by whichever changed more.
            double sx = (right - left) / (double) u.width;
            double sy = (bottom - top) / (double) u.height;
            double scale = (Math.abs(sx - 1) >= Math.abs(sy - 1)) ? sx : sy;
            int width = (int) Math.round(u.width * scale);
            int height = (int) Math.round(u.height * scale);
            if (part.left()) {
                left = right - width;
            } else {
                right = left + width;
            }
            if (part.top()) {
                top = bottom - height;
            } else {
                bottom = top + height;
            }
            guides.clear();
        }
        // At least a pixel across; the dragged edge stops there.
        if ((right - left) < 1) {
            if (part.left()) {
                left = right - 1;
            } else {
                right = left + 1;
            }
        }
        if ((bottom - top) < 1) {
            if (part.top()) {
                top = bottom - 1;
            } else {
                bottom = top + 1;
            }
        }
        Rectangle to = new Rectangle(left, top, right - left, bottom - top);
        double scaleX = to.width / (double) Math.max(1, u.width);
        double scaleY = to.height / (double) Math.max(1, u.height);
        synchronized (Interfaces.LOCK) {
            for (Item item : items) {
                Rectangle b = item.bounds();
                if (b == null) {
                    continue;
                }
                int x = to.x + (int) Math.round((b.x - u.x) * scaleX);
                int y = to.y + (int) Math.round((b.y - u.y) * scaleY);
                int width = (items.size() == 1) ? to.width : Math.max(1, (int) Math.round(b.width * scaleX));
                int height = (items.size() == 1) ? to.height : Math.max(1, (int) Math.round(b.height * scaleY));
                IfType component = item.selected().component();
                component.width = Interfaces.size(width);
                component.height = Interfaces.size(height);
                if (!item.selected().isWhole()) {
                    item.selected().parent().childX[item.selected().layer()] = Interfaces.position(item.x() + (x - b.x));
                    item.selected().parent().childY[item.selected().layer()] = Interfaces.position(item.y() + (y - b.y));
                }
            }
        }
        changed = !to.equals(u);
        workspace.setGuides(guides);
        workspace.setDragInfo("Resize " + to.width + " x " + to.height);
        workspace.updateInterfaces();
    }

    private void rotateTo(Point point, boolean shift) {
        int dx = point.x - pressed.x;
        int dy = point.y - pressed.y;
        if (shift) {
            if (Math.abs(dx) >= Math.abs(dy)) {
                dy = 0;
            } else {
                dx = 0;
            }
        }
        int yaw = 0;
        int pitch = 0;
        synchronized (Interfaces.LOCK) {
            for (Item item : items) {
                IfType model = item.selected().component();
                model.modelYaw = Math.floorMod(item.yaw() + (dx * TURN_PER_PIXEL), 2048);
                model.modelPitch = Math.floorMod(item.pitch() + (dy * TURN_PER_PIXEL), 2048);
                yaw = model.modelYaw;
                pitch = model.modelPitch;
            }
        }
        changed = (dx != 0) || (dy != 0);
        workspace.setDragInfo("Yaw " + yaw + ", pitch " + pitch + " (of 2048)");
        workspace.updateInterfaces();
    }

    /* Releasing */

    @Override
    public void mouseReleased(MouseEvent event) {
        if (mode == Mode.PAN) {
            mode = Mode.NONE;
            workspace.setCursor(Cursor.getDefaultCursor());
            return;
        }
        if ((pressed == null) || !editing()) {
            reset();
            return;
        }
        Point point = workspace.toGamePointAnywhere(event.getX(), event.getY());
        boolean add = (event.getModifiersEx() & (InputEvent.SHIFT_DOWN_MASK | EditorMenuBar.MENU_MASK)) != 0;
        switch (mode) {
            case BOX -> {
                Rectangle box = box(pressed, point);
                workspace.setSelectionBox(null);
                selectBox(box, add);
            }
            case MOVE, RESIZE, ROTATE -> finish(changed);
            default -> {
                if (pending == Mode.CLICK) {
                    click(point, add, (event.getModifiersEx() & InputEvent.ALT_DOWN_MASK) != 0);
                } else if (clickedInSelection != null) {
                    select(layout(), List.of(clickedInSelection.selected()));
                }
            }
        }
        reset();
    }

    /** Ends a tool drag: as one undoable step, or (cancelled, or nothing changed) putting things back. */
    private void finish(boolean commit) {
        if (session == null) {
            return;
        }
        if (commit) {
            session.commit();
        } else {
            session.cancel();
        }
        session = null;
        items = List.of();
        workspace.setGuides(List.of());
        workspace.setGrid(null, 0);
        workspace.setDragInfo(null);
        workspace.hierarchy.update();
        workspace.selectionChanged();
    }

    /** Escape: cancels a tool drag, putting everything back. Returns whether there was one. */
    boolean cancel() {
        if (session == null) {
            return false;
        }
        finish(false);
        reset();
        return true;
    }

    private void reset() {
        pressed = null;
        pending = Mode.NONE;
        mode = Mode.NONE;
        clickedInSelection = null;
        part = Gizmo.Part.MOVE_FREE;
    }

    /* The mouse wheel: zooms models with the Rotate tool; otherwise scrolls the Scene */

    @Override
    public void mouseWheelMoved(MouseWheelEvent event) {
        if (editing() && (workspace.getTool() == Tool.ROTATE) && (session == null)) {
            Point point = workspace.toGamePoint(event.getX(), event.getY());
            Gizmo.Handle handle = (point == null) ? null : Gizmo.at(Gizmo.handles(Tool.ROTATE, layout(), Editor.selection()), point);
            if (handle != null) {
                List<Selected> models = Layers.movable(Editor.selection()).stream()
                    .filter(selected -> selected.component().type == IfType.TYPE_MODEL).toList();
                double steps = event.getPreciseWheelRotation();
                History.recordMerging("Zoom model", models.stream().map(selected -> selected.component().id).distinct().toList(), () -> {
                    synchronized (Interfaces.LOCK) {
                        for (Selected selected : models) {
                            IfType model = selected.component();
                            // Further away (a larger zoom) as the wheel turns towards the user.
                            int zoomed = (int) Math.round(model.modelZoom * Math.pow(1.1, steps));
                            if (zoomed == model.modelZoom) {
                                zoomed += (steps > 0) ? 1 : -1;
                            }
                            model.modelZoom = Math.clamp(zoomed, 1, 65535);
                        }
                    }
                });
                workspace.setDragInfo("Zoom " + models.get(0).component().modelZoom);
                workspace.updateInterfaces();
                workspace.propertyPanel.update();
                return;
            }
        }
        workspace.scrollScene(event);
    }

    /* Selecting */

    private static Rectangle box(Point from, Point to) {
        return new Rectangle(Math.min(from.x, to.x), Math.min(from.y, to.y), Math.abs(to.x - from.x), Math.abs(to.y - from.y));
    }

    private void click(Point point, boolean add, boolean cycle) {
        SceneLayout layout = layout();
        if (!layout.root().visible().contains(point)) {
            // On another interface kept shown beside this one: switch to it.
            for (Document other : Editor.shownWith(Editor.active())) {
                SceneLayout otherLayout = SceneLayout.of(other, iface -> !other.hidden.contains(iface.id));
                if (otherLayout.root().visible().contains(point)) {
                    Editor.activate(other);
                    layout = layout();
                    add = false;
                    break;
                }
            }
        }
        Document document = Editor.active();

        if (cycle) {
            List<Placed> hits = layout.hits(point);
            if (hits.isEmpty()) {
                return;
            }
            // The one after the current selection, if that is under the mouse; else the topmost.
            int next = 0;
            if (document.selection.size() == 1) {
                Placed current = layout.find(document.selection.get(0));
                int index = hits.indexOf(current);
                if (index >= 0) {
                    next = (index + 1) % hits.size();
                }
            }
            select(layout, List.of(hits.get(next).selected()));
            return;
        }

        Placed hit = layout.pick(point);
        if (!add) {
            select(layout, (hit == null) ? List.of() : List.of(hit.selected()));
            return;
        }
        if (hit == null) {
            return;
        }
        Set<Selected> selection = new LinkedHashSet<>(document.selection);
        selection.removeIf(Selected::isWhole);
        if (!selection.remove(hit.selected())) {
            selection.add(hit.selected());
        }
        select(layout, new ArrayList<>(selection));
    }

    private void selectBox(Rectangle box, boolean add) {
        SceneLayout layout = layout();
        Set<Selected> selection = new LinkedHashSet<>();
        if (add) {
            selection.addAll(Editor.active().selection);
            selection.removeIf(Selected::isWhole);
        }
        for (Placed inside : layout.within(box)) {
            selection.add(inside.selected());
        }
        select(layout, new ArrayList<>(selection));
    }

    /**
     * Selects objects in the active interface, in drawing (tree) order, which the layer
     * operations rely on; none selects the interface itself.
     */
    private void select(SceneLayout layout, List<Selected> selection) {
        List<Selected> ordered = new ArrayList<>(selection);
        ordered.sort(Comparator.comparingInt(selected -> {
            Placed placed = layout.find(selected);
            return (placed == null) ? Integer.MAX_VALUE : placed.order();
        }));
        Editor.select(ordered);
        workspace.hierarchy.showSelection();
        workspace.selectionChanged();
    }

    /* Fitting */

    /** Double-click on a resize handle: sizes texts and images to their content (Edit > Set > Bounds()). */
    private void fitContent(List<Selected> selection) {
        List<Selected> targets = Gizmo.targets(selection);
        List<Integer> ids = targets.stream().map(selected -> selected.component().id).distinct().toList();
        History.record("Fit to content", ids, () -> {
            synchronized (Interfaces.LOCK) {
                for (Selected selected : targets) {
                    Interfaces.fitBounds(selected.component());
                }
            }
        });
        workspace.hierarchy.update();
        workspace.selectionChanged();
    }

    private static String signed(int value) {
        return (value > 0) ? "+" + value : Integer.toString(value);
    }

}
