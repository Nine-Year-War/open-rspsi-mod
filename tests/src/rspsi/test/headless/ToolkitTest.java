package rspsi.test.headless;

import client.*;
import rspsi.*;
import rspsi.scene.*;
import java.awt.Rectangle;
import java.io.RandomAccessFile;
import java.util.*;

/** Phase 3 logic: snapping, nudging, the clipboard, duplicate, delete, align, distribute. */
public class ToolkitTest {
    static int failures;
    static void check(String name, boolean ok, Object detail) {
        System.out.println((ok ? "PASS " : "FAIL ") + name + " : " + detail); if (!ok) failures++;
    }
    static Selected layer(IfType parent, int layer) { return new Selected(IfType.instances[parent.childID[layer]], parent, layer, -1); }

    public static void main(String[] a) throws Exception {
        rspsi.test.Harness.watchdog(300);
        FileStore archives = new FileStore(0xffffff, new RandomAccessFile(".file_store/.cache/" + "main_file_cache.dat", "r"), new RandomAccessFile(".file_store/.cache/" + "main_file_cache.idx0", "r"), 1);
        FileArchive title = new FileArchive(archives.read(1));
        Media.init(new BitmapFont[]{new BitmapFont(title, "p11_full", false), new BitmapFont(title, "p12_full", false), new BitmapFont(title, "b12_full", false), new BitmapFont(title, "q8_full", true)},
            new FileArchive(archives.read(4)));
        InterfaceCodec.decodeAll(new FileArchive(archives.read(3)).read("data"));
        IfType.instances = Arrays.copyOf(IfType.instances, IfType.instances.length + Interfaces.EXTRA_IDS);
        byte[] original = InterfaceCodec.encodeAll();

        // Snapping
        Snap.Targets t = new Snap.Targets(new Rectangle(0, 0, 100, 100), List.of(new Rectangle(50, 50, 10, 10)), 4, 3);
        Snap.Move m = Snap.move(new Rectangle(10, 10, 8, 8), 1, 1, t);
        check("snap to grid", m.dx() == 2 && m.dy() == 2 && m.guides().isEmpty(), m);
        m = Snap.move(new Rectangle(10, 10, 8, 8), 31, 0, t);
        check("right edge snaps to a neighbour's left, with a guide", m.dx() == 32 && m.guides().size() == 1 && m.guides().get(0).vertical() && m.guides().get(0).position() == 50, m);
        m = Snap.move(new Rectangle(44, 10, 10, 8), 0, 0, t);
        check("centre snaps to the container's centre", m.dx() == 1, m);
        List<Snap.Guide> g = new ArrayList<>();
        check("resized edge snaps to the container edge", Snap.edge(true, 98, new Rectangle(10, 10, 88, 10), t, g) == 100 && g.size() == 1, g);
        Snap.Targets none = new Snap.Targets(new Rectangle(0, 0, 100, 100), List.of(), 1, 3);
        m = Snap.move(new Rectangle(20, 20, 8, 8), 7, 9, none);
        check("grid 1, nothing near: no snapping", m.dx() == 7 && m.dy() == 9, m);

        IfType iface = IfType.instances[2851];
        Document doc = new Document(iface, Region.VIEWPORT);
        SceneLayout layout = SceneLayout.of(doc, x -> true);

        // Nudging merges a burst into one step.
        int x0 = iface.childX[3], y0 = iface.childY[3];
        Layers.nudge(List.of(layer(iface, 3)), 1, 0);
        Layers.nudge(List.of(layer(iface, 3)), 1, 0);
        Layers.nudge(List.of(layer(iface, 3)), 0, -10);
        check("nudges", iface.childX[3] == x0 + 2 && iface.childY[3] == y0 - 10, iface.childX[3] + "," + iface.childY[3]);
        History.undo();
        check("a burst of nudges undoes in one step", iface.childX[3] == x0 && iface.childY[3] == y0, iface.childX[3] + "," + iface.childY[3]);

        // movable(): a layer inside a selected container goes with it.
        IfType bank = IfType.instances[5292], inner = IfType.instances[5385];
        int innerLayer = -1; for (int i = 0; i < bank.childID.length; i++) if (bank.childID[i] == 5385) innerLayer = i;
        Selected innerSel = new Selected(inner, bank, innerLayer, -1);
        Selected child = new Selected(IfType.instances[inner.childID[0]], inner, 0, innerLayer);
        check("movable leaves out what is inside a selected container", Layers.movable(List.of(innerSel, child)).equals(List.of(innerSel)), Layers.movable(List.of(innerSel, child)));

        // Copy a sprite and a container (with its child) from the bank; paste into 2851.
        int count = iface.childID.length;
        Layers.copy(List.of(layer(bank, 0), innerSel));
        List<Selected> pasted = Layers.paste(doc, List.of(Selected.whole(iface)));
        check("paste adds both on top", iface.childID.length == count + 2 && pasted.size() == 2 && pasted.get(0).layer() == count, pasted.size());
        IfType p0 = pasted.get(0).component(), p1 = pasted.get(1).component();
        check("pasted get new IDs after the cache's own", p0.id >= IfType.instances.length - Interfaces.EXTRA_IDS && p1.id > p0.id, p0.id + "," + p1.id);
        check("pasted copy has the original's data", Objects.equals(p0.imageName, IfType.instances[bank.childID[0]].imageName) && p0.width == IfType.instances[bank.childID[0]].width, p0.imageName);
        check("pasted belong to 2851", p0.parentID == 2851 && p1.parentID == 2851, p0.parentID);
        IfType pastedChild = IfType.instances[p1.childID[0]];
        check("pasted container has its own copy of its child", p1.childID[0] != inner.childID[0] && pastedChild != null && pastedChild.type == IfType.instances[inner.childID[0]].type && pastedChild.parentID == 2851, p1.childID[0]);
        check("position kept", iface.childX[count] == bank.childX[0] && iface.childY[count] == bank.childY[0], iface.childX[count]);
        List<Selected> again = Layers.paste(doc, pasted.subList(1, 2));
        check("a second paste is independent, after the selected layer", again.get(0).layer() == count + 2 && again.get(0).component().id != p0.id && again.get(1).component() != p1, again.get(0).layer());
        byte[] withPaste = InterfaceCodec.encodeAll();
        History.undo();
        History.undo();
        check("undoing pastes removes them and their IDs", iface.childID.length == count && IfType.instances[p0.id] == null && IfType.instances[p1.childID[0]] == null, iface.childID.length);

        // Duplicate layers 2 and 5: each lands after its original.
        int id2 = iface.childID[2], id5 = iface.childID[5];
        List<Selected> dups = Layers.duplicate(doc, List.of(layer(iface, 2), layer(iface, 5)));
        check("duplicates after their originals", iface.childID[2] == id2 && iface.childID[4] == IfType.instances[iface.childID[4]].id && iface.childID[6] == id5
            && dups.get(0).layer() == 3 && dups.get(1).layer() == 7 && dups.get(0).component().id == iface.childID[3] && dups.get(1).component().id == iface.childID[7]
            && iface.childX[3] == iface.childX[2] && iface.childX[7] == iface.childX[6], dups.get(0).layer() + "," + dups.get(1).layer());
        History.undo();

        // Cut and delete.
        int cutId = iface.childID[1];
        Layers.cut(List.of(layer(iface, 1)));
        check("cut removes", iface.childID.length == count - 1 && iface.childID[1] != cutId, "");
        List<Selected> back = Layers.paste(doc, List.of(Selected.whole(iface)));
        check("cut then paste gives a copy with a new ID", back.size() == 1 && back.get(0).component().id != cutId && back.get(0).component().imageName != null, back.get(0).component().id);
        History.undo(); History.undo();
        int a1 = iface.childID[1], a3 = iface.childID[3], a2 = iface.childID[2], a4 = iface.childID[4];
        Layers.delete(List.of(layer(iface, 1), layer(iface, 3)));
        check("delete two layers of one container", iface.childID[1] == a2 && iface.childID[2] == a4 && iface.childID.length == count - 2, "");
        History.undo();

        // Align left: three layers to the leftmost.
        List<Selected> three = List.of(layer(iface, 124), layer(iface, 125), layer(iface, 126)); // the three "Select ..." texts
        Layers.align(layout, three, Layers.Align.LEFT);
        SceneLayout after = SceneLayout.of(doc, x -> true);
        Set<Integer> lefts = new HashSet<>(); for (Selected s : three) lefts.add(after.find(s).bounds().x);
        check("align left", lefts.size() == 1, lefts);
        History.undo();
        Layers.align(layout, List.of(layer(iface, 124)), Layers.Align.RIGHT);
        after = SceneLayout.of(doc, x -> true);
        Rectangle b = after.find(layer(iface, 124)).bounds();
        check("a single layer aligns to its container", b.x + b.width == after.root().bounds().x + after.root().bounds().width, b);
        History.undo();

        // Distribute four sprites horizontally: equal gaps.
        List<Selected> four = List.of(layer(iface, 0), layer(iface, 5), layer(iface, 9), layer(iface, 15));
        Layers.distribute(layout, four, true);
        after = SceneLayout.of(doc, x -> true);
        List<Rectangle> rs = new ArrayList<>(); for (Selected s : four) rs.add(after.find(s).bounds());
        rs.sort(Comparator.comparingInt(r -> r.x));
        List<Integer> gaps = new ArrayList<>(); for (int i = 1; i < rs.size(); i++) gaps.add(rs.get(i).x - (rs.get(i - 1).x + rs.get(i - 1).width));
        check("distribute: equal gaps (to a pixel)", Collections.max(gaps) - Collections.min(gaps) <= 1, gaps);
        History.undo();

        // Everything undone equals the cache; a pasted state saves and reloads the same.
        check("everything undone equals the cache", Arrays.equals(original, InterfaceCodec.encodeAll()), "");
        InterfaceCodec.decodeAll(withPaste);
        IfType.instances = Arrays.copyOf(IfType.instances, Math.max(IfType.instances.length, withPaste.length));
        check("pasted interfaces save and reload unchanged", Arrays.equals(withPaste, InterfaceCodec.encodeAll()), "");
        System.out.println(failures == 0 ? "ALL PASSED" : failures + " FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }
}
