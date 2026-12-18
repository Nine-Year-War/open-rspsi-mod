package rspsi.project;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import client.IfType;
import rspsi.History;
import rspsi.InterfaceCodec;
import rspsi.Interfaces;

/**
 * The interfaces as they are in the cache, kept when the editor starts and after each Apply to
 * Cache: what a Project's interfaces are compared with (new, changed, deleted or unchanged), and
 * what "Revert to Cache" goes back to.
 */
public final class Baseline {

    /** How a top interface stands against the cache. */
    public enum State {
        UNCHANGED, CHANGED, NEW, DELETED
    }

    /** Copies of every interface as the cache has them, by ID. */
    private static IfType[] copies = new IfType[0];
    /** Each top interface's tree, encoded, by its ID. */
    private static Map<Integer, byte[]> trees = Map.of();
    /** Whether the cache's interfaces have been captured yet (they are once the game has loaded). */
    private static volatile boolean captured;

    private Baseline() {
    }

    /** Remembers the interfaces as they are now as the cache's. */
    public static void capture() {
        synchronized (Interfaces.LOCK) {
            IfType[] instances = IfType.instances;
            IfType[] copied = new IfType[instances.length];
            Map<Integer, byte[]> encoded = new HashMap<>();
            for (int id = 0; id < instances.length; id++) {
                if (instances[id] != null) {
                    copied[id] = Interfaces.copy(instances[id], id);
                    if (instances[id].parentID == id) {
                        encoded.put(id, InterfaceCodec.treeBytes(instances[id]));
                    }
                }
            }
            copies = copied;
            trees = encoded;
            captured = true;
        }
    }

    /** Whether the cache has a top interface. */
    public static boolean contains(int top) {
        return trees.containsKey(top);
    }

    /** How a top interface stands against the cache. */
    public static State state(int top) {
        if (!captured) {
            return State.UNCHANGED;
        }
        IfType now = Interfaces.get(top);
        byte[] cached = trees.get(top);
        if (now == null) {
            return (cached == null) ? State.UNCHANGED : State.DELETED;
        }
        if (cached == null) {
            return State.NEW;
        }
        return Arrays.equals(cached, InterfaceCodec.treeBytes(now)) ? State.UNCHANGED : State.CHANGED;
    }

    /** Every top interface that differs from the cache (new, changed or deleted), in ID order. */
    public static List<Integer> changed() {
        IfType[] instances = IfType.instances;
        if (!captured || (instances == null)) {
            return List.of(); // nothing to compare with yet
        }
        Set<Integer> tops = new TreeSet<>(trees.keySet());
        for (int id = 0; id < instances.length; id++) {
            if ((instances[id] != null) && (instances[id].parentID == id)) {
                tops.add(id);
            }
        }
        List<Integer> changed = new ArrayList<>();
        for (int top : tops) {
            if (state(top) != State.UNCHANGED) {
                changed.add(top);
            }
        }
        return changed;
    }

    /**
     * Puts a top interface back as the cache has it, as one undoable step: its components are
     * the cache's again, and ones the cache does not have are removed. (A new interface is
     * removed altogether.)
     */
    public static void revert(int top) {
        Set<Integer> ids = new LinkedHashSet<>();
        collect(Interfaces.get(top), IfType.instances, ids);
        collect((top < copies.length) ? copies[top] : null, copies, ids);
        ids.add(top);
        IfType[] base = copies;
        History.record("Revert " + top + " to the cache", ids, () -> {
            synchronized (Interfaces.LOCK) {
                for (int id : ids) {
                    IfType cached = (id < base.length) ? base[id] : null;
                    if (cached == null) {
                        IfType.instances[id] = null;
                    } else if (IfType.instances[id] != null) {
                        Interfaces.copyInto(IfType.instances[id], cached);
                    } else {
                        IfType.instances[id] = Interfaces.copy(cached, id);
                    }
                }
            }
        });
    }

    /** Puts every interface back as the cache has it (as when opening a project). Not undoable. */
    public static void restoreAll() {
        synchronized (Interfaces.LOCK) {
            IfType[] fresh = new IfType[Math.max(IfType.instances.length, copies.length)];
            for (int id = 0; id < copies.length; id++) {
                if (copies[id] != null) {
                    fresh[id] = Interfaces.copy(copies[id], id);
                }
            }
            IfType.instances = fresh;
        }
    }

    private static void collect(IfType iface, IfType[] table, Set<Integer> ids) {
        if ((iface == null) || !ids.add(iface.id)) {
            return;
        }
        if ((iface.type == IfType.TYPE_PARENT) && (iface.childID != null)) {
            for (int child : iface.childID) {
                if ((child >= 0) && (child < table.length)) {
                    collect(table[child], table, ids);
                }
            }
        }
    }

}
