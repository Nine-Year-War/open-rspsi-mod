package rspsi.test.live;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.lang.reflect.*;
import java.util.*;
import java.util.List;
import client.IfType;
import rspsi.*;
import rspsi.library.*;

/** Phase 4: the Library, the asset Inspector, the Sprite Previewer. */
public class LibraryTest {
    static rspsi.gui.Workspace w;
    static int fails;
    static void stage(String name) throws Exception {
        Thread.sleep(1500);
        Rectangle[] b = new Rectangle[1];
        SwingUtilities.invokeAndWait(() -> b[0] = w.getWindow().getBounds());
        System.out.println("STAGE " + name + " " + b[0].x + "," + b[0].y + "," + b[0].width + "," + b[0].height);
        Thread.sleep(3000);
    }
    static void stageWindow(String name, Window win) throws Exception {
        Thread.sleep(1500);
        Rectangle[] b = new Rectangle[1];
        SwingUtilities.invokeAndWait(() -> b[0] = win.getBounds());
        System.out.println("STAGE " + name + " " + b[0].x + "," + b[0].y + "," + b[0].width + "," + b[0].height);
        Thread.sleep(3000);
    }
    static void check(String what, boolean ok, Object detail) {
        if (!ok) fails++;
        System.out.println((ok ? "PASS " : "FAIL ") + what + " : " + detail);
    }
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
    @SuppressWarnings("unchecked")
    static List<Asset> shown() throws Exception {
        Method m = w.libraryPanel.getClass().getDeclaredMethod("shown"); m.setAccessible(true);
        return ui(() -> (List<Asset>) m.invoke(w.libraryPanel));
    }
    static List<Asset> browse(Category c, String q) throws Exception {
        SwingUtilities.invokeAndWait(() -> w.libraryPanel.browse(c, q));
        for (int i = 0; i < 100; i++) { Thread.sleep(150); JLabel status = (JLabel) field(w.libraryPanel, "status"); if (!ui(status::getText).startsWith("Search")) break; }
        Thread.sleep(200);
        return shown();
    }
    static void select(Asset a) throws Exception { SwingUtilities.invokeAndWait(() -> w.inspectAsset(a)); }
    static String inspectorHeading() throws Exception { return ui(() -> ((JLabel) field(field(w, "assetInspector"), "heading")).getText()); }
    @SuppressWarnings("unchecked")
    static List<String> props() throws Exception {
        Object sheet = field(field(w, "assetInspector"), "sheet");
        return ui(() -> { List<String> out = new ArrayList<>(); for (var p : ((com.l2fprod.common.propertysheet.PropertySheetPanel) sheet).getProperties()) out.add(p.getDisplayName() + "=" + p.getValue()); return out; });
    }
    @SuppressWarnings("unchecked")
    static List<Definitions.Use> uses() throws Exception {
        DefaultListModel<Definitions.Use> m = (DefaultListModel<Definitions.Use>) field(field(w, "assetInspector"), "usesModel");
        return ui(() -> Collections.list(m.elements()));
    }
    static void waitFor(java.util.concurrent.Callable<Boolean> c, int ms) throws Exception {
        for (int i = 0; i < ms / 100; i++) { if (ui(c)) return; Thread.sleep(100); }
    }

    public static void main(String[] a) throws Exception {
        rspsi.test.Harness.watchdog(600);
        rspsi.test.LiveHarness.freshSettings();
        Main.main(new String[0]);
        while (Editor.workspace == null || !Editor.workspace.ingame) Thread.sleep(200);
        Thread.sleep(2000);
        w = Editor.workspace;

        // Interfaces: listed, searched by text, ID, range.
        List<Asset> ifs = browse(Category.INTERFACES, "");
        check("interfaces listed (top-level)", ifs.size() > 300 && ifs.stream().anyMatch(x -> x.id() == 5292), ifs.size());
        List<Asset> bank = browse(Category.INTERFACES, "bank of");
        check("text inside interfaces is searched", bank.stream().anyMatch(x -> x.id() == 5292), bank.stream().map(Asset::title).toList());
        List<Asset> range = browse(Category.INTERFACES, "5290-5300");
        check("range search", !range.isEmpty() && range.stream().allMatch(x -> x.id() >= 5290 && x.id() <= 5300), range.stream().map(Asset::id).toList());
        stage("library-interfaces");

        // Items: names as in the cache (members too), icons, Inspector with a model.
        List<Asset> items = browse(Category.ITEMS, "");
        check("items listed", items.size() > 5000, items.size());
        check("members' items keep their names", items.stream().noneMatch(x -> x.name().equals("Members Object")), items.get(4151 < items.size() ? 4151 : 0).title());
        List<Asset> dragon = browse(Category.ITEMS, "dragon");
        check("item name search", dragon.size() > 5 && dragon.stream().allMatch(x -> x.name().toLowerCase().contains("dragon") || x.summary().contains("dragon")), dragon.size());
        Asset item = dragon.get(0);
        SwingUtilities.invokeAndWait(() -> { JTable t = null; try { t = (JTable) field(w.libraryPanel, "table"); } catch (Exception e) {} t.setRowSelectionInterval(0, 0); });
        waitFor(() -> !props().isEmpty(), 5000);
        check("clicking an item shows it in the Inspector", inspectorHeading().contains("Item " + item.id()) && props().stream().anyMatch(p -> p.startsWith("name=")), inspectorHeading());
        Object preview = field(field(w, "assetInspector"), "model");
        waitFor(() -> field(preview, "image") != null, 8000);
        BufferedImage img = (BufferedImage) field(preview, "image");
        int colours = 0; if (img != null) { Set<Integer> cs = new HashSet<>(); for (int y = 0; y < img.getHeight(); y += 3) for (int x = 0; x < img.getWidth(); x += 3) cs.add(img.getRGB(x, y)); colours = cs.size(); }
        check("the item's model is drawn by the client", img != null && colours > 5, colours + " colours");
        Map<?, ?> pictures = (Map<?, ?>) field(w.libraryPanel, "pictures");
        waitFor(() -> pictures.size() > 3, 8000);
        check("item icons drawn for the list", pictures.size() > 3, pictures.size());
        stage("library-items");

        // Search all categories.
        SwingUtilities.invokeAndWait(() -> { try { ((JCheckBox) field(w.libraryPanel, "all")).setSelected(true); ((JTextField) field(w.libraryPanel, "search")).setText("dragon"); } catch (Exception e) {} });
        SwingUtilities.invokeAndWait(() -> { try { Method m = w.libraryPanel.getClass().getDeclaredMethod("runSearch"); m.setAccessible(true); m.invoke(w.libraryPanel); } catch (Exception e) { throw new RuntimeException(e); } });
        Thread.sleep(3000);
        List<Asset> everywhere = shown();
        Set<Category> cats = new HashSet<>(); for (Asset x : everywhere) cats.add(x.category());
        check("all categories search", cats.contains(Category.ITEMS) && cats.contains(Category.NPCS) && cats.contains(Category.OBJECTS), cats);

        // Sprites: grid, Inspector picture and uses, previewer, use for selection.
        List<Asset> sprites = browse(Category.SPRITES, "");
        check("sprites listed", sprites.size() > 600, sprites.size());
        Asset tb = browse(Category.SPRITES, "tradebacking").get(0);
        select(tb);
        waitFor(() -> !uses().isEmpty(), 5000);
        check("sprite where used", uses().stream().anyMatch(u -> u.topLevel() == 5292), uses().size() + " uses");
        stage("library-sprites");
        SwingUtilities.invokeAndWait(() -> w.libraryPanel.open(tb));
        Thread.sleep(1500);
        Class<?> sp = Class.forName("rspsi.gui.SpritePreviewer");
        Method inst = sp.getDeclaredMethod("instance"); inst.setAccessible(true);
        JFrame previewer = (JFrame) inst.invoke(null);
        check("sprite previewer opens", previewer != null && previewer.isVisible() && previewer.getTitle().contains("tradebacking"), previewer == null ? null : previewer.getTitle());
        // Use for selection on 2851's first sprite (an image component).
        SwingUtilities.invokeAndWait(() -> Editor.open(2851));
        Thread.sleep(500);
        IfType iface = Interfaces.get(2851);
        IfType first = Interfaces.get(iface.childID[0]);
        String oldName = first.imageName; int oldIndex = first.imageIndex;
        SwingUtilities.invokeAndWait(() -> { Editor.select(List.of(new Selected(first, iface, 0, -1))); w.selectionChanged(); });
        Method useSel = sp.getDeclaredMethod("useForSelection"); useSel.setAccessible(true);
        SwingUtilities.invokeAndWait(() -> { try { useSel.invoke(previewer); } catch (Exception e) { throw new RuntimeException(e); } });
        check("use for selection sets the sprite", "tradebacking".equals(first.imageName) && first.imageIndex == 0 && first.width == 88, first.imageName + "," + first.imageIndex + " " + first.width + "x" + first.height);
        stageWindow("previewer", previewer);
        SwingUtilities.invokeAndWait(History::undo);
        check("undo use for selection", Objects.equals(oldName, first.imageName) && first.imageIndex == oldIndex, first.imageName);
        SwingUtilities.invokeAndWait(() -> previewer.setVisible(false));

        // A varp used by interface scripts lists them.
        int varp = -1, user = -1;
        for (IfType x : IfType.instances) if (x != null && x.scripts != null && x.scripts.length > 0 && x.scripts[0] != null && x.scripts[0].length > 1 && x.scripts[0][0] == 5) { varp = x.scripts[0][1]; user = x.id; break; }
        int fv = varp, fu = user;
        select(new Asset(Category.VARPS, varp, null, "", ""));
        waitFor(() -> !uses().isEmpty(), 5000);
        check("varp where used (scripts)", uses().stream().anyMatch(u -> u.component() == fu), "varp " + fv + ": " + uses().size() + " uses");

        // Models, fonts, maps, textures, NPCs describe.
        for (Category c : new Category[]{Category.NPCS, Category.OBJECTS, Category.MODELS, Category.FONTS, Category.MAPS, Category.TEXTURES, Category.ANIMATIONS, Category.VARBITS, Category.SONGS, Category.GRAPHICS, Category.IDENTITY_KITS, Category.FLOORS, Category.SOUND_EFFECTS}) {
            List<Asset> list = browse(c, "");
            Asset pick = list.get(Math.min(list.size() - 1, 5));
            select(pick);
            waitFor(() -> !props().isEmpty(), 6000);
            check(c.label + ": listed and described", !list.isEmpty() && !props().isEmpty(), list.size() + " listed; " + props().stream().limit(3).toList());
        }
        select(new Asset(Category.NPCS, browse(Category.NPCS, "guard").get(0).id(), null, "", ""));
        waitFor(() -> field(preview, "image") != null, 8000);
        stage("npc-preview");

        // Double-click an interface opens it.
        SwingUtilities.invokeAndWait(() -> w.libraryPanel.open(new Asset(Category.INTERFACES, 3917, null, "", "")));
        check("opening an interface from the Library", Editor.active() != null && Editor.active().root.id == 3917, Editor.active().root.id);

        System.out.println("DONE fails=" + fails);
        System.exit(0);
    }
}
