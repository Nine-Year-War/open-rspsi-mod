package rspsi.gui;

import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;

import rspsi.Backups;
import rspsi.Editor;
import rspsi.Launcher;
import rspsi.gui.action.EditActions;
import rspsi.gui.action.FileActions;
import rspsi.gui.action.InterfaceActions;
import rspsi.gui.action.ViewActions;

/**
 * The editor's menu bar: a Refresh button, then File, Edit, View, Interface, Tools and Help.
 */
public class EditorMenuBar extends JMenuBar {

    private static final String REFRESH_ICON = "./Images/refresh.png";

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

    public final FileActions fileActions;
    public final EditActions editActions;
    public final ViewActions viewActions;
    public final InterfaceActions interfaceActions;

    /** View > Reference. */
    public final JCheckBoxMenuItem referenceItem = new JCheckBoxMenuItem("Reference");

    private final Workspace workspace;

    public EditorMenuBar(Workspace workspace) {
        this.workspace = workspace;
        fileActions = new FileActions(workspace);
        editActions = new EditActions(workspace);
        viewActions = new ViewActions(workspace);
        interfaceActions = new InterfaceActions(workspace);

        JButton refresh = new JButton(new ImageIcon(REFRESH_ICON));
        refresh.addActionListener(e -> refresh());
        add(refresh);

        add(fileMenu());
        add(editMenu());
        add(viewMenu());
        add(interfaceMenu());
        add(toolsMenu());

        JMenu help = new JMenu("Help");
        item(help, "Help", () -> workspace.showMessage(HELP_TEXT));
        add(help);

        setFocusable(true);
    }

    private JMenu fileMenu() {
        JMenu file = new JMenu("File");
        item(file, "New", fileActions::newInterface);
        file.addSeparator();

        JMenu load = new JMenu("Load");
        item(load, "From Cache", fileActions::loadFromCache);
        item(load, "From Cache File", fileActions::loadDataFile);
        item(load, "Import", fileActions::importFile);
        file.add(load);

        JMenu save = new JMenu("Save");
        item(save, "To Cache", fileActions::saveToCache);
        item(save, "To Cache File", fileActions::saveDataFile);
        item(save, "Export", () -> fileActions.export(false));
        file.add(save);

        file.addSeparator();
        item(file, "Exit", fileActions::exit);
        return file;
    }

    private JMenu editMenu() {
        JMenu edit = new JMenu("Edit");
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
        item(layer, "Duplicate", editActions::duplicate);
        item(layer, "Remove", editActions::remove);
        edit.add(layer);
        return edit;
    }

    private JMenu viewMenu() {
        JMenu view = new JMenu("View");
        referenceItem.addActionListener(e -> viewActions.toggleReference(referenceItem.isSelected()));
        view.add(referenceItem);
        checkBox(view, "Outline", selected -> viewActions.setOutline(selected));
        checkBox(view, "    - Shaded", selected -> viewActions.setShaded(selected));
        view.addSeparator();
        item(view, "Set Reference", viewActions::chooseReference);
        item(view, "Set Region", viewActions::chooseRegion);
        return view;
    }

    private JMenu interfaceMenu() {
        JMenu iface = new JMenu("Interface");
        JMenu insert = new JMenu("Insert");
        item(insert, "Existing Object", interfaceActions::insertExisting);
        item(insert, "New Object", interfaceActions::insertNew);
        iface.add(insert);
        item(iface, "Fix IDs()", interfaceActions::fixIds);
        iface.addSeparator();
        item(iface, "Export Selected", () -> fileActions.export(true));
        return iface;
    }

    private JMenu toolsMenu() {
        JMenu tools = new JMenu("Tools");
        checkBox(tools, "Magnifier", selected -> {
            workspace.magnifier.setActive(selected);
            workspace.getWindow().pack();
        });
        checkBox(tools, "Script Editor", selected -> {
            workspace.scriptEditor.setVisible(selected);
            workspace.getWindow().pack();
        });
        tools.addSeparator();
        item(tools, "Options", () -> new OptionsDialog(workspace));
        checkBox(tools, "Backup Modifications to RSI File...", selected -> Backups.exportOnChange = selected);
        checkBox(tools, "Backup Modifications to DAT File...", selected -> Backups.writeAllOnChange = selected);
        return tools;
    }

    private static void item(JMenu menu, String label, Runnable action) {
        JMenuItem item = new JMenuItem(label);
        item.addActionListener(e -> action.run());
        menu.add(item);
    }

    private static void checkBox(JMenu menu, String label, java.util.function.Consumer<Boolean> action) {
        JCheckBoxMenuItem item = new JCheckBoxMenuItem(label);
        item.addActionListener(e -> action.accept(item.isSelected()));
        menu.add(item);
    }

    /**
     * The Refresh button: restarts the editor to pick up changes made in other tools (such as the
     * cache editor), optionally saving backups first. Refuses to restart if the backup fails.
     */
    private void refresh() {
        Object[] options = {"Refresh & Save", "Refresh", "Cancel"};
        int response = JOptionPane.showOptionDialog(null,
            "Refresh application to reflect changes made in Scape Editor?", "Confirm Refresh",
            JOptionPane.YES_NO_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options[0]);

        if (response == JOptionPane.YES_OPTION) {
            // Only restart once the work is safely saved (nothing to save if nothing is open).
            if ((Editor.topParent != null) && !(Backups.exportOpenInterface() && Backups.writeAll())) {
                workspace.showMessage("Could not save your work to the Saves folder, so RSPSi was not refreshed."
                    + "\nSee the console for details.");
                return;
            }
            restart();
        } else if (response == JOptionPane.NO_OPTION) {
            restart();
        }
    }

    private void restart() {
        if (!Launcher.restart()) {
            workspace.showMessage("Could not restart RSPSi. See the console for details.");
        }
    }

}
