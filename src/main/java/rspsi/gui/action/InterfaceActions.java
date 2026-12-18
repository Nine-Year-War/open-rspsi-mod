package rspsi.gui.action;

import java.util.List;

import javax.swing.JOptionPane;

import client.IfType;
import rspsi.Editor;
import rspsi.History;
import rspsi.IfTypeBean;
import rspsi.Interfaces;
import rspsi.Selected;
import rspsi.gui.Workspace;

/**
 * The Interface menu: inserting objects into a container, and fixing IDs.
 */
public class InterfaceActions {

    private final Workspace workspace;

    public InterfaceActions(Workspace workspace) {
        this.workspace = workspace;
    }

    /**
     * The container to insert into: the selected object's container, or, if a container is
     * selected, that container when the user says so. Null if cancelled or impossible.
     */
    private IfType insertTarget() {
        if (Editor.topParent() == null) {
            workspace.showMessage("Nothing Loaded.");
            return null;
        }
        if (Editor.selection().size() > 1) {
            workspace.showMessage("Cannot insert to multiple containers.");
            return null;
        }

        Selected selected = Editor.firstSelected();
        if (selected.component().type != IfType.TYPE_PARENT) {
            return selected.parent();
        }
        int option = workspace.confirm("Do you want to insert to selected child?", JOptionPane.YES_NO_CANCEL_OPTION);
        if ((option == JOptionPane.CANCEL_OPTION) || (option == JOptionPane.CLOSED_OPTION)) {
            return null;
        }
        return (option == JOptionPane.NO_OPTION) ? selected.parent() : selected.component();
    }

    /**
     * The layer to insert at: the start of a selected container, after the last layer when the
     * open interface is selected, or else the selected object's layer.
     */
    private static int insertLayer(IfType target) {
        Selected selected = Editor.firstSelected();
        if (selected.component() == target) {
            return 0;
        }
        return (selected.layer() == -1) ? target.childID.length : selected.layer();
    }

    /** Interface > Insert > Existing Object: adds an existing interface as a layer. */
    public void insertExisting() {
        IfType target = insertTarget();
        if (target == null) {
            return;
        }
        String[] input = workspace.promptForNumbers("Insert Existing Interface", new String[]{"Insert ID:"}, Workspace.RELATIVE);
        if (input == null) {
            return;
        }

        int id = Integer.parseInt(input[0]);
        IfType iface = Interfaces.get(id);
        if (iface == null) {
            workspace.showMessage("There is no interface " + id + ".");
            return;
        }
        Selected selected = Editor.firstSelected();
        IfType topParent = Editor.topParent();
        if ((id == topParent.id) || (id == selected.parent().id) || (id == topParent.parentID)
            || (id == selected.parent().parentID) || Interfaces.contains(iface, target.id)) {
            workspace.showMessage("Cannot insert self / top parent: a container cannot be inside itself.");
            return;
        }

        int layer = insertLayer(target);
        History.record("Insert " + id, List.of(target.id), () -> Interfaces.insertChild(target, layer, id, 0, 0));
        workspace.hierarchy.update();
    }

    /** Interface > Insert > New Object: creates an object of a type (0-8) and adds it as a layer. */
    public void insertNew() {
        IfType target = insertTarget();
        if (target == null) {
            return;
        }

        int id;
        int type;
        while (true) {
            String[] input = workspace.promptForNumbers("Insert New Object",
                new String[]{"New ID: (Next free interface: " + Interfaces.nextFreeId() + ")", "Type: (0 - 8)"}, Workspace.RELATIVE);
            if (input == null) {
                return;
            }
            id = Integer.parseInt(input[0]);
            type = Integer.parseInt(input[1]);
            if (!Interfaces.isId(id)) {
                workspace.showMessage("The ID must be from 0 to " + Interfaces.maxId() + ".");
                continue;
            }
            if ((type < 0) || (type > 8)) {
                workspace.showMessage("The type must be from 0 to 8.");
                continue;
            }

            IfType existing = Interfaces.get(id);
            if ((existing == Editor.topParent()) || (existing == target)) {
                workspace.showMessage("Cannot overwrite self / top parent.");
                return;
            }
            if (existing == null) {
                break;
            }
            int option = workspace.confirm("Interface is in use, are you sure you want to use this ID?", JOptionPane.YES_NO_CANCEL_OPTION);
            if ((option == JOptionPane.CANCEL_OPTION) || (option == JOptionPane.CLOSED_OPTION)) {
                return;
            }
            if (option == JOptionPane.YES_OPTION) {
                break;
            }
        }

        int layer = insertLayer(target);
        int newId = id;
        int newType = type;
        History.record("New " + IfTypeBean.typeName(type).toLowerCase() + " " + id, List.of(target.id, id), () -> {
            Interfaces.createDefault(newId, newType);
            Interfaces.insertChild(target, layer, newId, 0, 0);
        });
        workspace.hierarchy.update();
    }

    /**
     * Interface > Fix IDs(): makes an interface's {@link IfType#id} and {@link IfType#parentID}
     * match its place, optionally for everything inside it too (asking for each container's ID).
     */
    public void fixIds() {
        if (workspace.confirm("RSPSi will attempt to fix the ids and parentIds on the current open interface."
            + "\nDo you wish to continue?", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        boolean fixChildren = workspace.confirm("RSPSi can also fix parentIds of all children."
            + "\nDo you want to fix all parendIds?", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;

        String[] input = workspace.promptForNumbers("Fix IDs()", new String[]{"Main interface ID:"}, Workspace.INTEGER);
        if (input == null) {
            return;
        }
        int id = Integer.parseInt(input[0]);
        IfType iface = Interfaces.get(id);
        if (iface == null) {
            workspace.showMessage("Interface is null, cannot fix");
            return;
        }

        // It may change any interface it reaches (and asks for IDs as it goes), so all are recorded.
        History.record("Fix IDs", null, () -> {
            iface.id = id;
            iface.parentID = id;
            Editor.open(id);

            if (fixChildren && (iface.childID != null)) {
                for (int layer = 0; layer < iface.childID.length; layer++) {
                    fixChildIds(layer, iface.childID[layer], id);
                }
            }
        });
    }

    /** Fixes one layer's IDs; for a container, asks for its ID and fixes its layers too. */
    private void fixChildIds(int layer, int childID, int topParentID) {
        IfType child = Interfaces.get(childID);
        if (child == null) {
            return; // a missing child: nothing to fix
        }

        if (child.type != IfType.TYPE_PARENT) {
            child.id = childID;
            child.parentID = topParentID;
            Editor.open(topParentID);
            return;
        }

        String[] input = workspace.promptForNumbers("Fix IDs()", new String[]{"Layer " + layer + " - Container ID :"}, Workspace.INTEGER);
        if (input == null) {
            return;
        }
        int id = Integer.parseInt(input[0]);
        IfType container = Interfaces.get(id);
        if (container == null) {
            workspace.showMessage("Interface is null, cannot fix");
            return;
        }

        container.id = id;
        container.parentID = topParentID;
        Editor.open(topParentID);
        if (container.childID != null) {
            for (int childLayer = 0; childLayer < container.childID.length; childLayer++) {
                fixChildIds(childLayer, container.childID[childLayer], topParentID);
            }
        }
    }

}
