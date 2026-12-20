package rspsi.gui;

import java.awt.Component;
import java.awt.Dimension;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.JComponent;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;

import client.IfType;
import rspsi.Document;
import rspsi.Editor;
import rspsi.IfTypeBean;
import rspsi.Interfaces;
import rspsi.Layers;
import rspsi.Selected;
import rspsi.gui.action.EditActions;
import rspsi.library.Asset;
import rspsi.library.Category;

/**
 * The right-click menu on components, in the Scene and the Hierarchy:
 * <ul>
 * <li>Add: a new component of any kind (a container, box, text, sprite, model, inventory, item
 * list or tooltip), or an interface that exists, where the menu was opened: in the Scene, at the
 * mouse in the innermost container under it; in the Hierarchy, inside a container's row or after
 * a layer's. Sprites, models, items and NPC heads are chosen from the Library;</li>
 * <li>the clipboard (cut, copy, paste, duplicate);</li>
 * <li>Delete Component, which deletes the component and puts the interface's IDs back in order
 * (see {@link EditActions#deleteComponents}), and Delete Layer, which only takes the layer out.</li>
 * </ul>
 */
final class ComponentMenu {

    /**
     * Where Add puts a new component: into a container (the interface's, or a layer of it, for the
     * Hierarchy), at a layer (on top: its number of layers), at a position in it, or centred.
     */
    record Place(Document document, IfType container, int containerLayer, int index, int x, int y, boolean centre) {
    }

    /** New components' sizes. */
    private static final Dimension CONTAINER = new Dimension(120, 80);
    private static final Dimension BOX = new Dimension(100, 40);
    private static final Dimension SPRITE = new Dimension(32, 32);
    private static final Dimension MODEL = new Dimension(64, 64);
    private static final Dimension TOOLTIP = new Dimension(100, 20);
    /** An inventory's and an item list's slots, across and down (their width and height). */
    private static final Dimension INVENTORY = new Dimension(4, 7);
    private static final Dimension ITEM_LIST = new Dimension(2, 5);
    /** What a new text says. */
    private static final String NEW_TEXT = "New text";
    /** The game's usual orange, for new text. */
    private static final int TEXT_COLOUR = 0xff981f;

    private final Workspace workspace;
    private final Place place;

    private ComponentMenu(Workspace workspace, Place place) {
        this.workspace = workspace;
        this.place = place;
    }

    /**
     * Shows the menu for the selection in the active interface.
     *
     * @param place where Add puts things, or null for no Add
     */
    static void show(Workspace workspace, Component invoker, int x, int y, Place place) {
        JPopupMenu menu = new ComponentMenu(workspace, place).build();
        menu.setLightWeightPopupEnabled(false); // over the Scene's canvas, which hides lightweight popups
        menu.show(invoker, x, y);
    }

    private JPopupMenu build() {
        JPopupMenu menu = new JPopupMenu();
        List<Selected> layers = Layers.movable(Editor.selection());
        boolean any = !layers.isEmpty();

        JMenuItem heading = new JMenuItem(heading(layers));
        heading.setEnabled(false);
        menu.add(heading);
        menu.addSeparator();

        if (place != null) {
            menu.add(addMenu());
            menu.addSeparator();
        }

        EditActions edit = workspace.menuBar.editActions;
        item(menu, "Cut", any, edit::cut);
        item(menu, "Copy", any, edit::copy);
        item(menu, "Paste", Layers.canPaste(), edit::paste);
        item(menu, "Duplicate", any, edit::duplicateLayers);
        menu.addSeparator();
        item(menu, (layers.size() > 1) ? "Delete " + layers.size() + " Components..." : "Delete Component...", any,
            edit::deleteComponents).setToolTipText("Deletes it from the interface, and puts the interface's IDs back in order");
        item(menu, (layers.size() > 1) ? "Delete " + layers.size() + " Layers Only" : "Delete Layer Only", any,
            edit::delete).setToolTipText("Takes it out of its container, keeping the component and every ID");
        return menu;
    }

    /** "Text 1236", "3 components", or the interface. */
    private static String heading(List<Selected> layers) {
        if (layers.isEmpty()) {
            IfType root = Editor.topParent();
            return (root == null) ? "No interface" : "Interface " + root.id;
        }
        if (layers.size() > 1) {
            return layers.size() + " components";
        }
        IfType component = layers.get(0).component();
        return IfTypeBean.typeName(component.type) + " " + component.id;
    }

    private static JMenuItem item(JComponent menu, String name, boolean enabled, Runnable action) {
        JMenuItem item = new JMenuItem(name);
        item.setEnabled(enabled);
        item.addActionListener(e -> action.run());
        menu.add(item);
        return item;
    }

    /* Add */

    private JMenu addMenu() {
        JMenu add = new JMenu("Add");
        item(add, "Container", true, () -> addNew(IfType.TYPE_PARENT, "container", CONTAINER, made -> {
            made.width = CONTAINER.width;
            made.height = CONTAINER.height;
        }));
        item(add, "Box", true, () -> addNew(IfType.TYPE_RECT, "box", BOX, made -> {
            made.width = BOX.width;
            made.height = BOX.height;
            made.color = 0xffffff;
        }));
        item(add, "Text", true, () -> addNew(IfType.TYPE_TEXT, "text", textSize(NEW_TEXT), made -> {
            made.text = NEW_TEXT;
            made.color = TEXT_COLOUR;
            made.shadow = true;
            Interfaces.fitBounds(made);
        }));

        JMenu sprite = new JMenu("Sprite");
        item(sprite, "Choose Sprite...", true, () -> addAsset(Category.SPRITES, "Add Sprite"));
        item(sprite, "Empty Sprite", true, () -> addNew(IfType.TYPE_IMAGE, "sprite", SPRITE, made -> {
            made.width = SPRITE.width;
            made.height = SPRITE.height;
        }));
        add.add(sprite);

        JMenu model = new JMenu("Model");
        item(model, "Choose Model...", true, () -> addAsset(Category.MODELS, "Add Model"));
        item(model, "Choose Item...", true, () -> addAsset(Category.ITEMS, "Add Item Model"));
        item(model, "Choose NPC Chat Head...", true, () -> addAsset(Category.NPCS, "Add NPC Chat Head"));
        item(model, "Player Character", true, () -> addNew(IfType.TYPE_MODEL, "player model", MODEL, made -> {
            made.width = MODEL.width;
            made.height = MODEL.height;
            made.modelType = IfType.MODEL_TYPE_PLAYER;
            made.modelID = 0;
            made.modelZoom = 560;
            made.modelPitch = 150;
            made.modelYaw = 0;
        }));
        item(model, "Empty Model", true, () -> addNew(IfType.TYPE_MODEL, "model", MODEL, made -> {
            made.width = MODEL.width;
            made.height = MODEL.height;
        }));
        add.add(model);

        item(add, "Inventory", true, () -> addNew(IfType.TYPE_INVENTORY, "inventory", slots(INVENTORY, 32 + 10, 32 + 4, 32, 32), made -> {
            made.width = INVENTORY.width;
            made.height = INVENTORY.height;
            made.inventoryMarginX = 10;
            made.inventoryMarginY = 4;
            Interfaces.fillForType(made);
        }));
        item(add, "Item List", true, () -> addNew(IfType.TYPE_INVENTORY_TEXT, "item list", slots(ITEM_LIST, 115, 12, 115, 12), made -> {
            made.width = ITEM_LIST.width;
            made.height = ITEM_LIST.height;
            made.color = TEXT_COLOUR;
            made.shadow = true;
            Interfaces.fillForType(made);
        }));
        item(add, "Tooltip", true, () -> addNew(8, "tooltip", TOOLTIP, made -> {
            made.width = TOOLTIP.width;
            made.height = TOOLTIP.height;
        }));
        add.addSeparator();
        item(add, "Existing Interface...", true, this::addExisting);
        return add;
    }

    /**
     * How big an inventory or item list is drawn: its slots across and down, each so far from the
     * next (the client's spacing, with the margins a new one has), the last one so big.
     */
    private static Dimension slots(Dimension slots, int across, int down, int lastWidth, int lastHeight) {
        return new Dimension(((slots.width - 1) * across) + lastWidth, ((slots.height - 1) * down) + lastHeight);
    }

    /** How big a text is drawn in the default font (as fitting its bounds makes it). */
    private static Dimension textSize(String text) {
        client.BitmapFont font = ((rspsi.Media.fonts != null) && (rspsi.Media.fonts.length > 0)) ? rspsi.Media.fonts[0] : null;
        return (font == null) ? new Dimension(60, 12) : new Dimension(font.stringWidthTaggable(text), font.height);
    }

    /** Where a new component of a size goes in the container: the place, or centred in it. */
    private int x(Dimension size) {
        return place.centre() ? (place.container().width - size.width) / 2 : place.x();
    }

    private int y(Dimension size) {
        return place.centre() ? (place.container().height - size.height) / 2 : place.y();
    }

    private void prepare() {
        if (Editor.active() != place.document()) {
            Editor.activate(place.document());
        }
    }

    /** Adds a new component of a type, made by {@code setup} from the editor's defaults, and selects it. */
    private void addNew(int type, String name, Dimension size, Consumer<IfType> setup) {
        prepare();
        LibraryDrag.done(workspace, Layers.insertNew(place.document(), place.container(), place.containerLayer(),
            place.index(), type, x(size), y(size), "Add " + name, setup));
    }

    /** Adds a sprite or model chosen from the Library, as dropping it from there would. */
    private void addAsset(Category category, String title) {
        Asset asset = AssetChooser.choose(workspace, category, title);
        if (asset == null) {
            return;
        }
        Dimension size = LibraryDrag.size(asset);
        prepare();
        LibraryDrag.insert(workspace, asset, place.document(), place.container(), place.containerLayer(), place.index(),
            x(size), y(size));
    }

    /** Adds an interface that exists as a layer (it stays one interface, shown in both places). */
    private void addExisting() {
        String[] input = workspace.promptForNumbers("Add Existing Interface", new String[]{"Interface ID:"}, Workspace.INTEGER);
        if (input == null) {
            return;
        }
        int id = Integer.parseInt(input[0]);
        IfType iface = Interfaces.get(id);
        if (iface == null) {
            workspace.showMessage("There is no interface " + id + ".");
            return;
        }
        prepare();
        Dimension size = new Dimension(iface.width, iface.height);
        Selected added = Layers.insertExisting(place.container(), place.containerLayer(), place.index(), id, x(size), y(size));
        if (added == null) {
            workspace.showMessage("Interface " + id + " cannot go inside itself.");
        } else {
            workspace.edited(List.of(added));
        }
    }

}
