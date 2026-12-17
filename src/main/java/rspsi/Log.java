package rspsi;

/**
 * The editor's logger, like the client's: the JDK's built-in {@link System.Logger}, which by
 * default prints to standard error with a timestamp and stack traces.
 */
public final class Log {

    private static final System.Logger LOGGER = System.getLogger("rspsi");

    private Log() {
    }

    public static void info(String message) {
        LOGGER.log(System.Logger.Level.INFO, message);
    }

    public static void warn(String message, Throwable cause) {
        LOGGER.log(System.Logger.Level.WARNING, message, cause);
    }

    public static void error(String message, Throwable cause) {
        LOGGER.log(System.Logger.Level.ERROR, message, cause);
    }

}
