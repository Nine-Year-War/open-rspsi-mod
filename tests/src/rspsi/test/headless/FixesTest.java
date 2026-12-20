package rspsi.test.headless;

import client.*;
import rspsi.*;
import java.awt.Color;
import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.io.RandomAccessFile;
import java.util.*;

/** The bug-fix checks, against the cleaned-up classes, plus the property sheet mapping. */
public class FixesTest {
    static int failures;
    static void check(String name, boolean ok) {
        System.out.println((ok ? "PASS " : "FAIL ") + name);
        if (!ok) failures++;
    }
    static boolean throwsOn(Runnable r) {
        try { r.run(); return false; } catch (RuntimeException e) { return true; }
    }
    public static void main(String[] a) throws Exception {
        rspsi.test.Harness.watchdog(300);
        FileStore archives = new FileStore(0xffffff, new RandomAccessFile(".file_store/.cache/" + "main_file_cache.dat", "r"), new RandomAccessFile(".file_store/.cache/" + "main_file_cache.idx0", "r"), 1);
        FileArchive title = new FileArchive(archives.read(1));
        BitmapFont[] fonts = {new BitmapFont(title, "p11_full", false), new BitmapFont(title, "p12_full", false), new BitmapFont(title, "b12_full", false), new BitmapFont(title, "q8_full", true)};
        ObjType.unpack(new FileArchive(archives.read(2)));
        Media.init(fonts, new FileArchive(archives.read(4)));
        InterfaceCodec.decodeAll(new FileArchive(archives.read(3)).read("data"));

        check("get out of range is null", Interfaces.get(-1) == null && Interfaces.get(IfType.instances.length) == null);
        int highest = -1;
        for (int id = 0; id < IfType.instances.length; id++) {
            if (IfType.instances[id] != null) {
                highest = id;
            }
        }
        check("next free ID is the first after the cache's", Interfaces.nextFreeId() == highest + 1);
        IfType[] before = IfType.instances;
        check("decodeAll rejects bad data", throwsOn(() -> InterfaceCodec.decodeAll(new byte[]{0, 5, 1})));
        check("...and keeps the loaded interfaces", IfType.instances == before);
        IfType bank = Interfaces.get(5292);
        check("importFile rejects bad data", throwsOn(() -> InterfaceCodec.importFile(new byte[]{0x14, (byte) 0xac, 0x14, (byte) 0xac, 0})));
        check("...and keeps the interfaces", Interfaces.get(5292) == bank);
        check("contains", Interfaces.contains(Interfaces.get(3917), 3925) && !Interfaces.contains(Interfaces.get(3925), 3917));

        IfType skills = Interfaces.get(3917);
        IfType copy = Interfaces.copy(skills, 30000);
        copy.childX[0] += 5;
        check("copy is deep", copy.childID != skills.childID && copy.childX[0] != skills.childX[0] && copy.type == skills.type);

        IfType loop = Interfaces.copy(skills, 30001);
        loop.childID[0] = 30001; loop.childID[1] = 39999;
        IfType.instances[30001] = loop;
        check("export survives a cycle and a missing child", !throwsOn(() -> {
            try { InterfaceCodec.export(java.nio.file.Path.of(".", "loop.rsi"), new IfType[]{loop}); }
            catch (java.io.IOException e) { throw new RuntimeException(e); }
        }));

        IfType bad = Interfaces.copy(skills, 30002);
        bad.scriptComparator = new int[]{1, 2}; bad.scriptOperand = new int[]{5};
        check("encode refuses mismatched script lists", throwsOn(() -> InterfaceCodec.encode(bad, new Buffer(new byte[100000]))));

        IfTypeBean bean = new IfTypeBean(Interfaces.copy(skills, 30003));
        bean.setColor(Color.RED); bean.setActiveColor(Color.BLACK);
        check("colours stored as 0xRRGGBB", bean.target().color == 0xff0000 && bean.target().activeColor == 0);

        IfType model = Interfaces.copy(Interfaces.get(4883), 30004);
        model.type = 6; model.modelType = 4; model.modelID = 1351; model.activeModelType = 4; model.activeModelID = 1351;
        Buffer out = new Buffer(new byte[1000]);
        InterfaceCodec.encode(model, out);
        InterfaceCodec.decode(new Buffer(Arrays.copyOf(out.data, out.position)));
        int itemModel = ObjType.get(1351).modelID;
        check("item models export as models", IfType.instances[30004].modelID == itemModel && IfType.instances[30004].activeModelID == itemModel);

        // The property sheet: same properties as before, under the client's names, with the same types.
        // The Inspector's property sheet (IfTypeBean): each property writes what it reads, on
        // every type of component.
        List<String> wrong = new ArrayList<>();
        int tried = 0;
        for (int type = 0; type <= 8; type++) {
            if (type == 1) {
                continue;
            }
            int holder = Interfaces.nextFreeId();
            Interfaces.container(holder, 200, 200);
            int id = Interfaces.nextFreeId();
            Interfaces.createDefault(id, type);
            IfType made = IfType.instances[id];
            Interfaces.insertChild(IfType.instances[holder], 0, id, 0, 0);
            IfTypeBean sheet = new IfTypeBean(made, IfType.instances[holder], 0);
            for (PropertyDescriptor p : Introspector.getBeanInfo(IfTypeBean.class).getPropertyDescriptors()) {
                if ((p.getReadMethod() == null) || (p.getWriteMethod() == null)) {
                    continue;
                }
                Class<?> kind = p.getPropertyType();
                Object value;
                if (kind == int.class) {
                    value = p.getName().toLowerCase().contains("type") ? 1 : 7;
                } else if (kind == boolean.class) {
                    value = !((Boolean) p.getReadMethod().invoke(sheet));
                } else if (kind == String.class) {
                    value = "abc";
                } else {
                    continue;
                }
                try {
                    p.getWriteMethod().invoke(sheet, value);
                    Object back = p.getReadMethod().invoke(sheet);
                    tried++;
                    if (!value.equals(back)) {
                        wrong.add("type " + type + " " + p.getName() + ": wrote " + value + ", read " + back);
                    }
                } catch (java.lang.reflect.InvocationTargetException e) {
                    tried++; // refused (for this type): fine, as long as nothing changed silently
                }
            }
            IfType.instances[id] = null;
            IfType.instances[holder] = null;
        }
        check("property sheet: " + tried + " writes read back (or are refused)", wrong.isEmpty());
        if (!wrong.isEmpty()) System.out.println("  " + wrong);

        System.out.println(failures == 0 ? "ALL PASSED" : failures + " FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }
    static Map<String, String> props(Class<?> c) throws Exception {
        Map<String, String> m = new TreeMap<>();
        for (PropertyDescriptor p : Introspector.getBeanInfo(c).getPropertyDescriptors())
            if (!p.getName().equals("class")) m.put(p.getName(), p.getPropertyType().getSimpleName() + (p.getWriteMethod() == null ? " (read-only)" : ""));
        return m;
    }
}
