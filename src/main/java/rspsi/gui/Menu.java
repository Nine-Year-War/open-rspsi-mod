package rspsi.gui;

import java.awt.*;
import java.awt.event.*;
import javax.swing.*;
import java.awt.event.*;
import javax.swing.ImageIcon;
import javax.swing.*;


import rspsi.*;
import rspsi.client.Interface;
import rspsi.client.client;
import rspsi.client.sign.signlink;
import rspsi.gui.menu.*;

import static rspsi.Main.workspace;
import static rspsi.Rspsi.get;

public class Menu extends JMenuBar implements ActionListener {
	signlink signlink = new signlink();

	private JButton refreshButton;


	public Workspace getWorkspace() {
		return workspace;
	}

	ImageIcon icon = new ImageIcon("./Images/refresh.png");
	private JCheckBox toRsiFileRadioButton;
	private JCheckBox duplicateRadioButton;
	public static boolean saveEnabled = false; // Flag to control saving

	public static boolean saveEnabled2 = false; // Flag to control saving

	public void toggleSaveEnabled() {
		saveEnabled = !saveEnabled;
		if (saveEnabled) {
			System.out.println("Saving enabled to ./Saves");
			// Optionally, update UI or perform other actions as needed
		} else {
			System.out.println("Saving disabled");
			// Optionally, perform any cleanup or update UI if needed
		}
	}

	public void toggleSaveEnabled2() {
		saveEnabled2 = !saveEnabled2;
		if (saveEnabled2) {
			System.out.println("Saving enabled to Saves folder");
			// Optionally, update UI or perform other actions as needed
		} else {
			System.out.println("Saving disabled");
			// Optionally, perform any cleanup or update UI if needed
		}
	}

	/**
	 * Finds a check box menu item by its label, searching every menu and submenu. Menus are
	 * looked up by name rather than position, so adding to the menu bar cannot break this.
	 */
	public JCheckBox findCheckBox(String label) {
		for (int i = 0; i < getMenuCount(); i++) {
			JCheckBox found = findCheckBox(getMenu(i), label);
			if (found != null)
				return found;
		}
		throw new IllegalStateException("No menu check box labelled \"" + label + "\"");
	}

	/** Finds a top-level menu by its label, or returns null. */
	public JMenu findMenu(String label) {
		for (int i = 0; i < getMenuCount(); i++) {
			JMenu menu = getMenu(i);
			if (menu != null && label.equals(menu.getText()))
				return menu;
		}
		return null;
	}

	private static JCheckBox findCheckBox(JMenu menu, String label) {
		if (menu == null)
			return null;
		for (Component component : menu.getMenuComponents()) {
			if (component instanceof JCheckBox box && label.equals(box.getText()))
				return box;
			if (component instanceof JMenu submenu) {
				JCheckBox found = findCheckBox(submenu, label);
				if (found != null)
					return found;
			}
		}
		return null;
	}

	private int findMenuItemIndex(JMenu menu, String itemName) {
		Component[] menuComponents = menu.getMenuComponents();
		for (int i = 0; i < menuComponents.length; i++) {
			if (menuComponents[i] instanceof JMenuItem) {
				JMenuItem menuItem = (JMenuItem) menuComponents[i];
				if (menuItem.getText().equals(itemName)) {
					return i;
				}
			}
		}
		return -1;
	}        //JButton refreshButton = new JButton(icon);

	public Menu(Workspace workspace) {
		super();

		// Create the image button
		refreshButton = new JButton(icon);
		refreshButton.addActionListener(this); // Add an action listener to refreshButton
		// Add the image button to the menu bar at index 0
		refreshButton.setActionCommand("Refresh");
		add(refreshButton, 0);

		// Add the image button to the menu bar at index 0

		if (icon != null) {
			refreshButton.setActionCommand("Refresh");
			// Add the image button to the menu bar at index 0
			add(refreshButton, 0);

		} else {
			System.err.println("Tools menu not found!");
		}
		toRsiFileRadioButton = new JCheckBox("Backup Modifications to RSI File...");
		toRsiFileRadioButton.addActionListener(this);

		for (int abc = 0; abc < menuNames.length; abc++)
			if (!menuNames[abc].contains("/")) {
				String menuName = menuNames[abc].substring(6);
				JMenu menu = setMenu(new JMenu(menuName), abc);
				menu = setItems(menu, abc);
				add(menu);
			}

		setFocusable(true);
		this.workspace = workspace;
		file = new File(workspace);
		edit = new Edit(workspace);
		view = new View(workspace);
		insert = new Insert(workspace);

		toRsiFileRadioButton = new JCheckBox("Backup Modifications to RSI File...");
		toRsiFileRadioButton.addActionListener(this);

		duplicateRadioButton = new JCheckBox("Backup Modifications to DAT File...");
		duplicateRadioButton.addActionListener(this);

		JMenu toolsMenu1 = findMenu("Tools");
		if (toolsMenu1 != null) {
			toolsMenu1.add(toRsiFileRadioButton);
			toolsMenu1.add(duplicateRadioButton);
		} else {
			System.err.println("Tools menu not found!");
		}
	}

	public static void main(String[] args) {
		// Add debugging output here
		for (int i = 0; i < itemIndexes.length; i++) {
			int index = itemIndexes[i];
			if (index >= 0 && index < menuItems.length) {
				System.out.println("Index: " + index + ", Item: " + menuItems[index]);
			} else {
				System.out.println("Invalid Index: " + index);
			}
		}
	}

	private JMenu setMenu(JMenu menu, int pos) {
		for (int abc = 0; abc < menuNames.length; abc++) {
			String menuPath = menuNames[abc].substring(6);
			String parentPath = menuNames[pos].substring(6);

			if ((menuPath.contains("/") ? menuPath.substring(0, menuPath.lastIndexOf("/")).equals(parentPath) : menuPath.startsWith(parentPath))
					&& menuPath.length() > parentPath.length()) {

				String menuName = menuPath.substring(menuPath.lastIndexOf("/") + 1);
				JMenu childMenu = setMenu(new JMenu(menuName), abc);
				childMenu = setItems(childMenu, abc);

				menu.add(childMenu);
			}
		}
		return menu;
	}

	private JMenu setItems(JMenu menu, int pos) {
		for (int abc = 0; abc < menuItems.length; abc++) {
			String itemPath = menuItems[abc].substring(6);
			String parentPath = menuNames[pos].substring(6);

			if (itemPath.substring(0, itemPath.lastIndexOf("/")).equals(parentPath) && itemPath.length() > parentPath.length()) {

				String itemName = itemPath.substring(itemPath.lastIndexOf("/") + 1);
				String itemType = menuItems[abc].substring(0, 6);
				if (itemType.equals("[CBOX]")) {
					JCheckBox menuItem = new JCheckBox(itemName);
					menuItem.addActionListener(this);
					menu.add(menuItem, itemIndexes[abc]);
				} else if (itemType.equals("[ITEM]")) {
					JMenuItem menuItem = new JMenuItem(itemName);
					menuItem.addActionListener(this);
					menu.add(menuItem, itemIndexes[abc]);
				} else if (itemType.equals("[SEPE]"))
					menu.insertSeparator(itemIndexes[abc]);
			}
		}
		return menu;
	}


	public void actionPerformed(ActionEvent evt) {
		String cmd = evt.getActionCommand();

		if (cmd != null && cmd.equals("Refresh")) {
			// Define custom button labels
			Object[] options = {"Refresh & Save", "Refresh", "Cancel"};

			// Show a dialog with custom options
			int response = JOptionPane.showOptionDialog(
					null,
					"Refresh application to reflect changes made in Scape Editor?",
					"Confirm Refresh",
					JOptionPane.YES_NO_CANCEL_OPTION,
					JOptionPane.QUESTION_MESSAGE,
					null,
					options,
					options[0]
			);

			if (response == JOptionPane.YES_OPTION) {
				// Only restart once the work is safely saved (nothing to save if nothing is loaded).
				if (Main.topParent != null
						&& !(SaveChanges.exportRsi2(0, SaveChanges.SAVES_DIR) && SaveChanges.toFile2())) {
					workspace.promptForNotice("Could not save your work to the Saves folder, so RSPSi was not refreshed."
							+ "\nSee the console for details.");
					return;
				}
				restart();
			} else if (response == JOptionPane.NO_OPTION) {
				restart();
			}
			return;
		}







		/**File menu**/
            if (cmd.equals("New"))
            	file.newInterface();

            if (cmd.equals("From Cache"))
            	file.fromCache();

            if (cmd.equals("From Cache File"))
            	file.fromFile();

            if (cmd.equals("Import"))
            	file.importRsi();

            if (cmd.equals("To Cache"))
            	file.toCache();

            if (cmd.equals("To Cache File"))
            	file.toFile();

            if (cmd.equals("Export"))
            	file.exportRsi(0);

            if (cmd.equals("Exit"))
            	file.exit();

            /**Edit menu**/
            if (cmd.equals("Undo"))
            	edit.undo();

            if (cmd.equals("Move"))
            	edit.move();

            if (cmd.equals("Resize"))
            	edit.resize();
			if (cmd.equals("Cache Editor"))
				edit.toEditor();
            if (cmd.equals("Bounds()"))
            	edit.bounds();

            if (cmd.equals("Font"))
            	edit.font();

            if (cmd.equals("Color"))
            	edit.color();

            if (cmd.equals("Move To Top"))
            	edit.moveToTop();

            if (cmd.equals("Move To..."))
            	edit.moveTo();

            if (cmd.equals("Move To Bottom"))
            	edit.moveToBottom();

            if (cmd.equals("Duplicate"))
            	edit.duplicate();

            if (cmd.equals("Remove"))
            	edit.remove();

            /**View menu**/
            if (cmd.equals("Reference"))
            	view.reference();

            if (cmd.equals("Outline"))
            	view.outline();

            if (cmd.equals("    - Shaded"))
            	view.shaded();

            if (cmd.equals("Set Reference"))
            	view.setReference();

            if (cmd.equals("Set Region"))
            	view.setRegion();

            /**Interface menu**/
            if (cmd.equals("Existing Object"))
            	insert.existingObject();

            if (cmd.equals("New Object"))
            	insert.newObject();

            if (cmd.equals("Fix IDs()"))
            	Rspsi.fixIDs();

            if (cmd.equals("Export Selected"))
            	file.exportRsi(1);

            /**Tools menu**/
            if (cmd.equals("Magnifier")) {
            	JCheckBox jcb = findCheckBox("Magnifier");
            	JPanel pane = workspace.getMagnifier().getMagnifier();
            	Main.magnifierOpen = jcb.isSelected();
            	pane.setVisible(jcb.isSelected());
            	workspace.getFrame().pack();

//            	if (!Main.magnifierOpen)
//            		workspace.setMagnifier(new Magnifier());
//            	else
//                	Main.getWorkspace().setMagnifier(null);
//            		workspace.promptForNotice("Magnifier is already open.");

            }

            if (cmd.equals("Values Editor")) {
            	JCheckBox jcb = findCheckBox("Values Editor");
            	JPanel pane = workspace.getValuesEditor().getEditorPane();
            	pane.setVisible(jcb.isSelected());
            	workspace.getFrame().pack();
            }

            if (cmd.equals("Options"))
                new Options();

			if (cmd.equals("Backup Modifications to RSI File...") || cmd.equals("Backup Modifications to DAT File...")) {
				// Toggle the corresponding saveEnabled flag
				if (evt.getSource() instanceof JCheckBox) {
					JCheckBox source = (JCheckBox) evt.getSource();
					if (source == toRsiFileRadioButton) {
						saveEnabled = !saveEnabled;
						if (saveEnabled) {
							System.out.println("Saving enabled to Saves folder for RSI File");
							// Call your saving functionality for RSI file here
							// SaveChanges.exportRsi2(0, "./Saves");
						} else {
							System.out.println("Saving disabled for RSI File");
							// Perform cleanup or update UI as needed
						}
					} else if (source == duplicateRadioButton) {
						saveEnabled2 = !saveEnabled2;
						if (saveEnabled2) {
							System.out.println("Saving enabled to Saves folder for DAT File");
							// Call your saving functionality for DAT file here
							// SaveChanges.exportDat2(0, "./Saves");
						} else {
							System.out.println("Saving disabled for DAT File");
							// Perform cleanup or update UI as needed
						}
					}
				}
			} else {
				// Handle other actions if needed
			}
//            if (cmd.equals("Pack Media"))
//                SpriteCache.packData();

//            /**Dump menu**/
//            if (cmd.equals("Dump Objects"))
//                Dump.ObjectDef();

//            /**Pack menu**/
//            if (cmd.equals("Pack Media"))
//                SpriteCache.writeCache();

	        /**List menu**/
//			if (cmd.equals("Interfaces"))
//                new Xml(signlink.findcachedir() + "list/Interfaces.xml", "item");
//
//			if (cmd.equals("Items"))
//                new Xml(signlink.findcachedir() + "list/Items.xml", "item");
//
//			if (cmd.equals("NPCs"))
//                new Xml(signlink.findcachedir() + "list/Npcs.xml", "entity");
//
//            if (cmd.equals("Objects"))
//                new Xml(signlink.findcachedir() + "list/Objects.xml", "object");

          /**Help menu**/
          if (cmd.equals("Help"))
              workspace.promptForNotice("RSPSi [BETA]!" +
              		"\n" +
              		"\nThis is the first release for the interface editor" +
              		"\ncreated by Benjamin Rea of Rune-Server.org." +
              		"\n" +
              		"\nIf you need help with the program, please post on" +
              		"\nthe release thread. Hopefully somebody will help." +
              		"\n" +
              		"\nPlease note that this IS a beta of the editor, and" +
              		"\ntherefore not all features may work properly or some" +
              		"\nmay be missing comepletely!" +
              		"\n" +
              		"\nIf you find a bug (which nobody else hase mentioned)," +
              		"\nplease report it on the program thread - along with" +
              		"\nyour personal thoughts of it, and any suggestions" +
              		"\n that you may have." +
              		"\n" +
              		"\nThanks for using RSPSi ;)");
        }
        


    /** Relaunches the editor; reports a failure and keeps this window if it cannot. */
    private void restart() {
    	if (!ProcessManager.restartApplication())
    		workspace.promptForNotice("Could not restart RSPSi. See the console for details.");
    }

    public JMenuBar getMenuBar() {
    	return this;
    }

    protected Workspace workspace;
    public File file;
    private Edit edit;
    private View view;
    private Insert insert;

    private static String[] menuNames = new String[] {
	//"[MENU]Refresh",
    	"[MENU]File", "[MENU]File/Load", "[MENU]File/Save",
    	"[MENU]Edit", "[MENU]Edit/Set", "[MENU]Edit/Layer",
    	"[MENU]View",
    	"[MENU]Interface", "[MENU]Interface/Insert",/* "[MENU]Interface/Insert/Preset Object",*/
    	"[MENU]Tools",/* "[MENU]Tools/Lists",*/
    	"[MENU]Help",};

    private static String[] menuItems = new String[] {

    	"[ITEM]File/New",
    	"[SEPE]File/Seperator",
    			"[ITEM]File/Load/From Cache", "[ITEM]File/Load/From Cache File", "[ITEM]File/Load/Import",
    			"[ITEM]File/Save/To Cache", "[ITEM]File/Save/To Cache File", "[ITEM]File/Save/Export",
    	"[SEPE]File/Seperator",
    	"[ITEM]File/Exit",

//    	"[ITEM]Edit/Undo",
//    	"[SEPE]Edit/Seperator",
    	"[ITEM]Edit/Move",
    	"[ITEM]Edit/Resize",
			"[ITEM]Edit/Cache Editor",
    	"[SEPE]Edit/Seperator",

				"[ITEM]Edit/Set/Bounds()",
				"[ITEM]Edit/Set/Font",
				"[ITEM]Edit/Set/Color",

		    	"[ITEM]Edit/Layer/Move To Top",
		    	"[ITEM]Edit/Layer/Move To...",
		    	"[ITEM]Edit/Layer/Move To Bottom",
		    	"[SEPE]Edit/Layer/Seperator",
		    	"[ITEM]Edit/Layer/Duplicate",
		    	"[ITEM]Edit/Layer/Remove",

    	"[CBOX]View/Reference",
    	"[CBOX]View/Outline",
    	"[CBOX]View/    - Shaded",
    	"[SEPE]View/Seperator",
    	"[ITEM]View/Set Reference",
    	"[ITEM]View/Set Region",

    			"[ITEM]Interface/Insert/Existing Object",
		    	"[ITEM]Interface/Insert/New Object",
//		    	"[SEPE]Interface/Insert/Seperator",
//		    	"[ITEM]Interface/Insert/Manage Presets",

		"[ITEM]Interface/Fix IDs()",
		"[SEPE]Interface/Seperator",
		"[ITEM]Interface/Export Selected",

		"[CBOX]Tools/Magnifier",
		"[CBOX]Tools/Values Editor",
		"[SEPE]Tools/Seperator",
		"[ITEM]Tools/Options",
//			"[ITEM]Tools/Cache Editor",
//				"[ITEM]Tools/Lists/Interfaces",
//				"[ITEM]Tools/Lists/Items",
//				"[ITEM]Tools/Lists/NPCs",
//				"[ITEM]Tools/Lists/Objects",
//		"[ITEM]Tools/Pack Media",

    	"[ITEM]Help/Help",
		//	"[ITEM]Refresh Cache",
//		"[SEPE]Help/Seperator",
//    	"[ITEM]Help/About",
//    	"[ITEM]Help/Docs",
//    	"[ITEM]Help/Examples",
    };

    private static int[] itemIndexes = new int[] {

			0, 1, 0, 1, 2, 0, 1, 2, 4, 5, // File
			0, 1, 2, 3, 0, 1, 2, 0, 1, 2, 3, 4, 5, // Edit
			0, 1, 2, 3, 4, 5, // View
			0, 1, 1, 2, 3, // Interface
			0, 1, 2, 3, 0, // Tools
			0, // Help
		//	0, // Refresh Cache
    };

}
