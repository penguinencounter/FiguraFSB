package org.figuramc.fsb2.server;

public class ServerUtil {
    public static String formatError(Throwable e) {
        return "Error! " + e.getClass().getSimpleName() + " : " + e.getMessage() + "\n(See server log for details)";
    }
}
