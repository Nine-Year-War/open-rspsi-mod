package rspsi;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import client.BitmapFont;
import client.FileArchive;
import client.IfType;
import client.Image24;

/**
 * The fonts and images interfaces are drawn with: the client's fonts, images from a media
 * archive, and custom PNG files.
 */
public final class Media {

    /** Marks an image name as a PNG in {@link #CUSTOM_IMAGE_DIR} rather than one in the media archive. */
    public static final String CUSTOM_PREFIX = "[custom]";
    /** Where custom images are, relative to the working directory. */
    public static final String CUSTOM_IMAGE_DIR = ".file_store/media/custom/";

    /** The interface fonts, by font ID. */
    public static BitmapFont[] fonts;
    /** The media archive images are read from: the cache's, or one chosen in Tools > Options. */
    public static FileArchive archive;
    /** The cache's own media archive. */
    private static FileArchive cacheArchive;

    private static final Map<String, Image24> customImages = new HashMap<>();

    private Media() {
    }

    /** Remembers the client's fonts and media archive. */
    public static void init(BitmapFont[] fonts, FileArchive archive) {
        Media.fonts = fonts;
        Media.archive = archive;
        Media.cacheArchive = archive;
    }

    /**
     * After the cache's media archive has been rewritten: draws with the new one (unless a
     * media.jag chosen in Tools > Options is in use), forgetting images read from the old one.
     */
    public static void cacheArchiveChanged(FileArchive changed) {
        boolean usingCache = archive == cacheArchive;
        cacheArchive = changed;
        if (usingCache) {
            archive = changed;
        }
        IfType.imageCache = null;
    }

    /** Uses the cache's media archive again. */
    public static void useCacheArchive() {
        archive = cacheArchive;
    }

    /** Uses the media archive in a media.jag file instead of the cache's. */
    public static void useArchive(Path file) throws IOException {
        archive = new FileArchive(Files.readAllBytes(file));
    }

    /** An image for an interface's image name and index: a custom PNG, or one from the media archive. */
    public static Image24 image(String name, int index) {
        if ((name == null) || (index == -1)) {
            return null;
        }
        return name.startsWith(CUSTOM_PREFIX) ? customImage(name) : archiveImage(name, index);
    }

    /** An image from the media archive, or null if it has no such image. */
    public static Image24 archiveImage(String name, int index) {
        return (archive == null) ? null : IfType.getImage(index, archive, name);
    }

    /** A PNG from {@link #CUSTOM_IMAGE_DIR}, named with or without {@link #CUSTOM_PREFIX}, or null. */
    public static Image24 customImage(String name) {
        String file = name.replace(CUSTOM_PREFIX, "");
        return customImages.computeIfAbsent(file, f -> loadImage(Path.of(CUSTOM_IMAGE_DIR, f + ".png")));
    }

    /** Reads a PNG, GIF or JPEG file into an image, or returns null if it cannot be read. */
    public static Image24 loadImage(Path file) {
        try {
            Image24 image = new Image24(Files.readAllBytes(file), Editor.workspace);
            return (image.pixels == null) ? null : image;
        } catch (IOException e) {
            Log.warn("Could not read image " + file, e);
            return null;
        }
    }

}
