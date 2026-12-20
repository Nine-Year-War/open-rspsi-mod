package rspsi.test.live;

import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;

import client.IfType;
import rspsi.Document;
import rspsi.Editor;
import rspsi.History;
import rspsi.Interfaces;
import rspsi.Selected;
import rspsi.project.Baseline;
import rspsi.scene.SceneLayout;
import rspsi.test.LiveHarness;

/**
 * The component menu, in the running editor: right-click (and macOS's Control-click) in the Scene
 * and the Hierarchy, every Add item, both deletes, the keys and the Edit menu, and what a deletion
 * does to the rest of the editor (other tabs, hidden layers, the Project).
 */
public class ComponentMenuTest extends LiveHarness {

    static IfType bank;
    static Point spot;
    static Point spotCanvas;
    static Rectangle root;

    static List<Integer> own(IfType top) {
        List<Integer> ids = new ArrayList<>();
        for (int id : Interfaces.tree(top)) {
            IfType i = Interfaces.get(id);
            if ((i != null) && (id != top.id) && (i.parentID == top.id)) {
                ids.add(id);
            }
        }
        Collections.sort(ids);
        return ids;
    }

    /** A drawn layer of the bank's own, topmost at its centre, and that centre (game point). */
    static Object[] leaf(int skip) throws Exception {
        SceneLayout layout = ui(() -> w.sceneLayout());
        int found = 0;
        for (SceneLayout.Placed p : layout.all()) {
            if (p.isContainer() || (p.visible().width < 4) || (p.visible().height < 4) || (p.selected().parent() != bank)) {
                continue;
            }
            Point centre = new Point(p.visible().x + (p.visible().width / 2), p.visible().y + (p.visible().height / 2));
            if ((layout.pick(centre) == p) && (found++ == skip)) {
                return new Object[]{p.selected(), centre};
            }
        }
        return null;
    }

    static JPopupMenu sceneMenu(Point game) throws Exception {
        Point c = canvas(game);
        rightClick(w, c.x, c.y);
        return popup();
    }

    static JPopupMenu rowMenu(int row) throws Exception {
        Rectangle b = rowBounds(row);
        rightClick(tree, b.x + 30, b.y + (b.height / 2));
        return popup();
    }

    static String heading(JPopupMenu menu) {
        return (menu == null) ? "no menu" : ((JMenuItem) menu.getComponent(0)).getText();
    }

    public static void main(String[] args) throws Exception {
        startEditor(600);
        onUi(() -> Editor.open(5292));
        Thread.sleep(1500);
        bank = Interfaces.get(5292);
        byte[] original = all();
        root = ui(() -> w.sceneLayout().root().bounds());

        // 1. Right-click a component in the Scene.
        Object[] first = leaf(0);
        Selected victim = (Selected) first[0];
        JPopupMenu menu = sceneMenu((Point) first[1]);
        check("right-click opens the menu", menu != null, "");
        check("right-click selects what is under the mouse", sel().equals("[" + victim.component().id + "]"), sel());
        check("the menu is heavyweight, so it shows over the Scene's canvas", (menu != null) && !menu.isLightWeightPopupEnabled(), "");
        check("its heading names the component", heading(menu).endsWith(" " + victim.component().id), heading(menu));
        String[][] adds = {{"Add", "Container"}, {"Add", "Box"}, {"Add", "Text"}, {"Add", "Sprite", "Choose Sprite"}, {"Add", "Sprite", "Empty Sprite"},
            {"Add", "Model", "Choose Model"}, {"Add", "Model", "Choose Item"}, {"Add", "Model", "Choose NPC Chat Head"}, {"Add", "Model", "Player Character"},
            {"Add", "Model", "Empty Model"}, {"Add", "Inventory"}, {"Add", "Item List"}, {"Add", "Tooltip"}, {"Add", "Existing Interface"},
            {"Cut"}, {"Copy"}, {"Paste"}, {"Duplicate"}, {"Delete Component"}, {"Delete Layer Only"}};
        List<String> missing = new ArrayList<>();
        for (String[] path : adds) {
            if (item(menu, path) == null) {
                missing.add(String.join(" > ", path));
            }
        }
        check("it has every item", missing.isEmpty(), missing);
        check("Delete is enabled for a component", item(menu, "Delete Component").isEnabled() && item(menu, "Delete Layer Only").isEnabled(), "");
        closePopups();
        check("closing the menu changes nothing", same(original, all()) && (History.undoName() == null), History.undoName());

        // 2. Control-click (macOS) opens it too, and neither selects by click nor drags.
        Object[] second = leaf(1);
        Selected other = (Selected) second[0];
        Point c2 = canvas((Point) second[1]);
        controlClick(w, c2.x, c2.y);
        JPopupMenu ctrl = popup();
        check("Control-click opens the menu (macOS)", ctrl != null, "");
        check("...selecting what is under the mouse, and moving nothing", sel().equals("[" + other.component().id + "]") && same(original, all()), sel());
        closePopups();

        // 3. Delete Component, renumbering.
        menu = sceneMenu((Point) first[1]);
        List<Integer> before = own(bank);
        int layers = bank.childID.length;
        answers.add(button("Delete and Renumber"));
        choose(menu, "Delete Component");
        List<Integer> after = own(bank);
        check("the confirmation lists the IDs that move", seen.stream().anyMatch(s -> s.startsWith("Delete Component") && s.contains("move down") && s.contains("become")), seen);
        check("the component is gone; the bank's IDs are the lowest, in order", after.equals(before.subList(0, before.size() - 1))
            && (Interfaces.get(victim.component().id) != victim.component()), before.size() + " -> " + after.size());
        check("its layer is gone, and the interface is selected", (bank.childID.length == layers - 1) && sel().equals("[whole5292]"), sel());
        check("the Project marks the bank changed", Baseline.state(5292) == Baseline.State.CHANGED, Baseline.state(5292));
        check("the tab is marked unsaved", Editor.active().dirty, "");
        check("one undo step", (History.undoName() != null) && History.undoName().startsWith("Delete component"), History.undoName());
        onUi(History::undo);
        settle();
        check("undo brings it all back", same(original, all()), "");

        // 4. Several components: right-click one of them keeps the selection.
        Selected a = (Selected) leaf(0)[0];
        Selected b = (Selected) leaf(2)[0];
        onUi(() -> w.edited(List.of(a, b)));
        menu = sceneMenu((Point) leaf(2)[1]);
        check("right-click on part of the selection keeps it", Editor.selection().size() == 2, sel());
        check("...and the menu counts them", heading(menu).equals("2 components") && (item(menu, "Delete 2 Components") != null), heading(menu));
        before = own(bank);
        answers.add(button("Delete and Renumber"));
        choose(menu, "Delete 2 Components");
        check("both are deleted, the rest renumbered", own(bank).equals(before.subList(0, before.size() - 2)), own(bank).size());
        onUi(History::undo);
        settle();

        // 5. Add each kind at the mouse, on top, with the next ID.
        SceneLayout layout = ui(() -> w.sceneLayout());
        outer:
        for (int y = root.y + 20; y < root.y + root.height - 20; y += 7) {
            for (int x = root.x + 20; x < root.x + root.width - 20; x += 7) {
                Point p = new Point(x, y);
                boolean inContainer = false;
                for (SceneLayout.Placed h : layout.hits(p)) {
                    inContainer |= h.isContainer();
                }
                if (!inContainer) {
                    spot = p;
                    break outer;
                }
            }
        }
        check("a spot in the bank outside its containers", spot != null, spot);
        spotCanvas = canvas(spot);
        Object[][] kinds = {
            {new String[]{"Add", "Box"}, IfType.TYPE_RECT}, {new String[]{"Add", "Text"}, IfType.TYPE_TEXT},
            {new String[]{"Add", "Sprite", "Empty Sprite"}, IfType.TYPE_IMAGE}, {new String[]{"Add", "Model", "Empty Model"}, IfType.TYPE_MODEL},
            {new String[]{"Add", "Model", "Player Character"}, IfType.TYPE_MODEL}, {new String[]{"Add", "Inventory"}, IfType.TYPE_INVENTORY},
            {new String[]{"Add", "Item List"}, IfType.TYPE_INVENTORY_TEXT}, {new String[]{"Add", "Tooltip"}, 8},
            {new String[]{"Add", "Container"}, IfType.TYPE_PARENT}};
        Map<String, IfType> added = new HashMap<>();
        for (Object[] kind : kinds) {
            String[] path = (String[]) kind[0];
            int expectId = Interfaces.nextIdFor(bank);
            choose(sceneMenu(spot), path);
            Selected s = selectedLayer();
            boolean ok = (s != null) && (s.component().type == (int) kind[1]) && (s.parent() == bank) && (s.layer() == bank.childID.length - 1)
                && (bank.childX[s.layer()] == spot.x - root.x) && (bank.childY[s.layer()] == spot.y - root.y) && (s.component().id == expectId)
                && (s.component().parentID == 5292);
            check("Scene: " + String.join(" > ", path) + " adds one at the mouse", ok, (s == null) ? sel()
                : s.component().id + " type " + s.component().type + " at " + bank.childX[s.layer()] + "," + bank.childY[s.layer()] + " size " + s.component().width + "x" + s.component().height);
            if (s != null) {
                added.put(path[path.length - 1], s.component());
            }
        }
        IfType text = added.get("Text");
        check("new text says something, and is sized to it", (text != null) && "New text".equals(text.text) && (text.width > 0) && (text.height > 0), text == null ? "" : text.width + "x" + text.height);
        IfType inventory = added.get("Inventory");
        check("a new inventory has its 28 slots", (inventory != null) && (inventory.inventorySlotObjID.length == 28), "");
        IfType player = added.get("Player Character");
        check("the player's character is a player model", (player != null) && (player.modelType == IfType.MODEL_TYPE_PLAYER), "");
        IfType box = added.get("Container");
        check("each add is one undo step", (History.undoName() != null) && History.undoName().startsWith("Add"), History.undoName());

        // 6. Inside the new container (now under the mouse): into it, at the mouse.
        choose(sceneMenu(spot), "Add", "Box");
        Selected inside = selectedLayer();
        check("adds go into the innermost container under the mouse", (inside != null) && (inside.parent() == box)
            && (box.childX[inside.layer()] == 0) && (box.childY[inside.layer()] == 0), inside == null ? sel() : inside.parent().id + " at " + box.childX[inside.layer()] + "," + box.childY[inside.layer()]);

        // 7. Chosen from the Library: a sprite, a model, an item, an NPC's head; and cancelled.
        String undoBefore = History.undoName();
        answers.add(search("tradebacking", null));
        choose(sceneMenu(spot), "Add", "Sprite", "Choose Sprite");
        check("cancelling the chooser adds nothing", undoBefore.equals(History.undoName()), History.undoName());
        Object[][] chosen = {
            {new String[]{"Add", "Sprite", "Choose Sprite"}, "tradebacking", IfType.TYPE_IMAGE, -1},
            {new String[]{"Add", "Model", "Choose Model"}, "100", IfType.TYPE_MODEL, IfType.MODEL_TYPE_NORMAL},
            {new String[]{"Add", "Model", "Choose Item"}, "4151", IfType.TYPE_MODEL, IfType.MODEL_TYPE_OBJ},
            {new String[]{"Add", "Model", "Choose NPC Chat Head"}, "1", IfType.TYPE_MODEL, IfType.MODEL_TYPE_NPC}};
        for (Object[] pick : chosen) {
            String[] path = (String[]) pick[0];
            answers.add(search((String) pick[1], "Add"));
            choose(sceneMenu(spot), path);
            Thread.sleep(1500);
            settle();
            Selected s = selectedLayer();
            int type = (int) pick[2];
            int modelType = (int) pick[3];
            boolean ok = (s != null) && (s.component().type == type)
                && ((type == IfType.TYPE_IMAGE) ? ("tradebacking".equals(s.component().imageName) && (s.component().image != null))
                    : ((s.component().modelType == modelType) && (s.component().modelID >= 0)));
            check("chosen: " + String.join(" > ", path) + " \"" + pick[1] + "\"", ok, (s == null) ? seen.get(seen.size() - 1)
                : s.component().id + " " + s.component().imageName + " model " + s.component().modelType + ":" + s.component().modelID);
        }

        // 8. Existing interfaces: one that exists, itself, and one that does not.
        answers.add(type("3917"));
        choose(sceneMenu(spot), "Add", "Existing Interface");
        Selected existing = selectedLayer();
        check("an existing interface goes in as a layer", (existing != null) && (existing.component().id == 3917), sel());
        answers.add(type("5292"));
        answers.add(button("OK"));
        String undo = History.undoName();
        choose(sceneMenu(spot), "Add", "Existing Interface");
        check("not the interface inside itself", undo.equals(History.undoName()) && seen.stream().anyMatch(s -> s.contains("cannot go inside itself")), seen.get(seen.size() - 1));
        answers.add(type(String.valueOf(Interfaces.maxId())));
        answers.add(button("OK"));
        choose(sceneMenu(spot), "Add", "Existing Interface");
        check("not an interface that does not exist", undo.equals(History.undoName()) && seen.stream().anyMatch(s -> s.contains("There is no interface")), seen.get(seen.size() - 1));

        // 9. The Hierarchy: a layer's row adds after it, a container's row into it (centred), the
        // interface's row into it; and Delete is off for the interface itself.
        int targetId = bank.childID[2];
        IfType target = Interfaces.get(targetId);
        int r = row(targetId, 5292);
        menu = rowMenu(r);
        check("Hierarchy right-click opens the menu and selects the row", (menu != null) && sel().equals("[" + targetId + "]"), sel() + " row " + r);
        int tx = bank.childX[2];
        int ty = bank.childY[2];
        choose(menu, "Add", "Box");
        Selected afterRow = selectedLayer();
        if (target.type == IfType.TYPE_PARENT) {
            check("on a container's row: into it", (afterRow != null) && (afterRow.parent() == target), sel());
        } else {
            check("on a layer's row: after it, at its place", (afterRow != null) && (afterRow.parent() == bank) && (afterRow.layer() == 3)
                && (bank.childX[3] == tx) && (bank.childY[3] == ty), afterRow == null ? sel() : afterRow.layer() + " at " + bank.childX[3] + "," + bank.childY[3]);
        }
        menu = rowMenu(row(box.id, 5292));
        choose(menu, "Add", "Text");
        Selected centred = selectedLayer();
        check("on a container's row: into it, centred", (centred != null) && (centred.parent() == box)
            && (Math.abs((box.childX[centred.layer()] * 2 + centred.component().width) - box.width) <= 1), centred == null ? sel() : box.childX[centred.layer()] + " w " + centred.component().width);
        menu = rowMenu(0);
        check("on the interface's row: named, and Delete is off", heading(menu).equals("Interface 5292") && !item(menu, "Delete Component").isEnabled(), heading(menu));
        choose(menu, "Add", "Box");
        Selected onRoot = selectedLayer();
        check("...and Add goes into it", (onRoot != null) && (onRoot.parent() == bank) && (onRoot.layer() == bank.childID.length - 1), sel());

        // 10. Keys: Shift+Delete asks (Cancel changes nothing); Delete takes only the layer.
        Selected sel = (Selected) leaf(0)[0];
        onUi(() -> w.edited(List.of(sel)));
        byte[] beforeKeys = all();
        answers.add(button("Cancel"));
        key(w, KeyEvent.VK_DELETE, InputEvent.SHIFT_DOWN_MASK);
        waitForAnswers();
        check("Shift+Delete asks, and Cancel changes nothing", same(beforeKeys, all()) && seen.get(seen.size() - 1).startsWith("Delete Component"), seen.get(seen.size() - 1));
        key(w, KeyEvent.VK_DELETE, 0);
        check("Delete takes out only the layer: the component stays", (Interfaces.get(sel.component().id) == sel.component())
            && !Interfaces.contains(bank, sel.component().id), History.undoName());
        onUi(History::undo);
        settle();
        JMenuItem editItem = ui(() -> {
            for (int m = 0; m < w.menuBar.getMenuCount(); m++) {
                if ("Edit".equals(w.menuBar.getMenu(m).getText())) {
                    for (java.awt.Component c : w.menuBar.getMenu(m).getMenuComponents()) {
                        if ((c instanceof JMenuItem i) && i.getText().startsWith("Delete Component")) {
                            return i;
                        }
                    }
                }
            }
            return null;
        });
        check("Edit > Delete Component is there", editItem != null, "");
        onUi(() -> w.edited(List.of(sel)));
        answers.add(button("Cancel"));
        act(editItem::doClick);
        check("...and asks", seen.get(seen.size() - 1).startsWith("Delete Component"), seen.get(seen.size() - 1));
        onUi(() -> w.edited(List.of()));
        answers.add(button("OK"));
        act(() -> w.menuBar.editActions.deleteComponents());
        check("with nothing selected, it says so", seen.get(seen.size() - 1).contains("Select the components"), seen.get(seen.size() - 1));

        // 11. A hidden layer stays hidden when its ID moves; another tab on a moved container
        // follows it; a tab on a deleted container closes.
        List<Integer> ownNow = own(bank);
        int hiddenId = ownNow.get(ownNow.size() - 3);
        IfType hiddenObject = Interfaces.get(hiddenId);
        Document bankDoc = Editor.active();
        onUi(() -> bankDoc.setHidden(hiddenId, true));
        IfType nestedContainer = Interfaces.get(5385);
        onUi(() -> Editor.open(5385));
        Thread.sleep(800);
        Document nestedDoc = Editor.active();
        onUi(() -> Editor.activate(bankDoc));
        Thread.sleep(800);
        Object[] firstLeaf = leaf(0);
        menu = sceneMenu((Point) firstLeaf[1]);
        answers.add(button("Delete and Renumber"));
        choose(menu, "Delete Component");
        check("a hidden layer stays hidden under its new ID", bankDoc.hidden.contains(hiddenObject.id) && (hiddenObject.id == hiddenId - 1), bankDoc.hidden);
        check("a tab on a moved container follows it", Editor.documents().contains(nestedDoc) && (nestedDoc.root == nestedContainer) && (nestedContainer.id == 5384), nestedContainer.id);
        int nestedRow = row(nestedContainer.id, 5292);
        menu = rowMenu(nestedRow);
        answers.add(button("Delete and Renumber"));
        choose(menu, "Delete Component");
        check("a tab on a deleted container closes", !Editor.documents().contains(nestedDoc) && (Editor.active() == bankDoc), Editor.documents().size());
        onUi(History::undo);
        onUi(History::undo);
        settle();

        // 12. Another open interface: right-clicking its row switches to it.
        onUi(() -> Editor.open(3917));
        Thread.sleep(800);
        onUi(() -> Editor.activate(bankDoc));
        Thread.sleep(800);
        IfType skills = Interfaces.get(3917);
        Document skillsDoc = Editor.find(skills);
        menu = rowMenu(row(skills.childID[0], 3917, skillsDoc));
        check("right-click in another interface's rows switches to it", (menu != null) && (Editor.active().root == skills), Editor.active().root.id);
        closePopups();
        onUi(() -> Editor.activate(bankDoc));
        Thread.sleep(800);

        // 13. Where there is no menu, or no Add: off the interface, and in Preview.
        menu = sceneMenu(new Point(root.x + root.width + 60, root.y + root.height + 60));
        check("off the interface: the menu, without Add", (menu != null) && (item(menu, "Add") == null), heading(menu));
        closePopups();
        onUi(() -> w.setPreview(true));
        settle();
        menu = sceneMenu(spot);
        check("no menu in Preview", menu == null, "");
        closePopups();
        onUi(() -> w.setPreview(false));
        settle();

        // 14. Everything undone.
        for (int i = 0; (i < 80) && (History.undoName() != null); i++) {
            onUi(History::undo);
        }
        settle();
        check("undoing every step gives the cache's interfaces again", same(original, all()), "");
        check("no dialog went unanswered", dialogsAnswered(), seen);
        finish();
    }

}
