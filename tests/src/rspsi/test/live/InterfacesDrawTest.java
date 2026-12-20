package rspsi.test.live;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import client.Game;
import client.IfType;
import rspsi.Document;
import rspsi.Editor;
import rspsi.Interfaces;
import rspsi.test.LiveHarness;

/**
 * Every interface in the cache, opened in the editor: the game draws each one (its content types
 * too, such as the character design's model) without an error, with nothing changed by drawing.
 */
public class InterfacesDrawTest extends LiveHarness {

    /** Errors logged while an interface was showing. */
    static final List<String> errors = new ArrayList<>();
    static volatile int showing = -1;

    public static void main(String[] args) throws Exception {
        startEditor(900);
        Logger.getLogger("").addHandler(new Handler() {
            @Override
            public void publish(LogRecord record) {
                if (record.getLevel().intValue() >= Level.SEVERE.intValue()) {
                    synchronized (errors) {
                        Throwable cause = record.getThrown();
                        errors.add(showing + ": " + record.getMessage() + ((cause == null) ? "" : " (" + cause + ")"));
                    }
                }
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });

        List<Integer> tops = new ArrayList<>();
        for (int id = 0; id < IfType.instances.length; id++) {
            IfType iface = IfType.instances[id];
            if ((iface != null) && (iface.parentID == id) && (iface.type == IfType.TYPE_PARENT)) {
                tops.add(id);
            }
        }
        check("the cache has interfaces to show", tops.size() > 100, tops.size());
        byte[] before = all();
        java.util.Map<Integer, byte[]> each = new java.util.HashMap<>();
        for (int id = 0; id < IfType.instances.length; id++) {
            if (IfType.instances[id] != null) {
                each.put(id, rspsi.InterfaceCodec.treeBytes(IfType.instances[id]).clone());
            }
        }
        java.util.Map<Integer, IfType> copies = new java.util.HashMap<>();
        for (int id : each.keySet()) {
            copies.put(id, Interfaces.copy(IfType.instances[id], id));
        }

        int drawn = 0;
        for (int id : tops) {
            showing = id;
            onUi(() -> Editor.open(id));
            // Two frames of the game drawn with it showing.
            int cycle = Game.loopCycle;
            for (int wait = 0; (wait < 100) && (Game.loopCycle < cycle + 2); wait++) {
                Thread.sleep(10);
            }
            Thread.sleep(40);
            onUi(() -> {
                Document document = Editor.find(Interfaces.get(id));
                if (document != null) {
                    Editor.close(document);
                }
            });
            drawn++;
        }
        showing = -1;
        Thread.sleep(300);
        List<String> logged;
        synchronized (errors) {
            logged = new ArrayList<>(errors);
        }
        check("all " + drawn + " interfaces drew without an error", logged.isEmpty(), logged.size() > 10 ? logged.subList(0, 10) + " and " + (logged.size() - 10) + " more" : logged);
        IfType design = null;
        for (int id : tops) {
            for (int child : Interfaces.tree(IfType.instances[id])) {
                IfType c = IfType.instances[child];
                if ((c != null) && (c.contentType == 327)) {
                    design = c;
                }
            }
        }
        check("the character design's model was among them", design != null, design == null ? "" : design.id);
        if (design != null) {
            int designTop = design.parentID;
            onUi(() -> Editor.open(designTop));
            Thread.sleep(1500);
            IfType shown = design;
            boolean built = ui(() -> shown.getModel(IfType.MODEL_TYPE_PLAYER_DESIGN, 0) != null);
            check("the character design shows the player's model (built while drawing)", built,
                "and it saves as it was: model type " + shown.modelType);
            check("...while its saved model type stays the cache's", copies.get(design.id).modelType == shown.modelType, shown.modelType);
        }
        List<String> changed = new ArrayList<>();
        for (int id : copies.keySet()) {
            IfType now = IfType.instances[id];
            IfType was = copies.get(id);
            byte[] a = new byte[100000];
            client.Buffer x = new client.Buffer(new byte[100000]);
            client.Buffer y = new client.Buffer(new byte[100000]);
            rspsi.InterfaceCodec.encode(was, x);
            rspsi.InterfaceCodec.encode(now, y);
            if (!java.util.Arrays.equals(java.util.Arrays.copyOf(x.data, x.position), java.util.Arrays.copyOf(y.data, y.position))) {
                List<String> fields = new ArrayList<>();
                for (java.lang.reflect.Field f : IfType.class.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                        continue;
                    }
                    f.setAccessible(true);
                    Object p = f.get(was);
                    Object q = f.get(now);
                    boolean eq = (p instanceof int[] pa && q instanceof int[] qa) ? java.util.Arrays.equals(pa, qa)
                        : (p instanceof Object[] po && q instanceof Object[] qo) ? java.util.Arrays.deepEquals(po, qo) : java.util.Objects.equals(p, q);
                    if (!eq) {
                        fields.add(f.getName() + " " + (p instanceof int[] || p instanceof Object[] ? "[..]" : p) + "->" + (q instanceof int[] || q instanceof Object[] ? "[..]" : q));
                    }
                }
                changed.add(id + " (contentType " + now.contentType + "): " + fields);
            }
        }
        check("drawing changed no interface's saved data", changed.isEmpty(), changed.size() > 15 ? changed.subList(0, 15) + " and " + (changed.size() - 15) + " more" : changed);
        finish();
    }

}
