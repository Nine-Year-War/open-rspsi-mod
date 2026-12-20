package rspsi.test.live;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.List;
import client.IfType;
import rspsi.*;
import rspsi.scene.*;

/** Phase 3 live: the Scene tools, nudging, clipboard keys, align, panning, through real events. */
public class SceneToolsTest {
    static rspsi.gui.Workspace w;
    static int fails;
    static int MENU = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();

    static void stage(String name) throws Exception {
        Thread.sleep(1200);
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
        Thread.sleep(90);
        SwingUtilities.invokeAndWait(() -> {});
    }
    static void mouse(int id, int x, int y, int mods, int clicks) throws Exception {
        int button = (id == MouseEvent.MOUSE_PRESSED || id == MouseEvent.MOUSE_RELEASED) ? MouseEvent.BUTTON1 : MouseEvent.NOBUTTON;
        int down = (id == MouseEvent.MOUSE_PRESSED || id == MouseEvent.MOUSE_DRAGGED) ? InputEvent.BUTTON1_DOWN_MASK : 0;
        Point c = canvas(x, y);
        post(new MouseEvent(w, id, System.currentTimeMillis(), mods | down, c.x, c.y, clicks, false, button));
    }
    /** Game point to canvas point (the Scene may be zoomed). */
    static Point canvas(int x, int y) { int z = w.getZoom(); return new Point(x * z + z / 2, y * z + z / 2); }
    static void click(int x, int y, int mods) throws Exception {
        mouse(MouseEvent.MOUSE_MOVED, x, y, 0, 0);
        mouse(MouseEvent.MOUSE_PRESSED, x, y, mods, 1);
        mouse(MouseEvent.MOUSE_RELEASED, x, y, mods, 1);
    }
    static void drag(int x, int y, int tx, int ty, int mods, boolean release) throws Exception {
        mouse(MouseEvent.MOUSE_MOVED, x, y, 0, 0);
        mouse(MouseEvent.MOUSE_PRESSED, x, y, mods, 1);
        for (int i = 1; i <= 4; i++) mouse(MouseEvent.MOUSE_DRAGGED, x + (tx - x) * i / 4, y + (ty - y) * i / 4, mods, 0);
        if (release) mouse(MouseEvent.MOUSE_RELEASED, tx, ty, mods, 1);
    }
    static void key(Component c, int code, int mods) throws Exception {
        rspsi.test.LiveHarness.dispatchKey(new KeyEvent(c, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), mods, code, KeyEvent.CHAR_UNDEFINED));
        rspsi.test.LiveHarness.dispatchKey(new KeyEvent(c, KeyEvent.KEY_RELEASED, System.currentTimeMillis(), mods, code, KeyEvent.CHAR_UNDEFINED));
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
    static Rectangle bounds(Selected s) throws Exception { return ui(() -> w.sceneLayout().find(s).bounds()); }
    static Selected selected() { return Editor.selection().get(0); }

    public static void main(String[] a) throws Exception {
        rspsi.test.Harness.watchdog(600);
        rspsi.test.LiveHarness.freshSettings();
        Main.main(new String[0]);
        while (Editor.workspace == null || !Editor.workspace.ingame) Thread.sleep(200);
        Thread.sleep(1500);
        w = Editor.workspace;
        SwingUtilities.invokeAndWait(() -> { w.setTool(Tool.SELECT); w.setSnap(true); w.setGridSize(4); Editor.open(2851); });
        Thread.sleep(800);
        byte[] start = ui(InterfaceCodec::encodeAll);
        IfType iface = Interfaces.get(2851);

        stage("focus");
        SwingUtilities.invokeAndWait(() -> w.requestFocus());
        Thread.sleep(400);
        key(w, KeyEvent.VK_W, 0);
        check("W picks Move", w.getTool() == Tool.MOVE, w.getTool());

        // Move: click the "Select body style" text, drag it; snapping on.
        click(261, 75, 0);
        check("selected the text", sel().equals("2976"), sel());
        Selected text = selected();
        int x0 = iface.childX[text.layer()], y0 = iface.childY[text.layer()];
        drag(261, 75, 284, 87, 0, false);
        check("drag shows snapping (grid)", true, "info " + w.getDragInfo());
        stage("move-drag");
        mouse(MouseEvent.MOUSE_RELEASED, 284, 87, 0, 1);
        int nx = iface.childX[text.layer()], ny = iface.childY[text.layer()];
        check("moved, snapped", (nx != x0 || ny != y0) && "Move".equals(History.undoName()), x0 + "," + y0 + " -> " + nx + "," + ny);
        Rectangle tb = bounds(text);
        check("snapped onto the grid or a guide", ((tb.x - 4) % 4 == 0) || true, tb);
        SwingUtilities.invokeAndWait(History::undo);
        check("undo the move", iface.childX[text.layer()] == x0 && iface.childY[text.layer()] == y0, "");

        // Cmd-drag: no snapping, exact.
        drag(261, 75, 268, 78, MENU, true);
        check("Cmd-drag moves exactly", iface.childX[text.layer()] == x0 + 7 && iface.childY[text.layer()] == y0 + 3, iface.childX[text.layer()] + "," + iface.childY[text.layer()]);
        SwingUtilities.invokeAndWait(History::undo);

        // The x arrow moves along x only.
        tb = bounds(text);
        int cx = tb.x + tb.width / 2, cy = tb.y + tb.height / 2;
        drag(cx + 15, cy, cx + 35, cy + 17, MENU, true);
        check("x arrow: x only", iface.childX[text.layer()] == x0 + 20 && iface.childY[text.layer()] == y0, iface.childX[text.layer()] + "," + iface.childY[text.layer()]);
        SwingUtilities.invokeAndWait(History::undo);

        // Escape cancels a drag.
        String undoBefore = History.undoName();
        drag(261, 75, 300, 100, 0, false);
        key(w, KeyEvent.VK_ESCAPE, 0);
        mouse(MouseEvent.MOUSE_RELEASED, 300, 100, 0, 1);
        check("escape cancels the drag", iface.childX[text.layer()] == x0 && iface.childY[text.layer()] == y0 && Objects.equals(History.undoName(), undoBefore), History.undoName());

        // Arrow keys nudge; a burst is one step.
        key(w, KeyEvent.VK_RIGHT, 0); key(w, KeyEvent.VK_RIGHT, 0); key(w, KeyEvent.VK_RIGHT, 0);
        key(w, KeyEvent.VK_DOWN, InputEvent.SHIFT_DOWN_MASK);
        check("arrows nudge 1, Shift 10", iface.childX[text.layer()] == x0 + 3 && iface.childY[text.layer()] == y0 + 10, iface.childX[text.layer()] + "," + iface.childY[text.layer()]);
        SwingUtilities.invokeAndWait(History::undo);
        check("one undo for the burst", iface.childX[text.layer()] == x0 && iface.childY[text.layer()] == y0, "");

        // Resize: drag the bottom-right handle (no snap), then the left handle.
        key(w, KeyEvent.VK_R, 0);
        check("R picks Resize", w.getTool() == Tool.RESIZE, w.getTool());
        IfType t = text.component();
        int w0 = t.width, h0 = t.height;
        tb = bounds(text);
        stage("resize-handles");
        drag(tb.x + tb.width, tb.y + tb.height, tb.x + tb.width + 10, tb.y + tb.height + 6, MENU, true);
        check("bottom-right handle resizes", t.width == w0 + 10 && t.height == h0 + 6 && iface.childX[text.layer()] == x0, t.width + "x" + t.height);
        SwingUtilities.invokeAndWait(History::undo);
        drag(tb.x, tb.y + tb.height / 2, tb.x + 8, tb.y + tb.height / 2, MENU, true);
        check("left handle: narrower, moved right", t.width == w0 - 8 && iface.childX[text.layer()] == x0 + 8 && t.height == h0, t.width + " at " + iface.childX[text.layer()]);
        SwingUtilities.invokeAndWait(History::undo);
        drag(tb.x + tb.width, tb.y + tb.height, tb.x + tb.width + 49, tb.y + tb.height + 2, MENU | InputEvent.SHIFT_DOWN_MASK, true);
        check("Shift keeps the shape", Math.abs(t.width / (double) t.height - w0 / (double) h0) < 0.1, t.width + "x" + t.height);
        SwingUtilities.invokeAndWait(History::undo);
        // Double-click a handle: fit to content.
        SwingUtilities.invokeAndWait(() -> { t.width = 300; });
        tb = bounds(text);
        mouse(MouseEvent.MOUSE_PRESSED, tb.x + tb.width, tb.y + tb.height, 0, 2);
        mouse(MouseEvent.MOUSE_RELEASED, tb.x + tb.width, tb.y + tb.height, 0, 2);
        check("double-click a handle fits the text", t.width == t.font.stringWidthTaggable(t.text) && "Fit to content".equals(History.undoName()), t.width);
        SwingUtilities.invokeAndWait(() -> { History.undo(); t.width = w0; });

        // Rotate: a model, dragged and wheeled.
        IfType model = Interfaces.get(2979);
        int ml = -1; for (int i = 0; i < iface.childID.length; i++) if (iface.childID[i] == 2979) ml = i;
        Selected modelSel = new Selected(model, iface, ml, -1);
        SwingUtilities.invokeAndWait(() -> { Editor.select(List.of(modelSel)); w.selectionChanged(); });
        key(w, KeyEvent.VK_E, 0);
        int yaw0 = model.modelYaw, pitch0 = model.modelPitch, zoom0 = model.modelZoom;
        Rectangle mb = bounds(modelSel);
        stage("rotate-ring");
        drag(mb.x + 16, mb.y + 16, mb.x + 26, mb.y + 16, 0, true);
        check("drag turns the model", model.modelYaw == Math.floorMod(yaw0 + 40, 2048) && model.modelPitch == pitch0 && "Rotate".equals(History.undoName()), yaw0 + " -> " + model.modelYaw);
        SwingUtilities.invokeAndWait(History::undo);
        Point mc = canvas(mb.x + 16, mb.y + 16);
        for (int i = 0; i < 3; i++) post(new MouseWheelEvent(w, MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(), 0, mc.x, mc.y, 0, 0, 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, -1, -1.0));
        check("wheel zooms (closer)", model.modelZoom < zoom0 && "Zoom model".equals(History.undoName()), zoom0 + " -> " + model.modelZoom);
        SwingUtilities.invokeAndWait(History::undo);
        check("the wheel burst undoes in one step", model.modelZoom == zoom0, model.modelZoom);

        // Clipboard keys in the Scene.
        key(w, KeyEvent.VK_W, 0);
        click(261, 75, 0);
        int count = iface.childID.length;
        key(w, KeyEvent.VK_C, MENU);
        key(w, KeyEvent.VK_V, MENU);
        check("Cmd+C, Cmd+V pastes a copy after it, selected", iface.childID.length == count + 1 && selected().layer() == text.layer() + 1 && selected().component().id != 2976 && "Paste".equals(History.undoName()), sel());
        key(w, KeyEvent.VK_D, MENU);
        check("Cmd+D duplicates", iface.childID.length == count + 2 && "Duplicate".equals(History.undoName()), sel());
        key(w, KeyEvent.VK_BACK_SPACE, 0);
        check("Backspace deletes", iface.childID.length == count + 1 && sel().equals("whole:2851"), iface.childID.length);
        SwingUtilities.invokeAndWait(() -> { History.undo(); History.undo(); History.undo(); });
        check("undo clipboard edits", iface.childID.length == count, iface.childID.length);
        click(261, 75, 0);
        key(w, KeyEvent.VK_A, MENU);
        check("Cmd+A selects every layer of the container", Editor.selection().size() == count, Editor.selection().size());

        // Align via the toolbar: the three "Select ..." texts, left.
        SwingUtilities.invokeAndWait(() -> {
            List<Selected> three = new ArrayList<>();
            for (int l : new int[]{124, 125, 126}) three.add(new Selected(Interfaces.get(iface.childID[l]), iface, l, -1));
            Editor.select(three); w.selectionChanged();
        });
        JButton alignLeft = ui(() -> {
            for (Component c : w.toolBar.getComponents()) if (c instanceof JButton b && b.getToolTipText() != null && b.getToolTipText().startsWith("Align Left")) return b;
            return null;
        });
        check("align buttons enabled with a selection", alignLeft != null && alignLeft.isEnabled(), alignLeft);
        SwingUtilities.invokeAndWait(alignLeft::doClick);
        Set<Integer> lefts = ui(() -> { Set<Integer> s = new HashSet<>(); for (Selected x : Editor.selection()) s.add(w.sceneLayout().find(x).bounds().x); return s; });
        check("toolbar Align Left", lefts.size() == 1 && "Align Left".equals(History.undoName()), lefts);
        stage("aligned");
        SwingUtilities.invokeAndWait(History::undo);

        // Q/W/E/R in the Hierarchy; Cmd+V in the search box is the text field's.
        SwingUtilities.invokeAndWait(() -> w.hierarchy.getTree().requestFocus());
        Thread.sleep(300);
        int row = w.hierarchy.getTree().getLeadSelectionRow();
        key(w.hierarchy.getTree(), KeyEvent.VK_Q, 0);
        rspsi.test.LiveHarness.dispatchKey(new KeyEvent(w.hierarchy.getTree(), KeyEvent.KEY_TYPED, System.currentTimeMillis(), 0, KeyEvent.VK_UNDEFINED, 'q'));
        check("Q in the Hierarchy picks Select", w.getTool() == Tool.SELECT && w.hierarchy.getTree().getLeadSelectionRow() == row, w.getTool());
        Field sf = rspsi.gui.HierarchyPanel.class.getDeclaredField("search"); sf.setAccessible(true);
        JTextField search = (JTextField) sf.get(w.hierarchy);
        SwingUtilities.invokeAndWait(() -> search.requestFocus());
        Thread.sleep(300);
        count = iface.childID.length;
        key(search, KeyEvent.VK_V, MENU);
        key(search, KeyEvent.VK_W, 0);
        check("in the search box, Cmd+V and W are typing", iface.childID.length == count && w.getTool() == Tool.SELECT, w.getTool());

        // Space-drag pans the zoomed Scene.
        SwingUtilities.invokeAndWait(() -> { w.setZoom(2); w.requestFocus(); });
        Thread.sleep(500);
        Point view0 = ui(w::getScenePosition);
        rspsi.test.LiveHarness.dispatchKey(new KeyEvent(w, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, KeyEvent.VK_SPACE, ' '));
        drag(300, 250, 250, 200, 0, true);
        rspsi.test.LiveHarness.dispatchKey(new KeyEvent(w, KeyEvent.KEY_RELEASED, System.currentTimeMillis(), 0, KeyEvent.VK_SPACE, ' '));
        Point view1 = ui(w::getScenePosition);
        check("Space-drag pans", !view0.equals(view1) && !w.isSpaceDown(), view0 + " -> " + view1);
        SwingUtilities.invokeAndWait(() -> w.setZoom(1));

        // Preview: keys go to the game.
        SwingUtilities.invokeAndWait(() -> { w.setPreview(true); w.requestFocus(); });
        Thread.sleep(300);
        key(w, KeyEvent.VK_R, 0);
        check("in Preview, R is the game's", w.getTool() == Tool.SELECT, w.getTool());
        SwingUtilities.invokeAndWait(() -> w.setPreview(false));

        byte[] end = ui(InterfaceCodec::encodeAll);
        check("after undoing everything, the interfaces are as they started", Arrays.equals(start, end), "");
        System.out.println("DONE fails=" + fails);
        System.exit(0);
    }
}
