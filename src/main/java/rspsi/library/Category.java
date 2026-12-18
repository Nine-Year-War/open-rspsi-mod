package rspsi.library;

/** The kinds of thing in the cache the Library lists, in the order it lists them. */
public enum Category {

    INTERFACES("Interfaces"),
    SPRITES("Sprites"),
    FONTS("Fonts"),
    ITEMS("Items"),
    NPCS("NPCs"),
    OBJECTS("Objects"),
    ANIMATIONS("Animations"),
    GRAPHICS("Graphics"),
    MODELS("Models"),
    TEXTURES("Textures"),
    VARPS("Varps"),
    VARBITS("Varbits"),
    FLOORS("Floors"),
    IDENTITY_KITS("Identity Kits"),
    SONGS("Songs"),
    SOUND_EFFECTS("Sound Effects"),
    MAPS("Maps");

    /** The name shown. */
    public final String label;

    Category(String label) {
        this.label = label;
    }

    /** The singular, for headings ("Item 4151"). */
    public String singular() {
        return switch (this) {
            case INTERFACES -> "Interface";
            case SPRITES -> "Sprite";
            case FONTS -> "Font";
            case ITEMS -> "Item";
            case NPCS -> "NPC";
            case OBJECTS -> "Object";
            case ANIMATIONS -> "Animation";
            case GRAPHICS -> "Graphic";
            case MODELS -> "Model";
            case TEXTURES -> "Texture";
            case VARPS -> "Varp";
            case VARBITS -> "Varbit";
            case FLOORS -> "Floor";
            case IDENTITY_KITS -> "Identity Kit";
            case SONGS -> "Song";
            case SOUND_EFFECTS -> "Sound Effect";
            case MAPS -> "Map";
        };
    }

    /** Whether it is shown as a grid of pictures rather than a list. */
    public boolean isGrid() {
        return (this == SPRITES) || (this == TEXTURES);
    }

    /** Whether it has a 3D model to preview. */
    public boolean hasModel() {
        return (this == ITEMS) || (this == NPCS) || (this == OBJECTS) || (this == GRAPHICS) || (this == MODELS)
            || (this == IDENTITY_KITS);
    }

    @Override
    public String toString() {
        return label;
    }

}
