package rspsi.gui;

import java.awt.Toolkit;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.function.Consumer;

import javax.swing.ButtonGroup;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.KeyStroke;

import rspsi.Backups;
import rspsi.Editor;
import rspsi.History;
import rspsi.Layers;
import rspsi.scene.Tool;
import rspsi.gui.action.EditActions;
import rspsi.gui.action.FileActions;
import rspsi.gui.action.InterfaceActions;
import rspsi.gui.action.ViewActions;

/**
 * The editor's menu bar: File, Edit, View, Interface, Tools and Help.
 *
 * <p>Shortcuts are shown here, but handled by {@link Shortcuts} (they must work while the game
 * screen, which is not a Swing component, has the keyboard).
 */
public class EditorMenuBar extends JMenuBar {

    private static final String HELP_TEXT = "RSPSi [BETA]!"
        + "\n"
        + "\nThis is the first release for the interface editor"
        + "\ncreated by Benjamin Rea of Rune-Server.org."
        + "\n"
        + "\nIf you need help with the program, please post on"
        + "\nthe release thread. Hopefully somebody will help."
        + "\n"
        + "\nPlease note that this IS a beta of the editor, and"
        + "\ntherefore not all features may work properly or some"
        + "\nmay be missing comepletely!"
        + "\n"
        + "\nIf you find a bug (which nobody else hase mentioned),"
        + "\nplease report it on the program thread - along with"
        + "\nyour personal thoughts of it, and any suggestions"
        + "\n that you may have."
        + "\n"
        + "\nThanks for using RSPSi ;)";

    /** The platform's shortcut modifier: Command on macOS, Control elsewhere. */
    static final int MENU_MASK = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();

    public final FileActions fileActions;
    public final EditActions editActions;
    public final ViewActions viewActions;
    public final InterfaceActions interfaceActions;

    /** View > Reference. */
    public final JCheckBoxMenuItem referenceItem = new JCheckBoxMenuItem("Reference");

    private final Workspace workspace;
    private final JMenuItem undoItem = new JMenuItem("Undo");
    private final JMenuItem redoItem = new JMenuItem("Redo");
    private final JRadioButtonMenuItem[] zoomItems = new JRadioButtonMenuItem[3];
    private final JCheckBoxMenuItem previewItem = new JCheckBoxMenuItem("Preview");
    private final JCheckBoxMenuItem snapItem = new JCheckBoxMenuItem("Snap");
    private final java.util.Map<Tool, JRadioButtonMenuItem> toolItems = new java.util.EnumMap<>(Tool.class);
    private JMenuItem pasteItem;

    public EditorMenuBar(Workspace workspace) {
        this.workspace = workspace;
        fileActions = new FileActions(workspace);
        editActions = new EditActions(workspace);
        viewActions = new ViewActions(workspace);
        interfaceActions = new InterfaceActions(workspace);

        add(fileMenu());
        add(editMenu());
        add(viewMenu());
        add(interfaceMenu());
        add(toolsMenu());

        JMenu help = new JMenu("Help");
        item(help, "Help", () -> workspace.showMessage(HELP_TEXT));
        add(help);

        sync();
    }

    /** Matches Undo/Redo (and their names), the zoom and Preview to the editor. */
    public void sync() {
        String undoName = History.undoName();
        String redoName = History.redoName();
        undoItem.setText((undoName == null) ? "Undo" : "Undo " + undoName);
        redoItem.setText((redoName == null) ? "Redo" : "Redo " + redoName);
        undoItem.setEnabled(undoName != null);
        redoItem.setEnabled(redoName != null);
        zoomItems[workspace.getZoom() - 1].setSelected(true);
        previewItem.setSelected(workspace.isPreview());
        if (toolItems.containsKey(workspace.getTool())) {
            toolItems.get(workspace.getTool()).setSelected(true);
        }
        snapItem.setSelected(workspace.isSnap());
        if (pasteItem != null) {
            pasteItem.setEnabled(Layers.canPaste());
        }
    }

    private JMenu fileMenu() {
        JMenu file = new JMenu("File");
        // Projects: the work in progress, kept apart from the cache until it is applied.
        item(file, "New Project", () -> workspace.projectActions.newProject());
        item(file, "Open Project...", () -> workspace.projectActions.openProject());
        JMenu recent = new JMenu("Open Recent Project");
        recent.addMenuListener(new javax.swing.event.MenuListener() {
            @Override
            public void menuSelected(javax.swing.event.MenuEvent e) {
                recent.removeAll();
                for (java.nio.file.Path folder : rspsi.Settings.recentProjects()) {
                    item(recent, folder.getFileName() + "  (" + folder.getParent() + ")", () -> workspace.projectActions.open(folder));
                }
                if (recent.getItemCount() == 0) {
                    JMenuItem none = new JMenuItem("None yet");
                    none.setEnabled(false);
                    recent.add(none);
                }
            }

            @Override
            public void menuDeselected(javax.swing.event.MenuEvent e) {
            }

            @Override
            public void menuCanceled(javax.swing.event.MenuEvent e) {
            }
        });
        file.add(recent);
        shortcut(item(file, "Save Project", () -> workspace.projectActions.save()), KeyEvent.VK_S);
        item(file, "Save Project As...", () -> workspace.projectActions.saveAs())
            .setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_S, MENU_MASK | InputEvent.SHIFT_DOWN_MASK));
        item(file, "Apply Project to Cache...", () -> workspace.projectActions.apply());
        file.addSeparator();

        // Interfaces.
        item(file, "New Interface...", fileActions::newInterface);
        shortcut(item(file, "Open Interface...", fileActions::loadFromCache), KeyEvent.VK_O);
        JMenu files = new JMenu("Interface Files");
        item(files, "Load All from a Cache File (.dat)...", fileActions::loadDataFile);
        item(files, "Import (.rsi)...", fileActions::importFile);
        files.addSeparator();
        item(files, "Save All to a Cache File (.dat)...", fileActions::saveDataFile);
        item(files, "Export (.rsi)...", () -> fileActions.export(false));
        file.add(files);

        file.addSeparator();
        JMenuItem close = item(file, "Close", () -> {
            if (Editor.active() != null) {
                Editor.close(Editor.active());
            }
        });
        close.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_W, MENU_MASK));
        item(file, "Exit", fileActions::exit);
        return file;
    }

    private JMenu editMenu() {
        JMenu edit = new JMenu("Edit");
        undoItem.addActionListener(e -> History.undo());
        undoItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_Z, MENU_MASK));
        redoItem.addActionListener(e -> History.redo());
        redoItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_Z, MENU_MASK | InputEvent.SHIFT_DOWN_MASK));
        edit.add(undoItem);
        edit.add(redoItem);
        edit.addSeparator();

        shortcut(item(edit, "Cut", editActions::cut), KeyEvent.VK_X);
        shortcut(item(edit, "Copy", editActions::copy), KeyEvent.VK_C);
        pasteItem = item(edit, "Paste", editActions::paste);
        shortcut(pasteItem, KeyEvent.VK_V);
        shortcut(item(edit, "Duplicate", editActions::duplicateLayers), KeyEvent.VK_D);
        // No accelerator: Delete must not reach the layers while typing or in the Inspector.
        item(edit, "Delete Layer  (Delete / Backspace)", editActions::delete);
        item(edit, "Delete Component...  (Shift+Delete)", editActions::deleteComponents);
        shortcut(item(edit, "Select All", editActions::selectAll), KeyEvent.VK_A);
        edit.addSeparator();

        item(edit, "Move", editActions::move);
        item(edit, "Resize", editActions::resize);
        item(edit, "Cache Editor", editActions::openCacheEditor);
        edit.addSeparator();

        JMenu set = new JMenu("Set");
        item(set, "Bounds()", editActions::fitBounds);
        item(set, "Font", editActions::setFont);
        item(set, "Color", editActions::setColor);
        edit.add(set);

        JMenu layer = new JMenu("Layer");
        item(layer, "Move To Top", editActions::moveToTop);
        item(layer, "Move To...", editActions::moveTo);
        item(layer, "Move To Bottom", editActions::moveToBottom);
        layer.addSeparator();
        item(layer, "Duplicate As...", editActions::duplicateAs);
        edit.add(layer);
        edit.addSeparator();

        JMenuItem find = item(edit, "Find Layer", () -> workspace.hierarchy.focusSearch());
        find.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_F, MENU_MASK));
        item(edit, "Deselect (Esc)", workspace::deselect);
        return edit;
    }

    private JMenu viewMenu() {
        JMenu view = new JMenu("View");
        previewItem.addActionListener(e -> workspace.setPreview(previewItem.isSelected()));
        previewItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_P, MENU_MASK));
        view.add(previewItem);
        view.addSeparator();
        referenceItem.addActionListener(e -> viewActions.toggleReference(referenceItem.isSelected()));
        view.add(referenceItem);
        checkBox(view, "Outline", Editor.outline, viewActions::setOutline);
        checkBox(view, "    - Shaded", Editor.shaded, viewActions::setShaded);
        view.addSeparator();
        item(view, "Set Reference", viewActions::chooseReference);
        item(view, "Set Region", viewActions::chooseRegion);
        view.addSeparator();

        JMenu zoom = new JMenu("Zoom");
        ButtonGroup group = new ButtonGroup();
        for (int level = 1; level <= zoomItems.length; level++) {
            int chosen = level;
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(level + "x");
            item.addActionListener(e -> workspace.setZoom(chosen));
            item.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_0 + level, MENU_MASK));
            group.add(item);
            zoom.add(item);
            zoomItems[level - 1] = item;
        }
        view.add(zoom);
        return view;
    }

    private JMenu interfaceMenu() {
        JMenu iface = new JMenu("Interface");
        JMenu insert = new JMenu("Insert");
        item(insert, "Existing Object", interfaceActions::insertExisting);
        item(insert, "New Object", interfaceActions::insertNew);
        iface.add(insert);
        JMenu align = new JMenu("Align");
        for (Layers.Align how : Layers.Align.values()) {
            item(align, how.label.substring("Align ".length()), () -> editActions.align(how)).setIcon(Icons.align(how));
            if (how == Layers.Align.RIGHT) {
                align.addSeparator();
            }
        }
        align.addSeparator();
        item(align, "Distribute Horizontally", () -> editActions.distribute(true)).setIcon(Icons.distribute(true));
        item(align, "Distribute Vertically", () -> editActions.distribute(false)).setIcon(Icons.distribute(false));
        iface.add(align);
        iface.addSeparator();
        item(iface, "Fix IDs()", interfaceActions::fixIds);
        iface.addSeparator();
        item(iface, "Export Selected", () -> fileActions.export(true));
        return iface;
    }

    private JMenu toolsMenu() {
        JMenu tools = new JMenu("Tools");
        ButtonGroup group = new ButtonGroup();
        for (Tool tool : Tool.values()) {
            // The keys are shown, not made accelerators: a letter must still type in text fields.
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(tool.label + "    " + tool.keyName());
            item.setToolTipText(tool.help);
            item.addActionListener(e -> workspace.setTool(tool));
            group.add(item);
            tools.add(item);
            toolItems.put(tool, item);
        }
        tools.addSeparator();
        snapItem.addActionListener(e -> workspace.setSnap(snapItem.isSelected()));
        tools.add(snapItem);
        item(tools, "Grid Size...", () -> {
            String[] input = workspace.promptForNumbers("Grid Size", new String[]{"Snap to a grid of: (pixels, 1 for none)"}, Workspace.INTEGER);
            if (input != null) {
                workspace.setGridSize(Integer.parseInt(input[0]));
            }
        });
        tools.addSeparator();
        item(tools, "Options", () -> new OptionsDialog(workspace));
        tools.addSeparator();
        checkBox(tools, "Backup Modifications to RSI File...", false, selected -> Backups.exportOnChange = selected);
        checkBox(tools, "Backup Modifications to DAT File...", false, selected -> Backups.writeAllOnChange = selected);
        return tools;
    }

    private static JMenuItem item(JMenu menu, String label, Runnable action) {
        JMenuItem item = new JMenuItem(label);
        item.addActionListener(e -> action.run());
        menu.add(item);
        return item;
    }

    private static void shortcut(JMenuItem item, int key) {
        item.setAccelerator(KeyStroke.getKeyStroke(key, MENU_MASK));
    }

    private static void checkBox(JMenu menu, String label, boolean selected, Consumer<Boolean> action) {
        JCheckBoxMenuItem item = new JCheckBoxMenuItem(label, selected);
        item.addActionListener(e -> action.accept(item.isSelected()));
        menu.add(item);
    }

}
