package rspsi.gui.menu;

import java.awt.event.*;
import java.io.IOException;

import javax.swing.*;

import com.jagex.cache.Archive;
import client.Buffer;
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
    	stages:
    	do {
    		String[] input = workspace.promptForInput("New Interface",
					new String[] { "New ID: (Next free interface: " + Rspsi.getNextFree() + ")" }, 1, 0);
        	if (input == null)
        		return;

    		int id = Integer.parseInt(input[0]);
    		if (id < 0) {
    			workspace.promptForNotice("New ID must be > -1.");
				continue stages;
    		}

    		IfType rsi = IfType.instances[id];
			if (rsi == null) {
				Rspsi.container(id, 512, 334);
				Main.load(id);
				return;
			} else {
				int option = workspace.promptForConfirm("Interface is in use, are you sure you want to use this ID?", JOptionPane.YES_NO_CANCEL_OPTION);
				if (option == 2)
					return;
				else if (option == 1)
					continue stages;
				else if (option == 0) {
					Rspsi.container(id, 512, 334);
					Main.load(id);
					return;
				}
			}
    	} while (true);
    }

    public void fromCache() {
		String[] input = workspace.promptForInput("Load From Cache",
    			new String[] { "Interface ID:" }, 1, 0);
    	if (input == null)
    		return;

    	int id = Integer.parseInt(input[0]);
    	if (id == -1) {
    		Main.load(-1);
    		return;
    	}

    	IfType rsi = IfType.instances[id];
    	if (rsi == null)
			workspace.promptForNotice("Interface is null, cannot load.");
    	else if (rsi.type != 0) {
    		workspace.promptForNotice("Must load a parent/container.\nLoaded parent of " + id + ".");
			Main.load(rsi.parentID);
    	} else
    		Main.load(id);
    }

    public void fromFile() {
		final JFileChooser fc = new FileChooser(workspace.getFrame(), Main.referenceDir, "Open File...");
        fc.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent evt) {

				if (evt.getActionCommand().equalsIgnoreCase("ApproveSelection")) {
					String path = fc.getSelectedFile().getAbsolutePath();

					workspace.getTree().resetTree();
					workspace.getPropSheet().resetSheet();
					workspace.clearAllInterfaces();
					byte[] data = FileOperations.readFile(path);
					//do some checks?
					Rspsi.unpackAll(data);
					Main.browseDir = fc.getSelectedFile().getParentFile().getAbsolutePath();
				}

				else if (evt.getActionCommand().equalsIgnoreCase("CancelSelection"))
					return;
			}
		});
    }

    public void importRsi() {
		final JFileChooser fc = new FileChooser(workspace.getFrame(), Main.referenceDir, "Import Interface...");
        fc.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent evt) {

				if (evt.getActionCommand().equalsIgnoreCase("ApproveSelection")) {
					String path = fc.getSelectedFile().getAbsolutePath();

					workspace.clearAllInterfaces();
					byte[] data = FileOperations.readFile(path);
					//do some checks?

					Buffer stream = new Buffer(data);
					int id = stream.readU16();
					Rspsi.unpack(stream);

					Main.load(id);
					Main.browseDir = fc.getSelectedFile().getParentFile().getAbsolutePath();
				}

				else if (evt.getActionCommand().equalsIgnoreCase("CancelSelection"))
					return;
			}
		});
    }

    public void toCache() {
    	if (Main.topParent == null) {
			JOptionPane.showMessageDialog(workspace, "Nothing Loaded.");
			return;
		}
		try {
			// Archive 3 of the cache's first store is the interface archive.
			FileStore archives = workspace.filestores[0];
			if (archives == null)
				throw new IOException("The cache is not open");
			Archive archive = new Archive(archives.read(3));
			archive.updateEntry("data", Rspsi.toData());
			byte[] packed = archive.recompile();
			// As FileStore.write does: overwrite in place, or else append it as a new chain.
			if (!archives.write(packed, 3, packed.length, true)
					&& !archives.write(packed, 3, packed.length, false))
				throw new IOException("Could not write the interface archive to the cache");
		} catch (IOException e) {
			workspace.promptForNotice("Error: " + e.getMessage());
			e.printStackTrace();
		}
    }

    public void toFile() {
    	if (Main.topParent == null) {
			JOptionPane.showMessageDialog(workspace, "Nothing Loaded.");
			return;
		}

    	final JFileChooser fc = new FileChooser(workspace.getFrame(), Main.referenceDir, "Save File...");
		fc.setDialogType(JFileChooser.SAVE_DIALOG);
        fc.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent evt) {

				if (evt.getActionCommand().equalsIgnoreCase("ApproveSelection")) {
					String path = fc.getSelectedFile().getAbsolutePath();
					path += !path.toLowerCase().endsWith(".dat") ? ".dat" : "";
					try {
						Rspsi.packToData(path);
						Main.browseDir = fc.getSelectedFile().getParentFile().getAbsolutePath();
					} catch (IOException e) {
						e.printStackTrace();
						workspace.promptForNotice("Could not save " + path + ":\n" + e);
					}
				}

				else if (evt.getActionCommand().equalsIgnoreCase("CancelSelection"))
					return;
			}
		});
    }

    public void exportRsi(final int type) {
    	if (Main.topParent == null) {
			JOptionPane.showMessageDialog(workspace, "Nothing Loaded.");
			return;
		}

    	final JFileChooser fc = new FileChooser(workspace.getFrame(), Main.referenceDir, "Export Interface...");
		fc.setDialogType(JFileChooser.SAVE_DIALOG);
        fc.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent evt) {

				if (evt.getActionCommand().equalsIgnoreCase("ApproveSelection")) {
					String path = fc.getSelectedFile().getAbsolutePath();
					path += !path.toLowerCase().endsWith(".rsi") ? ".rsi" : "";
					try {
						Rspsi.export(path, type == 0 ? new IfType[] { Main.topParent } : Main.editing);
						Main.browseDir = fc.getSelectedFile().getParentFile().getAbsolutePath();
					} catch (IOException e) {
						e.printStackTrace();
						workspace.promptForNotice("Could not export " + path + ":\n" + e);
					}
				}

				else if (evt.getActionCommand().equalsIgnoreCase("CancelSelection"))
					return;
			}
		});
    }

    public void exit() {
    	int option = workspace.promptForConfirm("Are you sure you want to exit?\nAll unsaved editing will be lost.", JOptionPane.YES_NO_CANCEL_OPTION);
    	if (option == 0)
    		System.exit(0);
    }
}
