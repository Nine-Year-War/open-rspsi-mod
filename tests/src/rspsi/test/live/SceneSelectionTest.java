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

/** Phase 2: selecting in the Scene, the Hierarchy's eyes, search and drag-and-drop, Preview. */
public class SceneSelectionTest {
    static rspsi.gui.Workspace w;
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
        Thread.sleep(150);
        SwingUtilities.invokeAndWait(() -> {});
    }
    static void mouse(Component c, int id, int x, int y, int mods) throws Exception {
        int button = (id == MouseEvent.MOUSE_PRESSED || id == MouseEvent.MOUSE_RELEASED || id == MouseEvent.MOUSE_CLICKED) ? MouseEvent.BUTTON1 : MouseEvent.NOBUTTON;
        int down = (id == MouseEvent.MOUSE_PRESSED || id == MouseEvent.MOUSE_DRAGGED) ? InputEvent.BUTTON1_DOWN_MASK : 0;
        post(new MouseEvent(c, id, System.currentTimeMillis(), mods | down, x, y, 1, false, button));
    }
    static void click(int x, int y, int mods) throws Exception {
        mouse(w, MouseEvent.MOUSE_MOVED, x, y, 0);
        mouse(w, MouseEvent.MOUSE_PRESSED, x, y, mods);
        mouse(w, MouseEvent.MOUSE_RELEASED, x, y, mods);
    }
    static String sel() {
        StringBuilder s = new StringBuilder();
        for (Selected x : Editor.selection()) s.append(x.isWhole() ? "whole:" : "").append(x.component().id).append(" ");
        return s.toString().trim();
    }
    static String treeSel() {
        TreePath[] paths = w.hierarchy.getTree().getSelectionPaths();
        if (paths == null) return "";
        StringBuilder s = new StringBuilder();
        for (TreePath p : paths) s.append("[").append(((DefaultMutableTreeNode) p.getLastPathComponent()).getUserObject()).append("] ");
        return s.toString().trim();
    }
    static <T> T ui(java.util.concurrent.Callable<T> c) throws Exception {
        if (SwingUtilities.isEventDispatchThread()) return c.call();
        Object[] r = new Object[1];
        Exception[] e = new Exception[1];
        SwingUtilities.invokeAndWait(() -> { try { r[0] = c.call(); } catch (Exception x) { e[0] = x; } });
        if (e[0] != null) throw e[0];
        @SuppressWarnings("unchecked") T t = (T) r[0];
        return t;
    }

    public static void main(String[] a) throws Exception {
        rspsi.test.Harness.watchdog(600);
        rspsi.test.LiveHarness.freshSettings();
        Main.main(new String[0]);
        while (Editor.workspace == null || !Editor.workspace.ingame) Thread.sleep(200);
        Thread.sleep(1500);
        w = Editor.workspace;
        SwingUtilities.invokeAndWait(() -> Editor.open(2851));
        Thread.sleep(1000);

        // Hover and click.
        Point p = new Point(70, 205);
        SceneLayout.Placed expect = ui(() -> w.sceneLayout().pick(p));
        mouse(w, MouseEvent.MOUSE_MOVED, p.x, p.y, 0);
        check("hover is the pick", w.getHovered() != null && w.getHovered().selected().equals(expect.selected()), w.getHovered() == null ? null : w.getHovered().selected().component().id);
        check("pick is not a container", expect.selected().component().type != 0, expect.selected().component().id + " type " + expect.selected().component().type);
        stage("hover");
        click(p.x, p.y, 0);
        check("click selects the pick", sel().equals("" + expect.selected().component().id), sel());
        check("tree shows it", treeSel().contains("[" + expect.selected().component().id + ","), treeSel());
        check("inspector shows it", w.propertyPanel.getSheet().getProperties().length > 0, "");

        // Alt-click cycles through everything under the mouse.
        List<Integer> hits = ui(() -> w.sceneLayout().hits(p).stream().map(h -> h.selected().component().id).toList());
        List<Integer> cycled = new ArrayList<>();
        for (int i = 0; i < hits.size() + 1; i++) {
            click(p.x, p.y, InputEvent.ALT_DOWN_MASK);
            cycled.add(Editor.selection().get(0).component().id);
        }
        check("alt-click cycles", cycled.subList(0, hits.size()).equals(rotate(hits, 1)) && cycled.get(hits.size()).equals(cycled.get(0)), "hits " + hits + " cycled " + cycled);

        // Shift/Cmd-click adds and removes.
        int menu = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        click(p.x, p.y, 0);
        click(261, 75, InputEvent.SHIFT_DOWN_MASK);
        check("shift-click adds", sel().equals(expect.selected().component().id + " 2976") || sel().equals("2976 " + expect.selected().component().id), sel());
        check("tree shows both", treeSel().contains("2976") && treeSel().contains("" + expect.selected().component().id), treeSel());
        click(261, 75, menu);
        check("cmd-click removes", sel().equals("" + expect.selected().component().id), sel());
        click(5, 5, 0);
        check("click off the interface selects it whole", sel().equals("whole:2851"), sel());

        // Box select.
        mouse(w, MouseEvent.MOUSE_PRESSED, 200, 60, 0);
        mouse(w, MouseEvent.MOUSE_DRAGGED, 260, 120, 0);
        mouse(w, MouseEvent.MOUSE_DRAGGED, 335, 175, 0);
        check("box shown", w.getSelectionBox() != null, w.getSelectionBox());
        stage("box");
        List<Integer> inside = ui(() -> w.sceneLayout().within(new Rectangle(200, 60, 135, 115)).stream().map(h -> h.selected().component().id).toList());
        mouse(w, MouseEvent.MOUSE_RELEASED, 335, 175, 0);
        List<Integer> got = Editor.selection().stream().map(s -> s.component().id).toList();
        check("box selects what is inside", got.equals(inside) && !got.isEmpty(), got);
        check("box gone", w.getSelectionBox() == null, "");
        stage("selected");

        // Escape deselects (the window must have the keyboard).
        stage("focus");
        SwingUtilities.invokeAndWait(() -> w.requestFocus());
        Thread.sleep(500);
        rspsi.test.LiveHarness.dispatchKey(new KeyEvent(w, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, KeyEvent.VK_ESCAPE, KeyEvent.CHAR_UNDEFINED));
        Thread.sleep(300);
        check("escape deselects", sel().equals("whole:2851"), sel() + " focus " + KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner());

        // The eye hides a layer in the Scene, without selecting it.
        click(261, 75, 0);
        JTree tree = w.hierarchy.getTree();
        int row = ui(() -> {
            for (int r = 0; r < tree.getRowCount(); r++) if (tree.getPathForRow(r).getLastPathComponent().toString().contains("[2976,")) return r;
            return -1;
        });
        click(70, 205, 0);
        String before = sel();
        Rectangle rb = ui(() -> tree.getRowBounds(row));
        mouse(tree, MouseEvent.MOUSE_PRESSED, rb.x + 6, rb.y + rb.height / 2, 0);
        mouse(tree, MouseEvent.MOUSE_RELEASED, rb.x + 6, rb.y + rb.height / 2, 0);
        check("eye hides", Editor.active().hidden.contains(2976), Editor.active().hidden);
        check("eye does not select", sel().equals(before), sel());
        SceneLayout.Placed under = ui(() -> w.sceneLayout().pick(new Point(261, 75)));
        check("hidden is not picked", under == null || under.selected().component().id != 2976, under == null ? null : under.selected().component().id);
        stage("hidden");
        mouse(tree, MouseEvent.MOUSE_PRESSED, rb.x + 6, rb.y + rb.height / 2, 0);
        mouse(tree, MouseEvent.MOUSE_RELEASED, rb.x + 6, rb.y + rb.height / 2, 0);
        check("eye shows again", !Editor.active().hidden.contains(2976), Editor.active().hidden);

        // Search.
        Field f = rspsi.gui.HierarchyPanel.class.getDeclaredField("search");
        f.setAccessible(true);
        JTextField search = (JTextField) f.get(w.hierarchy);
        SwingUtilities.invokeAndWait(() -> { search.setText("arms"); search.postActionEvent(); });
        check("search finds text", sel().equals("2977"), sel());
        SwingUtilities.invokeAndWait(() -> { search.setText("model"); search.postActionEvent(); });
        String m1 = sel();
        SwingUtilities.invokeAndWait(() -> search.postActionEvent());
        check("search finds next", !sel().equals(m1) && Interfaces.get(Integer.parseInt(sel())).type == 6, m1 + " then " + sel());

        // Preview gives the game the mouse.
        click(261, 75, 0);
        SwingUtilities.invokeAndWait(() -> w.setPreview(true));
        click(70, 205, 0);
        check("preview: click does not select", sel().equals("2976") && w.gameInput && w.getHovered() == null, sel());
        stage("preview");
        SwingUtilities.invokeAndWait(() -> w.setPreview(false));
        check("edit again", !w.gameInput, "");

        // Drag and drop in the Hierarchy (the move itself, by reflection).
        SwingUtilities.invokeAndWait(() -> Editor.open(5292));
        Thread.sleep(800);
        IfType bank = Interfaces.get(5292), inner = Interfaces.get(5385);
        int[][] bankBefore = {bank.childID.clone(), bank.childX.clone(), bank.childY.clone()};
        int[][] innerBefore = {inner.childID.clone(), inner.childX.clone(), inner.childY.clone()};
        Object handler = w.hierarchy; // moves layers itself (see HierarchyPanel.move)
        Class<?> nodeClass = Class.forName("rspsi.gui.HierarchyPanel$Node");
        Class<?> targetClass = Class.forName("rspsi.gui.HierarchyPanel$Target");
        Constructor<?> node = nodeClass.getDeclaredConstructors()[0]; node.setAccessible(true);
        Constructor<?> target = targetClass.getDeclaredConstructors()[0]; target.setAccessible(true);
        Method move = handler.getClass().getDeclaredMethod("move", List.class, targetClass); move.setAccessible(true);
        Document doc = Editor.active();
        Object n0 = node.newInstance(doc, bank, 0, -1, bank.childID[0], "x");
        SwingUtilities.invokeAndWait(() -> { try { move.invoke(handler, List.of(n0), target.newInstance(doc, bank, 3)); } catch (Exception e) { throw new RuntimeException(e); } });
        int[] expectOrder = bankBefore[0].clone();
        expectOrder[0] = bankBefore[0][1]; expectOrder[1] = bankBefore[0][2]; expectOrder[2] = bankBefore[0][0];
        check("reorder", Arrays.equals(bank.childID, expectOrder) && bank.childX[2] == bankBefore[1][0], Arrays.toString(Arrays.copyOf(bank.childID, 5)));
        check("moved layer selected", sel().equals("" + bankBefore[0][0]) && Editor.selection().get(0).layer() == 2, sel() + " L" + Editor.selection().get(0).layer());

        // Into a container, keeping its place on screen. Pick a layer that is drawn.
        int layer = ui(() -> {
            for (var pl : w.sceneLayout().all()) if (pl.selected().parent() == bank && pl.selected().component().type != 0 && !pl.visible().isEmpty()) return pl.selected().layer();
            return -1;
        });
        int movedId = bank.childID[layer];
        Rectangle was = ui(() -> { for (var pl : w.sceneLayout().all()) if (pl.selected().parent() == bank && pl.selected().layer() == layer) return pl.bounds(); return null; });
        Object nl = node.newInstance(doc, bank, layer, -1, movedId, "x");
        int innerCount = inner.childID.length;
        SwingUtilities.invokeAndWait(() -> { try { move.invoke(handler, List.of(nl), target.newInstance(doc, inner, innerCount)); } catch (Exception e) { throw new RuntimeException(e); } });
        Rectangle now = ui(() -> { for (var pl : w.sceneLayout().all()) if (pl.selected().parent() == inner && pl.selected().layer() == innerCount) return pl.bounds(); return null; });
        check("reparent keeps place", inner.childID[innerCount] == movedId && was.equals(now) && bank.childID.length == bankBefore[0].length - 1, movedId + " was " + was + " now " + now);
        check("reparented selected", sel().equals("" + movedId) && Editor.selection().get(0).parent() == inner, sel());
        check("tree shows it inside", treeSel().contains("[" + movedId + ","), treeSel());
        stage("reparented");
        SwingUtilities.invokeAndWait(() -> { History.undo(); History.undo(); });
        check("undo restores bank", Arrays.equals(bank.childID, bankBefore[0]) && Arrays.equals(bank.childX, bankBefore[1]) && Arrays.equals(bank.childY, bankBefore[2]), "");
        check("undo restores inner", Arrays.equals(inner.childID, innerBefore[0]) && Arrays.equals(inner.childX, innerBefore[1]) && Arrays.equals(inner.childY, innerBefore[2]), "");
        SwingUtilities.invokeAndWait(() -> { History.redo(); History.redo(); });
        check("redo", inner.childID.length == innerCount + 1 && inner.childID[innerCount] == movedId, "");
        SwingUtilities.invokeAndWait(() -> { History.undo(); History.undo(); });

        System.out.println("DONE fails=" + fails);
        System.exit(0);
    }

    static List<Integer> rotate(List<Integer> l, int by) {
        List<Integer> r = new ArrayList<>();
        for (int i = 0; i < l.size(); i++) r.add(l.get((i + by) % l.size()));
        return r;
    }
}
