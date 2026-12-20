package rspsi;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import client.IfType;
import client.Image24;

/**
 * Finding, creating and restructuring interfaces ({@link IfType#instances}).
 *
 * <p>A parent's children are three parallel arrays: {@link IfType#childID}, {@link IfType#childX}
 * and {@link IfType#childY}. The editor calls an index into them a <i>layer</i>: later layers are
 * drawn over earlier ones.
 */
public final class Interfaces {

    /**
     * Held while interfaces are drawn (by the game loop) and while their structure is changed
     * (by the editor), so a frame never sees a parent whose child arrays are half replaced.
     */
    public static final Object LOCK = new Object();

    /** Free interface IDs kept after the cache's own, for new interfaces. */
    public static final int EXTRA_IDS = 22000;

    private Interfaces() {
    }

    /** The interface with this ID, or null if there is none (or the ID is out of range). */
    public static IfType get(int id) {
        return isId(id) ? IfType.instances[id] : null;
    }

    /** Whether an interface may have this ID: 0 up to the last free ID. */
    public static boolean isId(int id) {
        return (IfType.instances != null) && (id >= 0) && (id < IfType.instances.length);
    }

    /** The highest ID an interface may have. */
    public static int maxId() {
        return IfType.instances.length - 1;
    }

    /** The first unused ID after the cache's own interfaces, or -1 if every ID is in use. */
    public static int nextFreeId() {
        for (int id = Math.max(0, IfType.instances.length - EXTRA_IDS); id < IfType.instances.length; id++) {
            if (IfType.instances[id] == null) {
                return id;
            }
        }
        return -1;
    }

    /*
     * The interface format's ranges. A layer's position is stored as a signed 16-bit number, and
     * sizes (and the content type and model zoom) as unsigned 16-bit ones: anything outside would
     * be saved wrapped round (an x of 40000 would load as -25536), so edits are kept inside.
     */

    /** The lowest and highest layer position (x or y) the format can store. */
    public static final int MIN_POSITION = -32768;
    public static final int MAX_POSITION = 32767;
    /** The largest size (width, height, scroll height) the format can store. */
    public static final int MAX_SIZE = 65535;

    /** A layer position kept within what can be saved. */
    public static int position(int value) {
        return Math.clamp(value, MIN_POSITION, MAX_POSITION);
    }

    /** A size kept within what can be saved. */
    public static int size(int value) {
        return Math.clamp(value, 0, MAX_SIZE);
    }

    /**
     * The components a top interface's deletion would remove: it and everything inside it, but
     * not components other interfaces also use.
     */
    public static List<Integer> deletable(int top) {
        Set<Integer> tree = new java.util.LinkedHashSet<>();
        collectTree(get(top), tree);
        List<Integer> ids = new ArrayList<>();
        for (int id : tree) {
            boolean usedElsewhere = false;
            for (IfType other : IfType.instances) {
                if ((other != null) && !tree.contains(other.id) && (other.type == IfType.TYPE_PARENT) && (other.childID != null)) {
                    for (int child : other.childID) {
                        if (child == id) {
                            usedElsewhere = true;
                            break;
                        }
                    }
                }
                if (usedElsewhere) {
                    break;
                }
            }
            if (!usedElsewhere || (id == top)) {
                ids.add(id);
            }
        }
        return ids;
    }

    private static void collectTree(IfType iface, Set<Integer> tree) {
        if ((iface == null) || !tree.add(iface.id)) {
            return;
        }
        if ((iface.type == IfType.TYPE_PARENT) && (iface.childID != null)) {
            for (int child : iface.childID) {
                collectTree(get(child), tree);
            }
        }
    }

    /* An interface's IDs */

    /** A top interface and every component inside it (each once), in the order they are reached. */
    public static Set<Integer> tree(IfType root) {
        Set<Integer> tree = new java.util.LinkedHashSet<>();
        collectTree(root, tree);
        return tree;
    }

    /**
     * The ID a new component of an interface should have: the one after the interface's highest,
     * so its IDs stay in order, if that is free; otherwise the first free one after the cache's
     * own. -1 if none is free.
     */
    public static int nextIdFor(IfType top) {
        List<Integer> ids = nextIdsFor(top, 1);
        return ids.isEmpty() ? -1 : ids.get(0);
    }

    /**
     * IDs for {@code count} new components of an interface: those after its highest, if they are
     * all free, so its IDs stay in order; otherwise the first free ones after the cache's own
     * (fewer if not enough are free).
     */
    public static List<Integer> nextIdsFor(IfType top, int count) {
        int highest = -1;
        if (top != null) {
            for (int id : tree(top)) {
                IfType iface = get(id);
                if ((iface != null) && ((iface.parentID == top.id) || (id == top.id))) {
                    highest = Math.max(highest, id);
                }
            }
        }
        if (highest >= 0) {
            List<Integer> after = new ArrayList<>();
            for (int id = highest + 1; (after.size() < count) && isId(id) && (IfType.instances[id] == null); id++) {
                after.add(id);
            }
            if (after.size() == count) {
                return after;
            }
        }
        return freeIds(count);
    }

    /**
     * Points every reference to an interface at its new ID, in every interface: containers' layers,
     * hover delegates, and scripts that name an interface (counting the items in an inventory).
     */
    public static void renumberReferences(java.util.Map<Integer, Integer> moved) {
        for (IfType iface : IfType.instances) {
            if (iface == null) {
                continue;
            }
            if (iface.childID != null) {
                for (int i = 0; i < iface.childID.length; i++) {
                    iface.childID[i] = moved.getOrDefault(iface.childID[i], iface.childID[i]);
                }
            }
            iface.delegateHover = moved.getOrDefault(iface.delegateHover, iface.delegateHover);
            if (iface.scripts != null) {
                for (int[] script : iface.scripts) {
                    renumberScript(script, moved);
                }
            }
        }
    }

    /** Whether an interface refers to any of these IDs (as a layer, a hover delegate, or in a script). */
    public static boolean refersTo(IfType iface, Set<Integer> ids) {
        if (iface.childID != null) {
            for (int child : iface.childID) {
                if (ids.contains(child)) {
                    return true;
                }
            }
        }
        if (ids.contains(iface.delegateHover)) {
            return true;
        }
        if (iface.scripts != null) {
            for (int[] script : iface.scripts) {
                boolean[] found = {false};
                forEachScriptInterface(script, (pc, id) -> found[0] |= ids.contains(id));
                if (found[0]) {
                    return true;
                }
            }
        }
        return false;
    }

    /** How many operands each client script opcode takes (see the client's script interpreter). */
    private static final int[] SCRIPT_OPERANDS = {0, 1, 1, 1, 2, 1, 1, 1, 0, 0, 2, 0, 0, 2, 1, 0, 0, 0, 0, 0, 1};

    /** Calls back for each interface ID a script names: the inventory of opcodes 4 and 10. */
    private static void forEachScriptInterface(int[] script, java.util.function.BiConsumer<Integer, Integer> action) {
        if (script == null) {
            return;
        }
        int pc = 0;
        while (pc < script.length) {
            int op = script[pc++];
            if ((op <= 0) || (op >= SCRIPT_OPERANDS.length)) {
                return;
            }
            if (((op == 4) || (op == 10)) && (pc < script.length)) {
                action.accept(pc, script[pc]);
            }
            pc += SCRIPT_OPERANDS[op];
        }
    }

    private static void renumberScript(int[] script, java.util.Map<Integer, Integer> moved) {
        forEachScriptInterface(script, (pc, id) -> script[pc] = moved.getOrDefault(id, id));
    }

    /** The first {@code count} unused IDs after the cache's own interfaces (fewer if not enough are free). */
    public static List<Integer> freeIds(int count) {
        List<Integer> free = new ArrayList<>();
        for (int id = Math.max(0, IfType.instances.length - EXTRA_IDS); (id < IfType.instances.length) && (free.size() < count); id++) {
            if (IfType.instances[id] == null) {
                free.add(id);
            }
        }
        return free;
    }

    /** Whether {@code container} is, or contains at any depth, the interface with this ID. */
    public static boolean contains(IfType container, int id) {
        return contains(container, id, new HashSet<>());
    }

    private static boolean contains(IfType iface, int id, Set<Integer> visited) {
        if ((iface == null) || !visited.add(iface.id)) {
            return false;
        }
        if (iface.id == id) {
            return true;
        }
        if ((iface.type == IfType.TYPE_PARENT) && (iface.childID != null)) {
            for (int childID : iface.childID) {
                if (contains(get(childID), id, visited)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** IfType's instance fields, which {@link #copy} and {@link #copyInto} copy. */
    private static final Field[] FIELDS = java.util.Arrays.stream(IfType.class.getFields())
        .filter(field -> !Modifier.isStatic(field.getModifiers()))
        .toArray(Field[]::new);

    /**
     * A copy of an interface with a new ID: every field, with arrays copied so that editing one
     * does not change the other. (Its children are the same interfaces as the original's.)
     */
    public static IfType copy(IfType source, int id) {
        IfType copy = new IfType();
        copyInto(copy, source);
        copy.id = id;
        return copy;
    }

    /** Sets every field of {@code target} to a copy of {@code source}'s (as {@link #copy} does). */
    public static void copyInto(IfType target, IfType source) {
        try {
            for (Field field : FIELDS) {
                field.set(target, copyValue(field.get(source)));
            }
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Could not copy interface " + source.id, e);
        }
    }

    private static Object copyValue(Object value) {
        if (value instanceof int[][] rows) {
            int[][] copy = rows.clone();
            for (int row = 0; row < copy.length; row++) {
                copy[row] = (rows[row] == null) ? null : rows[row].clone();
            }
            return copy;
        }
        if (value instanceof Object[] array) {
            return array.clone();
        }
        if (value instanceof int[] array) {
            return array.clone();
        }
        return value;
    }

    /* Layers */

    /** Inserts a child at a layer, moving the layers from there on up by one. */
    public static void insertChild(IfType parent, int layer, int childID, int x, int y) {
        synchronized (LOCK) {
            int count = parent.childID.length + 1;
            int[] ids = new int[count];
            int[] xs = new int[count];
            int[] ys = new int[count];
            for (int i = 0; i < count; i++) {
                int from = (i < layer) ? i : (i - 1);
                if (i == layer) {
                    ids[i] = childID;
                    xs[i] = x;
                    ys[i] = y;
                } else {
                    ids[i] = parent.childID[from];
                    xs[i] = parent.childX[from];
                    ys[i] = parent.childY[from];
                }
            }
            setChildren(parent, ids, xs, ys);
        }
    }

    /** Removes the child at a layer, moving the layers after it down by one. */
    public static void removeChild(IfType parent, int layer) {
        synchronized (LOCK) {
            int count = parent.childID.length - 1;
            int[] ids = new int[count];
            int[] xs = new int[count];
            int[] ys = new int[count];
            for (int i = 0; i < count; i++) {
                int from = (i < layer) ? i : (i + 1);
                ids[i] = parent.childID[from];
                xs[i] = parent.childX[from];
                ys[i] = parent.childY[from];
            }
            setChildren(parent, ids, xs, ys);
        }
    }

    /** Moves the child at layer {@code from} to layer {@code to}; the layers between shift to make room. */
    public static void moveChild(IfType parent, int from, int to) {
        if (from == to) {
            return;
        }
        synchronized (LOCK) {
            int id = parent.childID[from];
            int x = parent.childX[from];
            int y = parent.childY[from];
            removeChild(parent, from);
            insertChild(parent, to, id, x, y);
        }
    }

    private static void setChildren(IfType parent, int[] ids, int[] xs, int[] ys) {
        parent.childID = ids;
        parent.childX = xs;
        parent.childY = ys;
    }

    /* New interfaces */

    /**
     * Creates an empty interface of a type, replacing any with this ID. It belongs to the open
     * interface (its {@link IfType#parentID}), or to itself if none is open.
     */
    public static IfType create(int id, int type) {
        synchronized (LOCK) {
            IfType iface = IfType.instances[id] = new IfType();
            IfType topParent = Editor.topParent();
            iface.delegateHover = -1;
            iface.id = id;
            iface.parentID = (topParent == null) ? id : topParent.parentID;
            iface.type = type;
            return iface;
        }
    }

    /**
     * Gives an interface what its type needs and it lacks (a container's child lists, an
     * inventory's slots and options, a text's font), as loading it from the cache would, so it
     * can be drawn and saved after its type is changed. What it already has is kept.
     */
    public static void fillForType(IfType iface) {
        synchronized (LOCK) {
            switch (iface.type) {
                case IfType.TYPE_PARENT -> {
                    if ((iface.childID == null) || (iface.childX == null) || (iface.childY == null)) {
                        setChildren(iface, new int[0], new int[0], new int[0]);
                    }
                }
                case IfType.TYPE_INVENTORY -> {
                    fillSlots(iface);
                    if (iface.inventorySlotImage == null) {
                        iface.inventorySlotOffsetX = new int[20];
                        iface.inventorySlotOffsetY = new int[20];
                        iface.inventorySlotImage = new Image24[20];
                        iface.inventorySlotImageName = new String[20];
                        iface.inventorySlotImageIndex = new int[20];
                    }
                    if (iface.spellAction == null) {
                        iface.spellAction = "";
                    }
                    if (iface.spellName == null) {
                        iface.spellName = "";
                    }
                }
                case IfType.TYPE_TEXT -> {
                    fillFont(iface);
                    if (iface.text == null) {
                        iface.text = "";
                    }
                    if (iface.activeText == null) {
                        iface.activeText = "";
                    }
                }
                case IfType.TYPE_INVENTORY_TEXT -> {
                    fillSlots(iface);
                    fillFont(iface);
                }
                default -> {
                }
            }
        }
    }

    private static void fillSlots(IfType iface) {
        int slots = Math.max(0, iface.width * iface.height);
        if ((iface.inventorySlotObjID == null) || (iface.inventorySlotObjID.length < slots)) {
            iface.inventorySlotObjID = new int[slots];
            iface.inventorySlotObjCount = new int[slots];
        }
        if (iface.inventoryOptions == null) {
            iface.inventoryOptions = new String[5];
        }
    }

    private static void fillFont(IfType iface) {
        if ((iface.font == null) && (Media.fonts != null) && (Media.fonts.length > 0)) {
            iface.fontID = Math.clamp(iface.fontID, 0, Media.fonts.length - 1);
            iface.font = Media.fonts[iface.fontID];
        }
    }

    /** Creates a new object of a type with the editor's defaults (Interface > Insert > New Object). */
    public static void createDefault(int id, int type) {
        switch (type) {
            case IfType.TYPE_PARENT -> container(id, 512, 334);
            case IfType.TYPE_INVENTORY -> inventory(id);
            case IfType.TYPE_RECT -> create(id, IfType.TYPE_RECT).fill = false;
            case IfType.TYPE_TEXT -> text(id);
            case IfType.TYPE_IMAGE -> image(id);
            case IfType.TYPE_MODEL -> model(id);
            case IfType.TYPE_INVENTORY_TEXT -> inventoryText(id);
            case 8 -> tooltip(id);
            default -> create(id, type);
        }
    }

    /** Creates an empty container. */
    public static void container(int id, int width, int height) {
        synchronized (LOCK) {
            IfType iface = create(id, IfType.TYPE_PARENT);
            iface.width = width;
            iface.height = height;
            setChildren(iface, new int[0], new int[0], new int[0]);
        }
    }

    private static void inventory(int id) {
        IfType iface = create(id, IfType.TYPE_INVENTORY);
        iface.inventorySlotObjID = new int[0];
        iface.inventorySlotObjCount = new int[0];
        iface.inventorySlotOffsetX = new int[20];
        iface.inventorySlotOffsetY = new int[20];
        iface.inventorySlotImage = new Image24[20];
        iface.inventorySlotImageName = new String[20];
        iface.inventorySlotImageIndex = new int[20];
        iface.inventoryOptions = new String[5];
        iface.spellAction = "";
        iface.spellName = "";
        iface.font = Media.fonts[0];
        iface.fontID = 0;
    }

    private static void text(int id) {
        IfType iface = create(id, IfType.TYPE_TEXT);
        iface.text = "";
        iface.activeText = "";
        iface.font = Media.fonts[0];
        iface.fontID = 0;
    }

    private static void image(int id) {
        IfType iface = create(id, IfType.TYPE_IMAGE);
        iface.imageName = "";
        iface.imageIndex = -1;
        iface.activeImageName = "";
        iface.activeImageIndex = -1;
    }

    private static void model(int id) {
        IfType iface = create(id, IfType.TYPE_MODEL);
        iface.modelType = -1;
        iface.modelID = -1;
        iface.activeModelType = -1;
        iface.activeModelID = -1;
        iface.seqID = -1;
        iface.activeSeqID = -1;
        iface.modelZoom = 128;
        iface.modelPitch = 256;
        iface.modelYaw = 64;
    }

    private static void inventoryText(int id) {
        IfType iface = create(id, IfType.TYPE_INVENTORY_TEXT);
        iface.inventorySlotObjID = new int[0];
        iface.inventorySlotObjCount = new int[0];
        iface.font = Media.fonts[0];
        iface.fontID = 0;
        iface.inventoryOptions = new String[5];
    }

    private static void tooltip(int id) {
        IfType iface = create(id, 8);
        iface.tooltip = "";
        iface.spellAction = "";
    }

    /**
     * Sizes a text to its longer string, or an image to its larger image (Edit > Set > Bounds()).
     * Other types are left alone.
     */
    public static void fitBounds(IfType iface) {
        if (iface.type == IfType.TYPE_TEXT) {
            if ((iface.font != null) && !(isEmpty(iface.text) && isEmpty(iface.activeText))) {
                iface.width = Math.max(iface.font.stringWidthTaggable(iface.text), iface.font.stringWidthTaggable(iface.activeText));
                iface.height = iface.font.height;
            }
        } else if (iface.type == IfType.TYPE_IMAGE) {
            Image24 image = iface.image;
            Image24 active = iface.activeImage;
            if ((image != null) && (active != null)) {
                iface.width = Math.max(image.width, active.width);
                iface.height = Math.max(image.height, active.height);
            } else if (image != null) {
                iface.width = image.width;
                iface.height = image.height;
            } else if (active != null) {
                iface.width = active.width;
                iface.height = active.height;
            }
        }
    }

    private static boolean isEmpty(String s) {
        return (s == null) || s.isEmpty();
    }

}
