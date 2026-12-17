package rspsi;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import client.IfType;

/**
 * Timestamped backups in the Saves folder, which is created when needed: of the open interface
 * (an exported interface file) and of every interface (an interface data file).
 */
public final class Backups {

    /** Where backups go, relative to the working directory. */
    public static final Path DIRECTORY = Path.of("Saves");

    /** Tools > Backup Modifications to RSI File: back up the open interface on every change. */
    public static volatile boolean exportOnChange;
    /** Tools > Backup Modifications to DAT File: back up every interface on every change. */
    public static volatile boolean writeAllOnChange;

    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    private Backups() {
    }

    /** A file in the Saves folder named after the current time. */
    public static Path timestamped(String suffix) {
        return DIRECTORY.resolve(LocalDateTime.now().format(TIMESTAMP) + suffix).toAbsolutePath();
    }

    /** Makes the backups that are switched on; called whenever the open interface changes. */
    public static void onChange() {
        if (exportOnChange) {
            exportOpenInterface();
        }
        if (writeAllOnChange) {
            writeAll();
        }
    }

    /**
     * Exports the open interface to the Saves folder.
     *
     * @return true if it was written; false if nothing is open or the write failed (it is logged).
     */
    public static boolean exportOpenInterface() {
        IfType topParent = Editor.topParent();
        if (topParent == null) {
            return false;
        }

        Path file = timestamped("_exported_file.rsi");
        try {
            InterfaceCodec.export(file, new IfType[]{topParent});
            Log.info("Backed up the open interface to " + file);
            return true;
        } catch (IOException | RuntimeException e) {
            Log.error("Could not back up the open interface to " + file, e);
            return false;
        }
    }

    /**
     * Writes every interface to an interface data file in the Saves folder.
     *
     * @return true if it was written; false if nothing is open or the write failed (it is logged).
     */
    public static boolean writeAll() {
        if (Editor.topParent() == null) {
            return false;
        }

        Path file = timestamped("_exported_file.dat");
        try {
            InterfaceCodec.writeAll(file);
            Log.info("Backed up every interface to " + file);
            return true;
        } catch (IOException | RuntimeException e) {
            Log.error("Could not back up every interface to " + file, e);
            return false;
        }
    }

}
