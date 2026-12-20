package rspsi.test.headless;

import client.*;
import rspsi.cache.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Adding and removing sprites in the cache's media archive (as applying a project does), read back by the client. */
public class AssetsTest {
    static int failures;
    static void check(String name, boolean ok, Object detail) { System.out.println((ok ? "PASS " : "FAIL ") + name + " : " + detail); if (!ok) failures++; }
    static FileStore open(String dir, int store) throws Exception {
        return new FileStore(0xffffff, new RandomAccessFile(dir + "main_file_cache.dat", "rw"), new RandomAccessFile(dir + "main_file_cache.idx" + store, "rw"), store + 1);
    }
    static Map<Integer, List<int[]>> allPixels(FileStore archives) throws Exception {
        MediaArchive m = MediaArchive.decode(JagArchive.read(archives.read(4)));
        Map<Integer, List<int[]>> out = new HashMap<>();
        for (var g : m.groups()) { List<int[]> l = new ArrayList<>(); for (var s : g.sprites) { var img = MediaArchive.image(g, s); l.add(img.getRGB(0, 0, img.getWidth(), img.getHeight(), null, 0, img.getWidth())); } out.put(g.hash, l); }
        return out;
    }
    static boolean samePictures(List<int[]> a, List<int[]> b, int n) { for (int i = 0; i < n; i++) if (!Arrays.equals(a.get(i), b.get(i))) return false; return true; }

    /** Adds a sprite to the cache's media archive, as applying a project does (read, change, write). */
    static Sprites.AddedSprite addSprite(FileStore archives, String group, BufferedImage picture) throws Exception {
        JagArchive jag = JagArchive.read(Archives.read(archives, Archives.MEDIA));
        MediaArchive media = MediaArchive.decode(jag);
        Sprites.AddedSprite added = Sprites.addSprite(media, jag, group, picture);
        media.encodeInto(jag);
        Archives.write(archives, Archives.MEDIA, jag.write());
        return added;
    }

    static void removeSprite(FileStore archives, int groupHash, int index) throws Exception {
        JagArchive jag = JagArchive.read(Archives.read(archives, Archives.MEDIA));
        MediaArchive media = MediaArchive.decode(jag);
        Sprites.removeSprite(media, groupHash, index);
        media.encodeInto(jag);
        Archives.write(archives, Archives.MEDIA, jag.write());
    }

    public static void main(String[] a) throws Exception {
        rspsi.test.Harness.watchdog(300);
        String dir = ".file_store/.cache/";
        FileStore archives = open(dir, 0), models = open(dir, 1);
        Map<Integer, List<int[]>> before = allPixels(archives);

        // A new group, from a picture with a transparent border.
        BufferedImage pic = new BufferedImage(24, 14, BufferedImage.TYPE_INT_ARGB);
        for (int y = 2; y < 12; y++) for (int x = 3; x < 21; x++) pic.setRGB(x, y, 0xff000000 | ((x * 12) << 16) | ((y * 20) << 8) | (x == 5 ? 0 : 90));
        pic.setRGB(4, 4, 0xff000000); // black stays black (not transparent)
        var added = addSprite(archives, "rspsi_test", pic);
        FileArchive client = new FileArchive(open(dir, 0).read(4));
        Image24 back = new Image24(client, "rspsi_test", 0);
        boolean exact = back.width == 18 && back.height == 10 && back.cropX == 3 && back.cropY == 2 && back.cropW == 24;
        for (int y = 0; exact && y < 10; y++) for (int x = 0; x < 18; x++) {
            int want = pic.getRGB(x + 3, y + 2) & 0xffffff; int got = back.pixels[x + y * 18];
            if (!(got == want || (want == 0 && got == 1))) { exact = false; break; }
        }
        check("new sprite group reads back in the client, trimmed, exact", added.newGroup() && added.index() == 0 && exact, back.width + "x" + back.height + " at " + back.cropX + "," + back.cropY);
        Map<Integer, List<int[]>> after = allPixels(archives);
        boolean othersSame = true;
        for (var e : before.entrySet()) othersSame &= samePictures(e.getValue(), after.get(e.getKey()), e.getValue().size()) && e.getValue().size() == after.get(e.getKey()).size();
        check("every other sprite unchanged", othersSame && after.size() == before.size() + 1, after.size() + " groups");

        // Into an existing group: the next index.
        int tb = JagArchive.hash("tradebacking.dat");
        var more = addSprite(archives, "tradebacking", pic);
        Image24 tb1 = new Image24(new FileArchive(open(dir, 0).read(4)), "tradebacking", 1);
        Image24 tb0 = new Image24(new FileArchive(open(dir, 0).read(4)), "tradebacking", 0);
        int[] orig0 = before.get(tb).get(0);
        boolean first = true; for (int p = 0; p < tb0.pixels.length; p++) { int o = orig0[p]; int want = (o >>> 24) == 0 ? 0 : (o & 0xffffff); if (tb0.pixels[p] != want) { first = false; break; } }
        check("added to a group as the next sprite; the first unchanged", more.index() == 1 && !more.newGroup() && tb1.width == 18 && first, "index " + more.index());

        // Too many colours: approximated.
        BufferedImage rainbow = new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 40; y++) for (int x = 0; x < 40; x++) rainbow.setRGB(x, y, 0xff000000 | (x * 6 << 16) | (y * 6 << 8) | 128);
        var rb = addSprite(archives, "rspsi_rainbow", rainbow);
        check("more than 254 colours: the rest approximated", rb.approximated() == 1600 - 254, rb.approximated() + " pixels approximated");

        // Remove: a sprite (the group shrinks), a group (its entry goes).
        removeSprite(archives, tb, 1);
        MediaArchive m = MediaArchive.decode(JagArchive.read(archives.read(4)));
        check("remove a sprite", m.groups().stream().filter(g -> g.hash == tb).findFirst().get().sprites.size() == 1, "");
        removeSprite(archives, JagArchive.hash("rspsi_test.dat"), 0);
        removeSprite(archives, JagArchive.hash("rspsi_rainbow.dat"), 0);
        JagArchive jag = JagArchive.read(archives.read(4));
        check("removing the last sprite removes the group's entry", jag.get("rspsi_test.dat") == null && jag.get("rspsi_rainbow.dat") == null && MediaArchive.decode(jag).groups().size() == before.size(), jag.entries().size() + " entries");
        Map<Integer, List<int[]>> end = allPixels(archives);
        boolean allSame = end.size() == before.size(); for (var e : before.entrySet()) allSame &= samePictures(e.getValue(), end.get(e.getKey()), e.getValue().size());
        check("after removing what was added, every sprite is as it was", allSame, "");

        check("the other archives still read", new FileArchive(open(dir, 0).read(2)).read("obj.dat") != null && new FileArchive(open(dir, 0).read(3)).read("data") != null, "");
        System.out.println(failures == 0 ? "ALL PASSED" : failures + " FAILED");
    }
}
