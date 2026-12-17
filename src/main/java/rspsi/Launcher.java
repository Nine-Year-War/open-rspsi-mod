package rspsi;

import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;

/**
 * Starts Java programs: a fresh copy of the editor (the Refresh button), or another tool's jar.
 */
public final class Launcher {

    private Launcher() {
    }

    /**
     * The java executable of the running JVM. Child processes must use the same runtime: a
     * different {@code java} on the PATH may be too old to load classes built for this JDK.
     */
    public static String javaExecutable() {
        return ProcessHandle.current().info().command().orElse("java");
    }

    /**
     * Restarts the editor: starts a new copy on the same JVM, JVM options, classpath and working
     * directory, then exits this one. Works the same on every OS and however the editor was
     * launched (Gradle, a jar, or an IDE).
     *
     * @return false if the new copy could not be started; this one then keeps running.
     */
    public static boolean restart() {
        List<String> command = new ArrayList<>();
        command.add(javaExecutable());
        for (String arg : ManagementFactory.getRuntimeMXBean().getInputArguments()) {
            // A debugger agent would clash with this process over its port.
            if (!arg.startsWith("-agentlib:jdwp") && !arg.startsWith("-Xrunjdwp") && !arg.equals("-Xdebug")) {
                command.add(arg);
            }
        }
        command.add("-cp");
        command.add(System.getProperty("java.class.path"));
        command.add(Main.class.getName());

        try {
            new ProcessBuilder(command)
                .directory(new File(System.getProperty("user.dir")))
                .inheritIO()
                .start();
        } catch (IOException e) {
            Log.error("Could not restart RSPSi", e);
            return false;
        }
        Log.info("Restarted RSPSi; closing this instance.");
        System.exit(0);
        return true;
    }

    /**
     * Starts a jar in the working directory on this JVM's runtime.
     *
     * @throws IOException if the jar is not there or cannot be started.
     */
    public static void startJar(String jar) throws IOException {
        if (!new File(jar).isFile()) {
            throw new IOException(jar + " is not in " + new File("").getAbsolutePath());
        }
        new ProcessBuilder(javaExecutable(), "-jar", jar).start();
    }

}
