package rspsi.test.headless;

import java.util.ArrayList;
import java.util.List;

import client.IfType;
import rspsi.Document;
import rspsi.History;
import rspsi.InterfaceCodec;
import rspsi.Interfaces;
import rspsi.Layers;
import rspsi.Region;
import rspsi.Selected;
import rspsi.test.Harness;

/**
 * Adding components (Layers.insertNew, insertExisting, paste, duplicate): which IDs they take,
 * where they go, what happens when no ID is free, and that every kind saves and loads back.
 */
public class ComponentAddTest extends Harness {

    public static void main(String[] args) throws Exception {
        watchdog(300);
        loadInterfaces(false);
        byte[] original = all();
        IfType bank = Interfaces.get(5292);
        Document doc = new Document(bank, Region.VIEWPORT);

        // A cache interface: the ID after its highest is another interface's, so a free one is used.
        int expected = Interfaces.nextFreeId();
        Selected box = Layers.insertNew(doc, bank, -1, bank.childID.length, IfType.TYPE_RECT, 10, 20, "Add box", made -> {
            made.width = 100;
            made.height = 40;
        });
        check("a box goes on top, where asked, with a free ID", (box != null) && (box.component().id == expected) && (box.layer() == bank.childID.length - 1)
            && (bank.childX[box.layer()] == 10) && (bank.childY[box.layer()] == 20) && (box.component().parentID == 5292) && (box.component().width == 100),
            (box == null) ? "null" : box.component().id);
        check("the next one takes the ID after it (the bank's highest now)", Interfaces.nextIdFor(bank) == expected + 1, Interfaces.nextIdFor(bank));
        check("adding is one undo step", "Add box".equals(History.undoName()), History.undoName());
        History.undo();
        check("undone, the ID is free again", Interfaces.get(expected) == null, "");

        // A new interface (after the cache's): its components follow it, in order.
        int topId = Interfaces.nextFreeId();
        History.record("new interface", List.of(topId), () -> {
            Interfaces.container(topId, 300, 200);
            IfType.instances[topId].parentID = topId;
        });
        IfType top = Interfaces.get(topId);
        Document fresh = new Document(top, Region.VIEWPORT);
        List<Integer> made = new ArrayList<>();
        int[] types = {IfType.TYPE_PARENT, IfType.TYPE_RECT, IfType.TYPE_TEXT, IfType.TYPE_IMAGE, IfType.TYPE_MODEL, IfType.TYPE_INVENTORY,
            IfType.TYPE_INVENTORY_TEXT, 8};
        for (int type : types) {
            Selected s = Layers.insertNew(fresh, top, -1, top.childID.length, type, 5, 5, "Add", c -> {
                c.width = 4;
                c.height = 3;
                if (c.type == IfType.TYPE_TEXT) {
                    c.text = "New text";
                    Interfaces.fitBounds(c);
                }
                Interfaces.fillForType(c);
            });
            made.add(s.component().id);
        }
        List<Integer> consecutive = new ArrayList<>();
        for (int i = 1; i <= types.length; i++) {
            consecutive.add(topId + i);
        }
        check("every kind gets the next ID in turn", made.equals(consecutive), made);
        byte[] tree = InterfaceCodec.treeBytes(top);
        InterfaceCodec.importFile(InterfaceCodec.exportBytes(new IfType[]{top}));
        check("every kind saves and loads back the same", same(tree, InterfaceCodec.treeBytes(Interfaces.get(topId))), tree.length + " bytes");
        byte[] whole = all();
        InterfaceCodec.decodeAll(whole);
        check("...in the cache's format too", same(whole, all()), whole.length + " bytes");
        top = Interfaces.get(topId);
        fresh = new Document(top, Region.VIEWPORT);

        // Paste and duplicate also take the IDs after the interface's highest, all together.
        IfType firstLayer = Interfaces.get(top.childID[1]);
        Layers.copy(List.of(new Selected(firstLayer, top, 1, -1)));
        List<Selected> pasted = Layers.paste(fresh, List.of(new Selected(firstLayer, top, 1, -1)));
        int highest = topId + types.length;
        check("paste takes the next ID", (pasted != null) && (pasted.get(0).component().id == highest + 1) && (pasted.get(0).layer() == 2), pasted == null ? "null" : pasted.get(0).component().id);
        IfType container = Interfaces.get(top.childID[0]);
        History.record("fill container", List.of(container.id, highest + 2, highest + 3), () -> {
            Interfaces.createDefault(highest + 2, IfType.TYPE_TEXT);
            Interfaces.createDefault(highest + 3, IfType.TYPE_RECT);
            IfType.instances[highest + 2].parentID = topId;
            IfType.instances[highest + 3].parentID = topId;
            Interfaces.insertChild(container, 0, highest + 2, 0, 0);
            Interfaces.insertChild(container, 1, highest + 3, 0, 0);
        });
        List<Selected> dup = Layers.duplicate(fresh, List.of(new Selected(container, top, 0, -1)));
        List<Integer> dupIds = new ArrayList<>(Interfaces.tree(dup.get(0).component()));
        check("duplicating a container gives it and its layers the next IDs", dupIds.size() == 3 && dupIds.containsAll(List.of(highest + 4, highest + 5, highest + 6)), dupIds);
        // When the IDs after it are not all free, paste uses the first free ones after the cache's.
        History.record("block", List.of(highest + 8), () -> Interfaces.createDefault(highest + 8, IfType.TYPE_RECT));
        Layers.copy(List.of(new Selected(container, top, 0, -1)));
        List<Integer> firstFree = Interfaces.freeIds(3);
        List<Selected> blocked = Layers.paste(fresh, List.of());
        List<Integer> blockedIds = new ArrayList<>(Interfaces.tree(blocked.get(0).component()));
        check("when they are not all free, the first free ones are used", new java.util.HashSet<>(blockedIds).equals(new java.util.HashSet<>(firstFree)), blockedIds + " vs " + firstFree);
        boolean noClash = true;
        for (int id : blockedIds) {
            if (Interfaces.get(id).id != id) {
                noClash = false;
            }
        }
        check("...without overwriting anything", noClash && (Interfaces.get(highest + 8).type == IfType.TYPE_RECT), blockedIds);

        // Existing interfaces as layers: never inside themselves.
        Selected inBank = Layers.insertExisting(bank, -1, 0, 3917, 0, 0);
        check("an existing interface goes in as a layer", (inBank != null) && (bank.childID[0] == 3917), "");
        check("an interface cannot go inside itself", Layers.insertExisting(bank, -1, 0, 5292, 0, 0) == null, "");
        IfType bankChild = Interfaces.get(bank.childID[1]);
        check("...nor inside something inside it", (bankChild.type != IfType.TYPE_PARENT) || (Layers.insertExisting(bankChild, 0, 0, 5292, 0, 0) == null), "");
        History.undo();

        // No free ID at all: nothing is added, nothing changes.
        List<Integer> filled = new ArrayList<>();
        int spare = Interfaces.nextFreeId();
        Interfaces.createDefault(spare, IfType.TYPE_RECT);
        IfType small = IfType.instances[spare];
        IfType.instances[spare] = null;
        for (int id = 0; id < IfType.instances.length; id++) {
            if (IfType.instances[id] == null) {
                IfType.instances[id] = Interfaces.copy(small, id);
                filled.add(id);
            }
        }
        byte[] full = all();
        Selected none = Layers.insertNew(doc, bank, -1, 0, IfType.TYPE_RECT, 0, 0, "Add box", c -> { });
        check("with no ID free, nothing is added", (none == null) && same(full, all()), "");
        check("paste refuses too", Layers.paste(doc, List.of()) == null, "");
        for (int id : filled) {
            IfType.instances[id] = null;
        }

        // Positions out of the format's range are kept in it.
        Selected far = Layers.insertNew(doc, bank, -1, 0, IfType.TYPE_RECT, 99999, -99999, "Add box", c -> { });
        check("positions are kept to what the format stores", (bank.childX[0] == Interfaces.MAX_POSITION) && (bank.childY[0] == Interfaces.MIN_POSITION), bank.childX[0] + "," + bank.childY[0]);
        History.undo();
        // A layer index past the end goes on top.
        Selected past = Layers.insertNew(doc, bank, -1, 9999, IfType.TYPE_RECT, 0, 0, "Add box", c -> { });
        check("a layer past the end goes on top", (past != null) && (past.layer() == bank.childID.length - 1), past == null ? "" : past.layer());
        History.undo();

        while (History.undo()) {
            // back to the start
        }
        check("everything undone equals the cache", same(original, all()), "");
        finish();
    }

}
