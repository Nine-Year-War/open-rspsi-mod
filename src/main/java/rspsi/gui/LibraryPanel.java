package rspsi.gui;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Image;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.ImageIcon;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;

import rspsi.Editor;
import rspsi.Log;
import rspsi.library.Asset;
import rspsi.library.Category;
import rspsi.library.Library;
import rspsi.library.Previews;

/**
 * The Library, in the bottom dock: everything in the cache, by category, with a search.
 * <ul>
 * <li>Categories are on the left; the search box matches IDs ("5292"), ranges ("5290-5300"),
 * names, and the text in interfaces. "All categories" searches everything.</li>
 * <li>Most categories list as a table; sprites and textures as a grid of pictures.</li>
 * <li>Clicking something shows it in the Inspector (read-only).
 * Double-clicking (or Enter) opens it: an interface in a tab, a sprite in the Sprite Previewer;
 * anything else is shown in the Inspector.</li>
 * <li>Dragging something into the Scene, the Hierarchy or an Inspector field uses it there (see
 * {@link LibraryDrag}).</li>
 * </ul>
 * The Library only reads the cache; nothing here changes it.
 */
public class LibraryPanel extends JPanel {

    private static final int THUMBNAIL = 56;
    private static final int SEARCH_DELAY = 250;

    private final Workspace workspace;
    /** Adding to the cache and removing from it (right-click). */
    final CacheActions cacheActions;
    private final DefaultListModel<Category> categoryModel = new DefaultListModel<>();
    private final JList<Category> categories = new JList<>(categoryModel);
    private final Map<Category, Integer> counts = new EnumMap<>(Category.class);
    private final JTextField search = new JTextField();
    private final JCheckBox all = new JCheckBox("All categories");
    private final JLabel status = new JLabel(" ");
    private final ResultsModel results = new ResultsModel();
    private final JTable table = new JTable(results);
    private final DefaultListModel<Asset> gridModel = new DefaultListModel<>();
    private final JList<Asset> grid = new JList<>(gridModel);
    private final CardLayout cards = new CardLayout();
    private final JPanel resultsPanel = new JPanel(cards);
    private final Timer searchTimer = new Timer(SEARCH_DELAY, e -> runSearch());

    /** Pictures for the grid and item icons for the table, as they are drawn. */
    private final Map<Asset, ImageIcon> pictures = new ConcurrentHashMap<>();
    private final Set<Asset> drawing = ConcurrentHashMap.newKeySet();
    /** Dragging assets out of the table and the grid. */
    private LibraryDrag tableDrag;
    private LibraryDrag gridDrag;
    /** Which search is current, so an older one finishing late is ignored. */
    private int searchNumber;

    public LibraryPanel(Workspace workspace) {
        super(new BorderLayout());
        this.workspace = workspace;
        this.cacheActions = new CacheActions(workspace);
        for (Category category : Category.values()) {
            categoryModel.addElement(category);
        }
        categories.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        categories.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focus) {
                super.getListCellRendererComponent(list, value, index, selected, focus);
                Category category = (Category) value;
                Integer count = counts.get(category);
                setText(category.label + ((count == null) ? "" : "  (" + count + ")"));
                return this;
            }
        });
        categories.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                all.setSelected(false);
                runSearch();
            }
        });
        // Right-click a category: add to it.
        categories.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                popup(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                popup(e);
            }

            private void popup(MouseEvent e) {
                int index = categories.locationToIndex(e.getPoint());
                if (!e.isPopupTrigger() || (index < 0)) {
                    return;
                }
                Category category = categoryModel.get(index);
                JPopupMenu menu = new JPopupMenu();
                JMenuItem add = new JMenuItem("Add to " + category.label + "...");
                add.setEnabled(CacheActions.canAdd(category));
                add.setToolTipText(CacheActions.canAdd(category) ? null : CacheActions.whyNot(category));
                add.addActionListener(event -> cacheActions.add(category, null));
                menu.add(add);
                menu.show(categories, e.getX(), e.getY());
            }
        });

        search.putClientProperty("JTextField.placeholderText", "Search: an ID, a range (5290-5300), or a name or text");
        search.putClientProperty("JTextField.variant", "search");
        search.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                searchTimer.restart();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                searchTimer.restart();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                searchTimer.restart();
            }
        });
        search.addActionListener(e -> runSearch());
        searchTimer.setRepeats(false);
        all.setToolTipText("Search every category");
        all.addActionListener(e -> runSearch());

        JPanel top = new JPanel(new BorderLayout(6, 0));
        top.setBorder(BorderFactory.createEmptyBorder(3, 3, 3, 3));
        top.add(search, BorderLayout.CENTER);
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        right.add(all);
        right.add(status);
        top.add(right, BorderLayout.EAST);

        setUpTable();
        setUpGrid();
        resultsPanel.add(new JScrollPane(table), "table");
        resultsPanel.add(new JScrollPane(grid), "grid");

        JPanel main = new JPanel(new BorderLayout());
        main.add(top, BorderLayout.NORTH);
        main.add(resultsPanel, BorderLayout.CENTER);
        JScrollPane categoryScroll = new JScrollPane(categories);
        categoryScroll.setMinimumSize(new Dimension(120, 50));
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, categoryScroll, main);
        split.setDividerLocation(150);
        split.setBorder(null);
        add(split, BorderLayout.CENTER);
    }

    /** Starts showing the first category (once the game has loaded the cache). */
    public void start() {
        if (categories.getSelectedIndex() < 0) {
            categories.setSelectedIndex(0);
        }
    }

    /** The category being browsed, or null when searching all of them. */
    public Category category() {
        return all.isSelected() ? null : categories.getSelectedValue();
    }

    /** Browses a category (and searches it for some text). */
    public void browse(Category category, String query) {
        all.setSelected(false);
        categories.setSelectedValue(category, true);
        search.setText(query);
        runSearch();
    }

    /** After interfaces change: lists them again if they are showing. */
    public void interfacesChanged() {
        Library.refresh(Category.INTERFACES);
        if ((category() == null) || (category() == Category.INTERFACES)) {
            searchTimer.restart();
        }
    }

    /** Everything is read again from the cache (after it changes). */
    public void refresh() {
        Library.refresh(null);
        counts.clear();
        pictures.clear();
        runSearch();
    }

    /* Searching */

    private void runSearch() {
        searchTimer.stop();
        Category category = category();
        String query = search.getText();
        int number = ++searchNumber;
        status.setText("Searching...");
        var found = (category == null) ? Library.searchAll(query) : Library.search(category, query);
        if (category != null) {
            Library.assets(category).thenAccept(list -> SwingUtilities.invokeLater(() -> {
                counts.put(category, list.size());
                categories.repaint();
            }));
        }
        found.whenComplete((list, error) -> SwingUtilities.invokeLater(() -> {
            if (number != searchNumber) {
                return; // a newer search has started
            }
            if (error != null) {
                Log.error("Library search failed", error);
                status.setText("Could not read the cache");
                return;
            }
            show(category, list);
        }));
    }

    private void show(Category category, List<Asset> list) {
        status.setText(list.size() + ((list.size() == 1) ? " result" : " results"));
        if ((category != null) && category.isGrid()) {
            gridModel.clear();
            gridModel.addAll(list);
            cards.show(resultsPanel, "grid");
        } else {
            results.set(list);
            table.setRowHeight((category == Category.ITEMS) ? 34 : 20);
            table.getColumnModel().getColumn(0).setPreferredWidth((category == null) ? 90 : 0);
            table.getColumnModel().getColumn(0).setMaxWidth((category == null) ? 120 : 0);
            table.getColumnModel().getColumn(0).setMinWidth(0);
            cards.show(resultsPanel, "table");
        }
    }

    /* The list and the grid */

    /** The table's rows: category (when searching all), ID, name and details. */
    private static final class ResultsModel extends AbstractTableModel {

        private static final String[] COLUMNS = {"Category", "ID", "Name", "Details"};
        private List<Asset> rows = List.of();

        void set(List<Asset> rows) {
            this.rows = rows;
            fireTableDataChanged();
        }

        Asset get(int row) {
            return rows.get(row);
        }

        @Override
        public int getRowCount() {
            return rows.size();
        }

        @Override
        public int getColumnCount() {
            return COLUMNS.length;
        }

        @Override
        public String getColumnName(int column) {
            return COLUMNS[column];
        }

        @Override
        public Object getValueAt(int row, int column) {
            Asset asset = rows.get(row);
            return switch (column) {
                case 0 -> asset.category().label;
                case 1 -> (asset.category() == Category.SPRITES) ? asset.group() + "," + asset.id() : Integer.toString(asset.id());
                case 2 -> asset.name();
                default -> asset.summary();
            };
        }
    }

    private void setUpTable() {
        table.setAutoCreateRowSorter(false);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        table.getColumnModel().getColumn(1).setPreferredWidth(70);
        table.getColumnModel().getColumn(1).setMaxWidth(140);
        table.getColumnModel().getColumn(2).setPreferredWidth(260);
        table.getColumnModel().getColumn(2).setCellRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object value, boolean selected, boolean focus, int row, int column) {
                super.getTableCellRendererComponent(t, value, selected, focus, row, column);
                Asset asset = results.get(row);
                setIcon((asset.category() == Category.ITEMS) ? picture(asset) : null);
                return this;
            }
        });
        // Choosing with the keys shows it in the Inspector; with the mouse, a click does (when it
        // is let go), so that dragging it onto an Inspector field leaves the field in view.
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && (table.getSelectedRow() >= 0) && !tableDrag.isPressed()) {
                inspect(results.get(table.getSelectedRow()));
            }
        });
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int row = table.rowAtPoint(e.getPoint());
                if ((row >= 0) && (e.getClickCount() == 2) && SwingUtilities.isLeftMouseButton(e)) {
                    open(results.get(row));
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
                int row = table.rowAtPoint(e.getPoint());
                if (e.isPopupTrigger() && (row >= 0)) {
                    table.setRowSelectionInterval(row, row);
                    menu(results.get(row)).show(table, e.getX(), e.getY());
                }
            }
        });
        bindEnter(table, () -> (table.getSelectedRow() >= 0) ? results.get(table.getSelectedRow()) : null);
        tableDrag = LibraryDrag.install(workspace, table, point -> {
            int row = table.rowAtPoint(point);
            return (row >= 0) ? results.get(row) : null;
        }, this::inspect);
    }

    private void setUpGrid() {
        grid.setLayoutOrientation(JList.HORIZONTAL_WRAP);
        grid.setVisibleRowCount(-1);
        grid.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        grid.setFixedCellWidth(THUMBNAIL + 26);
        grid.setFixedCellHeight(THUMBNAIL + 22);
        grid.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focus) {
                super.getListCellRendererComponent(list, value, index, selected, focus);
                Asset asset = (Asset) value;
                setText((asset.category() == Category.SPRITES) ? asset.group() + "," + asset.id() : Integer.toString(asset.id()));
                setIcon(picture(asset));
                setHorizontalTextPosition(SwingConstants.CENTER);
                setVerticalTextPosition(SwingConstants.BOTTOM);
                setHorizontalAlignment(SwingConstants.CENTER);
                setFont(getFont().deriveFont(10f));
                setToolTipText(asset.title() + "  " + asset.summary());
                return this;
            }
        });
        grid.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && (grid.getSelectedValue() != null) && !gridDrag.isPressed()) {
                inspect(grid.getSelectedValue());
            }
        });
        grid.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int index = grid.locationToIndex(e.getPoint());
                if ((index >= 0) && (e.getClickCount() == 2) && SwingUtilities.isLeftMouseButton(e)) {
                    open(gridModel.get(index));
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
                int index = grid.locationToIndex(e.getPoint());
                if (e.isPopupTrigger() && (index >= 0)) {
                    grid.setSelectedIndex(index);
                    menu(gridModel.get(index)).show(grid, e.getX(), e.getY());
                }
            }
        });
        bindEnter(grid, grid::getSelectedValue);
        gridDrag = LibraryDrag.install(workspace, grid, point -> {
            int index = grid.locationToIndex(point);
            return ((index >= 0) && grid.getCellBounds(index, index).contains(point)) ? gridModel.get(index) : null;
        }, this::inspect);
    }

    /** Escape while dragging from the Library: drops nothing. Returns whether there was a drag. */
    boolean cancelDrag() {
        boolean was = ((tableDrag != null) && tableDrag.isDragging()) || ((gridDrag != null) && gridDrag.isDragging());
        if (tableDrag != null) {
            tableDrag.cancel();
        }
        if (gridDrag != null) {
            gridDrag.cancel();
        }
        return was;
    }

    private void bindEnter(JComponent component, java.util.function.Supplier<Asset> selected) {
        component.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "cancelDrag");
        component.getActionMap().put("cancelDrag", new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                cancelDrag();
            }
        });
        component.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "open");
        component.getActionMap().put("open", new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                Asset asset = selected.get();
                if (asset != null) {
                    open(asset);
                }
            }
        });
    }

    /**
     * A picture for the grid or an item's row: drawn when first shown (sprites and textures at
     * once, item icons by the game), then kept. Null until it is ready.
     */
    private ImageIcon picture(Asset asset) {
        ImageIcon icon = pictures.get(asset);
        if ((icon != null) || !drawing.add(asset)) {
            return icon;
        }
        switch (asset.category()) {
            case SPRITES -> {
                BufferedImage image = Library.spriteImage(asset);
                finish(asset, (image == null) ? null : fit(image, THUMBNAIL));
            }
            case TEXTURES -> {
                BufferedImage image = Library.textureImage(asset.id());
                finish(asset, (image == null) ? null : fit(image, THUMBNAIL));
            }
            case ITEMS -> Previews.itemIcon(asset.id()).thenAccept(image -> SwingUtilities.invokeLater(() -> finish(asset, image)));
            default -> drawing.remove(asset);
        }
        return pictures.get(asset);
    }

    private void finish(Asset asset, Image image) {
        if (image != null) {
            pictures.put(asset, new ImageIcon(image));
            table.repaint();
            grid.repaint();
        }
    }

    /** An image scaled to fit a square, pixel-sharp, never enlarged more than 4 times. */
    static Image fit(BufferedImage image, int size) {
        double scale = Math.min(4.0, Math.min(size / (double) image.getWidth(), size / (double) image.getHeight()));
        int width = Math.max(1, (int) (image.getWidth() * scale));
        int height = Math.max(1, (int) (image.getHeight() * scale));
        BufferedImage scaled = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        var g = scaled.createGraphics();
        g.drawImage(image, 0, 0, width, height, null);
        g.dispose();
        return scaled;
    }

    /* Opening */

    /** Shows something in the Inspector. */
    private void inspect(Asset asset) {
        workspace.inspectAsset(asset);
    }

    /** Opens something: an interface in a tab, a sprite in the Sprite Previewer, anything else in the Inspector. */
    public void open(Asset asset) {
        switch (asset.category()) {
            case INTERFACES -> Editor.open(asset.id());
            case SPRITES -> SpritePreviewer.show(workspace, asset);
            default -> inspect(asset);
        }
    }

    /** The right-click menu for something in the Library. */
    private JPopupMenu menu(Asset asset) {
        JPopupMenu menu = new JPopupMenu();
        Category category = asset.category();
        JMenuItem open = new JMenuItem(switch (category) {
            case INTERFACES -> "Open";
            case SPRITES -> "Open in Sprite Previewer";
            default -> "Show in Inspector";
        });
        open.addActionListener(e -> open(asset));
        menu.add(open);
        JMenuItem copy = new JMenuItem("Copy ID");
        copy.addActionListener(e -> Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(
            (category == Category.SPRITES) ? asset.group() + "," + asset.id() : Integer.toString(asset.id())), null));
        menu.add(copy);
        menu.addSeparator();

        // The project: interfaces are worked on in it; anything else can be kept in it, to hand.
        JMenuItem toProject = new JMenuItem("Add to Project");
        toProject.addActionListener(e -> workspace.addToProject(asset));
        menu.add(toProject);
        if (category == Category.INTERFACES) {
            JMenuItem asCopy = new JMenuItem("Add to Project as a Copy with New IDs");
            asCopy.addActionListener(e -> workspace.projectActions.addCopy(asset.id()));
            menu.add(asCopy);
            menu.addSeparator();
            JMenuItem delete = new JMenuItem("Delete Interface...");
            delete.addActionListener(e -> cacheActions.remove(asset));
            menu.add(delete);
            return menu;
        }
        menu.addSeparator();

        // Changes to the cache (into the project, until it is applied).
        boolean changeable = CacheActions.canChange(category);
        String why = changeable ? null : CacheActions.whyNot(category);
        if (category == Category.MAPS) {
            menu.add(item("Replace Terrain File...", changeable, why, () -> cacheActions.replace(asset, 0)));
            menu.add(item("Replace Objects File...", changeable, why, () -> cacheActions.replace(asset, 1)));
        } else {
            menu.add(item((category == Category.SPRITES) ? "Replace with a Picture..." : "Replace with a File...", changeable, why,
                () -> cacheActions.replace(asset, 0)));
        }
        if (category == Category.SPRITES) {
            menu.add(item("Add a Sprite to This Group...", true, null, () -> cacheActions.add(Category.SPRITES, asset)));
        } else if (CacheActions.canAdd(category)) {
            menu.add(item("Add a New " + category.singular() + "...", true, null, () -> cacheActions.add(category, asset)));
        }
        menu.add(item("Remove...", changeable, why, () -> cacheActions.remove(asset)));
        return menu;
    }

    private static JMenuItem item(String label, boolean enabled, String tooltip, Runnable action) {
        JMenuItem item = new JMenuItem(label);
        item.setEnabled(enabled);
        item.setToolTipText(tooltip);
        item.addActionListener(e -> action.run());
        return item;
    }

    /** The assets shown now (for tests). */
    List<Asset> shown() {
        List<Asset> shown = new ArrayList<>();
        if ((category() != null) && category().isGrid()) {
            for (int i = 0; i < gridModel.size(); i++) {
                shown.add(gridModel.get(i));
            }
        } else {
            for (int i = 0; i < results.getRowCount(); i++) {
                shown.add(results.get(i));
            }
        }
        return shown;
    }

}
