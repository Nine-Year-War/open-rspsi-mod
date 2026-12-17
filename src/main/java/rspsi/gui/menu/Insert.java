package rspsi.gui.menu;

import javax.swing.JOptionPane;

import rspsi.Main;
import rspsi.Rspsi;
import client.IfType;
import rspsi.gui.Workspace;

public class Insert {

	private Workspace workspace;

	public Insert(Workspace workspace) {
    	this.workspace = workspace;
	}

	private IfType doChecks() {
    	if (Main.topParent == null) {
			JOptionPane.showMessageDialog(workspace, "Nothing Loaded.");
			return null;
		}
		if (Main.editing.length > 1) {
			JOptionPane.showMessageDialog(workspace, "Cannot insert to multiple containers.");
			return null;
		} else if (Main.editing[0].type == 0 && Main.editingLayers != Main.parentLayers) {
			int option = workspace.promptForConfirm("Do you want to insert to selected child?", JOptionPane.YES_NO_CANCEL_OPTION);
			if (option == 2)
				return null;
			else
				return option == 1 ? Main.editingParents[0] : Main.editing[0];
		} else
			return Main.editingParents[0];
	}

	public void existingObject() {
		IfType parent = doChecks();
		if (parent == null)
			return;

    	String[] input = workspace.promptForInput("Insert Existing Interface",
				new String[] { "Insert ID:" }, 1, 1);
    	if (input == null)
    		return;

    	int id = Integer.parseInt(input[0]);
    	if (Rspsi.get(id) == null) {
    		workspace.promptForNotice("There is no interface " + id + ".");
    		return;
    	}
		if (id == Main.topParent.id || id == Main.editingParents[0].id
				|| id == Main.topParent.parentID || id == Main.editingParents[0].parentID
				|| Rspsi.contains(Rspsi.get(id), parent.id)) {
			workspace.promptForNotice("Cannot insert self / top parent: a container cannot be inside itself.");
			return;
		}

		int layer;
		if (Main.editing[0] == parent)
			layer = 0;
		else
			layer = Main.editingLayers[0] == -1 ? parent.childID.length : Main.editingLayers[0];

		IfType rsi = IfType.instances[id];
		if (rsi != null) {
			Rspsi.appendChild(layer, new int[] { id, 0, 0 }, parent);
			workspace.getTree().updateTree(layer);
		} else
			workspace.promptForNotice("Interface is null, cannot load.");
	}

	public void newObject() {
		IfType parent = doChecks();
		if (parent == null)
			return;

    	int id, type;
    	IfType rsi;
		stages:
    	do {
			String[] idType = ((String[]) workspace.promptForInput("Insert New Object",
					new String[] {
							"New ID: (Next free interface: " + Rspsi.getNextFree() + ")",
							"Type: (0 - 8)" }, 2, 1));
			if (idType == null)
				return;
			id = Integer.parseInt(idType[0]);
			type = Integer.parseInt(idType[1]);
			if (!Rspsi.isId(id)) {
				workspace.promptForNotice("The ID must be from 0 to " + (IfType.instances.length - 1) + ".");
				continue stages;
			}
			if (type < 0 || type > 8) {
				workspace.promptForNotice("The type must be from 0 to 8.");
				continue stages;
			}
			rsi = IfType.instances[id];
			if (rsi == Main.topParent || rsi == parent) {
				workspace.promptForNotice("Cannot overwrite self / top parent.");
				return;
			}
			if (rsi == null)
				break;
			else {
				int option = workspace.promptForConfirm("Interface is in use, are you sure you want to use this ID?", JOptionPane.YES_NO_CANCEL_OPTION);
				if (option == 2)
					return;
				else if (option == 1)
					continue stages;
				else if (option == 0)
					break;
			}
    	} while (true);

		switch (type) {
		case 0:
			Rspsi.container(id, 512, 334);
			break;
		case 2:
			Rspsi.inventory(id);
			break;
		case 3:
			Rspsi.box(id);
			break;
		case 4:
			Rspsi.text(id);
			break;
		case 5:
			Rspsi.sprite(id);
			break;
		case 6:
			Rspsi.model(id);
			break;
		case 7:
			Rspsi.itemList(id);
			break;
		case 8:
			Rspsi.tooltip(id);
			break;
		default:
			Rspsi.create(id, type);
			break;
		}

		int layer;
		if (Main.editing[0] == parent)
			layer = 0;
		else
			layer = Main.editingLayers[0] == -1 ? parent.childID.length : Main.editingLayers[0];

		Rspsi.appendChild(layer, new int[] { id, 0, 0 }, parent);
		workspace.getTree().updateTree(layer);
		
	}

}
