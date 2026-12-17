package rspsi;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import client.IfType;

/**
 * Undo and redo for every change to interfaces (Edit > Undo, Edit > Redo).
 *
 * <p>An edit is recorded with the IDs of the interfaces it may change. Before and after it runs,
 * each of those interfaces is snapshotted: which object is in its slot of
 * {@link IfType#instances} (or none), and a copy of that object's fields. Undoing writes the
 * "before" copies back into the same objects and slots, so everything that refers to them (open
 * documents, the selection, the tree) stays valid. That also undoes creating an interface (the
 * slot was empty) or replacing one (as an import does).
 *
 * <p>If an edit throws, the interfaces are restored and the exception passed on, so a failed edit
 * changes nothing.
 */
public final class History {

    /** How many steps are kept. */
    private static final int LIMIT = 200;

    /** The interfaces an edit touched: per ID, the object in the slot (or null) and a copy of it. */
    private record Snapshot(Map<Integer, IfType> objects, Map<Integer, IfType> copies) {

        static Snapshot of(Collection<Integer> ids) {
            Map<Integer, IfType> objects = new LinkedHashMap<>();
            Map<Integer, IfType> copies = new LinkedHashMap<>();
            for (int id : ids) {
                IfType iface = Interfaces.get(id);
                objects.put(id, iface);
                if (iface != null) {
                    copies.put(id, Interfaces.copy(iface, iface.id));
                }
            }
            return new Snapshot(objects, copies);
        }

        void restore() {
            synchronized (Interfaces.LOCK) {
                objects.forEach((id, iface) -> {
                    if (Interfaces.isId(id)) {
                        IfType.instances[id] = iface;
                    }
                    if (iface != null) {
                        Interfaces.copyInto(iface, copies.get(id));
                    }
                });
            }
        }

    }

    private record Step(String name, Snapshot before, Snapshot after) {
    }

    private static final Deque<Step> undo = new ArrayDeque<>();
    private static final Deque<Step> redo = new ArrayDeque<>();
    private static final List<Consumer<Boolean>> listeners = new ArrayList<>();

    private History() {
    }

    /**
     * Runs an edit as one undoable step.
     *
     * @param name what the edit does, for the Undo menu ("Move", "Set width", ...).
     * @param ids the interfaces it may change or create; null for every interface (for edits whose
     *            reach is not known in advance, such as an import; slower).
     */
    public static void record(String name, Collection<Integer> ids, Runnable edit) {
        Collection<Integer> touched = (ids != null) ? ids : allIds();
        Snapshot before = Snapshot.of(touched);
        try {
            edit.run();
        } catch (RuntimeException | Error e) {
            before.restore();
            throw e;
        }
        if (ids == null) {
            touched = union(touched, allIds()); // the edit may have created interfaces
        }
        Snapshot after = Snapshot.of(touched);
        for (int id : touched) {
            before.objects().putIfAbsent(id, null); // created by the edit: empty before it
        }

        undo.push(new Step(name, before, after));
        while (undo.size() > LIMIT) {
            undo.removeLast();
        }
        redo.clear();
        Editor.markEdited(touched);
        changed(false);
    }

    /** Undoes the last edit. Returns false if there is none. */
    public static boolean undo() {
        if (undo.isEmpty()) {
            return false;
        }
        Step step = undo.pop();
        step.before().restore();
        redo.push(step);
        Editor.markEdited(step.before().objects().keySet());
        changed(true);
        return true;
    }

    /** Redoes the last undone edit. Returns false if there is none. */
    public static boolean redo() {
        if (redo.isEmpty()) {
            return false;
        }
        Step step = redo.pop();
        step.after().restore();
        undo.push(step);
        Editor.markEdited(step.after().objects().keySet());
        changed(true);
        return true;
    }

    /** The name of the edit Undo would undo, or null. */
    public static String undoName() {
        return undo.isEmpty() ? null : undo.peek().name();
    }

    /** The name of the edit Redo would redo, or null. */
    public static String redoName() {
        return redo.isEmpty() ? null : redo.peek().name();
    }

    /** Forgets every step, as when every interface is replaced. */
    public static void clear() {
        undo.clear();
        redo.clear();
        changed(true);
    }

    /**
     * Calls a listener after every recorded edit, undo, redo and clear, on the event dispatch
     * thread. It is told whether interfaces were restored (undo, redo), when everything showing
     * them must refresh; after a recorded edit, the code that made it has already done that.
     */
    public static void addListener(Consumer<Boolean> listener) {
        listeners.add(listener);
    }

    private static void changed(boolean restored) {
        for (Consumer<Boolean> listener : listeners) {
            listener.accept(restored);
        }
    }

    private static List<Integer> allIds() {
        List<Integer> ids = new ArrayList<>();
        for (int id = 0; id < IfType.instances.length; id++) {
            if (IfType.instances[id] != null) {
                ids.add(id);
            }
        }
        return ids;
    }

    private static Collection<Integer> union(Collection<Integer> a, Collection<Integer> b) {
        java.util.Set<Integer> union = new java.util.LinkedHashSet<>(a);
        union.addAll(b);
        return union;
    }

}
