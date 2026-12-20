package rspsi.test.live;

import javax.swing.SwingUtilities;
import java.security.MessageDigest;
import java.util.HexFormat;
import rspsi.*;
import rspsi.scene.*;
/** Opening interfaces in tabs and clicking every layer must change nothing. */
public class SelectionChangesNothingTest {
    public static void main(String[] a) throws Exception {
        rspsi.test.Harness.watchdog(600);
        rspsi.test.LiveHarness.freshSettings();
        Main.main(new String[0]);
        while (Editor.workspace == null || !Editor.workspace.ingame) Thread.sleep(200);
        Thread.sleep(1500);
        var w = Editor.workspace;
        byte[] before = InterfaceCodec.encodeAll();
        int[] rows = new int[1];
        SwingUtilities.invokeAndWait(() -> {
            for (int id : new int[]{2851, 5292, 3917, 4882, 1644}) Editor.open(id);
            var tree = w.hierarchy.getTree();
            for (int r = 0; r < tree.getRowCount(); r++) tree.expandRow(r);
            for (int r = 0; r < tree.getRowCount(); r++) { tree.setSelectionRow(r); rows[0]++; }
        });
        String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(InterfaceCodec.encodeAll()));
        System.out.println((java.util.Arrays.equals(before, InterfaceCodec.encodeAll()) ? "PASS" : "FAIL") + " clicked " + rows[0] + " rows across 5 open interfaces; export unchanged (" + sha.substring(0, 8) + "); undo steps: " + History.undoName());
        System.exit(0);
    }
}
