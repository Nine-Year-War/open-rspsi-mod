package rspsi;

import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

import client.IfType;

/**
 * Where each component of an interface is drawn on the game screen, in drawing order, worked out
 * the way the client draws it: each layer at its position plus the component's draw offset,
 * containers scrolled by their scroll position, and everything clipped to its container and to
 * the region of the game screen.
 *
 * <p>Coordinates are the game screen's (765 x 503), so they match the mouse.
 */
public final class SceneLayout {

    /**
     * One drawn component.
     *
     * @param selected the component and where it sits (its container and layer)
     * @param bounds where it is drawn
     * @param visible the part of it that is not clipped away (empty if none)
     * @param order its place in drawing order: later ones are drawn over earlier ones
     */
    public record Placed(Selected selected, Rectangle bounds, Rectangle visible, int order) {

        public boolean isContainer() {
            return selected.component().type == IfType.TYPE_PARENT;
        }

    }

    /** The whole interface (its own bounds), as drawn. */
    private final Placed root;
    /** Every component inside it, in drawing order. */
    private final List<Placed> placed = new ArrayList<>();

    private SceneLayout(IfType topParent, Region region, Predicate<IfType> shown) {
        Rectangle area = area(region);
        int width = topParent.width;
        int height = topParent.height;
        if ((region == Region.FULLSCREEN) && (width == 512) && (height == 334)) {
            // Drawn stretched over the whole game screen (see Workspace.drawFullscreenInterface).
            width = 765;
            height = 503;
        }
        Rectangle rootBounds = new Rectangle(area.x, area.y, width, height);
        root = new Placed(Selected.whole(topParent), rootBounds, rootBounds.intersection(area), -1);
        place(topParent, area.x, area.y, 0, area, -1, shown);
    }

    /** Lays out a document's interface as it is now. */
    public static SceneLayout of(Document document, Predicate<IfType> shown) {
        return new SceneLayout(document.root, document.region, shown);
    }

    /**
     * The part of the game screen a region draws in. These are where the client draws its
     * viewport, sidebar and chat areas; Fullscreen is the editor's own.
     */
    public static Rectangle area(Region region) {
        return switch (region) {
            case VIEWPORT -> new Rectangle(4, 4, 512, 334);
            case SIDEBAR -> new Rectangle(553, 205, 190, 261);
            case CHAT -> new Rectangle(17, 357, 479, 96);
            case FULLSCREEN -> new Rectangle(0, 10, 765, 493);
        };
    }

    private void place(IfType parent, int px, int py, int scrollY, Rectangle clip, int parentLayer, Predicate<IfType> shown) {
        if ((parent.type != IfType.TYPE_PARENT) || (parent.childID == null)) {
            return;
        }
        Rectangle inside = clip.intersection(new Rectangle(px, py, parent.width, parent.height));

        for (int layer = 0; layer < parent.childID.length; layer++) {
            IfType child = Interfaces.get(parent.childID[layer]);
            if ((child == null) || !shown.test(child)) {
                continue;
            }
            int x = px + parent.childX[layer] + child.x;
            int y = (py + parent.childY[layer]) - scrollY + child.y;
            Rectangle bounds = new Rectangle(x, y, child.width, child.height);
            Rectangle visible = bounds.intersection(inside);
            placed.add(new Placed(new Selected(child, parent, layer, parentLayer), bounds,
                visible.isEmpty() ? new Rectangle() : visible, placed.size()));

            if ((child.type == IfType.TYPE_PARENT) && !child.hide) {
                int scroll = Math.max(0, Math.min(child.scrollPosition, child.scrollableHeight - child.height));
                place(child, x, y, scroll, inside, layer, shown);
            }
        }
    }

    /** The whole interface, as drawn. */
    public Placed root() {
        return root;
    }

    /** Every component, in drawing order. */
    public List<Placed> all() {
        return Collections.unmodifiableList(placed);
    }

    /** The components whose visible part contains a point, topmost (drawn last) first. */
    public List<Placed> hits(Point point) {
        List<Placed> hits = new ArrayList<>();
        for (int i = placed.size() - 1; i >= 0; i--) {
            Placed candidate = placed.get(i);
            if (candidate.visible().contains(point)) {
                hits.add(candidate);
            }
        }
        return hits;
    }

    /**
     * What a click picks: the topmost component under the point that is not a container, or if
     * there is none, the innermost container; null if the point is not on the interface.
     */
    public Placed pick(Point point) {
        List<Placed> hits = hits(point);
        for (Placed hit : hits) {
            if (!hit.isContainer()) {
                return hit;
            }
        }
        return hits.isEmpty() ? null : hits.get(0);
    }

    /** The components wholly inside a rectangle (only their visible parts count), in drawing order. */
    public List<Placed> within(Rectangle rectangle) {
        List<Placed> inside = new ArrayList<>();
        for (Placed candidate : placed) {
            if (!candidate.visible().isEmpty() && rectangle.contains(candidate.visible())) {
                inside.add(candidate);
            }
        }
        return inside;
    }

    /** Where a selected object is drawn, or null if it is not drawn (hidden, or no longer there). */
    public Placed find(Selected selected) {
        if (selected.isWhole()) {
            return (selected.component() == root.selected().component()) ? root : null;
        }
        for (Placed candidate : placed) {
            Selected other = candidate.selected();
            if ((other.parent() == selected.parent()) && (other.layer() == selected.layer())) {
                return candidate;
            }
        }
        return null;
    }

}
