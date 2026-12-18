package rspsi.cache;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import client.Buffer;

/**
 * The sprites in a media archive (media.jag), decoded so they can be listed, previewed, and
 * changed and written back.
 *
 * <p>A sprite group is an entry named "name.dat": two bytes giving where its section of
 * "index.dat" starts, then each sprite's pixels as indexes into the group's palette. Its section
 * of index.dat holds the group's full size and palette (index 0 is transparent), then for each
 * sprite its offset in the full size, its size, and whether its pixels go by rows (0) or columns
 * (1). Groups do not record how many sprites they have: there are as many as fit in the entry.
 */
public final class MediaArchive {

    /** The name of the shared index entry. */
    public static final String INDEX = "index.dat";

    /** One sprite: where it sits in its group's full size, its size, and its pixels' palette indexes, by rows. */
    public static final class Sprite {
        public int cropX;
        public int cropY;
        public int width;
        public int height;
        /** How the pixels are stored: 0 by rows, 1 by columns. */
        public int layout;
        /** Palette indexes, row by row (whatever the layout), 0 for transparent. */
        public byte[] pixels;
    }

    /** One group of sprites sharing a full size and a palette. */
    public static final class Group {
        /** The hash of the group's entry name ("name.dat"). */
        public int hash;
        /** Its name, if known (names are stored only as hashes), else null. */
        public String name;
        public int fullWidth;
        public int fullHeight;
        /** The colours, as stored (index 0 is transparent and not stored). */
        public int[] palette;
        public final List<Sprite> sprites = new ArrayList<>();
        /** Where its section of index.dat was, to keep the original order when writing. */
        int indexOffset;
        /** Any bytes in its entry after the last whole sprite (kept as they were). */
        byte[] trailing = new byte[0];

        /** The name to show: the name, or the hash for an unknown one. */
        public String label() {
            return (name != null) ? name : "#" + Integer.toHexString(hash);
        }
    }

    private final List<Group> groups = new ArrayList<>();
    /** Bytes of index.dat no group's section covers, kept at its end. */
    private byte[] indexTrailing = new byte[0];

    private MediaArchive() {
    }

    /** The groups, in their original order. */
    public List<Group> groups() {
        return groups;
    }

    /** The group whose entry is "name.dat", or null. */
    public Group group(String name) {
        int hash = JagArchive.hash(name + ".dat");
        for (Group group : groups) {
            if (group.hash == hash) {
                return group;
            }
        }
        return null;
    }

    /** Decodes every sprite group in an archive; entries that are not sprite groups are left out. */
    public static MediaArchive decode(JagArchive archive) {
        MediaArchive media = new MediaArchive();
        byte[] index = archive.get(INDEX);
        if (index == null) {
            return media;
        }
        int indexHash = JagArchive.hash(INDEX);
        int covered = 0;
        for (JagArchive.Entry entry : archive.entries()) {
            if (entry.hash() == indexHash) {
                continue;
            }
            Group group = decodeGroup(entry, index);
            if (group != null) {
                media.groups.add(group);
                covered = Math.max(covered, sectionEnd(group));
            }
        }
        media.indexTrailing = java.util.Arrays.copyOfRange(index, Math.min(covered, index.length), index.length);
        return media;
    }

    private static Group decodeGroup(JagArchive.Entry entry, byte[] index) {
        byte[] data = entry.data();
        if (data.length < 2) {
            return null;
        }
        try {
            Buffer dat = new Buffer(data);
            Buffer idx = new Buffer(index);
            Group group = new Group();
            group.hash = entry.hash();
            group.indexOffset = dat.readU16();
            idx.position = group.indexOffset;
            group.fullWidth = idx.readU16();
            group.fullHeight = idx.readU16();
            int paletteSize = idx.readU8();
            if (paletteSize == 0) {
                return null;
            }
            group.palette = new int[paletteSize];
            for (int i = 1; i < paletteSize; i++) {
                group.palette[i] = idx.read24();
            }
            while (dat.position < data.length) {
                if ((idx.position + 7) > index.length) {
                    break;
                }
                int mark = idx.position;
                Sprite sprite = new Sprite();
                sprite.cropX = idx.readU8();
                sprite.cropY = idx.readU8();
                sprite.width = idx.readU16();
                sprite.height = idx.readU16();
                sprite.layout = idx.readU8();
                int length = sprite.width * sprite.height;
                if ((length == 0) || ((dat.position + length) > data.length) || (sprite.layout > 1)) {
                    idx.position = mark;
                    break;
                }
                sprite.pixels = new byte[length];
                if (sprite.layout == 0) {
                    System.arraycopy(data, dat.position, sprite.pixels, 0, length);
                } else {
                    int p = dat.position;
                    for (int x = 0; x < sprite.width; x++) {
                        for (int y = 0; y < sprite.height; y++) {
                            sprite.pixels[x + (y * sprite.width)] = data[p++];
                        }
                    }
                }
                dat.position += length;
                group.sprites.add(sprite);
            }
            if (group.sprites.isEmpty()) {
                return null;
            }
            group.trailing = java.util.Arrays.copyOfRange(data, dat.position, data.length);
            return group;
        } catch (RuntimeException e) {
            return null; // not a sprite group
        }
    }

    private static int sectionEnd(Group group) {
        return group.indexOffset + sectionSize(group);
    }

    private static int sectionSize(Group group) {
        return 4 + 1 + ((group.palette.length - 1) * 3) + (group.sprites.size() * 7);
    }

    /**
     * Writes every group back into the archive: a new index.dat, and each group's entry. Groups
     * keep the order their sections had, so an unchanged archive is written exactly as it was.
     * Groups removed from {@link #groups()} have their entries removed.
     */
    public void encodeInto(JagArchive archive) throws IOException {
        List<Group> order = new ArrayList<>(groups);
        order.sort(Comparator.comparingInt(group -> group.indexOffset));
        int size = indexTrailing.length;
        for (Group group : order) {
            size += sectionSize(group);
        }
        Buffer idx = new Buffer(new byte[size]);
        for (Group group : order) {
            group.indexOffset = idx.position;
            idx.write16(group.fullWidth);
            idx.write16(group.fullHeight);
            idx.write8(group.palette.length);
            for (int i = 1; i < group.palette.length; i++) {
                idx.write24(group.palette[i]);
            }
            for (Sprite sprite : group.sprites) {
                idx.write8(sprite.cropX);
                idx.write8(sprite.cropY);
                idx.write16(sprite.width);
                idx.write16(sprite.height);
                idx.write8(sprite.layout);
            }
        }
        idx.write(indexTrailing, 0, indexTrailing.length);

        // Groups no longer present lose their entries.
        int indexHash = JagArchive.hash(INDEX);
        for (JagArchive.Entry entry : List.copyOf(archive.entries())) {
            if ((entry.hash() != indexHash) && (groups.stream().noneMatch(group -> group.hash == entry.hash()))
                && isGroupEntry(entry, archive)) {
                archive.remove(entry.hash());
            }
        }
        archive.put(INDEX, idx.data);
        for (Group group : groups) {
            int length = 2 + group.trailing.length;
            for (Sprite sprite : group.sprites) {
                length += sprite.pixels.length;
            }
            Buffer dat = new Buffer(new byte[length]);
            dat.write16(group.indexOffset);
            for (Sprite sprite : group.sprites) {
                if (sprite.layout == 0) {
                    dat.write(sprite.pixels, 0, sprite.pixels.length);
                } else {
                    for (int x = 0; x < sprite.width; x++) {
                        for (int y = 0; y < sprite.height; y++) {
                            dat.write8(sprite.pixels[x + (y * sprite.width)]);
                        }
                    }
                }
            }
            dat.write(group.trailing, 0, group.trailing.length);
            archive.put(group.hash, dat.data);
        }
    }

    /** Whether an archive entry was a sprite group (when this archive was decoded, before changes). */
    private boolean isGroupEntry(JagArchive.Entry entry, JagArchive archive) {
        byte[] index = archive.get(INDEX);
        return (index != null) && (decodeGroup(entry, index) != null);
    }

    /** A sprite as an image, transparent where the palette index is 0. */
    public static BufferedImage image(Group group, Sprite sprite) {
        BufferedImage image = new BufferedImage(Math.max(1, sprite.width), Math.max(1, sprite.height), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < sprite.height; y++) {
            for (int x = 0; x < sprite.width; x++) {
                int index = sprite.pixels[x + (y * sprite.width)] & 0xff;
                if ((index != 0) && (index < group.palette.length)) {
                    int rgb = (group.palette[index] == 0) ? 1 : group.palette[index]; // as the client reads it
                    image.setRGB(x, y, 0xff000000 | rgb);
                }
            }
        }
        return image;
    }

}
