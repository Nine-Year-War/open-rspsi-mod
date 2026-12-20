package rspsi.project;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import client.IfType;
import rspsi.InterfaceCodec;
import rspsi.Interfaces;
import rspsi.Region;
import rspsi.cache.Sprites;
import rspsi.cache.JagArchive;
import rspsi.cache.MediaArchive;
import rspsi.library.Category;

/**
 * A Project: the work in progress, kept apart from the cache until it is applied. It holds
 * <ul>
 * <li>the interfaces being worked on (working copies: the editor's, compared with the cache by
 * {@link Baseline});</li>
 * <li>references to other things in the cache, to keep at hand;</li>
 * <li>changes to the cache's other files (sprites, models, songs, maps) with what they put
 * there, until Apply to Cache.</li>
 * </ul>
 * One is always open: an untitled one when the editor starts. Saved, a project is a folder:
 * project.json (what it holds and the open tabs), interfaces.rsi (its interfaces), assets/ (the
 * pictures and files its changes put in the cache), and history/ (autosaves).
 */
public final class Project {

    /** Where projects are kept (relative to the working directory). */
    public static final Path FOLDER = Path.of("projects");
    /** How many autosaves are kept. */
    private static final int AUTOSAVES = 10;
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    /** Something else in the cache kept in the project, to hand. */
    public record Reference(Category category, int id, String group) {
    }

    /** An open tab, as saved with the project. */
    public record Tab(int root, Region region, boolean keepShown, int overlay) {
    }

    private static volatile Project current = new Project("Untitled", null);
    private static final List<Runnable> listeners = new CopyOnWriteArrayList<>();

    private String name;
    private Path folder;
    private final Set<Integer> interfaces = new LinkedHashSet<>();
    /** Interfaces added as copies with new IDs: the new top's ID, and the one it was copied from. */
    private final Map<Integer, Integer> copiedFrom = new LinkedHashMap<>();
    private final List<Reference> references = new ArrayList<>();
    private final List<CacheChange> changes = new ArrayList<>();
    private final Map<String, byte[]> payloads = new LinkedHashMap<>();
    /** The tabs it was saved with (opening it opens these). */
    private List<Tab> tabs = List.of();
    private boolean dirty;

    private Project(String name, Path folder) {
        this.name = name;
        this.folder = folder;
    }

    /** The project open now. */
    public static Project current() {
        return current;
    }

    /** Makes a project the open one. */
    public static void setCurrent(Project project) {
        current = project;
        fire();
    }

    /** A new, untitled project. */
    public static Project untitled() {
        return new Project("Untitled", null);
    }

    /** Calls a listener whenever the open project, or what it holds, changes. */
    public static void addListener(Runnable listener) {
        listeners.add(listener);
    }

    private static void fire() {
        for (Runnable listener : listeners) {
            listener.run();
        }
    }

    private void changed() {
        dirty = true;
        if (this == current) {
            fire();
        }
    }

    /** After an edit to its interfaces: it has changed since it was saved. */
    public void touch() {
        changed();
    }

    /* What it is */

    public String name() {
        return name;
    }

    /** Its folder, or null if it has not been saved. */
    public Path folder() {
        return folder;
    }

    /** Whether it has changed since it was last saved. */
    public boolean isDirty() {
        return dirty;
    }

    /** Whether it has never been saved and holds nothing. */
    public boolean isEmpty() {
        return interfaces.isEmpty() && references.isEmpty() && changes.isEmpty();
    }

    /* Interfaces */

    /** The top interfaces in it, in the order they were added. */
    public List<Integer> interfaces() {
        return List.copyOf(interfaces);
    }

    /** Adds a top interface (opening an interface does). */
    public void addInterface(int top) {
        if (interfaces.add(top)) {
            changed();
        }
    }

    /** Adds a top interface made as a copy of another. */
    public void addCopy(int top, int from) {
        copiedFrom.put(top, from);
        interfaces.add(top);
        changed();
    }

    /** The interface a top interface was copied from, or -1. */
    public int copiedFrom(int top) {
        return copiedFrom.getOrDefault(top, -1);
    }

    /** Takes a top interface out of the project's list (what it holds is not changed). */
    public void removeInterface(int top) {
        if (interfaces.remove(top)) {
            copiedFrom.remove(top);
            changed();
        }
    }

    /* References */

    public List<Reference> references() {
        return List.copyOf(references);
    }

    public void addReference(Reference reference) {
        if (!references.contains(reference)) {
            references.add(reference);
            changed();
        }
    }

    public void removeReference(Reference reference) {
        if (references.remove(reference)) {
            changed();
        }
    }

    /* Changes to the cache */

    /** The changes waiting to be applied, in order. */
    public List<CacheChange> changes() {
        return Collections.unmodifiableList(new ArrayList<>(changes));
    }

    /** Adds a change, with what it puts in the cache (null when removing). */
    public CacheChange queue(CacheChange.Kind kind, CacheChange.Action action, String group, int id, byte[] payload,
                             String extension, String label) {
        String key = null;
        if (payload != null) {
            key = kind.name().toLowerCase() + "-" + (payloads.size() + 1) + "." + extension;
            while (payloads.containsKey(key)) {
                key = "x" + key;
            }
            payloads.put(key, payload);
        }
        CacheChange change = new CacheChange(kind, action, group, id, key, label);
        changes.add(change);
        changed();
        return change;
    }

    /** Takes a change back out. */
    public void unqueue(CacheChange change) {
        if (changes.remove(change)) {
            if ((change.payload() != null) && changes.stream().noneMatch(c -> change.payload().equals(c.payload()))) {
                payloads.remove(change.payload());
            }
            changed();
        }
    }

    /** What a change puts in the cache, or null. */
    public byte[] payload(CacheChange change) {
        return (change.payload() == null) ? null : payloads.get(change.payload());
    }

    /** After Apply to Cache: the changes are in the cache, so the project no longer holds them. */
    public void applied() {
        changes.clear();
        payloads.clear();
        changed();
    }

    /** Whether it holds any change to sprites (which change how the editor draws). */
    public boolean changesSprites() {
        return changes.stream().anyMatch(change -> change.kind() == CacheChange.Kind.SPRITE);
    }

    /**
     * Makes the project's sprite changes to a media archive (decoded, in memory), in order: how
     * the cache's sprites will be once it is applied. Returns how many pixels' colours were
     * approximated.
     */
    public int applySprites(MediaArchive media, JagArchive archive) throws IOException {
        int approximated = 0;
        for (CacheChange change : changes) {
            if (change.kind() != CacheChange.Kind.SPRITE) {
                continue;
            }
            int hash = JagArchive.hash(change.group() + ".dat");
            switch (change.action()) {
                case ADD -> approximated += Sprites.addSprite(media, archive, change.group(), picture(change)).approximated();
                case REPLACE -> approximated += Sprites.replaceSprite(media, hash, change.id(), picture(change));
                case REMOVE -> Sprites.removeSprite(media, hash, change.id());
            }
        }
        return approximated;
    }

    private BufferedImage picture(CacheChange change) throws IOException {
        byte[] data = payload(change);
        BufferedImage picture = (data == null) ? null : ImageIO.read(new ByteArrayInputStream(data));
        if (picture == null) {
            throw new IOException("The picture for \"" + change.label() + "\" cannot be read");
        }
        return picture;
    }

    /* Saving and opening */

    /** What project.json holds. */
    private static final class File {
        /** The file's format, so a newer one is not misread. */
        int format = 1;
        String name;
        List<Integer> interfaces = new ArrayList<>();
        List<Integer> deleted = new ArrayList<>();
        Map<String, Integer> copiedFrom = new LinkedHashMap<>();
        List<Reference> references = new ArrayList<>();
        List<CacheChange> changes = new ArrayList<>();
        List<Tab> tabs = new ArrayList<>();
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Saves it to its folder (it must have one), with the open tabs. */
    public void save(List<Tab> openTabs) throws IOException {
        if (folder == null) {
            throw new IllegalStateException("The project has no folder yet");
        }
        writeTo(folder, openTabs);
        tabs = List.copyOf(openTabs);
        dirty = false;
        if (this == current) {
            fire();
        }
    }

    /** Saves it to a new folder, as a new name. */
    public void saveAs(Path folder, String name, List<Tab> openTabs) throws IOException {
        this.folder = folder;
        this.name = name;
        save(openTabs);
    }

    /** Writes everything into a folder (saving, or autosaving). */
    private void writeTo(Path dir, List<Tab> openTabs) throws IOException {
        Files.createDirectories(dir.resolve("assets"));
        File file = new File();
        file.name = name;
        List<IfType> roots = new ArrayList<>();
        for (int top : interfaces) {
            IfType iface = Interfaces.get(top);
            if (iface != null) {
                roots.add(iface);
                file.interfaces.add(top);
            } else {
                file.deleted.add(top);
            }
        }
        copiedFrom.forEach((top, from) -> file.copiedFrom.put(Integer.toString(top), from));
        file.references.addAll(references);
        file.changes.addAll(changes);
        file.tabs.addAll(openTabs);
        Path rsi = dir.resolve("interfaces.rsi");
        if (roots.isEmpty()) {
            Files.deleteIfExists(rsi);
        } else {
            byte[] data;
            synchronized (Interfaces.LOCK) {
                data = InterfaceCodec.exportBytes(roots.toArray(new IfType[0]));
            }
            Files.write(rsi, data);
        }
        for (Map.Entry<String, byte[]> payload : payloads.entrySet()) {
            Files.write(dir.resolve("assets").resolve(payload.getKey()), payload.getValue());
        }
        Files.writeString(dir.resolve("project.json"), GSON.toJson(file), StandardCharsets.UTF_8);
    }

    /**
     * Reads a project from its folder. Its interfaces are not put in place yet: see
     * {@link #install}.
     */
    public static Project read(Path dir) throws IOException {
        Path json = dir.resolve("project.json");
        if (!Files.exists(json)) {
            throw new IOException(dir + " is not a project (it has no project.json)");
        }
        File file = GSON.fromJson(Files.readString(json, StandardCharsets.UTF_8), File.class);
        if (file == null) {
            throw new IOException("project.json is empty");
        }
        if (file.format > 1) {
            throw new IOException("The project was saved by a newer version of the editor");
        }
        Project project = new Project((file.name == null) ? dir.getFileName().toString() : file.name, dir);
        project.interfaces.addAll(file.interfaces);
        project.interfaces.addAll(file.deleted);
        project.deletedOnOpen.addAll(file.deleted);
        file.copiedFrom.forEach((top, from) -> project.copiedFrom.put(Integer.parseInt(top), from));
        project.references.addAll(file.references);
        project.changes.addAll(file.changes);
        for (CacheChange change : project.changes) {
            if (change.payload() != null) {
                Path payload = dir.resolve("assets").resolve(change.payload());
                if (!Files.exists(payload)) {
                    throw new IOException("The project is missing " + payload);
                }
                project.payloads.put(change.payload(), Files.readAllBytes(payload));
            }
        }
        Path rsi = dir.resolve("interfaces.rsi");
        project.interfaceData = Files.exists(rsi) ? Files.readAllBytes(rsi) : null;
        project.tabs = List.copyOf(file.tabs);
        return project;
    }

    /** Read from the folder, until {@link #install}: the interfaces, and which were deleted. */
    private byte[] interfaceData;
    private final Set<Integer> deletedOnOpen = new LinkedHashSet<>();

    /**
     * Puts a read project's interfaces in place, over the cache's (which the caller has restored
     * with {@link Baseline#restoreAll}), and deletes those it had deleted. The cache's components of
     * each interface go first, so components deleted in the project (and IDs freed by putting an
     * interface's IDs back in order) do not come back from the cache.
     */
    public void install() {
        synchronized (Interfaces.LOCK) {
            if (interfaceData != null) {
                for (int top : interfaces) {
                    if (!deletedOnOpen.contains(top)) {
                        for (int id : Interfaces.deletable(top)) {
                            if (id != top) {
                                IfType.instances[id] = null;
                            }
                        }
                    }
                }
                InterfaceCodec.importFile(interfaceData);
            }
            for (int top : deletedOnOpen) {
                for (int id : Interfaces.deletable(top)) {
                    IfType.instances[id] = null;
                }
            }
        }
        interfaceData = null;
        deletedOnOpen.clear();
        dirty = false;
    }

    /** The tabs it was saved with. */
    public List<Tab> tabs() {
        return tabs;
    }

    /* Autosaving */

    /**
     * Saves a copy in the project's history (or, untitled, in projects/.untitled), keeping the
     * last few. Does nothing if it has not changed.
     */
    public void autosave(List<Tab> openTabs) throws IOException {
        if (!dirty || isEmpty()) {
            return;
        }
        Path history = ((folder == null) ? FOLDER.resolve(".untitled") : folder).resolve("history");
        writeTo(history.resolve(LocalDateTime.now().format(STAMP)), openTabs);
        List<Path> saves;
        try (Stream<Path> list = Files.list(history)) {
            saves = list.filter(Files::isDirectory).sorted().toList();
        }
        for (int i = 0; i < (saves.size() - AUTOSAVES); i++) {
            deleteTree(saves.get(i));
        }
    }

    private static void deleteTree(Path dir) throws IOException {
        try (Stream<Path> walk = Files.walk(dir)) {
            for (Path path : walk.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.delete(path);
            }
        }
    }

}
