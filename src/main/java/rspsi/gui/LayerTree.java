package rspsi.gui;

import java.awt.Dimension;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javax.swing.JScrollPane;
import javax.swing.JTree;
import javax.swing.event.TreeSelectionEvent;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreeNode;
import javax.swing.tree.TreePath;

import client.IfType;
import rspsi.Backups;
import rspsi.Editor;
import rspsi.IfTypeBean;
import rspsi.Interfaces;
import rspsi.Selected;

/**
 * The open interface's layers as a tree: each container's children, in layer order, with nested
 * containers' layers under them. Selecting nodes selects those objects for editing.
 */
public class LayerTree extends JScrollPane {

    /**
     * What a node stands for: the open interface itself ({@code layer} -1), or one layer of a
     * container. Shown by its label.
     */
    private record Node(IfType parent, int layer, int parentLayer, int id, String label) {

        boolean isMissing() {
            return Interfaces.get(id) == null;
        }

        Selected toSelected() {
            IfType component = Interfaces.get(id);
            return (layer == -1) ? Selected.whole(component) : new Selected(component, parent, layer, parentLayer);
        }

        @Override
        public String toString() {
            return label;
        }

    }

    private final Workspace workspace;
    private JTree tree;

    public LayerTree(Workspace workspace) {
        this.workspace = workspace;
        setPreferredSize(new Dimension(265, 248));
        reset();
    }

    /** Shows "Nothing loaded" again. */
    public void reset() {
        tree = new JTree(new DefaultMutableTreeNode("Nothing loaded"));
        tree.addTreeSelectionListener(this::selectionChanged);
        setViewportView(tree);
    }

    /** The tree component. */
    public JTree getTree() {
        return tree;
    }

    /**
     * Rebuilds the tree for the open interface, keeping which nodes (by position) are selected
     * and expanded, then makes any backups that are switched on.
     */
    public void update() {
        IfType topParent = Editor.topParent;
        if (topParent == null) {
            reset();
            return;
        }

        Set<String> selected = new HashSet<>();
        Set<String> expanded = new HashSet<>();
        rememberNodes("-0", (TreeNode) tree.getModel().getRoot(), selected, expanded);

        String label = topParent.id + ((topParent.id == topParent.parentID) ? ": [Top Parent]" : ": [Parent Container]");
        DefaultMutableTreeNode root = new DefaultMutableTreeNode(new Node(topParent, -1, -1, topParent.id, label));
        Set<Integer> ancestors = new HashSet<>();
        ancestors.add(topParent.id);
        addLayers(root, topParent, -1, ancestors);

        tree.setModel(new DefaultTreeModel(root));
        restoreNodes("-0", root, selected, expanded);

        Backups.onChange();
    }

    /**
     * Adds a node for each layer of a container, with nested containers' layers under theirs. A
     * container that is its own ancestor is not opened again, so bad data cannot recurse forever.
     */
    private void addLayers(DefaultMutableTreeNode node, IfType container, int containerLayer, Set<Integer> ancestors) {
        if (container.childID == null) {
            return;
        }

        for (int layer = 0; layer < container.childID.length; layer++) {
            int childID = container.childID[layer];
            DefaultMutableTreeNode childNode = new DefaultMutableTreeNode(
                new Node(container, layer, containerLayer, childID, layerLabel(container, layer)));
            node.add(childNode);

            IfType child = Interfaces.get(childID);
            if ((child != null) && (child.type == IfType.TYPE_PARENT) && (child.childID != null)
                && (child.childID.length > 0) && ancestors.add(childID)) {
                addLayers(childNode, child, layer, ancestors);
                ancestors.remove(childID);
            }
        }
    }

    /** A layer's label, such as "Layer 3: [5296, 12, 200] - Sprite". */
    private static String layerLabel(IfType parent, int layer) {
        IfType child = Interfaces.get(parent.childID[layer]);
        String type = (child == null) ? "Missing" : IfTypeBean.typeName(child.type);
        return "Layer " + layer + ": [" + parent.childID[layer] + ", " + parent.childX[layer] + ", "
            + parent.childY[layer] + "] - " + type;
    }

    /** Records which nodes are selected and expanded, by their position (such as "-0-2-1"). */
    private void rememberNodes(String position, TreeNode node, Set<String> selected, Set<String> expanded) {
        for (int i = 0; i < node.getChildCount(); i++) {
            TreeNode child = node.getChildAt(i);
            TreePath path = new TreePath(((DefaultTreeModel) tree.getModel()).getPathToRoot(child));
            String childPosition = position + "-" + i;
            if (tree.isPathSelected(path)) {
                selected.add(childPosition);
            }
            if (tree.isExpanded(path)) {
                expanded.add(childPosition);
            }
            rememberNodes(childPosition, child, selected, expanded);
        }
    }

    private void restoreNodes(String position, TreeNode node, Set<String> selected, Set<String> expanded) {
        for (int i = 0; i < node.getChildCount(); i++) {
            TreeNode child = node.getChildAt(i);
            TreePath path = new TreePath(((DefaultTreeModel) tree.getModel()).getPathToRoot(child));
            String childPosition = position + "-" + i;
            if (selected.contains(childPosition)) {
                tree.addSelectionPath(path);
            }
            if (expanded.contains(childPosition)) {
                tree.expandPath(path);
            }
            restoreNodes(childPosition, child, selected, expanded);
        }
    }

    /**
     * Makes the selected nodes the objects being edited, and shows them. Nodes for missing
     * interfaces cannot be edited and are left out; with nothing else selected, the open
     * interface itself is.
     */
    private void selectionChanged(TreeSelectionEvent event) {
        TreePath[] paths = tree.getSelectionPaths();
        IfType topParent = Editor.topParent;
        if ((paths == null) || (topParent == null)) {
            return;
        }

        List<Selected> selection = new ArrayList<>();
        for (TreePath path : paths) {
            if ((((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject() instanceof Node node)
                && !node.isMissing()) {
                selection.add(node.toSelected());
            }
        }
        if (selection.isEmpty()) {
            selection.add(Selected.whole(topParent));
        }
        Editor.selection = List.copyOf(selection);

        workspace.updateInterfaces();
        workspace.propertyPanel.update();
        workspace.scriptEditor.update();
    }

}
