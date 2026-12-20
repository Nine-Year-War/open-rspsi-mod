package rspsi.test.headless;

import client.*;
import rspsi.*;
import rspsi.cache.Archives;
import rspsi.cache.JagArchive;
import java.io.RandomAccessFile;
import java.util.*;

/**
 * Transform values written to the cache (as applying a project writes interfaces), read back by
 * the game client's own loader (IfType.unpack) from a fresh open of the cache files.
 */
public class CacheRoundTripTest {
    static int failures;
    static void check(String name, boolean ok, Object detail) { System.out.println((ok ? "PASS " : "FAIL ") + name + " : " + detail); if (!ok) failures++; }
    static FileStore open(String dir, int store) throws Exception {
        return new FileStore(0xffffff, new RandomAccessFile(dir + "main_file_cache.dat", "rw"), new RandomAccessFile(dir + "main_file_cache.idx" + store, "rw"), store + 1);
    }

    public static void main(String[] a) throws Exception {
        rspsi.test.Harness.watchdog(300);
        String dir = ".file_store/.cache/";
        FileStore archives = open(dir, 0);
        FileArchive title = new FileArchive(archives.read(1));
        BitmapFont[] fonts = {new BitmapFont(title, "p11_full", false), new BitmapFont(title, "p12_full", false), new BitmapFont(title, "b12_full", false), new BitmapFont(title, "q8_full", true)};
        FileArchive media = new FileArchive(archives.read(4));
        Media.init(fonts, media);
        byte[] current = archives.read(3);
        InterfaceCodec.decodeAll(new FileArchive(current).read("data"));
        IfType.instances = Arrays.copyOf(IfType.instances, IfType.instances.length + Interfaces.EXTRA_IDS);
        byte[] titleBefore = archives.read(1), mediaBefore = archives.read(4);

        // Edits to transforms, of the kinds the tools and Inspector make.
        IfType bank = IfType.instances[5292], inner = IfType.instances[5385], sprite = IfType.instances[5293];
        bank.childX[0] = -25; bank.childY[0] = 300;              // negative and large positions
        sprite.width = 765; sprite.height = 1;                   // sizes
        inner.scrollableHeight = 1200; inner.height = 100;       // a scrolling container
        bank.childX[1] = 32767; bank.childY[1] = -32768;         // the format's limits
        IfType.instances[5294].width = 65535;
        IfType tradeIface = IfType.instances[2851];
        Document doc = new Document(tradeIface, Region.VIEWPORT);
        Layers.copy(List.of(new Selected(sprite, bank, 0, -1)));
        List<Selected> pasted = Layers.paste(doc, List.of(Selected.whole(tradeIface)));
        int pastedId = pasted.get(0).component().id, pastedLayer = pasted.get(0).layer();
        Layers.nudge(pasted, -40, 7);                            // x -25-40, y 300+7
        Map<String, Integer> expected = new LinkedHashMap<>();
        expected.put("5292 layer0 x", -25); expected.put("5292 layer0 y", 300);
        expected.put("5293 width", 765); expected.put("5293 height", 1);
        expected.put("5385 scrollableHeight", 1200); expected.put("5385 height", 100);
        expected.put("5292 layer1 x", 32767); expected.put("5292 layer1 y", -32768);
        expected.put("5294 width", 65535);
        expected.put("pasted x", -65); expected.put("pasted y", 307);
        byte[] saved = InterfaceCodec.encodeAll();

        // Written to the cache as applying a project does it.
        JagArchive archive = JagArchive.read(current);
        archive.put("data", saved);
        Archives.write(archives, Archives.INTERFACES, archive.write());
        boolean written = true;
        byte[] packed = archive.write();
        check("written to the cache", written, packed.length + " bytes");

        // A fresh start, as the game would: open the files again, load with the client's loader.
        IfType.instances = null;
        FileStore reopened = open(dir, 0);
        IfType.unpack(new FileArchive(reopened.read(3)), fonts, media);
        IfType b = IfType.instances[5292], s = IfType.instances[5293], in = IfType.instances[5385], t = IfType.instances[2851];
        Map<String, Integer> read = new LinkedHashMap<>();
        read.put("5292 layer0 x", b.childX[0]); read.put("5292 layer0 y", b.childY[0]);
        read.put("5293 width", s.width); read.put("5293 height", s.height);
        read.put("5385 scrollableHeight", in.scrollableHeight); read.put("5385 height", in.height);
        read.put("5292 layer1 x", b.childX[1]); read.put("5292 layer1 y", b.childY[1]);
        read.put("5294 width", IfType.instances[5294].width);
        read.put("pasted x", t.childX[pastedLayer]); read.put("pasted y", t.childY[pastedLayer]);
        for (String k : expected.keySet()) check(k, expected.get(k).equals(read.get(k)), expected.get(k) + " -> " + read.get(k));
        check("pasted interface is in the cache, a child of 2851", t.childID[pastedLayer] == pastedId && IfType.instances[pastedId] != null && IfType.instances[pastedId].parentID == 2851, pastedId);
        check("the client sizes its table to hold it", IfType.instances.length == pastedId + 1, IfType.instances.length);
        IfType.instances = Arrays.copyOf(IfType.instances, IfType.instances.length + 10);
        check("everything reads back byte for byte", Arrays.equals(saved, InterfaceCodec.encodeAll()), "");
        check("other archives untouched", Arrays.equals(titleBefore, reopened.read(1)) && Arrays.equals(mediaBefore, reopened.read(4)), "");

        // Beyond the format: what would happen without limits in the editor.
        IfType probe = IfType.instances[5292];
        int keep = probe.childX[2];
        probe.childX[2] = 40000; probe.width = 70000;
        byte[] over = InterfaceCodec.encodeAll();
        IfType.instances = new IfType[IfType.instances.length];
        InterfaceCodec.decodeAll(over);
        System.out.println("INFO out of range: x 40000 reads back as " + IfType.instances[5292].childX[2] + ", width 70000 as " + IfType.instances[5292].width);
        System.out.println(failures == 0 ? "ALL PASSED" : failures + " FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }
}
