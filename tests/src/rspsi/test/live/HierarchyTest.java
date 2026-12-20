package rspsi.test.live;

import javax.swing.*;
import javax.swing.tree.*;
import java.awt.*;
import java.awt.event.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.List;
import client.IfType;
import rspsi.*;
import rspsi.scene.*;

/** Phase 2 audit: real mouse-event drags in the Hierarchy, regions, nested roots, Keep Shown. */
public class HierarchyTest {
    static rspsi.gui.Workspace w;
    static JTree tree;
    static int fails;

    static void stage(String name) throws Exception {
        Thread.sleep(1500);
        Rectangle[] b = new Rectangle[1];
        SwingUtilities.invokeAndWait(() -> b[0] = w.getWindow().getBounds());
        System.out.println("STAGE " + name + " " + b[0].x + "," + b[0].y + "," + b[0].width + "," + b[0].height);
        Thread.sleep(3000);
    }
    static void check(String what, boolean ok, Object detail) {
        if (!ok) fails++;
        System.out.println((ok ? "PASS " : "FAIL ") + what + " : " + detail);
    }
    static void post(AWTEvent e) throws Exception {
        Toolkit.getDefaultToolkit().getSystemEventQueue().postEvent(e);
        Thread.sleep(120);
        SwingUtilities.invokeAndWait(() -> {});
    }
    static void mouse(Component c, int id, int x, int y, int mods) throws Exception {
        int button = (id == MouseEvent.MOUSE_PRESSED || id == MouseEvent.MOUSE_RELEASED) ? MouseEvent.BUTTON1 : MouseEvent.NOBUTTON;
        int down = (id == MouseEvent.MOUSE_PRESSED || id == MouseEvent.MOUSE_DRAGGED) ? InputEvent.BUTTON1_DOWN_MASK : 0;
        post(new MouseEvent(c, id, System.currentTimeMillis(), mods | down, x, y, 1, false, button));
    }
    static <T> T ui(java.util.concurrent.Callable<T> c) throws Exception {
        if (SwingUtilities.isEventDispatchThread()) return c.call();
        Object[] r = new Object[1]; Exception[] e = new Exception[1];
        SwingUtilities.invokeAndWait(() -> { try { r[0] = c.call(); } catch (Exception x) { e[0] = x; } });
        if (e[0] != null) throw e[0];
        @SuppressWarnings("unchecked") T t = (T) r[0]; return t;
    }
    static String sel() {
        StringBuilder s = new StringBuilder();
        for (Selected x : Editor.selection()) s.append(x.isWhole() ? "whole:" : "").append(x.component().id).append(" ");
        return s.toString().trim();
    }
    /** The row whose label starts with a layer and the id, under the active document. */
    static int row(int id) throws Exception {
        return ui(() -> {
            for (int r = 0; r < tree.getRowCount(); r++) {
                String label = tree.getPathForRow(r).getLastPathComponent().toString();
                if (label.contains("[" + id + ",") || label.startsWith(id + ":")) return r;
            }
            return -1;
        });
    }
    static Rectangle rowBounds(int row) throws Exception { return ui(() -> tree.getRowBounds(row)); }
    static void expandAll() throws Exception {
        SwingUtilities.invokeAndWait(() -> { for (int r = 0; r < tree.getRowCount(); r++) tree.expandRow(r); });
    }
    /** Drags from the middle of one row to a y offset within another row. */
    static void drag(int fromRow, int toRow, double fraction, boolean release) throws Exception {
        Rectangle a = rowBounds(fromRow);
        Rectangle b = rowBounds(toRow);
        int x = a.x + 40, y = a.y + a.height / 2;
        int ty = b.y + (int) (b.height * fraction);
        mouse(tree, MouseEvent.MOUSE_PRESSED, x, y, 0);
        mouse(tree, MouseEvent.MOUSE_DRAGGED, x, y + (ty > y ? 3 : -3), 0);
        mouse(tree, MouseEvent.MOUSE_DRAGGED, x, (y + ty) / 2, 0);
        mouse(tree, MouseEvent.MOUSE_DRAGGED, b.x + 40, ty, 0);
        if (release) mouse(tree, MouseEvent.MOUSE_RELEASED, b.x + 40, ty, 0);
    }
    static Object field(Object o, String name) throws Exception {
        Field f = o.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(o);
    }
    static boolean dialogShowing() {
        for (Window win : Window.getWindows()) if (win instanceof Dialog && win.isShowing()) return true;
        return false;
    }

    public static void main(String[] a) throws Exception {
        rspsi.test.Harness.watchdog(600);
        rspsi.test.LiveHarness.freshSettings();
        Main.main(new String[0]);
        while (Editor.workspace == null || !Editor.workspace.ingame) Thread.sleep(200);
        Thread.sleep(1500);
        w = Editor.workspace;
        tree = w.hierarchy.getTree();
        SwingUtilities.invokeAndWait(() -> Editor.open(2851));
        Thread.sleep(800);
        IfType iface = Interfaces.get(2851);
        int[] before = iface.childID.clone();

        // 1. Reorder by dragging layer 0 to just below layer 3 (the bottom edge of its row).
        int r0 = row(before[0]), r3 = row(before[3]);
        drag(r0, r3, 0.9, false);
        Object drop = field(w.hierarchy, "drop");
        check("drag shows a drop line", drop != null && drop.toString().contains("into=false"), drop);
        stage("drag-line");
        Rectangle b3 = rowBounds(r3);
        mouse(tree, MouseEvent.MOUSE_RELEASED, b3.x + 40, b3.y + (int) (b3.height * 0.9), 0);
        int[] expect = {before[1], before[2], before[3], before[0], before[4]};
        check("drag reorders", Arrays.equals(Arrays.copyOf(iface.childID, 5), expect), Arrays.toString(Arrays.copyOf(iface.childID, 5)));
        check("moved layer selected", sel().equals("" + before[0]) && Editor.selection().get(0).layer() == 3, sel());
        check("one undo step", "Move layer".equals(History.undoName()), History.undoName());
        SwingUtilities.invokeAndWait(History::undo);
        check("undo", Arrays.equals(iface.childID, before), "");

        // 2. Dropping where it already is does nothing.
        String undoBefore = History.undoName();
        drag(row(before[2]), row(before[2]), 0.1, true);
        check("no-op drop does nothing", Arrays.equals(iface.childID, before) && Objects.equals(History.undoName(), undoBefore), History.undoName());

        // 3. Multiple selection: a click keeps one; a drag moves all.
        int ra = row(before[5]), rb = row(before[7]);
        SwingUtilities.invokeAndWait(() -> tree.setSelectionPaths(new TreePath[]{tree.getPathForRow(ra), tree.getPathForRow(rb)}));
        check("two selected", Editor.selection().size() == 2, sel());
        drag(ra, row(before[10]), 0.9, true);
        int[] after = iface.childID;
        int pa = indexOf(after, before[5]), pb = indexOf(after, before[7]);
        check("multi drag moves both, in order, after layer 10", pb == pa + 1 && after[pa - 1] == before[10] && after.length == before.length, "at " + pa + "," + pb + " sel " + sel());
        SwingUtilities.invokeAndWait(History::undo);
        check("undo multi", Arrays.equals(iface.childID, before), "");
        int r5 = row(before[5]), r7 = row(before[7]);
        SwingUtilities.invokeAndWait(() -> tree.setSelectionPaths(new TreePath[]{tree.getPathForRow(r5), tree.getPathForRow(r7)}));
        Rectangle rr = rowBounds(row(before[5]));
        mouse(tree, MouseEvent.MOUSE_PRESSED, rr.x + 40, rr.y + 5, 0);
        mouse(tree, MouseEvent.MOUSE_RELEASED, rr.x + 40, rr.y + 5, 0);
        check("click in a multi-selection selects just that row", sel().equals("" + before[5]), sel());

        // 4. Bank: into a container, by its row's middle; a container not into itself; Escape cancels.
        SwingUtilities.invokeAndWait(() -> Editor.open(5292));
        Thread.sleep(600);
        expandAll();
        IfType bank = Interfaces.get(5292), inner = Interfaces.get(5385);
        int[] bankBefore = bank.childID.clone(), innerBefore = inner.childID.clone();
        int layer = ui(() -> {
            for (var pl : w.sceneLayout().all()) if (pl.selected().parent() == bank && pl.selected().component().type != 0 && !pl.visible().isEmpty()) return pl.selected().layer();
            return -1;
        });
        int moved = bank.childID[layer];
        Rectangle was = ui(() -> { for (var pl : w.sceneLayout().all()) if (pl.selected().parent() == bank && pl.selected().layer() == layer) return pl.bounds(); return null; });
        drag(row(moved), row(5385), 0.5, false);
        drop = field(w.hierarchy, "drop");
        check("container row shows into", drop != null && drop.toString().contains("into=true"), drop);
        stage("drag-into");
        Rectangle bi = rowBounds(row(5385));
        mouse(tree, MouseEvent.MOUSE_RELEASED, bi.x + 40, bi.y + bi.height / 2, 0);
        Rectangle now = ui(() -> { for (var pl : w.sceneLayout().all()) if (pl.selected().component().id == moved) return pl.bounds(); return null; });
        check("dropped into the container, same place on screen", inner.childID[inner.childID.length - 1] == moved && was.equals(now), was + " -> " + now);
        SwingUtilities.invokeAndWait(History::undo);
        check("undo into", Arrays.equals(bank.childID, bankBefore) && Arrays.equals(inner.childID, innerBefore), "");
        undoBefore = History.undoName();
        drag(row(5385), row(5385), 0.5, true);
        check("container into itself refused", Arrays.equals(bank.childID, bankBefore) && Objects.equals(History.undoName(), undoBefore), "");
        stage("focus");
        SwingUtilities.invokeAndWait(() -> tree.requestFocus());
        Thread.sleep(300);
        drag(row(bank.childID[0]), row(bank.childID[4]), 0.9, false);
        rspsi.test.LiveHarness.dispatchKey(new KeyEvent(tree, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, KeyEvent.VK_ESCAPE, KeyEvent.CHAR_UNDEFINED));
        Rectangle b4 = rowBounds(row(bank.childID[4]));
        mouse(tree, MouseEvent.MOUSE_RELEASED, b4.x + 40, b4.y + 18, 0);
        check("escape cancels a drag", Arrays.equals(bank.childID, bankBefore) && field(w.hierarchy, "drop") == null, "");

        // 5. Cmd+Z while typing in the search box is not the interface's undo.
        SwingUtilities.invokeAndWait(() -> { History.record("test edit", List.of(5292), () -> bank.childX[0] += 1); });
        Field sf = rspsi.gui.HierarchyPanel.class.getDeclaredField("search"); sf.setAccessible(true);
        JTextField search = (JTextField) sf.get(w.hierarchy);
        SwingUtilities.invokeAndWait(() -> search.requestFocus());
        Thread.sleep(300);
        int menu = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        rspsi.test.LiveHarness.dispatchKey(new KeyEvent(search, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), menu, KeyEvent.VK_Z, KeyEvent.CHAR_UNDEFINED));
        check("cmd+Z in a text field leaves the interface alone", bank.childX[0] == bankBefore.length * 0 + Interfaces.get(5292).childX[0] && "test edit".equals(History.undoName()), History.undoName());
        SwingUtilities.invokeAndWait(() -> w.requestFocus());
        Thread.sleep(300);
        rspsi.test.LiveHarness.dispatchKey(new KeyEvent(w, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), menu, KeyEvent.VK_Z, KeyEvent.CHAR_UNDEFINED));
        check("cmd+Z in the Scene undoes", !"test edit".equals(History.undoName()), History.undoName());

        // 6. The tree's root shows "*" after an edit.
        SwingUtilities.invokeAndWait(() -> History.record("test edit", List.of(5292), () -> bank.childX[0] += 1));
        int rootRow = row(5292);
        String label = ui(() -> {
            int r = rootRow;
            Object node = tree.getPathForRow(r).getLastPathComponent();
            return ((JLabel) tree.getCellRenderer().getTreeCellRendererComponent(tree, node, false, true, false, r, false)).getText();
        });
        check("tree root marks unsaved", label.startsWith("* "), label);
        SwingUtilities.invokeAndWait(History::undo);

        // 7. Changing the type in the Inspector shows that type's properties.
        SwingUtilities.invokeAndWait(() -> { Editor.select(List.of(new Selected(Interfaces.get(bank.childID[0]), bank, 0, -1))); w.selectionChanged(); });
        int oldType = Interfaces.get(bank.childID[0]).type;
        SwingUtilities.invokeAndWait(() -> { for (var p : w.propertyPanel.getSheet().getProperties()) if (p.getName().equals("type")) p.setValue(4); });
        Thread.sleep(400);
        boolean hasText = ui(() -> { for (var p : w.propertyPanel.getSheet().getProperties()) if (p.getName().equals("text")) return true; return false; });
        check("type change shows the new type's properties", hasText, "type " + oldType + " -> " + Interfaces.get(bank.childID[0]).type);
        SwingUtilities.invokeAndWait(History::undo);

        // 8. Fullscreen: switching back to its tab does not ask again.
        SwingUtilities.invokeAndWait(() -> { Editor.active().region = Region.FULLSCREEN; Editor.display(); w.documentsChanged(); });
        SwingUtilities.invokeLater(() -> Editor.activate(Editor.find(Interfaces.get(2851))));
        Thread.sleep(600);
        SwingUtilities.invokeLater(() -> Editor.activate(Editor.find(Interfaces.get(5292))));
        Thread.sleep(1000);
        check("fullscreen tab switch asks nothing", !dialogShowing() && w.fullscreenInterfaceID == 5292, "dialog " + dialogShowing());
        SwingUtilities.invokeAndWait(() -> { Editor.active().region = Region.VIEWPORT; Editor.display(); w.documentsChanged(); });

        // 9. A nested container opened on its own is hit-tested where it is drawn.
        SwingUtilities.invokeAndWait(() -> Editor.open(5385));
        Thread.sleep(800);
        Rectangle nestedRoot = ui(() -> w.sceneLayout().root().bounds());
        Rectangle inBank = ui(() -> { SceneLayout l = SceneLayout.of(Editor.find(bank), x -> true); for (var pl : l.all()) if (pl.selected().component().id == 5385) return pl.bounds(); return null; });
        check("nested root laid out where its parent draws it", nestedRoot.equals(inBank), nestedRoot + " vs " + inBank);
        SceneLayout.Placed child = ui(() -> w.sceneLayout().all().isEmpty() ? null : w.sceneLayout().all().get(0));
        if (child != null) {
            Rectangle v = child.visible();
            int cx = v.x + Math.min(5, v.width / 2), cy = v.y + Math.min(5, v.height / 2);
            mouse(w, MouseEvent.MOUSE_MOVED, cx, cy, 0);
            mouse(w, MouseEvent.MOUSE_PRESSED, cx, cy, 0);
            mouse(w, MouseEvent.MOUSE_RELEASED, cx, cy, 0);
            check("click selects inside the nested root", sel().equals("" + child.selected().component().id), sel() + " expected " + child.selected().component().id);
        }
        stage("nested");

        // 10. Keep Shown: the bank stays while an inventory-region interface is edited.
        SwingUtilities.invokeAndWait(() -> Editor.close(Editor.find(Interfaces.get(5385))));
        int side = Interfaces.get(5063) != null ? 5063 : 3213;
        SwingUtilities.invokeAndWait(() -> {
            Editor.find(bank).keepShown = true;
            Editor.open(side);
            Editor.show(Region.SIDEBAR);
            w.documentsChanged();
        });
        Thread.sleep(800);
        check("kept-shown bank stays on screen", w.viewportInterfaceID == 5292 && w.sidebarInterfaceID == Interfaces.get(side).parentID, "viewport " + w.viewportInterfaceID + " sidebar " + w.sidebarInterfaceID);
        stage("keep-shown");
        mouse(w, MouseEvent.MOUSE_PRESSED, 200, 300, 0);
        mouse(w, MouseEvent.MOUSE_RELEASED, 200, 300, 0);
        check("clicking the kept-shown bank switches to it", Editor.active() == Editor.find(bank), Editor.active().root.id + " sel " + sel());

        // 11. Preview hides the editor's outlines.
        SwingUtilities.invokeAndWait(() -> w.setPreview(true));
        stage("preview");
        SwingUtilities.invokeAndWait(() -> w.setPreview(false));

        System.out.println("DONE fails=" + fails);
        System.exit(0);
    }

    static int indexOf(int[] a, int v) { for (int i = 0; i < a.length; i++) if (a[i] == v) return i; return -1; }
}
