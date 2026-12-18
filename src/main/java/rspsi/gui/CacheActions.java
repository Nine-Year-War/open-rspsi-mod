package rspsi.gui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;

import client.OnDemand;
import rspsi.Editor;
import rspsi.History;
import rspsi.InterfaceCodec;
import rspsi.Interfaces;
import rspsi.Log;
import rspsi.cache.CacheAssets;
import rspsi.cache.MediaArchive;
import rspsi.library.Asset;
import rspsi.library.Category;
import rspsi.library.Definitions;
import rspsi.library.Library;
import rspsi.project.CacheChange;
import rspsi.project.Project;

/**
 * The Library's right-click actions that change the cache: adding, replacing and removing
 * sprites, models, songs and map files. They go into the open Project (nothing in the cache
 * changes until Apply to Cache, which backs up first), each after a confirmation that says what
 * will change and what uses it, with Cancel as the default.
 * <p>
 * Interfaces are worked on in the Project directly: added (or added as a copy with new IDs),
 * edited, and deleted, as undoable edits.
 * <p>
 * Items, NPCs, objects and the other definitions need a writer for their format to be changed;
 * those come later.
 */
final class CacheActions {

    private final Workspace workspace;

    CacheActions(Workspace workspace) {
        this.workspace = workspace;
    }

    /** What kind of cache change an asset's category is, or null if it cannot be changed yet. */
    static CacheChange.Kind kind(Category category) {
        return switch (category) {
            case SPRITES -> CacheChange.Kind.SPRITE;
            case MODELS -> CacheChange.Kind.MODEL;
            case SONGS -> CacheChange.Kind.SONG;
            case MAPS -> CacheChange.Kind.MAP;
            default -> null;
        };
    }

    /** Whether things can be added to a category (maps are listed by region, so they cannot). */
    static boolean canAdd(Category category) {
        return (category == Category.SPRITES) || (category == Category.MODELS) || (category == Category.SONGS)
            || (category == Category.INTERFACES);
    }

    /** Whether something can be replaced or removed. */
    static boolean canChange(Category category) {
        return kind(category) != null;
    }

    /** Why a category cannot be changed yet, for the menu. */
    static String whyNot(Category category) {
        return "Changing " + category.label.toLowerCase() + " needs a writer for their format: it comes in a later phase";
    }

    /* Confirming */

    /**
     * The confirmation: what changes, what uses it, and what happens next. Returns whether the
     * user chose the action (Cancel is the default).
     */
    boolean confirm(String title, String what, List<String> uses, String usesNote, String note, boolean warn, String action) {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.add(left(new JLabel("<html><b>" + escape(title) + "</b></html>")));
        panel.add(Box.createVerticalStrut(8));
        panel.add(left(new JLabel("<html>" + escape(what) + "</html>")));
        panel.add(Box.createVerticalStrut(8));
        if (uses != null) {
            panel.add(left(new JLabel(uses.isEmpty() ? "Nothing the editor can see uses it."
                : "<html>" + ((usesNote == null) ? "Used in " + uses.size() + ((uses.size() == 1) ? " place" : " places")
                    : escape(usesNote)) + ":</html>")));
            if (!uses.isEmpty()) {
                JList<String> list = new JList<>(uses.toArray(new String[0]));
                JScrollPane scroll = new JScrollPane(list);
                scroll.setPreferredSize(new Dimension(540, Math.min(170, 20 + (uses.size() * 18))));
                scroll.setAlignmentX(0);
                panel.add(scroll);
            }
            panel.add(Box.createVerticalStrut(8));
        }
        JLabel notice = new JLabel("<html>" + note + "</html>");
        if (warn) {
            notice.setForeground(new Color(0xb00020));
        }
        panel.add(left(notice));
        panel.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        Object[] options = {action, "Cancel"};
        int choice = JOptionPane.showOptionDialog(workspace.getWindow(), panel, title, JOptionPane.DEFAULT_OPTION,
            warn ? JOptionPane.WARNING_MESSAGE : JOptionPane.QUESTION_MESSAGE, null, options, options[1]);
        return choice == 0;
    }

    /** What a queued change's confirmation says about when it happens. */
    private static final String QUEUED = "This goes into the Project. The cache does not change until you <b>Apply the "
        + "Project to the Cache</b> (File menu), which backs up what it changes first.";

    private static JLabel left(JLabel label) {
        label.setAlignmentX(0);
        return label;
    }

    static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /* Removing */

    /** Asks, then queues removing something (or deletes an interface). */
    void remove(Asset asset) {
        switch (asset.category()) {
            case SPRITES -> removeSprite(asset);
            case MODELS, SONGS -> removeFile(asset, asset.id(), asset.category().singular().toLowerCase());
            case MAPS -> removeMap(asset);
            case INTERFACES -> deleteInterface(asset);
            default -> workspace.showMessage(whyNot(asset.category()) + ".");
        }
    }

    private void removeSprite(Asset sprite) {
        MediaArchive.Group group = Library.group(sprite);
        if ((group == null) || (group.name == null) || (sprite.id() >= group.sprites.size())) {
            workspace.showMessage((group == null) || (sprite.id() >= group.sprites.size())
                ? "There is no sprite " + sprite.group() + "," + sprite.id() + "."
                : "This group's name is not known (only its hash), so the project cannot name it.");
            return;
        }
        int later = group.sprites.size() - sprite.id() - 1;
        List<String> uses = uses(sprite);
        String note = null;
        if (later > 0) {
            note = "Used in " + uses.size() + " places, and the " + later + ((later == 1) ? " sprite" : " sprites") + " after it in "
                + group.label() + " move down one index (what uses them would show the wrong sprite)";
            for (int i = sprite.id() + 1; i < group.sprites.size(); i++) {
                for (String use : uses(new Asset(Category.SPRITES, i, group.label(), "", ""))) {
                    uses.add("(" + group.label() + "," + i + ") " + use);
                }
            }
        }
        String name = group.label() + "," + sprite.id();
        if (!confirm("Remove sprite " + name + "?", "Sprite " + name + " from the cache's media archive."
            + ((group.sprites.size() == 1) ? " It is the only sprite in its group, so the group goes too." : ""),
            uses, note, QUEUED, false, "Remove sprite " + name)) {
            return;
        }
        Project.current().queue(CacheChange.Kind.SPRITE, CacheChange.Action.REMOVE, group.name, sprite.id(), null, null,
            "Remove sprite " + name);
        workspace.projectActions.refreshMedia();
    }

    private void removeFile(Asset asset, int file, String noun) {
        List<String> uses = uses(asset);
        if (!confirm("Remove " + noun + " " + file + "?", "The " + noun + " file " + file + " from the cache. Its ID stays "
            + "taken, so the others keep theirs.", uses, null, QUEUED, false, "Remove " + noun + " " + file)) {
            return;
        }
        Project.current().queue(kind(asset.category()), CacheChange.Action.REMOVE, null, file, null, null, "Remove " + noun + " " + file);
    }

    private void removeMap(Asset map) {
        int[] files = mapFiles(map.id());
        if (files == null) {
            return;
        }
        if (!confirm("Remove map " + map.name() + "?", "Its terrain file " + files[0] + " and objects file " + files[1]
            + " from the cache: the region would be empty.", null, null, QUEUED, false, "Remove map " + map.name())) {
            return;
        }
        Project.current().queue(CacheChange.Kind.MAP, CacheChange.Action.REMOVE, null, files[0], null, null,
            "Remove map file " + files[0] + " (" + map.name() + " terrain)");
        Project.current().queue(CacheChange.Kind.MAP, CacheChange.Action.REMOVE, null, files[1], null, null,
            "Remove map file " + files[1] + " (" + map.name() + " objects)");
    }

    /** A map region's terrain and objects files, or null. */
    private static int[] mapFiles(int region) {
        OnDemand ondemand = Library.source.ondemand();
        if (ondemand == null) {
            return null;
        }
        for (int i = 0; i < ondemand.mapIndex.length; i++) {
            if (ondemand.mapIndex[i] == region) {
                return new int[]{ondemand.mapLandFile[i], ondemand.mapLocFile[i]};
            }
        }
        return null;
    }

    private void deleteInterface(Asset asset) {
        int top = asset.id();
        List<Integer> ids = Interfaces.deletable(top);
        List<String> uses = uses(asset);
        if (!confirm("Delete interface " + top + "?",
            "Interface " + top + " and " + (ids.size() - 1) + " components inside it (not counting any other interfaces use too).",
            uses, null, "This is an edit to the Project's interfaces: Undo can reverse it, and Apply to Cache writes it.",
            false, "Delete interface " + top)) {
            return;
        }
        History.record("Delete interface " + top, ids, () -> {
            synchronized (Interfaces.LOCK) {
                for (int id : ids) {
                    client.IfType.instances[id] = null;
                }
            }
        });
        Project.current().addInterface(top);
        Editor.resync();
        workspace.documentsChanged();
        workspace.libraryPanel.interfacesChanged();
    }

    /** Where something is used, as text (read now, for the confirmation). */
    private static List<String> uses(Asset asset) {
        try {
            CompletableFuture<Definitions.Description> description = Definitions.describe(asset);
            Definitions.Description done = description.get(10, java.util.concurrent.TimeUnit.SECONDS);
            List<String> uses = new ArrayList<>();
            done.uses().forEach(use -> uses.add(use.text()));
            return uses;
        } catch (Exception e) {
            Log.warn("Could not find where " + asset.title() + " is used", e);
            return new ArrayList<>(List.of("(could not find out)"));
        }
    }

    /* Replacing */

    /** Asks for a picture or file, then queues replacing something with it (for a map: its terrain, 0, or objects, 1). */
    void replace(Asset asset, int mapPart) {
        switch (asset.category()) {
            case SPRITES -> replaceSprite(asset);
            case MODELS, SONGS -> replaceFile(asset, asset.id(), asset.category().singular().toLowerCase());
            case MAPS -> {
                int[] files = mapFiles(asset.id());
                if (files != null) {
                    replaceFile(asset, files[mapPart], "map file");
                }
            }
            default -> workspace.showMessage(whyNot(asset.category()) + ".");
        }
    }

    private void replaceSprite(Asset sprite) {
        MediaArchive.Group group = Library.group(sprite);
        if ((group == null) || (group.name == null) || (sprite.id() >= group.sprites.size())) {
            workspace.showMessage("This sprite's group name is not known (only its hash), so the project cannot name it.");
            return;
        }
        File file = choose("Replace " + group.label() + "," + sprite.id() + " with a picture", new String[]{"png", "gif", "jpg"});
        BufferedImage picture = (file == null) ? null : picture(file);
        if (picture == null) {
            return;
        }
        String name = group.label() + "," + sprite.id();
        MediaArchive.Sprite old = group.sprites.get(sprite.id());
        if (!confirm("Replace sprite " + name + "?", "Sprite " + name + " (" + old.width + " x " + old.height + ") with "
            + file.getName() + " (" + picture.getWidth() + " x " + picture.getHeight() + "). Its colours join the group's palette ("
            + (group.palette.length - 1) + " of " + CacheAssets.MAX_COLOURS + " used); any that do not fit are drawn with the nearest there.",
            uses(sprite), null, QUEUED, false, "Replace sprite " + name)) {
            return;
        }
        Project.current().queue(CacheChange.Kind.SPRITE, CacheChange.Action.REPLACE, group.name, sprite.id(), bytes(file), "png",
            "Replace sprite " + name + " with " + file.getName());
        workspace.projectActions.refreshMedia();
    }

    private void replaceFile(Asset asset, int fileId, String noun) {
        File file = choose("Replace " + noun + " " + fileId + " with a file", new String[]{"dat", "gz", "mid", "mdl", "ob2"});
        byte[] data = (file == null) ? null : bytes(file);
        if (data == null) {
            return;
        }
        if (!confirm("Replace " + noun + " " + fileId + "?", "The " + noun + " file " + fileId + " with " + file.getName() + " ("
            + data.length + " bytes). The game sees it once it starts again after applying.", uses(asset), null, QUEUED, false,
            "Replace " + noun + " " + fileId)) {
            return;
        }
        Project.current().queue(kind(asset.category()), CacheChange.Action.REPLACE, null, fileId, data, extension(file),
            "Replace " + noun + " " + fileId + " with " + file.getName());
    }

    /* Adding */

    /** Asks for a file, then adds it: queued for sprites, models and songs; an interface, at once. */
    void add(Category category, Asset near) {
        switch (category) {
            case SPRITES -> addSprite(near);
            case MODELS, SONGS -> addFile(category);
            case INTERFACES -> addInterface();
            default -> workspace.showMessage("Adding " + category.label.toLowerCase() + " is not supported yet.");
        }
    }

    private void addSprite(Asset near) {
        File file = choose("Add a sprite from a picture", new String[]{"png", "gif", "jpg"});
        BufferedImage picture = (file == null) ? null : picture(file);
        if (picture == null) {
            return;
        }
        MediaArchive media = Library.media();
        List<String> names = new ArrayList<>();
        if (media != null) {
            media.groups().stream().filter(g -> g.name != null).map(g -> g.name).sorted().forEach(names::add);
        }
        JComboBox<String> group = new JComboBox<>(names.toArray(new String[0]));
        group.setEditable(true);
        MediaArchive.Group nearGroup = (near == null) ? null : Library.group(near);
        group.setSelectedItem(((nearGroup != null) && (nearGroup.name != null)) ? nearGroup.name
            : file.getName().replaceAll("\\..*$", "").toLowerCase().replaceAll("[^a-z0-9_]", "_"));
        JPanel ask = new JPanel(new BorderLayout(0, 6));
        ask.add(new JLabel("<html>Add " + escape(file.getName()) + " (" + picture.getWidth() + " x " + picture.getHeight()
            + ") to which sprite group? Type a new name for a new group.</html>"), BorderLayout.NORTH);
        ask.add(group, BorderLayout.CENTER);
        if (JOptionPane.showConfirmDialog(workspace.getWindow(), ask, "Add Sprite", JOptionPane.OK_CANCEL_OPTION,
            JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) {
            return;
        }
        String name = String.valueOf(group.getSelectedItem()).trim().toLowerCase();
        if (!name.matches("[a-z0-9_]+")) {
            workspace.showMessage("A sprite group's name is lower-case letters, digits and _ only.");
            return;
        }
        MediaArchive.Group existing = (media == null) ? null : media.group(name);
        String what = (existing == null)
            ? "A new sprite group \"" + name + "\" in the cache's media archive, with " + file.getName() + " as " + name + ",0."
            : file.getName() + " as " + name + "," + existing.sprites.size() + ", after the group's " + existing.sprites.size()
                + " sprites. Its colours join the group's palette (" + (existing.palette.length - 1) + " of "
                + CacheAssets.MAX_COLOURS + " used); any that do not fit are drawn with the nearest there.";
        if (!confirm("Add " + file.getName() + "?", what, null, null, QUEUED, false, "Add sprite to " + name)) {
            return;
        }
        Library.learnSpriteName(name);
        Project.current().queue(CacheChange.Kind.SPRITE, CacheChange.Action.ADD, name, -1, bytes(file), "png",
            "Add sprite " + file.getName() + " to " + name);
        workspace.projectActions.refreshMedia();
        workspace.showLibrary(Category.SPRITES, name);
    }

    private void addFile(Category category) {
        String noun = category.singular().toLowerCase();
        File file = choose("Add a " + noun + " file", (category == Category.SONGS) ? new String[]{"mid", "dat", "gz"}
            : new String[]{"dat", "gz", "mdl", "ob2"});
        byte[] data = (file == null) ? null : bytes(file);
        if (data == null) {
            return;
        }
        if (!confirm("Add " + file.getName() + "?", file.getName() + " (" + data.length + " bytes) as a new " + noun
            + ", under the next " + noun + " ID. The game sees it once it starts again after applying.",
            null, null, QUEUED, false, "Add " + noun)) {
            return;
        }
        Project.current().queue(kind(category), CacheChange.Action.ADD, null, -1, data, extension(file), "Add " + noun + " " + file.getName());
    }

    private void addInterface() {
        File file = choose("Add an exported interface", new String[]{"rsi"});
        if (file == null) {
            return;
        }
        InterfaceCodec.NewInterfaces read;
        try {
            read = InterfaceCodec.readAsNew(Files.readAllBytes(file.toPath()));
        } catch (IOException | IllegalArgumentException e) {
            workspace.showMessage("Could not add " + file.getName() + ": " + e.getMessage());
            return;
        }
        if (!confirm("Add " + file.getName() + " as a new interface?",
            file.getName() + ": " + read.ids().size() + " interfaces, given new IDs " + read.ids().values().stream().mapToInt(i -> i).min().orElse(0)
                + " to " + read.ids().values().stream().mapToInt(i -> i).max().orElse(0) + " (its top interface is " + read.root() + ").",
            null, null, "It joins the Project's interfaces: Undo can reverse it, and Apply to Cache writes it.", false,
            "Add interface " + read.root())) {
            return;
        }
        History.record("Add interface " + read.root(), List.copyOf(read.ids().values()), read::place);
        workspace.libraryPanel.interfacesChanged();
        Editor.open(read.root());
    }

    /* Files */

    private File choose(String title, String[] extensions) {
        JFileChooser chooser = new JFileChooser(Editor.lastDirectory);
        chooser.setDialogTitle(title);
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(String.join(", ", extensions), extensions));
        if (chooser.showOpenDialog(workspace.getWindow()) != JFileChooser.APPROVE_OPTION) {
            return null;
        }
        Editor.lastDirectory = chooser.getSelectedFile().getParent();
        return chooser.getSelectedFile();
    }

    private byte[] bytes(File file) {
        try {
            return Files.readAllBytes(file.toPath());
        } catch (IOException e) {
            workspace.showMessage("Could not read " + file.getName() + ".");
            return null;
        }
    }

    private BufferedImage picture(File file) {
        byte[] data = bytes(file);
        try {
            BufferedImage picture = (data == null) ? null : ImageIO.read(new ByteArrayInputStream(data));
            if (picture == null) {
                workspace.showMessage("Could not read " + file.getName() + " as a picture.");
            }
            return picture;
        } catch (IOException e) {
            workspace.showMessage("Could not read " + file.getName() + " as a picture.");
            return null;
        }
    }

    private static String extension(File file) {
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        return (dot < 0) ? "dat" : name.substring(dot + 1).toLowerCase();
    }

}
