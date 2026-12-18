package rspsi.project;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import client.FileStore;
import client.IfType;
import rspsi.Document;
import rspsi.InterfaceCodec;
import rspsi.Interfaces;
import rspsi.cache.CacheAssets;
import rspsi.cache.JagArchive;
import rspsi.cache.MediaArchive;
import rspsi.cache.StoreFiles;

/**
 * Apply to Cache: writes a project into the cache. First every archive and file about to change
 * is copied to the Saves folder; then the interfaces (if any differ from the cache), the sprites,
 * and each model, song and map file are written, and the version list once at the end. Progress
 * is reported step by step, for the progress bar.
 */
public final class Apply {

    /** Told how far applying has got. */
    public interface Progress {
        void step(String doing, int done, int total);
    }

    /** What applying would change. */
    public record Summary(List<Integer> interfaces, List<CacheChange> changes) {

        public boolean isEmpty() {
            return interfaces.isEmpty() && changes.isEmpty();
        }

        /** Lines describing it, for the confirmation. */
        public List<String> lines() {
            List<String> lines = new ArrayList<>();
            for (int top : interfaces) {
                IfType iface = Interfaces.get(top);
                String title = (iface == null) ? null : Document.titleOf(iface);
                String state = switch (Baseline.state(top)) {
                    case NEW -> "new";
                    case DELETED -> "deleted";
                    default -> "changed";
                };
                lines.add("Interface " + top + ((title == null) ? "" : " " + title) + " (" + state + ")");
            }
            for (CacheChange change : changes) {
                lines.add(change.label());
            }
            return lines;
        }
    }

    /** What happened: whether the game must start again to see it (models, songs or maps changed). */
    public record Result(int written, boolean needsRestart, int approximated) {
    }

    private Apply() {
    }

    /** What applying a project would change. */
    public static Summary summarize(Project project) {
        return new Summary(Baseline.changed(), project.changes());
    }

    /**
     * Applies a project to the cache.
     *
     * @param stores the cache's stores (0: archives, 1 to 4: models, animations, songs, maps)
     */
    public static Result apply(Project project, FileStore[] stores, Progress progress) throws IOException {
        Summary summary = summarize(project);
        List<CacheChange> fileChanges = project.changes().stream().filter(change -> change.kind() != CacheChange.Kind.SPRITE).toList();
        boolean sprites = project.changesSprites();
        int total = 1 + (summary.interfaces().isEmpty() ? 0 : 1) + (sprites ? 1 : 0) + fileChanges.size() + (fileChanges.isEmpty() ? 0 : 1) + 1;
        int done = 0;
        FileStore archives = stores[0];

        // Backups of all of it, before anything is written.
        progress.step("Backing up what will change", done, total);
        CacheAssets.backup("interfaces", CacheAssets.read(archives, CacheAssets.INTERFACE_ARCHIVE));
        if (sprites) {
            CacheAssets.backup("media", CacheAssets.read(archives, CacheAssets.MEDIA_ARCHIVE));
        }
        JagArchive versionlist = null;
        if (!fileChanges.isEmpty()) {
            byte[] raw = CacheAssets.read(archives, CacheAssets.VERSIONLIST_ARCHIVE);
            CacheAssets.backup("versionlist", raw);
            versionlist = JagArchive.read(raw);
            for (CacheChange change : fileChanges) {
                if (change.action() != CacheChange.Action.ADD) {
                    byte[] old = stores[store(change).index].read(change.id());
                    if (old != null) {
                        CacheAssets.backup(change.kind().name().toLowerCase() + "_" + change.id(), old);
                    }
                }
            }
        }
        done++;

        // Interfaces: the editor's, which are the cache's with the project's changes.
        if (!summary.interfaces().isEmpty()) {
            progress.step("Writing " + summary.interfaces().size() + " interfaces", done, total);
            JagArchive archive = JagArchive.read(CacheAssets.read(archives, CacheAssets.INTERFACE_ARCHIVE));
            byte[] data;
            synchronized (Interfaces.LOCK) {
                data = InterfaceCodec.encodeAll();
            }
            archive.put("data", data);
            CacheAssets.writeArchive(archives, CacheAssets.INTERFACE_ARCHIVE, archive.write());
            done++;
        }

        // Sprites: all the changes to the media archive, then one write.
        int approximated = 0;
        if (sprites) {
            progress.step("Writing sprites", done, total);
            JagArchive archive = JagArchive.read(CacheAssets.read(archives, CacheAssets.MEDIA_ARCHIVE));
            MediaArchive media = MediaArchive.decode(archive);
            approximated = project.applySprites(media, archive);
            media.encodeInto(archive);
            CacheAssets.writeArchive(archives, CacheAssets.MEDIA_ARCHIVE, archive.write());
            done++;
        }

        // Models, songs and maps, one by one, then the version list.
        for (CacheChange change : fileChanges) {
            progress.step(change.label(), done, total);
            StoreFiles.Store store = store(change);
            FileStore files = stores[store.index];
            switch (change.action()) {
                case ADD -> StoreFiles.add(files, versionlist, store, project.payload(change));
                case REPLACE -> StoreFiles.replace(files, versionlist, store, change.id(), project.payload(change));
                case REMOVE -> StoreFiles.remove(files, versionlist, store, change.id());
            }
            done++;
        }
        if (versionlist != null) {
            progress.step("Writing the version list", done, total);
            CacheAssets.writeArchive(archives, CacheAssets.VERSIONLIST_ARCHIVE, versionlist.write());
            done++;
        }

        progress.step("Done", done, total);
        Baseline.capture();
        int written = summary.interfaces().size() + summary.changes().size();
        project.applied();
        progress.step("Done", total, total);
        return new Result(written, !fileChanges.isEmpty(), approximated);
    }

    /** The store a change's file is in. */
    static StoreFiles.Store store(CacheChange change) {
        return switch (change.kind()) {
            case MODEL -> StoreFiles.Store.MODELS;
            case SONG -> StoreFiles.Store.SONGS;
            case MAP -> StoreFiles.Store.MAPS;
            case SPRITE -> throw new IllegalArgumentException("Sprites are in the media archive");
        };
    }

}
