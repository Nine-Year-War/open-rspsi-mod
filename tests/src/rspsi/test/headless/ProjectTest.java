package rspsi.test.headless;

import client.*;
import rspsi.*;
import rspsi.scene.*;
import rspsi.cache.*;
import rspsi.project.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class ProjectTest {
    static int failures;
    static void check(String name, boolean ok, Object detail) { System.out.println((ok ? "PASS " : "FAIL ") + name + " : " + detail); if (!ok) failures++; }
    static FileStore open(int store) throws Exception {
        return new FileStore(0xffffff, new RandomAccessFile(".file_store/.cache/main_file_cache.dat", "rw"), new RandomAccessFile(".file_store/.cache/main_file_cache.idx" + store, "rw"), store + 1);
    }
    static byte[] png(int w, int h, int rgb) throws IOException {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) img.setRGB(x, y, 0xff000000 | rgb | (x * 9));
        ByteArrayOutputStream out = new ByteArrayOutputStream(); javax.imageio.ImageIO.write(img, "png", out); return out.toByteArray();
    }

    public static void main(String[] a) throws Exception {
        rspsi.test.Harness.watchdog(300);
        FileStore[] stores = {open(0), open(1), open(2), open(3), open(4)};
        FileArchive title = new FileArchive(stores[0].read(1));
        Media.init(new BitmapFont[]{new BitmapFont(title, "p11_full", false), new BitmapFont(title, "p12_full", false), new BitmapFont(title, "b12_full", false), new BitmapFont(title, "q8_full", true)},
            new FileArchive(stores[0].read(4)));
        InterfaceCodec.decodeAll(new FileArchive(stores[0].read(3)).read("data"));
        Baseline.capture();
        check("nothing differs at first", Baseline.changed().isEmpty(), Baseline.changed());

        // Changes against the cache.
        IfType trade = Interfaces.get(2851);
        History.record("move", List.of(2851), () -> trade.childX[3] += 5);
        var copy = InterfaceCodec.readAsNew(InterfaceCodec.exportBytes(new IfType[]{Interfaces.get(5292)}));
        History.record("copy", List.copyOf(copy.ids().values()), copy::place);
        List<Integer> del = Interfaces.deletable(3917);
        History.record("delete", del, () -> { for (int id : del) IfType.instances[id] = null; });
        check("states: changed, new, deleted, unchanged", Baseline.state(2851) == Baseline.State.CHANGED && Baseline.state(copy.root()) == Baseline.State.NEW
            && Baseline.state(3917) == Baseline.State.DELETED && Baseline.state(5292) == Baseline.State.UNCHANGED, Baseline.changed());
        Baseline.revert(2851);
        check("revert to the cache", Baseline.state(2851) == Baseline.State.UNCHANGED, "");
        History.undo();
        check("undoing the revert", Baseline.state(2851) == Baseline.State.CHANGED, "");

        // A project: interfaces, a reference, cache changes; saved and read back.
        Project p = Project.untitled();
        Project.setCurrent(p);
        p.addInterface(2851); p.addCopy(copy.root(), 5292); p.addInterface(3917);
        p.addReference(new Project.Reference(rspsi.library.Category.ITEMS, 4151, null));
        byte[] sprite = png(16, 10, 0x804020), sprite2 = png(30, 20, 0x204080);
        p.queue(CacheChange.Kind.SPRITE, CacheChange.Action.ADD, "rspsi_proj", -1, sprite, "png", "Add sprite rspsi_proj,0");
        p.queue(CacheChange.Kind.SPRITE, CacheChange.Action.REPLACE, "tradebacking", 0, sprite2, "png", "Replace sprite tradebacking,0");
        byte[] stored100 = stores[1].read(100);
        byte[] model = StoreFiles.contents(stored100);
        p.queue(CacheChange.Kind.MODEL, CacheChange.Action.ADD, null, -1, model, "dat", "Add model");
        p.queue(CacheChange.Kind.MODEL, CacheChange.Action.REPLACE, null, 6, model, "dat", "Replace model 6");
        p.queue(CacheChange.Kind.MODEL, CacheChange.Action.REMOVE, null, 7, null, null, "Remove model 7");
        byte[] song = StoreFiles.contents(stores[3].read(5));
        p.queue(CacheChange.Kind.SONG, CacheChange.Action.REPLACE, null, 4, song, "mid", "Replace song 4");
        Path folder = Path.of("projects", "test");
        p.saveAs(folder, "test", List.of(new Project.Tab(2851, Region.VIEWPORT, false, -1)));
        Project back = Project.read(folder);
        check("saved and read back", back.interfaces().equals(p.interfaces()) && back.changes().equals(p.changes()) && back.references().equals(p.references())
            && Arrays.equals(back.payload(back.changes().get(0)), sprite) && back.copiedFrom(copy.root()) == 5292 && back.tabs().size() == 1, back.interfaces());

        // Opening it over the cache's interfaces gives the same interfaces as now.
        byte[] tradeNow = InterfaceCodec.treeBytes(Interfaces.get(2851)), copyNow = InterfaceCodec.treeBytes(Interfaces.get(copy.root()));
        Baseline.restoreAll();
        check("restore gives the cache's interfaces", Baseline.changed().isEmpty(), Baseline.changed());
        back.install();
        check("opening puts its interfaces back (edited, new, deleted)", Arrays.equals(tradeNow, InterfaceCodec.treeBytes(Interfaces.get(2851)))
            && Arrays.equals(copyNow, InterfaceCodec.treeBytes(Interfaces.get(copy.root()))) && Interfaces.get(3917) == null, Baseline.changed());
        Project.setCurrent(back);
        back.autosave(List.of());
        check("autosave (nothing to save after opening)", !Files.exists(folder.resolve("history")), "");
        back.addReference(new Project.Reference(rspsi.library.Category.NPCS, 1, null));
        back.autosave(List.of());
        check("autosave writes the history", Files.list(folder.resolve("history")).count() == 1, "");

        // Apply to the (sandbox) cache.
        List<String> steps = new ArrayList<>();
        var result = Apply.apply(back, stores, (doing, done, total) -> steps.add(done + "/" + total + " " + doing));
        check("applied, step by step", result.written() == 3 + 6 && result.needsRestart() && steps.get(steps.size() - 1).startsWith(steps.size() > 0 ? "" : "x"), steps);
        check("nothing differs from the cache afterwards; changes cleared", Baseline.changed().isEmpty() && back.changes().isEmpty(), Baseline.changed());
        // Read the cache afresh.
        FileStore[] fresh = {open(0), open(1), open(2), open(3), open(4)};
        byte[] mine = InterfaceCodec.encodeAll();
        InterfaceCodec.decodeAll(new FileArchive(fresh[0].read(3)).read("data"));
        check("the cache's interfaces are the editor's", Arrays.equals(mine, InterfaceCodec.encodeAll()), "");
        MediaArchive media = MediaArchive.decode(JagArchive.read(fresh[0].read(4)));
        check("sprites applied (added, replaced)", media.group("rspsi_proj") != null && media.group("tradebacking").sprites.get(0).width == 30, "");
        JagArchive vl = JagArchive.read(fresh[0].read(5));
        check("models applied (added, replaced, removed)", StoreFiles.count(vl, StoreFiles.Store.MODELS) == 14928 && Arrays.equals(StoreFiles.contents(fresh[1].read(14927)), model)
            && Arrays.equals(StoreFiles.contents(fresh[1].read(6)), model) && StoreFiles.version(vl, StoreFiles.Store.MODELS, 6) > 0 && fresh[1].read(7) == null
            && StoreFiles.version(vl, StoreFiles.Store.MODELS, 7) == 0, "");
        check("song replaced", Arrays.equals(StoreFiles.contents(fresh[3].read(4)), song), "");
        check("backups made", Files.list(Path.of("Saves")).count() >= 5, Files.list(Path.of("Saves")).map(x -> x.getFileName().toString()).toList());
        System.out.println(failures == 0 ? "ALL PASSED" : failures + " FAILED");
    }
}
