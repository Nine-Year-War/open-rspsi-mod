package rspsi.gui;

import java.awt.Cursor;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

import client.Draw2D;
import client.IfType;
import rspsi.Layers;
import rspsi.scene.SceneLayout;
import rspsi.Selected;
import rspsi.scene.Tool;

/**
 * The handles a Scene tool shows on the selection, as in Unity: the Move tool's arrows (along x,
 * along y, and a square to move freely), the Resize tool's eight handles round the selection, and
 * the Rotate tool's ring round each selected model. Worked out in game screen coordinates, the
 * same for drawing them and for finding the one under the mouse.
 */
final class Gizmo {

    /** What a handle does. */
    enum Part {
        MOVE_X(Cursor.E_RESIZE_CURSOR), MOVE_Y(Cursor.S_RESIZE_CURSOR), MOVE_FREE(Cursor.MOVE_CURSOR),
        N(Cursor.N_RESIZE_CURSOR), S(Cursor.S_RESIZE_CURSOR), E(Cursor.E_RESIZE_CURSOR), W(Cursor.W_RESIZE_CURSOR),
        NE(Cursor.NE_RESIZE_CURSOR), NW(Cursor.NW_RESIZE_CURSOR), SE(Cursor.SE_RESIZE_CURSOR), SW(Cursor.SW_RESIZE_CURSOR),
        ROTATE(Cursor.CROSSHAIR_CURSOR);

        final int cursor;

        Part(int cursor) {
            this.cursor = cursor;
        }

        boolean resizes() {
            return ordinal() >= N.ordinal() && ordinal() <= SW.ordinal();
        }

        boolean left() {
            return (this == W) || (this == NW) || (this == SW);
        }

        boolean right() {
            return (this == E) || (this == NE) || (this == SE);
        }

        boolean top() {
            return (this == N) || (this == NE) || (this == NW);
        }

        boolean bottom() {
            return (this == S) || (this == SE) || (this == SW);
        }

        boolean corner() {
            return (this == NE) || (this == NW) || (this == SE) || (this == SW);
        }
    }

    /** A handle: what it does, and where it can be grabbed. */
    record Handle(Part part, Rectangle area) {
    }

    /** The Move tool's arrow length, and the size of handles, in game pixels. */
    private static final int ARROW = 26;
    private static final int HANDLE = 5;
    /** How far round a handle still grabs it. */
    private static final int GRAB = 2;

    private static final int X_COLOR = 0xe04848;
    private static final int Y_COLOR = 0x48c048;
    private static final int FREE_COLOR = 0xe8d040;
    private static final int RESIZE_COLOR = 0x3399ff;
    private static final int ROTATE_COLOR = 0xff9933;

    private Gizmo() {
    }

    /** Where the selection is drawn: the bounds of all of it, or null if none of it is drawn. */
    static Rectangle bounds(SceneLayout layout, List<Selected> selection) {
        Rectangle union = null;
        for (Selected selected : selection) {
            SceneLayout.Placed placed = layout.find(selected);
            if (placed != null) {
                if (union == null) {
                    union = new Rectangle(placed.bounds());
                } else {
                    union.add(placed.bounds());
                }
            }
        }
        return union;
    }

    /** The selection a tool works on: its layers, or the interface itself if that is all that is selected. */
    static List<Selected> targets(List<Selected> selection) {
        List<Selected> layers = Layers.movable(selection);
        if (!layers.isEmpty()) {
            return layers;
        }
        return selection.stream().filter(Selected::isWhole).toList();
    }

    /** The handles a tool shows for the selection, topmost first. */
    static List<Handle> handles(Tool tool, SceneLayout layout, List<Selected> selection) {
        List<Handle> handles = new ArrayList<>();
        if (layout == null) {
            return handles;
        }
        switch (tool) {
            case MOVE -> {
                Rectangle b = bounds(layout, Layers.movable(selection));
                if (b != null) {
                    int cx = b.x + (b.width / 2);
                    int cy = b.y + (b.height / 2);
                    handles.add(new Handle(Part.MOVE_FREE, new Rectangle(cx - 4, cy - 4, 9, 9)));
                    handles.add(new Handle(Part.MOVE_X, new Rectangle(cx + 5, cy - 3, ARROW, 7)));
                    handles.add(new Handle(Part.MOVE_Y, new Rectangle(cx - 3, cy + 5, 7, ARROW)));
                }
            }
            case RESIZE -> {
                List<Selected> targets = targets(selection);
                Rectangle b = bounds(layout, targets);
                if (b != null) {
                    boolean whole = targets.get(0).isWhole(); // the interface has no position: only its far edges move
                    for (Part part : Part.values()) {
                        if (part.resizes() && (!whole || !(part.left() || part.top()))) {
                            Point at = handlePoint(b, part);
                            int half = (HANDLE / 2) + GRAB;
                            handles.add(new Handle(part, new Rectangle(at.x - half, at.y - half, (half * 2) + 1, (half * 2) + 1)));
                        }
                    }
                }
            }
            case ROTATE -> {
                for (Selected selected : Layers.movable(selection)) {
                    SceneLayout.Placed placed = layout.find(selected);
                    if ((placed != null) && (selected.component().type == IfType.TYPE_MODEL)) {
                        handles.add(new Handle(Part.ROTATE, new Rectangle(placed.bounds())));
                    }
                }
            }
            case SELECT -> {
            }
        }
        return handles;
    }

    /** The handle under a point, or null. */
    static Handle at(List<Handle> handles, Point point) {
        for (Handle handle : handles) {
            if (handle.area().contains(point)) {
                return handle;
            }
        }
        return null;
    }

    /** Where a resize handle sits on a rectangle's edge or corner. */
    private static Point handlePoint(Rectangle b, Part part) {
        int x = part.left() ? b.x : (part.right() ? (b.x + b.width) : (b.x + (b.width / 2)));
        int y = part.top() ? b.y : (part.bottom() ? (b.y + b.height) : (b.y + (b.height / 2)));
        return new Point(x, y);
    }

    /**
     * Draws a tool's handles for the selection, offset by (dx, dy) from game screen coordinates to
     * the drawing area's. Called while the game draws a frame.
     */
    static void draw(Tool tool, SceneLayout layout, List<Selected> selection, int dx, int dy) {
        switch (tool) {
            case MOVE -> {
                Rectangle b = bounds(layout, Layers.movable(selection));
                if (b == null) {
                    return;
                }
                int cx = b.x + (b.width / 2) + dx;
                int cy = b.y + (b.height / 2) + dy;
                // x: right, with a head
                Draw2D.fillRect(cx + 4, cy - 1, ARROW - 4, 3, X_COLOR);
                for (int i = 0; i < 5; i++) {
                    Draw2D.drawLineY(cx + ARROW + i, cy - 4 + i, 9 - (i * 2), X_COLOR);
                }
                // y: down (the way y grows), with a head
                Draw2D.fillRect(cx - 1, cy + 4, 3, ARROW - 4, Y_COLOR);
                for (int i = 0; i < 5; i++) {
                    Draw2D.drawLineX(cx - 4 + i, cy + ARROW + i, 9 - (i * 2), Y_COLOR);
                }
                Draw2D.fillRect(cx - 3, cy - 3, 7, 7, FREE_COLOR, 200);
                Draw2D.drawRect(cx - 4, cy - 4, 9, 9, 0x202020);
            }
            case RESIZE -> {
                List<Selected> targets = targets(selection);
                Rectangle b = bounds(layout, targets);
                if (b == null) {
                    return;
                }
                Draw2D.drawRect(b.x + dx, b.y + dy, b.width + 1, b.height + 1, RESIZE_COLOR);
                for (Handle handle : handles(tool, layout, selection)) {
                    Point at = handlePoint(b, handle.part());
                    int half = HANDLE / 2;
                    Draw2D.fillRect((at.x - half) + dx, (at.y - half) + dy, HANDLE, HANDLE, 0xffffff);
                    Draw2D.drawRect((at.x - half - 1) + dx, (at.y - half - 1) + dy, HANDLE + 2, HANDLE + 2, 0x1a1a1a);
                }
            }
            case ROTATE -> {
                for (Handle handle : handles(tool, layout, selection)) {
                    Rectangle b = handle.area();
                    int cx = b.x + (b.width / 2) + dx;
                    int cy = b.y + (b.height / 2) + dy;
                    int radius = (Math.max(b.width, b.height) / 2) + 3;
                    ring(cx, cy, radius, ROTATE_COLOR);
                    Draw2D.drawLineX(cx - 4, cy, 9, ROTATE_COLOR);
                    Draw2D.drawLineY(cx, cy - 4, 9, ROTATE_COLOR);
                }
            }
            case SELECT -> {
            }
        }
    }

    /** A circle, as short lines. */
    private static void ring(int cx, int cy, int radius, int color) {
        int segments = 32;
        int px = cx + radius;
        int py = cy;
        for (int i = 1; i <= segments; i++) {
            double angle = (Math.PI * 2 * i) / segments;
            int x = cx + (int) Math.round(Math.cos(angle) * radius);
            int y = cy + (int) Math.round(Math.sin(angle) * radius);
            Draw2D.drawLine(px, py, x, y, color);
            px = x;
            py = y;
        }
    }

}
