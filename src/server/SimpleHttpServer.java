package server;

import java.io.File;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * A simple HTTP server that serves files from a specified root directory.
 * Supports multiple concurrent client connections using a fixed thread pool.
 */
final public class SimpleHttpServer {

    private static final int THREAD_POOL_SIZE = 10;

    private final int port;
    private final File rootDirectory;
    private final ExecutorService threadPool;
    private ServerSocket serverSocket;
    private volatile boolean isRunning = false;

    /**
     * Constructs a SimpleHttpServer with a specified port and root directory.
     *
     * @param port          the port on which the server will listen
     * @param rootDirectory the directory from which files will be served
     * @throws IllegalArgumentException if the rootDirectory is not a valid directory
     */
    public SimpleHttpServer(int port, File rootDirectory) {
        if (!rootDirectory.isDirectory()) {
            throw new IllegalArgumentException("Invalid root directory: " + rootDirectory);
        }

        this.port = port;
        this.rootDirectory = rootDirectory;
        this.threadPool = Executors.newFixedThreadPool(THREAD_POOL_SIZE);
    }

    /**
     * Starts the HTTP server.
     * <p>
     * The server will listen for incoming client connections on the specified port
     * and dispatch requests to worker threads from the thread pool.
     * If the server is already running, this method has no effect.
     * </p>
     */
    public void start() {
        if (isRunning) return;
        isRunning = true;

        try (ServerSocket server = new ServerSocket(port)) {
            serverSocket = server;
            System.out.println("Server started on port " + port + ".");

            while (isRunning) {
                Socket client = serverSocket.accept();
                threadPool.submit(new Worker(client, rootDirectory));
            }
        } catch (IOException e) {
            System.err.println("Server error: " + e.getMessage());
        } finally {
            stop();
        }
    }

    /**
     * Stops the HTTP server.
     * <p>
     * Closes the server socket and shuts down the thread pool.
     * If the server is not running, this method has no effect.
     * </p>
     */
    public void stop() {
        if (!isRunning) return;
        isRunning = false;

        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
            if (!threadPool.isShutdown()) {
                threadPool.shutdown();
            }
        } catch (IOException e) {
            e.printStackTrace();
        } finally {
            System.out.println("Server stopped.");
        }
    }

}
