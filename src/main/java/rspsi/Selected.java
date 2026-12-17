package rspsi;

import client.IfType;

/**
 * One selected object: the interface in one layer (child slot) of a parent, or, with layer -1,
 * the open interface itself.
 *
 * @param component the selected interface
 * @param parent the container it is a child of (the open interface itself when {@code layer} is -1)
 * @param layer its index in the parent's children, or -1 for the open interface
 * @param parentLayer the parent's own layer in its parent, or -1 if the parent is the open interface
 */
public record Selected(IfType component, IfType parent, int layer, int parentLayer) {

    /** The open interface as a whole. */
    public static Selected whole(IfType iface) {
        return new Selected(iface, iface, -1, -1);
    }

    /** Whether this is the open interface itself rather than one of its layers. */
    public boolean isWhole() {
        return layer == -1;
    }

}
