package rspsi.library;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.IntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import client.Draw3D;
import client.FloType;
import client.Game;
import client.IdkType;
import client.IfType;
import client.Image8;
import client.LocType;
import client.NPCType;
import client.ObjType;
import client.OnDemand;
import client.SeqType;
import client.SoundTrack;
import client.SpotAnimType;
import client.VarbitType;
import client.VarpType;
import rspsi.Document;
import rspsi.Editor;
import rspsi.Interfaces;
import rspsi.Log;
import rspsi.Media;
import rspsi.cache.JagArchive;
import rspsi.cache.MediaArchive;

/**
 * The Library's index of everything in the cache, by category, and searching it.
 *
 * <p>Each category is indexed once, when first asked for (definitions on the game thread, see
 * {@link GameThread}), and again after {@link #refresh}. Interfaces are listed as the editor
 * has them (including unsaved edits and new ones); everything else as it is in the cache.
 */
public final class Library {

    /** Where the Library reads the cache from: the editor's own client, unless a test sets another. */
    public interface Source {
        /** An archive of the cache's first store ("media" is 4), or null. */
        byte[] archive(int id);

        /** The client's on-demand index (model, song and map counts). */
        OnDemand ondemand();
    }

    /** The editor's client. */
    public static volatile Source source = new Source() {
        @Override
        public byte[] archive(int id) {
            return ((Editor.workspace == null) || (Editor.workspace.filestores[0] == null)) ? null
                : Editor.workspace.filestores[0].read(id);
        }

        @Override
        public OnDemand ondemand() {
            return (Editor.workspace == null) ? null : Editor.workspace.ondemand;
        }
    };

    /** An indexed asset, with the text searching matches against. */
    private record Entry(Asset asset, String haystack) {
    }

    /** The cache's archive of sprites (media.jag). */
    public static final int MEDIA_ARCHIVE = 4;

    /** The fonts, by font ID. */
    public static final String[] FONT_NAMES = {"p11_full", "p12_full", "b12_full", "q8_full"};

    /**
     * Names sprite groups may have (the archive stores only their hashes): those the client
     * draws with, and others common in 317-era caches. Names interfaces use are added to these.
     */
    private static final String[] KNOWN_SPRITE_NAMES = {
        "backbase1", "backbase2", "backhmid1", "backhmid2", "backleft1", "backleft2", "backright1", "backright2",
        "backtop1", "backvmid1", "backvmid2", "backvmid3", "chatback", "compass", "cross", "headicons",
        "hitmarks", "invback", "mapback", "mapdots", "mapedge", "mapfunction", "mapmarker", "mapscene", "mod_icons",
        "redstone1", "redstone2", "redstone3", "scrollbar", "sideicons", "steelborder", "steelborder2",
        "miscgraphics", "miscgraphics2", "miscgraphics3", "combatboxes", "combaticons", "combaticons2",
        "combaticons3", "magicon", "magicoff", "magicon2", "magicoff2", "prayeron", "prayeroff", "staticons",
        "staticons2", "button_brown", "button_red", "button_brown_big", "tradebacking", "wornicons", "keys",
        "leftarrow", "rightarrow", "leftarrow_small", "rightarrow_small", "headicons_pk", "headicons_prayer",
        "headicons_hint", "overlay_multiway", "overlay_duel", "number_button", "clanchat", "emotes",
        "options_icons", "optionsicons", "sworddecor", "prayerglow", "tex_brown", "tex_red", "chest", "coins",
        "smithing", "fletching", "stoneborder", "titlebox", "titlebutton", "runes", "logo", "scrollbar_v2",
        "gnomeball_buttons", "duel_icons", "pen", "letter", "barrows", "slayer", "spell_icons",
    };

    private static final Map<Category, CompletableFuture<List<Entry>>> index = new EnumMap<>(Category.class);
    private static volatile MediaArchive media;
    /**
     * The media archive with the open project's sprite changes made, to list and draw instead of
     * the cache's own, or null when the project changes no sprites.
     */
    public static volatile byte[] mediaOverlay;

    private Library() {
    }

    /** Forgets what is indexed (all of it, or one category), so it is read again. */
    public static synchronized void refresh(Category category) {
        if (category == null) {
            index.clear();
            media = null;
        } else {
            index.remove(category);
            if (category == Category.SPRITES) {
                media = null;
            }
        }
    }

    /** Everything in a category, in ID order. */
    public static CompletableFuture<List<Asset>> assets(Category category) {
        return entries(category).thenApply(entries -> entries.stream().map(Entry::asset).toList());
    }

    /** What in a category matches a search (see {@link #matches}); everything for an empty one. */
    public static CompletableFuture<List<Asset>> search(Category category, String query) {
        Query q = Query.parse(query);
        return entries(category).thenApply(entries -> {
            List<Asset> found = new ArrayList<>();
            for (Entry entry : entries) {
                if (q.matches(entry.asset(), entry.haystack())) {
                    found.add(entry.asset());
                }
            }
            return found;
        });
    }

    /** What matches a search in every category, category by category. */
    public static CompletableFuture<List<Asset>> searchAll(String query) {
        List<CompletableFuture<List<Asset>>> parts = new ArrayList<>();
        for (Category category : Category.values()) {
            parts.add(search(category, query));
        }
        return CompletableFuture.allOf(parts.toArray(new CompletableFuture[0])).thenApply(done -> {
            List<Asset> all = new ArrayList<>();
            parts.forEach(part -> all.addAll(part.join()));
            return all;
        });
    }

    private static synchronized CompletableFuture<List<Entry>> entries(Category category) {
        return index.computeIfAbsent(category, Library::build);
    }

    /* Searching */

    /**
     * A search: an ID ("5292"), a range of IDs ("5290-5300"), or text, which matches names,
     * descriptions and (for interfaces) the text inside them, ignoring case.
     */
    record Query(String text, int from, int to) {

        private static final Pattern RANGE = Pattern.compile("^(\\d+)\\s*-\\s*(\\d+)$");

        static Query parse(String query) {
            String text = (query == null) ? "" : query.trim().toLowerCase(Locale.ROOT);
            Matcher range = RANGE.matcher(text);
            if (range.matches()) {
                int a = Integer.parseInt(range.group(1));
                int b = Integer.parseInt(range.group(2));
                return new Query(null, Math.min(a, b), Math.max(a, b));
            }
            return new Query(text, -1, -1);
        }

        boolean matches(Asset asset, String haystack) {
            if (text == null) {
                return (asset.id() >= from) && (asset.id() <= to);
            }
            if (text.isEmpty()) {
                return true;
            }
            if (text.chars().allMatch(Character::isDigit) && (Integer.toString(asset.id()).equals(text))) {
                return true;
            }
            return haystack.contains(text);
        }
    }

    private static String haystack(Asset asset, String extra) {
        return (asset.id() + " " + asset.name() + " " + asset.summary() + " " + ((asset.group() == null) ? "" : asset.group())
            + " " + ((extra == null) ? "" : extra)).toLowerCase(Locale.ROOT);
    }

    private static Entry entry(Category category, int id, String name, String summary) {
        Asset asset = new Asset(category, id, null, (name == null) ? "" : name, summary);
        return new Entry(asset, haystack(asset, null));
    }

    /* Indexing */

    private static CompletableFuture<List<Entry>> build(Category category) {
        return switch (category) {
            // The client's shared definition readers: on the game thread.
            case ITEMS, NPCS, OBJECTS -> GameThread.submit(() -> indexDefinitions(category));
            default -> CompletableFuture.supplyAsync(() -> {
                try {
                    return index(category);
                } catch (RuntimeException e) {
                    Log.error("Could not index " + category.label, e);
                    return List.of();
                }
            });
        };
    }

    private static List<Entry> index(Category category) {
        List<Entry> entries = new ArrayList<>();
        switch (category) {
            case INTERFACES -> indexInterfaces(entries);
            case SPRITES -> {
                MediaArchive archive = media();
                if (archive != null) {
                    for (MediaArchive.Group group : sortedGroups(archive)) {
                        for (int i = 0; i < group.sprites.size(); i++) {
                            MediaArchive.Sprite sprite = group.sprites.get(i);
                            Asset asset = new Asset(Category.SPRITES, i, group.label(), group.label() + "," + i,
                                sprite.width + " x " + sprite.height + ((group.fullWidth != sprite.width) || (group.fullHeight != sprite.height)
                                    ? " (in " + group.fullWidth + " x " + group.fullHeight + ")" : ""));
                            entries.add(new Entry(asset, haystack(asset, null)));
                        }
                    }
                }
            }
            case FONTS -> {
                for (int id = 0; id < FONT_NAMES.length; id++) {
                    int height = ((Media.fonts != null) && (Media.fonts[id] != null)) ? Media.fonts[id].height : 0;
                    entries.add(entry(category, id, FONT_NAMES[id], "height " + height));
                }
            }
            case ANIMATIONS -> each(entries, category, (SeqType.instances == null) ? 0 : SeqType.instances.length, id -> {
                SeqType seq = SeqType.instances[id];
                return (seq == null) ? null : new String[]{"", seq.frameCount + " frames"};
            });
            case GRAPHICS -> each(entries, category, (SpotAnimType.instances == null) ? 0 : SpotAnimType.instances.length, id -> {
                SpotAnimType spot = SpotAnimType.instances[id];
                return (spot == null) ? null : new String[]{"", "model " + spot.modelID + ((spot.seq == null) ? "" : ", animated")};
            });
            case MODELS -> {
                OnDemand ondemand = source.ondemand();
                int count = (ondemand == null) ? 0 : ondemand.getFileCount(0);
                for (int id = 0; id < count; id++) {
                    entries.add(entry(category, id, "", ""));
                }
            }
            case TEXTURES -> each(entries, category, Draw3D.textures.length, id -> {
                Image8 texture = Draw3D.textures[id];
                return (texture == null) ? null : new String[]{"", texture.width + " x " + texture.height};
            });
            case VARPS -> each(entries, category, (VarpType.instances == null) ? 0 : VarpType.instances.length, id -> {
                VarpType varp = VarpType.instances[id];
                return (varp == null) ? null : new String[]{"", (varp.type == 0) ? "" : "type " + varp.type};
            });
            case VARBITS -> each(entries, category, (VarbitType.instances == null) ? 0 : VarbitType.instances.length, id -> {
                VarbitType varbit = VarbitType.instances[id];
                return (varbit == null) ? null : new String[]{"", "varp " + varbit.varp + ", bits " + varbit.lsb + "-" + varbit.msb};
            });
            case FLOORS -> each(entries, category, (FloType.instances == null) ? 0 : FloType.instances.length, id -> {
                FloType floor = FloType.instances[id];
                return (floor == null) ? null : new String[]{"", String.format("#%06x", floor.rgb & 0xffffff)};
            });
            case IDENTITY_KITS -> each(entries, category, (IdkType.instances == null) ? 0 : IdkType.instances.length, id -> {
                IdkType kit = IdkType.instances[id];
                return (kit == null) ? null : new String[]{"", bodyPart(kit.type) + (kit.selectable ? ", selectable" : "")};
            });
            case SONGS -> {
                OnDemand ondemand = source.ondemand();
                int count = (ondemand == null) ? 0 : ondemand.getFileCount(2);
                for (int id = 0; id < count; id++) {
                    entries.add(entry(category, id, "", ""));
                }
            }
            case SOUND_EFFECTS -> each(entries, category, SoundTrack.tracks.length, id -> (SoundTrack.tracks[id] == null) ? null : new String[]{"", ""});
            case MAPS -> {
                OnDemand ondemand = source.ondemand();
                if ((ondemand != null) && (ondemand.mapIndex != null)) {
                    for (int i = 0; i < ondemand.mapIndex.length; i++) {
                        int region = ondemand.mapIndex[i];
                        entries.add(entry(category, region, "Region " + (region >> 8) + ", " + (region & 0xff),
                            "terrain file " + ondemand.mapLandFile[i] + ", objects file " + ondemand.mapLocFile[i]
                                + ((ondemand.mapPrefetched[i] == 1) ? ", members" : "")));
                    }
                }
            }
            default -> {
            }
        }
        return entries;
    }

    private static void each(List<Entry> entries, Category category, int count, IntFunction<String[]> describe) {
        for (int id = 0; id < count; id++) {
            String[] nameAndSummary = describe.apply(id);
            if (nameAndSummary != null) {
                entries.add(entry(category, id, nameAndSummary[0], nameAndSummary[1]));
            }
        }
    }

    /** An identity kit's body part. */
    static String bodyPart(int type) {
        String[] parts = {"male head", "male jaw", "male torso", "male arms", "male hands", "male legs", "male feet",
            "female head", "female jaw", "female torso", "female arms", "female hands", "female legs", "female feet"};
        return ((type >= 0) && (type < parts.length)) ? parts[type] : "part " + type;
    }

    /** Top-level interfaces as the editor has them: their title, size, and every text inside to search. */
    private static void indexInterfaces(List<Entry> entries) {
        IfType[] instances = IfType.instances;
        if (instances == null) {
            return;
        }
        for (int id = 0; id < instances.length; id++) {
            IfType iface = instances[id];
            if ((iface == null) || (iface.parentID != id)) {
                continue;
            }
            Set<Integer> seen = new LinkedHashSet<>();
            StringBuilder text = new StringBuilder();
            collect(iface, seen, text);
            String title = Document.titleOf(iface);
            Asset asset = new Asset(Category.INTERFACES, id, null, (title == null) ? "" : title,
                seen.size() + " components, " + iface.width + " x " + iface.height);
            entries.add(new Entry(asset, haystack(asset, text.toString())));
        }
    }

    private static void collect(IfType iface, Set<Integer> seen, StringBuilder text) {
        if ((iface == null) || !seen.add(iface.id)) {
            return;
        }
        for (String s : new String[]{iface.text, iface.activeText, iface.option, iface.tooltip, iface.imageName, iface.activeImageName}) {
            if ((s != null) && !s.isEmpty()) {
                text.append(s).append(' ');
            }
        }
        if ((iface.type == IfType.TYPE_PARENT) && (iface.childID != null)) {
            for (int child : iface.childID) {
                collect(Interfaces.get(child), seen, text);
            }
        }
    }

    /** Items, NPCs and objects, read with the client's shared readers (on the game thread). */
    private static List<Entry> indexDefinitions(Category category) {
        List<Entry> entries = new ArrayList<>();
        boolean members = Game.members;
        Game.members = true; // read members' items as they are, not as "Members Object"
        try {
            switch (category) {
                case ITEMS -> {
                    for (int id = 0; id < ObjType.count; id++) {
                        ObjType obj = ObjType.get(id);
                        List<String> facts = new ArrayList<>();
                        if (obj.certificateID != -1) {
                            facts.add("noted");
                        }
                        if (obj.members) {
                            facts.add("members");
                        }
                        if (obj.stackable) {
                            facts.add("stackable");
                        }
                        facts.add("value " + obj.cost);
                        entries.add(entry(category, id, obj.name, String.join(", ", facts)));
                    }
                }
                case NPCS -> {
                    for (int id = 0; id < NPCType.count; id++) {
                        NPCType npc = NPCType.get(id);
                        entries.add(entry(category, id, npc.name, ((npc.level > 0) ? "level " + npc.level + ", " : "")
                            + "size " + npc.size));
                    }
                }
                case OBJECTS -> {
                    for (int id = 0; id < LocType.count; id++) {
                        LocType loc = LocType.get(id);
                        entries.add(entry(category, id, loc.name, loc.sizeX + " x " + loc.sizeZ
                            + (loc.interactable ? ", interactive" : "")));
                    }
                }
                default -> {
                }
            }
        } finally {
            Game.members = members;
        }
        return entries;
    }

    /* Sprites */

    /** The cache's sprites, decoded (once), or null if the cache has no media archive. */
    public static MediaArchive media() {
        MediaArchive archive = media;
        if (archive != null) {
            return archive;
        }
        byte[] raw = (mediaOverlay != null) ? mediaOverlay : source.archive(MEDIA_ARCHIVE);
        if (raw == null) {
            return null;
        }
        try {
            archive = MediaArchive.decode(JagArchive.read(raw));
        } catch (IOException e) {
            Log.error("Could not read the media archive", e);
            return null;
        }
        nameGroups(archive);
        media = archive;
        return archive;
    }

    /**
     * Remembers a sprite group's name (the archive stores only its hash), as when the editor adds
     * a group: kept between runs, so the group keeps its name.
     */
    public static void learnSpriteName(String name) {
        Set<String> names = new LinkedHashSet<>(rspsi.Settings.spriteNames());
        if (names.add(name)) {
            rspsi.Settings.setSpriteNames(names);
        }
    }

    /** Gives sprite groups the names they are known by (from the list above, ones learnt, and from interfaces). */
    private static void nameGroups(MediaArchive archive) {
        Map<Integer, String> names = new HashMap<>();
        List<String> candidates = new ArrayList<>(List.of(KNOWN_SPRITE_NAMES));
        candidates.addAll(rspsi.Settings.spriteNames());
        IfType[] instances = IfType.instances;
        if (instances != null) {
            for (IfType iface : instances) {
                if (iface != null) {
                    candidates.add(iface.imageName);
                    candidates.add(iface.activeImageName);
                    if (iface.inventorySlotImageName != null) {
                        candidates.addAll(java.util.Arrays.asList(iface.inventorySlotImageName));
                    }
                }
            }
        }
        for (String name : candidates) {
            if ((name != null) && !name.isEmpty() && !name.startsWith(Media.CUSTOM_PREFIX)) {
                names.put(JagArchive.hash(name + ".dat"), name);
            }
        }
        for (MediaArchive.Group group : archive.groups()) {
            group.name = names.get(group.hash);
        }
    }

    /** Sprite groups by name (named ones first). */
    private static List<MediaArchive.Group> sortedGroups(MediaArchive archive) {
        List<MediaArchive.Group> groups = new ArrayList<>(archive.groups());
        groups.sort((a, b) -> {
            if ((a.name == null) != (b.name == null)) {
                return (a.name == null) ? 1 : -1;
            }
            return a.label().compareToIgnoreCase(b.label());
        });
        return groups;
    }

    /** A sprite asset's group, or null. */
    public static MediaArchive.Group group(Asset sprite) {
        MediaArchive archive = media();
        if ((archive == null) || (sprite.category() != Category.SPRITES)) {
            return null;
        }
        for (MediaArchive.Group group : archive.groups()) {
            if (group.label().equals(sprite.group())) {
                return group;
            }
        }
        return null;
    }

    /** A sprite asset's picture (transparent where it is), or null. */
    public static BufferedImage spriteImage(Asset sprite) {
        MediaArchive.Group group = group(sprite);
        if ((group == null) || (sprite.id() >= group.sprites.size())) {
            return null;
        }
        return MediaArchive.image(group, group.sprites.get(sprite.id()));
    }

    /** A texture's picture, or null if there is no such texture. */
    public static BufferedImage textureImage(int id) {
        if ((id < 0) || (id >= Draw3D.textures.length) || (Draw3D.textures[id] == null)) {
            return null;
        }
        Image8 texture = Draw3D.textures[id];
        BufferedImage image = new BufferedImage(texture.width, texture.height, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < (texture.width * texture.height); i++) {
            int index = texture.pixels[i] & 0xff;
            if ((index != 0) && (index < texture.palette.length)) {
                image.setRGB(i % texture.width, i / texture.width, 0xff000000 | texture.palette[index]);
            }
        }
        return image;
    }

}
