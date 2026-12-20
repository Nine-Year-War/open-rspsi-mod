package rspsi.test.headless;

import client.*;
import rspsi.*;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Undo/redo restores every interface exactly, for each kind of edit. */
public class HistoryTest {
    static int failures;
    static void check(String name, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + name); if (!ok) failures++; }

    static void roundTrip(String name, Collection<Integer> ids, Runnable edit) {
        byte[] before = InterfaceCodec.encodeAll();
        IfType anObject = IfType.instances[5292];
        History.record(name, ids, edit);
        byte[] after = InterfaceCodec.encodeAll();
        boolean changed = !Arrays.equals(before, after);
        History.undo();
        boolean undone = Arrays.equals(before, InterfaceCodec.encodeAll());
        History.redo();
        boolean redone = Arrays.equals(after, InterfaceCodec.encodeAll());
        History.undo();
        boolean sameObjects = IfType.instances[5292] == anObject;
        check(name + ": changed " + changed + ", undo exact " + undone + ", redo exact " + redone + ", objects kept " + sameObjects,
            changed && undone && redone && sameObjects);
    }

    public static void main(String[] a) throws Exception {
        rspsi.test.Harness.watchdog(300);
        FileStore archives = new FileStore(0xffffff, new RandomAccessFile(".file_store/.cache/" + "main_file_cache.dat", "r"), new RandomAccessFile(".file_store/.cache/" + "main_file_cache.idx0", "r"), 1);
        FileArchive title = new FileArchive(archives.read(1));
        Media.init(new BitmapFont[]{new BitmapFont(title, "p11_full", false), new BitmapFont(title, "p12_full", false), new BitmapFont(title, "b12_full", false), new BitmapFont(title, "q8_full", true)},
            new FileArchive(archives.read(4)));
        InterfaceCodec.decodeAll(new FileArchive(archives.read(3)).read("data"));
        byte[] original = InterfaceCodec.encodeAll();

        IfType bank = IfType.instances[5292];
        roundTrip("move a layer", List.of(5292), () -> { bank.childX[3] += 7; bank.childY[3] -= 2; });
        roundTrip("reorder layers", List.of(5292), () -> Interfaces.moveChild(bank, 1, 6));
        roundTrip("remove a layer", List.of(5292), () -> Interfaces.removeChild(bank, 0));
        roundTrip("new object + insert", List.of(5292, 30000), () -> { Interfaces.createDefault(30000, 4); Interfaces.insertChild(bank, 0, 30000, 5, 5); });
        roundTrip("duplicate", List.of(5292, 30001), () -> { IfType.instances[30001] = Interfaces.copy(IfType.instances[5293], 30001); Interfaces.insertChild(bank, 1, 30001, 0, 0); });
        // A colour is saved for texts and boxes (not sprites): set a text's.
        int textId = Interfaces.tree(bank).stream().filter(id -> IfType.instances[id].type == IfType.TYPE_TEXT).findFirst().get();
        roundTrip("set colour", List.of(textId), () -> new IfTypeBean(IfType.instances[textId]).setColor(java.awt.Color.RED));
        roundTrip("set x via bean", List.of(5293, 5292), () -> new IfTypeBean(IfType.instances[5293], bank, 0).setX(99));
        // An .rsi file to import: a copy of the skills tab that contains itself and a missing child.
        IfType loop = Interfaces.copy(IfType.instances[3917], 30001);
        loop.childID[0] = 30001;
        loop.childID[1] = 39999;
        byte[] rsi = InterfaceCodec.exportBytes(new IfType[]{loop});
        roundTrip("import (every interface recorded)", null, () -> InterfaceCodec.importFile(rsi));

        // A failed edit is rolled back.
        byte[] before = InterfaceCodec.encodeAll();
        try {
            History.record("half an edit", List.of(5292), () -> { bank.childX[0] = 123; throw new IllegalStateException("boom"); });
        } catch (IllegalStateException expected) {
        }
        check("a failed edit is rolled back", Arrays.equals(before, InterfaceCodec.encodeAll()));

        while (History.undo()) { }
        check("everything undone equals the cache", Arrays.equals(original, InterfaceCodec.encodeAll()));
        System.out.println(failures == 0 ? "ALL PASSED" : failures + " FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }
}
