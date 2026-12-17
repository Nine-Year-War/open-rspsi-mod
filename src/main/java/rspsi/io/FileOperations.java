/*
 * To change this template, choose Tools | Templates
 * and open the template in the editor.
 */

package rspsi.io;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;

import client.Buffer;

/**
 *
 * @author Benjamin
 */
public class FileOperations {

//    public void savePreferences() {
//        try {
//            File file = new File("FileStore/pref.xml");
//            FileWriter fw = new FileWriter(file);
//            BufferedWriter bw = new BufferedWriter(fw);
//
//            bw.write("");
//            bw.newLine();
//
//            bw.flush();
//            bw.close();
//
//            //Rspsi.setInterfaceSaved(true);
//        } catch(Exception e) {
//            e.printStackTrace();
//        }
//    }

	/** Reads a whole file. */
	public static byte[] readFile(String dir) throws IOException {
		return Files.readAllBytes(Path.of(dir));
	}

	/**
	 * Writes the stream's contents to a file, creating any missing parent folders.
	 *
	 * @throws IOException if the file could not be written; callers must report it.
	 */
	public static void writeFile(String dir, Buffer out) throws IOException {
		Path path = Path.of(dir).toAbsolutePath();
		if (path.getParent() != null)
			Files.createDirectories(path.getParent());
		try (OutputStream os = Files.newOutputStream(path)) {
			os.write(out.data, 0, out.position);
		}
	}

}
