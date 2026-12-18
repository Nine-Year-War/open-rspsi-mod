package rspsi.library;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

import client.BitmapFont;
import client.Draw3D;
import client.FloType;
import client.Game;
import client.IdkType;
import client.IfType;
import client.Image8;
import client.LocType;
import client.Model;
import client.NPCType;
import client.ObjType;
import client.OnDemand;
import client.SeqType;
import client.SoundTrack;
import client.SpotAnimType;
import client.VarbitType;
import client.VarpType;
import rspsi.Document;
import rspsi.IfTypeBean;
import rspsi.Interfaces;
import rspsi.Media;
import rspsi.cache.MediaArchive;

/**
 * What the Inspector shows for something in the Library that is not an interface: its
 * definition, read-only (the data that is not drawn), and where it is used.
 */
public final class Definitions {

    /** One shown value, in a section of the Inspector. */
    public record Line(String section, String name, String value) {
    }

    /**
     * A place something is used: described, and the interface it is in (the open-able top-level
     * one and the component), or -1s if it is not in an interface.
     */
    public record Use(String text, int topLevel, int component) {
    }

    /** All of it. */
    public record Description(String heading, List<Line> lines, List<Use> uses) {
    }

    /** At most this many uses are listed. */
    private static final int MAX_USES = 2000;
    /** Arrays are shown up to this many values. */
    private static final int MAX_VALUES = 40;

    /** The cache stores files are read from: models, animations, songs and maps (1 to 4). */
    public interface Files {
        byte[] read(int store, int file);
    }

    public static volatile Files files = (store, file) -> ((rspsi.Editor.workspace == null)
        || (rspsi.Editor.workspace.filestores[store] == null)) ? null : rspsi.Editor.workspace.filestores[store].read(file);

    private Definitions() {
    }

    /** Describes an asset. Item, NPC and object definitions are read on the game thread; the rest at once. */
    public static CompletableFuture<Description> describe(Asset asset) {
        return switch (asset.category()) {
            case ITEMS, NPCS, OBJECTS -> GameThread.submit(() -> describeNow(asset));
            // Wait for the model to be read from the cache (a few frames), so its counts show.
            case MODELS -> GameThread.submitRetrying(() -> modelLoaded(asset.id()) ? describeNow(asset) : null, 100)
                .thenCompose(description -> (description != null) ? CompletableFuture.completedFuture(description)
                    : GameThread.submit(() -> describeNow(asset)));
            default -> CompletableFuture.supplyAsync(() -> describeNow(asset));
        };
    }

    /** Describes an asset on the calling thread (the game thread for items, NPCs, objects and models). */
    static Description describeNow(Asset asset) {
        List<Line> lines = new ArrayList<>();
        List<Use> uses = new ArrayList<>();
        int id = asset.id();
        switch (asset.category()) {
            case INTERFACES -> {
                IfType iface = Interfaces.get(id);
                if (iface != null) {
                    lines.add(new Line("General", "id", Integer.toString(id)));
                    lines.add(new Line("General", "title", Objects.requireNonNullElse(Document.titleOf(iface), "")));
                    lines.add(new Line("General", "size", iface.width + " x " + iface.height));
                    uses.addAll(interfaceUses(other -> (other != iface) && (other.type == IfType.TYPE_PARENT)
                        && (other.childID != null) && contains(other.childID, id), "contains it"));
                    uses.addAll(scriptUses(new int[]{4, 10}, 0, id, "script counts items in it"));
                }
            }
            case SPRITES -> {
                MediaArchive.Group group = Library.group(asset);
                if ((group != null) && (id < group.sprites.size())) {
                    MediaArchive.Sprite sprite = group.sprites.get(id);
                    lines.add(new Line("Sprite", "group", group.label()));
                    lines.add(new Line("Sprite", "index", id + " of " + group.sprites.size()));
                    lines.add(new Line("Sprite", "size", sprite.width + " x " + sprite.height));
                    lines.add(new Line("Sprite", "offset", sprite.cropX + ", " + sprite.cropY));
                    lines.add(new Line("Sprite", "full size", group.fullWidth + " x " + group.fullHeight));
                    lines.add(new Line("Sprite", "colours", Integer.toString(group.palette.length - 1)));
                    lines.add(new Line("Sprite", "stored", (sprite.layout == 0) ? "by rows" : "by columns"));
                    String name = group.name;
                    if (name != null) {
                        uses.addAll(interfaceUses(iface -> usesSprite(iface, name, id), "draws it"));
                    }
                }
            }
            case FONTS -> {
                lines.add(new Line("Font", "name", Library.FONT_NAMES[id]));
                BitmapFont font = (Media.fonts == null) ? null : Media.fonts[id];
                if (font != null) {
                    lines.add(new Line("Font", "height", Integer.toString(font.height)));
                }
                uses.addAll(interfaceUses(iface -> ((iface.type == IfType.TYPE_TEXT) || (iface.type == IfType.TYPE_INVENTORY_TEXT))
                    && (iface.fontID == id), "writes with it"));
            }
            case ITEMS -> {
                boolean members = Game.members;
                Game.members = true;
                try {
                    fields(lines, "Definition", ObjType.get(id));
                } finally {
                    Game.members = members;
                }
                uses.addAll(interfaceUses(iface -> (iface.type == IfType.TYPE_MODEL)
                    && (((iface.modelType == IfType.MODEL_TYPE_OBJ) && (iface.modelID == id))
                    || ((iface.activeModelType == IfType.MODEL_TYPE_OBJ) && (iface.activeModelID == id))), "shows it"));
                uses.addAll(scriptUses(new int[]{4, 10}, 1, id, "script counts it"));
            }
            case NPCS -> {
                fields(lines, "Definition", NPCType.get(id));
                uses.addAll(interfaceUses(iface -> (iface.type == IfType.TYPE_MODEL)
                    && (((iface.modelType == IfType.MODEL_TYPE_NPC) && (iface.modelID == id))
                    || ((iface.activeModelType == IfType.MODEL_TYPE_NPC) && (iface.activeModelID == id))), "shows its head"));
            }
            case OBJECTS -> fields(lines, "Definition", LocType.get(id));
            case ANIMATIONS -> {
                SeqType seq = SeqType.instances[id];
                fields(lines, "Definition", seq);
                uses.addAll(interfaceUses(iface -> (iface.type == IfType.TYPE_MODEL) && ((iface.seqID == id) || (iface.activeSeqID == id)), "animates with it"));
                for (int g = 0; g < SpotAnimType.instances.length; g++) {
                    if ((SpotAnimType.instances[g] != null) && (SpotAnimType.instances[g].seq == seq)) {
                        uses.add(new Use("Graphic " + g, -1, -1));
                    }
                }
            }
            case GRAPHICS -> fields(lines, "Definition", SpotAnimType.instances[id]);
            case MODELS -> describeModel(id, lines, uses);
            case TEXTURES -> {
                Image8 texture = Draw3D.textures[id];
                if (texture != null) {
                    lines.add(new Line("Texture", "size", texture.width + " x " + texture.height));
                    lines.add(new Line("Texture", "colours", Integer.toString(texture.palette.length)));
                }
            }
            case VARPS -> {
                fields(lines, "Definition", VarpType.instances[id]);
                uses.addAll(scriptUses(new int[]{5, 7, 13}, 0, id, "script reads it"));
                for (int v = 0; v < VarbitType.instances.length; v++) {
                    if ((VarbitType.instances[v] != null) && (VarbitType.instances[v].varp == id)) {
                        uses.add(new Use("Varbit " + v + " (bits " + VarbitType.instances[v].lsb + "-" + VarbitType.instances[v].msb + ")", -1, -1));
                    }
                }
            }
            case VARBITS -> {
                fields(lines, "Definition", VarbitType.instances[id]);
                uses.addAll(scriptUses(new int[]{14}, 0, id, "script reads it"));
            }
            case FLOORS -> fields(lines, "Definition", FloType.instances[id]);
            case IDENTITY_KITS -> {
                lines.add(new Line("Definition", "body part", Library.bodyPart(IdkType.instances[id].type)));
                fields(lines, "Definition", IdkType.instances[id]);
            }
            case SONGS -> fileLines(lines, 3, id, "song (MIDI)");
            case SOUND_EFFECTS -> fields(lines, "Definition", SoundTrack.tracks[id]);
            case MAPS -> {
                lines.add(new Line("Map", "region", (id >> 8) + ", " + (id & 0xff) + " (tiles from " + ((id >> 8) * 64) + ", " + ((id & 0xff) * 64) + ")"));
                lines.add(new Line("Map", "summary", asset.summary()));
                OnDemand ondemand = Library.source.ondemand();
                if (ondemand != null) {
                    for (int i = 0; i < ondemand.mapIndex.length; i++) {
                        if (ondemand.mapIndex[i] == id) {
                            fileLines(lines, 4, ondemand.mapLandFile[i], "terrain");
                            fileLines(lines, 4, ondemand.mapLocFile[i], "objects");
                        }
                    }
                }
            }
        }
        if (uses.size() > MAX_USES) {
            int more = uses.size() - MAX_USES;
            uses.subList(MAX_USES, uses.size()).clear();
            uses.add(new Use("... and " + more + " more", -1, -1));
        }
        return new Description(asset.title(), lines, uses);
    }

    /** Whether a model has been read from the cache (asking for it if not). */
    private static boolean modelLoaded(int id) {
        if ((Model.headers != null) && (id < Model.headers.length) && (Model.headers[id] != null)) {
            return true;
        }
        Model.tryGet(id);
        return false;
    }

    private static void describeModel(int id, List<Line> lines, List<Use> uses) {
        Model.Header header = ((Model.headers != null) && (id < Model.headers.length)) ? Model.headers[id] : null;
        if (header != null) {
            lines.add(new Line("Model", "vertices", Integer.toString(header.vertexCount)));
            lines.add(new Line("Model", "faces", Integer.toString(header.faceCount)));
            lines.add(new Line("Model", "textured faces", Integer.toString(header.texturedFaceCount)));
        } else {
            lines.add(new Line("Model", "vertices", "not in the cache"));
        }
        fileLines(lines, 1, id, "model");
        boolean members = Game.members;
        Game.members = true;
        try {
            for (int i = 0; i < ObjType.count; i++) {
                ObjType obj = ObjType.get(i);
                if (obj.modelID == id) {
                    uses.add(new Use("Item " + i + " " + obj.name, -1, -1));
                }
            }
        } finally {
            Game.members = members;
        }
        for (int i = 0; i < NPCType.count; i++) {
            NPCType npc = NPCType.get(i);
            if (contains(npc.modelIDs, id) || contains(npc.headModelIDs, id)) {
                uses.add(new Use("NPC " + i + " " + npc.name, -1, -1));
            }
        }
        for (int i = 0; i < LocType.count; i++) {
            LocType loc = LocType.get(i);
            if (contains(loc.modelIDs, id)) {
                uses.add(new Use("Object " + i + " " + loc.name, -1, -1));
            }
        }
        for (int i = 0; i < IdkType.instances.length; i++) {
            if ((IdkType.instances[i] != null) && contains(IdkType.instances[i].modelIDs, id)) {
                uses.add(new Use("Identity kit " + i, -1, -1));
            }
        }
        for (int i = 0; i < SpotAnimType.instances.length; i++) {
            if ((SpotAnimType.instances[i] != null) && (SpotAnimType.instances[i].modelID == id)) {
                uses.add(new Use("Graphic " + i, -1, -1));
            }
        }
        uses.addAll(interfaceUses(iface -> (iface.type == IfType.TYPE_MODEL)
            && (((iface.modelType == IfType.MODEL_TYPE_NORMAL) && (iface.modelID == id))
            || ((iface.activeModelType == IfType.MODEL_TYPE_NORMAL) && (iface.activeModelID == id))), "shows it"));
    }

    private static void fileLines(List<Line> lines, int store, int file, String what) {
        byte[] data = files.read(store, file);
        lines.add(new Line("Cache", what + " file " + file, (data == null) ? "missing" : data.length + " bytes (compressed)"));
    }

    /* Where used */

    /**
     * Interfaces with components matching a test, as uses: one per interface, saying how many of
     * its components match (and which, for a few). The use points at the first of them.
     */
    public static List<Use> interfaceUses(Predicate<IfType> test, String how) {
        java.util.Map<Integer, List<IfType>> byInterface = new java.util.TreeMap<>();
        IfType[] instances = IfType.instances;
        if (instances == null) {
            return List.of();
        }
        for (IfType iface : instances) {
            if ((iface != null) && test.test(iface)) {
                byInterface.computeIfAbsent(iface.parentID, top -> new ArrayList<>()).add(iface);
            }
        }
        List<Use> uses = new ArrayList<>();
        byInterface.forEach((top, components) -> {
            IfType topLevel = Interfaces.get(top);
            String title = (topLevel == null) ? null : Document.titleOf(topLevel);
            IfType first = components.get(0);
            String which = (components.size() == 1)
                ? IfTypeBean.typeName(first.type).toLowerCase(java.util.Locale.ROOT) + " " + first.id
                : components.size() + " components (" + components.stream().limit(4).map(c -> Integer.toString(c.id))
                    .collect(java.util.stream.Collectors.joining(", ")) + ((components.size() > 4) ? ", ..." : "") + ")";
            uses.add(new Use("Interface " + top + ((title == null) ? "" : " " + title) + ": " + which + " " + how, top, first.id));
        });
        return uses;
    }

    /**
     * Interface scripts using a value: any of the opcodes, with the value as their operand number
     * {@code operand} (0 for the first).
     */
    private static List<Use> scriptUses(int[] opcodes, int operand, int value, String how) {
        return interfaceUses(iface -> scriptsUse(iface, opcodes, operand, value), how);
    }

    /** How many operands each script opcode takes. */
    private static final int[] OPERANDS = {0, 1, 1, 1, 2, 1, 1, 1, 0, 0, 2, 0, 0, 2, 1, 0, 0, 0, 0, 0, 1};

    static boolean scriptsUse(IfType iface, int[] opcodes, int operand, int value) {
        if (iface.scripts == null) {
            return false;
        }
        for (int[] script : iface.scripts) {
            if (script == null) {
                continue;
            }
            int pc = 0;
            while (pc < script.length) {
                int op = script[pc++];
                if ((op == 0) || (op >= OPERANDS.length)) {
                    break;
                }
                if (contains(opcodes, op) && ((pc + operand) < script.length) && (script[pc + operand] == value)) {
                    return true;
                }
                pc += OPERANDS[op];
            }
        }
        return false;
    }

    private static boolean usesSprite(IfType iface, String name, int index) {
        if ((name.equals(iface.imageName) && (iface.imageIndex == index))
            || (name.equals(iface.activeImageName) && (iface.activeImageIndex == index))) {
            return true;
        }
        if (iface.inventorySlotImageName != null) {
            for (int slot = 0; slot < iface.inventorySlotImageName.length; slot++) {
                if (name.equals(iface.inventorySlotImageName[slot]) && (iface.inventorySlotImageIndex[slot] == index)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean contains(int[] values, int value) {
        if (values == null) {
            return false;
        }
        for (int v : values) {
            if (v == value) {
                return true;
            }
        }
        return false;
    }

    /* Definitions as fields */

    /** Fields shown first, when a definition has them, in this order; the rest follow alphabetically. */
    private static final List<String> FIRST = List.of("name", "examine", "description", "id", "index", "level", "size",
        "sizeX", "sizeZ", "options", "inventoryOptions", "cost", "members", "stackable", "certificateID", "linkedID",
        "modelID", "modelIDs", "headModelIDs", "maleModelID0", "femaleModelID0", "seq", "frameCount", "frameDuration",
        "varp", "varbit", "varpID", "varbitID", "lsb", "msb", "type", "rgb");

    /** Every public field a definition class declares, read-only: the important ones first. */
    private static void fields(List<Line> lines, String section, Object definition) {
        if (definition == null) {
            lines.add(new Line(section, "definition", "none"));
            return;
        }
        List<Field> fields = new ArrayList<>(List.of(definition.getClass().getDeclaredFields()));
        fields.sort(java.util.Comparator.comparingInt((Field field) -> FIRST.contains(field.getName()) ? FIRST.indexOf(field.getName()) : FIRST.size())
            .thenComparing(Field::getName, String.CASE_INSENSITIVE_ORDER));
        for (Field field : fields) {
            int modifiers = field.getModifiers();
            if (Modifier.isStatic(modifiers) || !Modifier.isPublic(modifiers)) {
                continue;
            }
            try {
                lines.add(new Line(section, field.getName(), format(field.get(definition))));
            } catch (IllegalAccessException e) {
                lines.add(new Line(section, field.getName(), "?"));
            }
        }
    }

    /** A value as text: arrays as lists (shortened), other definitions by what they are. */
    static String format(Object value) {
        if (value == null) {
            return "none";
        }
        if (value instanceof int[] array) {
            return list(array.length, i -> Integer.toString(array[i]));
        }
        if (value instanceof byte[] array) {
            return list(array.length, i -> Integer.toString(array[i]));
        }
        if (value instanceof short[] array) {
            return list(array.length, i -> Integer.toString(array[i]));
        }
        if (value instanceof boolean[] array) {
            return list(array.length, i -> Boolean.toString(array[i]));
        }
        if (value instanceof String[] array) {
            return list(array.length, i -> (array[i] == null) ? "-" : array[i]);
        }
        if (value instanceof int[][] array) {
            return list(array.length, i -> format(array[i]));
        }
        if (value instanceof Object[] array) {
            return list(array.length, i -> format(array[i]));
        }
        if (value instanceof SeqType seq) {
            for (int i = 0; i < SeqType.instances.length; i++) {
                if (SeqType.instances[i] == seq) {
                    return "animation " + i;
                }
            }
            return "an animation";
        }
        if ((value instanceof Number) || (value instanceof Boolean) || (value instanceof String) || (value instanceof Character)) {
            return value.toString();
        }
        return value.getClass().getSimpleName();
    }

    private static String list(int length, java.util.function.IntFunction<String> item) {
        StringBuilder text = new StringBuilder("[");
        for (int i = 0; (i < length) && (i < MAX_VALUES); i++) {
            if (i > 0) {
                text.append(", ");
            }
            text.append(item.apply(i));
        }
        if (length > MAX_VALUES) {
            text.append(", ... (").append(length).append(" in all)");
        }
        return text.append("]").toString();
    }

}
