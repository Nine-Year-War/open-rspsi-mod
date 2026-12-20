package rspsi.test.headless;

import client.*;
import rspsi.cache.*;
import java.io.RandomAccessFile;
import java.util.*;

public class MediaTest {
    static int failures;
    static void check(String name, boolean ok, Object detail) { System.out.println((ok ? "PASS " : "FAIL ") + name + " : " + detail); if (!ok) failures++; }
    public static void main(String[] a) throws Exception {
        rspsi.test.Harness.watchdog(300);
        FileStore store = new FileStore(0xffffff, new RandomAccessFile(".file_store/.cache/" + "main_file_cache.dat", "r"), new RandomAccessFile(".file_store/.cache/" + "main_file_cache.idx0", "r"), 1);
        String[] names = {"title", "config", "interface", "media", "versionlist", "textures", "wordenc", "sounds"};
        for (int archiveId = 1; archiveId <= 8; archiveId++) {
            byte[] raw = store.read(archiveId);
            if (raw == null) continue;
            FileArchive client = new FileArchive(raw);
            JagArchive jag = JagArchive.read(raw);
            boolean same = jag.entries().size() == client.fileCount;
            for (int i = 0; same && i < client.fileCount; i++) {
                byte[] dst = new byte[client.fileSizeInflated[i]];
                if (!client.unpacked) BZip2.decompress(client.data, client.fileOffset[i], client.fileSizeDeflated[i], dst);
                else System.arraycopy(client.data, client.fileOffset[i], dst, 0, dst.length);
                same = jag.entries().get(i).hash() == client.fileHash[i] && Arrays.equals(dst, jag.entries().get(i).data());
            }
            byte[] rewritten = jag.write();
            FileArchive back = new FileArchive(rewritten);
            JagArchive again = JagArchive.read(rewritten);
            boolean reread = again.entries().size() == jag.entries().size();
            for (int i = 0; reread && i < jag.entries().size(); i++) reread = Arrays.equals(again.entries().get(i).data(), jag.entries().get(i).data());
            check("archive " + archiveId + " (" + names[archiveId - 1] + ") read like the client, written and read back", same && reread && back.fileCount == client.fileCount,
                jag.entries().size() + " entries, " + (client.unpacked ? "whole" : "per entry") + ", " + raw.length + " -> " + rewritten.length + " bytes");
        }

        byte[] mediaRaw = store.read(4);
        JagArchive jag = JagArchive.read(mediaRaw);
        MediaArchive media = MediaArchive.decode(jag);
        int sprites = media.groups().stream().mapToInt(g -> g.sprites.size()).sum();
        System.out.println("INFO media: " + jag.entries().size() + " entries, " + media.groups().size() + " sprite groups, " + sprites + " sprites");
        JagArchive copy = JagArchive.read(mediaRaw);
        media.encodeInto(copy);
        boolean identical = copy.entries().size() == jag.entries().size();
        for (int i = 0; identical && i < jag.entries().size(); i++) identical = Arrays.equals(copy.get(jag.entries().get(i).hash()), jag.entries().get(i).data());
        check("media re-encoded byte for byte", identical, "");

        // Each sprite decodes as the client's own Image24 reads it.
        FileArchive client = new FileArchive(mediaRaw);
        String[] known = {"backbase1","backbase2","backhmid1","backhmid2","backleft1","backleft2","backright1","backright2","backtop1","backvmid1","backvmid2","backvmid3","chatback","compass","cross","headicons","hitmarks","invback","mapback","mapdots","mapedge","mapfunction","mapmarker","mapscene","mod_icons","redstone1","redstone2","redstone3","scrollbar","sideicons","tradebacking","steelborder","miscgraphics","combatboxes","button_brown_big","button_red"};
        int compared = 0, mismatched = 0;
        for (String name : known) {
            MediaArchive.Group g = media.group(name);
            if (g == null) continue;
            for (int i = 0; i < g.sprites.size(); i++) {
                Image24 img = new Image24(client, name, i);
                var mine = MediaArchive.image(g, g.sprites.get(i));
                boolean ok = img.width == g.sprites.get(i).width && img.height == g.sprites.get(i).height && img.cropX == g.sprites.get(i).cropX && img.cropW == g.fullWidth;
                for (int p = 0; ok && p < img.pixels.length; p++) {
                    int x = p % img.width, y = p / img.width;
                    int argb = mine.getRGB(x, y);
                    int expect = img.pixels[p];
                    ok = (expect == 0) ? ((argb >>> 24) == 0) : ((argb & 0xffffff) == expect);
                }
                compared++;
                if (!ok) mismatched++;
            }
        }
        check("sprites decode as the client draws them", compared > 50 && mismatched == 0, compared + " compared, " + mismatched + " differ");
        System.out.println(failures == 0 ? "ALL PASSED" : failures + " FAILED");
    }
}
