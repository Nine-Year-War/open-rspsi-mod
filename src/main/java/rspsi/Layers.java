package rspsi;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import client.IfType;
import rspsi.scene.SceneLayout;

/**
 * Edits to the selected layers that the Scene tools, the toolbar and the Edit menu share:
 * nudging, deleting (layers, or components with their IDs put back in order), the clipboard (cut,
 * copy, paste, duplicate), inserting, aligning and distributing.
 * Each is one undoable step, and those that change what exists return the new selection.
 */
public final class Layers {

    /** How a selection is aligned: to its left edges, centres, and so on. */
    public enum Align {
        LEFT("Align Left"), CENTRE("Align Centre"), RIGHT("Align Right"),
        TOP("Align Top"), MIDDLE("Align Middle"), BOTTOM("Align Bottom");

        public final String label;

        Align(String label) {
            this.label = label;
        }

        boolean horizontal() {
            return (this == LEFT) || (this == CENTRE) || (this == RIGHT);
        }
    }

    /**
     * A copied layer: the interface and everything inside it, as they were when copied, by their
     * IDs then, and where it sat in its container.
     */
    private record Clip(int rootId, Map<Integer, IfType> tree, int x, int y) {
    }

    private static List<Clip> clipboard = List.of();

    private Layers() {
    }

    /**
     * The selected layers that can be moved or copied as themselves: not the open interface, and
     * not a layer inside another selected container (which moves or copies with it).
     */
    public static List<Selected> movable(List<Selected> selection) {
        List<Selected> movable = new ArrayList<>();
        for (Selected selected : selection) {
            if (selected.isWhole() || (selected.component() == null)) {
                continue;
            }
            boolean inside = false;
            for (Selected other : selection) {
                if ((other != selected) && !other.isWhole() && (other.component() != selected.component())
                    && (other.component().type == IfType.TYPE_PARENT)
                    && Interfaces.contains(other.component(), selected.component().id)) {
                    inside = true;
                    break;
                }
            }
            if (!inside) {
                movable.add(selected);
            }
        }
        return movable;
    }

    /** The IDs of the layers' containers (what moving them changes). */
    public static List<Integer> parentIds(List<Selected> layers) {
        return layers.stream().map(selected -> selected.parent().id).distinct().toList();
    }

    /* Nudging */

    /** Moves the selected layers by a few pixels (the arrow keys); a burst of nudges is one step. */
    public static void nudge(List<Selected> selection, int dx, int dy) {
        List<Selected> layers = movable(selection);
        if (layers.isEmpty()) {
            return;
        }
        History.recordMerging("Nudge", parentIds(layers), () -> {
            synchronized (Interfaces.LOCK) {
                for (Selected selected : layers) {
                    selected.parent().childX[selected.layer()] = Interfaces.position(selected.parent().childX[selected.layer()] + dx);
                    selected.parent().childY[selected.layer()] = Interfaces.position(selected.parent().childY[selected.layer()] + dy);
                }
            }
        });
    }

    /* Deleting */

    /** Takes the selected layers out of their containers (Delete). Returns whether any were. */
    public static boolean delete(List<Selected> selection) {
        List<Selected> layers = movable(selection);
        if (layers.isEmpty()) {
            return false;
        }
        History.record(layers.size() == 1 ? "Delete" : "Delete " + layers.size() + " layers", parentIds(layers),
            () -> removeAll(layers));
        return true;
    }

    /** Removes layers from their containers, from the last layer of each down, so the indices hold. */
    private static void removeAll(List<Selected> layers) {
        List<Selected> order = new ArrayList<>(layers);
        order.sort(Comparator.comparingInt(Selected::layer).reversed());
        synchronized (Interfaces.LOCK) {
            for (Selected selected : order) {
                Interfaces.removeChild(selected.parent(), selected.layer());
            }
        }
    }

    /* Deleting components */

    /**
     * What deleting the selected layers' components would do: the components removed (each layer
     * and everything inside it, except what other layers still use), and, if the interface's IDs
     * are put back in order, each remaining component's ID to its new one.
     */
    public record Deletion(IfType top, List<Selected> layers, List<Integer> removed, Map<Integer, Integer> moved) {

        public boolean isEmpty() {
            return layers.isEmpty();
        }
    }

    /** The top interface a document's components belong to (the document's own if it is one). */
    public static IfType topOf(Document document) {
        IfType top = Interfaces.get(document.root.parentID);
        return ((top != null) && (top.type == IfType.TYPE_PARENT)) ? top : document.root;
    }

    /**
     * Works out a deletion of the selected layers' components (see {@link Deletion}), changing
     * nothing. With {@code renumber}, the interface's remaining components move down into the
     * lowest of its IDs, in order, as if the deleted ones had never been there; the interface's own
     * ID never changes, and no component takes an ID outside the interface's.
     */
    public static Deletion planDelete(Document document, List<Selected> selection, boolean renumber) {
        List<Selected> layers = movable(selection);
        IfType top = topOf(document);
        if (layers.isEmpty()) {
            return new Deletion(top, layers, List.of(), Map.of());
        }
        synchronized (Interfaces.LOCK) {
            // The components inside the deleted layers that belong to this interface.
            Set<Integer> removed = new LinkedHashSet<>();
            for (Selected selected : layers) {
                for (int id : Interfaces.tree(selected.component())) {
                    IfType iface = Interfaces.get(id);
                    if ((iface != null) && (id != top.id) && (iface.parentID == top.id)) {
                        removed.add(id);
                    }
                }
            }
            // Keep those another layer still uses (and what is inside them), until nothing changes.
            boolean changed = true;
            while (changed) {
                changed = false;
                for (IfType other : IfType.instances) {
                    if ((other == null) || removed.contains(other.id) || (other.type != IfType.TYPE_PARENT) || (other.childID == null)) {
                        continue;
                    }
                    for (int layer = 0; layer < other.childID.length; layer++) {
                        int child = other.childID[layer];
                        if (removed.contains(child) && !isDeletedLayer(layers, other, layer)) {
                            removed.removeAll(Interfaces.tree(Interfaces.get(child)));
                            changed = true;
                        }
                    }
                }
            }

            Map<Integer, Integer> moved = new LinkedHashMap<>();
            if (renumber && !removed.isEmpty()) {
                List<Integer> slots = new ArrayList<>();
                for (int id : Interfaces.tree(top)) {
                    IfType iface = Interfaces.get(id);
                    if ((iface != null) && (id != top.id) && (iface.parentID == top.id)) {
                        slots.add(id);
                    }
                }
                slots.sort(null);
                List<Integer> remaining = new ArrayList<>(slots);
                remaining.removeAll(removed);
                for (int i = 0; i < remaining.size(); i++) {
                    if (!remaining.get(i).equals(slots.get(i))) {
                        moved.put(remaining.get(i), slots.get(i));
                    }
                }
            }
            return new Deletion(top, layers, List.copyOf(removed), moved);
        }
    }

    private static boolean isDeletedLayer(List<Selected> layers, IfType container, int layer) {
        for (Selected selected : layers) {
            if ((selected.parent() == container) && (selected.layer() == layer)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Deletes components as planned by {@link #planDelete}: takes the layers out of their
     * containers, removes the components, and renumbers the rest, pointing everything that refers
     * to them (in any interface) at their new IDs. One undoable step.
     */
    public static void deleteComponents(Document document, Deletion deletion) {
        if (deletion.isEmpty()) {
            return;
        }
        Set<Integer> changing = new LinkedHashSet<>(deletion.removed());
        changing.addAll(deletion.moved().keySet());
        changing.addAll(deletion.moved().values());
        Set<Integer> ids = new LinkedHashSet<>(changing);
        ids.addAll(parentIds(deletion.layers()));
        synchronized (Interfaces.LOCK) {
            for (IfType iface : IfType.instances) {
                if ((iface != null) && Interfaces.refersTo(iface, changing)) {
                    ids.add(iface.id);
                }
            }
        }
        // Documents are re-pointed by ID after an edit (see Editor#resync), and a deleted
        // component's ID may now be another's: close the tabs of deleted components, and let go of
        // selections that hold one.
        Set<IfType> gone = new java.util.HashSet<>();
        for (int id : deletion.removed()) {
            gone.add(Interfaces.get(id));
        }
        for (Document open : List.copyOf(Editor.documents())) {
            if (gone.contains(open.root)) {
                Editor.close(open);
            } else if (open.selection.stream().anyMatch(selected -> gone.contains(selected.component()))) {
                open.selection = List.of(Selected.whole(open.root));
            }
        }
        int count = deletion.removed().size();
        String name = (count == 1) ? "Delete component " + deletion.removed().get(0) : "Delete " + count + " components";
        History.record(name, ids, () -> {
            removeAll(deletion.layers());
            synchronized (Interfaces.LOCK) {
                for (int id : deletion.removed()) {
                    IfType.instances[id] = null;
                }
                Map<Integer, IfType> moving = new LinkedHashMap<>();
                for (int from : deletion.moved().keySet()) {
                    moving.put(from, IfType.instances[from]);
                    IfType.instances[from] = null;
                }
                moving.forEach((from, iface) -> {
                    int to = deletion.moved().get(from);
                    iface.id = to;
                    IfType.instances[to] = iface;
                });
                Interfaces.renumberReferences(deletion.moved());
            }
        });
        for (Document open : Editor.documents()) {
            Set<Integer> hidden = new LinkedHashSet<>();
            for (int id : open.hidden) {
                if (!deletion.removed().contains(id)) {
                    hidden.add(deletion.moved().getOrDefault(id, id));
                }
            }
            open.hidden = Set.copyOf(hidden);
        }
    }

    /* The clipboard */

    /** Whether there is anything to paste. */
    public static boolean canPaste() {
        return !clipboard.isEmpty();
    }

    /** Copies the selected layers, and everything inside them, as they are now. Returns how many. */
    public static int copy(List<Selected> selection) {
        List<Clip> clips = new ArrayList<>();
        for (Selected selected : movable(selection)) {
            clips.add(clip(selected.component(), selected.parent().childX[selected.layer()],
                selected.parent().childY[selected.layer()]));
        }
        if (!clips.isEmpty()) {
            clipboard = List.copyOf(clips);
        }
        return clips.size();
    }

    /** Copies, then deletes, the selected layers, as one step. Returns how many. */
    public static int cut(List<Selected> selection) {
        List<Selected> layers = movable(selection);
        if (copy(layers) == 0) {
            return 0;
        }
        History.record(layers.size() == 1 ? "Cut" : "Cut " + layers.size() + " layers", parentIds(layers),
            () -> removeAll(layers));
        return layers.size();
    }

    private static Clip clip(IfType component, int x, int y) {
        Map<Integer, IfType> tree = new LinkedHashMap<>();
        collect(component, tree);
        return new Clip(component.id, tree, x, y);
    }

    private static void collect(IfType iface, Map<Integer, IfType> tree) {
        if ((iface == null) || tree.containsKey(iface.id)) {
            return;
        }
        tree.put(iface.id, Interfaces.copy(iface, iface.id));
        if ((iface.type == IfType.TYPE_PARENT) && (iface.childID != null)) {
            for (int childID : iface.childID) {
                collect(Interfaces.get(childID), tree);
            }
        }
    }

    /**
     * Pastes the clipboard into a document: after the last selected layer, in its container, or
     * on top of the interface if no layer is selected. Every pasted interface gets a new ID.
     *
     * @return the pasted layers, or null if there are not enough free IDs
     */
    public static List<Selected> paste(Document document, List<Selected> selection) {
        List<Clip> clips = clipboard;
        if (clips.isEmpty()) {
            return List.of();
        }
        List<Selected> layers = movable(selection);
        Selected last = layers.isEmpty() ? null : layers.get(layers.size() - 1);
        IfType container = (last == null) ? document.root : last.parent();
        int index = (last == null) ? container.childID.length : last.layer() + 1;
        int parentLayer = (last == null) ? -1 : last.parentLayer();
        if ((container.type != IfType.TYPE_PARENT) || (container.childID == null)) {
            return List.of();
        }

        List<Map<Integer, Integer>> renumbering = renumber(clips, topOf(document));
        if (renumbering == null) {
            return null;
        }
        Set<Integer> ids = new LinkedHashSet<>();
        renumbering.forEach(map -> ids.addAll(map.values()));
        ids.add(container.id);

        int topParentId = document.root.parentID;
        History.record(clips.size() == 1 ? "Paste" : "Paste " + clips.size() + " layers", ids, () -> {
            synchronized (Interfaces.LOCK) {
                for (int i = 0; i < clips.size(); i++) {
                    Clip clip = clips.get(i);
                    Map<Integer, Integer> map = renumbering.get(i);
                    place(clip, map, topParentId);
                    Interfaces.insertChild(container, index + i, map.get(clip.rootId()), clip.x(), clip.y());
                }
            }
        });

        List<Selected> pasted = new ArrayList<>();
        for (int i = 0; i < clips.size(); i++) {
            pasted.add(new Selected(Interfaces.get(container.childID[index + i]), container, index + i, parentLayer));
        }
        return pasted;
    }

    /**
     * Duplicates the selected layers, and everything inside them, each as the layer after its
     * original with new IDs.
     *
     * @return the duplicates, or null if there are not enough free IDs
     */
    public static List<Selected> duplicate(Document document, List<Selected> selection) {
        List<Selected> layers = movable(selection);
        if (layers.isEmpty()) {
            return List.of();
        }
        List<Clip> clips = new ArrayList<>();
        for (Selected selected : layers) {
            clips.add(clip(selected.component(), selected.parent().childX[selected.layer()],
                selected.parent().childY[selected.layer()]));
        }
        List<Map<Integer, Integer>> renumbering = renumber(clips, topOf(document));
        if (renumbering == null) {
            return null;
        }
        Set<Integer> ids = new LinkedHashSet<>();
        renumbering.forEach(map -> ids.addAll(map.values()));
        ids.addAll(parentIds(layers));

        // Insert from the last layer of each container down, so the indices still hold.
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < layers.size(); i++) {
            order.add(i);
        }
        order.sort(Comparator.comparingInt((Integer i) -> layers.get(i).layer()).reversed());
        int topParentId = document.root.parentID;
        History.record(layers.size() == 1 ? "Duplicate" : "Duplicate " + layers.size() + " layers", ids, () -> {
            synchronized (Interfaces.LOCK) {
                for (int i : order) {
                    Selected original = layers.get(i);
                    Clip clip = clips.get(i);
                    Map<Integer, Integer> map = renumbering.get(i);
                    place(clip, map, topParentId);
                    Interfaces.insertChild(original.parent(), original.layer() + 1, map.get(clip.rootId()), clip.x(), clip.y());
                }
            }
        });

        // Where each duplicate ended up: after its original, shifted by the duplicates before it.
        List<Selected> duplicates = new ArrayList<>();
        for (Selected original : layers) {
            int before = 0;
            for (Selected other : layers) {
                if ((other.parent() == original.parent()) && (other.layer() < original.layer())) {
                    before++;
                }
            }
            int layer = original.layer() + 1 + before;
            duplicates.add(new Selected(Interfaces.get(original.parent().childID[layer]), original.parent(), layer,
                original.parentLayer()));
        }
        return duplicates;
    }

    /**
     * New IDs for every interface in the clips (old ID to new, per clip), after the interface's
     * highest where they are free, or null if too few are free.
     */
    private static List<Map<Integer, Integer>> renumber(List<Clip> clips, IfType top) {
        int needed = clips.stream().mapToInt(clip -> clip.tree().size()).sum();
        List<Integer> free = Interfaces.nextIdsFor(top, needed);
        if (free.size() < needed) {
            return null;
        }
        List<Map<Integer, Integer>> renumbering = new ArrayList<>();
        int next = 0;
        for (Clip clip : clips) {
            Map<Integer, Integer> map = new LinkedHashMap<>();
            for (int oldId : clip.tree().keySet()) {
                map.put(oldId, free.get(next++));
            }
            renumbering.add(map);
        }
        return renumbering;
    }

    /**
     * Makes new interfaces from a clip, with their new IDs: containers list their children's new
     * IDs, and hover delegates inside the clip point at the new ones.
     */
    private static void place(Clip clip, Map<Integer, Integer> map, int topParentId) {
        for (Map.Entry<Integer, IfType> entry : clip.tree().entrySet()) {
            int id = map.get(entry.getKey());
            IfType copy = Interfaces.copy(entry.getValue(), id);
            copy.parentID = topParentId;
            if ((copy.type == IfType.TYPE_PARENT) && (copy.childID != null)) {
                for (int i = 0; i < copy.childID.length; i++) {
                    copy.childID[i] = map.getOrDefault(copy.childID[i], copy.childID[i]);
                }
            }
            copy.delegateHover = map.getOrDefault(copy.delegateHover, copy.delegateHover);
            IfType.instances[id] = copy;
        }
    }

    /* Selecting */

    /**
     * Every layer of the container the selection is in (the first selected layer's), or of the
     * interface if none is selected (Select All).
     */
    public static List<Selected> all(Document document, List<Selected> selection) {
        List<Selected> layers = movable(selection);
        IfType container = layers.isEmpty() ? document.root : layers.get(0).parent();
        int parentLayer = layers.isEmpty() ? -1 : layers.get(0).parentLayer();
        List<Selected> all = new ArrayList<>();
        if (container.childID != null) {
            for (int layer = 0; layer < container.childID.length; layer++) {
                IfType child = Interfaces.get(container.childID[layer]);
                if (child != null) {
                    all.add(new Selected(child, container, layer, parentLayer));
                }
            }
        }
        return all;
    }

    /* Aligning and distributing */

    /**
     * Lines the selected layers up: to each other's bounds, or a single layer to its container.
     * Returns false (changing nothing) if no selected layer is drawn.
     */
    public static boolean align(SceneLayout layout, List<Selected> selection, Align align) {
        List<SceneLayout.Placed> placed = placed(layout, selection);
        if (placed.isEmpty()) {
            return false;
        }
        Rectangle reference;
        if (placed.size() == 1) {
            reference = containerBounds(layout, placed.get(0).selected().parent());
        } else {
            reference = new Rectangle(placed.get(0).bounds());
            for (SceneLayout.Placed item : placed) {
                reference.add(item.bounds());
            }
        }
        Rectangle to = reference;
        List<Selected> layers = placed.stream().map(SceneLayout.Placed::selected).toList();
        History.record(align.label, parentIds(layers), () -> {
            synchronized (Interfaces.LOCK) {
                for (SceneLayout.Placed item : placed) {
                    Rectangle b = item.bounds();
                    int delta = switch (align) {
                        case LEFT -> to.x - b.x;
                        case CENTRE -> (to.x + (to.width / 2)) - (b.x + (b.width / 2));
                        case RIGHT -> (to.x + to.width) - (b.x + b.width);
                        case TOP -> to.y - b.y;
                        case MIDDLE -> (to.y + (to.height / 2)) - (b.y + (b.height / 2));
                        case BOTTOM -> (to.y + to.height) - (b.y + b.height);
                    };
                    Selected selected = item.selected();
                    if (align.horizontal()) {
                        selected.parent().childX[selected.layer()] = Interfaces.position(selected.parent().childX[selected.layer()] + delta);
                    } else {
                        selected.parent().childY[selected.layer()] = Interfaces.position(selected.parent().childY[selected.layer()] + delta);
                    }
                }
            }
        });
        return true;
    }

    /**
     * Spaces three or more selected layers evenly, across (horizontal) or down: the first and last
     * stay, and the gaps between them become equal. Returns false if fewer than three are drawn.
     */
    public static boolean distribute(SceneLayout layout, List<Selected> selection, boolean horizontal) {
        List<SceneLayout.Placed> placed = new ArrayList<>(placed(layout, selection));
        if (placed.size() < 3) {
            return false;
        }
        placed.sort(Comparator.comparingInt(item -> horizontal ? item.bounds().x : item.bounds().y));
        SceneLayout.Placed first = placed.get(0);
        SceneLayout.Placed last = placed.get(placed.size() - 1);
        int start = horizontal ? first.bounds().x : first.bounds().y;
        int end = horizontal ? (last.bounds().x + last.bounds().width) : (last.bounds().y + last.bounds().height);
        int total = 0;
        for (SceneLayout.Placed item : placed) {
            total += horizontal ? item.bounds().width : item.bounds().height;
        }
        double gap = (end - start - total) / (double) (placed.size() - 1);
        List<Selected> layers = placed.stream().map(SceneLayout.Placed::selected).toList();
        History.record(horizontal ? "Distribute Horizontally" : "Distribute Vertically", parentIds(layers), () -> {
            synchronized (Interfaces.LOCK) {
                double position = start;
                for (int i = 0; i < placed.size(); i++) {
                    SceneLayout.Placed item = placed.get(i);
                    Rectangle b = item.bounds();
                    int size = horizontal ? b.width : b.height;
                    if ((i > 0) && (i < (placed.size() - 1))) {
                        int delta = (int) Math.round(position) - (horizontal ? b.x : b.y);
                        Selected selected = item.selected();
                        if (horizontal) {
                            selected.parent().childX[selected.layer()] = Interfaces.position(selected.parent().childX[selected.layer()] + delta);
                        } else {
                            selected.parent().childY[selected.layer()] = Interfaces.position(selected.parent().childY[selected.layer()] + delta);
                        }
                    }
                    position += size + gap;
                }
            }
        });
        return true;
    }

    /** The selected layers that are drawn, with where they are drawn. */
    private static List<SceneLayout.Placed> placed(SceneLayout layout, List<Selected> selection) {
        List<SceneLayout.Placed> placed = new ArrayList<>();
        for (Selected selected : movable(selection)) {
            SceneLayout.Placed item = layout.find(selected);
            if (item != null) {
                placed.add(item);
            }
        }
        return placed;
    }

    /** Where a container is drawn (the interface's own bounds for the interface itself). */
    public static Rectangle containerBounds(SceneLayout layout, IfType container) {
        if (layout.root().selected().component() == container) {
            return layout.root().bounds();
        }
        for (SceneLayout.Placed item : layout.all()) {
            if (item.selected().component() == container) {
                return item.bounds();
            }
        }
        return layout.root().bounds();
    }

    /* Inserting from the Library */

    /**
     * Inserts a new component, made by {@code setup} from an interface of the given type (with the
     * editor's defaults), into a container at a layer and position, with a new ID: the one after
     * the interface's highest if that is free, so its IDs stay in order.
     *
     * @return where it is, or null if there is no free ID
     */
    public static Selected insertNew(Document document, IfType container, int containerLayer, int index, int type,
                                     int x, int y, String name, java.util.function.Consumer<IfType> setup) {
        int id = Interfaces.nextIdFor(topOf(document));
        if (id < 0) {
            return null;
        }
        int at = Math.clamp(index, 0, container.childID.length);
        History.record(name, List.of(id, container.id), () -> {
            synchronized (Interfaces.LOCK) {
                Interfaces.createDefault(id, type);
                IfType made = IfType.instances[id];
                made.parentID = document.root.parentID;
                setup.accept(made);
                Interfaces.insertChild(container, at, id, Interfaces.position(x), Interfaces.position(y));
            }
        });
        return new Selected(IfType.instances[id], container, at, containerLayer);
    }

    /**
     * Adds an interface that exists as a layer of a container (as Insert > Existing Object does).
     *
     * @return where it is, or null if it would contain its own container
     */
    public static Selected insertExisting(IfType container, int containerLayer, int index, int id, int x, int y) {
        IfType child = Interfaces.get(id);
        if ((child == null) || Interfaces.contains(child, container.id)) {
            return null;
        }
        int at = Math.clamp(index, 0, container.childID.length);
        History.record("Insert interface " + id, List.of(container.id), () ->
            Interfaces.insertChild(container, at, id, Interfaces.position(x), Interfaces.position(y)));
        return new Selected(child, container, at, containerLayer);
    }

}
