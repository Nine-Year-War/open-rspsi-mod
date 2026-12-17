package rspsi.gui;

import rspsi.Main;
import rspsi.Rspsi;
import rspsi.client.Interface;

import java.io.File;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Timestamped backups of the interface being edited, written to the Saves folder.
 * The folder is created when it does not exist yet.
 */
public class SaveChanges {

    /** Where backups go, relative to the working directory. */
    public static final String SAVES_DIR = "./Saves";

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    /**
     * Exports the loaded interface (type 0) or the selected objects (type 1) as an .rsi file.
     *
     * @return true if the file was written; false if nothing is loaded or the write failed.
     */
    public static boolean exportRsi2(final int type, String selectedPath) {
        if (Main.topParent == null) {
            System.out.println("Nothing Loaded.");
            return false;
        }

        String filePath = new File(selectedPath, getCurrentDateTime() + "_exported_file.rsi").getAbsolutePath();
        try {
            Rspsi.export(filePath, type == 0 ? new Interface[]{Main.topParent} : Main.editing);
            System.out.println("File exported to: " + filePath);
            return true;
        } catch (IOException | RuntimeException e) {
            System.err.println("Error exporting RSI file to " + filePath + ": " + e);
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Packs the whole interface cache into a .dat file in the Saves folder.
     *
     * @return true if the file was written; false if nothing is loaded or the write failed.
     */
    public static boolean toFile2() {
        if (Main.topParent == null) {
            System.err.println("Nothing Loaded.");
            return false;
        }

        String filePath = new File(SAVES_DIR, getCurrentDateTime() + "_exported_file.dat").getAbsolutePath();
        try {
            Rspsi.packToData(filePath);
            System.out.println("File saved to: " + filePath);
            return true;
        } catch (IOException | RuntimeException e) {
            System.err.println("Error saving DAT file to " + filePath + ": " + e);
            e.printStackTrace();
            return false;
        }
    }

    public static String getCurrentDateTime() {
        return LocalDateTime.now().format(DATE_FORMAT);
    }
}
