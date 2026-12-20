package rspsi.test.headless;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
 * Delete Component (Layers.planDelete, Layers.deleteComponents): which components go, how the
 * rest are renumbered, and that everything referring to them follows, in every kind of case.
 *
 * <p>Each deletion is checked against the same rules: the deleted objects are gone; with
 * renumbering, the interface's components hold the lowest of its old IDs, in their old order
 * (without, their IDs are unchanged); every object is in its own slot; every reference (a layer,
 * a hover delegate, a script's inventory) that did not involve a deleted component reaches the
 * same object as before; and undo and redo restore each state exactly.
 */
public class ComponentDeleteTest extends Harness {

    /** A reference to an interface: a holder's layer, hover delegate, or script operand. */
    record Ref(IfType holder, int kind, int index, int pc) {
    }

    static final int[] SCRIPT_OPERANDS = {0, 1, 1, 1, 2, 1, 1, 1, 0, 0, 2, 0, 0, 2, 1, 0, 0, 0, 0, 0, 1};

    static Map<Ref, IfType> refs() {
        Map<Ref, IfType> refs = new LinkedHashMap<>();
        for (IfType i : IfType.instances) {
            if (i == null) {
                continue;
            }
            if (i.childID != null) {
                for (int l = 0; l < i.childID.length; l++) {
                    IfType t = Interfaces.get(i.childID[l]);
                    if (t != null) {
                        refs.put(new Ref(i, 0, l, 0), t);
                    }
                }
            }
            IfType hover = Interfaces.get(i.delegateHover);
            if ((i.delegateHover >= 0) && (hover != null)) {
                refs.put(new Ref(i, 1, 0, 0), hover);
            }
            if (i.scripts != null) {
                for (int s = 0; s < i.scripts.length; s++) {
                    int[] script = i.scripts[s];
                    int pc = 0;
                    while ((script != null) && (pc < script.length)) {
                        int op = script[pc++];
                        if ((op <= 0) || (op >= SCRIPT_OPERANDS.length)) {
                            break;
                        }
                        if (((op == 4) || (op == 10)) && (pc < script.length) && (Interfaces.get(script[pc]) != null)) {
                            refs.put(new Ref(i, 2, s, pc), Interfaces.get(script[pc]));
                        }
                        pc += SCRIPT_OPERANDS[op];
                    }
                }
            }
        }
        return refs;
    }

    static int value(Ref r) {
        return switch (r.kind()) {
            case 0 -> r.holder().childID[r.index()];
            case 1 -> r.holder().delegateHover;
            default -> r.holder().scripts[r.index()][r.pc()];
        };
    }

    /** A top interface's own components (theirs by parent ID, inside it), by ID. */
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

    static Selected layer(IfType parent, int index) {
        return new Selected(Interfaces.get(parent.childID[index]), parent, index, -1);
    }

    /** The first layer of a container whose component is (or is not) a container with layers, and is its own. */
    static Selected first(IfType parent, int topId, boolean container) {
        for (int l = 0; l < parent.childID.length; l++) {
            IfType c = Interfaces.get(parent.childID[l]);
            if ((c != null) && (c.parentID == topId) && ((c.type == IfType.TYPE_PARENT) == container)
                && (!container || (c.childID.length > 0))) {
                return new Selected(c, parent, l, -1);
            }
        }
        return null;
    }

    /**
     * Deletes the layers in a document and checks the rules. Returns the plan, with the deletion
     * undone afterwards (the interfaces as they were), unless {@code keep}.
     */
    static Layers.Deletion delete(String name, Document doc, List<Selected> layers, boolean renumber, boolean keep) {
        IfType top = Layers.topOf(doc);
        byte[] before = all();
        List<Integer> slots = own(top);
        Map<Ref, IfType> refs = refs();
        Map<IfType, Integer> oldIds = new HashMap<>();
        for (int id : slots) {
            oldIds.put(Interfaces.get(id), id);
        }
        Layers.Deletion plan = Layers.planDelete(doc, layers, renumber);
        Set<IfType> removed = new HashSet<>();
        for (int id : plan.removed()) {
            removed.add(Interfaces.get(id));
        }
        long start = System.nanoTime();
        Layers.deleteComponents(doc, plan);
        long millis = (System.nanoTime() - start) / 1_000_000;
        byte[] after = all();

        boolean gone = true;
        for (IfType i : IfType.instances) {
            if ((i != null) && removed.contains(i)) {
                gone = false;
            }
        }
        check(name + ": deletes " + plan.removed().size() + ", moves " + plan.moved().size() + " (" + millis + " ms)", gone && (millis < 3000), plan.removed());
        List<Integer> now = own(top);
        if (renumber) {
            check(name + ": the interface's IDs are the lowest of its old ones", now.equals(slots.subList(0, slots.size() - plan.removed().size())), slots.size() + " -> " + now.size());
        } else {
            List<Integer> expect = new ArrayList<>(slots);
            expect.removeAll(plan.removed());
            check(name + ": the other IDs are unchanged", now.equals(expect) && plan.moved().isEmpty(), "");
        }
        boolean slotsOk = true;
        for (int id = 0; id < IfType.instances.length; id++) {
            if ((IfType.instances[id] != null) && (IfType.instances[id].id != id)) {
                slotsOk = false;
            }
        }
        check(name + ": every object is in its own slot", slotsOk, "");
        // Their order: by old ID, the survivors' new IDs rise too.
        List<IfType> survivors = new ArrayList<>();
        for (int id : slots) {
            IfType i = oldIds.entrySet().stream().filter(e -> e.getValue() == id).findFirst().get().getKey();
            if (!removed.contains(i)) {
                survivors.add(i);
            }
        }
        boolean ordered = true;
        for (int k = 1; k < survivors.size(); k++) {
            if (survivors.get(k).id <= survivors.get(k - 1).id) {
                ordered = false;
            }
        }
        check(name + ": the rest keep their order", ordered, "");
        // References: the same objects, layers shifted past the deleted ones.
        Map<IfType, List<Integer>> deletedLayers = new HashMap<>();
        for (Selected s : Layers.movable(layers)) {
            deletedLayers.computeIfAbsent(s.parent(), k -> new ArrayList<>()).add(s.layer());
        }
        int checked = 0;
        List<String> bad = new ArrayList<>();
        for (Map.Entry<Ref, IfType> e : refs.entrySet()) {
            Ref r = e.getKey();
            if (removed.contains(r.holder()) || removed.contains(e.getValue())) {
                continue;
            }
            Ref at = r;
            if (r.kind() == 0) {
                List<Integer> gaps = deletedLayers.getOrDefault(r.holder(), List.of());
                if (gaps.contains(r.index())) {
                    continue; // a deleted layer (of a component other layers still use)
                }
                int shift = (int) gaps.stream().filter(g -> g < r.index()).count();
                at = new Ref(r.holder(), 0, r.index() - shift, 0);
            }
            checked++;
            if (value(at) != e.getValue().id) {
                bad.add(r.holder().id + "/" + r.kind() + "/" + r.index() + " -> " + value(at) + " not " + e.getValue().id);
            }
        }
        check(name + ": " + checked + " references reach the same objects", bad.isEmpty(), bad.size() > 5 ? bad.subList(0, 5) : bad);
        if (!keep) {
            History.undo();
            check(name + ": undo restores every interface exactly", same(before, all()), "");
            History.redo();
            check(name + ": redo gives the deletion again exactly", same(after, all()), "");
            History.undo();
        }
        return plan;
    }

    public static void main(String[] args) throws Exception {
        watchdog(300);
        loadInterfaces(false);
        byte[] original = all();
        IfType bank = Interfaces.get(5292);
        Document doc = new Document(bank, Region.VIEWPORT);

        // Single layers, both ways.
        delete("bank, a sprite", doc, List.of(first(bank, 5292, false)), true, false);
        delete("bank, a container and what is inside it", doc, List.of(first(bank, 5292, true)), true, false);
        delete("bank, a sprite, keeping IDs", doc, List.of(first(bank, 5292, false)), false, false);
        IfType skills = Interfaces.get(3917);
        delete("skills, the first layer", new Document(skills, Region.SIDEBAR), List.of(first(skills, 3917, false)), true, false);

        // Scripts that count an inventory follow it (equipment: its inventory 1688 is named in scripts).
        IfType equipment = Interfaces.get(1644);
        Selected beforeInventory = null;
        for (int l = 0; l < equipment.childID.length && (beforeInventory == null); l++) {
            IfType c = Interfaces.get(equipment.childID[l]);
            if ((c != null) && (c.id < 1688) && (c.type != IfType.TYPE_PARENT) && (c.parentID == 1644)) {
                beforeInventory = layer(equipment, l);
            }
        }
        int scriptRefs = (int) refs().entrySet().stream().filter(e -> (e.getKey().kind() == 2) && (e.getValue().id == 1688)).count();
        check("equipment's inventory 1688 is named in scripts", scriptRefs > 0, scriptRefs + " operands");
        Layers.Deletion eq = delete("equipment, a layer before its inventory", new Document(equipment, Region.SIDEBAR), List.of(beforeInventory), true, false);
        check("equipment: the inventory moves (so its scripts were renumbered)", eq.moved().containsKey(1688), eq.moved().get(1688));

        // Several layers in different containers at once; a container with one of its own layers.
        IfType inner = null;
        int innerLayer = -1;
        for (int l = 0; l < bank.childID.length && (inner == null); l++) {
            IfType c = Interfaces.get(bank.childID[l]);
            if ((c != null) && (c.type == IfType.TYPE_PARENT) && (c.childID.length > 0) && (c.parentID == 5292)) {
                inner = c;
                innerLayer = l;
            }
        }
        Selected innerChild = new Selected(Interfaces.get(inner.childID[0]), inner, 0, innerLayer);
        Selected rootLeaf = first(bank, 5292, false);
        delete("bank, two layers in different containers", doc, List.of(rootLeaf, innerChild), true, false);
        Selected innerItself = new Selected(inner, bank, innerLayer, -1);
        Layers.Deletion both = Layers.planDelete(doc, List.of(innerItself, innerChild), true);
        Layers.Deletion just = Layers.planDelete(doc, List.of(innerItself), true);
        check("a container selected with its own layer deletes the same as the container alone",
            both.removed().equals(just.removed()) && both.moved().equals(just.moved()) && (both.layers().size() == 1), both.removed());

        // A component another layer of the same interface also shows: only the layer goes.
        IfType sharedChild = Interfaces.get(inner.childID[0]);
        IfType target = inner;
        History.record("share", List.of(5292), () -> Interfaces.insertChild(bank, 0, sharedChild.id, 3, 3));
        Layers.Deletion sharedPlan = Layers.planDelete(doc, List.of(layer(bank, 0)), true);
        check("a component another layer still shows is not deleted", sharedPlan.removed().isEmpty() && sharedPlan.moved().isEmpty(), sharedPlan.removed());
        Layers.Deletion containerShared = Layers.planDelete(doc, List.of(new Selected(target, bank, innerLayer + 1, -1)), true);
        check("deleting its container keeps it (another layer shows it)", !containerShared.removed().contains(sharedChild.id) && containerShared.removed().contains(target.id), containerShared.removed());
        delete("bank, a container whose layer is shown elsewhere too", doc, List.of(new Selected(target, bank, innerLayer + 1, -1)), true, false);
        History.undo();

        // Another interface showing a bank component as a layer: it follows the renumbering, and
        // deleting that component from the bank leaves it (the other interface still shows it).
        IfType trade = Interfaces.get(2851);
        IfType late = Interfaces.get(own(bank).get(own(bank).size() - 5));
        History.record("show in trade", List.of(2851), () -> Interfaces.insertChild(trade, 0, late.id, 0, 0));
        delete("bank, with a component shown in another interface", doc, List.of(first(bank, 5292, false)), true, false);
        int lateLayer = -1;
        for (int l = 0; l < bank.childID.length; l++) {
            if (bank.childID[l] == late.id) {
                lateLayer = l;
            }
        }
        if (lateLayer >= 0) {
            Layers.Deletion elsewhere = Layers.planDelete(doc, List.of(layer(bank, lateLayer)), true);
            check("a component another interface shows is not deleted", elsewhere.removed().isEmpty(), elsewhere.removed());
        }
        History.undo();

        // A hover delegate pointing at a later component follows it.
        IfType hoverer = Interfaces.get(own(bank).get(3));
        IfType hovered = Interfaces.get(own(bank).get(own(bank).size() - 2));
        History.record("hover", List.of(hoverer.id), () -> hoverer.delegateHover = hovered.id);
        delete("bank, with a hover delegate", doc, List.of(first(bank, 5292, false)), true, true);
        check("the hover delegate follows its component", hoverer.delegateHover == hovered.id, hoverer.delegateHover + " / " + hovered.id);
        History.undo();
        History.undo();

        // Another interface's component shown in the bank keeps its ID; so does a stray component.
        IfType foreign = Interfaces.get(3918);
        int stray = Interfaces.nextFreeId();
        History.record("foreign + stray", List.of(5292, stray), () -> {
            Interfaces.insertChild(bank, bank.childID.length, 3918, 0, 0);
            Interfaces.createDefault(stray, IfType.TYPE_RECT);
            IfType.instances[stray].parentID = 5292;
        });
        IfType strayObject = Interfaces.get(stray);
        delete("bank, with a foreign layer and a stray component", doc, List.of(first(bank, 5292, false)), true, true);
        check("another interface's component keeps its ID", (Interfaces.get(3918) == foreign) && (foreign.id == 3918), foreign.id);
        check("a component outside the tree keeps its ID", (Interfaces.get(stray) == strayObject), stray);
        History.undo();
        History.undo();

        // Opened on a container inside the bank, a document renumbers the whole bank.
        Document nested = new Document(inner, Region.VIEWPORT);
        check("a nested document belongs to its top interface", Layers.topOf(nested) == bank, Layers.topOf(nested).id);
        delete("nested document, a layer inside it", nested, List.of(new Selected(Interfaces.get(inner.childID[0]), inner, 0, -1)), true, false);

        // Everything at once (Select All, Delete Component).
        List<Selected> everything = new ArrayList<>();
        for (int l = 0; l < bank.childID.length; l++) {
            everything.add(layer(bank, l));
        }
        delete("bank, every layer", doc, everything, true, true);
        check("bank, every layer: the bank is empty, and still saves and loads", (bank.childID.length == 0) && own(bank).isEmpty()
            && same(InterfaceCodec.treeBytes(bank), roundTrip(bank)), bank.childID.length);
        History.undo();

        // After a renumbering, the next new component takes the freed ID.
        List<Integer> slots = own(bank);
        delete("bank, then add", doc, List.of(first(bank, 5292, false)), true, true);
        check("a new component takes the freed (highest) ID", Interfaces.nextIdFor(bank) == slots.get(slots.size() - 1), Interfaces.nextIdFor(bank));
        History.undo();

        // Nothing selected, or only the interface: nothing to delete.
        check("nothing to delete with the interface selected", Layers.planDelete(doc, List.of(Selected.whole(bank)), true).isEmpty(), "");
        check("nothing to delete with nothing selected", Layers.planDelete(doc, List.of(), true).isEmpty(), "");

        while (History.undo()) {
            // back to the cache's interfaces
        }
        check("everything undone equals the cache", same(original, all()), "");
        finish();
    }

    static byte[] roundTrip(IfType top) {
        byte[] bytes = InterfaceCodec.treeBytes(top);
        InterfaceCodec.importFile(InterfaceCodec.exportBytes(new IfType[]{top}));
        return InterfaceCodec.treeBytes(Interfaces.get(top.id));
    }

}
