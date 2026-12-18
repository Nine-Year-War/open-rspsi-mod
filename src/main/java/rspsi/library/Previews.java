package rspsi.library;

import java.awt.image.BufferedImage;
import java.util.concurrent.CompletableFuture;

import client.BitmapFont;
import client.Draw2D;
import client.Draw3D;
import client.Game;
import client.IdkType;
import client.Image24;
import client.LocType;
import client.Model;
import client.NPCType;
import client.ObjType;
import client.SpotAnimType;
import rspsi.Media;

/**
 * Pictures drawn with the game client's own renderers: models (turnable), item icons and font
 * samples. Drawing happens on the game thread (see {@link GameThread}), into an image of its own,
 * with the renderers' state put back afterwards.
 */
public final class Previews {

    /** How a model is looked at: zoom (distance; 0 to fit it), pitch and yaw (of 2048 for a whole turn). */
    public record View(int zoom, int pitch, int yaw) {

        public static final View DEFAULT = new View(0, 128, 0);
    }

    /** The background of model previews. */
    public static final int BACKGROUND = 0x2b2b2b;

    /** How many frames to wait for a model being read from the cache. */
    private static final int LOAD_FRAMES = 250;

    private Previews() {
    }

    /**
     * A model (of a model, item, NPC, object, graphic or identity kit) drawn {@code width} x
     * {@code height}, or null if it has none or it could not be read. The future gives the image
     * and the zoom used (useful when the view asked to fit it).
     */
    public static CompletableFuture<Drawn> model(Asset asset, int width, int height, View view) {
        return GameThread.submitRetrying(() -> {
            Model model = model(asset);
            if (model == null) {
                return null; // still loading, or none: try again next frame
            }
            return draw(model, width, height, view);
        }, LOAD_FRAMES);
    }

    /** A drawn model, and the zoom it was drawn at. */
    public record Drawn(BufferedImage image, int zoom) {
    }

    /** The model to show for an asset, lit, or null if it is not ready (or there is none). */
    private static Model model(Asset asset) {
        int id = asset.id();
        boolean members = Game.members;
        Game.members = true;
        try {
            Model model = switch (asset.category()) {
                case MODELS -> Model.tryGet(id);
                case ITEMS -> ObjType.get(id).getModel(1);
                case NPCS -> NPCType.get(id).getSequencedModel(-1, -1, null);
                case OBJECTS -> {
                    LocType loc = LocType.get(id);
                    int kind = ((loc.modelKinds != null) && (loc.modelKinds.length > 0)) ? loc.modelKinds[0] : 10;
                    yield loc.getModel(kind, -1, 0);
                }
                case GRAPHICS -> (SpotAnimType.instances[id] == null) ? null : SpotAnimType.instances[id].getModel();
                case IDENTITY_KITS -> (IdkType.instances[id] == null) ? null : IdkType.instances[id].getModel();
                default -> null;
            };
            if (model == null) {
                return null;
            }
            // A copy of our own (the client caches and reuses its models). A lit one keeps its
            // lighting and gets its own heights (the preview only moves it up or down); an unlit
            // one (straight from the cache) gets its own vertices and is lit as the client lights
            // interface models.
            if (model.faceColorA != null) {
                return new Model(true, false, model);
            }
            Model copy = new Model(true, true, false, model);
            copy.calculateNormals(64, 768, -50, -10, -50, true);
            return copy;
        } finally {
            Game.members = members;
        }
    }

    /** Draws a model centred in a new image (on the game thread). */
    private static Drawn draw(Model model, int width, int height, View view) {
        model.calculateBoundsCylinder();
        int centreY = (model.maxY - model.minY) / 2;
        model.translate(0, -centreY, 0);
        model.calculateBoundsCylinder();
        int zoom = view.zoom();
        if (zoom <= 0) {
            // Fit: the model's furthest point a little inside the smaller side.
            int extent = Math.max(model.radius, Math.max(model.maxY, model.minY));
            zoom = Math.max(64, (extent * 512 * 5) / (2 * Math.max(16, Math.min(width, height))));
        }
        int[] pixels = new int[width * height];
        java.util.Arrays.fill(pixels, BACKGROUND);
        int pitch = Math.floorMod(view.pitch(), 2048);
        int yaw = Math.floorMod(view.yaw(), 2048);

        State state = State.save();
        try {
            Draw3D.jagged = false;
            Draw2D.bind(pixels, width, height);
            Draw3D.init2D();
            Draw3D.centerX = width / 2;
            Draw3D.centerY = height / 2;
            int eyeY = (Draw3D.sin[pitch] * zoom) >> 16;
            int eyeZ = (Draw3D.cos[pitch] * zoom) >> 16;
            model.drawSimple(0, yaw, 0, pitch, 0, eyeY, eyeZ);
        } finally {
            state.restore();
        }
        return new Drawn(toImage(pixels, width, height, false), zoom);
    }

    /** An item's inventory icon (32 x 32, transparent round it), or null if it cannot be drawn yet. */
    public static CompletableFuture<BufferedImage> itemIcon(int id) {
        return GameThread.submitRetrying(() -> {
            boolean members = Game.members;
            Game.members = true;
            try {
                Image24 icon = ObjType.getIcon(id, 1, 0);
                return (icon == null) ? null : toImage(icon.pixels, icon.width, icon.height, true);
            } finally {
                Game.members = members;
            }
        }, LOAD_FRAMES);
    }

    /** A line of text in one of the interface fonts, in yellow on dark, as interfaces often have it. */
    public static CompletableFuture<BufferedImage> fontSample(int fontID, String text, int width, int height) {
        return GameThread.submit(() -> {
            BitmapFont font = Media.fonts[fontID];
            int[] pixels = new int[width * height];
            java.util.Arrays.fill(pixels, BACKGROUND);
            State state = State.save();
            try {
                Draw2D.bind(pixels, width, height);
                font.drawStringTaggable(text, 6, (height / 2) + (font.height / 3), 0xffff00, true);
            } finally {
                state.restore();
            }
            return toImage(pixels, width, height, false);
        });
    }

    private static BufferedImage toImage(int[] pixels, int width, int height, boolean transparentBlack) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < pixels.length; i++) {
            int rgb = pixels[i];
            image.setRGB(i % width, i / width, (transparentBlack && (rgb == 0)) ? 0 : (0xff000000 | rgb));
        }
        return image;
    }

    /** The 2D and 3D renderers' state, to put back after drawing elsewhere. */
    private record State(int centerX, int centerY, int[] lineOffset, int[] pixels, int width, int height,
                         int left, int right, int top, int bottom, boolean jagged) {

        static State save() {
            return new State(Draw3D.centerX, Draw3D.centerY, Draw3D.lineOffset, Draw2D.pixels, Draw2D.width, Draw2D.height,
                Draw2D.left, Draw2D.right, Draw2D.top, Draw2D.bottom, Draw3D.jagged);
        }

        void restore() {
            Draw2D.bind(pixels, width, height);
            Draw2D.setBounds(left, top, right, bottom);
            Draw3D.centerX = centerX;
            Draw3D.centerY = centerY;
            Draw3D.lineOffset = lineOffset;
            Draw3D.jagged = jagged;
        }
    }

}
