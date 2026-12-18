package rspsi.cache;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.zip.CRC32;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import client.Buffer;
import client.FileStore;

/**
 * Files in the cache's file stores (models, animation frames, songs, maps), as the client stores
 * them: gzipped data followed by a two-byte version, listed in the version list (archive 5) with
 * that version and a CRC-32 of the data. The client skips a file whose version is 0, so a file is
 * removed by clearing its entry and zeroing its version.
 *
 * <p>The version list is changed in memory ({@link JagArchive}); the caller writes it once all
 * changes are made.
 */
public final class StoreFiles {

    /** The file stores, by their index in the cache (1 to 4), and their names in the version list. */
    public enum Store {
        MODELS(1, "model"), ANIMATIONS(2, "anim"), SONGS(3, "midi"), MAPS(4, "map");

        /** The store's index (main_file_cache.idx1 to idx4). */
        public final int index;
        /** The prefix of its tables in the version list ("model_version", ...). */
        public final String prefix;

        Store(int index, String prefix) {
            this.index = index;
            this.prefix = prefix;
        }
    }

    private StoreFiles() {
    }

    /** How many files the version list lists for a store (the next new file's ID). */
    public static int count(JagArchive versionlist, Store store) {
        return versionlist.get(store.prefix + "_version").length / 2;
    }

    /** A file's version (0 if it is removed, or past the end). */
    public static int version(JagArchive versionlist, Store store, int file) {
        byte[] versions = versionlist.get(store.prefix + "_version");
        return ((file < 0) || (((file * 2) + 1) >= versions.length)) ? 0 : (((versions[file * 2] & 0xff) << 8) | (versions[(file * 2) + 1] & 0xff));
    }

    /**
     * Adds a file (a model file as exported, gzipped or not) under the next ID. Returns the ID.
     * Only models and songs can be added: maps are listed by region, animations by group.
     */
    public static int add(FileStore files, JagArchive versionlist, Store store, byte[] file) throws IOException {
        if ((store != Store.MODELS) && (store != Store.SONGS)) {
            throw new IllegalArgumentException("Only models and songs can be added");
        }
        int id = count(versionlist, store);
        write(files, versionlist, store, id, file, 1, false);
        // The per-file flags table (model_index: what loads with each area; midi_index: songs to
        // fetch at login) gets an entry of 0 (nothing special).
        byte[] index = versionlist.get(store.prefix + "_index");
        if (index != null) {
            versionlist.put(store.prefix + "_index", Arrays.copyOf(index, Math.max(index.length, id + 1)));
        }
        return id;
    }

    /** Replaces a file's contents (its version goes up by one, so caches elsewhere fetch it again). */
    public static void replace(FileStore files, JagArchive versionlist, Store store, int id, byte[] file) throws IOException {
        if ((id < 0) || (id >= count(versionlist, store))) {
            throw new IllegalArgumentException("No " + store.prefix + " file " + id);
        }
        int version = (version(versionlist, store, id) % 0xfffe) + 1;
        write(files, versionlist, store, id, file, version, true);
    }

    /** Removes a file: it reads as missing, and its version is 0. Its ID stays taken. */
    public static void remove(FileStore files, JagArchive versionlist, Store store, int id) throws IOException {
        if ((id < 0) || (id >= count(versionlist, store))) {
            throw new IllegalArgumentException("No " + store.prefix + " file " + id);
        }
        setTables(versionlist, store, id, 0, 0);
        files.remove(id);
    }

    private static void write(FileStore files, JagArchive versionlist, Store store, int id, byte[] file, int version,
                              boolean overwrite) throws IOException {
        if (file.length < 4) {
            throw new IllegalArgumentException("That file is empty");
        }
        byte[] gzipped = isGzip(file) ? file : gzip(file);
        gunzip(gzipped); // must read back
        byte[] stored = Arrays.copyOf(gzipped, gzipped.length + 2);
        stored[gzipped.length] = (byte) (version >> 8);
        stored[gzipped.length + 1] = (byte) version;
        CRC32 crc = new CRC32();
        crc.update(gzipped);
        boolean written = (overwrite && files.write(stored, id, stored.length, true)) || files.write(stored, id, stored.length, false);
        if (!written) {
            throw new IOException("Could not write " + store.prefix + " file " + id);
        }
        setTables(versionlist, store, id, version, (int) crc.getValue());
    }

    /** Sets a file's version and checksum in the version list, making the tables longer if need be. */
    private static void setTables(JagArchive versionlist, Store store, int id, int version, int crc) {
        byte[] versions = versionlist.get(store.prefix + "_version");
        versions = Arrays.copyOf(versions, Math.max(versions.length, (id + 1) * 2));
        versions[id * 2] = (byte) (version >> 8);
        versions[(id * 2) + 1] = (byte) version;
        versionlist.put(store.prefix + "_version", versions);
        byte[] crcs = versionlist.get(store.prefix + "_crc");
        crcs = Arrays.copyOf(crcs, Math.max(crcs.length, (id + 1) * 4));
        Buffer out = new Buffer(crcs);
        out.position = id * 4;
        out.write32(crc);
        versionlist.put(store.prefix + "_crc", crcs);
    }

    /** A stored file's data, ungzipped (without its version), or null if it cannot be read. */
    public static byte[] contents(byte[] stored) {
        if ((stored == null) || (stored.length < 3)) {
            return null;
        }
        try {
            return gunzip(Arrays.copyOf(stored, stored.length - 2));
        } catch (IOException e) {
            return null;
        }
    }

    static boolean isGzip(byte[] data) {
        return (data.length > 2) && ((data[0] & 0xff) == 0x1f) && ((data[1] & 0xff) == 0x8b);
    }

    static byte[] gzip(byte[] data) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream out = new GZIPOutputStream(bytes)) {
            out.write(data);
        }
        return bytes.toByteArray();
    }

    static byte[] gunzip(byte[] data) throws IOException {
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(data))) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new IOException("Not readable gzip data", e);
        }
    }

}
