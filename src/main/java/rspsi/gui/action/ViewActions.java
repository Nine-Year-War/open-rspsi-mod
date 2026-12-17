package rspsi.gui.action;

import javax.swing.JOptionPane;

import rspsi.Editor;
import rspsi.Media;
import rspsi.Region;
import rspsi.gui.FileChooser;
import rspsi.gui.Workspace;

/**
 * The View menu: what is drawn over the interface, and where it is shown.
 */
public class ViewActions {

    private final Workspace workspace;

    public ViewActions(Workspace workspace) {
        this.workspace = workspace;
    }

    /** View > Reference: shows or hides the reference image, choosing one first if there is none. */
    public void toggleReference(boolean show) {
        if (Editor.reference == null) {
            chooseReference();
            return;
        }
        Editor.showReference = show;
        workspace.updateInterfaces();
    }

    /** View > Set Reference: chooses an image to draw over the interface, and shows it. */
    public void chooseReference() {
        FileChooser.show(workspace.getWindow(), "Browse Reference...", Editor.referencePath, FileChooser.Kind.IMAGE, false,
            file -> {
                Editor.referencePath = file.getAbsolutePath();
                Editor.reference = Media.loadImage(file.toPath());
                Editor.showReference = true;
                workspace.menuBar.referenceItem.setSelected(true);
                workspace.updateInterfaces();
            },
            () -> workspace.menuBar.referenceItem.setSelected(Editor.showReference && (Editor.reference != null)));
    }

    /** View > Set Region: chooses where on the game screen the interface is shown. */
    public void chooseRegion() {
        if (Editor.topParent() == null) {
            workspace.showMessage("Nothing Loaded.");
            return;
        }
        String[] labels = Region.labels();
        int choice = JOptionPane.showOptionDialog(workspace, "Region ID:", "Set Region", JOptionPane.DEFAULT_OPTION,
            JOptionPane.QUESTION_MESSAGE, null, labels, labels[0]);
        if (choice != JOptionPane.CLOSED_OPTION) {
            Editor.show(Region.values()[choice]);
            workspace.documentsChanged();
        }
    }

    /** View > Outline. */
    public void setOutline(boolean outline) {
        Editor.outline = outline;
        workspace.updateInterfaces();
    }

    /** View > Shaded. */
    public void setShaded(boolean shaded) {
        Editor.shaded = shaded;
        workspace.updateInterfaces();
    }

}
