package rspsi.library;

/**
 * One thing in the Library: its category, ID (for a sprite, its index in its group), and how it
 * is listed.
 *
 * @param category what kind of thing it is
 * @param id its ID; for a sprite, its index in its group
 * @param group for a sprite, its group's name (or "#hash" if unknown); otherwise null
 * @param name its name, or "" if it has none
 * @param summary a short description ("88 x 60", "members, 12 options", ...)
 */
public record Asset(Category category, int id, String group, String name, String summary) {

    /** How it is named in headings and lists: "Item 4151 Abyssal whip", "Sprite tradebacking,0". */
    public String title() {
        if (category == Category.SPRITES) {
            return "Sprite " + group + "," + id;
        }
        return category.singular() + " " + id + (name.isEmpty() ? "" : " " + name);
    }

}
