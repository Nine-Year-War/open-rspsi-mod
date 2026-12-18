package rspsi.project;

/**
 * A change to the cache that a Project holds until it is applied: adding, replacing or removing a
 * sprite, a model, a song, or a map file. What it puts in the cache (a picture or a file) is the
 * project's payload named {@code payload}.
 *
 * @param kind what it changes
 * @param action add, replace or remove
 * @param group for a sprite, its group's name; otherwise null
 * @param id for a sprite, its index in the group; otherwise the file's ID (-1 when adding)
 * @param payload the payload's name in the project (null when removing)
 * @param label a description for lists ("Replace sprite tradebacking,0 with wood.png")
 */
public record CacheChange(Kind kind, Action action, String group, int id, String payload, String label) {

    /** What a change is to. */
    public enum Kind {
        SPRITE("sprite"), MODEL("model"), SONG("song"), MAP("map file");

        public final String noun;

        Kind(String noun) {
            this.noun = noun;
        }
    }

    /** What it does. */
    public enum Action {
        ADD, REPLACE, REMOVE
    }

}
