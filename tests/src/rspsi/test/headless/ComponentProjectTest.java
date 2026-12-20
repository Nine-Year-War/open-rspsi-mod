package rspsi.test.headless;

import java.nio.file.Path;
import java.util.List;

import client.FileArchive;
import client.FileStore;
import client.IfType;
import rspsi.Document;
import rspsi.InterfaceCodec;
import rspsi.Interfaces;
import rspsi.Layers;
import rspsi.Region;
import rspsi.Selected;
import rspsi.project.Apply;
import rspsi.project.Baseline;
import rspsi.project.Project;
import rspsi.test.Harness;

/**
 * Deleted components through a Project: saved, reopened over the cache, and applied to it (the
 * sandbox's copy). Deleted components, and IDs freed by renumbering, must not come back.
 */
public class ComponentProjectTest extends Harness {

    public static void main(String[] args) throws Exception {
        watchdog(300);
        FileStore[] stores = loadInterfaces(true);
        Baseline.capture();

        IfType bank = Interfaces.get(5292);
        Document doc = new Document(bank, Region.VIEWPORT);
        int lastOwn = -1; // the bank's highest ID, which renumbering frees
        for (int id : Interfaces.tree(bank)) {
            if ((Interfaces.get(id).parentID == bank.id) && (id != bank.id)) {
                lastOwn = Math.max(lastOwn, id);
            }
        }
        Layers.deleteComponents(doc, Layers.planDelete(doc, List.of(new Selected(Interfaces.get(bank.childID[1]), bank, 1, -1)), true));
        IfType trade = Interfaces.get(2851);
        Document doc2 = new Document(trade, Region.VIEWPORT);
        int kept = trade.childID[2];
        Layers.deleteComponents(doc2, Layers.planDelete(doc2, List.of(new Selected(Interfaces.get(kept), trade, 2, -1)), false));
        check("deleted: the bank's last ID is freed, the trade's component is gone", (Interfaces.get(lastOwn) == null) && (Interfaces.get(kept) == null), "");
        check("the project shows both changed", (Baseline.state(5292) == Baseline.State.CHANGED) && (Baseline.state(2851) == Baseline.State.CHANGED), Baseline.changed());
        byte[] now = all();

        Project project = Project.untitled();
        Project.setCurrent(project);
        project.addInterface(5292);
        project.addInterface(2851);
        Path folder = Path.of("projects", "deletions");
        project.saveAs(folder, "deletions", List.of());
        Project back = Project.read(folder);
        Baseline.restoreAll();
        check("restored: the cache's components are back", (Interfaces.get(lastOwn) != null) && (Interfaces.get(kept) != null), "");
        back.install();
        check("reopened: the freed IDs stay free", (Interfaces.get(lastOwn) == null) && (Interfaces.get(kept) == null), "");
        check("reopened: every interface as it was saved", same(now, all()), "");

        // A project with only an edit reopens exactly as before.
        Baseline.restoreAll();
        IfType t2 = Interfaces.get(2851);
        t2.childX[3] += 5;
        byte[] moved = all();
        Project plain = Project.untitled();
        Project.setCurrent(plain);
        plain.addInterface(2851);
        plain.addInterface(5292);
        Path folder2 = Path.of("projects", "plain");
        plain.saveAs(folder2, "plain", List.of());
        Project plainBack = Project.read(folder2);
        Baseline.restoreAll();
        plainBack.install();
        check("a project with an edit reopens the same", same(moved, all()), "");

        // Applying the deletions: the cache then has exactly the editor's interfaces.
        Baseline.restoreAll();
        Project reopened = Project.read(folder);
        reopened.install();
        Project.setCurrent(reopened);
        byte[] editor = all();
        Apply.apply(reopened, stores, (doing, done, total) -> { });
        FileStore[] fresh = openStores(false);
        InterfaceCodec.decodeAll(new FileArchive(fresh[0].read(3)).read("data"));
        check("applied: the cache's interfaces are the editor's", same(editor, all()), "");
        check("applied: the freed IDs are empty in the cache", (Interfaces.get(lastOwn) == null) && (Interfaces.get(kept) == null), "");
        finish();
    }

}
