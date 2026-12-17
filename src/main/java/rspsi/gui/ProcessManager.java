package rspsi.gui;

import java.io.File;
import java.io.IOException;

public class ProcessManager {
    private static final String JAR_FILE_PATH = "./BenjarRSPSi.main.jar";

    /**
     * The java executable of the running JVM. Child processes must use the same runtime:
     * a different {@code java} on the PATH may be too old to load classes built for this JDK.
     */
    public static String javaExecutable() {
        return ProcessHandle.current().info().command().orElse("java");
    }

    public static void restartApplication() {
        try {
            // Get the current process ID (PID)
            String pid = Long.toString(ProcessHandle.current().pid());

            // Terminate the current main process
            Process killProcess = new ProcessBuilder("taskkill", "/F", "/PID", pid).start();
            killProcess.waitFor(); // Wait for the process to terminate
            System.out.println("Main process terminated with PID: " + pid);

            // Launch a new instance of the application using the new PID
            ProcessBuilder pb = new ProcessBuilder(javaExecutable(), "-jar", JAR_FILE_PATH);
            pb.directory(new File("./")); // Set the correct directory path for the jar file
            Process newProcess = pb.start();
            System.out.println("New process started.");
        } catch (IOException | InterruptedException e) {
            e.printStackTrace();
        }
    }

    public static void main(String[] args) {
        restartApplication();
    }
}
