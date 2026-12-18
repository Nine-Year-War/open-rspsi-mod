package rspsi.scene;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

/**
 * Snapping for the Scene tools, in game screen pixels. Edges and centres snap to the container's
 * edges and centre and to the neighbouring components' edges and centres when they come within
 * a few pixels; otherwise positions snap to the grid, counted from the container's corner (so a
 * snapped layer's x and y are multiples of it). Each snap to an object makes a guide line, drawn
 * while dragging.
 */
public final class Snap {

    /**
     * A guide line: vertical (at x = {@code position}, from y {@code from} to {@code to}) or
     * horizontal (at y = {@code position}).
     */
    public record Guide(boolean vertical, int position, int from, int to) {
    }

    /**
     * What snapping is to: the container (its bounds on the game screen), the other components in
     * it, the grid spacing (1 for none) and how near counts as near.
     */
    public record Targets(Rectangle container, List<Rectangle> others, int grid, int distance) {
    }

    /** A snapped move: the offsets to use, and the guides to draw. */
    public record Move(int dx, int dy, List<Guide> guides) {
    }

    private Snap() {
    }

    /** Snaps moving a rectangle (where it starts) by an offset. */
    public static Move move(Rectangle start, int dx, int dy, Targets targets) {
        List<Guide> guides = new ArrayList<>();
        Rectangle moved = new Rectangle(start.x + dx, start.y + dy, start.width, start.height);
        int snappedX = snapAxis(true, moved, new int[]{moved.x, centreX(moved), right(moved)}, targets, guides);
        int newDx = (snappedX != Integer.MIN_VALUE) ? dx + snappedX : dx + gridOffset(moved.x, targets.container().x, targets.grid());
        int snappedY = snapAxis(false, moved, new int[]{moved.y, centreY(moved), bottom(moved)}, targets, guides);
        int newDy = (snappedY != Integer.MIN_VALUE) ? dy + snappedY : dy + gridOffset(moved.y, targets.container().y, targets.grid());
        return new Move(newDx, newDy, guides);
    }

    /**
     * Snaps one edge being dragged (an x for a vertical edge, a y for a horizontal one), adding
     * its guide if it snapped to an object; returns where it goes.
     */
    public static int edge(boolean vertical, int value, Rectangle span, Targets targets, List<Guide> guides) {
        int offset = snapAxis(vertical, span, new int[]{value}, targets, guides);
        if (offset != Integer.MIN_VALUE) {
            return value + offset;
        }
        int origin = vertical ? targets.container().x : targets.container().y;
        return value + gridOffset(value, origin, targets.grid());
    }

    /**
     * The nearest snap for any of some candidate positions along one axis, as the offset to add,
     * or {@code Integer.MIN_VALUE} for none within reach. Adds the guide for it.
     */
    private static int snapAxis(boolean vertical, Rectangle moving, int[] candidates, Targets targets, List<Guide> guides) {
        int best = Integer.MIN_VALUE;
        int bestDistance = targets.distance() + 1;
        Rectangle bestTarget = null;
        List<Rectangle> all = new ArrayList<>(targets.others().size() + 1);
        all.add(targets.container());
        all.addAll(targets.others());
        for (Rectangle target : all) {
            int[] lines = vertical ? new int[]{target.x, centreX(target), right(target)}
                : new int[]{target.y, centreY(target), bottom(target)};
            for (int line : lines) {
                for (int candidate : candidates) {
                    int distance = Math.abs(line - candidate);
                    if (distance < bestDistance) {
                        bestDistance = distance;
                        best = line - candidate;
                        bestTarget = target;
                    }
                }
            }
        }
        if (bestTarget == null) {
            return Integer.MIN_VALUE;
        }
        // The guide runs along the snapped line, across both the moving rectangle and the target.
        int line = Integer.MIN_VALUE;
        for (int candidate : candidates) {
            int[] lines = vertical ? new int[]{bestTarget.x, centreX(bestTarget), right(bestTarget)}
                : new int[]{bestTarget.y, centreY(bestTarget), bottom(bestTarget)};
            for (int l : lines) {
                if ((l - candidate) == best) {
                    line = l;
                }
            }
        }
        if (vertical) {
            int from = Math.min(moving.y, bestTarget.y);
            int to = Math.max(bottom(moving), bottom(bestTarget));
            guides.add(new Guide(true, line, from, to));
        } else {
            int from = Math.min(moving.x, bestTarget.x);
            int to = Math.max(right(moving), right(bestTarget));
            guides.add(new Guide(false, line, from, to));
        }
        return best;
    }

    /** The offset that puts a position on the grid (counted from {@code origin}). */
    private static int gridOffset(int position, int origin, int grid) {
        if (grid <= 1) {
            return 0;
        }
        int relative = position - origin;
        return (Math.round(relative / (float) grid) * grid) - relative;
    }

    private static int centreX(Rectangle r) {
        return r.x + (r.width / 2);
    }

    private static int centreY(Rectangle r) {
        return r.y + (r.height / 2);
    }

    private static int right(Rectangle r) {
        return r.x + r.width;
    }

    private static int bottom(Rectangle r) {
        return r.y + r.height;
    }

}
