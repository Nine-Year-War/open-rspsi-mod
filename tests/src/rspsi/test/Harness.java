package rspsi.test;

import java.io.RandomAccessFile;
import java.util.Arrays;

import client.BitmapFont;
import client.FileArchive;
import client.FileStore;
import rspsi.InterfaceCodec;
import rspsi.Media;

/**
 * What every test harness shares. A harness is a program: it prints a line per check, "PASS ..."
 * or "FAIL ...", and exits with 0 only if every check passed (see {@link #finish}). The Gradle
 * tasks run each one in a sandbox folder with a copy of the cache (see tests/README.md), so a
 * harness reads and writes the cache in its working directory, {@link #CACHE}.
 */
public class Harness {

    /** The cache, relative to the sandbox the harness runs in. */
    public static final String CACHE = ".file_store/.cache/";

    private static int passes;
    private static int failures;

    protected Harness() {
    }

    /** Records a check: prints PASS or FAIL, the name, and (if not empty) a detail to explain it. */
    public static boolean check(String name, boolean ok, Object detail) {
        String text = String.valueOf(detail);
        System.out.println((ok ? "PASS " : "FAIL ") + name + (text.isEmpty() ? "" : " : " + text));
        if (ok) {
            passes++;
        } else {
            failures++;
        }
        return ok;
    }

    public static boolean check(String name, boolean ok) {
        return check(name, ok, "");
    }

    /** Whether running {@code action} throws. */
    public static boolean throwsOn(Runnable action) {
        try {
            action.run();
            return false;
        } catch (RuntimeException e) {
            return true;
        }
    }

    /** Prints the totals and exits: 0 if every check passed, 1 if any failed (or none ran). */
    public static void finish() {
        System.out.println(failures == 0 ? "ALL PASSED (" + passes + ")" : failures + " FAILED, " + passes + " passed");
        System.out.flush();
        System.exit(((failures == 0) && (passes > 0)) ? 0 : 1);
    }

    /** Ends the harness if it has not finished after so many seconds (a hang fails it). */
    public static void watchdog(int seconds) {
        Thread thread = new Thread(() -> {
            try {
                Thread.sleep(seconds * 1000L);
            } catch (InterruptedException e) {
                return;
            }
            System.out.println("FAIL watchdog: still running after " + seconds + "s");
            Runtime.getRuntime().halt(2);
        }, "watchdog");
        thread.setDaemon(true);
        thread.start();
    }

    /** The cache's file stores (0 to 4), opened for reading, or for writing too. */
    public static FileStore[] openStores(boolean write) throws Exception {
        String mode = write ? "rw" : "r";
        FileStore[] stores = new FileStore[5];
        for (int i = 0; i < 5; i++) {
            stores[i] = new FileStore(0xffffff, new RandomAccessFile(CACHE + "main_file_cache.dat", mode),
                new RandomAccessFile(CACHE + "main_file_cache.idx" + i, mode), i + 1);
        }
        return stores;
    }

    /**
     * Loads what the editor needs without its window: the fonts, the media archive and every
     * interface (as the editor does when it starts).
     */
    public static FileStore[] loadInterfaces(boolean write) throws Exception {
        FileStore[] stores = openStores(write);
        FileArchive title = new FileArchive(stores[0].read(1));
        Media.init(new BitmapFont[]{new BitmapFont(title, "p11_full", false), new BitmapFont(title, "p12_full", false),
            new BitmapFont(title, "b12_full", false), new BitmapFont(title, "q8_full", true)}, new FileArchive(stores[0].read(4)));
        InterfaceCodec.decodeAll(new FileArchive(stores[0].read(3)).read("data"));
        return stores;
    }

    /** Every interface, encoded as the cache stores them (to compare whole states). */
    public static byte[] all() {
        return InterfaceCodec.encodeAll();
    }

    public static boolean same(byte[] a, byte[] b) {
        return Arrays.equals(a, b);
    }

}
