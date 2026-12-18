package rspsi.gui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;

import client.IfType;
import rspsi.Document;
import rspsi.Editor;
import rspsi.Interfaces;
import rspsi.library.Asset;
import rspsi.project.Baseline;
import rspsi.project.CacheChange;
import rspsi.project.Project;

/**
 * The Project tab, in the bottom dock: what the open project holds.
 * <ul>
 * <li>Its interfaces, each marked new, changed, deleted or unchanged against the cache.
 * Double-click to open one; right-click to revert it to the cache or take it out.</li>
 * <li>Its changes to the cache's other files (sprites, models, songs, maps), applied with Apply to
 * Cache; right-click to take one back out.</li>
 * <li>References: other things from the Library kept to hand (double-click to inspect).</li>
 * </ul>
 * Things dragged from the Library onto it are added.
 */
public class ProjectPanel extends JPanel {

    /** A row: what it stands for. */
    private record Row(Object item, String text, Baseline.State state) {
        @Override
        public String toString() {
            return text;
        }
    }

    private final Workspace workspace;
    private final JLabel title = new JLabel(" ");
    private final JButton apply = new JButton("Apply to Cache...");
    private final JTree tree = new JTree(new DefaultMutableTreeNode());
    /** Interface states are worked out a moment after edits, not on every one. */
    private final Timer refresh = new Timer(300, e -> rebuild());

    public ProjectPanel(Workspace workspace) {
        super(new BorderLayout());
        this.workspace = workspace;
        refresh.setRepeats(false);

        JPanel top = new JPanel(new BorderLayout());
        top.setBorder(BorderFactory.createEmptyBorder(3, 6, 3, 3));
        top.add(title, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        buttons.add(button("New", "Start a new, empty project", () -> workspace.projectActions.newProject()));
        buttons.add(button("Open...", "Open a saved project", () -> workspace.projectActions.openProject()));
        buttons.add(button("Save", "Save the project (\u2318S / Ctrl+S)", () -> workspace.projectActions.save()));
        apply.setToolTipText("Write the project's changes into the cache (backed up first)");
        apply.addActionListener(e -> workspace.projectActions.apply());
        buttons.add(apply);
        top.add(buttons, BorderLayout.EAST);

        tree.setRootVisible(false);
        tree.setShowsRootHandles(true);
        tree.setCellRenderer(new Renderer());
        tree.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                Row row = rowAt(e);
                if ((row != null) && (e.getClickCount() == 2) && SwingUtilities.isLeftMouseButton(e)) {
                    open(row);
                }
            }

            @Override
            public void mousePressed(MouseEvent e) {
                popup(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                popup(e);
            }

            private void popup(MouseEvent e) {
                Row row = rowAt(e);
                if (e.isPopupTrigger() && (row != null)) {
                    tree.setSelectionPath(tree.getPathForLocation(e.getX(), e.getY()));
                    menu(row).show(tree, e.getX(), e.getY());
                }
            }
        });

        add(top, BorderLayout.NORTH);
        add(new JScrollPane(tree), BorderLayout.CENTER);
        Project.addListener(() -> SwingUtilities.invokeLater(refresh::restart));
        rebuild();
    }

    private static JButton button(String label, String tooltip, Runnable action) {
        JButton button = new JButton(label);
        button.setToolTipText(tooltip);
        button.addActionListener(e -> action.run());
        return button;
    }

    /** After the interfaces change: their marks are worked out again shortly. */
    public void interfacesChanged() {
        refresh.restart();
    }

    /** The tree, for drops from the Library (see LibraryDrag) and tests. */
    JTree tree() {
        return tree;
    }

    /** Lists the project again. */
    void rebuild() {
        Project project = Project.current();
        // Interfaces changed any way (loading a whole interface file, say) are part of the work.
        for (int top : Baseline.changed()) {
            project.addInterface(top);
        }
        int changed = 0;
        DefaultMutableTreeNode root = new DefaultMutableTreeNode();
        DefaultMutableTreeNode interfaces = new DefaultMutableTreeNode();
        for (int top : project.interfaces()) {
            Baseline.State state = Baseline.state(top);
            if (state != Baseline.State.UNCHANGED) {
                changed++;
            }
            IfType iface = Interfaces.get(top);
            String name = (iface == null) ? null : Document.titleOf(iface);
            int from = project.copiedFrom(top);
            interfaces.add(new DefaultMutableTreeNode(new Row(top, top + ((name == null) ? "" : " " + name)
                + ((from >= 0) ? "  (a copy of " + from + ")" : ""), state)));
        }
        interfaces.setUserObject(new Row(null, "Interfaces (" + project.interfaces().size() + ")", null));
        DefaultMutableTreeNode changes = new DefaultMutableTreeNode(new Row(null, "Changes to the cache (" + project.changes().size() + ")", null));
        for (CacheChange change : project.changes()) {
            changes.add(new DefaultMutableTreeNode(new Row(change, change.label(), null)));
        }
        DefaultMutableTreeNode references = new DefaultMutableTreeNode(new Row(null, "References (" + project.references().size() + ")", null));
        for (Project.Reference reference : project.references()) {
            String text = reference.category().singular() + " " + ((reference.group() != null) ? reference.group() + "," : "") + reference.id();
            references.add(new DefaultMutableTreeNode(new Row(reference, text, null)));
        }
        root.add(interfaces);
        root.add(changes);
        root.add(references);
        tree.setModel(new DefaultTreeModel(root));
        for (int i = 0; i < tree.getRowCount(); i++) {
            tree.expandRow(i);
        }

        int pending = changed + project.changes().size();
        title.setText("<html><b>" + CacheActions.escape(project.name()) + "</b>" + (project.isDirty() ? " *" : "")
            + "  <font color=gray>" + ((project.folder() == null) ? "not saved yet" : project.folder().toAbsolutePath().toString())
            + "</font>  " + ((pending == 0) ? "nothing to apply" : pending + ((pending == 1) ? " change" : " changes") + " to apply") + "</html>");
        apply.setEnabled(pending > 0);
        workspace.updateWindowTitle();
    }

    private Row rowAt(MouseEvent e) {
        TreePath path = tree.getPathForLocation(e.getX(), e.getY());
        if (path == null) {
            return null;
        }
        Object node = ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
        return ((node instanceof Row row) && (row.item() != null)) ? row : null;
    }

    private void open(Row row) {
        if ((row.item() instanceof Integer top) && (Interfaces.get(top) != null)) {
            Editor.open(top);
        } else if (row.item() instanceof Project.Reference reference) {
            workspace.inspectAsset(new Asset(reference.category(), reference.id(), reference.group(), "", ""));
        }
    }

    private JPopupMenu menu(Row row) {
        JPopupMenu menu = new JPopupMenu();
        if (row.item() instanceof Integer top) {
            JMenuItem open = new JMenuItem("Open");
            open.setEnabled(Interfaces.get(top) != null);
            open.addActionListener(e -> open(row));
            menu.add(open);
            JMenuItem revert = new JMenuItem((row.state() == Baseline.State.NEW) ? "Revert to Cache (removes it)" : "Revert to Cache");
            revert.setEnabled(row.state() != Baseline.State.UNCHANGED);
            revert.addActionListener(e -> workspace.projectActions.revert(top));
            menu.add(revert);
            JMenuItem remove = new JMenuItem("Take Out of Project");
            remove.addActionListener(e -> workspace.projectActions.removeInterface(top));
            menu.add(remove);
        } else if (row.item() instanceof CacheChange change) {
            JMenuItem remove = new JMenuItem("Take Out of Project");
            remove.addActionListener(e -> {
                Project.current().unqueue(change);
                if (change.kind() == CacheChange.Kind.SPRITE) {
                    workspace.projectActions.refreshMedia();
                }
            });
            menu.add(remove);
        } else if (row.item() instanceof Project.Reference reference) {
            JMenuItem show = new JMenuItem("Show in Inspector");
            show.addActionListener(e -> open(row));
            menu.add(show);
            JMenuItem remove = new JMenuItem("Take Out of Project");
            remove.addActionListener(e -> Project.current().removeReference(reference));
            menu.add(remove);
        }
        return menu;
    }

    /** Rows with their mark against the cache. */
    private static final class Renderer extends DefaultTreeCellRenderer {
        @Override
        public Component getTreeCellRendererComponent(JTree tree, Object value, boolean selected, boolean expanded,
                                                      boolean leaf, int row, boolean focus) {
            super.getTreeCellRendererComponent(tree, value, selected, expanded, leaf, row, focus);
            if (((DefaultMutableTreeNode) value).getUserObject() instanceof Row item) {
                if (item.state() != null) {
                    String mark = switch (item.state()) {
                        case NEW -> "<font color=#2e8b57>+ new</font>";
                        case CHANGED -> "<font color=#d2691e>\u25cf changed</font>";
                        case DELETED -> "<font color=#b00020>\u2212 deleted</font>";
                        case UNCHANGED -> "<font color=gray>unchanged</font>";
                    };
                    setText("<html>" + CacheActions.escape(item.text()) + "  " + (selected ? mark.replaceAll("<font[^>]*>", "<font>") : mark) + "</html>");
                } else if (item.item() instanceof CacheChange) {
                    setForeground(selected ? getForeground() : new Color(0x1f5fbf));
                }
            }
            return this;
        }
    }

}
