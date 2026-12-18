package rspsi.gui;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.List;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

import client.IfType;
import rspsi.Editor;
import rspsi.History;
import rspsi.IfTypeBean;
import rspsi.Interfaces;
import rspsi.Selected;
import rspsi.cache.MediaArchive;
import rspsi.library.Asset;
import rspsi.library.Category;
import rspsi.library.Definitions;
import rspsi.library.Library;

/**
 * The Sprite Previewer: a window that can stay open while editing, showing a sprite group.
 * <ul>
 * <li>Every sprite in the group as a strip; the chosen one large, 1x to 8x, pixel-sharp, on a
 * checkerboard so transparency shows, inside its group's full size (dashed) at its offset.</li>
 * <li>Its size, offset and full size, which explain where the client draws it.</li>
 * <li>Use for Selection: sets the selected image components to this sprite (and its size).</li>
 * <li>Export PNG, and where it is used (double-click to open that interface).</li>
 * </ul>
 */
final class SpritePreviewer extends JFrame {

    private static SpritePreviewer instance;

    private final Workspace workspace;
    private final DefaultListModel<Asset> stripModel = new DefaultListModel<>();
    private final JList<Asset> strip = new JList<>(stripModel);
    private final SpriteView view = new SpriteView();
    private final JComboBox<String> zoom = new JComboBox<>(new String[]{"1x", "2x", "3x", "4x", "6x", "8x"});
    private final JLabel info = new JLabel(" ");
    private final JButton use = new JButton("Use for Selection");
    private final DefaultListModel<Definitions.Use> usesModel = new DefaultListModel<>();
    private final JList<Definitions.Use> uses = new JList<>(usesModel);
    private Asset shown;

    private SpritePreviewer(Workspace workspace) {
        super("Sprite Previewer");
        this.workspace = workspace;
        setDefaultCloseOperation(HIDE_ON_CLOSE);

        strip.setLayoutOrientation(JList.HORIZONTAL_WRAP);
        strip.setVisibleRowCount(1);
        strip.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        strip.setFixedCellHeight(64);
        strip.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public java.awt.Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focus) {
                super.getListCellRendererComponent(list, Integer.toString(((Asset) value).id()), index, selected, focus);
                BufferedImage image = Library.spriteImage((Asset) value);
                setIcon((image == null) ? null : new ImageIcon(LibraryPanel.fit(image, 40)));
                setHorizontalTextPosition(SwingConstants.CENTER);
                setVerticalTextPosition(SwingConstants.BOTTOM);
                return this;
            }
        });
        strip.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && (strip.getSelectedValue() != null) && (strip.getSelectedValue() != shown)) {
                showSprite(strip.getSelectedValue());
            }
        });

        zoom.setSelectedIndex(3);
        zoom.addActionListener(e -> view.repaint());
        use.setToolTipText("Set the selected image components to this sprite, sized to it");
        use.addActionListener(e -> useForSelection());
        JButton export = new JButton("Export PNG...");
        export.addActionListener(e -> exportPng());

        uses.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public java.awt.Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focus) {
                return super.getListCellRendererComponent(list, ((Definitions.Use) value).text(), index, selected, focus);
            }
        });
        uses.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                Definitions.Use chosen = uses.getSelectedValue();
                if ((e.getClickCount() == 2) && (chosen != null) && (chosen.topLevel() >= 0)) {
                    Editor.open(chosen.topLevel());
                    Selected selected = AssetInspector.find(Editor.active().root, chosen.component(), -1, new java.util.HashSet<>());
                    if (selected != null) {
                        workspace.edited(List.of(selected));
                    }
                }
            }
        });

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT));
        controls.add(new JLabel("Zoom"));
        controls.add(zoom);
        controls.add(use);
        controls.add(export);

        JPanel left = new JPanel(new BorderLayout());
        left.add(new JScrollPane(strip, JScrollPane.VERTICAL_SCROLLBAR_NEVER, JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED), BorderLayout.NORTH);
        left.add(new JScrollPane(view), BorderLayout.CENTER);
        JPanel bottom = new JPanel(new BorderLayout());
        info.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));
        bottom.add(info, BorderLayout.NORTH);
        bottom.add(controls, BorderLayout.CENTER);
        left.add(bottom, BorderLayout.SOUTH);

        JPanel right = new JPanel(new BorderLayout());
        right.add(new JLabel(" Where used (double-click to open)"), BorderLayout.NORTH);
        right.add(new JScrollPane(uses), BorderLayout.CENTER);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, right);
        split.setResizeWeight(0.7);
        getContentPane().add(split);
        setSize(820, 520);
        setLocationRelativeTo(workspace.getWindow());
    }

    /** Opens the previewer (one window, reused) on a sprite. */
    static void show(Workspace workspace, Asset sprite) {
        if (instance == null) {
            instance = new SpritePreviewer(workspace);
        }
        instance.showGroup(sprite);
        instance.setVisible(true);
        instance.toFront();
    }

    /** The previewer, if it has been opened (for tests). */
    static SpritePreviewer instance() {
        return instance;
    }

    private void showGroup(Asset sprite) {
        MediaArchive.Group group = Library.group(sprite);
        stripModel.clear();
        if (group != null) {
            for (int i = 0; i < group.sprites.size(); i++) {
                stripModel.addElement(new Asset(Category.SPRITES, i, group.label(), group.label() + "," + i, ""));
            }
        }
        shown = null;
        strip.setSelectedIndex(Math.min(sprite.id(), stripModel.size() - 1));
        showSprite(strip.getSelectedValue());
    }

    private void showSprite(Asset sprite) {
        shown = sprite;
        MediaArchive.Group group = (sprite == null) ? null : Library.group(sprite);
        if ((group == null) || (sprite.id() >= group.sprites.size())) {
            info.setText("No such sprite");
            view.set(null, null);
            return;
        }
        MediaArchive.Sprite s = group.sprites.get(sprite.id());
        setTitle("Sprite Previewer: " + group.label() + "," + sprite.id());
        info.setText(group.label() + "," + sprite.id() + "   " + s.width + " x " + s.height + " at " + s.cropX + ", " + s.cropY
            + " in " + group.fullWidth + " x " + group.fullHeight + "   " + (group.palette.length - 1) + " colours in the group");
        view.set(group, s);
        use.setEnabled(group.name != null);
        use.setToolTipText((group.name != null) ? "Set the selected image components to this sprite, sized to it"
            : "This group's name is not known (only its hash), so interfaces cannot name it");
        usesModel.clear();
        Definitions.describe(sprite).thenAccept(description -> SwingUtilities.invokeLater(() -> {
            if (shown == sprite) {
                usesModel.addAll(description.uses());
            }
        }));
    }

    /** Sets the selected image components to the sprite shown, sized to it. */
    void useForSelection() {
        MediaArchive.Group group = (shown == null) ? null : Library.group(shown);
        if ((group == null) || (group.name == null) || (Editor.active() == null)) {
            return;
        }
        List<Selected> images = Editor.selection().stream()
            .filter(selected -> selected.component().type == IfType.TYPE_IMAGE).toList();
        if (images.isEmpty()) {
            workspace.showMessage("Select one or more image (sprite) components first.");
            return;
        }
        String name = group.name;
        int index = shown.id();
        History.record("Use sprite " + name + "," + index, images.stream().map(selected -> selected.component().id).distinct().toList(), () -> {
            synchronized (Interfaces.LOCK) {
                for (Selected selected : images) {
                    IfTypeBean bean = new IfTypeBean(selected.component());
                    bean.setImageName(name);
                    bean.setImageIndex(index);
                    Interfaces.fitBounds(selected.component());
                }
            }
        });
        workspace.edited(null);
    }

    private void exportPng() {
        BufferedImage image = (shown == null) ? null : Library.spriteImage(shown);
        if (image == null) {
            return;
        }
        JFileChooser chooser = new JFileChooser(Editor.lastDirectory);
        chooser.setSelectedFile(new File(shown.group().replace("#", "") + "_" + shown.id() + ".png"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        try {
            ImageIO.write(image, "png", chooser.getSelectedFile());
            Editor.lastDirectory = chooser.getSelectedFile().getParent();
        } catch (IOException e) {
            workspace.showMessage("Could not write " + chooser.getSelectedFile() + ": " + e.getMessage());
        }
    }

    private int zoomFactor() {
        String text = (String) zoom.getSelectedItem();
        return Integer.parseInt(text.substring(0, text.length() - 1));
    }

    /** The large view: the sprite at its offset in its group's full size, on a checkerboard. */
    private final class SpriteView extends JComponent {

        private MediaArchive.Group group;
        private BufferedImage image;
        private MediaArchive.Sprite sprite;

        void set(MediaArchive.Group group, MediaArchive.Sprite sprite) {
            this.group = group;
            this.sprite = sprite;
            this.image = (sprite == null) ? null : MediaArchive.image(group, sprite);
            revalidate();
            repaint();
        }

        @Override
        public Dimension getPreferredSize() {
            int z = zoomFactor();
            return (group == null) ? new Dimension(200, 200)
                : new Dimension(Math.max(group.fullWidth, sprite.cropX + sprite.width) * z + 20, Math.max(group.fullHeight, sprite.cropY + sprite.height) * z + 20);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setColor(getBackground());
            g.fillRect(0, 0, getWidth(), getHeight());
            if (image == null) {
                g.dispose();
                return;
            }
            int z = zoomFactor();
            int ox = 10;
            int oy = 10;
            int fw = group.fullWidth * z;
            int fh = group.fullHeight * z;
            for (int y = 0; y < fh; y += 8) {
                for (int x = 0; x < fw; x += 8) {
                    g.setColor((((x / 8) + (y / 8)) % 2 == 0) ? new Color(0xcccccc) : new Color(0xffffff));
                    g.fillRect(ox + x, oy + y, Math.min(8, fw - x), Math.min(8, fh - y));
                }
            }
            g.drawImage(image, ox + (sprite.cropX * z), oy + (sprite.cropY * z), sprite.width * z, sprite.height * z, null);
            g.setColor(Color.GRAY);
            g.setStroke(new BasicStroke(1, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1, new float[]{4, 3}, 0));
            g.drawRect(ox - 1, oy - 1, fw + 1, fh + 1);
            g.setColor(new Color(0x3399ff));
            g.setStroke(new BasicStroke(1));
            g.drawRect(ox + (sprite.cropX * z) - 1, oy + (sprite.cropY * z) - 1, (sprite.width * z) + 1, (sprite.height * z) + 1);
            g.dispose();
        }
    }

}
