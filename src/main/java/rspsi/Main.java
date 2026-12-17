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


import client.FileArchive;
import client.IfType;
import client.Image24;
import rspsi.gui.Menu;
import rspsi.gui.Workspace;
import rspsi.io.FileOperations;

/**
 *
 * @author Benjamin
 */
public class Main {

	public static JFrame frame;
    public static Workspace workspace;
	public static Main instance2;
    public static String browseDir = "./";
    public static String referenceDir = "./";
    public static Image24 reference = null;
    public static boolean showReference = false;

    public static boolean outline = false;
    public static boolean shaded = false;
    public static boolean emulating;
    public static boolean magnifierOpen;
    public static int region = 0; /** Screen * Inventory * Chatbox * Fullscreen **/

    public static int[] editingID = new int[] { -1 };
    public static int[] editingLayers = new int[] { -1 };
    public static int[] parentLayers = new int[] { -1 };
    public static IfType topParent = null;
    public static IfType[] editing = null;
    public static IfType[] editingParents = null;

    public static Workspace getWorkspace() {
    	return workspace;
    }

    public static void main(String[] args) {
		instance2 = new Main();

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
		IfType rsi = Rspsi.get(id);
		if (rsi == null)
			return;

		editingID = new int[] { id };
		editingLayers = new int[] { -1 };
		parentLayers = new int[] { -1 };
		topParent = rsi;
		editing = new IfType[] { rsi };
		editingParents = new IfType[] { rsi };

		updateRegion(region);
		workspace.getTree().updateTree(0);
	}





















	public static void resetArrays(int length) {
		editingID = new int[length];
		editingLayers = new int[length];
		parentLayers = new int[length];
		editing = new IfType[length];
		editingParents = new IfType[length];
	}

    public static void setMedia(String dir) {
    	if (dir.equals(""))
    		Rspsi.media = workspace.archiveMedia;

    	else if (new File(dir).exists())
    		try {
    	    	System.out.println("Setting media: " + dir);
    	    	Rspsi.media = new FileArchive(FileOperations.readFile(dir));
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
			workspace.viewportInterfaceID = topParent.parentID;
			break;
		case 1:
			workspace.sidebarInterfaceID = topParent.parentID;
			break;
		case 2:
			workspace.chatInterfaceID = topParent.parentID;
			break;
		case 3:
			String[] s = workspace.promptForInput("Set Region",
					new String[] { "Set Overlay Interface: (not needed)" }, 1, 1);

			if (s != null) {
				IfType rsi = Rspsi.get(Integer.parseInt(s[0]));
		    	if (rsi == null)
					workspace.promptForNotice("Overlay Interface is null, cannot load.");

		    	else if (rsi.type != 0) {
		    		workspace.promptForNotice("Must load a parent/container.\nLoaded parent of " + rsi.parentID + ".");
					workspace.viewportInterfaceID = rsi.parentID;

		    	} else
					workspace.viewportInterfaceID = rsi.parentID;
			}
			workspace.fullscreenInterfaceID = topParent.parentID;
			break;
		default:
			Main.workspace.viewportInterfaceID = topParent.parentID;
			break;
		}
		Main.workspace.updateInterfaces();
    }
}
