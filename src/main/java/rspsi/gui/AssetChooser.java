package rspsi.gui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Image;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.swing.AbstractListModel;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import rspsi.library.Asset;
import rspsi.library.Category;
import rspsi.library.Library;

/**
 * Picks one thing from a Library category (a sprite, a model, an item, an NPC), searching as
 * the Library does: by name, or by ID. Sprites are listed with their pictures. Used by the
 * component menu's Add items.
 */
final class AssetChooser {

    /** The most shown at once: a search narrows the rest. */
    private static final int LIMIT = 5000;
    /** The largest a sprite's picture is shown in the list. */
    private static final int ICON_SIZE = 32;

    private final JDialog dialog;
    private final Category category;
    private final JTextField search = new JTextField(24);
    private final Model model = new Model();
    private final JList<Asset> list = new JList<>(model);
    private final JLabel status = new JLabel(" ");
    private final Map<Asset, Icon> icons = new HashMap<>();
    private final Timer searchLater;
    /** Counts searches, so a slow one finishing after a later one is ignored. */
    private int searches;
    private Asset chosen;

    /**
     * Shows the chooser and waits for a choice.
     *
     * @return the chosen thing, or null if cancelled
     */
    static Asset choose(Component parent, Category category, String title) {
        AssetChooser chooser = new AssetChooser(parent, category, title);
        chooser.dialog.setVisible(true); // modal: returns once closed
        return chooser.chosen;
    }

    private AssetChooser(Component parent, Category category, String title) {
        this.category = category;
        dialog = new JDialog(SwingUtilities.getWindowAncestor(parent), title, JDialog.DEFAULT_MODALITY_TYPE);
        searchLater = new Timer(150, e -> runSearch());
        searchLater.setRepeats(false);

        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setFixedCellHeight((category == Category.SPRITES) ? (ICON_SIZE + 4) : 20);
        list.setFixedCellWidth(360);
        list.setVisibleRowCount(14);
        list.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> l, Object value, int index, boolean selected, boolean focus) {
                super.getListCellRendererComponent(l, value, index, selected, focus);
                Asset asset = (Asset) value;
                setText(asset.title() + (asset.summary().isEmpty() ? "" : "   (" + asset.summary() + ")"));
                setIcon((category == Category.SPRITES) ? icon(asset) : null);
                return this;
            }
        });
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if ((e.getClickCount() == 2) && (list.locationToIndex(e.getPoint()) >= 0)) {
                    finish(list.getSelectedValue());
                }
            }
        });

        search.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                searchLater.restart();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                searchLater.restart();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                searchLater.restart();
            }
        });
        // Up and down move through the list while typing; Enter takes the one selected.
        search.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                int size = model.getSize();
                if (size == 0) {
                    return;
                }
                int index = list.getSelectedIndex();
                if (e.getKeyCode() == KeyEvent.VK_DOWN) {
                    select(Math.min(size - 1, index + 1));
                    e.consume();
                } else if (e.getKeyCode() == KeyEvent.VK_UP) {
                    select(Math.max(0, index - 1));
                    e.consume();
                }
            }
        });
        search.addActionListener(e -> finish(list.getSelectedValue()));

        JButton ok = new JButton("Add");
        ok.addActionListener(e -> finish(list.getSelectedValue()));
        JButton cancel = new JButton("Cancel");
        cancel.addActionListener(e -> dialog.dispose());

        JPanel top = new JPanel(new BorderLayout(6, 0));
        top.add(new JLabel("Search:"), BorderLayout.WEST);
        top.add(search, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        buttons.add(ok);
        buttons.add(cancel);
        JPanel bottom = new JPanel(new BorderLayout());
        bottom.add(status, BorderLayout.WEST);
        bottom.add(buttons, BorderLayout.EAST);

        JPanel content = new JPanel(new BorderLayout(0, 8));
        content.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        content.add(top, BorderLayout.NORTH);
        content.add(new JScrollPane(list), BorderLayout.CENTER);
        content.add(bottom, BorderLayout.SOUTH);
        content.registerKeyboardAction(e -> dialog.dispose(), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
            JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.setContentPane(content);
        dialog.getRootPane().setDefaultButton(ok);
        dialog.pack();
        dialog.setLocationRelativeTo(parent);
        runSearch();
    }

    private void select(int index) {
        list.setSelectedIndex(index);
        list.ensureIndexIsVisible(index);
    }

    private void finish(Asset asset) {
        if (asset != null) {
            chosen = asset;
            dialog.dispose();
        }
    }

    private void runSearch() {
        int search = ++searches;
        status.setText("Searching...");
        Library.search(category, this.search.getText().trim()).thenAccept(found -> SwingUtilities.invokeLater(() -> {
            if (search != searches) {
                return;
            }
            model.set(found.size() > LIMIT ? found.subList(0, LIMIT) : found);
            status.setText(found.isEmpty() ? "Nothing found." : (found.size() > LIMIT)
                ? "The first " + LIMIT + " of " + found.size() + ": search to narrow." : found.size() + " found.");
            if (!found.isEmpty()) {
                select(0);
            }
        }));
    }

    /** A sprite's picture, shrunk to fit the row. */
    private Icon icon(Asset asset) {
        return icons.computeIfAbsent(asset, key -> {
            BufferedImage image = Library.spriteImage(key);
            if (image == null) {
                return null;
            }
            int w = image.getWidth();
            int h = image.getHeight();
            if ((w > ICON_SIZE) || (h > ICON_SIZE)) {
                double scale = ICON_SIZE / (double) Math.max(w, h);
                return new ImageIcon(image.getScaledInstance(Math.max(1, (int) (w * scale)), Math.max(1, (int) (h * scale)),
                    Image.SCALE_SMOOTH));
            }
            return new ImageIcon(image);
        });
    }

    /** The things listed. */
    private static final class Model extends AbstractListModel<Asset> {

        private List<Asset> assets = List.of();

        void set(List<Asset> assets) {
            int old = this.assets.size();
            this.assets = List.copyOf(assets);
            if (old > 0) {
                fireIntervalRemoved(this, 0, old - 1);
            }
            if (!this.assets.isEmpty()) {
                fireIntervalAdded(this, 0, this.assets.size() - 1);
            }
        }

        @Override
        public int getSize() {
            return assets.size();
        }

        @Override
        public Asset getElementAt(int index) {
            return assets.get(index);
        }
    }

}
