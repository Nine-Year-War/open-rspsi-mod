package rspsi.test.headless;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;

import client.BitmapFont;
import client.FileArchive;
import client.FileStore;
import client.IfType;
import rspsi.InterfaceCodec;
import rspsi.Interfaces;
import rspsi.test.Harness;

/**
 * Saving every interface: what the editor writes reloads to the same thing (in the editor and in
 * the game client's own loader), through a file too. With -Drspsi.test.exportSha=<prefix>, the
 * export must also match a known one (to compare against an earlier version of the editor).
 */
public class ExportTest extends Harness {

    public static void main(String[] args) throws Exception {
        watchdog(300);
        FileStore[] stores = loadInterfaces(false);
        byte[] first = all();
        String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(first));
        System.out.println("INFO export " + first.length + " bytes, sha-256 " + sha);
        String expected = System.getProperty("rspsi.test.exportSha", "");
        if (!expected.isEmpty()) {
            check("the export matches the expected one", sha.startsWith(expected), sha.substring(0, 8));
        }
        InterfaceCodec.decodeAll(first);
        check("reloaded and saved again, the same bytes", same(first, all()), "");

        Path file = Path.of("all.dat");
        InterfaceCodec.writeAll(file);
        check("written to a file, the same bytes", Arrays.equals(Files.readAllBytes(file), first), Files.size(file) + " bytes");

        // The game client's own loader, on an archive holding the export.
        rspsi.cache.JagArchive archive = rspsi.cache.JagArchive.read(stores[0].read(3));
        archive.put("data", first);
        FileArchive packed = new FileArchive(archive.write());
        FileArchive title = new FileArchive(stores[0].read(1));
        BitmapFont[] fonts = {new BitmapFont(title, "p11_full", false), new BitmapFont(title, "p12_full", false),
            new BitmapFont(title, "b12_full", false), new BitmapFont(title, "q8_full", true)};
        IfType.instances = null;
        IfType.unpack(packed, fonts, new FileArchive(stores[0].read(4)));
        int loaded = 0;
        for (IfType iface : IfType.instances) {
            if (iface != null) {
                loaded++;
            }
        }
        IfType.instances = Arrays.copyOf(IfType.instances, IfType.instances.length + Interfaces.EXTRA_IDS);
        check("the game client loads it (" + loaded + " interfaces), and it saves the same again", same(first, all()), "");
        finish();
    }

}
