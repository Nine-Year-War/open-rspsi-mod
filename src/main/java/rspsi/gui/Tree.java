package rspsi.gui;

import java.awt.Dimension;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javax.swing.*;
import javax.swing.event.*;
import javax.swing.tree.*;

import client.IfType;
import rspsi.Main;
import rspsi.RSInterfaceConstants;
import rspsi.Rspsi;

public class Tree extends JScrollPane implements TreeSelectionListener {

	/**
	 * What a tree node stands for: the open interface itself ({@code layer} -1), or one layer
	 * (child slot) of a container. {@code parentLayer} is the container's own layer in its parent,
	 * or -1 when the container is the open interface. Shown by its label.
	 */
	private record Node(IfType parent, int layer, int parentLayer, int id, String label) {
		boolean isMissing() {
			return Rspsi.get(id) == null;
		}

		@Override
		public String toString() {
			return label;
		}
	}

    private Workspace workspace;

	public Tree(Workspace workspace) {
    	super();
    	this.workspace = workspace;
    	tree = new JTree(new DefaultMutableTreeNode("Nothing loaded"));
    	tree.addTreeSelectionListener(this);
		setPreferredSize(new Dimension(265, 248));
        setViewportView(tree);
    }

	public void resetTree() {
    	tree = new JTree(new DefaultMutableTreeNode("Nothing loaded"));
    	tree.addTreeSelectionListener(this);
        setViewportView(tree);
	}

	/** Rebuilds the tree for the open interface, keeping which nodes are selected and expanded. */
    public void updateTree(int layer) {
		IfType topParent = Main.topParent;
		if (topParent == null) {
			resetTree();
			return;
		}

		selected.clear();
		expanded.clear();
		getNodeSequances("-0", (TreeNode) tree.getModel().getRoot());//needs to go before any actions r actually carried out

        String topName = (topParent.id == topParent.parentID)
    			? topParent.id + ": [Top Parent]"
    			: topParent.id + ": [Parent Container]";

        DefaultMutableTreeNode root = new DefaultMutableTreeNode(new Node(topParent, -1, -1, topParent.id, topName));
        Set<Integer> ancestors = new HashSet<>();
        ancestors.add(topParent.id);
        addLayers(root, topParent, -1, ancestors);

        tree.setModel(new DefaultTreeModel(root));
		selectNodeSequances("-0", (TreeNode) tree.getModel().getRoot());

		if (Menu.saveEnabled)
			SaveChanges.exportRsi2(0, SaveChanges.SAVES_DIR);
		if (Menu.saveEnabled2)
			SaveChanges.toFile2();
	}

	/**
	 * Adds a node for each layer of a container, with nested containers' layers under theirs. A
	 * container that is its own ancestor is not opened again, so bad data cannot recurse forever.
	 */
	private void addLayers(DefaultMutableTreeNode node, IfType container, int containerLayer, Set<Integer> ancestors) {
		if (container.childID == null)
			return;

		for (int layer = 0; layer < container.childID.length; layer++) {
			int childID = container.childID[layer];
			DefaultMutableTreeNode childNode = new DefaultMutableTreeNode(
					new Node(container, layer, containerLayer, childID, tooltipForChild(layer, container)));
			node.add(childNode);

			IfType child = Rspsi.get(childID);
			if (child != null && child.type == 0 && child.childID != null && child.childID.length > 0
					&& ancestors.add(childID)) {
				addLayers(childNode, child, layer, ancestors);
				ancestors.remove(childID);
			}
		}
	}

	public void setSelectionPaths(TreePath[] paths, int[] rows) {
		tree.setSelectionPaths(paths);
		tree.setSelectionRows(rows);
	}

	public void setSelectionPaths(int[] expandRows, int[] selectRows) {
		for (int i = expandRows.length - 1; i > -1; i--)
			tree.expandRow(expandRows[i]);

		tree.setSelectionRows(selectRows);
	}

	ArrayList<String> selected = new ArrayList<String>();
	ArrayList<String> expanded = new ArrayList<String>();

	public void getNodeSequances(String curSeq, TreeNode n)
	{
		for(int i = 0;  i < n.getChildCount(); i++)
		{
			TreeNode node = n.getChildAt(i);
			if(tree.isPathSelected(new TreePath(((DefaultTreeModel)tree.getModel()).getPathToRoot(node))))
				selected.add(curSeq+"-"+i);
			if(tree.isExpanded(new TreePath(((DefaultTreeModel)tree.getModel()).getPathToRoot(node))))
				expanded.add(curSeq+"-"+i);
			getNodeSequances(curSeq+"-"+i, node);
		}
	}

	public void selectNodeSequances(String curSeq, TreeNode n)
	{
		for(int i = 0;  i < n.getChildCount(); i++)
		{
			TreeNode node = n.getChildAt(i);
			if(selected.contains(curSeq+"-"+i))
				tree.addSelectionPath(new TreePath(((DefaultTreeModel)tree.getModel()).getPathToRoot(node)));
			if(expanded.contains(curSeq+"-"+i))
				tree.expandPath(new TreePath(((DefaultTreeModel)tree.getModel()).getPathToRoot(node)));
			selectNodeSequances(curSeq+"-"+i, node);
		}
	}

	/**
	 * Makes the selected nodes the objects being edited. Nodes for missing interfaces cannot be
	 * edited and are left out; with nothing else selected, the open interface itself is.
	 */
	public void valueChanged(TreeSelectionEvent evt) {
		TreePath[] paths = tree.getSelectionPaths();
		if (paths == null || Main.topParent == null)
			return;

		List<Node> nodes = new ArrayList<>();
		for (TreePath path : paths)
			if (((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject() instanceof Node node
					&& !node.isMissing())
				nodes.add(node);
		if (nodes.isEmpty())
			nodes.add(new Node(Main.topParent, -1, -1, Main.topParent.id, ""));

		Main.resetArrays(nodes.size());
		for (int abc = 0; abc < nodes.size(); abc++) {
			Node node = nodes.get(abc);
	        Main.editingID[abc] = node.id();
	        Main.editingLayers[abc] = node.layer();
	        Main.editing[abc] = Rspsi.get(node.id());
	        Main.parentLayers[abc] = node.parentLayer();
	        Main.editingParents[abc] = node.layer() == -1 ? Main.topParent : node.parent();
		}

		// Show the new selection: its outline in every interface area, and its values in the
		// property sheet and Values Editor (which used to update only after an edit, and never).
		workspace.updateInterfaces();
		workspace.getPropSheet().update();
		workspace.getValuesEditor().update();
	}

	public String tooltipForChild(int id, IfType parent) {
		IfType child = Rspsi.get(parent.childID[id]);

		String tooltip = "";
		tooltip += "Layer " + id + ": [" + parent.childID[id] + ", " + parent.childX[id] + ", " + parent.childY[id] + "]";
		tooltip += " - ";

		String[] types = RSInterfaceConstants.types;
		if (child == null)
			tooltip += "Missing";
		else if (child.type > -1 && child.type < types.length)
			tooltip += types[child.type];
		else
			tooltip += "Unknown Type";

		return tooltip;
	}

	public JTree getTree() {
		return tree;
	}

	public JScrollPane getTreePane() {
		return this;
	}

	private JTree tree;

}
