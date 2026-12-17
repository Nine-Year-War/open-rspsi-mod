/*
 * To change this template, choose Tools | Templates
 * and open the template in the editor.
 */

package rspsi;

import java.io.*;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;

import javax.swing.*;


import rspsi.client.*;
import rspsi.client.graphics.Sprite;
import com.jagex.cache.Archive;
import rspsi.gui.Menu;
import rspsi.gui.ProcessManager;
import rspsi.gui.WindowManager;
import rspsi.gui.Workspace;
import rspsi.io.FileOperations;

/**
 *
 * @author Benjamin
 */
public class Main {

	private boolean shouldOpenJar() {
		return WindowManager.isRefreshButtonClicked(); // Return true if the refresh button was clicked
	}
	public static JFrame frame;
    public static Workspace workspace;
	public static Main instance2;
    public static String browseDir = "./";
    public static String referenceDir = "./";
    public static Sprite reference = null;
    public static boolean showReference = false;

    public static boolean outline = false;
    public static boolean shaded = false;
    public static boolean emulating;
    public static boolean magnifierOpen;
    public static int region = 0; /** Screen * Inventory * Chatbox * Fullscreen **/

    public static int[] editingID = new int[] { -1 };
    public static int[] editingLayers = new int[] { -1 };
    public static int[] parentLayers = new int[] { -1 };
    public static Interface topParent = null;
    public static Interface[] editing = null;
    public static Interface[] editingParents = null;

    public static Workspace getWorkspace() {
    	return workspace;
    }

    public static void main(String[] args) {
		instance2 = new Main(); // Create an instance of Main
instance2.reopenWindow();

	}


	public Main() {
		try {
			UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
			java.awt.EventQueue.invokeLater(new Runnable() {
				public void run() {
					workspace = new Workspace();
					workspace.getFrame().addWindowListener(new java.awt.event.WindowAdapter() {
						@Override
						public void windowClosing(java.awt.event.WindowEvent e) {
							workspace.menu.file.exit();
						}
					});
				}
			});
		} catch(Exception e) {
			e.printStackTrace();
		}}
	public static void load(int id) {
		Interface rsi = Interface.interfaceCache[id];

		editingID = new int[] { id };
		editingLayers = new int[] { -1 };
		parentLayers = new int[] { -1 };
		topParent = rsi;
		editing = new Interface[] { rsi };
		editingParents = new Interface[] { rsi };

		updateRegion(region);
		workspace.getTree().updateTree(0);
	}
	public void closeWindow() {
		// Your close window logic here
		// For example:
		if (workspace != null && workspace.getFrame() != null) {
			workspace.getFrame().dispose(); // Close the window
		}
	}


	public static void reopenWindow() {
		if (instance2 != null && instance2.shouldOpenJar()) {
			try {
				// Launch scape-editor.jar using ProcessBuilder
				ProcessBuilder pb = new ProcessBuilder(ProcessManager.javaExecutable(), "-jar", "BenjarRSPSi.main.jar");
				pb.directory(new File("./")); // Set the correct directory path
				pb.start();
				System.out.println("scape-editor.jar opened successfully.");

				// Reset the flag after opening the jar file
				WindowManager.setRefreshButtonClicked(false);
				System.out.println("Refresh button state reset to: " + WindowManager.isRefreshButtonClicked());

				// Now, terminate all Java subprocesses except the main process
				killSecondJavaProcess();
			} catch (IOException ex) {
				ex.printStackTrace();
			}
		}
	}

	private static void killSecondJavaProcess() {
		ProcessManager.restartApplication();
	}





















	public static void resetArrays(int length) {
		editingID = new int[length];
		editingLayers = new int[length];
		parentLayers = new int[length];
		editing = new Interface[length];
		editingParents = new Interface[length];
	}

    public static void setMedia(String dir) {
    	if (dir.equals(""))
    		Interface.archive_rsi = workspace.streamLoaderForName(4, "2d graphics", "media");

    	else if (new File(dir).exists())
    		try {
    	    	System.out.println("Setting media: " + dir);
    	    	Interface.archive_rsi = new Archive(FileOperations.readFile(dir));
    		} catch (Exception e) {
    			e.printStackTrace();
    		}

    	else
    		workspace.promptForNotice("Could not find the file: " + dir);
    }

    public static void updateRegion(int newRegion) {
    	region = newRegion;
		workspace.clearAllInterfaces();
		switch (newRegion) {
		case 0:
			workspace.openInterfaceID = topParent.parentId;
			break;
		case 1:
			workspace.invInterfaceID = topParent.parentId;
			break;
		case 2:
			workspace.backDialogID = topParent.parentId;
			break;
		case 3:
			String[] s = workspace.promptForInput("Set Region",
					new String[] { "Set Overlay Interface: (not needed)" }, 1, 1);

			if (s != null) {
				Interface rsi = Interface.interfaceCache[Integer.parseInt(s[0])];
		    	if (rsi == null)
					workspace.promptForNotice("Overlay Interface is null, cannot load.");

		    	else if (rsi.type != 0) {
		    		workspace.promptForNotice("Must load a parent/container.\nLoaded parent of " + rsi.parentId + ".");
					workspace.openInterfaceID = rsi.parentId;

		    	} else
					workspace.openInterfaceID = rsi.parentId;
			}
			workspace.fullscreenInterfaceID = topParent.parentId;
			break;
		default:
			Main.workspace.openInterfaceID = topParent.parentId;
			break;
		}
		Main.workspace.updateInterfaces();
    }
}
