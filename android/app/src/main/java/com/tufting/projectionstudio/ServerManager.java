package com.tufting.projectionstudio;

import android.content.Context;

public final class ServerManager {
    private static EmbeddedServer server;
    private static int port = -1;
    private static String error = "";

    private ServerManager() {}

    public static synchronized int ensureStarted(Context context) {
        if (server != null && server.isAlive()) return port;
        stop(); error = "";
        for (int candidate = 8080; candidate <= 8085; candidate++) {
            try {
                EmbeddedServer next = new EmbeddedServer(context.getApplicationContext(), candidate);
                next.start(5000, false);
                server = next; port = candidate;
                return port;
            } catch (Throwable problem) {
                error = problem.getClass().getSimpleName() + ": " + String.valueOf(problem.getMessage());
            }
        }
        port = -1; return -1;
    }

    public static synchronized int getPort() { return port; }
    public static synchronized String getError() { return error; }
    public static synchronized boolean isRunning() { return server != null && server.isAlive(); }
    public static synchronized void clearImageSession() { if (server != null) server.clearImageSession(); }
    public static synchronized void stop() { if (server != null) server.stop(); server = null; port = -1; }
}
