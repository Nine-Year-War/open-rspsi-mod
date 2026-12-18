package rspsi.gui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.Timer;

import client.FileArchive;
import client.FileStore;
import client.IfType;
import rspsi.Document;
import rspsi.Editor;
import rspsi.History;
import rspsi.InterfaceCodec;
import rspsi.Interfaces;
import rspsi.Launcher;
import rspsi.Log;
import rspsi.Media;
import rspsi.Settings;
import rspsi.cache.CacheAssets;
import rspsi.cache.JagArchive;
import rspsi.cache.MediaArchive;
import rspsi.library.Library;
import rspsi.project.Apply;
import rspsi.project.Baseline;
import rspsi.project.Project;

/**
 * File menu actions for Projects: new, open, save, save as, Apply to Cache; and, from the Project
 * tab, reverting an interface to the cache and taking things out of the project. Heavy work
 * (opening a project, applying one) runs with a progress bar, the window frozen meanwhile.
 */
final class ProjectActions {

    /** How often a changed project is autosaved, in milliseconds. */
    private static final int AUTOSAVE_DELAY = 3 * 60 * 1000;

    private final Workspace workspace;

    ProjectActions(Workspace workspace) {
        this.workspace = workspace;
        Timer autosave = new Timer(AUTOSAVE_DELAY, e -> autosave());
        autosave.start();
    }

    /** The open tabs, to save with the project. */
    static List<Project.Tab> openTabs() {
        List<Project.Tab> tabs = new ArrayList<>();
        for (Document document : Editor.documents()) {
            tabs.add(new Project.Tab(document.root.id, document.region, document.keepShown, document.overlayID));
        }
        return tabs;
    }

    /**
     * Before the project is closed (a new one, another opened, the editor exited): if it has
     * unsaved changes, offers to save them. Returns false if the user cancels.
     */
    boolean confirmClose(String doing) {
        Project project = Project.current();
        if (!project.isDirty() || ((project.folder() == null) && project.isEmpty())) {
            return true;
        }
        Object[] options = {"Save", "Don't Save", "Cancel"};
        int choice = JOptionPane.showOptionDialog(workspace.getWindow(),
            "Save the changes to the project \"" + project.name() + "\" before " + doing + "?\n"
                + "Not saving keeps nothing of the project's work that is not in the cache.",
            "Unsaved Project", JOptionPane.YES_NO_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[0]);
        if (choice == 0) {
            return save();
        }
        return choice == 1;
    }

    /** File > New Project: a new untitled project, with the cache's interfaces. */
    void newProject() {
        if (!confirmClose("starting a new project")) {
            return;
        }
        switchTo(Project.untitled(), null);
    }

    /** File > Open Project: chooses a project folder. */
    void openProject() {
        JFileChooser chooser = new JFileChooser(Files.exists(Project.FOLDER) ? Project.FOLDER.toFile() : null);
        chooser.setDialogTitle("Open Project");
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (chooser.showOpenDialog(workspace.getWindow()) == JFileChooser.APPROVE_OPTION) {
            open(chooser.getSelectedFile().toPath());
        }
    }

    /** Opens a project from its folder. */
    void open(Path folder) {
        if (!confirmClose("opening another project")) {
            return;
        }
        Project project;
        try {
            project = Project.read(folder);
        } catch (IOException | RuntimeException e) {
            Log.error("Could not open the project " + folder, e);
            workspace.showMessage("Could not open the project " + folder + ":\n" + e.getMessage());
            return;
        }
        switchTo(project, folder);
    }

    /** Makes a project the open one: the cache's interfaces, with the project's in place over them. */
    private void switchTo(Project project, Path folder) {
        Editor.closeAll();
        History.clear();
        try {
            ProgressDialog.run(workspace.getWindow(), (folder == null) ? "Starting a new project" : "Opening " + project.name(), progress -> {
                progress.step("Putting back the cache's interfaces", 0, 3);
                Baseline.restoreAll();
                progress.step("Putting the project's interfaces in place", 1, 3);
                project.install();
                progress.step("Drawing the project's sprites", 2, 3);
                return null;
            });
        } catch (Exception e) {
            Log.error("Could not open the project", e);
            workspace.showMessage("Could not open the project:\n" + e.getMessage());
        }
        Project.setCurrent(project);
        refreshMedia();
        for (Project.Tab tab : project.tabs()) {
            if (Interfaces.get(tab.root()) != null) {
                Editor.open(tab.root());
                Document document = Editor.active();
                document.keepShown = tab.keepShown();
                document.overlayID = tab.overlay();
                document.region = tab.region();
                Editor.display();
            }
        }
        if (folder != null) {
            Settings.addRecentProject(folder);
        }
        workspace.libraryPanel.refresh();
        workspace.documentsChanged();
    }

    /** File > Save Project. Returns whether it was saved. */
    boolean save() {
        Project project = Project.current();
        if (project.folder() == null) {
            return saveAs();
        }
        try {
            project.save(openTabs());
            Settings.addRecentProject(project.folder());
            return true;
        } catch (IOException e) {
            Log.error("Could not save the project", e);
            workspace.showMessage("Could not save the project:\n" + e.getMessage());
            return false;
        }
    }

    /** File > Save Project As: a name, saved in the projects folder. Returns whether it was saved. */
    boolean saveAs() {
        Project project = Project.current();
        String name = JOptionPane.showInputDialog(workspace.getWindow(), "Save the project as:\n(it is kept in "
            + Project.FOLDER.toAbsolutePath() + ")", (project.folder() == null) ? "" : project.name());
        if ((name == null) || name.isBlank()) {
            return false;
        }
        name = name.trim();
        if (!name.matches("[A-Za-z0-9 _.-]+")) {
            workspace.showMessage("A project's name is letters, digits, spaces and _ . - only.");
            return false;
        }
        Path folder = Project.FOLDER.resolve(name);
        if (Files.exists(folder.resolve("project.json")) && !folder.equals(project.folder())
            && (workspace.confirm("There is already a project called \"" + name + "\". Replace it?", JOptionPane.YES_NO_OPTION)
            != JOptionPane.YES_OPTION)) {
            return false;
        }
        try {
            project.saveAs(folder, name, openTabs());
            Settings.addRecentProject(folder);
            return true;
        } catch (IOException e) {
            Log.error("Could not save the project", e);
            workspace.showMessage("Could not save the project:\n" + e.getMessage());
            return false;
        }
    }

    /** Autosaves a changed project into its history. */
    private void autosave() {
        try {
            Project.current().autosave(openTabs());
        } catch (IOException e) {
            Log.warn("Could not autosave the project", e);
        }
    }

    /**
     * File > Apply Project to Cache: shows everything that will change, then (confirmed) backs it
     * up and writes it, with a progress bar.
     */
    void apply() {
        Project project = Project.current();
        Apply.Summary summary = Apply.summarize(project);
        if (summary.isEmpty()) {
            workspace.showMessage("The project has nothing the cache does not already have.");
            return;
        }
        List<String> lines = summary.lines();
        if (!workspace.libraryPanel.cacheActions.confirm("Apply the project to the cache?",
            lines.size() + ((lines.size() == 1) ? " change" : " changes") + " from \"" + project.name() + "\" will be written into the cache.",
            lines, "What changes", "<b>This writes to the cache.</b> Undo cannot reverse it; every archive and file it changes is "
                + "copied to the Saves folder first.", true, "Apply " + lines.size() + ((lines.size() == 1) ? " change" : " changes"))) {
            return;
        }
        Apply.Result result;
        try {
            result = ProgressDialog.run(workspace.getWindow(), "Applying to the cache",
                progress -> Apply.apply(project, workspace.filestores, progress::step));
        } catch (Exception e) {
            Log.error("Could not apply the project to the cache", e);
            workspace.showMessage("Could not apply the project to the cache:\n" + e.getMessage()
                + "\nWhat it changed before then can be put back from the Saves folder.");
            return;
        }
        // The cache is what the editor draws from now.
        try {
            Library.mediaOverlay = null;
            Media.cacheArchiveChanged(new FileArchive(CacheAssets.read(workspace.filestores[0], CacheAssets.MEDIA_ARCHIVE)));
        } catch (IOException e) {
            Log.error("Could not read the media archive", e);
        }
        Editor.markAllSaved();
        workspace.libraryPanel.refresh();
        workspace.updateInterfaces();
        String done = "Applied " + result.written() + ((result.written() == 1) ? " change" : " changes") + " to the cache."
            + ((result.approximated() > 0) ? "\n" + result.approximated() + " sprite pixels use the nearest colour their group had room for." : "");
        if (result.needsRestart()) {
            if (workspace.confirm(done + "\n\nModels, songs and maps that changed load when the game starts again. Restart now?",
                JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION && confirmClose("restarting")) {
                if (!Launcher.restart()) {
                    workspace.showMessage("Could not restart RSPSi. See the console for details.");
                }
            }
        } else {
            workspace.showMessage(done);
        }
    }

    /** Puts a project interface back as the cache has it (a new one is removed). */
    void revert(int top) {
        Baseline.State state = Baseline.state(top);
        if (state == Baseline.State.UNCHANGED) {
            return;
        }
        if (workspace.confirm((state == Baseline.State.NEW)
            ? "Interface " + top + " is not in the cache: reverting removes it. (Undo can bring it back.)"
            : "Put interface " + top + " back as the cache has it? (Undo can reverse this.)", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        Baseline.revert(top);
        if (state == Baseline.State.NEW) {
            Project.current().removeInterface(top);
        }
        Editor.resync();
        workspace.documentsChanged();
        workspace.libraryPanel.interfacesChanged();
    }

    /** Takes an interface out of the project (reverting its changes, if it has any). */
    void removeInterface(int top) {
        Baseline.State state = Baseline.state(top);
        if (state != Baseline.State.UNCHANGED) {
            if (workspace.confirm("Interface " + top + " has changes the cache does not. Taking it out of the project reverts them. "
                + "(Undo can bring them back.)", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) {
                return;
            }
            Baseline.revert(top);
        }
        for (Document document : List.copyOf(Editor.documents())) {
            if ((document.root.id == top) || (document.root.parentID == top)) {
                Editor.close(document);
            }
        }
        Project.current().removeInterface(top);
        Editor.resync();
        workspace.documentsChanged();
    }

    /** Adds an interface to the project as a copy, with new IDs, and opens it. */
    void addCopy(int top) {
        IfType iface = Interfaces.get(top);
        if (iface == null) {
            return;
        }
        InterfaceCodec.NewInterfaces copy;
        try {
            byte[] data;
            synchronized (Interfaces.LOCK) {
                data = InterfaceCodec.exportBytes(new IfType[]{iface});
            }
            copy = InterfaceCodec.readAsNew(data);
        } catch (IllegalArgumentException e) {
            workspace.showMessage("Could not copy interface " + top + ": " + e.getMessage());
            return;
        }
        History.record("Copy interface " + top + " as " + copy.root(), List.copyOf(copy.ids().values()), copy::place);
        Project.current().addCopy(copy.root(), top);
        workspace.libraryPanel.interfacesChanged();
        Editor.open(copy.root());
    }

    /**
     * Draws with the project's sprite changes made (or the cache's sprites, if it has none), in
     * the Scene and the Library.
     */
    void refreshMedia() {
        Project project = Project.current();
        FileStore archives = workspace.filestores[0];
        if (archives == null) {
            return;
        }
        try {
            byte[] raw = CacheAssets.read(archives, CacheAssets.MEDIA_ARCHIVE);
            byte[] drawn = raw;
            if (project.changesSprites()) {
                JagArchive archive = JagArchive.read(raw);
                MediaArchive media = MediaArchive.decode(archive);
                project.applySprites(media, archive);
                media.encodeInto(archive);
                drawn = archive.write();
            }
            Library.mediaOverlay = project.changesSprites() ? drawn : null;
            Media.cacheArchiveChanged(new FileArchive(drawn));
        } catch (IOException | RuntimeException e) {
            Log.error("Could not draw the project's sprites", e);
            workspace.showMessage("Could not use the project's sprites: " + e.getMessage());
        }
        Library.refresh(rspsi.library.Category.SPRITES);
        workspace.libraryPanel.refresh();
        workspace.updateInterfaces();
    }

}
