package rspsi;

import java.awt.Color;

import client.IfType;
import client.Image24;

/**
 * The property sheet's view of one interface: a JavaBean over an {@link IfType}. Property names
 * are the editor's (see {@link RSInterfaceConstants#editableValues}); each maps onto the client's
 * field for it. Setters that pick an image or font also load it.
 */
public class InterfaceBean {

	private final IfType rsi;

	public InterfaceBean(IfType rsi) {
		this.rsi = rsi;
	}

	/** The interface this edits. Not a bean property. */
	public IfType target() {
		return rsi;
	}

	public int getId() {
		return rsi.id;
	}

	public int getParentId() {
		return rsi.parentID;
	}

	public int getType() {
		return rsi.type;
	}

	public void setType(int type) {
		rsi.type = type;
	}

	public int getActionType() {
		return rsi.optionType;
	}

	public void setActionType(int actionType) {
		rsi.optionType = actionType;
	}

	public int getContentType() {
		return rsi.contentType;
	}

	public void setContentType(int contentType) {
		rsi.contentType = contentType;
	}

	public int getWidth() {
		return rsi.width;
	}

	public void setWidth(int width) {
		rsi.width = width;
	}

	public int getHeight() {
		return rsi.height;
	}

	public void setHeight(int height) {
		rsi.height = height;
	}

	public int getTrigger() {
		return rsi.delegateHover;
	}

	public void setTrigger(int trigger) {
		rsi.delegateHover = trigger;
	}

	public String getTooltip() {
		return rsi.option;
	}

	public void setTooltip(String tooltip) {
		rsi.option = tooltip;
	}

	public int[] getValueCompareType() {
		return rsi.scriptComparator;
	}

	public void setValueCompareType(int[] valueCompareType) {
		rsi.scriptComparator = valueCompareType;
	}

	public int[] getRequiredValues() {
		return rsi.scriptOperand;
	}

	public void setRequiredValues(int[] requiredValues) {
		rsi.scriptOperand = requiredValues;
	}

	public int[][] getValueIndexArray() {
		return rsi.scripts;
	}

	public void setValueIndexArray(int[][] valueIndexArray) {
		rsi.scripts = valueIndexArray;
	}

	public String[] getActions() {
		return rsi.inventoryOptions;
	}

	public void setActions(String[] actions) {
		rsi.inventoryOptions = actions;
	}

	public int getScrollMax() {
		return rsi.scrollableHeight;
	}

	public void setScrollMax(int scrollMax) {
		rsi.scrollableHeight = scrollMax;
	}

	public boolean isTriggered() {
		return rsi.hide;
	}

	public void setTriggered(boolean triggered) {
		rsi.hide = triggered;
	}

	public int[] getChildren() {
		return rsi.childID;
	}

	public void setChildren(int[] children) {
		rsi.childID = children;
	}

	public int[] getChildX() {
		return rsi.childX;
	}

	public void setChildX(int[] childX) {
		rsi.childX = childX;
	}

	public int[] getChildY() {
		return rsi.childY;
	}

	public void setChildY(int[] childY) {
		rsi.childY = childY;
	}

	public int[] getInv() {
		return rsi.inventorySlotObjID;
	}

	public void setInv(int[] inv) {
		rsi.inventorySlotObjID = inv;
	}

	public int[] getInvStackSizes() {
		return rsi.inventorySlotObjCount;
	}

	public void setInvStackSizes(int[] invStackSizes) {
		rsi.inventorySlotObjCount = invStackSizes;
	}

	public boolean isInventoryInterface() {
		return rsi.inventoryInteractable;
	}

	public void setInventoryInterface(boolean inventoryInterface) {
		rsi.inventoryInteractable = inventoryInterface;
	}

	public boolean isInvItemsCanBeSwapped() {
		return rsi.inventoryDraggable;
	}

	public void setInvItemsCanBeSwapped(boolean invItemsCanBeSwapped) {
		rsi.inventoryDraggable = invItemsCanBeSwapped;
	}

	public boolean isUsableItemInterface() {
		return rsi.inventoryUsable;
	}

	public void setUsableItemInterface(boolean usableItemInterface) {
		rsi.inventoryUsable = usableItemInterface;
	}

	public boolean isInvSwapDeletesTargetSlot() {
		return rsi.inventoryMoveReplaces;
	}

	public void setInvSwapDeletesTargetSlot(boolean invSwapDeletesTargetSlot) {
		rsi.inventoryMoveReplaces = invSwapDeletesTargetSlot;
	}

	public int getInvSpritePadX() {
		return rsi.inventoryMarginX;
	}

	public void setInvSpritePadX(int invSpritePadX) {
		rsi.inventoryMarginX = invSpritePadX;
	}

	public int getInvSpritePadY() {
		return rsi.inventoryMarginY;
	}

	public void setInvSpritePadY(int invSpritePadY) {
		rsi.inventoryMarginY = invSpritePadY;
	}

	public int[] getSpritesX() {
		return rsi.inventorySlotOffsetX;
	}

	public void setSpritesX(int[] spritesX) {
		rsi.inventorySlotOffsetX = spritesX;
	}

	public int[] getSpritesY() {
		return rsi.inventorySlotOffsetY;
	}

	public void setSpritesY(int[] spritesY) {
		rsi.inventorySlotOffsetY = spritesY;
	}

	public Image24[] getSprites() {
		return rsi.inventorySlotImage;
	}

	public void setSprites(Image24[] sprites) {
		rsi.inventorySlotImage = sprites;
	}

	public String getSelectedActionName() {
		return rsi.spellAction;
	}

	public void setSelectedActionName(String selectedActionName) {
		rsi.spellAction = selectedActionName;
	}

	public String getSpellName() {
		return rsi.spellName;
	}

	public void setSpellName(String spellName) {
		rsi.spellName = spellName;
	}

	public int getSpellUsableOn() {
		return rsi.spellFlags;
	}

	public void setSpellUsableOn(int spellUsableOn) {
		rsi.spellFlags = spellUsableOn;
	}

	public boolean isFilled() {
		return rsi.fill;
	}

	public void setFilled(boolean filled) {
		rsi.fill = filled;
	}

	public int getAlpha() {
		return rsi.transparency;
	}

	public void setAlpha(int alpha) {
		rsi.transparency = (byte) alpha;
	}

	/** A text's inactive text; for a tooltip (type 8), its text. */
	public String getDisabledText() {
		return rsi.type == 8 ? rsi.tooltip : rsi.text;
	}

	public void setDisabledText(String disabledText) {
		if (rsi.type == 8)
			rsi.tooltip = rsi.spellAction = disabledText;
		else
			rsi.text = disabledText;
	}

	public String getEnabledText() {
		return rsi.activeText;
	}

	public void setEnabledText(String enabledText) {
		rsi.activeText = enabledText;
	}

	public int getFontId() {
		return rsi.fontID;
	}

	public void setFontId(int fontId) {
		rsi.fontID = fontId;
		rsi.font = Rspsi.fonts[fontId];
	}

	public Color getDisabledColor() {
		return new Color(rsi.color);
	}

	public void setDisabledColor(Color disabledColor) {
		rsi.color = toInterfaceColor(disabledColor);
	}

	public Color getEnabledColor() {
		return new Color(rsi.activeColor);
	}

	public void setEnabledColor(Color enabledColor) {
		rsi.activeColor = toInterfaceColor(enabledColor);
	}

	public Color getMouseOverDisabledColor() {
		return new Color(rsi.hoverColor);
	}

	public void setMouseOverDisabledColor(Color mouseOverDisabledColor) {
		rsi.hoverColor = toInterfaceColor(mouseOverDisabledColor);
	}

	public Color getMouseOverEnabledColor() {
		return new Color(rsi.activeHoverColor);
	}

	public void setMouseOverEnabledColor(Color mouseOverEnabledColor) {
		rsi.activeHoverColor = toInterfaceColor(mouseOverEnabledColor);
	}

	/**
	 * An interface colour is plain 0xRRGGBB. (The editor used to keep Java's alpha byte too, so
	 * saved colours read back as 0xFFRRGGBB, with black special-cased to 0.)
	 */
	private static int toInterfaceColor(Color color) {
		return color.getRGB() & 0xffffff;
	}

	public boolean isCentered() {
		return rsi.center;
	}

	public void setCentered(boolean centered) {
		rsi.center = centered;
	}

	public boolean isShadowed() {
		return rsi.shadow;
	}

	public void setShadowed(boolean shadowed) {
		rsi.shadow = shadowed;
	}

	public String getDisabledSpriteDir() {
		return rsi.imageName;
	}

	public void setDisabledSpriteDir(String disabledSpriteDir) {
		rsi.imageName = disabledSpriteDir;
		reloadImage();
	}

	public int getDisabledSpriteId() {
		return rsi.imageIndex;
	}

	public void setDisabledSpriteId(int disabledSpriteId) {
		rsi.imageIndex = disabledSpriteId;
		reloadImage();
	}

	public String getEnabledSpriteDir() {
		return rsi.activeImageName;
	}

	public void setEnabledSpriteDir(String enabledSpriteDir) {
		rsi.activeImageName = enabledSpriteDir;
		reloadActiveImage();
	}

	public int getEnabledSpriteId() {
		return rsi.activeImageIndex;
	}

	public void setEnabledSpriteId(int enabledSpriteId) {
		rsi.activeImageIndex = enabledSpriteId;
		reloadActiveImage();
	}

	private void reloadImage() {
		if (rsi.imageName != null && rsi.imageIndex != -1)
			rsi.image = Rspsi.image(rsi.imageName, rsi.imageIndex);
	}

	private void reloadActiveImage() {
		if (rsi.activeImageName != null && rsi.activeImageIndex != -1)
			rsi.activeImage = Rspsi.image(rsi.activeImageName, rsi.activeImageIndex);
	}

	public int getDisabledMediaType() {
		return rsi.modelType;
	}

	public void setDisabledMediaType(int disabledMediaType) {
		rsi.modelType = disabledMediaType;
	}

	public int getDisabledMediaId() {
		return rsi.modelID;
	}

	public void setDisabledMediaId(int disabledMediaId) {
		rsi.modelID = disabledMediaId;
	}

	public int getEnabledMediaType() {
		return rsi.activeModelType;
	}

	public void setEnabledMediaType(int enabledMediaType) {
		rsi.activeModelType = enabledMediaType;
	}

	public int getEnabledMediaId() {
		return rsi.activeModelID;
	}

	public void setEnabledMediaId(int enabledMediaId) {
		rsi.activeModelID = enabledMediaId;
	}

	public int getDisabledAnimation() {
		return rsi.seqID;
	}

	public void setDisabledAnimation(int disabledAnimation) {
		rsi.seqID = disabledAnimation;
	}

	public int getEnabledAnimation() {
		return rsi.activeSeqID;
	}

	public void setEnabledAnimation(int enabledAnimation) {
		rsi.activeSeqID = enabledAnimation;
	}

	public int getModelZoom() {
		return rsi.modelZoom;
	}

	public void setModelZoom(int modelZoom) {
		rsi.modelZoom = modelZoom;
	}

	public int getVerticalRotation() {
		if (rsi.modelPitch > 2047)
			rsi.modelPitch = 2047;
		return rsi.modelPitch;
	}

	public void setVerticalRotation(int verticalRotation) {
		rsi.modelPitch = verticalRotation;
	}

	public int getHorizontalRotation() {
		if (rsi.modelYaw > 2047)
			rsi.modelYaw = 2047;
		return rsi.modelYaw;
	}

	public void setHorizontalRotation(int horizontalRotation) {
		rsi.modelYaw = horizontalRotation;
	}
}
