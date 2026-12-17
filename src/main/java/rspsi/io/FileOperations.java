/*
 * To change this template, choose Tools | Templates
 * and open the template in the editor.
 */

package rspsi.io;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;

import rspsi.client.stream.Stream;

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

	public static byte[] readFile(String dir) {
		try {
			File file = new File(dir);
			byte[] data = new byte[(int) file.length()];

			DataInputStream dis = new DataInputStream(new FileInputStream(file));
			dis.readFully(data);
			dis.close();

			return data;
		} catch (IOException e) {
			e.printStackTrace();
			return null;
		}
	}

	/**
	 * Writes the stream's contents to a file, creating any missing parent folders.
	 *
	 * @throws IOException if the file could not be written; callers must report it.
	 */
	public static void writeFile(String dir, Stream out) throws IOException {
		Path path = Path.of(dir).toAbsolutePath();
		if (path.getParent() != null)
			Files.createDirectories(path.getParent());
		try (OutputStream os = Files.newOutputStream(path)) {
			os.write(out.buffer, 0, out.currentOffset);
		}
	}

}
