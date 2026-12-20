package rspsi.gui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.InputEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.event.MouseMotionListener;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import javax.swing.Icon;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.ToolTipManager;
import javax.swing.event.TreeSelectionEvent;
import javax.swing.plaf.basic.BasicTreeUI;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreeNode;
import javax.swing.tree.TreePath;

import client.IfType;
import rspsi.Document;
import rspsi.Editor;
import rspsi.History;
import rspsi.IfTypeBean;
import rspsi.Interfaces;
import rspsi.scene.SceneLayout;
import rspsi.Selected;

/**
 * The Hierarchy: each open interface as a root, with its layers (each container's children, in
 * layer order) under it.
 * <ul>
 * <li>Selecting nodes selects those objects for editing; selecting inside another interface
 * switches to it. Selecting in the Scene selects here too.</li>
 * <li>The eye at the start of each layer hides or shows it in the Scene (editor-only, not saved).</li>
 * <li>Layers can be dragged to reorder them (a line shows where they will go), or onto a
 * container's row to move them into it, keeping their place on screen. One undoable step;
 * Escape cancels the drag.</li>
 * <li>The search box finds layers by ID, type, text or image name; Enter finds the next one.</li>
 * </ul>
 */
public class HierarchyPanel extends JPanel {

    /**
     * What a node stands for: an open interface ({@code layer} -1), or one layer of a container
     * in it. Shown by its label.
     */
    private record Node(Document document, IfType parent, int layer, int parentLayer, int id, String label) {

        boolean isMissing() {
            return Interfaces.get(id) == null;
        }

        boolean isWhole() {
            return layer == -1;
        }

        Selected toSelected() {
            IfType component = Interfaces.get(id);
            return isWhole() ? Selected.whole(component) : new Selected(component, parent, layer, parentLayer);
        }

        @Override
        public String toString() {
            return label;
        }

    }

    /** The width of the eye at the start of each layer's row. */
    private static final int EYE_WIDTH = 16;

    private final Workspace workspace;
    private final JTree tree = new JTree(new DefaultMutableTreeNode("Open interfaces")) {
        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            paintDrop(g);
        }
    };
    private final JTextField search = new JTextField();
    /** True while the tree is rebuilt or its selection set by the editor, not the user. */
    private boolean updating;

    public HierarchyPanel(Workspace workspace) {
        super(new BorderLayout());
        this.workspace = workspace;
        tree.setRootVisible(false);
        tree.setShowsRootHandles(true);
        tree.addTreeSelectionListener(this::selectionChanged);
        tree.setCellRenderer(new Renderer());
        ToolTipManager.sharedInstance().registerComponent(tree);
        installMouseHandler();

        search.putClientProperty("JTextField.placeholderText", "Search layers");
        search.putClientProperty("JTextField.variant", "search");
        search.setToolTipText("Find layers by ID, type, text or image name: Enter finds the next one (\u2318F / Ctrl+F)");
        search.addActionListener(e -> findNext());

        add(search, BorderLayout.NORTH);
        add(new JScrollPane(tree), BorderLayout.CENTER);
        setPreferredSize(new Dimension(260, 400));
    }

    /** The tree component. */
    public JTree getTree() {
        return tree;
    }

    /** Moves the keyboard to the search box (Cmd/Ctrl+F). */
    public void focusSearch() {
        search.requestFocusInWindow();
        search.selectAll();
    }

    /** Shows "Nothing loaded" again (used when every interface is replaced). */
    public void reset() {
        update();
    }

    /** Rebuilds the tree for the open interfaces, keeping which nodes are selected and expanded. */
    public void update() {
        Set<String> selected = new HashSet<>();
        Set<String> expanded = new HashSet<>();
        remember((DefaultMutableTreeNode) tree.getModel().getRoot(), "", selected, expanded);

        DefaultMutableTreeNode root = new DefaultMutableTreeNode("Open interfaces");
        for (Document document : Editor.documents()) {
            IfType top = document.root;
            String label = top.id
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

    }

    /** Opens the active interface's root and scrolls to it; selects its selection if the tree shows another's. */
    public void showActive() {
        DefaultMutableTreeNode documentNode = documentNode(Editor.active());
        if (documentNode == null) {
            return;
        }
        TreePath documentPath = new TreePath(documentNode.getPath());
        tree.expandPath(documentPath);
        reveal(documentPath);
        if (!selectionIsIn(Editor.active())) {
            showSelection();
        }
    }

    /** Selects in the tree what is selected in the active interface (after selecting in the Scene). */
    public void showSelection() {
        Document document = Editor.active();
        DefaultMutableTreeNode documentNode = documentNode(document);
        if (documentNode == null) {
            return;
        }
        List<TreePath> paths = new ArrayList<>();
        for (Selected selected : document.selection) {
            DefaultMutableTreeNode node = selected.isWhole() ? documentNode : find(documentNode, selected);
            if (node != null) {
                paths.add(new TreePath(node.getPath()));
            }
        }
        if (paths.isEmpty()) {
            paths.add(new TreePath(documentNode.getPath()));
        }
        boolean was = updating;
        updating = true;
        try {
            tree.setSelectionPaths(paths.toArray(new TreePath[0]));
            reveal(paths.get(0));
        } finally {
            updating = was;
        }
    }

    /**
     * Opens the path's parents and scrolls the tree up or down to it, keeping the left edge (and
     * the eyes) in view, which {@link JTree#scrollPathToVisible} would scroll away from.
     */
    private void reveal(TreePath path) {
        tree.makeVisible(path);
        Rectangle bounds = tree.getPathBounds(path);
        if (bounds != null) {
            tree.scrollRectToVisible(new Rectangle(0, bounds.y, 1, bounds.height));
        }
    }

    private DefaultMutableTreeNode documentNode(Document document) {
        if (document == null) {
            return null;
        }
        DefaultMutableTreeNode root = (DefaultMutableTreeNode) tree.getModel().getRoot();
        for (int i = 0; i < root.getChildCount(); i++) {
            DefaultMutableTreeNode documentNode = (DefaultMutableTreeNode) root.getChildAt(i);
            if (((Node) documentNode.getUserObject()).document() == document) {
                return documentNode;
            }
        }
        return null;
    }

    /** The node for a selected layer under an interface's node, or null. */
    private static DefaultMutableTreeNode find(DefaultMutableTreeNode documentNode, Selected selected) {
        Enumeration<TreeNode> nodes = documentNode.preorderEnumeration();
        while (nodes.hasMoreElements()) {
            DefaultMutableTreeNode node = (DefaultMutableTreeNode) nodes.nextElement();
            if ((node.getUserObject() instanceof Node layer) && !layer.isWhole()
                && (layer.parent() == selected.parent()) && (layer.layer() == selected.layer())) {
                return node;
            }
        }
        return null;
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

    /* Visibility (the eye) */

    /** Toggles a layer's visibility in the Scene if its eye was clicked; returns whether it was. */
    private boolean toggleEye(MouseEvent event) {
        TreePath path = tree.getPathForLocation(event.getX(), event.getY());
        if (path == null) {
            return false;
        }
        Rectangle bounds = tree.getPathBounds(path);
        if ((bounds == null) || (event.getX() >= (bounds.x + EYE_WIDTH))
            || !(((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject() instanceof Node node)
            || node.isWhole()) {
            return false;
        }
        node.document().setHidden(node.id(), !node.document().hidden.contains(node.id()));
        workspace.setHovered(null);
        workspace.updateInterfaces();
        tree.repaint();
        return true;
    }

    /** Draws each layer with its eye, and greys out hidden ones. */
    private static final class Renderer extends DefaultTreeCellRenderer {

        @Override
        public Component getTreeCellRendererComponent(JTree tree, Object value, boolean selected, boolean expanded,
                                                      boolean leaf, int row, boolean focus) {
            super.getTreeCellRendererComponent(tree, value, selected, expanded, leaf, row, focus);
            setToolTipText(null);
            if ((((DefaultMutableTreeNode) value).getUserObject() instanceof Node node) && node.isWhole() && node.document().dirty) {
                setText("* " + getText()); // unsaved edits, as on its tab
            }
            if ((((DefaultMutableTreeNode) value).getUserObject() instanceof Node node) && !node.isWhole()) {
                boolean hidden = node.document().hidden.contains(node.id());
                setIcon(new EyeIcon(!hidden, getIcon()));
                if (hidden && !selected) {
                    setForeground(Color.GRAY);
                }
                setToolTipText(hidden ? "Hidden in the Scene (click the eye to show it)" : "Click the eye to hide it in the Scene");
            }
            return this;
        }

    }

    /** An eye (open, or crossed out) followed by the node's usual icon. */
    private record EyeIcon(boolean open, Icon icon) implements Icon {

        @Override
        public void paintIcon(Component component, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int middle = y + (getIconHeight() / 2);
            g2.setColor(open ? new Color(80, 80, 80) : new Color(170, 170, 170));
            g2.drawOval(x + 1, middle - 4, 12, 8);
            if (open) {
                g2.fillOval(x + 5, middle - 2, 4, 4);
            } else {
                g2.drawLine(x + 2, middle + 5, x + 12, middle - 5);
            }
            if (icon != null) {
                icon.paintIcon(component, g2, x + EYE_WIDTH, y + ((getIconHeight() - icon.getIconHeight()) / 2));
            }
            g2.dispose();
        }

        @Override
        public int getIconWidth() {
            return EYE_WIDTH + ((icon == null) ? 0 : icon.getIconWidth());
        }

        @Override
        public int getIconHeight() {
            return Math.max(12, (icon == null) ? 0 : icon.getIconHeight());
        }

    }

    /* Search */

    /** Selects the next layer (after the selected one, wrapping round) matching the search text. */
    private void findNext() {
        String query = search.getText().trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) {
            return;
        }
        List<DefaultMutableTreeNode> nodes = new ArrayList<>();
        Enumeration<TreeNode> all = ((DefaultMutableTreeNode) tree.getModel().getRoot()).preorderEnumeration();
        while (all.hasMoreElements()) {
            DefaultMutableTreeNode node = (DefaultMutableTreeNode) all.nextElement();
            if (node.getUserObject() instanceof Node) {
                nodes.add(node);
            }
        }
        if (nodes.isEmpty()) {
            return;
        }
        TreePath current = tree.getLeadSelectionPath();
        int start = (current == null) ? -1 : nodes.indexOf((DefaultMutableTreeNode) current.getLastPathComponent());
        for (int i = 1; i <= nodes.size(); i++) {
            DefaultMutableTreeNode node = nodes.get((start + i) % nodes.size());
            if (matches((Node) node.getUserObject(), query)) {
                TreePath path = new TreePath(node.getPath());
                tree.setSelectionPath(path);
                reveal(path);
                return;
            }
        }
        Toolkit.getDefaultToolkit().beep();
    }

    /** Whether a node's label (ID, position, type) or its text, option, tooltip or image names contain the query. */
    private static boolean matches(Node node, String query) {
        if (node.label().toLowerCase(Locale.ROOT).contains(query)) {
            return true;
        }
        IfType iface = Interfaces.get(node.id());
        if (iface == null) {
            return false;
        }
        for (String text : new String[]{iface.text, iface.activeText, iface.option, iface.tooltip, iface.imageName, iface.activeImageName}) {
            if ((text != null) && text.toLowerCase(Locale.ROOT).contains(query)) {
                return true;
            }
        }
        return false;
    }

    /* Drag and drop */

    /** Where dropped layers go: a container in an interface, and the layer to insert them at. */
    private record Target(Document document, IfType container, int index) {
    }

    /**
     * A drop the mouse is over: where the layers would go, and the mark showing it (a line
     * between rows, or a box round a container's row when dropping into it).
     */
    private record Drop(Target target, Rectangle mark, boolean into) {
    }

    /** How far (pixels) the mouse must move with the button down before a drag starts. */
    private static final int DRAG_THRESHOLD = 5;

    /** Where the button went down on a row, or null. */
    private Point pressPoint;
    private TreePath pressPath;
    /**
     * Whether the press was on a row of a multiple selection, whose selecting is left until the
     * button comes up: a drag moves the whole selection, a click selects just that row.
     */
    private boolean deferredSelect;
    /** The layers being dragged, or null when not dragging. */
    private List<Node> dragged;
    /** Where they would be dropped now, or null if not anywhere they can go. */
    private Drop drop;

    /**
     * Handles the mouse ahead of the tree's own listeners: the eyes, and dragging layers. Moving
     * layers is done here rather than with Swing's drag and drop, which hands the dragged data
     * through the system (copying it by serialization) and is not needed within one tree.
     */
    private void installMouseHandler() {
        MouseAdapter handler = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                pressed(event);
            }

            @Override
            public void mouseDragged(MouseEvent event) {
                dragged(event);
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                released(event);
            }
        };
        MouseListener[] others = tree.getMouseListeners();
        for (MouseListener other : others) {
            tree.removeMouseListener(other);
        }
        tree.addMouseListener(handler);
        for (MouseListener other : others) {
            tree.addMouseListener(other);
        }
        MouseMotionListener[] motions = tree.getMouseMotionListeners();
        for (MouseMotionListener other : motions) {
            tree.removeMouseMotionListener(other);
        }
        tree.addMouseMotionListener(handler);
        for (MouseMotionListener other : motions) {
            tree.addMouseMotionListener(other);
        }
        tree.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent event) {
                if ((event.getKeyCode() == KeyEvent.VK_ESCAPE) && (dragged != null)) {
                    endDrag();
                    event.consume();
                }
            }
        });
    }

    private void pressed(MouseEvent event) {
        endDrag();
        if (event.isPopupTrigger() || SwingUtilities.isRightMouseButton(event)) {
            showMenu(event);
            event.consume();
            return;
        }
        if (!SwingUtilities.isLeftMouseButton(event)) {
            return;
        }
        if (toggleEye(event)) {
            event.consume();
            return;
        }
        pressPath = tree.getPathForLocation(event.getX(), event.getY());
        pressPoint = (pressPath == null) ? null : event.getPoint();
        boolean modifiers = (event.getModifiersEx() & (InputEvent.SHIFT_DOWN_MASK | EditorMenuBar.MENU_MASK)) != 0;
        if ((pressPath != null) && !modifiers && tree.isPathSelected(pressPath) && (tree.getSelectionCount() > 1)) {
            deferredSelect = true;
            tree.requestFocusInWindow();
            event.consume(); // keep the selection, in case this starts a drag
        }
    }

    /**
     * A right-click on a row: selects it, unless it is selected already, and opens the component
     * menu (see {@link ComponentMenu}), adding inside a container's row or after a layer's.
     */
    private void showMenu(MouseEvent event) {
        TreePath path = tree.getPathForLocation(event.getX(), event.getY());
        if ((path == null) || !(((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject() instanceof Node node)
            || node.isMissing()) {
            return;
        }
        tree.requestFocusInWindow();
        if (!tree.isPathSelected(path)) {
            tree.setSelectionPath(path);
        }
        LibraryTarget target = libraryTargetAt(event.getPoint());
        ComponentMenu.Place place = (target == null) ? null : new ComponentMenu.Place(target.document(), target.container(),
            target.containerLayer(), target.index(), target.x(), target.y(), target.into());
        ComponentMenu.show(workspace, tree, event.getX(), event.getY(), place);
    }

    private void dragged(MouseEvent event) {
        if (pressPoint == null) {
            return;
        }
        if (dragged == null) {
            if (pressPoint.distance(event.getPoint()) < DRAG_THRESHOLD) {
                return;
            }
            List<Node> layers = selectedLayers();
            if (layers.isEmpty()) {
                pressPoint = null; // the interface itself cannot be moved
                return;
            }
            dragged = layers;
            deferredSelect = false;
            tree.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        }
        drop = dropAt(event.getPoint());
        tree.setCursor(Cursor.getPredefinedCursor((drop == null) ? Cursor.DEFAULT_CURSOR : Cursor.MOVE_CURSOR));
        // Scroll when dragging past the top or bottom of what is in view.
        tree.scrollRectToVisible(new Rectangle(event.getX(), event.getY() - 10, 1, 20));
        tree.repaint();
        event.consume();
    }

    private void released(MouseEvent event) {
        if (dragged != null) {
            List<Node> moving = dragged;
            Drop target = drop;
            endDrag();
            event.consume();
            if (target != null) {
                move(moving, target.target());
            }
        } else if (deferredSelect && (pressPath != null) && SwingUtilities.isLeftMouseButton(event)) {
            tree.setSelectionPath(pressPath);
        }
        pressPoint = null;
        pressPath = null;
        deferredSelect = false;
    }

    /** Stops any drag, moving nothing. */
    private void endDrag() {
        boolean was = dragged != null;
        dragged = null;
        drop = null;
        pressPoint = null;
        deferredSelect = false;
        if (was) {
            tree.setCursor(Cursor.getDefaultCursor());
            tree.repaint();
        }
    }

    /** The selected layers (not interfaces, nor missing ones), in tree order. */
    private List<Node> selectedLayers() {
        List<Node> layers = new ArrayList<>();
        TreePath[] paths = tree.getSelectionPaths();
        if (paths == null) {
            return layers;
        }
        Arrays.sort(paths, Comparator.comparingInt(tree::getRowForPath));
        for (TreePath path : paths) {
            if ((((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject() instanceof Node node)
                && !node.isWhole() && !node.isMissing()) {
                layers.add(node);
            }
        }
        return layers;
    }

    /**
     * Where the dragged layers would go if dropped at a point, as in Unity's Hierarchy: on the
     * top or bottom edge of a row, before or after that layer; on the middle of a container's
     * row, into it (on top of its other layers); just below an open container, as its first
     * layer. Null if they cannot go there: into another interface, into one of themselves, or
     * back where they are.
     */
    private Drop dropAt(Point point) {
        int row = tree.getClosestRowForLocation(point.x, point.y);
        if (row < 0) {
            return null;
        }
        TreePath path = tree.getPathForRow(row);
        Rectangle bounds = tree.getRowBounds(row);
        if (!(((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject() instanceof Node node)) {
            return null;
        }
        IfType component = Interfaces.get(node.id());
        boolean container = (component != null) && (component.type == IfType.TYPE_PARENT) && (component.childID != null);
        int edge = Math.max(3, bounds.height / 4);
        boolean above = point.y < (bounds.y + edge);
        boolean below = point.y >= ((bounds.y + bounds.height) - edge);
        int width = tree.getWidth();
        int childIndent = (tree.getUI() instanceof BasicTreeUI ui) ? (ui.getLeftChildIndent() + ui.getRightChildIndent()) : 20;

        Target target;
        Rectangle mark;
        boolean into = false;
        if (node.isWhole() || (container && !above && !below)) {
            target = new Target(node.document(), component, component.childID.length);
            mark = new Rectangle(bounds.x, bounds.y, width - bounds.x - 1, bounds.height - 1);
            into = true;
        } else if (container && below && tree.isExpanded(path) && (component.childID.length > 0)) {
            target = new Target(node.document(), component, 0);
            mark = line(bounds.x + childIndent, bounds.y + bounds.height, width);
        } else if (above || (!below && (point.y < (bounds.y + (bounds.height / 2))))) {
            target = new Target(node.document(), node.parent(), node.layer());
            mark = line(bounds.x, bounds.y, width);
        } else {
            target = new Target(node.document(), node.parent(), node.layer() + 1);
            mark = line(bounds.x, bounds.y + bounds.height, width);
        }
        return isAllowed(target) ? new Drop(target, mark, into) : null;
    }

    private static Rectangle line(int x, int y, int width) {
        return new Rectangle(x, y - 1, Math.max(1, width - x), 2);
    }

    private boolean isAllowed(Target target) {
        for (Node layer : dragged) {
            if ((layer.document() != target.document())
                || Interfaces.contains(Interfaces.get(layer.id()), target.container().id)) {
                return false;
            }
        }
        if (dragged.size() == 1) {
            Node layer = dragged.get(0);
            if ((layer.parent() == target.container())
                && ((target.index() == layer.layer()) || (target.index() == (layer.layer() + 1)))) {
                return false; // where it is already
            }
        }
        return true;
    }

    /* Drops from the Library (see LibraryDrag) */

    /**
     * Where something dragged from the Library would go: into a container (on top), or after a
     * layer (at its place), with the mark to show it.
     */
    record LibraryTarget(Document document, IfType container, int containerLayer, int index, int x, int y,
                         Rectangle mark, boolean into) {
    }

    /** The mark for a Library drag over the tree, or null. */
    private Rectangle libraryMark;
    private boolean libraryInto;

    /** Where a Library drop at a point in the tree would go, or null. */
    LibraryTarget libraryTargetAt(Point point) {
        int row = tree.getClosestRowForLocation(point.x, point.y);
        if (row < 0) {
            return null;
        }
        Rectangle bounds = tree.getRowBounds(row);
        if (!(((DefaultMutableTreeNode) tree.getPathForRow(row).getLastPathComponent()).getUserObject() instanceof Node node)) {
            return null;
        }
        IfType component = Interfaces.get(node.id());
        if (node.isWhole() || ((component != null) && (component.type == IfType.TYPE_PARENT) && (component.childID != null))) {
            if ((component == null) || (component.childID == null)) {
                return null;
            }
            return new LibraryTarget(node.document(), component, node.isWhole() ? -1 : node.layer(), component.childID.length, 0, 0,
                new Rectangle(bounds.x, bounds.y, tree.getWidth() - bounds.x - 1, bounds.height - 1), true);
        }
        IfType parent = node.parent();
        return new LibraryTarget(node.document(), parent, node.parentLayer(), node.layer() + 1,
            parent.childX[node.layer()], parent.childY[node.layer()], line(bounds.x, bounds.y + bounds.height, tree.getWidth()), false);
    }

    /** Shows (or, with null, hides) where a Library drop would go. */
    void setDropHint(Rectangle mark, boolean into) {
        if (!java.util.Objects.equals(mark, libraryMark) || (into != libraryInto)) {
            libraryMark = mark;
            libraryInto = into;
            tree.repaint();
        }
    }

    /** Draws where a drag would drop. */
    private void paintDrop(Graphics g) {
        Rectangle library = libraryMark;
        if (library != null) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setColor(DROP_COLOR);
            if (libraryInto) {
                g2.drawRect(library.x, library.y, library.width, library.height);
            } else {
                g2.fillRect(library.x, library.y, library.width, library.height);
            }
            g2.dispose();
        }
        Drop shown = drop;
        if ((dragged == null) || (shown == null)) {
            return;
        }
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setColor(DROP_COLOR);
        Rectangle mark = shown.mark();
        if (shown.into()) {
            g2.drawRect(mark.x, mark.y, mark.width, mark.height);
        } else {
            g2.fillRect(mark.x, mark.y, mark.width, mark.height);
            g2.fillOval(mark.x - 3, mark.y - 2, 6, 6);
        }
        g2.dispose();
    }

    private static final Color DROP_COLOR = new Color(0x33, 0x99, 0xff);

    /**
     * Takes the layers out of their containers and inserts them, in their order, at the target,
     * as one undoable step. A layer moved into another container keeps its place on screen.
     */
    private void move(List<Node> layers, Target target) {
        if (Editor.active() != target.document()) {
            Editor.activate(target.document());
        }
        // Where everything is on screen now.
        SceneLayout layout = workspace.sceneLayout();
        SceneLayout.Placed into = null;
        if (layout != null) {
            if (target.container() == target.document().root) {
                into = layout.root();
            } else {
                for (SceneLayout.Placed placed : layout.all()) {
                    if (placed.selected().component() == target.container()) {
                        into = placed;
                        break;
                    }
                }
            }
        }
        SceneLayout.Placed intoPlace = into;

        // Remove from the end of each container first, so the other layers' indices still hold.
        List<Node> ordered = new ArrayList<>(layers);
        ordered.sort(Comparator.comparingInt(Node::layer).reversed());
        Set<Integer> touched = new HashSet<>();
        for (Node layer : ordered) {
            touched.add(layer.parent().id);
        }
        touched.add(target.container().id);

        int[] inserted = new int[2];
        History.record(layers.size() == 1 ? "Move layer" : "Move layers", List.copyOf(touched), () -> {
            int index = target.index();
            List<int[]> moving = new ArrayList<>();
            for (Node layer : ordered) {
                IfType parent = layer.parent();
                IfType child = Interfaces.get(layer.id());
                int x = parent.childX[layer.layer()];
                int y = parent.childY[layer.layer()];
                if ((parent != target.container()) && (layout != null) && (intoPlace != null)) {
                    SceneLayout.Placed from = layout.find(new Selected(child, parent, layer.layer(), layer.parentLayer()));
                    if (from != null) {
                        x = from.bounds().x - child.x - intoPlace.bounds().x;
                        y = (from.bounds().y - child.y - intoPlace.bounds().y) + scroll(target.container());
                    }
                }
                Interfaces.removeChild(parent, layer.layer());
                if ((parent == target.container()) && (layer.layer() < index)) {
                    index--; // the layers after it moved down by one
                }
                moving.add(0, new int[]{layer.id(), x, y});
            }
            inserted[0] = index;
            for (int[] layer : moving) {
                Interfaces.insertChild(target.container(), index++, layer[0], layer[1], layer[2]);
            }
            inserted[1] = index;
        });

        // Select the moved layers where they are now.
        List<Selected> selection = new ArrayList<>();
        int parentLayer = parentLayerOf(target);
        for (int layer = inserted[0]; layer < inserted[1]; layer++) {
            selection.add(new Selected(Interfaces.get(target.container().childID[layer]), target.container(), layer, parentLayer));
        }
        Editor.select(selection);
        update();
        DefaultMutableTreeNode documentNode = documentNode(target.document());
        DefaultMutableTreeNode containerNode = (parentLayer == -1) ? documentNode : containerNode(documentNode, target.container());
        if (containerNode != null) {
            tree.expandPath(new TreePath(containerNode.getPath()));
        }
        showSelection();
        workspace.selectionChanged();
    }

    /** How far a container is scrolled, as the client draws it. */
    private static int scroll(IfType container) {
        return Math.max(0, Math.min(container.scrollPosition, container.scrollableHeight - container.height));
    }

    /** The node of a container under an interface's node, or null. */
    private static DefaultMutableTreeNode containerNode(DefaultMutableTreeNode documentNode, IfType container) {
        Enumeration<TreeNode> nodes = documentNode.preorderEnumeration();
        while (nodes.hasMoreElements()) {
            DefaultMutableTreeNode node = (DefaultMutableTreeNode) nodes.nextElement();
            if ((node.getUserObject() instanceof Node layer) && !layer.isWhole() && (layer.id() == container.id)) {
                return node;
            }
        }
        return null;
    }

    /** The target container's layer in its own parent, or -1 if it is the interface itself. */
    private int parentLayerOf(Target target) {
        if (target.container() == target.document().root) {
            return -1;
        }
        DefaultMutableTreeNode node = containerNode(documentNode(target.document()), target.container());
        return (node == null) ? -1 : ((Node) node.getUserObject()).layer();
    }

}
