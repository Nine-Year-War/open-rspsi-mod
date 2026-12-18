package rspsi.gui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.image.BufferedImage;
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

import client.FileArchive;
import client.FileStore;
import rspsi.Editor;
import rspsi.History;
import rspsi.InterfaceCodec;
import rspsi.Interfaces;
import rspsi.Log;
import rspsi.Media;
import rspsi.cache.CacheAssets;
import rspsi.cache.MediaArchive;
import rspsi.library.Asset;
import rspsi.library.Category;
import rspsi.library.Definitions;
import rspsi.library.Library;

/**
 * The Library's right-click actions that add things to the cache or take them out, each behind a
 * warning and confirmation that says what will change, what uses it, that it cannot be undone
 * (for the cache's own files) and where the backup goes, with Cancel as the default.
 * <ul>
 * <li>Sprites: add a PNG as the next sprite of a group (or a new group); remove a sprite.</li>
 * <li>Models: add a model file under the next ID; remove a model.</li>
 * <li>Interfaces: add an exported interface (.rsi) under new IDs; delete one. These change the
 * editor's interfaces, as any edit does (Undo works), and reach the cache with Save > To Cache.</li>
 * </ul>
 * Other kinds are numbered by their place in their archive, so removing one would renumber the
 * rest; they are not offered.
 */
final class CacheActions {

    private final Workspace workspace;

    CacheActions(Workspace workspace) {
        this.workspace = workspace;
    }

    /** Whether something can be removed (or deleted, for an interface). */
    static boolean canRemove(Asset asset) {
        return switch (asset.category()) {
            case SPRITES, MODELS, INTERFACES -> true;
            default -> false;
        };
    }

    /** Whether things can be added to a category. */
    static boolean canAdd(Category category) {
        return (category == Category.SPRITES) || (category == Category.MODELS) || (category == Category.INTERFACES);
    }

    /** Why something cannot be removed, for the menu. */
    static String whyNot(Category category) {
        return category.label + " are numbered by their place in the cache: removing one would renumber the rest";
    }

    /* Confirming */

    /**
     * The warning and confirmation: what changes, what uses it, what cannot be undone and where
     * the backup goes. Returns whether the user chose the action (Cancel is the default).
     */
    boolean confirm(String title, String what, List<String> uses, String usesNote, boolean cache, String backup, String action) {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        JLabel heading = new JLabel("<html><b>" + escape(title) + "</b></html>");
        panel.add(left(heading));
        panel.add(Box.createVerticalStrut(8));
        panel.add(left(new JLabel("<html>" + escape(what) + "</html>")));
        panel.add(Box.createVerticalStrut(8));
        if (uses != null) {
            panel.add(left(new JLabel(uses.isEmpty() ? "Nothing the editor can see uses it."
                : "<html>Used in " + uses.size() + ((uses.size() == 1) ? " place" : " places")
                + ((usesNote == null) ? "" : ". " + escape(usesNote)) + ":</html>")));
            if (!uses.isEmpty()) {
                JList<String> list = new JList<>(uses.toArray(new String[0]));
                JScrollPane scroll = new JScrollPane(list);
                scroll.setPreferredSize(new Dimension(520, Math.min(160, 20 + (uses.size() * 18))));
                scroll.setAlignmentX(0);
                panel.add(scroll);
            }
            panel.add(Box.createVerticalStrut(8));
        }
        JLabel warning = new JLabel("<html>" + (cache
            ? "<b>This writes to the cache now.</b> It is not part of a Project, so Undo cannot reverse it."
            : "This changes the editor's interfaces: Undo can reverse it, and it reaches the cache when you use Save &gt; To Cache.")
            + "</html>");
        warning.setForeground(cache ? new Color(0xb00020) : warning.getForeground());
        panel.add(left(warning));
        if (backup != null) {
            panel.add(Box.createVerticalStrut(4));
            panel.add(left(new JLabel("<html>" + escape(backup) + "</html>")));
        }
        panel.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        Object[] options = {action, "Cancel"};
        int choice = JOptionPane.showOptionDialog(workspace.getWindow(), panel, title, JOptionPane.DEFAULT_OPTION,
            JOptionPane.WARNING_MESSAGE, null, options, options[1]);
        return choice == 0;
    }

    private static JLabel left(JLabel label) {
        label.setAlignmentX(0);
        return label;
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /* Removing */

    /** Asks, then removes something (or deletes an interface). */
    void remove(Asset asset) {
        switch (asset.category()) {
            case SPRITES -> removeSprite(asset);
            case MODELS -> removeModel(asset);
            case INTERFACES -> deleteInterface(asset);
            default -> workspace.showMessage(whyNot(asset.category()) + ".");
        }
    }

    private void removeSprite(Asset sprite) {
        MediaArchive.Group group = Library.group(sprite);
        if ((group == null) || (sprite.id() >= group.sprites.size())) {
            workspace.showMessage("The cache has no sprite " + sprite.group() + "," + sprite.id() + ".");
            return;
        }
        int later = group.sprites.size() - sprite.id() - 1;
        List<String> uses = uses(sprite);
        String note = (later > 0) ? "The " + later + ((later == 1) ? " sprite" : " sprites") + " after it in "
            + group.label() + " move down one index, so what uses them would show the wrong sprite"
            : null;
        if ((later > 0) && (group.name != null)) {
            for (int i = sprite.id() + 1; i < group.sprites.size(); i++) {
                for (String use : uses(new Asset(Category.SPRITES, i, group.label(), "", ""))) {
                    uses.add("(" + group.label() + "," + i + ") " + use);
                }
            }
        }
        boolean last = group.sprites.size() == 1;
        if (!confirm("Remove sprite " + group.label() + "," + sprite.id() + " from the cache?",
            "Sprite " + group.label() + "," + sprite.id() + " (" + group.sprites.get(sprite.id()).width + " x "
                + group.sprites.get(sprite.id()).height + "), in the cache's media archive."
                + (last ? " It is the only sprite in its group, so the group goes too." : ""),
            uses, note, true, "The media archive is copied to the Saves folder first.",
            "Remove sprite " + group.label() + "," + sprite.id())) {
            return;
        }
        writeCache(() -> CacheAssets.removeSprite(store(0), group.hash, sprite.id()), Category.SPRITES,
            "Removed sprite " + group.label() + "," + sprite.id() + ".");
    }

    private void removeModel(Asset model) {
        List<String> uses = uses(model);
        if (!confirm("Remove model " + model.id() + " from the cache?",
            "Model " + model.id() + ", in the cache's model store. Its ID stays taken (others keep theirs).",
            uses, (uses.isEmpty() ? null : "They would show nothing where it was"), true,
            "The model and the version list are copied to the Saves folder first.", "Remove model " + model.id())) {
            return;
        }
        writeCache(() -> CacheAssets.removeModel(store(0), store(1), model.id()), Category.MODELS,
            "Removed model " + model.id() + ". The game sees it gone when it starts again (Refresh).");
    }

    private void deleteInterface(Asset asset) {
        int top = asset.id();
        List<Integer> ids = Interfaces.deletable(top);
        List<String> uses = uses(asset);
        if (!confirm("Delete interface " + asset.title().replace("Interface ", "") + "?",
            "Interface " + top + " and " + (ids.size() - 1) + " components inside it (not counting any other interfaces use too).",
            uses, uses.isEmpty() ? null : "They would lose it", false, null, "Delete interface " + top)) {
            return;
        }
        History.record("Delete interface " + top, ids, () -> {
            synchronized (Interfaces.LOCK) {
                for (int id : ids) {
                    client.IfType.instances[id] = null;
                }
            }
        });
        Editor.resync();
        workspace.documentsChanged();
        workspace.libraryPanel.interfacesChanged();
    }

    /** Where something is used, as text (read now, for the confirmation). */
    private static List<String> uses(Asset asset) {
        try {
            CompletableFuture<Definitions.Description> description = Definitions.describe(asset);
            // Item, NPC, object and model uses are read on the game thread: wait a little for them.
            Definitions.Description done = description.get(10, java.util.concurrent.TimeUnit.SECONDS);
            List<String> uses = new ArrayList<>();
            done.uses().forEach(use -> uses.add(use.text()));
            return uses;
        } catch (Exception e) {
            Log.warn("Could not find where " + asset.title() + " is used", e);
            return new ArrayList<>(List.of("(could not find out)"));
        }
    }

    /* Adding */

    /** Asks for a file, then adds it to a category. */
    void add(Category category, Asset near) {
        switch (category) {
            case SPRITES -> addSprite(near);
            case MODELS -> addModel();
            case INTERFACES -> addInterface();
            default -> workspace.showMessage("Adding " + category.label.toLowerCase() + " is not supported.");
        }
    }

    private void addSprite(Asset near) {
        File file = choose("Add a sprite from a picture", new String[]{"png", "gif", "jpg"});
        if (file == null) {
            return;
        }
        BufferedImage picture;
        try {
            picture = ImageIO.read(file);
        } catch (IOException e) {
            picture = null;
        }
        if (picture == null) {
            workspace.showMessage("Could not read " + file.getName() + " as a picture.");
            return;
        }
        // Which group: the one right-clicked, or another, or a new one.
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
        ask.add(new JLabel("<html>Add " + file.getName() + " (" + picture.getWidth() + " x " + picture.getHeight()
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
            : file.getName() + " as " + name + "," + existing.sprites.size() + ", after the group's "
                + existing.sprites.size() + " sprites. Its colours join the group's palette (" + (existing.palette.length - 1)
                + " of " + CacheAssets.MAX_COLOURS + " used); any that do not fit are drawn with the nearest there.";
        BufferedImage chosen = picture;
        if (!confirm("Add " + file.getName() + " to the cache?", what, null, null, true,
            "The media archive is copied to the Saves folder first.", "Add sprite to " + name)) {
            return;
        }
        CacheAssets.AddedSprite[] added = new CacheAssets.AddedSprite[1];
        Library.learnSpriteName(name);
        writeCache(() -> added[0] = CacheAssets.addSprite(store(0), name, chosen), Category.SPRITES, null);
        if (added[0] != null) {
            workspace.showMessage("Added " + added[0].group() + "," + added[0].index() + "."
                + ((added[0].approximated() > 0) ? "\n" + added[0].approximated() + " pixels use the nearest colour the group had room for." : ""));
            workspace.showLibrary(Category.SPRITES, added[0].group());
        }
    }

    private void addModel() {
        File file = choose("Add a model file", new String[]{"dat", "gz", "mdl", "ob2"});
        if (file == null) {
            return;
        }
        byte[] data;
        try {
            data = Files.readAllBytes(file.toPath());
        } catch (IOException e) {
            workspace.showMessage("Could not read " + file.getName() + ".");
            return;
        }
        if (!confirm("Add " + file.getName() + " to the cache?",
            file.getName() + " (" + data.length + " bytes) as a new model, under the next model ID, with its entry in the version list.",
            null, null, true, "The version list is copied to the Saves folder first.", "Add model")) {
            return;
        }
        int[] id = {-1};
        writeCache(() -> id[0] = CacheAssets.addModel(store(0), store(1), data), Category.MODELS, null);
        if (id[0] >= 0) {
            workspace.showMessage("Added model " + id[0] + ". The game can show it once it starts again (Refresh).");
        }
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
            null, null, false, null, "Add interface " + read.root())) {
            return;
        }
        History.record("Add interface " + read.root(), List.copyOf(read.ids().values()), read::place);
        workspace.libraryPanel.interfacesChanged();
        Editor.open(read.root());
    }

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

    /* Writing */

    private interface CacheWrite {
        void run() throws IOException;
    }

    /** Writes to the cache (on the game thread, which also reads it), then refreshes what shows it. */
    private void writeCache(CacheWrite write, Category category, String done) {
        try {
            rspsi.library.GameThread.submit(() -> {
                write.run();
                return null;
            }).get(30, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception e) {
            Throwable cause = (e.getCause() != null) ? e.getCause() : e;
            Log.error("Could not change the cache", cause);
            workspace.showMessage("Could not change the cache: " + cause.getMessage());
            return;
        }
        if (category == Category.SPRITES) {
            try {
                Media.cacheArchiveChanged(new FileArchive(CacheAssets.read(store(0), CacheAssets.MEDIA_ARCHIVE)));
            } catch (IOException e) {
                Log.error("Could not read the new media archive", e);
            }
            workspace.updateInterfaces();
        }
        Library.refresh(category);
        workspace.libraryPanel.refresh();
        if (done != null) {
            workspace.showMessage(done);
        }
    }

    private FileStore store(int index) throws IOException {
        FileStore store = workspace.filestores[index];
        if (store == null) {
            throw new IOException("The cache is not open");
        }
        return store;
    }

}
