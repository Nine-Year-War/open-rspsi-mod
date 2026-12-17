package rspsi;

import java.util.List;

import client.IfType;
import client.Image24;
import rspsi.gui.Workspace;

/**
 * The editor's state: the open interface, what is selected in it, where it is shown and how.
 *
 * <p>Changed on the event dispatch thread. The game loop reads the selection and view options to
 * draw outlines, so those are volatile, and the selection is an unmodifiable list that is
 * replaced, never changed in place.
 */
public final class Editor {

    /** The editor window, which is also the game client. */
    public static Workspace workspace;

    /** The interface being edited (a parent), or null if none is open. */
    public static volatile IfType topParent;

    /**
     * The selected objects, in tree order. Never empty while an interface is open: with nothing
     * else selected, the open interface itself is.
     */
    public static volatile List<Selected> selection = List.of();

    /** Where the open interface is shown. */
    public static Region region = Region.VIEWPORT;

    /** View > Outline: draw a box around the selected objects. */
    public static volatile boolean outline;
    /** View > Shaded: also shade inside the outline. */
    public static volatile boolean shaded;
    /** View > Reference: draw the reference image over the open interface. */
    public static volatile boolean showReference;
    /** View > Set Reference: an image to compare the interface against, or null. */
    public static volatile Image24 reference;

    /** The folder file choosers open in: the last one a file was loaded from or saved to. */
    public static String lastDirectory = "./";
    /** The last reference image chosen. */
    public static String referencePath = "./";

    private Editor() {
    }

    /** The first selected object (the open interface if nothing else is selected), or null. */
    public static Selected firstSelected() {
        List<Selected> selected = selection;
        return selected.isEmpty() ? null : selected.get(0);
    }

    /** Opens an interface for editing, selects it as a whole and shows it in the current region. */
    public static void open(int id) {
        IfType iface = Interfaces.get(id);
        if (iface == null) {
            return;
        }

        topParent = iface;
        selection = List.of(Selected.whole(iface));
        show(region);
        workspace.layerTree.update();
    }

    /** Forgets the open interface, as when every interface is replaced. */
    public static void close() {
        topParent = null;
        selection = List.of();
    }

    /**
     * Shows the open interface in a region of the game screen, closing whatever else was open.
     * For the Fullscreen region, asks for an optional interface to show over it.
     */
    public static void show(Region newRegion) {
        region = newRegion;
        workspace.clearAllInterfaces();

        switch (newRegion) {
            case VIEWPORT -> workspace.viewportInterfaceID = topParent.parentID;
            case SIDEBAR -> workspace.sidebarInterfaceID = topParent.parentID;
            case CHAT -> workspace.chatInterfaceID = topParent.parentID;
            case FULLSCREEN -> {
                String[] input = workspace.promptForNumbers("Set Region",
                    new String[]{"Set Overlay Interface: (not needed)"}, Workspace.RELATIVE);

                if (input != null) {
                    IfType overlay = Interfaces.get(Integer.parseInt(input[0]));
                    if (overlay == null) {
                        workspace.showMessage("Overlay Interface is null, cannot load.");
                    } else {
                        if (overlay.type != IfType.TYPE_PARENT) {
                            workspace.showMessage("Must load a parent/container.\nLoaded parent of " + overlay.parentID + ".");
                        }
                        workspace.viewportInterfaceID = overlay.parentID;
                    }
                }
                workspace.fullscreenInterfaceID = topParent.parentID;
            }
        }
        workspace.updateInterfaces();
    }

}
