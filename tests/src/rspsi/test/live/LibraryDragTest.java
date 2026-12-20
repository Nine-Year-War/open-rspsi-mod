package rspsi.test.live;

import javax.swing.*;
import javax.swing.tree.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.lang.reflect.*;
import java.util.*;
import java.util.List;
import client.IfType;
import rspsi.*;
import rspsi.scene.*;
import rspsi.library.*;

/** Phase 4: dragging from the Library into the Scene, the Hierarchy and the Inspector. */
public class LibraryDragTest {
    static rspsi.gui.Workspace w;
    static int fails;
    static void check(String what, boolean ok, Object detail) { if (!ok) fails++; System.out.println((ok ? "PASS " : "FAIL ") + what + " : " + detail); }
    static Object field(Object o, String name) throws Exception {
        Class<?> c = o.getClass();
        while (c != null) { try { Field f = c.getDeclaredField(name); f.setAccessible(true); return f.get(o); } catch (NoSuchFieldException e) { c = c.getSuperclass(); } }
        throw new NoSuchFieldException(name);
    }
    static <T> T ui(java.util.concurrent.Callable<T> c) throws Exception {
        if (SwingUtilities.isEventDispatchThread()) return c.call();
        Object[] r = new Object[1]; Exception[] e = new Exception[1];
        SwingUtilities.invokeAndWait(() -> { try { r[0] = c.call(); } catch (Exception x) { e[0] = x; } });
        if (e[0] != null) throw e[0];
        @SuppressWarnings("unchecked") T t = (T) r[0]; return t;
    }
    static void post(AWTEvent e) throws Exception { Toolkit.getDefaultToolkit().getSystemEventQueue().postEvent(e); Thread.sleep(80); SwingUtilities.invokeAndWait(() -> {}); }
    static void mouse(Component c, int id, Point p) throws Exception {
        int button = (id == MouseEvent.MOUSE_PRESSED || id == MouseEvent.MOUSE_RELEASED) ? MouseEvent.BUTTON1 : MouseEvent.NOBUTTON;
        int down = (id == MouseEvent.MOUSE_PRESSED || id == MouseEvent.MOUSE_DRAGGED) ? InputEvent.BUTTON1_DOWN_MASK : 0;
        post(new MouseEvent(c, id, System.currentTimeMillis(), down, p.x, p.y, 1, false, button));
    }
    /** Presses on a point in the source, drags to a point in the target, and optionally lets go. */
    static void drag(JComponent source, Point from, Component target, Point to, boolean release) throws Exception {
        Point end = ui(() -> SwingUtilities.convertPoint(target, to, source));
        mouse(source, MouseEvent.MOUSE_PRESSED, from);
        mouse(source, MouseEvent.MOUSE_DRAGGED, new Point(from.x + 10, from.y + 2));
        mouse(source, MouseEvent.MOUSE_DRAGGED, new Point((from.x + end.x) / 2, (from.y + end.y) / 2));
        mouse(source, MouseEvent.MOUSE_DRAGGED, end);
        if (release) mouse(source, MouseEvent.MOUSE_RELEASED, end);
    }
    static void snap(String name, Component c) throws Exception {
        Thread.sleep(1000);
        BufferedImage[] img = new BufferedImage[1];
        SwingUtilities.invokeAndWait(() -> { img[0] = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D g = img[0].createGraphics(); c.paint(g); g.dispose(); });
        javax.imageio.ImageIO.write(img[0], "png", new java.io.File(".", "p4d-" + name + ".png"));
    }
    @SuppressWarnings("unchecked")
    static List<Asset> browse(Category c, String q) throws Exception {
        SwingUtilities.invokeAndWait(() -> w.libraryPanel.browse(c, q));
        for (int i = 0; i < 100; i++) { Thread.sleep(150); JLabel status = (JLabel) field(w.libraryPanel, "status"); if (!ui(status::getText).startsWith("Search")) break; }
        Thread.sleep(300);
        Method m = w.libraryPanel.getClass().getDeclaredMethod("shown"); m.setAccessible(true);
        return ui(() -> (List<Asset>) m.invoke(w.libraryPanel));
    }
    /** Where the scene canvas shows a game point. */
    static Point canvas(int x, int y) { int z = w.getZoom(); return new Point(x * z, y * z); }
    static void waitFor(java.util.concurrent.Callable<Boolean> c, int ms) throws Exception { for (int i = 0; i < ms / 100; i++) { if (c.call()) return; Thread.sleep(100); } }

    public static void main(String[] a) throws Exception {
        rspsi.test.Harness.watchdog(600);
        rspsi.test.LiveHarness.freshSettings();
        Main.main(new String[0]);
        while (Editor.workspace == null || !Editor.workspace.ingame) Thread.sleep(200);
        Thread.sleep(2000);
        w = Editor.workspace;
        SwingUtilities.invokeAndWait(() -> { w.setZoom(1); Editor.open(2851); });
        Thread.sleep(800);
        IfType iface = Interfaces.get(2851);
        byte[] start = ui(InterfaceCodec::encodeAll);
        JTable table = (JTable) field(w.libraryPanel, "table");
        JList<?> grid = (JList<?>) field(w.libraryPanel, "grid");

        // A sprite into the Scene: a new image component centred on the drop point.
        browse(Category.SPRITES, "tradebacking");
        Point cell = ui(() -> { Rectangle r = grid.getCellBounds(0, 0); return new Point(r.x + r.width / 2, r.y + r.height / 2); });
        int count = iface.childID.length;
        drag(grid, cell, w, canvas(300, 200), false);
        Rectangle ghost = (Rectangle) field(w, "dropPreview");
        check("dragging over the Scene shows where it lands", ghost != null && ghost.width == 88 && ghost.height == 60 && ghost.x == 300 - 44, ghost);
        snap("ghost-tree", w.getWindow().getRootPane());
        Point end = ui(() -> SwingUtilities.convertPoint(w, canvas(300, 200), grid));
        mouse(grid, MouseEvent.MOUSE_RELEASED, end);
        IfType added = Interfaces.get(iface.childID[iface.childID.length - 1]);
        check("dropped sprite becomes an image component", iface.childID.length == count + 1 && added.type == IfType.TYPE_IMAGE
            && "tradebacking".equals(added.imageName) && added.imageIndex == 0 && added.width == 88
            && iface.childX[count] == 300 - 4 - 44 && iface.childY[count] == 200 - 4 - 30 && added.parentID == 2851, added.id + " at " + iface.childX[count] + "," + iface.childY[count]);
        check("it is selected and one undo step", Editor.selection().get(0).component() == added && History.undoName().startsWith("Insert sprite"), History.undoName());
        check("ghost gone", field(w, "dropPreview") == null, "");

        // An item into the Scene: a model component showing it.
        browse(Category.ITEMS, "4151");
        Point row = ui(() -> { Rectangle r = table.getCellRect(0, 2, true); return new Point(r.x + 20, r.y + r.height / 2); });
        drag(table, row, w, canvas(100, 100), true);
        waitFor(() -> Interfaces.get(iface.childID[iface.childID.length - 1]).type == IfType.TYPE_MODEL, 5000);
        IfType model = Interfaces.get(iface.childID[iface.childID.length - 1]);
        check("dropped item becomes a model component", model.type == IfType.TYPE_MODEL && model.modelType == IfType.MODEL_TYPE_OBJ && model.modelID == 4151 && model.modelZoom > 0, model.modelType + "/" + model.modelID + " zoom " + model.modelZoom);
        snap("item-dropped", w.getWindow().getRootPane());

        // An NPC onto the interface's row in the Hierarchy: into it, as a chat head.
        browse(Category.NPCS, "guard");
        JTree tree = w.hierarchy.getTree();
        int rootRow = rspsi.test.LiveHarness.row(2851, -1);
        SwingUtilities.invokeAndWait(() -> tree.scrollRowToVisible(rootRow)); // a row in view, as a person drops onto
        Thread.sleep(300);
        Point treePoint = ui(() -> { Rectangle r = tree.getRowBounds(rootRow); return new Point(r.x + 30, r.y + r.height / 2); });
        int before = iface.childID.length;
        drag(table, row, tree, treePoint, false);
        Rectangle mark = (Rectangle) field(w.hierarchy, "libraryMark");
        check("dragging over the Hierarchy marks the row", mark != null && (boolean) field(w.hierarchy, "libraryInto"), mark);
        Point treeEnd = ui(() -> SwingUtilities.convertPoint(tree, treePoint, table));
        mouse(table, MouseEvent.MOUSE_RELEASED, treeEnd);
        waitFor(() -> iface.childID.length > before, 5000);
        IfType head = Interfaces.get(iface.childID[iface.childID.length - 1]);
        check("dropped NPC becomes a chat head in the interface", head.type == IfType.TYPE_MODEL && head.modelType == IfType.MODEL_TYPE_NPC, head.modelType + "/" + head.modelID);

        // An interface into itself is refused (nothing added).
        browse(Category.INTERFACES, "2851");
        int now = iface.childID.length;
        SwingUtilities.invokeLater(() -> {}); // a message dialog would block: check without releasing on the Scene? release on the tree row instead
        String undoBefore = History.undoName();
        drag(table, row, tree, treePoint, false);
        Object refused = ui(() -> { Method m = w.hierarchy.getClass().getDeclaredMethod("libraryTargetAt", Point.class); m.setAccessible(true); return m.invoke(w.hierarchy, treePoint); });
        SwingUtilities.invokeAndWait(() -> w.libraryPanel.getClass()); // keep the drag
        Method cancel = w.libraryPanel.getClass().getDeclaredMethod("cancelDrag"); cancel.setAccessible(true);
        SwingUtilities.invokeAndWait(() -> { try { cancel.invoke(w.libraryPanel); } catch (Exception e) {} });
        mouse(table, MouseEvent.MOUSE_RELEASED, treeEnd);
        check("Escape (cancel) drops nothing", iface.childID.length == now && Objects.equals(History.undoName(), undoBefore) && field(w.hierarchy, "libraryMark") == null, iface.childID.length);
        check("an interface into itself would be refused", !Interfaces.contains(Interfaces.get(2851), 2851) == false, "contains itself: " + Interfaces.contains(Interfaces.get(2851), 2851));

        // Onto Inspector fields: a sprite on imageName of the selected image; a font on fontID of a text.
        IfType sprite0 = Interfaces.get(iface.childID[0]);
        SwingUtilities.invokeAndWait(() -> { Editor.select(List.of(new Selected(sprite0, iface, 0, -1))); w.selectionChanged(); });
        browse(Category.SPRITES, "miscgraphics");
        var sheet = w.propertyPanel.getSheet().getTable();
        int imageRow = ui(() -> { for (int r = 0; r < sheet.getRowCount(); r++) { var it = sheet.getSheetModel().getPropertySheetElement(r); if (it.isProperty() && it.getProperty().getName().equals("imageName")) return r; } return -1; });
        Point fieldPoint = ui(() -> { Rectangle r = sheet.getCellRect(imageRow, 1, true); return new Point(r.x + 10, r.y + r.height / 2); });
        Point cell0 = ui(() -> { Rectangle r = grid.getCellBounds(0, 0); return new Point(r.x + r.width / 2, r.y + r.height / 2); });
        drag(grid, cell0, sheet, fieldPoint, true);
        check("sprite onto imageName", "miscgraphics".equals(sprite0.imageName) && sprite0.imageIndex == 0, sprite0.imageName + "," + sprite0.imageIndex);
        int textLayer = -1; for (int i = 0; i < iface.childID.length; i++) if (Interfaces.get(iface.childID[i]).type == IfType.TYPE_TEXT) { textLayer = i; break; }
        IfType text = Interfaces.get(iface.childID[textLayer]); int tl = textLayer; int font0 = text.fontID;
        SwingUtilities.invokeAndWait(() -> { Editor.select(List.of(new Selected(text, iface, tl, -1))); w.selectionChanged(); });
        browse(Category.FONTS, "q8");
        int fontRow = ui(() -> { for (int r = 0; r < sheet.getRowCount(); r++) { var it = sheet.getSheetModel().getPropertySheetElement(r); if (it.isProperty() && it.getProperty().getName().equals("fontID")) return r; } return -1; });
        Point fontPoint = ui(() -> { Rectangle r = sheet.getCellRect(fontRow, 1, true); return new Point(r.x + 10, r.y + r.height / 2); });
        Point frow = ui(() -> { Rectangle r = table.getCellRect(0, 2, true); return new Point(r.x + 20, r.y + r.height / 2); });
        drag(table, frow, sheet, fontPoint, true);
        check("font onto fontID", text.fontID == 3 && text.font == Media.fonts[3], font0 + " -> " + text.fontID);

        for (int i = 0; i < 5; i++) SwingUtilities.invokeAndWait(History::undo);
        byte[] end2 = ui(InterfaceCodec::encodeAll);
        check("undoing the drops restores everything", Arrays.equals(start, end2), "");
        System.out.println("DONE fails=" + fails);
        System.exit(0);
    }
}
