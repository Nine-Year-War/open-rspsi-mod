package rspsi.gui;

import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.InputEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import javax.swing.SwingUtilities;

import rspsi.Document;
import rspsi.Editor;
import rspsi.SceneLayout;
import rspsi.SceneLayout.Placed;
import rspsi.Selected;

/**
 * Selecting in the Scene with the mouse (in Edit mode; in Preview mode the game has the mouse):
 * <ul>
 * <li>hovering outlines the component under the mouse;</li>
 * <li>a click selects the topmost component (not a container) under the mouse, or the
 * innermost container if there is only that; on empty space, the interface itself;</li>
 * <li>Shift- or Cmd/Ctrl-click adds or removes a component;</li>
 * <li>Alt-click cycles through everything under the mouse, topmost first;</li>
 * <li>dragging draws a selection box, selecting what is wholly inside it (Shift adds);</li>
 * <li>a click on another interface kept shown beside the active one switches to it.</li>
 * </ul>
 */
final class SceneMouse extends MouseAdapter {

    /** How far (game pixels) the mouse must move with the button down to start a selection box. */
    private static final int DRAG_THRESHOLD = 3;

    private final Workspace workspace;
    /** Where the button went down (game coordinates), or null. */
    private Point pressed;
    private boolean boxing;

    SceneMouse(Workspace workspace) {
        this.workspace = workspace;
    }

    private boolean editing() {
        return !workspace.isPreview() && (Editor.active() != null);
    }

    private Point gamePoint(MouseEvent event) {
        return workspace.toGamePoint(event.getX(), event.getY());
    }

    private SceneLayout layout() {
        return workspace.sceneLayout();
    }

    @Override
    public void mouseMoved(MouseEvent event) {
        if (!editing()) {
            workspace.setHovered(null);
            return;
        }
        Point point = gamePoint(event);
        workspace.setHovered((point == null) ? null : layout().pick(point));
    }

    @Override
    public void mouseExited(MouseEvent event) {
        workspace.setHovered(null);
    }

    @Override
    public void mousePressed(MouseEvent event) {
        workspace.requestFocusInWindow(); // so shortcuts and Escape reach the editor
        if (!editing() || !SwingUtilities.isLeftMouseButton(event)) {
            return;
        }
        pressed = gamePoint(event);
        boxing = false;
    }

    @Override
    public void mouseDragged(MouseEvent event) {
        if (!editing() || (pressed == null)) {
            return;
        }
        Point point = gamePoint(event);
        if (point == null) {
            return;
        }
        if (!boxing && (pressed.distance(point) >= DRAG_THRESHOLD)) {
            boxing = true;
        }
        if (boxing) {
            workspace.setSelectionBox(box(pressed, point));
        }
    }

    @Override
    public void mouseReleased(MouseEvent event) {
        if (!editing() || (pressed == null)) {
            return;
        }
        Point point = gamePoint(event);
        boolean add = (event.getModifiersEx() & (InputEvent.SHIFT_DOWN_MASK | EditorMenuBar.MENU_MASK)) != 0;
        if (boxing) {
            Rectangle box = (point == null) ? workspace.getSelectionBox() : box(pressed, point);
            workspace.setSelectionBox(null);
            selectBox(box, add);
        } else if (point != null) {
            click(point, add, (event.getModifiersEx() & InputEvent.ALT_DOWN_MASK) != 0);
        }
        pressed = null;
        boxing = false;
    }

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
        workspace.layerTree.showSelection();
        workspace.selectionChanged();
    }

}
