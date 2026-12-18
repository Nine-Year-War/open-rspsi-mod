package rspsi.cache;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import client.FileStore;
import rspsi.Backups;

/**
 * The cache's archives (the files of its first store) that the editor reads and writes, by number,
 * and reading, writing and backing them up.
 */
public final class Archives {

    /** The archive of interfaces. */
    public static final int INTERFACES = 3;
    /** The media archive: interface sprites. */
    public static final int MEDIA = 4;
    /** The version list: the versions and checksums of the other stores' files. */
    public static final int VERSIONLIST = 5;

    private Archives() {
    }

    /** An archive of the first store, or an error if the cache does not have it. */
    public static byte[] read(FileStore archives, int id) throws IOException {
        byte[] data = archives.read(id);
        if (data == null) {
            throw new IOException("The cache has no archive " + id);
        }
        return data;
    }

    /** Writes an archive of the first store: over the old one, or (if it does not fit) as a new chain. */
    public static void write(FileStore archives, int id, byte[] data) throws IOException {
        if (!archives.write(data, id, data.length, true) && !archives.write(data, id, data.length, false)) {
            throw new IOException("Could not write archive " + id + " to the cache");
        }
    }

    /** Saves a copy of what is about to change to the Saves folder; returns where. */
    public static Path backup(String what, byte[] data) throws IOException {
        Path file = Backups.timestamped("_" + what + "_backup.dat");
        // Never over an earlier backup (two changes in the same second): number them.
        for (int n = 2; Files.exists(file); n++) {
            file = Backups.timestamped("_" + what + "_backup_" + n + ".dat");
        }
        Files.createDirectories(file.getParent());
        Files.write(file, data);
        return file;
    }

}
