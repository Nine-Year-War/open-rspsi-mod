package rspsi.test.live;

import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.lang.reflect.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.Predicate;
import client.*;
import rspsi.*;
import rspsi.cache.*;
import rspsi.library.*;
import rspsi.project.*;

/** Phase 5: projects through the editor (in a sandbox copy of the cache). */
public class ProjectLiveTest {
    static rspsi.gui.Workspace w;
    static int fails;
    static void check(String what, boolean ok, Object detail) { if (!ok) fails++; System.out.println((ok ? "PASS " : "FAIL ") + what + " : " + detail); }
    static Object field(Object o, String name) throws Exception {
        Class<?> c = o.getClass();
        while (c != null) { try { Field f = c.getDeclaredField(name); f.setAccessible(true); return f.get(o); } catch (NoSuchFieldException e) { c = c.getSuperclass(); } }
        throw new NoSuchFieldException(name);
    }
    static <T> T ui(Callable<T> c) throws Exception {
        if (SwingUtilities.isEventDispatchThread()) return c.call();
        Object[] r = new Object[1]; Exception[] e = new Exception[1];
        SwingUtilities.invokeAndWait(() -> { try { r[0] = c.call(); } catch (Exception x) { e[0] = x; } });
        if (e[0] != null) throw e[0];
        @SuppressWarnings("unchecked") T t = (T) r[0]; return t;
    }

    /** Counts progress dialogs as they open (a quick one may close before a poll would see it). */
    static void countProgress() {
        Toolkit.getDefaultToolkit().addAWTEventListener(event -> {
            if ((event.getID() == java.awt.event.WindowEvent.WINDOW_OPENED) && (event.getSource() instanceof JDialog d)
                && all(d.getContentPane()).stream().anyMatch(c -> c instanceof JProgressBar)) {
                progressDialogs++;
                seen.add("PROGRESS " + d.getTitle());
            }
        }, AWTEvent.WINDOW_EVENT_MASK);
    }

    /** The button a dialog starts on (the option pane's initial value): what Enter would press. */
    static String defaultButton(JDialog d) {
        for (Component c : all(d.getContentPane())) {
            if (c instanceof JOptionPane pane) {
                Object initial = pane.getInitialValue();
                return (initial == null) ? "?" : String.valueOf(initial);
            }
        }
        return "?";
    }

    static final BlockingQueue<Predicate<JDialog>> answers = new LinkedBlockingQueue<>();
    static final List<String> seen = Collections.synchronizedList(new ArrayList<>());
    static volatile int progressDialogs;
    static void startAnswering() {
        Thread t = new Thread(() -> {
            Set<Window> handled = Collections.newSetFromMap(new WeakHashMap<>());
            while (true) {
                try { Thread.sleep(120); } catch (InterruptedException e) { return; }
                for (Window win : Window.getWindows()) {
                    if (win instanceof JDialog d && d.isShowing() && d.isModal() && !handled.contains(d)) {
                        handled.add(d);
                        if (all(d.getContentPane()).stream().anyMatch(c -> c instanceof JProgressBar)) { continue; } // counted when opened (see countProgress)
                        Predicate<JDialog> answer;
                        try { answer = answers.poll(5, TimeUnit.SECONDS); } catch (InterruptedException e) { return; }
                        if (answer == null) { seen.add("UNANSWERED " + d.getTitle() + ": " + text(d)); continue; }
                        try { Thread.sleep(250); } catch (InterruptedException e) { return; }
                        Predicate<JDialog> a = answer;
                        SwingUtilities.invokeLater(() -> a.test(d));
                    }
                }
            }
        }, "answering");
        t.setDaemon(true);
        t.start();
    }
    static List<Component> all(Container c) { List<Component> out = new ArrayList<>(); for (Component x : c.getComponents()) { out.add(x); if (x instanceof Container cc) out.addAll(all(cc)); } return out; }
    static String text(JDialog d) { StringBuilder s = new StringBuilder(); for (Component c : all(d.getContentPane())) { if (c instanceof JLabel l && l.getText() != null) s.append(l.getText().replaceAll("<[^>]+>", "")).append(" | "); if (c instanceof JTextArea a) s.append(a.getText()).append(" | "); if (c instanceof JList<?> l) s.append("[list of " + l.getModel().getSize() + "] "); } return s.toString(); }
    static boolean press(JDialog d, String label) { for (Component c : all(d.getContentPane())) if (c instanceof JButton b && b.getText() != null && b.getText().startsWith(label)) { b.doClick(); return true; } seen.add("NO BUTTON " + label + " in " + d.getTitle()); return false; }
    static Predicate<JDialog> button(String label) { return d -> { seen.add(d.getTitle() + ": " + text(d) + " focus=" + defaultButton(d)); return press(d, label); }; }
    static Predicate<JDialog> chooseFile(File file) { return d -> { for (Component c : all(d.getContentPane())) if (c instanceof JFileChooser fc) { fc.setSelectedFile(file); fc.approveSelection(); return true; } return false; }; }
    static Predicate<JDialog> type(String value) { return d -> { for (Component c : all(d.getContentPane())) if (c instanceof JTextField f) f.setText(value); seen.add(d.getTitle() + ": " + text(d)); return press(d, "OK"); }; }
    static void run(Runnable action) throws Exception {
        SwingUtilities.invokeLater(action);
        for (int i = 0; i < 300 && !answers.isEmpty(); i++) Thread.sleep(100);
        Thread.sleep(1800);
        SwingUtilities.invokeAndWait(() -> {});
    }
    static Object actions(String name) throws Exception { return field(name.equals("project") ? w : w.libraryPanel, name.equals("project") ? "projectActions" : "cacheActions"); }
    static void call(Object target, String method, Object... args) {
        try { for (Method m : target.getClass().getDeclaredMethods()) if (m.getName().equals(method) && m.getParameterCount() == args.length) { m.setAccessible(true); m.invoke(target, args); return; } throw new NoSuchMethodException(method); }
        catch (Exception e) { throw new RuntimeException(e); }
    }
    static FileStore open(int store) throws Exception { return new FileStore(0xffffff, new RandomAccessFile(".file_store/.cache/main_file_cache.dat", "r"), new RandomAccessFile(".file_store/.cache/main_file_cache.idx" + store, "r"), store + 1); }
    static void snap(String name, Component c) throws Exception {
        Thread.sleep(800);
        BufferedImage[] img = new BufferedImage[1];
        SwingUtilities.invokeAndWait(() -> { img[0] = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D g = img[0].createGraphics(); c.paint(g); g.dispose(); });
        javax.imageio.ImageIO.write(img[0], "png", new File(".", "p5-" + name + ".png"));
    }

    public static void main(String[] a) throws Exception {
        rspsi.test.Harness.watchdog(600);
        rspsi.test.LiveHarness.freshSettings();
        countProgress();
        Main.main(new String[0]);
        while (Editor.workspace == null || !Editor.workspace.ingame) Thread.sleep(200);
        Thread.sleep(2500);
        w = Editor.workspace;
        startAnswering();
        Object project = actions("project"), cache = actions("cache");
        File dir = new File(".").getAbsoluteFile();

        // Opening an interface puts it in the project; an edit marks it changed.
        SwingUtilities.invokeAndWait(() -> Editor.open(2851));
        Thread.sleep(600);
        check("opened interface joins the project", Project.current().interfaces().contains(2851) && Baseline.state(2851) == Baseline.State.UNCHANGED, Project.current().interfaces());
        IfType trade = Interfaces.get(2851);
        int x0 = trade.childX[3];
        SwingUtilities.invokeAndWait(() -> History.record("move", List.of(2851), () -> trade.childX[3] += 9));
        Thread.sleep(800);
        check("edited: changed, and the project unsaved", Baseline.state(2851) == Baseline.State.CHANGED && Project.current().isDirty() && w.getWindow().getTitle().contains("Untitled*"), w.getWindow().getTitle());

        // Queue a sprite replacement: the editor draws it at once.
        BufferedImage pic = new BufferedImage(40, 30, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 30; y++) for (int x = 0; x < 40; x++) pic.setRGB(x, y, 0xff000000 | (x * 6 << 16) | (y * 8 << 8) | 60);
        File png = new File(dir, "wood.png"); javax.imageio.ImageIO.write(pic, "png", png);
        byte[] mediaBefore = open(0).read(4);
        answers.add(chooseFile(png));
        answers.add(button("Replace sprite tradebacking,0"));
        run(() -> call(cache, "replace", new Asset(Category.SPRITES, 0, "tradebacking", "", ""), 0));
        check("sprite replacement queued, cache untouched", Project.current().changes().size() == 1 && Arrays.equals(mediaBefore, open(0).read(4)), Project.current().changes());
        check("the editor draws the project's sprite", Media.archiveImage("tradebacking", 0) != null && Media.archiveImage("tradebacking", 0).width == 40
            && Library.spriteImage(new Asset(Category.SPRITES, 0, "tradebacking", "", "")).getWidth() == 40, "");
        check("the confirmation says it goes into the project", seen.stream().anyMatch(s -> s.contains("goes into the Project") && s.contains("focus=Cancel")), seen);

        // Queue a model replacement; keep an item as a reference.
        byte[] model = StoreFiles.contents(open(1).read(100));
        File modelFile = new File(dir, "box.dat"); Files.write(modelFile.toPath(), model);
        answers.add(chooseFile(modelFile));
        answers.add(button("Replace model 6"));
        run(() -> call(cache, "replace", new Asset(Category.MODELS, 6, null, "", ""), 0));
        SwingUtilities.invokeAndWait(() -> w.addToProject(new Asset(Category.ITEMS, 4151, null, "Abyssal whip", "")));
        Thread.sleep(600);
        check("model queued, item referenced", Project.current().changes().size() == 2 && Project.current().references().size() == 1, Project.current().changes());
        snap("project-tab", w.projectPanel);

        // Save As, then a new project: the cache's interfaces and sprites are back.
        answers.add(type("live test"));
        run(() -> call(project, "saveAs"));
        Path folder = Path.of("projects", "live test");
        check("saved as a folder", Files.exists(folder.resolve("project.json")) && Files.exists(folder.resolve("interfaces.rsi")) && Files.list(folder.resolve("assets")).count() == 2
            && !Project.current().isDirty() && w.getWindow().getTitle().contains("live test"), Files.exists(folder) ? Arrays.toString(folder.toFile().list()) : "no folder");
        run(() -> call(project, "newProject"));
        check("new project: the cache's interfaces and sprites", Project.current().interfaces().isEmpty() && Baseline.changed().isEmpty() && Interfaces.get(2851).childX[3] == x0
            && Media.archiveImage("tradebacking", 0).width == 88 && Editor.documents().isEmpty(), Baseline.changed());

        // Open it again: interfaces, changes, sprites and tabs come back (with a progress bar).
        int before = progressDialogs;
        run(() -> call(project, "open", folder));
        check("opened: with a progress bar", progressDialogs > before, seen.stream().filter(s -> s.startsWith("PROGRESS")).toList());
        check("opened: the project's interfaces, changes, sprites and tabs", Interfaces.get(2851).childX[3] == x0 + 9 && Project.current().changes().size() == 2
            && Media.archiveImage("tradebacking", 0).width == 40 && Editor.active() != null && Editor.active().root.id == 2851 && Project.current().name().equals("live test"),
            Project.current().name() + " " + Project.current().changes().size());

        // Apply to the (sandbox) cache.
        before = progressDialogs;
        seen.clear();
        answers.add(button("Apply 3 changes"));
        answers.add(button("No")); // restart now?
        run(() -> call(project, "apply"));
        check("apply asked first, listing everything, Cancel by default", seen.stream().anyMatch(s -> s.contains("Apply the project to the cache?") && s.contains("[list of 3]") && s.contains("focus=Cancel")), seen);
        check("apply ran with a progress bar", progressDialogs > before, "");
        check("applied: nothing left to apply", Project.current().changes().isEmpty() && Baseline.changed().isEmpty(), Project.current().changes());
        byte[] ifData = JagArchive.read(open(0).read(3)).get("data");
        byte[] mine = ui(InterfaceCodec::encodeAll);
        check("the cache has the interfaces", Arrays.equals(ifData, mine), "");
        MediaArchive media = MediaArchive.decode(JagArchive.read(open(0).read(4)));
        check("the cache has the sprite", media.group("tradebacking").sprites.get(0).width == 40, "");
        check("the cache has the model", Arrays.equals(StoreFiles.contents(open(1).read(6)), model), "");
        check("backups made", new File("Saves").list() != null && new File("Saves").list().length >= 4, Arrays.toString(new File("Saves").list()));

        // Revert an interface to the cache (now with the move in it): move again, revert.
        SwingUtilities.invokeAndWait(() -> History.record("move", List.of(2851), () -> trade.childX[3] += 1));
        Thread.sleep(500);
        IfType t2 = Interfaces.get(2851);
        answers.add(button("Yes"));
        run(() -> call(project, "revert", 2851));
        check("revert to the cache", Baseline.state(2851) == Baseline.State.UNCHANGED && Interfaces.get(2851).childX[3] == x0 + 9, Interfaces.get(2851).childX[3]);
        System.out.println("SEEN " + seen.stream().filter(s -> s.startsWith("UNANSWERED") || s.startsWith("NO BUTTON")).toList());
        System.out.println("DONE fails=" + fails);
        System.exit(0);
    }
}
