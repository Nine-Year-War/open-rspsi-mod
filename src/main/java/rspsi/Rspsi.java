/**
 * @author Benjamin
 * RuneScape Private Server Interface editor: creating, editing, loading and saving interfaces
 * ({@link IfType}s in {@link IfType#instances}).
 */

package rspsi;

import client.BitmapFont;
import client.Buffer;
import client.FileArchive;
import client.IfType;
import client.Image24;
import client.ObjType;
import rspsi.io.FileOperations;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class Rspsi {

	/**
	 * Held while interfaces are drawn (by the game loop) and while their structure is changed
	 * (by the editor), so a frame never sees a parent whose child arrays are half replaced.
	 */
	public static final Object LOCK = new Object();

	/** Free interface IDs added after the cache's own, for new interfaces. */
	public static final int EXTRA_IDS = 22000;

	/** Marks an image name as a PNG in {@link #CUSTOM_IMAGE_DIR} rather than one in the media archive. */
	public static final String CUSTOM_PREFIX = "[custom]";
	public static final String CUSTOM_IMAGE_DIR = ".file_store/media/custom/";

	/** The interface fonts, in font ID order. */
	public static BitmapFont[] fonts;
	/** The media archive interface images are read from (see Tools > Options). */
	public static FileArchive media;

	private static final Map<String, Image24> customImages = new HashMap<>();

//	public static TextDrawingArea[] tda;
//	public static StreamLoader streamLoader;

	private Rspsi(BitmapFont[] tda, FileArchive archive) {
//		Rspsi.tda = tda;
//		Rspsi.streamLoader = streamLoader;

		//insert interface executions here
//		setColors(7332, new int[] { 0xff00ff });
//		equipment();
		//sprite(1667, true, "staticons", 4);
		//model(1667, new int[] { 1 }, new int[] { 634 }, 500);
	}

//	public void equipment() {
//        /*addScreen(id);*/
//        create(18793, 0);
//        setBounds(18793, 512, 334);
//        /*addHoveredButton(id1, sprite1, id2, id3, sprite2, tooltip, width, height);*/
//        //addHoveredButton(18795, 4, 18796, 18797, 5, "Close", 21, 21);
//        create(18795, 0);
//        create(18796, 0);
//        create(18797, 0);
//        /*addInterfaceSprite(id, sprite1, sprite2);*/
//        //addInterfaceSprite(18794, 3, -1);
//        create(18794, 0);
//        /*text(int id, String text, int fontStyle, int[] colors)*/
//        text(18798, "Equip Your Character...", 2, new int[] { 0xff981f });
//        text(1673, "Attack bonus", 2, new int[] { 0xff981f });
//        text(1674, "Defence bonus", 2, new int[] { 0xff981f });
//        text(1675, "Stab: +120", 1, new int[] { 0xff981f });
//        text(1676, "Slash: +120", 1, new int[] { 0xff981f });
//        text(1677, "Crush: +120", 1, new int[] { 0xff981f });
//        text(1678, "Magic: +120", 1, new int[] { 0xff981f });
//        text(1679, "Range: +120", 1, new int[] { 0xff981f });
//        text(1680, "Stab: +120", 1, new int[] { 0xff981f });
//        text(1681, "Slash: +120", 1, new int[] { 0xff981f });
//        text(1682, "Crush: +120", 1, new int[] { 0xff981f });
//        text(1683, "Magic: +120", 1, new int[] { 0xff981f });
//        text(1684, "Range: +120", 1, new int[] { 0xff981f });
//        text(1685, "Other bonuses", 2, new int[] { 0xff981f });
//        text(1686, "Strength: +120", 1, new int[] { 0xff981f });
//        text(1687, "Prayer: +120", 1, new int[] { 0xff981f });
//        /*disabledColor(id, color);*/
//        get(184).color = 0xff981f;
//        /*addCharacter(id);*/
//        create(18799, 6);
//        RSInterface rsi = get(18799);
//        rsi.contentType = 328;
//        rsi.height = 168;
//        rsi.seqID = -1;
//        rsi.activeSeqID = -1;
//        rsi.modelPitch = 150;
//        rsi.modelYaw = 0;
//
//        int frame = 0;
//        rsi = get(18793);
//        totalChildren(45, rsi);
//        child(frame, 18794, 12, 20, rsi); frame++; //window
//        child(frame, 18795, 472, 27, rsi); frame++; //close
//        child(frame, 18796, 472, 27, rsi); frame++; //close_hover
//        child(frame, 18798, 23, 29, rsi); frame++; //equip your character...
//  
//        child(frame, 1673, 365, 71, rsi); frame++; //attack bonus
//        child(frame, 1674, 365, 163, rsi); frame++; //defence bonus
//        child(frame, 1675, 372, 85, rsi); frame++; //attack stab
//        child(frame, 1676, 372, 99, rsi); frame++; //attack slash
//        child(frame, 1677, 372, 113, rsi); frame++; //attack crush
//        child(frame, 1678, 372, 127, rsi); frame++; //attack mage
//        child(frame, 1679, 372, 141, rsi); frame++; //attack range
//        child(frame, 1680, 372, 177, rsi); frame++; //defence stab
//        child(frame, 1681, 372, 191, rsi); frame++; //defence slash
//        child(frame, 1682, 372, 205, rsi); frame++; //defence crush
//        child(frame, 1683, 372, 219, rsi); frame++; //defence mage
//        child(frame, 1684, 372, 233, rsi); frame++; //defence range
//        child(frame, 1685, 365, 253, rsi); frame++; //other bonuses
//        child(frame, 1686, 372, 267, rsi); frame++; //other strength
//        child(frame, 1687, 372, 281, rsi); frame++; //other prayer
//        child(frame, 184, 94, 286, rsi); frame++; //weight
//  
//        child(frame, 1645, 83, 106, rsi); frame++;
//        child(frame, 1646, 83, 135, rsi); frame++;
//        child(frame, 1647, 83, 172, rsi); frame++;
//        child(frame, 1648, 83, 213, rsi); frame++;
//        child(frame, 1649, 27, 185, rsi); frame++;
//        child(frame, 1650, 27, 221, rsi); frame++;
//        child(frame, 1651, 139, 185, rsi); frame++;
//        child(frame, 1652, 139, 221, rsi); frame++;
//        child(frame, 1653, 53, 148, rsi); frame++;
//        child(frame, 1654, 112, 148, rsi); frame++;
//        child(frame, 1655, 63, 109, rsi); frame++;
//        child(frame, 1656, 117, 108, rsi); frame++;
//        child(frame, 1657, 83, 71, rsi); frame++;
//        child(frame, 1658, 42, 110, rsi); frame++;
//        child(frame, 1659, 83, 110, rsi); frame++;
//        child(frame, 1660, 124, 110, rsi); frame++;
//        child(frame, 1661, 27, 149, rsi); frame++;
//        child(frame, 1662, 83, 149, rsi); frame++;
//        child(frame, 1663, 139, 149, rsi); frame++;
//        child(frame, 1664, 83, 189, rsi); frame++;
//        child(frame, 1665, 83, 229, rsi); frame++;
//        child(frame, 1666, 27, 229, rsi); frame++;
//        child(frame, 1667, 139, 229, rsi); frame++;
//  
//        child(frame, 1688, 29, 111, rsi); frame++; //inventory
//  
//        child(frame, 18799, 278, 200, rsi); frame++; //character
//    }

	/* Miscellaneous methods */
	public static int getNextFree() {
		for (int abc = 0 + 18786; abc < IfType.instances.length; abc++)
			if (get(abc) == null)
				return abc;
		return -1;
	}
	
	public static void fixIDs() {
		int option = Main.getWorkspace().promptForConfirm("RSPSi will attempt to fix the ids and parentIds on the current open interface." + //ask to fix
				"\nDo you wish to continue?", 0);
		if (option != 0)
			return;

		boolean fixAll = Main.getWorkspace().promptForConfirm("RSPSi can also fix parentIds of all children." + //ask to fix all children
				"\nDo you want to fix all parendIds?", 0) == 0 ? true : false;
		
		String[] input = Main.getWorkspace().promptForInput("Fix IDs()", new String[] { "Main interface ID:" }, 1, 0); //ask for topParent id
    	if (input == null)
    		return;

    	int id = Integer.parseInt(input[0]);
    	if (id < 0 || id >= IfType.instances.length || get(id) == null) {
    		Main.getWorkspace().promptForNotice("Interface is null, cannot fix"); //if IfType.instances[id] is null, prompt & return
    		return;
    	}
		
		IfType rsi = get(id); //grab the topParent based on given id
		rsi.id = id; //set the id
		rsi.parentID = id; //set the parentId - to self
		Main.load(id); //refresh
		
		if (fixAll) { //if fixing all
			for (int layer = 0; layer < rsi.childID.length; layer++) { //loop through children ids
				fixID(layer, rsi.childID[layer], id); //fix each child
			}
		}
		
	}
	
	public static void fixID(int fixLayer, int fixId, int topParent) {
		IfType rsi = get(fixId);

		if (rsi.type == 0) {
			String[] input = Main.getWorkspace().promptForInput("Fix IDs()", new String[] { "Layer " + fixLayer + " - Container ID :" }, 1, 0);
	    	if (input == null)
	    		return;

	    	int id = Integer.parseInt(input[0]);
	    	if (id < 0 || id >= IfType.instances.length || get(id) == null) {
	    		Main.getWorkspace().promptForNotice("Interface is null, cannot fix");
	    		return;
	    	}
			
			rsi = get(id);
			rsi.id = id;
			rsi.parentID = topParent;
			Main.load(topParent);

			for (int layer = 0; layer < rsi.childID.length; layer++) { //loop through children ids
				fixID(layer, rsi.childID[layer], topParent); //fix each child
			}

		} else {
			rsi.id = fixId;
			rsi.parentID = topParent;
			Main.load(topParent);
		}
		
	}

	/* Methods for managing children */

	public static void totalChildren(int total, IfType rsi) {
        rsi.childID = new int[total];
        rsi.childX = new int[total];
        rsi.childY = new int[total];
    }

    public static void child(int frame, int[] childIdXY, IfType rsi) {
        rsi.childID[frame] = childIdXY[0];
        rsi.childX[frame] = childIdXY[1];
        rsi.childY[frame] = childIdXY[2];
    }

    public static void appendChild(int frame, int[] childIdXY, IfType rsi) {
		synchronized (LOCK) {
    	int[] oldChildren = rsi.childID,
        oldChildX = rsi.childX,
        oldChildY = rsi.childY;

    	totalChildren(rsi.childID.length + 1, rsi);
		child(frame, childIdXY, rsi);
		for (int abc = 0; abc < rsi.childID.length; abc++)
			if (abc < frame)
				child(abc, new int[] { oldChildren[abc], oldChildX[abc], oldChildY[abc] }, rsi);
			else if (abc > frame)
				child(abc, new int[] { oldChildren[abc - 1], oldChildX[abc - 1], oldChildY[abc - 1] }, rsi);
		}
	}

    public static void removeChild(int from, IfType rsi) {
		synchronized (LOCK) {
    	int[] oldChildren = rsi.childID,
        oldChildX = rsi.childX,
        oldChildY = rsi.childY;

    	totalChildren(rsi.childID.length - 1, rsi);
		for (int abc = 0; abc < rsi.childID.length; abc++) {
			if (abc < from)
				child(abc, new int[] { oldChildren[abc], oldChildX[abc], oldChildY[abc] }, rsi);
			else if (abc >= from)
    			child(abc, new int[] { oldChildren[abc + 1], oldChildX[abc + 1], oldChildY[abc + 1] }, rsi);
		}
		}
	}

    public static void moveChild(int from, int to, IfType rsi) {
		synchronized (LOCK) {
    	if (from < to) {
			moveChildDown(from, to, rsi);
    	} else if (to < from) {
    		for (int abc = to; abc < from; abc++) {
    			moveChildDown(to, from, rsi);
    		}
    	}
		}
	}

    public static void moveChildDown(int from, int to, IfType rsi) {
    	int[] oldChildren = rsi.childID,
        oldChildX = rsi.childX,
        oldChildY = rsi.childY;

    	totalChildren(rsi.childID.length, rsi);
		for (int abc = 0; abc < rsi.childID.length; abc++) {
			if (abc < from || abc > to)
				child(abc, new int[] { oldChildren[abc], oldChildX[abc], oldChildY[abc] }, rsi);
			else if (abc < to)
    			child(abc, new int[] { oldChildren[abc + 1], oldChildX[abc + 1], oldChildY[abc + 1] }, rsi);
			else
				child(to, new int[] { oldChildren[from], oldChildX[from], oldChildY[from] }, rsi);
		}
    }

    /* Methods for creating/modifying interfaces */

	/** The interface with this ID, or null if there is none (or the ID is out of range). */
	public static IfType get(int id) {
		return isId(id) ? IfType.instances[id] : null;
	}

	/**
	 * A copy of an interface with a new ID: every field, with arrays copied so that editing one
	 * does not change the other. (Children are the same interfaces, as in the original.)
	 */
	public static IfType copy(IfType source, int id) {
		IfType copy = new IfType();
		try {
			for (java.lang.reflect.Field field : IfType.class.getFields()) {
				if (java.lang.reflect.Modifier.isStatic(field.getModifiers()))
					continue;
				Object value = field.get(source);
				if (value instanceof int[][] rows) {
					int[][] rowsCopy = rows.clone();
					for (int row = 0; row < rowsCopy.length; row++)
						rowsCopy[row] = rows[row] == null ? null : rows[row].clone();
					value = rowsCopy;
				} else if (value instanceof Object[] array) {
					value = array.clone();
				} else if (value instanceof int[] array) {
					value = array.clone();
				}
				field.set(copy, value);
			}
		} catch (IllegalAccessException e) {
			throw new IllegalStateException("Could not copy interface " + source.id, e);
		}
		copy.id = id;
		return copy;
	}

	/** Whether {@code container} is, or contains at any depth, the interface with this ID. */
	public static boolean contains(IfType container, int id) {
		return contains(container, id, new HashSet<>());
	}

	private static boolean contains(IfType iface, int id, Set<Integer> visited) {
		if (iface == null || !visited.add(iface.id))
			return false;
		if (iface.id == id)
			return true;
		if (iface.type == 0 && iface.childID != null)
			for (int childID : iface.childID)
				if (contains(get(childID), id, visited))
					return true;
		return false;
	}

	/** Whether an interface may have this ID: 0 up to the last free ID. */
	public static boolean isId(int id) {
		return IfType.instances != null && id >= 0 && id < IfType.instances.length;
	}

	public static void create(int id, int type) {
		synchronized (LOCK) {
		IfType rsi = IfType.instances[id] = new IfType();
		rsi.delegateHover = -1;
		rsi.id = id;
		rsi.parentID = id;
		rsi.parentID = Main.topParent == null ? id : Main.topParent.parentID;
		rsi.type = type;
		}
	}

	public static void setBounds(int id, int width, int height) {
		IfType rsi = get(id);
		rsi.width = width;
		rsi.height = height;
	}

	public static void setBounds(int id, int type) {
		IfType rsi = get(id);
		if (type == 4) {
			if (rsi.font != null && !(isEmpty(rsi.text) && isEmpty(rsi.activeText))) {
				setBounds(id,
						rsi.font.stringWidthTaggable(rsi.text) > rsi.font
								.stringWidthTaggable(rsi.activeText) ? rsi.font
								.stringWidthTaggable(rsi.text) : rsi.font
								.stringWidthTaggable(rsi.activeText),
						rsi.font.height);
			}
		} else if (type == 5) {
			if (rsi.image != null && rsi.activeImage != null) {
				setBounds(id,
						rsi.image.width > rsi.activeImage.width ? rsi.image.width
								: rsi.activeImage.width,
						rsi.image.height > rsi.activeImage.height ? rsi.image.height
								: rsi.activeImage.height);
			} else if (rsi.image != null)
				setBounds(id, rsi.image.width, rsi.image.height);
			else if (rsi.activeImage != null)
				setBounds(id, rsi.activeImage.width, rsi.activeImage.height);
		}
	}

	public static void setColors(int id, int[] colors) {
		IfType rsi = get(id);

		rsi.color = colors.length > 0 ? colors[0] != -1 ? colors[0] : 0
				: 0;
		rsi.activeColor = colors.length > 1 ? colors[1] != -1 ? colors[1] : 0
				: 0;
		rsi.hoverColor = colors.length > 2 ? colors[2] != -1 ? colors[2] : 0
				: 0;
		rsi.activeHoverColor = colors.length > 3 ? colors[3] != -1 ? colors[3] : 0
				: 0;
	}

	public static void setSprites(int id, boolean cache, String[] directories, int[] index) {
		IfType rsi = get(id);
		
		if (directories.length > 0 && !isEmpty(directories[0]) && index.length > 0
				&& index[0] != -1) {
			rsi.image = cache ? cacheImage(directories[0], index[0])
					: customImage(directories[0], index[0]);
			rsi.imageName = directories[0];
			rsi.imageIndex = index[0];
		}

		if (directories.length > 1 && !isEmpty(directories[1]) && index.length > 1
				&& index[1] != -1) {
			rsi.activeImage = cache ? cacheImage(directories[1], index[1])
					: customImage(directories[1], index[1]);
			rsi.activeImageName = directories[1];
			rsi.activeImageIndex = index[1];
		}

		else if (directories.length > 0 && !isEmpty(directories[0]) && index.length > 1
				&& index[1] != -1) {
			rsi.activeImage = cache ? cacheImage(directories[0], index[1])
					: customImage(directories[0], index[1]);
			rsi.activeImageName = directories[0];
			rsi.activeImageIndex = index[1];
		}
	}
	
	public static void setMediaTypes(int id, int[] type, int[] model) {
		IfType rsi = get(id);
		
		if (type.length > 0 && type[0] != -1
				&& model.length > 0 && model[0] != -1) {
			rsi.modelType = type[0];
			rsi.modelID = model[0];
		}
		
		if (type.length > 1 && type[0] != -1
				&& model.length > 1 && model[1] != -1) {
			rsi.activeModelType = type[1];
			rsi.activeModelID = model[1];
			
		} else if (type.length > 0 && type[0] != -1
				&& model.length > 1 && model[1] != -1) {
			rsi.activeModelType = type[0];
			rsi.activeModelID = model[1];
		}
	}

	/* Methods for containers */

	public static void container(int id, int width, int height) {
		synchronized (LOCK) {
		create(id, 0);
		setBounds(id, width, height);
		totalChildren(0, get(id));
		}
	}

	public static void container(int id, int width, int height, int scroll) {
		container(id, width, height);
		get(id).scrollableHeight = height + scroll;
	}

	/* Methods for inventories */
	
	public static void inventory(int id) {
		create(id, 2);
		IfType rsi = get(id);
		rsi.inventorySlotObjID = new int[0];
		rsi.inventorySlotObjCount = new int[0];
		rsi.inventoryDraggable = false;
		rsi.inventoryInteractable = false;
		rsi.inventoryUsable = false;
		rsi.inventoryMoveReplaces = false;
		rsi.inventoryMarginX = 0;
		rsi.inventoryMarginY = 0;
        rsi.inventorySlotOffsetX = new int[20];
        rsi.inventorySlotOffsetY = new int[20];
        rsi.inventorySlotImage = new Image24[20];
        rsi.inventorySlotImageName = new String[20];
        rsi.inventorySlotImageIndex = new int[20];
		rsi.inventoryOptions = new String[5];
        rsi.spellAction = "";
        rsi.spellName = "";
        rsi.spellFlags = 0;

        rsi.font = fonts[0];
		rsi.fontID = 0;
		rsi.shadow = false;
		rsi.color = 0;
	}

	/* Methods for boxes */

	public static void box(int id) {
		create(id, 3);
		get(id).fill = false;
		setColors(id, new int[] { -1, -1, -1, -1 });
	}

	public static void box(int id, int width, int height, int[] colors) {
		create(id, 3);
		setBounds(id, width, height);
		setColors(id, colors);
	}

	public static void box(int id, int width, int height, byte alpha, int[] colors) {
		box(id, width, height, colors);
		get(id).transparency = alpha;
	}

	public static void box(int id, int width, int height, boolean filled, int[] colors) {
		box(id, width, height, colors);
		get(id).fill = filled;
	}

	public static void box(int id, int width, int height, byte alpha, boolean filled, int[] colors) {
		box(id, width, height, alpha, colors);
		get(id).fill = filled;
	}

	/* Methods for texts */

	public static void text(int id) {
		create(id, 4);
		setColors(id, new int[] { -1, -1, -1, -1 });
		IfType rsi = get(id);
		rsi.text = "";
		rsi.activeText = "";
		rsi.font = fonts[0];
		rsi.fontID = 0;
		rsi.center = false;
		rsi.shadow = false;
	}

	public static void text(int id, String text, int fontId, int[] colors) {
		create(id, 4);
		setColors(id, colors);
		IfType rsi = get(id);
		rsi.text = text;
		rsi.activeText = "";
		rsi.font = fonts[fontId];
		rsi.fontID = fontId;
		rsi.shadow = true;
		setBounds(id, 4);
	}

	public static void text(int id, String text, int fontStyle, boolean[] centerShadow, int[] colors) {
		text(id, text, fontStyle, colors);
		IfType rsi = get(id);
		rsi.center = centerShadow[0];
		rsi.shadow = centerShadow[1];
	}

	public static void text(int id, String[] text, int fontStyle, int[] colors) {
		text(id, text[0], fontStyle, colors);
		get(id).activeText = text[1];
	}

	public static void text(int id, String[] text, int fontStyle, boolean[] centerShadow, int[] colors) {
		text(id, text[0], fontStyle, centerShadow, colors);
		get(id).activeText = text[1];
	}

	/* Methods for sprite's */

	public static void sprite(int id) {
		create(id, 5);
		IfType rsi = get(id);
		rsi.image = null;
		rsi.imageName = "";
		rsi.imageIndex = -1;
		rsi.activeImage = null;
		rsi.activeImageName = "";
		rsi.activeImageIndex = -1;
	}

	public static void sprite(int id, boolean cache, String directory, int sprite) {
		create(id, 5);
		setSprites(id, cache, new String[] { directory }, new int[] { sprite });
		setBounds(id, 5);
	}

	public static void sprite(int id, boolean cache, String[] directory, int[] sprites) {
		create(id, 5);
		setSprites(id, cache, directory, sprites);
		setBounds(id, 5);
	}

	/* Methods for models */

	public static void model(int id) {
		create(id, 6);
		IfType rsi = get(id);
		rsi.modelType = -1;
		rsi.modelID = -1;
		rsi.activeModelType = -1;
		rsi.activeModelID = -1;
		rsi.seqID = -1;
		rsi.activeSeqID = -1;
		rsi.modelZoom = 128;
		rsi.modelPitch = 256;
		rsi.modelYaw = 64;
	}

	public static void model(int id, int[] type, int[] model, int zoom) {
		create(id, 6);
		IfType rsi = get(id);
		setMediaTypes(id, type, model);
		rsi.modelZoom = zoom;
		rsi.modelPitch = 256;
		rsi.modelYaw = 64;
	}

	public static void model(int id, int[] type, int[] model, int zoom, int[] rotation) {
		model(id, type, model, zoom);
		IfType rsi = get(id);
		rsi.modelPitch = (2047 / 360) * rotation[0];
		rsi.modelYaw = (2047 / 360) * rotation[1];
	}

	public static void model(int id, int[] type, int[] model, int[] anim, int zoom, int[] rotation) {
		model(id, type, model, zoom, rotation);
		IfType rsi = get(id);
		rsi.seqID = anim[0];
		rsi.activeSeqID = anim[1];
	}

	/* Methods for item lists */
	
	public static void itemList(int id) {
		create(id, 7);
		IfType rsi = get(id);
		rsi.inventorySlotObjID = new int[0];
		rsi.inventorySlotObjCount = new int[0];
		rsi.center = false;
		rsi.font = fonts[0];
		rsi.fontID = 0;
		rsi.shadow = false;
		rsi.color = 0;
		rsi.inventoryMarginX = 0;
		rsi.inventoryMarginY = 0;
		rsi.inventoryInteractable = false;
		rsi.inventoryOptions = new String[5];
	}

	/* Methods for tool-tips */

	public static void tooltip(int id) {
		create(id, 8);
		get(id).tooltip = get(id).spellAction = "";
	}

	public static void tooltip(int id, int width, int height, String text) {
		create(id, 8);
		setBounds(id, width, height);
		get(id).tooltip = get(id).spellAction = text;
	}

	/* Methods for packing */

	public static int getModelId(int type, int media) {
        if (type == 1)
        	return media;
        if (type == 4)
        	return ObjType.get(media).modelID;
        return 0;
	}

	public static void export(String dir, IfType[] rsi) throws IOException {
		Buffer out = new Buffer(new byte[999999]);
		out.write16(rsi.length > 1 ? -1 : rsi[0].id);
		Set<Integer> written = new HashSet<>();
		for (IfType rsi1 : rsi)
			parse(rsi1, out, written);

		FileOperations.writeFile(dir, out);
		System.out.println("Exported to " + dir);
	}

	public static byte[] toData() {
		Buffer out = parseAll();
		byte[] data = new byte[out.position];
		System.arraycopy(out.data, 0, data, 0, out.position);
		return data;
	}

	public static void packToData(String dir) throws IOException {
		Buffer out = parseAll();
		FileOperations.writeFile(dir, out);
		System.out.println("Packed to " + dir);
	}

	/**
	 * Writes an interface and everything inside it, each once: a missing child is skipped, and a
	 * container that (wrongly) contains itself cannot recurse forever.
	 */
	public static Buffer parse(IfType parent, Buffer out) {
		return parse(parent, out, new HashSet<>());
	}

	private static Buffer parse(IfType iface, Buffer out, Set<Integer> written) {
		if (iface == null || !written.add(iface.id))
			return out;

		getDataFor(iface, out);
		if (iface.type == 0 && iface.childID != null)
			for (int childID : iface.childID)
				parse(get(childID), out, written);
		return out;
	}

	public static Buffer parseAll() {
		Buffer out = new Buffer(new byte[9999999]);

		int length = 0;
		for (int abc = IfType.instances.length - 1; abc > -1; abc--)
			if (get(abc) != null) {
				length = abc + 1;
				System.out.println("interface cache length: " + length);
				break;
			}

		out.write16(length);
		for (int abc = 0; abc < length; abc++)
			getDataFor(get(abc), out);

		return out;
	}

	public static Buffer getDataFor(IfType rsi, Buffer out) {
		if (rsi == null)
			return out;

		int parent = rsi.parentID;
		if (rsi.parentID != -1) {
			out.write16(65535);
			out.write16(parent);
			out.write16(rsi.id);
		} else
			out.write16(rsi.id);

		out.write8(rsi.type);
		out.write8(rsi.optionType);
		out.write16(rsi.contentType);
		out.write16(rsi.width);
		out.write16(rsi.height);
		out.write8(rsi.transparency);
		if (rsi.delegateHover != -1)
			writeSpaceSaver(out, rsi.delegateHover);
		else
			out.write8(0);

		int valuesLength = 0;

		if (rsi.scriptComparator != null)
			valuesLength = rsi.scriptComparator.length;

		// Each comparison pairs a comparator with an operand.
		int operandCount = rsi.scriptOperand == null ? 0 : rsi.scriptOperand.length;
		if (valuesLength != operandCount)
			throw new IllegalStateException("Interface " + rsi.id + " has " + valuesLength
					+ " compare types but " + operandCount + " required values");

		out.write8(valuesLength);
		if (valuesLength > 0)
			for (int i = 0; i < valuesLength; i++) {
				out.write8(rsi.scriptComparator[i]);
				out.write16(rsi.scriptOperand[i]);
			}

		valuesLength = 0;

		if (rsi.scripts != null)
			valuesLength = rsi.scripts.length;

		out.write8(valuesLength);
		if (valuesLength > 0)
			for (int l1 = 0; l1 < valuesLength; l1++) {
				int i3 = rsi.scripts[l1].length;
				out.write16(i3);
				for (int l4 = 0; l4 < i3; l4++)
					out.write16(rsi.scripts[l1][l4]);

			}

		if (rsi.type == 0) {
			out.write16(rsi.scrollableHeight);
			out.write8(rsi.hide ? 1 : 0);
			out.write16(rsi.childID.length);
			for (int i = 0; i < rsi.childID.length; i++) {
				out.write16(rsi.childID[i]);
				out.write16(rsi.childX[i]);
				out.write16(rsi.childY[i]);
			}
		} else if (rsi.type == 1) {
			out.write16(0);
			out.write8(0);
		} else if (rsi.type == 2) {
			out.write8(rsi.inventoryDraggable ? 1 : 0);
			out.write8(rsi.inventoryInteractable ? 1 : 0);
			out.write8(rsi.inventoryUsable ? 1 : 0);
			out.write8(rsi.inventoryMoveReplaces ? 1 : 0);
			out.write8(rsi.inventoryMarginX);
			out.write8(rsi.inventoryMarginY);
			for (int i = 0; i < 20; i++) {
				out.write8(rsi.inventorySlotImage[i] == null ? 0 : 1);
				if (rsi.inventorySlotImage[i] != null) {
					out.write16(rsi.inventorySlotOffsetX[i]);
					out.write16(rsi.inventorySlotOffsetY[i]);
					out.writeString(rsi.inventorySlotImageName[i] + "," + rsi.inventorySlotImageIndex[i]);
				}
			}				
			for (int i = 0; i < 5; i++)
				if (rsi.inventoryOptions[i] != null)
					out.writeString(rsi.inventoryOptions[i]);
				else
					out.writeString("");

		} else if (rsi.type == 3)
			out.write8(rsi.fill ? 1 : 0);

		if (rsi.type == 4 || rsi.type == 1) {
			out.write8(rsi.center ? 1 : 0);
			out.write8(rsi.fontID);
			out.write8(rsi.shadow ? 1 : 0);
		}
		if (rsi.type == 4) {
			out.writeString(rsi.text);
			out.writeString(rsi.activeText);
		}
		if (rsi.type == 1 || rsi.type == 3 || rsi.type == 4)
			out.write32(rsi.color);
		if (rsi.type == 3 || rsi.type == 4) {
			out.write32(rsi.activeColor);
			out.write32(rsi.hoverColor);
			out.write32(rsi.activeHoverColor);
		}
		if (rsi.type == 5) {
			if (rsi.image != null)
				if (rsi.imageName != null && rsi.imageIndex != -1)
					out.writeString(rsi.imageName + "," + rsi.imageIndex);
				else
					out.writeString("");
			else
				out.writeString("");

			if (rsi.activeImage != null)
				if (rsi.activeImageName != null && rsi.activeImageIndex != -1)
					out.writeString(rsi.activeImageName + "," + rsi.activeImageIndex);
				else
					out.writeString("");
			else
				out.writeString("");

		} else if (rsi.type == 6) {
			// The format stores plain model IDs, so other model types (items) are converted.
			writeModel(out, rsi.modelType, rsi.modelID);
			writeModel(out, rsi.activeModelType, rsi.activeModelID);

			if (rsi.seqID > 0)
				writeSpaceSaver(out, rsi.seqID);
			else
				out.write8(0);						

			if (rsi.activeSeqID > 0)
				writeSpaceSaver(out, rsi.activeSeqID);
			else
				out.write8(0);						

			out.write16(rsi.modelZoom);
			out.write16(rsi.modelPitch);
			out.write16(rsi.modelYaw);

		} else if (rsi.type == 7) {
			out.write8(rsi.center ? 1 : 0);
			out.write8(rsi.fontID);
			out.write8(rsi.shadow ? 1 : 0);
			out.write32(rsi.color);
			out.write16(rsi.inventoryMarginX);
			out.write16(rsi.inventoryMarginY);
			out.write8(rsi.inventoryInteractable ? 1 : 0);
			for (int i = 0; i < 5; i++)
				if (rsi.inventoryOptions[i] != null)
					out.writeString(rsi.inventoryOptions[i]);
				else
					out.writeString("");
		}

		if (rsi.optionType == 2 || rsi.type == 2) {
			out.writeString(rsi.spellAction);
			out.writeString(rsi.spellName);
			out.write16(rsi.spellFlags);
		}

		if (rsi.type == 8) {
			out.writeString(rsi.tooltip);
//			out.writeString("");
		}

		if (rsi.optionType == 1 || rsi.optionType == 4 || rsi.optionType == 5 || rsi.optionType == 6)
			out.writeString(rsi.option);
		return out;
	}


	/* Loading, images and encoding */

	private static boolean isEmpty(String s) {
		return s == null || s.isEmpty();
	}

	/** Remembers the fonts and media archive that interfaces are drawn with. */
	public static void init(BitmapFont[] fonts, FileArchive media) {
		Rspsi.fonts = fonts;
		Rspsi.media = media;
	}

	/**
	 * Replaces every interface with the ones in a whole interface data file (the "data" entry
	 * of the interface archive), keeping {@link #EXTRA_IDS} free IDs after them.
	 */
	public static void unpackAll(byte[] data) {
		synchronized (LOCK) {
			IfType[] previous = IfType.instances;
			try {
				Buffer in = new Buffer(data);
				int count = in.readU16();
				IfType.instances = new IfType[count + EXTRA_IDS];
				IfType.decode(in, fonts, media);
			} catch (RuntimeException e) {
				IfType.instances = previous; // not valid interface data: keep what was loaded
				throw new IllegalArgumentException("Not a valid interface data file", e);
			}
		}
	}

	/**
	 * Reads interfaces from the buffer's position to its end, replacing any with the same IDs.
	 * If the data is not valid, no interface is changed.
	 */
	public static void unpack(Buffer in) {
		synchronized (LOCK) {
			IfType[] previous = IfType.instances.clone();
			try {
				IfType.decode(in, fonts, media);
			} catch (RuntimeException e) {
				IfType.instances = previous;
				throw new IllegalArgumentException("Not a valid interface file", e);
			}
		}
	}

	/** An image from the media archive, or null if it has no such image. */
	public static Image24 cacheImage(String name, int index) {
		return media == null ? null : IfType.getImage(index, media, name);
	}

	/**
	 * A PNG from {@link #CUSTOM_IMAGE_DIR}, named by {@code name} (with or without
	 * {@link #CUSTOM_PREFIX}), or null if it cannot be read. The index is not used.
	 */
	public static Image24 customImage(String name, int index) {
		String file = name.replace(CUSTOM_PREFIX, "");
		return customImages.computeIfAbsent(file, f -> loadImage(Path.of(CUSTOM_IMAGE_DIR, f + ".png")));
	}

	/** An image for an interface's image name and index: a custom PNG or one from the media archive. */
	public static Image24 image(String name, int index) {
		if (name == null || index == -1)
			return null;
		return name.startsWith(CUSTOM_PREFIX) ? customImage(name, index) : cacheImage(name, index);
	}

	/** Reads a PNG, GIF or JPEG file into an image, or returns null if it cannot be read. */
	public static Image24 loadImage(Path file) {
		try {
			Image24 image = new Image24(Files.readAllBytes(file), Main.workspace);
			return image.pixels == null ? null : image;
		} catch (IOException e) {
			System.err.println("Could not read image " + file + ": " + e);
			return null;
		}
	}

	/** Writes an interface model as a plain model ID, or "no model" (0) if it has none. */
	private static void writeModel(Buffer out, int type, int id) {
		int model = (type != -1 && id > 0) ? getModelId(type, id) : 0;
		if (model > 0)
			writeSpaceSaver(out, model);
		else
			out.write8(0);
	}

	/** Writes a value the way the interface format stores optional IDs: high byte + 1, then low byte. */
	private static void writeSpaceSaver(Buffer out, int value) {
		out.write8((value >> 8) + 1);
		out.write8(value);
	}

}
