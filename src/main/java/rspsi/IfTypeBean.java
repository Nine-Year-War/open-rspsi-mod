package rspsi;

import java.awt.Color;
import java.beans.IntrospectionException;
import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.l2fprod.common.beans.ExtendedPropertyDescriptor;

import client.IfType;
import client.Image24;

/**
 * The property sheet's view of one interface: a JavaBean over an {@link IfType} whose properties
 * are named after the client's fields. Colours are shown as {@link Color}s, and setting an
 * image's name or index, or a font ID, loads the image or font.
 */
public class IfTypeBean {

    /** The name of each interface type, by type ID. */
    public static final String[] TYPE_NAMES = {
        "Container", "Unknown boolean/int", "Inventory", "Box", "Text", "Sprite", "Model", "Item List", "Tooltip"
    };

    /** Properties every type has. */
    private static final Set<String> COMMON_PROPERTIES = Set.of(
        "id", "parentID", "type", "optionType", "contentType", "width", "height", "transparency",
        "delegateHover", "option");

    /** The properties particular to each type, by type ID. */
    private static final Set<?>[] TYPE_PROPERTIES = {
        Set.of("scrollableHeight", "hide"),
        Set.of(),
        Set.of("inventoryInteractable", "inventoryDraggable",
            "inventoryUsable", "inventoryMoveReplaces", "inventoryMarginX", "inventoryMarginY",
            "inventorySlotImages", "inventoryOption1", "inventoryOption2", "inventoryOption3", "inventoryOption4", "inventoryOption5",
            "spellAction", "spellName", "spellFlags"),
        Set.of("fill", "color", "activeColor", "hoverColor", "activeHoverColor"),
        Set.of("text", "activeText", "center", "shadow", "fontID", "color", "activeColor", "hoverColor",
            "activeHoverColor"),
        Set.of("imageName", "imageIndex", "activeImageName", "activeImageIndex"),
        Set.of("modelType", "modelID", "activeModelType", "activeModelID", "seqID", "activeSeqID",
            "modelZoom", "modelPitch", "modelYaw"),
        Set.of("inventoryInteractable", "center", "shadow",
            "color", "inventoryMarginX", "inventoryMarginY", "inventoryOption1", "inventoryOption2", "inventoryOption3", "inventoryOption4", "inventoryOption5"),
        Set.of("tooltip"),
    };

    /** The Inspector's sections, in order, and the properties in each, in order. */
    private static final Map<String, List<String>> SECTIONS = new LinkedHashMap<>();

    static {
        SECTIONS.put("General", List.of("id", "parentID", "type", "contentType"));
        SECTIONS.put("Transform", List.of("x", "y", "width", "height", "scrollableHeight"));
        SECTIONS.put("Appearance", List.of("text", "activeText", "tooltip", "fontID", "center", "shadow",
            "color", "activeColor", "hoverColor", "activeHoverColor", "fill", "transparency",
            "imageName", "imageIndex", "activeImageName", "activeImageIndex",
            "modelType", "modelID", "activeModelType", "activeModelID", "seqID", "activeSeqID",
            "modelZoom", "modelPitch", "modelYaw",
            "inventoryMarginX", "inventoryMarginY", "inventorySlotImages"));
        SECTIONS.put("Behaviour", List.of("optionType", "option", "delegateHover", "hide",
            "inventoryInteractable", "inventoryDraggable", "inventoryUsable", "inventoryMoveReplaces",
            "inventoryOption1", "inventoryOption2", "inventoryOption3", "inventoryOption4", "inventoryOption5", "spellAction", "spellName", "spellFlags"));
    }

    private final IfType iface;
    /** The container the interface is a child of, and its layer there; null and -1 for none. */
    private final IfType parent;
    private final int layer;

    public IfTypeBean(IfType iface) {
        this(iface, null, -1);
    }

    /** A bean that also edits the interface's position in its parent (the x and y properties). */
    public IfTypeBean(IfType iface, IfType parent, int layer) {
        this.iface = iface;
        this.parent = parent;
        this.layer = layer;
    }

    /** A bean for a selected object: with its position if it is a layer of a container. */
    public static IfTypeBean of(Selected selected) {
        return selected.isWhole() ? new IfTypeBean(selected.component())
            : new IfTypeBean(selected.component(), selected.parent(), selected.layer());
    }

    /**
     * The properties the Inspector shows for an interface of a type, grouped into sections, in
     * order. The position (x, y) is only shown for a layer of a container.
     */
    public static PropertyDescriptor[] descriptors(int type, boolean hasPosition) {
        Map<String, PropertyDescriptor> all = new LinkedHashMap<>();
        try {
            for (PropertyDescriptor descriptor : Introspector.getBeanInfo(IfTypeBean.class).getPropertyDescriptors()) {
                all.put(descriptor.getName(), descriptor);
            }
            List<PropertyDescriptor> shown = new ArrayList<>();
            for (Map.Entry<String, List<String>> section : SECTIONS.entrySet()) {
                for (String name : section.getValue()) {
                    boolean position = name.equals("x") || name.equals("y");
                    if (position ? !hasPosition : !isEditable(name, type)) {
                        continue;
                    }
                    PropertyDescriptor plain = all.get(name);
                    ExtendedPropertyDescriptor descriptor = new ExtendedPropertyDescriptor(name,
                        plain.getReadMethod(), plain.getWriteMethod());
                    descriptor.setCategory(section.getKey());
                    shown.add(descriptor);
                }
            }
            return shown.toArray(new PropertyDescriptor[0]);
        } catch (IntrospectionException e) {
            throw new IllegalStateException("IfTypeBean is not a valid bean", e);
        }
    }

    /** The Inspector's section names, in order. */
    public static List<String> sections() {
        return List.copyOf(SECTIONS.keySet());
    }

    /** The interface's x position in its container (0 if it has none). */
    public int getX() {
        return (parent == null) ? 0 : parent.childX[layer];
    }

    public void setX(int x) {
        if (parent != null) {
            parent.childX[layer] = Interfaces.position(x);
        }
    }

    /** The interface's y position in its container (0 if it has none). */
    public int getY() {
        return (parent == null) ? 0 : parent.childY[layer];
    }

    public void setY(int y) {
        if (parent != null) {
            parent.childY[layer] = Interfaces.position(y);
        }
    }

    /** The interfaces a change to this bean can affect: the interface, and its container for x/y. */
    public List<Integer> affectedIds() {
        return (parent == null) ? List.of(iface.id) : List.of(iface.id, parent.id);
    }

    /** Whether the property sheet offers a property for interfaces of a type. */
    public static boolean isEditable(String property, int type) {
        return COMMON_PROPERTIES.contains(property)
            || ((type >= 0) && (type < TYPE_PROPERTIES.length) && TYPE_PROPERTIES[type].contains(property));
    }

    /** The name of an interface type. */
    public static String typeName(int type) {
        return ((type >= 0) && (type < TYPE_NAMES.length)) ? TYPE_NAMES[type] : "Unknown Type";
    }

    /** The interface this edits. Not a bean property. */
    public IfType target() {
        return iface;
    }

    public int getId() {
        return iface.id;
    }

    public int getParentID() {
        return iface.parentID;
    }

    public int getType() {
        return iface.type;
    }

    /** Changes the type, giving the interface what the new type needs (see {@link Interfaces#fillForType}). */
    public void setType(int type) {
        iface.type = type;
        Interfaces.fillForType(iface);
    }

    public int getOptionType() {
        return iface.optionType;
    }

    public void setOptionType(int optionType) {
        iface.optionType = optionType;
    }

    public int getContentType() {
        return iface.contentType;
    }

    public void setContentType(int contentType) {
        iface.contentType = Interfaces.size(contentType);
    }

    public int getWidth() {
        return iface.width;
    }

    public void setWidth(int width) {
        iface.width = Interfaces.size(width);
    }

    public int getHeight() {
        return iface.height;
    }

    public void setHeight(int height) {
        iface.height = Interfaces.size(height);
    }

    public int getDelegateHover() {
        return iface.delegateHover;
    }

    public void setDelegateHover(int delegateHover) {
        iface.delegateHover = delegateHover;
    }

    public String getOption() {
        return iface.option;
    }

    public void setOption(String option) {
        iface.option = option;
    }

    public int[] getScriptComparator() {
        return iface.scriptComparator;
    }

    public void setScriptComparator(int[] scriptComparator) {
        iface.scriptComparator = scriptComparator;
    }

    public int[] getScriptOperand() {
        return iface.scriptOperand;
    }

    public void setScriptOperand(int[] scriptOperand) {
        iface.scriptOperand = scriptOperand;
    }

    public int[][] getScripts() {
        return iface.scripts;
    }

    public void setScripts(int[][] scripts) {
        iface.scripts = scripts;
    }

    public String[] getInventoryOptions() {
        return iface.inventoryOptions;
    }

    public void setInventoryOptions(String[] inventoryOptions) {
        iface.inventoryOptions = inventoryOptions;
    }

    public int getScrollableHeight() {
        return iface.scrollableHeight;
    }

    public void setScrollableHeight(int scrollableHeight) {
        iface.scrollableHeight = Interfaces.size(scrollableHeight);
    }

    public boolean isHide() {
        return iface.hide;
    }

    public void setHide(boolean hide) {
        iface.hide = hide;
    }

    public int[] getChildID() {
        return iface.childID;
    }

    public void setChildID(int[] childID) {
        iface.childID = childID;
    }

    public int[] getChildX() {
        return iface.childX;
    }

    public void setChildX(int[] childX) {
        iface.childX = childX;
    }

    public int[] getChildY() {
        return iface.childY;
    }

    public void setChildY(int[] childY) {
        iface.childY = childY;
    }

    public int[] getInventorySlotObjID() {
        return iface.inventorySlotObjID;
    }

    public void setInventorySlotObjID(int[] inventorySlotObjID) {
        iface.inventorySlotObjID = inventorySlotObjID;
    }

    public int[] getInventorySlotObjCount() {
        return iface.inventorySlotObjCount;
    }

    public void setInventorySlotObjCount(int[] inventorySlotObjCount) {
        iface.inventorySlotObjCount = inventorySlotObjCount;
    }

    public boolean isInventoryInteractable() {
        return iface.inventoryInteractable;
    }

    public void setInventoryInteractable(boolean inventoryInteractable) {
        iface.inventoryInteractable = inventoryInteractable;
    }

    public boolean isInventoryDraggable() {
        return iface.inventoryDraggable;
    }

    public void setInventoryDraggable(boolean inventoryDraggable) {
        iface.inventoryDraggable = inventoryDraggable;
    }

    public boolean isInventoryUsable() {
        return iface.inventoryUsable;
    }

    public void setInventoryUsable(boolean inventoryUsable) {
        iface.inventoryUsable = inventoryUsable;
    }

    public boolean isInventoryMoveReplaces() {
        return iface.inventoryMoveReplaces;
    }

    public void setInventoryMoveReplaces(boolean inventoryMoveReplaces) {
        iface.inventoryMoveReplaces = inventoryMoveReplaces;
    }

    public int getInventoryMarginX() {
        return iface.inventoryMarginX;
    }

    public void setInventoryMarginX(int inventoryMarginX) {
        iface.inventoryMarginX = inventoryMarginX;
    }

    public int getInventoryMarginY() {
        return iface.inventoryMarginY;
    }

    public void setInventoryMarginY(int inventoryMarginY) {
        iface.inventoryMarginY = inventoryMarginY;
    }

    public int[] getInventorySlotOffsetX() {
        return iface.inventorySlotOffsetX;
    }

    public void setInventorySlotOffsetX(int[] inventorySlotOffsetX) {
        iface.inventorySlotOffsetX = inventorySlotOffsetX;
    }

    public int[] getInventorySlotOffsetY() {
        return iface.inventorySlotOffsetY;
    }

    public void setInventorySlotOffsetY(int[] inventorySlotOffsetY) {
        iface.inventorySlotOffsetY = inventorySlotOffsetY;
    }

    /**
     * The inventory's slot background images, read-only, as "slot: name,index at x,y" for each
     * slot that has one (the slots' contents are the game's, not part of the interface).
     */
    public String getInventorySlotImages() {
        if (iface.inventorySlotImageName == null) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        for (int slot = 0; slot < iface.inventorySlotImageName.length; slot++) {
            if ((iface.inventorySlotImage != null) && (iface.inventorySlotImage[slot] != null)) {
                if (!text.isEmpty()) {
                    text.append("; ");
                }
                text.append(slot).append(": ").append(iface.inventorySlotImageName[slot]).append(',')
                    .append(iface.inventorySlotImageIndex[slot]).append(" at ")
                    .append(iface.inventorySlotOffsetX[slot]).append(',').append(iface.inventorySlotOffsetY[slot]);
            }
        }
        return text.isEmpty() ? "none" : text.toString();
    }

    /* The five right-click options of an inventory's items, one property each. */

    public String getInventoryOption1() {
        return inventoryOption(0);
    }

    public void setInventoryOption1(String option) {
        setInventoryOption(0, option);
    }

    public String getInventoryOption2() {
        return inventoryOption(1);
    }

    public void setInventoryOption2(String option) {
        setInventoryOption(1, option);
    }

    public String getInventoryOption3() {
        return inventoryOption(2);
    }

    public void setInventoryOption3(String option) {
        setInventoryOption(2, option);
    }

    public String getInventoryOption4() {
        return inventoryOption(3);
    }

    public void setInventoryOption4(String option) {
        setInventoryOption(3, option);
    }

    public String getInventoryOption5() {
        return inventoryOption(4);
    }

    public void setInventoryOption5(String option) {
        setInventoryOption(4, option);
    }

    private String inventoryOption(int index) {
        String[] options = iface.inventoryOptions;
        return ((options == null) || (options[index] == null)) ? "" : options[index];
    }

    /** Sets one option; an empty one is none (as the cache stores it). */
    private void setInventoryOption(int index, String option) {
        if (iface.inventoryOptions == null) {
            iface.inventoryOptions = new String[5];
        }
        iface.inventoryOptions[index] = ((option == null) || option.isBlank()) ? null : option;
    }

    public Image24[] getInventorySlotImage() {
        return iface.inventorySlotImage;
    }

    public void setInventorySlotImage(Image24[] inventorySlotImage) {
        iface.inventorySlotImage = inventorySlotImage;
    }

    public String getSpellAction() {
        return iface.spellAction;
    }

    public void setSpellAction(String spellAction) {
        iface.spellAction = spellAction;
    }

    public String getSpellName() {
        return iface.spellName;
    }

    public void setSpellName(String spellName) {
        iface.spellName = spellName;
    }

    public int getSpellFlags() {
        return iface.spellFlags;
    }

    public void setSpellFlags(int spellFlags) {
        iface.spellFlags = spellFlags;
    }

    public boolean isFill() {
        return iface.fill;
    }

    public void setFill(boolean fill) {
        iface.fill = fill;
    }

    public int getTransparency() {
        return iface.transparency;
    }

    public void setTransparency(int transparency) {
        iface.transparency = (byte) transparency;
    }

    public String getText() {
        return iface.text;
    }

    public void setText(String text) {
        iface.text = text;
    }

    public String getActiveText() {
        return iface.activeText;
    }

    public void setActiveText(String activeText) {
        iface.activeText = activeText;
    }

    /** A tooltip's (type 8) text. The client also reads it as the spell action name. */
    public String getTooltip() {
        return iface.tooltip;
    }

    public void setTooltip(String tooltip) {
        iface.tooltip = tooltip;
        iface.spellAction = tooltip;
    }

    public int getFontID() {
        return iface.fontID;
    }

    public void setFontID(int fontID) {
        iface.fontID = fontID;
        iface.font = Media.fonts[fontID];
    }

    public Color getColor() {
        return new Color(iface.color);
    }

    public void setColor(Color color) {
        iface.color = toRgb(color);
    }

    public Color getActiveColor() {
        return new Color(iface.activeColor);
    }

    public void setActiveColor(Color activeColor) {
        iface.activeColor = toRgb(activeColor);
    }

    public Color getHoverColor() {
        return new Color(iface.hoverColor);
    }

    public void setHoverColor(Color hoverColor) {
        iface.hoverColor = toRgb(hoverColor);
    }

    public Color getActiveHoverColor() {
        return new Color(iface.activeHoverColor);
    }

    public void setActiveHoverColor(Color activeHoverColor) {
        iface.activeHoverColor = toRgb(activeHoverColor);
    }

    /** An interface colour is plain 0xRRGGBB, without Java's alpha byte. */
    private static int toRgb(Color color) {
        return color.getRGB() & 0xffffff;
    }

    public boolean isCenter() {
        return iface.center;
    }

    public void setCenter(boolean center) {
        iface.center = center;
    }

    public boolean isShadow() {
        return iface.shadow;
    }

    public void setShadow(boolean shadow) {
        iface.shadow = shadow;
    }

    public String getImageName() {
        return iface.imageName;
    }

    public void setImageName(String imageName) {
        iface.imageName = imageName;
        reloadImage();
    }

    public int getImageIndex() {
        return iface.imageIndex;
    }

    public void setImageIndex(int imageIndex) {
        iface.imageIndex = imageIndex;
        reloadImage();
    }

    public String getActiveImageName() {
        return iface.activeImageName;
    }

    public void setActiveImageName(String activeImageName) {
        iface.activeImageName = activeImageName;
        reloadActiveImage();
    }

    public int getActiveImageIndex() {
        return iface.activeImageIndex;
    }

    public void setActiveImageIndex(int activeImageIndex) {
        iface.activeImageIndex = activeImageIndex;
        reloadActiveImage();
    }

    private void reloadImage() {
        if ((iface.imageName != null) && (iface.imageIndex != -1)) {
            iface.image = Media.image(iface.imageName, iface.imageIndex);
        }
    }

    private void reloadActiveImage() {
        if ((iface.activeImageName != null) && (iface.activeImageIndex != -1)) {
            iface.activeImage = Media.image(iface.activeImageName, iface.activeImageIndex);
        }
    }

    public int getModelType() {
        return iface.modelType;
    }

    public void setModelType(int modelType) {
        iface.modelType = modelType;
    }

    public int getModelID() {
        return iface.modelID;
    }

    public void setModelID(int modelID) {
        iface.modelID = modelID;
    }

    public int getActiveModelType() {
        return iface.activeModelType;
    }

    public void setActiveModelType(int activeModelType) {
        iface.activeModelType = activeModelType;
    }

    public int getActiveModelID() {
        return iface.activeModelID;
    }

    public void setActiveModelID(int activeModelID) {
        iface.activeModelID = activeModelID;
    }

    public int getSeqID() {
        return iface.seqID;
    }

    public void setSeqID(int seqID) {
        iface.seqID = seqID;
    }

    public int getActiveSeqID() {
        return iface.activeSeqID;
    }

    public void setActiveSeqID(int activeSeqID) {
        iface.activeSeqID = activeSeqID;
    }

    public int getModelZoom() {
        return iface.modelZoom;
    }

    public void setModelZoom(int modelZoom) {
        iface.modelZoom = Interfaces.size(modelZoom);
    }

    /** The model's pitch, 0 to 2047 (larger values are clamped when read). */
    public int getModelPitch() {
        if (iface.modelPitch > 2047) {
            iface.modelPitch = 2047;
        }
        return iface.modelPitch;
    }

    public void setModelPitch(int modelPitch) {
        iface.modelPitch = modelPitch;
    }

    /** The model's yaw, 0 to 2047 (larger values are clamped when read). */
    public int getModelYaw() {
        if (iface.modelYaw > 2047) {
            iface.modelYaw = 2047;
        }
        return iface.modelYaw;
    }

    public void setModelYaw(int modelYaw) {
        iface.modelYaw = modelYaw;
    }

}
