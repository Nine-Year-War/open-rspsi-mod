package rspsi.test;

import java.awt.AWTEvent;
import java.awt.Component;
import java.awt.Container;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.prefs.Preferences;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.MenuElement;
import javax.swing.MenuSelectionManager;
import javax.swing.SwingUtilities;
import javax.swing.tree.DefaultMutableTreeNode;

import rspsi.Editor;
import rspsi.Main;
import rspsi.Selected;
import rspsi.gui.Workspace;

/**
 * For harnesses that drive the editor itself: starting it, mouse and key events, the menus, and
 * answering its dialogs.
 *
 * <p>Events go to the components directly (keys are dispatched to the Scene or the Hierarchy, not
 * to whatever has the keyboard), so the tests do not need the window to have the focus, and the
 * editor need not take it from whatever you are doing while they run.
 */
public class LiveHarness extends Harness {

    protected static Workspace w;
    protected static JTree tree;

    protected LiveHarness() {
    }

    /**
     * Starts the editor with fresh settings (its own, not the user's; see rspsi.Settings), waits
     * until the game is up, and ends the run after {@code seconds} if it hangs.
     */
    public static Workspace startEditor(int seconds) throws Exception {
        watchdog(seconds);
        freshSettings();
        Main.main(new String[0]);
        while ((Editor.workspace == null) || !Editor.workspace.ingame) {
            Thread.sleep(200);
        }
        Thread.sleep(2500);
        w = Editor.workspace;
        tree = w.hierarchy.getTree();
        startAnswering();
        return w;
    }

    /**
     * Clears the editor's settings for tests (kept apart from the user's, see rspsi.Settings), so
     * each run starts as a first run does: the Select tool, zoom 1, snapping on.
     */
    public static void freshSettings() throws Exception {
        failOnUncaught();
        if (System.getProperty("rspsi.settings", "").isEmpty()) {
            System.setProperty("rspsi.settings", "test"); // run by hand: still not the user's settings
        }
        Preferences settings = Preferences.userRoot().node("rspsi-" + System.getProperty("rspsi.settings"));
        settings.removeNode();
        settings.flush();
    }

    /**
     * Makes an exception no code catches fail the run: on the harness's own (main) thread it ends
     * the run at once (the editor's windows would keep it going until the watchdog); on any other
     * thread, the event thread above all, it is a failed check.
     */
    public static void failOnUncaught() {
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            check("no uncaught exception (" + thread.getName() + ")", false, error);
            error.printStackTrace(System.out);
            if ("main".equals(thread.getName())) {
                System.out.flush();
                Runtime.getRuntime().halt(1);
            }
        });
    }

    /* Running on the event dispatch thread */

    /** Runs on the event dispatch thread and returns the result. */
    public static <T> T ui(Callable<T> call) throws Exception {
        if (SwingUtilities.isEventDispatchThread()) {
            return call.call();
        }
        Object[] result = new Object[1];
        Exception[] error = new Exception[1];
        SwingUtilities.invokeAndWait(() -> {
            try {
                result[0] = call.call();
            } catch (Exception e) {
                error[0] = e;
            }
        });
        if (error[0] != null) {
            throw error[0];
        }
        @SuppressWarnings("unchecked") T t = (T) result[0];
        return t;
    }

    public static void onUi(Runnable action) throws Exception {
        SwingUtilities.invokeAndWait(action);
    }

    /** Lets what was posted run (events, repaints, the game's next frames). */
    public static void settle() throws Exception {
        Thread.sleep(500);
        SwingUtilities.invokeAndWait(() -> { });
    }

    /** Runs an action later, waits for the dialogs queued for it to be answered, then settles. */
    public static void act(Runnable action) throws Exception {
        SwingUtilities.invokeLater(action);
        waitForAnswers();
    }

    public static void waitForAnswers() throws Exception {
        for (int i = 0; (i < 300) && !answers.isEmpty(); i++) {
            Thread.sleep(100);
        }
        Thread.sleep(1200);
        settle();
    }

    /** A private field, read by reflection (for checks on state the editor does not expose). */
    public static Object field(Object object, String name) throws Exception {
        Class<?> type = object.getClass();
        while (type != null) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(object);
            } catch (NoSuchFieldException e) {
                type = type.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    /** Calls a private method by name (the first with that many parameters). */
    public static Object call(Object target, String method, Object... args) throws Exception {
        for (Method m : target.getClass().getDeclaredMethods()) {
            if (m.getName().equals(method) && (m.getParameterCount() == args.length)) {
                m.setAccessible(true);
                return m.invoke(target, args);
            }
        }
        throw new NoSuchMethodException(method);
    }

    /* Dialogs: each modal dialog that opens takes the next queued answer */

    protected static final BlockingQueue<Predicate<JDialog>> answers = new LinkedBlockingQueue<>();
    /** What each answered dialog said, and anything that went wrong answering. */
    protected static final List<String> seen = Collections.synchronizedList(new ArrayList<>());

    private static void startAnswering() {
        Thread thread = new Thread(() -> {
            Set<Window> handled = Collections.newSetFromMap(new WeakHashMap<>());
            while (true) {
                try {
                    Thread.sleep(120);
                } catch (InterruptedException e) {
                    return;
                }
                for (Window window : Window.getWindows()) {
                    if ((window instanceof JDialog dialog) && dialog.isShowing() && dialog.isModal() && !handled.contains(dialog)) {
                        handled.add(dialog);
                        if (all(dialog.getContentPane()).stream().anyMatch(c -> c instanceof javax.swing.JProgressBar)) {
                            seen.add("PROGRESS " + dialog.getTitle());
                            continue; // closes itself
                        }
                        Predicate<JDialog> answer;
                        try {
                            answer = answers.poll(5, TimeUnit.SECONDS);
                        } catch (InterruptedException e) {
                            return;
                        }
                        if (answer == null) {
                            seen.add("UNANSWERED " + dialog.getTitle() + ": " + text(dialog));
                            SwingUtilities.invokeLater(dialog::dispose);
                            continue;
                        }
                        try {
                            Thread.sleep(300);
                        } catch (InterruptedException e) {
                            return;
                        }
                        SwingUtilities.invokeLater(() -> answer.test(dialog));
                    }
                }
            }
        }, "answering");
        thread.setDaemon(true);
        thread.start();
    }

    /** Whether no dialog went unanswered or lacked the button the test expected. */
    public static boolean dialogsAnswered() {
        return seen.stream().noneMatch(s -> s.startsWith("UNANSWERED") || s.startsWith("NO BUTTON"));
    }

    public static List<Component> all(Container container) {
        List<Component> out = new ArrayList<>();
        for (Component c : container.getComponents()) {
            out.add(c);
            if (c instanceof Container inner) {
                out.addAll(all(inner));
            }
        }
        return out;
    }

    /** A dialog's text (its labels and text areas), on one line. */
    public static String text(JDialog dialog) {
        StringBuilder text = new StringBuilder();
        for (Component c : all(dialog.getContentPane())) {
            if ((c instanceof JLabel label) && (label.getText() != null)) {
                text.append(label.getText().replaceAll("<[^>]+>", "")).append(" | ");
            }
            if (c instanceof JTextArea area) {
                text.append(area.getText()).append(" | ");
            }
        }
        return text.toString().replace('\n', ' ');
    }

    /** Presses the button whose text starts with {@code label}, or closes the dialog if it has none. */
    public static boolean press(JDialog dialog, String label) {
        for (Component c : all(dialog.getContentPane())) {
            if ((c instanceof JButton button) && (button.getText() != null) && button.getText().startsWith(label)) {
                button.doClick();
                return true;
            }
        }
        seen.add("NO BUTTON " + label + " in " + dialog.getTitle() + ": " + text(dialog));
        dialog.dispose();
        return false;
    }

    /** Answers with a button (and notes what the dialog said). */
    public static Predicate<JDialog> button(String label) {
        return dialog -> {
            seen.add(dialog.getTitle() + ": " + text(dialog));
            return press(dialog, label);
        };
    }

    /** Types into the dialog's text fields, then presses OK. */
    public static Predicate<JDialog> type(String value) {
        return dialog -> {
            for (Component c : all(dialog.getContentPane())) {
                if (c instanceof JTextField field) {
                    field.setText(value);
                }
            }
            seen.add(dialog.getTitle() + ": " + text(dialog));
            return press(dialog, "OK");
        };
    }

    /** Picks a file in a file chooser dialog. */
    public static Predicate<JDialog> chooseFile(java.io.File file) {
        return dialog -> {
            for (Component c : all(dialog.getContentPane())) {
                if (c instanceof javax.swing.JFileChooser chooser) {
                    chooser.setSelectedFile(file);
                    chooser.approveSelection();
                    return true;
                }
            }
            seen.add("NO BUTTON file chooser in " + dialog.getTitle());
            dialog.dispose();
            return false;
        };
    }

    /**
     * Answers a list chooser (the component menu's): types a search, waits for the results, then
     * presses {@code buttonLabel} with the first one selected. With a null label, closes it.
     */
    public static Predicate<JDialog> search(String query, String buttonLabel) {
        return dialog -> {
            for (Component c : all(dialog.getContentPane())) {
                if (c instanceof JTextField field) {
                    field.setText(query);
                }
            }
            new Thread(() -> {
                for (int i = 0; i < 100; i++) {
                    try {
                        Thread.sleep(200);
                        boolean ready = ui(() -> {
                            for (Component c : all(dialog.getContentPane())) {
                                if ((c instanceof JList<?> list) && (list.getModel().getSize() > 0) && (list.getSelectedIndex() == 0)) {
                                    seen.add(dialog.getTitle() + " first: " + list.getModel().getElementAt(0));
                                    return true;
                                }
                            }
                            return false;
                        });
                        if (ready) {
                            Thread.sleep(400);
                            SwingUtilities.invokeLater(() -> {
                                if (buttonLabel == null) {
                                    dialog.dispose();
                                } else {
                                    press(dialog, buttonLabel);
                                }
                            });
                            return;
                        }
                    } catch (Exception e) {
                        seen.add("NO BUTTON (search failed) " + e);
                    }
                }
                seen.add("UNANSWERED search " + query + " found nothing");
                SwingUtilities.invokeLater(dialog::dispose);
            }).start();
            return true;
        };
    }

    /* The mouse and the keys */

    public static void post(AWTEvent event) {
        Toolkit.getDefaultToolkit().getSystemEventQueue().postEvent(event);
    }

    /** Posts a mouse event: button 1 for presses, releases and drags, unless modifiers say otherwise. */
    public static void mouse(Component c, int id, int x, int y, int modifiers) {
        int button = ((id == MouseEvent.MOUSE_PRESSED) || (id == MouseEvent.MOUSE_RELEASED) || (id == MouseEvent.MOUSE_CLICKED)) ? MouseEvent.BUTTON1 : MouseEvent.NOBUTTON;
        int down = ((id == MouseEvent.MOUSE_PRESSED) || (id == MouseEvent.MOUSE_DRAGGED)) ? InputEvent.BUTTON1_DOWN_MASK : 0;
        post(new MouseEvent(c, id, System.currentTimeMillis(), modifiers | down, x, y, 1, false, button));
    }

    /** A left click (move, press, release), then settles. */
    public static void click(Component c, int x, int y, int modifiers) throws Exception {
        mouse(c, MouseEvent.MOUSE_MOVED, x, y, 0);
        mouse(c, MouseEvent.MOUSE_PRESSED, x, y, modifiers);
        mouse(c, MouseEvent.MOUSE_RELEASED, x, y, modifiers);
        settle();
    }

    /** A right-click as Windows and Linux send it: the button-3 press is the popup trigger. */
    public static void rightClick(Component c, int x, int y) throws Exception {
        long t = System.currentTimeMillis();
        post(new MouseEvent(c, MouseEvent.MOUSE_PRESSED, t, InputEvent.BUTTON3_DOWN_MASK, x, y, 1, true, MouseEvent.BUTTON3));
        post(new MouseEvent(c, MouseEvent.MOUSE_RELEASED, t + 5, 0, x, y, 1, false, MouseEvent.BUTTON3));
        settle();
    }

    /** A Control-click as macOS sends it: button 1 with Control, which is the popup trigger. */
    public static void controlClick(Component c, int x, int y) throws Exception {
        long t = System.currentTimeMillis();
        post(new MouseEvent(c, MouseEvent.MOUSE_PRESSED, t, InputEvent.BUTTON1_DOWN_MASK | InputEvent.CTRL_DOWN_MASK, x, y, 1, true, MouseEvent.BUTTON1));
        post(new MouseEvent(c, MouseEvent.MOUSE_RELEASED, t + 5, InputEvent.CTRL_DOWN_MASK, x, y, 1, false, MouseEvent.BUTTON1));
        settle();
    }

    /**
     * Presses (and releases) a key on a component, as if it had the keyboard: the event goes
     * through the editor's shortcuts, then to the component.
     */
    public static void key(Component c, int keyCode, int modifiers) throws Exception {
        char ch = ((keyCode >= KeyEvent.VK_A) && (keyCode <= KeyEvent.VK_Z) && (modifiers == 0)) ? Character.toLowerCase((char) keyCode) : KeyEvent.CHAR_UNDEFINED;
        long t = System.currentTimeMillis();
        onUi(() -> {
            c.dispatchEvent(new KeyEvent(c, KeyEvent.KEY_PRESSED, t, modifiers, keyCode, ch));
            if (ch != KeyEvent.CHAR_UNDEFINED) {
                c.dispatchEvent(new KeyEvent(c, KeyEvent.KEY_TYPED, t, modifiers, KeyEvent.VK_UNDEFINED, ch));
            }
            c.dispatchEvent(new KeyEvent(c, KeyEvent.KEY_RELEASED, t + 5, modifiers, keyCode, ch));
        });
        settle();
    }

    /**
     * Dispatches a key event to its component directly (through the editor's shortcuts, as a key
     * the component has the keyboard for), waiting until it is handled.
     */
    public static void dispatchKey(KeyEvent event) throws Exception {
        onUi(() -> event.getComponent().dispatchEvent(event));
    }

    /** Where on the Scene's canvas a point of the game screen is (the Scene may be zoomed). */
    public static Point canvas(Point game) throws Exception {
        return ui(() -> {
            int cx = -1;
            int cy = -1;
            for (int x = 0; x < w.getWidth(); x++) {
                if (w.toGamePointAnywhere(x, 0).x == game.x) {
                    cx = x;
                    break;
                }
            }
            for (int y = 0; y < w.getHeight(); y++) {
                if (w.toGamePointAnywhere(0, y).y == game.y) {
                    cy = y;
                    break;
                }
            }
            return new Point(cx, cy);
        });
    }

    /* The component menu and other popups */

    /** The popup menu showing, or null. */
    public static JPopupMenu popup() throws Exception {
        return ui(() -> {
            for (MenuElement e : MenuSelectionManager.defaultManager().getSelectedPath()) {
                if ((e instanceof JPopupMenu menu) && menu.isVisible()) {
                    return menu;
                }
            }
            return null;
        });
    }

    public static void closePopups() throws Exception {
        onUi(() -> MenuSelectionManager.defaultManager().clearSelectedPath());
    }

    /** An item in a menu, by the start of its text, through submenus ("Add", "Sprite", "Empty"). */
    public static JMenuItem item(MenuElement menu, String... path) throws Exception {
        return ui(() -> {
            MenuElement at = menu;
            for (String name : path) {
                MenuElement next = null;
                Component[] items = (at instanceof JMenu m) ? m.getMenuComponents() : ((JPopupMenu) at).getComponents();
                for (Component c : items) {
                    if ((c instanceof JMenuItem i) && (i.getText() != null) && i.getText().startsWith(name)) {
                        next = i;
                        break;
                    }
                }
                if (next == null) {
                    return null;
                }
                at = next;
            }
            return (JMenuItem) at;
        });
    }

    /** Chooses a menu item (closing the menu), then waits for its dialogs to be answered. */
    public static boolean choose(JPopupMenu menu, String... path) throws Exception {
        JMenuItem item = (menu == null) ? null : item(menu, path);
        if (item == null) {
            check("the menu has " + String.join(" > ", path), false, menu == null ? "no menu" : "");
            return false;
        }
        SwingUtilities.invokeLater(() -> {
            MenuSelectionManager.defaultManager().clearSelectedPath();
            item.doClick(0);
        });
        waitForAnswers();
        return true;
    }

    /* The selection and the Hierarchy */

    /** The selection, by ID ("whole5292" for the interface itself). */
    public static String sel() {
        return Editor.selection().stream().map(s -> s.isWhole() ? "whole" + s.component().id : String.valueOf(s.component().id)).toList().toString();
    }

    /** The one layer selected, or null. */
    public static Selected selectedLayer() {
        List<Selected> selection = Editor.selection();
        return ((selection.size() == 1) && !selection.get(0).isWhole()) ? selection.get(0) : null;
    }

    /** The Hierarchy's tree (also for harnesses that start the editor themselves). */
    public static JTree hierarchy() {
        return (tree != null) ? tree : Editor.workspace.hierarchy.getTree();
    }

    /** Expands every row of the Hierarchy. */
    public static void expandAll() throws Exception {
        onUi(() -> {
            for (int r = 0; r < hierarchy().getRowCount(); r++) {
                hierarchy().expandRow(r);
            }
        });
    }

    /** The Hierarchy's row for a component (the first, or the first under {@code parentId}), or -1. */
    public static int row(int id, int parentId) throws Exception {
        return row(id, parentId, null);
    }

    /** The same, in one open interface's rows (any, if null). */
    public static int row(int id, int parentId, rspsi.Document document) throws Exception {
        expandAll();
        return ui(() -> {
            for (int r = 0; r < hierarchy().getRowCount(); r++) {
                Object node = ((DefaultMutableTreeNode) hierarchy().getPathForRow(r).getLastPathComponent()).getUserObject();
                try {
                    Method idOf = node.getClass().getDeclaredMethod("id");
                    idOf.setAccessible(true);
                    Method parentOf = node.getClass().getDeclaredMethod("parent");
                    parentOf.setAccessible(true);
                    Object parent = parentOf.invoke(node);
                    Method documentOf = node.getClass().getDeclaredMethod("document");
                    documentOf.setAccessible(true);
                    if ((document != null) && (documentOf.invoke(node) != document)) {
                        continue;
                    }
                    if (((int) idOf.invoke(node) == id) && ((parentId < 0) || ((parent != null) && (((client.IfType) parent).id == parentId)))) {
                        return r;
                    }
                } catch (NoSuchMethodException e) {
                    // not a component's row
                }
            }
            return -1;
        });
    }

    public static Rectangle rowBounds(int row) throws Exception {
        return ui(() -> hierarchy().getRowBounds(row));
    }

}
