package rspsi.gui;

import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JToggleButton;
import javax.swing.JToolBar;

import rspsi.Backups;
import rspsi.Document;
import rspsi.Editor;
import rspsi.History;
import rspsi.Launcher;
import rspsi.Region;
import rspsi.Settings;

/**
 * The toolbar under the menu bar: Refresh, Undo and Redo, the active interface's region, the
 * Scene's zoom, and Preview. (The Q/W/E/R tools join it in a later phase.)
 */
public class EditorToolBar extends JToolBar {

    private static final String REFRESH_ICON = "./data/images/refresh.png";
    private static final String[] ZOOMS = {"1x", "2x", "3x"};

    private final Workspace workspace;
    private final JButton undo = new JButton("Undo");
    private final JButton redo = new JButton("Redo");
    private final JComboBox<String> region = new JComboBox<>(Region.labels());
    private final JComboBox<String> zoom = new JComboBox<>(ZOOMS);
    private final JToggleButton preview = new JToggleButton("\u25b6 Preview");
    /** True while the controls are being matched to the editor, when their changes are not the user's. */
    private boolean syncing;

    public EditorToolBar(Workspace workspace) {
        this.workspace = workspace;
        setFloatable(false);

        JButton refresh = new JButton(new ImageIcon(REFRESH_ICON));
        refresh.setToolTipText("Refresh: restart RSPSi to pick up changes made in other tools");
        refresh.addActionListener(e -> refresh());
        add(refresh);
        addSeparator();

        undo.addActionListener(e -> History.undo());
        redo.addActionListener(e -> History.redo());
        add(undo);
        add(redo);
        addSeparator();

        add(new JLabel(" Region "));
        region.setToolTipText("Where on the game screen the interface is shown");
        region.setMaximumSize(region.getPreferredSize());
        region.addActionListener(e -> {
            if (!syncing && (Editor.active() != null)) {
                Editor.show(Region.values()[region.getSelectedIndex()]);
                workspace.documentsChanged();
            }
        });
        add(region);
        addSeparator();

        add(new JLabel(" Zoom "));
        zoom.setToolTipText("Draw the game screen larger, pixel for pixel");
        zoom.setMaximumSize(zoom.getPreferredSize());
        zoom.setSelectedIndex(Settings.zoom() - 1);
        zoom.addActionListener(e -> {
            if (!syncing) {
                workspace.setZoom(zoom.getSelectedIndex() + 1);
            }
        });
        add(zoom);
        addSeparator();

        preview.setToolTipText("Preview: click and type in the interface as a player would; off to select and edit (\u2318P / Ctrl+P)");
        preview.addActionListener(e -> {
            if (!syncing) {
                workspace.setPreview(preview.isSelected());
            }
        });
        add(preview);

        sync();
    }

    /** Matches the buttons and lists to the editor: what can be undone, the active region, zoom and mode. */
    public void sync() {
        syncing = true;
        try {
            String undoName = History.undoName();
            String redoName = History.redoName();
            undo.setEnabled(undoName != null);
            redo.setEnabled(redoName != null);
            undo.setToolTipText((undoName == null) ? "Nothing to undo" : "Undo " + undoName + " (\u2318Z / Ctrl+Z)");
            redo.setToolTipText((redoName == null) ? "Nothing to redo" : "Redo " + redoName + " (\u21e7\u2318Z / Ctrl+Y)");

            Document document = Editor.active();
            region.setEnabled(document != null);
            if (document != null) {
                region.setSelectedIndex(document.region.ordinal());
            }
            zoom.setSelectedIndex(workspace.getZoom() - 1);
            preview.setSelected(workspace.isPreview());
        } finally {
            syncing = false;
        }
    }

    /**
     * Restarts the editor to pick up changes made in other tools (such as the cache editor),
     * optionally saving backups first. Refuses to restart if the backup fails.
     */
    private void refresh() {
        Object[] options = {"Refresh & Save", "Refresh", "Cancel"};
        int response = JOptionPane.showOptionDialog(workspace.getWindow(),
            "Refresh application to reflect changes made in Scape Editor?", "Confirm Refresh",
            JOptionPane.YES_NO_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options[0]);

        if (response == JOptionPane.YES_OPTION) {
            // Only restart once the work is safely saved (nothing to save if nothing is open).
            if ((Editor.topParent() != null) && !(Backups.exportOpenInterface() && Backups.writeAll())) {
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
