package rspsi.gui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTree;
import javax.swing.event.TableModelEvent;
import javax.swing.table.DefaultTableModel;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;

import client.IfType;
import rspsi.Editor;
import rspsi.History;
import rspsi.Interfaces;
import rspsi.Selected;

/**
 * The Inspector's Scripts tab: edits the selected object's client scripts, which decide when it is shown
 * or which state it is in. Each script ({@link IfType#scripts}) is a list of instructions; each
 * comparison pairs a {@link IfType#scriptComparator} with a {@link IfType#scriptOperand}.
 *
 * <p>Edits are kept here until Apply writes them to the interface; Cancel discards them.
 */
public class ScriptEditor extends JPanel {

    /** A list the editor shows: all scripts, one script, the operands or the comparators. */
    private enum Section {
        SCRIPTS("scripts"), SCRIPT("scripts"), OPERANDS("scriptOperand"), COMPARATORS("scriptComparator");

        final String label;

        Section(String label) {
            this.label = label;
        }
    }

    /** A tree node: which list it shows, and for one script, its index. */
    private record Node(Section list, int script) {
        @Override
        public String toString() {
            return (list == Section.SCRIPT) ? list.label + "[" + script + "]" : list.label;
        }
    }

    private final Workspace workspace;
    private final JLabel idLabel = new JLabel("");
    private final JTree tree = new JTree();
    private final JTable table = new JTable();

    /** The interface being edited, or null. */
    private IfType editing;
    /** The edited values, as typed. */
    private List<List<String>> scripts = new ArrayList<>();
    private List<String> operands = new ArrayList<>();
    private List<String> comparators = new ArrayList<>();
    /** The tree row selected, kept when the tree is rebuilt. */
    private int selectedRow;

    public ScriptEditor(Workspace workspace) {
        super(new BorderLayout(4, 4));
        this.workspace = workspace;
        setMinimumSize(new Dimension(425, 250));

        JPanel title = new JPanel(new BorderLayout());
        title.add(new JLabel("Script Editor"), BorderLayout.WEST);
        title.add(idLabel, BorderLayout.EAST);

        tree.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
        tree.setModel(new DefaultTreeModel(new DefaultMutableTreeNode("Script Config")));
        tree.addTreeSelectionListener(e -> showSelectedList());
        JScrollPane treePane = new JScrollPane(tree);
        treePane.setPreferredSize(new Dimension(174, 175));

        JScrollPane tablePane = new JScrollPane(table);
        tablePane.setPreferredSize(new Dimension(133, 175));
        showValues(null);

        JPanel lists = new JPanel(new BorderLayout(4, 4));
        lists.add(treePane, BorderLayout.CENTER);
        lists.add(tablePane, BorderLayout.EAST);

        JPanel actions = new JPanel(new GridLayout(0, 1, 0, 4));
        actions.setBorder(BorderFactory.createTitledBorder("Actions:"));
        actions.add(button("Apply", this::apply));
        actions.add(button("Cancel", this::cancel));
        actions.add(button("Insert", this::insert));
        actions.add(button("Remove", this::remove));
        JPanel actionsColumn = new JPanel(new BorderLayout());
        actionsColumn.add(actions, BorderLayout.NORTH);

        add(title, BorderLayout.NORTH);
        add(lists, BorderLayout.CENTER);
        add(actionsColumn, BorderLayout.EAST);
    }

    private static JButton button(String label, Runnable action) {
        JButton button = new JButton(label);
        button.addActionListener(e -> action.run());
        return button;
    }

    /** Shows the first selected object's scripts. */
    public void update() {
        Selected selected = Editor.firstSelected();
        if ((selected == null) || (selected.component() == null)) {
            editing = null;
            idLabel.setText("");
            scripts = new ArrayList<>();
            operands = new ArrayList<>();
            comparators = new ArrayList<>();
            showValues(null);
            rebuildTree();
            return;
        }
        editing = selected.component();
        idLabel.setText(Integer.toString(editing.id));
        load();
        showValues(null);
        rebuildTree();
    }

    /** Reads the interface's script values into the editor. */
    private void load() {
        scripts = new ArrayList<>();
        if (editing.scripts != null) {
            for (int[] script : editing.scripts) {
                scripts.add(toStrings(script));
            }
        }
        operands = toStrings(editing.scriptOperand);
        comparators = toStrings(editing.scriptComparator);
    }

    private static List<String> toStrings(int[] values) {
        List<String> strings = new ArrayList<>();
        if (values != null) {
            for (int value : values) {
                strings.add(Integer.toString(value));
            }
        }
        return strings;
    }

    /**
     * Writes the edited values to the interface. Nothing changes unless every value is a number
     * and there are as many operands as comparators (each comparison pairs one of each).
     */
    private void apply() {
        if (editing == null) {
            return;
        }

        int[][] newScripts = new int[scripts.size()][];
        int[] newOperands;
        int[] newComparators;
        try {
            for (int script = 0; script < newScripts.length; script++) {
                newScripts[script] = parseAll(scripts.get(script));
            }
            newOperands = parseAll(operands);
            newComparators = parseAll(comparators);
        } catch (NumberFormatException e) {
            workspace.showMessage("Every value must be a whole number. Nothing was applied.");
            return;
        }

        if (newOperands.length != newComparators.length) {
            workspace.showMessage("scriptOperand has " + newOperands.length + " values but scriptComparator has "
                + newComparators.length + ".\nEach comparison needs one of each. Nothing was applied.");
            return;
        }

        IfType target = editing;
        History.record("Edit scripts", List.of(target.id), () -> {
            synchronized (Interfaces.LOCK) {
                target.scripts = newScripts;
                target.scriptOperand = newOperands;
                target.scriptComparator = newComparators;
            }
        });
        workspace.updateInterfaces();
    }

    private static int[] parseAll(List<String> values) {
        int[] parsed = new int[values.size()];
        for (int i = 0; i < parsed.length; i++) {
            String value = values.get(i);
            parsed[i] = Integer.parseInt((value == null) ? "" : value.trim());
        }
        return parsed;
    }

    /** Discards unapplied edits: reloads the values from the interface. */
    private void cancel() {
        if (editing == null) {
            return;
        }
        load();
        showValues(null);
        rebuildTree();
    }

    /** Adds a value (0) to the selected list, or a new script (holding 0) to the scripts. */
    private void insert() {
        Node node = selectedNode();
        if ((editing == null) || (node == null)) {
            return;
        }
        if (node.list() == Section.SCRIPTS) {
            scripts.add(new ArrayList<>(List.of("0")));
            rebuildTree();
            return;
        }
        List<String> values = values(node);
        values.add("0");
        showValues(values);
    }

    /** Removes the last value of the selected list, or the last script. */
    private void remove() {
        Node node = selectedNode();
        if ((editing == null) || (node == null)) {
            return;
        }
        if (node.list() == Section.SCRIPTS) {
            if (!scripts.isEmpty()) {
                scripts.remove(scripts.size() - 1);
                rebuildTree();
            }
            return;
        }
        List<String> values = values(node);
        if (!values.isEmpty()) {
            values.remove(values.size() - 1);
            showValues(values);
        }
    }

    /** The values a node lists (null for the scripts folder, or a script that no longer exists). */
    private List<String> values(Node node) {
        return switch (node.list()) {
            case SCRIPT -> (node.script() < scripts.size()) ? scripts.get(node.script()) : null;
            case OPERANDS -> operands;
            case COMPARATORS -> comparators;
            case SCRIPTS -> null;
        };
    }

    private Node selectedNode() {
        TreePath path = tree.getSelectionPath();
        if (path == null) {
            return null;
        }
        Object value = ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
        return (value instanceof Node node) ? node : null;
    }

    /** Rebuilds the tree, keeping the selected row. */
    private void rebuildTree() {
        DefaultMutableTreeNode root = new DefaultMutableTreeNode("Script Config");
        DefaultMutableTreeNode scriptsNode = new DefaultMutableTreeNode(new Node(Section.SCRIPTS, -1));
        for (int script = 0; script < scripts.size(); script++) {
            scriptsNode.add(new DefaultMutableTreeNode(new Node(Section.SCRIPT, script)));
        }
        root.add(scriptsNode);
        root.add(new DefaultMutableTreeNode(new Node(Section.OPERANDS, -1)));
        root.add(new DefaultMutableTreeNode(new Node(Section.COMPARATORS, -1)));

        int row = selectedRow;
        tree.setModel(new DefaultTreeModel(root));
        tree.expandRow(1);
        tree.setSelectionRow(row);
    }

    /** Shows the selected list's values in the table. */
    private void showSelectedList() {
        if (editing == null) {
            return;
        }
        if (tree.getMinSelectionRow() > -1) {
            selectedRow = tree.getMinSelectionRow();
        }
        Node node = selectedNode();
        showValues((node == null) ? null : values(node));
    }

    /** Shows values in the table, one per row, writing edits back to the list. */
    private void showValues(List<String> values) {
        if (values == null) {
            table.setModel(new DefaultTableModel(0, 0));
            return;
        }

        DefaultTableModel model = new DefaultTableModel(new String[]{"Values"}, 0);
        for (String value : values) {
            model.addRow(new Object[]{value});
        }
        model.addTableModelListener(event -> {
            int row = event.getFirstRow();
            if ((event.getType() == TableModelEvent.UPDATE) && (row >= 0) && (row < values.size())) {
                Object value = model.getValueAt(row, 0);
                if (value != null) {
                    values.set(row, value.toString());
                }
            }
        });
        table.setModel(model);
    }

}
