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
import javax.swing.tree.TreePath;

import client.IfType;
import rspsi.Backups;
import rspsi.Document;
import rspsi.Editor;
import rspsi.IfTypeBean;
import rspsi.Interfaces;
import rspsi.Selected;

/**
 * The Hierarchy: each open interface as a root, with its layers (each container's children, in
 * layer order) under it. Selecting nodes selects those objects for editing; selecting inside
 * another interface switches to its tab.
 */
public class LayerTree extends JScrollPane {

    /**
     * What a node stands for: an open interface ({@code layer} -1), or one layer of a container
     * in it. Shown by its label.
     */
    private record Node(Document document, IfType parent, int layer, int parentLayer, int id, String label) {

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
    private final JTree tree = new JTree(new DefaultMutableTreeNode("Open interfaces"));
    /** True while the tree is rebuilt or its selection set by the editor, not the user. */
    private boolean updating;

    public LayerTree(Workspace workspace) {
        this.workspace = workspace;
        tree.setRootVisible(false);
        tree.setShowsRootHandles(true);
        tree.addTreeSelectionListener(this::selectionChanged);
        setViewportView(tree);
        setPreferredSize(new Dimension(260, 400));
    }

    /** The tree component. */
    public JTree getTree() {
        return tree;
    }

    /** Shows "Nothing loaded" again (used when every interface is replaced). */
    public void reset() {
        update();
    }

    /**
     * Rebuilds the tree for the open interfaces, keeping which nodes are selected and expanded,
     * then makes any backups that are switched on.
     */
    public void update() {
        Set<String> selected = new HashSet<>();
        Set<String> expanded = new HashSet<>();
        remember((DefaultMutableTreeNode) tree.getModel().getRoot(), "", selected, expanded);

        DefaultMutableTreeNode root = new DefaultMutableTreeNode("Open interfaces");
        for (Document document : Editor.documents()) {
            IfType top = document.root;
            String label = (document.dirty ? "* " : "") + top.id
                + ((top.id == top.parentID) ? ": [Top Parent]" : ": [Parent Container]");
            DefaultMutableTreeNode documentNode = new DefaultMutableTreeNode(new Node(document, top, -1, -1, top.id, label));
            Set<Integer> ancestors = new HashSet<>();
            ancestors.add(top.id);
            addLayers(document, documentNode, top, -1, ancestors);
            root.add(documentNode);
        }

        updating = true;
        try {
            tree.setModel(new DefaultTreeModel(root));
            restore(root, "", selected, expanded);
            showActive();
        } finally {
            updating = false;
        }

        if (Editor.active() != null) {
            Backups.onChange();
        }
    }

    /** Selects the active document's selection in the tree, opening its root. */
    public void showActive() {
        Document active = Editor.active();
        if (active == null) {
            return;
        }
        DefaultMutableTreeNode root = (DefaultMutableTreeNode) tree.getModel().getRoot();
        for (int i = 0; i < root.getChildCount(); i++) {
            DefaultMutableTreeNode documentNode = (DefaultMutableTreeNode) root.getChildAt(i);
            if (((Node) documentNode.getUserObject()).document() != active) {
                continue;
            }
            TreePath documentPath = new TreePath(documentNode.getPath());
            tree.expandPath(documentPath);
            tree.scrollPathToVisible(documentPath);
            if (!selectionIsIn(active)) {
                boolean was = updating;
                updating = true;
                try {
                    tree.setSelectionPath(documentPath);
                } finally {
                    updating = was;
                }
            }
            return;
        }
    }

    private boolean selectionIsIn(Document document) {
        TreePath[] paths = tree.getSelectionPaths();
        if (paths == null) {
            return false;
        }
        for (TreePath path : paths) {
            if (!(((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject() instanceof Node node)
                || (node.document() != document)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Adds a node for each layer of a container, with nested containers' layers under theirs. A
     * container that is its own ancestor is not opened again, so bad data cannot recurse forever.
     */
    private void addLayers(Document document, DefaultMutableTreeNode node, IfType container, int containerLayer, Set<Integer> ancestors) {
        if (container.childID == null) {
            return;
        }

        for (int layer = 0; layer < container.childID.length; layer++) {
            int childID = container.childID[layer];
            DefaultMutableTreeNode childNode = new DefaultMutableTreeNode(
                new Node(document, container, layer, containerLayer, childID, layerLabel(container, layer)));
            node.add(childNode);

            IfType child = Interfaces.get(childID);
            if ((child != null) && (child.type == IfType.TYPE_PARENT) && (child.childID != null)
                && (child.childID.length > 0) && ancestors.add(childID)) {
                addLayers(document, childNode, child, layer, ancestors);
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

    /**
     * Records which nodes are selected and expanded, by the interface they belong to and their
     * position under it (such as "5292/0/3"), so closing another tab does not move them.
     */
    private void remember(DefaultMutableTreeNode node, String key, Set<String> selected, Set<String> expanded) {
        for (int i = 0; i < node.getChildCount(); i++) {
            DefaultMutableTreeNode child = (DefaultMutableTreeNode) node.getChildAt(i);
            String childKey = key.isEmpty() ? rootKey(child, i) : key + "/" + i;
            TreePath path = new TreePath(child.getPath());
            if (tree.isPathSelected(path)) {
                selected.add(childKey);
            }
            if (tree.isExpanded(path)) {
                expanded.add(childKey);
            }
            remember(child, childKey, selected, expanded);
        }
    }

    private void restore(DefaultMutableTreeNode node, String key, Set<String> selected, Set<String> expanded) {
        for (int i = 0; i < node.getChildCount(); i++) {
            DefaultMutableTreeNode child = (DefaultMutableTreeNode) node.getChildAt(i);
            String childKey = key.isEmpty() ? rootKey(child, i) : key + "/" + i;
            TreePath path = new TreePath(child.getPath());
            if (selected.contains(childKey)) {
                tree.addSelectionPath(path);
            }
            if (expanded.contains(childKey)) {
                tree.expandPath(path);
            }
            restore(child, childKey, selected, expanded);
        }
    }

    private static String rootKey(DefaultMutableTreeNode documentNode, int index) {
        return (documentNode.getUserObject() instanceof Node node) ? Integer.toString(node.id()) : "#" + index;
    }

    /**
     * Makes the selected nodes the objects being edited, and shows them. Only nodes in one
     * interface can be selected together: selecting in another one switches to it. Nodes for
     * missing interfaces cannot be edited and are left out.
     */
    private void selectionChanged(TreeSelectionEvent event) {
        if (updating) {
            return;
        }
        TreePath[] paths = tree.getSelectionPaths();
        if (paths == null) {
            return;
        }

        // The event's lead: the tree's own lead path may not be updated yet when this runs.
        TreePath lead = event.getNewLeadSelectionPath();
        Document document = (lead != null) && (((DefaultMutableTreeNode) lead.getLastPathComponent()).getUserObject() instanceof Node node)
            ? node.document() : Editor.active();
        if (document == null) {
            return;
        }

        List<Selected> selection = new ArrayList<>();
        for (TreePath path : paths) {
            if ((((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject() instanceof Node node)
                && (node.document() == document) && !node.isMissing()) {
                selection.add(node.toSelected());
            }
        }

        if (document != Editor.active()) {
            Editor.activate(document);
        }
        Editor.select(selection);
        workspace.selectionChanged();
    }

}
