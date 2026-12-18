package rspsi.gui;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.ImageIcon;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

import com.l2fprod.common.propertysheet.DefaultProperty;
import com.l2fprod.common.propertysheet.Property;
import com.l2fprod.common.propertysheet.PropertySheet;
import com.l2fprod.common.propertysheet.PropertySheetPanel;

import client.IfType;
import rspsi.Document;
import rspsi.Editor;
import rspsi.Interfaces;
import rspsi.Log;
import rspsi.Selected;
import rspsi.library.Asset;
import rspsi.library.Category;
import rspsi.library.Definitions;
import rspsi.library.Library;
import rspsi.library.Previews;

/**
 * The Inspector for something chosen in the Library that is not being edited: a preview (a
 * turnable model, a picture, or a line of text in a font), its definition, read-only, and where
 * it is used. Double-clicking a use in an interface opens that interface with the component
 * selected.
 */
final class AssetInspector extends JPanel {

    private final JLabel heading = new JLabel(" ");
    private final CardLayout previewCards = new CardLayout();
    private final JPanel preview = new JPanel(previewCards);
    private final ModelPreview model = new ModelPreview();
    private final JLabel picture = new JLabel("", SwingConstants.CENTER);
    private final PropertySheetPanel sheet = new PropertySheetPanel();
    private final DefaultListModel<Definitions.Use> usesModel = new DefaultListModel<>();
    private final JList<Definitions.Use> uses = new JList<>(usesModel);
    private final JLabel usesHeading = new JLabel("Where used");
    private Asset shown;

    AssetInspector() {
        super(new BorderLayout());
        heading.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
        add(heading, BorderLayout.NORTH);

        preview.add(model, "model");
        picture.setOpaque(true);
        picture.setBackground(new java.awt.Color(Previews.BACKGROUND));
        picture.setPreferredSize(new Dimension(ModelPreview.WIDTH, 120));
        preview.add(picture, "picture");
        preview.add(new JPanel(), "none");

        sheet.setMode(PropertySheet.VIEW_AS_CATEGORIES);
        sheet.setDescriptionVisible(false);
        sheet.setToolBarVisible(false);
        sheet.setSortingCategories(false);
        sheet.setSortingProperties(false);

        uses.setCellRenderer(new javax.swing.DefaultListCellRenderer() {
            @Override
            public java.awt.Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focus) {
                super.getListCellRendererComponent(list, ((Definitions.Use) value).text(), index, selected, focus);
                setToolTipText((((Definitions.Use) value).topLevel() >= 0) ? "Double-click to open it" : null);
                return this;
            }
        });
        uses.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if ((e.getClickCount() == 2) && (uses.getSelectedValue() != null)) {
                    openUse(uses.getSelectedValue());
                }
            }
        });
        JPanel usesPanel = new JPanel(new BorderLayout());
        usesHeading.setBorder(BorderFactory.createEmptyBorder(3, 6, 3, 6));
        usesPanel.add(usesHeading, BorderLayout.NORTH);
        usesPanel.add(new JScrollPane(uses), BorderLayout.CENTER);

        JPanel top = new JPanel(new BorderLayout());
        top.add(preview, BorderLayout.NORTH);
        top.add(sheet, BorderLayout.CENTER);
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, top, usesPanel);
        split.setResizeWeight(0.75);
        split.setBorder(null);
        add(split, BorderLayout.CENTER);
    }

    /** The asset shown, or null. */
    Asset shown() {
        return shown;
    }

    /** Shows an asset: its preview now, its definition and uses once read. */
    void show(Asset asset) {
        shown = asset;
        heading.setText("<html><b>" + escape(asset.title()) + "</b>  <font color=gray>(from the cache, read-only)</font></html>");
        showPreview(asset);
        sheet.setProperties(new Property[0]);
        usesModel.clear();
        usesHeading.setText("Where used: looking...");
        Definitions.describe(asset).whenComplete((description, error) -> SwingUtilities.invokeLater(() -> {
            if (shown != asset) {
                return;
            }
            if (error != null) {
                Log.error("Could not describe " + asset.title(), error);
                usesHeading.setText("Could not read it from the cache");
                return;
            }
            List<Property> properties = new ArrayList<>();
            for (Definitions.Line line : description.lines()) {
                DefaultProperty property = new DefaultProperty();
                property.setName(line.section() + "." + line.name());
                property.setDisplayName(line.name());
                property.setCategory(line.section());
                property.setType(String.class);
                property.setValue(line.value());
                property.setEditable(false);
                property.setShortDescription(line.value());
                properties.add(property);
            }
            sheet.setProperties(properties.toArray(new Property[0]));
            usesModel.addAll(description.uses());
            usesHeading.setText(description.uses().isEmpty() ? "Where used: nowhere the editor can see"
                : "Where used (" + description.uses().size() + ")");
        }));
    }

    private void showPreview(Asset asset) {
        Category category = asset.category();
        if (category.hasModel()) {
            previewCards.show(preview, "model");
            model.show(asset);
            return;
        }
        picture.setIcon(null);
        picture.setText("");
        switch (category) {
            case SPRITES -> setPicture(Library.spriteImage(asset));
            case TEXTURES -> setPicture(Library.textureImage(asset.id()));
            case FONTS -> Previews.fontSample(asset.id(), "The quick brown fox: 0123456789", ModelPreview.WIDTH, 60)
                .thenAccept(image -> SwingUtilities.invokeLater(() -> {
                    if (shown == asset) {
                        setPicture(image);
                    }
                }));
            default -> {
                previewCards.show(preview, "none");
                return;
            }
        }
        previewCards.show(preview, "picture");
    }

    private void setPicture(BufferedImage image) {
        picture.setIcon((image == null) ? null : new ImageIcon(LibraryPanel.fit(image, 110)));
    }

    /** Opens the interface a use is in, with the component selected. */
    private void openUse(Definitions.Use use) {
        if ((use.topLevel() < 0) || (Interfaces.get(use.topLevel()) == null)) {
            return;
        }
        Editor.open(use.topLevel());
        Document document = Editor.active();
        Selected selected = find(document.root, use.component(), -1, new java.util.HashSet<>());
        if (selected != null) {
            Editor.workspace.edited(List.of(selected));
        }
    }

    /** Where a component is in an interface (its container and layer), or null. */
    static Selected find(IfType container, int id, int containerLayer, java.util.Set<Integer> seen) {
        if ((container.childID == null) || !seen.add(container.id)) {
            return null;
        }
        for (int layer = 0; layer < container.childID.length; layer++) {
            if (container.childID[layer] == id) {
                return new Selected(Interfaces.get(id), container, layer, containerLayer);
            }
        }
        for (int layer = 0; layer < container.childID.length; layer++) {
            IfType child = Interfaces.get(container.childID[layer]);
            if ((child != null) && (child.type == IfType.TYPE_PARENT)) {
                Selected found = find(child, id, layer, seen);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;");
    }

}
