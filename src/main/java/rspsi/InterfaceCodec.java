package rspsi;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import client.Buffer;
import client.IfType;
import client.ObjType;

/**
 * Reads and writes interfaces in the 317 interface format, which {@link IfType#decode} reads:
 * <ul>
 * <li>an <i>interface data file</i> (.dat, and the "data" entry of the cache's interface archive):
 * the number of interfaces, then every interface;</li>
 * <li>an <i>exported interface file</i> (.rsi): the ID of the interface to open (65535 if several
 * were exported), then those interfaces and everything inside them.</li>
 * </ul>
 */
public final class InterfaceCodec {

    /** Room for an exported interface file. */
    private static final int EXPORT_BUFFER_SIZE = 999_999;
    /** Room for a whole interface data file. */
    private static final int DATA_BUFFER_SIZE = 9_999_999;

    private InterfaceCodec() {
    }

    /* Reading */

    /**
     * Replaces every interface with the ones in an interface data file, keeping
     * {@link Interfaces#EXTRA_IDS} free IDs after them. If the data is not valid, nothing changes.
     *
     * @throws IllegalArgumentException if the data is not a valid interface data file.
     */
    public static void decodeAll(byte[] data) {
        synchronized (Interfaces.LOCK) {
            IfType[] previous = IfType.instances;
            try {
                Buffer in = new Buffer(data);
                int count = in.readU16();
                IfType.instances = new IfType[count + Interfaces.EXTRA_IDS];
                IfType.decode(in, Media.fonts, Media.archive);
            } catch (RuntimeException e) {
                IfType.instances = previous;
                throw new IllegalArgumentException("Not a valid interface data file", e);
            }
        }
    }

    /**
     * Reads interfaces from the buffer's position to its end, replacing any with the same IDs. If
     * the data is not valid, no interface changes.
     *
     * @throws IllegalArgumentException if the data is not valid.
     */
    public static void decode(Buffer in) {
        synchronized (Interfaces.LOCK) {
            IfType[] previous = IfType.instances.clone();
            try {
                IfType.decode(in, Media.fonts, Media.archive);
            } catch (RuntimeException e) {
                IfType.instances = previous;
                throw new IllegalArgumentException("Not a valid interface file", e);
            }
        }
    }

    /**
     * Reads an exported interface file, replacing any interfaces with the same IDs.
     *
     * @return the ID of the interface to open (65535 if the file holds several).
     * @throws IllegalArgumentException if the data is not a valid exported interface file.
     */
    public static int importFile(byte[] data) {
        Buffer in = new Buffer(data);
        int id;
        try {
            id = in.readU16();
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Not a valid interface file", e);
        }
        decode(in);
        return id;
    }

    /**
     * Interfaces read from an exported interface file, to be added as new ones (with new IDs after
     * the cache's own) rather than over those with their IDs: see {@link #readAsNew}.
     *
     * @param root the new ID of the file's (first) top interface
     * @param ids the new IDs, by the IDs in the file
     */
    public record NewInterfaces(int root, java.util.Map<Integer, Integer> ids, java.util.Map<Integer, IfType> read) {

        /** Puts them in place, with their new IDs (containers, parents and hover delegates renumbered). */
        public void place() {
            synchronized (Interfaces.LOCK) {
                read.forEach((oldId, iface) -> {
                    int id = ids.get(oldId);
                    IfType copy = Interfaces.copy(iface, id);
                    copy.parentID = ids.getOrDefault(iface.parentID, root);
                    if ((copy.type == IfType.TYPE_PARENT) && (copy.childID != null)) {
                        for (int i = 0; i < copy.childID.length; i++) {
                            copy.childID[i] = ids.getOrDefault(copy.childID[i], copy.childID[i]);
                        }
                    }
                    copy.delegateHover = ids.getOrDefault(copy.delegateHover, copy.delegateHover);
                    IfType.instances[id] = copy;
                });
            }
        }
    }

    /**
     * Reads an exported interface file without changing any interface, and gives everything in
     * it new IDs (the first free ones after the cache's own).
     *
     * @throws IllegalArgumentException if it is not a valid file, or there are not enough free IDs
     */
    public static NewInterfaces readAsNew(byte[] data) {
        java.util.Map<Integer, IfType> read = new java.util.TreeMap<>();
        int rootId;
        synchronized (Interfaces.LOCK) {
            IfType[] previous = IfType.instances;
            try {
                Buffer in = new Buffer(data);
                rootId = in.readU16();
                IfType.instances = new IfType[previous.length];
                IfType.decode(in, Media.fonts, Media.archive);
                for (IfType iface : IfType.instances) {
                    if (iface != null) {
                        read.put(iface.id, iface);
                    }
                }
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("Not a valid interface file", e);
            } finally {
                IfType.instances = previous;
            }
        }
        if (read.isEmpty()) {
            throw new IllegalArgumentException("The file has no interfaces");
        }
        java.util.List<Integer> free = Interfaces.freeIds(read.size());
        if (free.size() < read.size()) {
            throw new IllegalArgumentException("There are not enough free interface IDs");
        }
        java.util.Map<Integer, Integer> ids = new java.util.LinkedHashMap<>();
        int next = 0;
        for (int oldId : read.keySet()) {
            ids.put(oldId, free.get(next++));
        }
        // The top interface: the file's, or the first that is its own parent.
        int top = read.containsKey(rootId) ? rootId
            : read.values().stream().filter(iface -> iface.parentID == iface.id).map(iface -> iface.id).findFirst()
                .orElse(read.keySet().iterator().next());
        return new NewInterfaces(ids.get(top), ids, read);
    }

    /* Writing */

    /** Every interface as an interface data file. */
    public static byte[] encodeAll() {
        Buffer out = encodeAllToBuffer();
        return Arrays.copyOf(out.data, out.position);
    }

    /** Writes every interface to an interface data file. */
    public static void writeAll(Path file) throws IOException {
        write(file, encodeAllToBuffer());
    }

    /**
     * Writes interfaces, and everything inside them, to an exported interface file. Each
     * interface is written once.
     */
    public static void export(Path file, IfType[] roots) throws IOException {
        Buffer out = new Buffer(new byte[EXPORT_BUFFER_SIZE]);
        out.write16((roots.length > 1) ? -1 : roots[0].id);
        Set<Integer> written = new HashSet<>();
        for (IfType root : roots) {
            encodeTree(root, out, written);
        }
        write(file, out);
    }

    private static final ThreadLocal<Buffer> TREE_BUFFER = ThreadLocal.withInitial(() -> new Buffer(new byte[EXPORT_BUFFER_SIZE]));

    /** An interface and everything inside it, encoded (each once), to compare one with another. */
    public static byte[] treeBytes(IfType root) {
        Buffer out = TREE_BUFFER.get(); // reused: this is called often (comparing with the cache)
        out.position = 0;
        encodeTree(root, out, new HashSet<>());
        return Arrays.copyOf(out.data, out.position);
    }

    /** Interfaces, and everything inside them, as an exported interface file's contents. */
    public static byte[] exportBytes(IfType[] roots) {
        Buffer out = new Buffer(new byte[EXPORT_BUFFER_SIZE]);
        out.write16((roots.length != 1) ? -1 : roots[0].id);
        Set<Integer> written = new HashSet<>();
        for (IfType root : roots) {
            encodeTree(root, out, written);
        }
        return Arrays.copyOf(out.data, out.position);
    }

    /** Writes the buffer's contents to a file, creating any missing parent folders. */
    private static void write(Path file, Buffer out) throws IOException {
        Path path = file.toAbsolutePath();
        if (path.getParent() != null) {
            Files.createDirectories(path.getParent());
        }
        try (OutputStream stream = Files.newOutputStream(path)) {
            stream.write(out.data, 0, out.position);
        }
    }

    private static Buffer encodeAllToBuffer() {
        Buffer out = new Buffer(new byte[DATA_BUFFER_SIZE]);

        int count = 0;
        for (int id = IfType.instances.length - 1; id >= 0; id--) {
            if (IfType.instances[id] != null) {
                count = id + 1;
                break;
            }
        }

        out.write16(count);
        for (int id = 0; id < count; id++) {
            encode(IfType.instances[id], out);
        }
        return out;
    }

    /**
     * Writes an interface and everything inside it, each once: a missing child is skipped, and a
     * container that (wrongly) contains itself cannot recurse forever.
     */
    private static void encodeTree(IfType iface, Buffer out, Set<Integer> written) {
        if ((iface == null) || !written.add(iface.id)) {
            return;
        }

        encode(iface, out);
        if ((iface.type == IfType.TYPE_PARENT) && (iface.childID != null)) {
            for (int childID : iface.childID) {
                encodeTree(Interfaces.get(childID), out, written);
            }
        }
    }

    /**
     * Writes one interface (nothing, for null).
     *
     * @throws IllegalStateException if its script comparators and operands differ in number.
     */
    public static void encode(IfType iface, Buffer out) {
        if (iface == null) {
            return;
        }

        if (iface.parentID != -1) {
            out.write16(65535);
            out.write16(iface.parentID);
            out.write16(iface.id);
        } else {
            out.write16(iface.id);
        }

        out.write8(iface.type);
        out.write8(iface.optionType);
        out.write16(iface.contentType);
        out.write16(iface.width);
        out.write16(iface.height);
        out.write8(iface.transparency);
        if (iface.delegateHover != -1) {
            writeOptionalId(out, iface.delegateHover);
        } else {
            out.write8(0);
        }

        // Each comparison pairs a comparator with an operand.
        int comparatorCount = (iface.scriptComparator == null) ? 0 : iface.scriptComparator.length;
        int operandCount = (iface.scriptOperand == null) ? 0 : iface.scriptOperand.length;
        if (comparatorCount != operandCount) {
            throw new IllegalStateException("Interface " + iface.id + " has " + comparatorCount
                + " compare types but " + operandCount + " required values");
        }
        out.write8(comparatorCount);
        for (int i = 0; i < comparatorCount; i++) {
            out.write8(iface.scriptComparator[i]);
            out.write16(iface.scriptOperand[i]);
        }

        int scriptCount = (iface.scripts == null) ? 0 : iface.scripts.length;
        out.write8(scriptCount);
        for (int script = 0; script < scriptCount; script++) {
            int length = iface.scripts[script].length;
            out.write16(length);
            for (int i = 0; i < length; i++) {
                out.write16(iface.scripts[script][i]);
            }
        }

        if (iface.type == IfType.TYPE_PARENT) {
            out.write16(iface.scrollableHeight);
            out.write8(iface.hide ? 1 : 0);
            out.write16(iface.childID.length);
            for (int i = 0; i < iface.childID.length; i++) {
                out.write16(iface.childID[i]);
                out.write16(iface.childX[i]);
                out.write16(iface.childY[i]);
            }
        } else if (iface.type == IfType.TYPE_UNUSED) {
            out.write16(0);
            out.write8(0);
        } else if (iface.type == IfType.TYPE_INVENTORY) {
            out.write8(iface.inventoryDraggable ? 1 : 0);
            out.write8(iface.inventoryInteractable ? 1 : 0);
            out.write8(iface.inventoryUsable ? 1 : 0);
            out.write8(iface.inventoryMoveReplaces ? 1 : 0);
            out.write8(iface.inventoryMarginX);
            out.write8(iface.inventoryMarginY);
            for (int slot = 0; slot < 20; slot++) {
                out.write8((iface.inventorySlotImage[slot] == null) ? 0 : 1);
                if (iface.inventorySlotImage[slot] != null) {
                    out.write16(iface.inventorySlotOffsetX[slot]);
                    out.write16(iface.inventorySlotOffsetY[slot]);
                    out.writeString(iface.inventorySlotImageName[slot] + "," + iface.inventorySlotImageIndex[slot]);
                }
            }
            writeOptions(out, iface.inventoryOptions);
        } else if (iface.type == IfType.TYPE_RECT) {
            out.write8(iface.fill ? 1 : 0);
        }

        if ((iface.type == IfType.TYPE_TEXT) || (iface.type == IfType.TYPE_UNUSED)) {
            out.write8(iface.center ? 1 : 0);
            out.write8(iface.fontID);
            out.write8(iface.shadow ? 1 : 0);
        }
        if (iface.type == IfType.TYPE_TEXT) {
            writeText(out, iface.text);
            writeText(out, iface.activeText);
        }
        if ((iface.type == IfType.TYPE_UNUSED) || (iface.type == IfType.TYPE_RECT) || (iface.type == IfType.TYPE_TEXT)) {
            out.write32(iface.color);
        }
        if ((iface.type == IfType.TYPE_RECT) || (iface.type == IfType.TYPE_TEXT)) {
            out.write32(iface.activeColor);
            out.write32(iface.hoverColor);
            out.write32(iface.activeHoverColor);
        }

        if (iface.type == IfType.TYPE_IMAGE) {
            writeImageName(out, iface.image, iface.imageName, iface.imageIndex);
            writeImageName(out, iface.activeImage, iface.activeImageName, iface.activeImageIndex);
        } else if (iface.type == IfType.TYPE_MODEL) {
            // The format stores plain model IDs, so other model types (items) are converted.
            writeModel(out, iface.modelType, iface.modelID);
            writeModel(out, iface.activeModelType, iface.activeModelID);
            writeOptionalSeq(out, iface.seqID);
            writeOptionalSeq(out, iface.activeSeqID);
            out.write16(iface.modelZoom);
            out.write16(iface.modelPitch);
            out.write16(iface.modelYaw);
        } else if (iface.type == IfType.TYPE_INVENTORY_TEXT) {
            out.write8(iface.center ? 1 : 0);
            out.write8(iface.fontID);
            out.write8(iface.shadow ? 1 : 0);
            out.write32(iface.color);
            out.write16(iface.inventoryMarginX);
            out.write16(iface.inventoryMarginY);
            out.write8(iface.inventoryInteractable ? 1 : 0);
            writeOptions(out, iface.inventoryOptions);
        }

        if ((iface.optionType == IfType.OPTION_TYPE_SPELL) || (iface.type == IfType.TYPE_INVENTORY)) {
            writeText(out, iface.spellAction);
            writeText(out, iface.spellName);
            out.write16(iface.spellFlags);
        }

        if (iface.type == 8) {
            writeText(out, iface.tooltip);
        }

        if ((iface.optionType == IfType.OPTION_TYPE_STANDARD) || (iface.optionType == IfType.OPTION_TYPE_TOGGLE)
            || (iface.optionType == IfType.OPTION_TYPE_SELECT) || (iface.optionType == IfType.OPTION_TYPE_CONTINUE)) {
            writeText(out, iface.option);
        }
    }

    /** Writes an image as "name,index" if it was loaded and has both, or else as no image. */
    private static void writeImageName(Buffer out, Object image, String name, int index) {
        if ((image != null) && (name != null) && (index != -1)) {
            out.writeString(name + "," + index);
        } else {
            out.writeString("");
        }
    }

    /**
     * Writes a string, or an empty one if it has none (one the editor has not set yet, such as a
     * text's after its type is changed), which reads back as the client's default.
     */
    private static void writeText(Buffer out, String value) {
        out.writeString((value != null) ? value : "");
    }

    private static void writeOptions(Buffer out, String[] options) {
        for (int i = 0; i < 5; i++) {
            out.writeString((options[i] != null) ? options[i] : "");
        }
    }

    /** Writes an interface model as a plain model ID, or "no model" (0) if it has none. */
    private static void writeModel(Buffer out, int type, int id) {
        int model = ((type != -1) && (id > 0)) ? modelId(type, id) : 0;
        if (model > 0) {
            writeOptionalId(out, model);
        } else {
            out.write8(0);
        }
    }

    /** Writes an animation (sequence) ID, or "none" (0) for -1 and 0. */
    private static void writeOptionalSeq(Buffer out, int seqID) {
        if (seqID > 0) {
            writeOptionalId(out, seqID);
        } else {
            out.write8(0);
        }
    }

    /**
     * The plain model ID for an interface model: the ID itself for a normal model, an item's
     * inventory model for an item, and 0 (none) for the types the format cannot store.
     */
    public static int modelId(int type, int id) {
        if (type == IfType.MODEL_TYPE_NORMAL) {
            return id;
        }
        if (type == IfType.MODEL_TYPE_OBJ) {
            return ObjType.get(id).modelID;
        }
        return 0;
    }

    /** Writes a value the way the format stores optional IDs: high byte + 1, then low byte. */
    private static void writeOptionalId(Buffer out, int value) {
        out.write8((value >> 8) + 1);
        out.write8(value);
    }

}
