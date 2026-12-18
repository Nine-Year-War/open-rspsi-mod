package rspsi.cache;

import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

/**
 * Changing the sprites of a media archive in memory ({@link MediaArchive}): adding a picture as a
 * group's next sprite (or a new group's first), replacing a sprite with a picture, and removing
 * one. A picture's transparent edges are trimmed (they become the sprite's offset), and its
 * colours join the group's palette; any it has no room for are drawn with the nearest it has.
 * A Project uses these to draw its sprite changes before they are applied, and to apply them.
 */
public final class Sprites {

    /** The most colours a sprite group can have (its palette size is a byte, and index 0 is transparent). */
    public static final int MAX_COLOURS = 254;

    private Sprites() {
    }

    /** How a picture was made into a sprite: where it went, and how many colours had to be approximated. */
    public record AddedSprite(String group, int index, int approximated, boolean newGroup) {
    }

    /**
     * Adds a picture to a media archive (in memory) as the next sprite of a group, made if there
     * is none by that name. Transparent edges are trimmed (they become the sprite's offset).
     * Colours the group's palette has no room for are drawn with the nearest it has.
     */
    public static AddedSprite addSprite(MediaArchive media, JagArchive archive, String group, BufferedImage picture) {
        if (!group.matches("[a-z0-9_]+")) {
            throw new IllegalArgumentException("A sprite group's name is lower-case letters, digits and _ only");
        }
        MediaArchive.Group target = media.group(group);
        boolean made = target == null;
        if (made) {
            if (archive.get(group + ".dat") != null) {
                throw new IllegalArgumentException("The media archive has an entry called " + group + ".dat that is not a sprite group");
            }
            target = new MediaArchive.Group();
            target.hash = JagArchive.hash(group + ".dat");
            target.name = group;
            target.palette = new int[1];
            target.indexOffset = Integer.MAX_VALUE; // after the others in index.dat
            media.groups().add(target);
        }
        int[] approximated = new int[1];
        MediaArchive.Sprite sprite = sprite(picture, target, approximated);
        target.fullWidth = Math.max(target.fullWidth, picture.getWidth());
        target.fullHeight = Math.max(target.fullHeight, picture.getHeight());
        target.sprites.add(sprite);
        return new AddedSprite(group, target.sprites.size() - 1, approximated[0], made);
    }

    /** Replaces a sprite of a group (in memory) with a picture; returns how many pixels were approximated. */
    public static int replaceSprite(MediaArchive media, int groupHash, int index, BufferedImage picture) {
        MediaArchive.Group group = group(media, groupHash);
        if ((index < 0) || (index >= group.sprites.size())) {
            throw new IllegalArgumentException("No sprite " + index + " in the group");
        }
        int[] approximated = new int[1];
        MediaArchive.Sprite sprite = sprite(picture, group, approximated);
        group.fullWidth = Math.max(group.fullWidth, picture.getWidth());
        group.fullHeight = Math.max(group.fullHeight, picture.getHeight());
        group.sprites.set(index, sprite);
        return approximated[0];
    }

    /**
     * Removes a sprite from its group (in memory; the sprites after it move down an index), or the
     * whole group if it was the last.
     */
    public static void removeSprite(MediaArchive media, int groupHash, int index) {
        MediaArchive.Group group = group(media, groupHash);
        if ((index < 0) || (index >= group.sprites.size())) {
            throw new IllegalArgumentException("No sprite " + index + " in the group");
        }
        group.sprites.remove(index);
        if (group.sprites.isEmpty()) {
            media.groups().remove(group);
        }
    }

    private static MediaArchive.Group group(MediaArchive media, int hash) {
        return media.groups().stream().filter(g -> g.hash == hash).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("No such sprite group"));
    }

    /** A picture as a sprite of a group: trimmed, its colours in (or added to) the group's palette. */
    static MediaArchive.Sprite sprite(BufferedImage picture, MediaArchive.Group group, int[] approximated) {
        int minX = picture.getWidth();
        int minY = picture.getHeight();
        int maxX = -1;
        int maxY = -1;
        for (int y = 0; y < picture.getHeight(); y++) {
            for (int x = 0; x < picture.getWidth(); x++) {
                if (opaque(picture.getRGB(x, y))) {
                    minX = Math.min(minX, x);
                    minY = Math.min(minY, y);
                    maxX = Math.max(maxX, x);
                    maxY = Math.max(maxY, y);
                }
            }
        }
        if (maxX < 0) {
            throw new IllegalArgumentException("The picture is completely transparent");
        }
        if ((minX > 255) || (minY > 255)) {
            throw new IllegalArgumentException("The picture has more than 255 transparent pixels before its first visible one");
        }
        MediaArchive.Sprite sprite = new MediaArchive.Sprite();
        sprite.cropX = minX;
        sprite.cropY = minY;
        sprite.width = (maxX - minX) + 1;
        sprite.height = (maxY - minY) + 1;
        sprite.layout = 0;
        sprite.pixels = new byte[sprite.width * sprite.height];

        Map<Integer, Integer> indexes = new HashMap<>();
        for (int i = 1; i < group.palette.length; i++) {
            indexes.putIfAbsent(colour(group.palette[i]), i);
        }
        int[] palette = java.util.Arrays.copyOf(group.palette, MAX_COLOURS + 1);
        int size = group.palette.length;
        for (int y = 0; y < sprite.height; y++) {
            for (int x = 0; x < sprite.width; x++) {
                int argb = picture.getRGB(minX + x, minY + y);
                if (!opaque(argb)) {
                    continue; // index 0: transparent
                }
                int rgb = colour(argb);
                Integer index = indexes.get(rgb);
                if ((index == null) && (size <= MAX_COLOURS)) {
                    index = size++;
                    palette[index] = rgb;
                    indexes.put(rgb, index);
                } else if (index == null) {
                    index = nearest(palette, size, rgb);
                    approximated[0]++;
                }
                sprite.pixels[x + (y * sprite.width)] = (byte) (int) index;
            }
        }
        group.palette = java.util.Arrays.copyOf(palette, size);
        return sprite;
    }

    private static boolean opaque(int argb) {
        return (argb >>> 24) >= 128;
    }

    /** A colour as the palette stores it: black is 1, since 0 would read as transparent. */
    private static int colour(int argb) {
        int rgb = argb & 0xffffff;
        return (rgb == 0) ? 1 : rgb;
    }

    private static int nearest(int[] palette, int size, int rgb) {
        int best = 1;
        long bestDistance = Long.MAX_VALUE;
        for (int i = 1; i < size; i++) {
            int dr = ((palette[i] >> 16) & 0xff) - ((rgb >> 16) & 0xff);
            int dg = ((palette[i] >> 8) & 0xff) - ((rgb >> 8) & 0xff);
            int db = (palette[i] & 0xff) - (rgb & 0xff);
            long distance = ((long) dr * dr) + ((long) dg * dg) + ((long) db * db);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = i;
            }
        }
        return best;
    }

}
