package rspsi.gui.action;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javax.swing.JOptionPane;

import com.jagex.cache.Archive;

import client.FileArchive;
import client.FileStore;
import client.IfType;
import rspsi.Backups;
import rspsi.Editor;
import rspsi.History;
import rspsi.InterfaceCodec;
import rspsi.Interfaces;
import rspsi.Log;
import rspsi.Selected;
import rspsi.gui.FileChooser;
import rspsi.gui.Workspace;

/**
 * The File menu, and Interface > Export Selected: creating, loading and saving interfaces.
 */
public class FileActions {

    /** The cache's interface archive: archive 3 of its first store. */
    private static final int INTERFACE_ARCHIVE = 3;

    private final Workspace workspace;

    public FileActions(Workspace workspace) {
        this.workspace = workspace;
    }

    /** File > New: creates an empty screen-sized container and opens it. */
    public void newInterface() {
        while (true) {
            String[] input = workspace.promptForNumbers("New Interface",
                new String[]{"New ID: (Next free interface: " + Interfaces.nextFreeId() + ")"}, Workspace.INTEGER);
            if (input == null) {
                return;
            }

            int id = Integer.parseInt(input[0]);
            if (!Interfaces.isId(id)) {
                workspace.showMessage("The ID must be from 0 to " + Interfaces.maxId() + ".");
                continue;
            }

            if (Interfaces.get(id) != null) {
                int option = workspace.confirm("Interface is in use, are you sure you want to use this ID?", JOptionPane.YES_NO_CANCEL_OPTION);
                if ((option == JOptionPane.CANCEL_OPTION) || (option == JOptionPane.CLOSED_OPTION)) {
                    return;
                }
                if (option == JOptionPane.NO_OPTION) {
                    continue;
                }
            }

            int newId = id;
            History.record("New interface " + id, List.of(id), () -> Interfaces.container(newId, 512, 334));
            Editor.open(id);
            return;
        }
    }

    /** File > Load > From Cache: opens an interface (or the parent of one that is not a parent). */
    public void loadFromCache() {
        String[] input = workspace.promptForNumbers("Load From Cache", new String[]{"Interface ID:"}, Workspace.INTEGER);
        if (input == null) {
            return;
        }

        int id = Integer.parseInt(input[0]);
        IfType iface = Interfaces.get(id);
        if (iface == null) {
            workspace.showMessage("There is no interface " + id + ".");
        } else if (iface.type != IfType.TYPE_PARENT) {
            workspace.showMessage("Must load a parent/container.\nLoaded parent of " + id + ".");
            Editor.open(iface.parentID);
        } else {
            Editor.open(id);
        }
    }

    /** File > Load > From Cache File: replaces every interface with those in an interface data file. */
    public void loadDataFile() {
        FileChooser.open(workspace.getWindow(), "Open File...", Editor.lastDirectory, FileChooser.Kind.INTERFACE_DATA, file -> {
            try {
                // Only once the file has been read do the loaded interfaces go.
                InterfaceCodec.decodeAll(Files.readAllBytes(file.toPath()));
            } catch (IOException | IllegalArgumentException e) {
                Log.error("Could not load " + file, e);
                workspace.showMessage("Could not load " + file + ":\n" + e.getMessage());
                return;
            }
            // Every interface was replaced: nothing open or undoable refers to the new ones.
            History.clear();
            Editor.closeAll();
            rememberDirectory(file);
        });
    }

    /** File > Load > Import: adds the interfaces in an exported interface file, and opens it. */
    public void importFile() {
        FileChooser.open(workspace.getWindow(), "Import Interface...", Editor.lastDirectory, FileChooser.Kind.EXPORTED_INTERFACE, file -> {
            int id;
            try {
                byte[] data = Files.readAllBytes(file.toPath());
                int[] opened = new int[1];
                History.record("Import " + file.getName(), null, () -> opened[0] = InterfaceCodec.importFile(data));
                id = opened[0];
            } catch (IOException | IllegalArgumentException e) {
                Log.error("Could not import " + file, e);
                workspace.showMessage("Could not import " + file + ":\n" + e.getMessage());
                return;
            }
            if (Interfaces.get(id) != null) {
                Editor.open(id);
            }
            rememberDirectory(file);
        });
    }

    /**
     * File > Save > To Cache: writes every interface into the cache's interface archive, after
     * backing up the interfaces the cache holds now to the Saves folder.
     */
    public void saveToCache() {
        if (Editor.topParent() == null) {
            workspace.showMessage("Nothing Loaded.");
            return;
        }
        int option = workspace.confirm("Write every interface into the cache?\n"
            + "The cache's current interfaces are backed up to the Saves folder first.", JOptionPane.YES_NO_OPTION);
        if (option != JOptionPane.YES_OPTION) {
            return;
        }

        try {
            FileStore archives = workspace.filestores[0];
            if (archives == null) {
                throw new IOException("The cache is not open");
            }
            byte[] current = archives.read(INTERFACE_ARCHIVE);
            if (current == null) {
                throw new IOException("The cache has no interface archive");
            }

            Path backup = Backups.timestamped("_cache_interfaces_backup.dat");
            Files.createDirectories(backup.getParent());
            Files.write(backup, new FileArchive(current).read("data"));

            Archive archive = new Archive(current);
            archive.updateEntry("data", InterfaceCodec.encodeAll());
            byte[] packed = archive.recompile();
            // As FileStore.write does: overwrite in place, or else append it as a new chain.
            if (!archives.write(packed, INTERFACE_ARCHIVE, packed.length, true)
                && !archives.write(packed, INTERFACE_ARCHIVE, packed.length, false)) {
                throw new IOException("Could not write the interface archive to the cache");
            }
            Editor.markAllSaved();
            workspace.showMessage("Saved to the cache. The previous interfaces are in " + backup + ".");
        } catch (IOException | RuntimeException e) {
            Log.error("Could not save to the cache", e);
            workspace.showMessage("Could not save to the cache:\n" + e.getMessage());
        }
    }

    /** File > Save > To Cache File: writes every interface to an interface data file. */
    public void saveDataFile() {
        if (Editor.topParent() == null) {
            workspace.showMessage("Nothing Loaded.");
            return;
        }

        FileChooser.save(workspace.getWindow(), "Save File...", Editor.lastDirectory, FileChooser.Kind.INTERFACE_DATA, chosen -> {
            File file = withExtension(chosen, ".dat");
            try {
                InterfaceCodec.writeAll(file.toPath());
                Editor.markAllSaved();
                rememberDirectory(chosen);
            } catch (IOException | RuntimeException e) {
                Log.error("Could not save " + file, e);
                workspace.showMessage("Could not save " + file + ":\n" + e.getMessage());
            }
        });
    }

    /**
     * File > Save > Export (the open interface), or Interface > Export Selected (the selected
     * objects): writes them to an exported interface file.
     */
    public void export(boolean selectionOnly) {
        if (Editor.topParent() == null) {
            workspace.showMessage("Nothing Loaded.");
            return;
        }

        IfType[] roots = selectionOnly ? selectedComponents() : new IfType[]{Editor.topParent()};
        FileChooser.save(workspace.getWindow(), "Export Interface...", Editor.lastDirectory, FileChooser.Kind.EXPORTED_INTERFACE, chosen -> {
            File file = withExtension(chosen, ".rsi");
            try {
                InterfaceCodec.export(file.toPath(), roots);
                rememberDirectory(chosen);
            } catch (IOException | RuntimeException e) {
                Log.error("Could not export " + file, e);
                workspace.showMessage("Could not export " + file + ":\n" + e.getMessage());
            }
        });
    }

    /** File > Exit. */
    public void exit() {
        int option = workspace.confirm("Are you sure you want to exit?\nAll unsaved editing will be lost.", JOptionPane.YES_NO_CANCEL_OPTION);
        if (option == JOptionPane.YES_OPTION) {
            System.exit(0);
        }
    }

    private static IfType[] selectedComponents() {
        List<Selected> selection = Editor.selection();
        IfType[] components = new IfType[selection.size()];
        for (int i = 0; i < components.length; i++) {
            components[i] = selection.get(i).component();
        }
        return components;
    }

    private static File withExtension(File file, String extension) {
        return file.getName().toLowerCase().endsWith(extension) ? file : new File(file.getPath() + extension);
    }

    private static void rememberDirectory(File file) {
        if (file.getParentFile() != null) {
            Editor.lastDirectory = file.getParentFile().getAbsolutePath();
        }
    }

}
