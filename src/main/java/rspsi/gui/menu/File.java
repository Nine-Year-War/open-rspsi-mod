package rspsi.gui.menu;

import java.io.IOException;

import javax.swing.*;

import com.jagex.cache.Archive;
import client.Buffer;
import client.FileArchive;
import client.FileStore;
import client.IfType;
import rspsi.*;
import rspsi.gui.*;
import rspsi.io.FileOperations;

public class File {

	private Workspace workspace;

	public File(Workspace workspace) {
    	this.workspace = workspace;
	}

    public void newInterface() {
    	while (true) {
    		String[] input = workspace.promptForInput("New Interface",
					new String[] { "New ID: (Next free interface: " + Rspsi.getNextFree() + ")" }, 1, 0);
        	if (input == null)
        		return;

    		int id = Integer.parseInt(input[0]);
    		if (!Rspsi.isId(id)) {
    			workspace.promptForNotice("The ID must be from 0 to " + (IfType.instances.length - 1) + ".");
				continue;
    		}

			if (IfType.instances[id] != null) {
				int option = workspace.promptForConfirm("Interface is in use, are you sure you want to use this ID?", JOptionPane.YES_NO_CANCEL_OPTION);
				if (option == JOptionPane.CANCEL_OPTION || option == JOptionPane.CLOSED_OPTION)
					return;
				if (option == JOptionPane.NO_OPTION)
					continue;
			}

			Rspsi.container(id, 512, 334);
			Main.load(id);
			return;
    	}
    }

    public void fromCache() {
		String[] input = workspace.promptForInput("Load From Cache",
    			new String[] { "Interface ID:" }, 1, 0);
    	if (input == null)
    		return;

    	int id = Integer.parseInt(input[0]);
    	IfType rsi = Rspsi.get(id);
    	if (rsi == null)
			workspace.promptForNotice("There is no interface " + id + ".");
    	else if (rsi.type != 0) {
    		workspace.promptForNotice("Must load a parent/container.\nLoaded parent of " + id + ".");
			Main.load(rsi.parentID);
    	} else
    		Main.load(id);
    }

    /** Replaces every interface with those in an interface data (.dat) file. */
    public void fromFile() {
		final JFileChooser fc = new FileChooser(workspace.getFrame(), Main.browseDir, "Open File...");
        fc.addActionListener(evt -> {
			if (!evt.getActionCommand().equalsIgnoreCase("ApproveSelection"))
				return;

			String path = fc.getSelectedFile().getAbsolutePath();
			try {
				// Only once the file has been read do the open interfaces go.
				Rspsi.unpackAll(FileOperations.readFile(path));
			} catch (IOException | IllegalArgumentException e) {
				e.printStackTrace();
				workspace.promptForNotice("Could not load " + path + ":\n" + e.getMessage());
				return;
			}
			Main.topParent = null;
			workspace.getTree().resetTree();
			workspace.getPropSheet().resetSheet();
			workspace.clearAllInterfaces();
			Main.browseDir = fc.getSelectedFile().getParentFile().getAbsolutePath();
		});
    }

    /** Adds the interfaces in an exported (.rsi) file, replacing any with the same IDs, and opens it. */
    public void importRsi() {
		final JFileChooser fc = new FileChooser(workspace.getFrame(), Main.browseDir, "Import Interface...");
        fc.addActionListener(evt -> {
			if (!evt.getActionCommand().equalsIgnoreCase("ApproveSelection"))
				return;

			String path = fc.getSelectedFile().getAbsolutePath();
			int id;
			try {
				Buffer stream = new Buffer(FileOperations.readFile(path));
				id = stream.readU16();
				Rspsi.unpack(stream);
			} catch (IOException | RuntimeException e) {
				e.printStackTrace();
				workspace.promptForNotice("Could not import " + path + ":\n" + e.getMessage());
				return;
			}

			workspace.clearAllInterfaces();
			if (Rspsi.get(id) != null)
				Main.load(id);
			Main.browseDir = fc.getSelectedFile().getParentFile().getAbsolutePath();
		});
    }

    /**
     * Writes every interface into the cache's interface archive, after backing up the interface
     * data the cache holds now to the Saves folder.
     */
    public void toCache() {
    	if (Main.topParent == null) {
			JOptionPane.showMessageDialog(workspace, "Nothing Loaded.");
			return;
		}
    	int option = workspace.promptForConfirm("Write every interface into the cache?\n"
    			+ "The cache's current interfaces are backed up to the Saves folder first.", JOptionPane.YES_NO_OPTION);
    	if (option != JOptionPane.YES_OPTION)
    		return;

		try {
			// Archive 3 of the cache's first store is the interface archive.
			FileStore archives = workspace.filestores[0];
			if (archives == null)
				throw new IOException("The cache is not open");
			byte[] current = archives.read(3);
			if (current == null)
				throw new IOException("The cache has no interface archive");

			String backup = new java.io.File(SaveChanges.SAVES_DIR,
					SaveChanges.getCurrentDateTime() + "_cache_interfaces_backup.dat").getPath();
			Buffer backupData = new Buffer(new FileArchive(current).read("data"));
			backupData.position = backupData.data.length;
			FileOperations.writeFile(backup, backupData);

			Archive archive = new Archive(current);
			archive.updateEntry("data", Rspsi.toData());
			byte[] packed = archive.recompile();
			// As FileStore.write does: overwrite in place, or else append it as a new chain.
			if (!archives.write(packed, 3, packed.length, true)
					&& !archives.write(packed, 3, packed.length, false))
				throw new IOException("Could not write the interface archive to the cache");
			workspace.promptForNotice("Saved to the cache. The previous interfaces are in " + backup + ".");
		} catch (IOException | RuntimeException e) {
			workspace.promptForNotice("Could not save to the cache:\n" + e.getMessage());
			e.printStackTrace();
		}
    }

    public void toFile() {
    	if (Main.topParent == null) {
			JOptionPane.showMessageDialog(workspace, "Nothing Loaded.");
			return;
		}

    	final JFileChooser fc = new FileChooser(workspace.getFrame(), Main.browseDir, "Save File...");
		fc.setDialogType(JFileChooser.SAVE_DIALOG);
        fc.addActionListener(evt -> {
			if (!evt.getActionCommand().equalsIgnoreCase("ApproveSelection"))
				return;

			String path = fc.getSelectedFile().getAbsolutePath();
			path += !path.toLowerCase().endsWith(".dat") ? ".dat" : "";
			try {
				Rspsi.packToData(path);
				Main.browseDir = fc.getSelectedFile().getParentFile().getAbsolutePath();
			} catch (IOException | RuntimeException e) {
				e.printStackTrace();
				workspace.promptForNotice("Could not save " + path + ":\n" + e.getMessage());
			}
		});
    }

    public void exportRsi(final int type) {
    	if (Main.topParent == null) {
			JOptionPane.showMessageDialog(workspace, "Nothing Loaded.");
			return;
		}

    	final JFileChooser fc = new FileChooser(workspace.getFrame(), Main.browseDir, "Export Interface...");
		fc.setDialogType(JFileChooser.SAVE_DIALOG);
        fc.addActionListener(evt -> {
			if (!evt.getActionCommand().equalsIgnoreCase("ApproveSelection"))
				return;

			String path = fc.getSelectedFile().getAbsolutePath();
			path += !path.toLowerCase().endsWith(".rsi") ? ".rsi" : "";
			try {
				Rspsi.export(path, type == 0 ? new IfType[] { Main.topParent } : Main.editing);
				Main.browseDir = fc.getSelectedFile().getParentFile().getAbsolutePath();
			} catch (IOException | RuntimeException e) {
				e.printStackTrace();
				workspace.promptForNotice("Could not export " + path + ":\n" + e.getMessage());
			}
		});
    }

    public void exit() {
    	int option = workspace.promptForConfirm("Are you sure you want to exit?\nAll unsaved editing will be lost.", JOptionPane.YES_NO_CANCEL_OPTION);
    	if (option == 0)
    		System.exit(0);
    }
}
