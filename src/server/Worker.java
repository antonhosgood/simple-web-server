package server;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

/**
 * A worker that handles an individual client connection for the SimpleHttpServer.
 * <p>
 * Processes HTTP GET requests, supports keep-alive connections,
 * and serves static files from the specified root directory.
 * </p>
 */
final public class Worker implements Runnable {

    private static final int KEEP_ALIVE_TIMEOUT_MS = 5000;
    private static final int MAX_KEEP_ALIVE_REQUESTS = 5;

    private final Socket clientSocket;
    private final File rootDirectory;

    /**
     * Constructs a Worker to handle requests for a single client connection.
     *
     * @param clientSocket  the client socket to communicate with
     * @param rootDirectory the root directory from which files will be served
     */
    public Worker(Socket clientSocket, File rootDirectory) {
        this.clientSocket = clientSocket;
        this.rootDirectory = rootDirectory;
    }

    /**
     * Handles the client connection.
     * <p>
     * Reads HTTP requests from the client, serves static files,
     * supports keep-alive connections, and responds with appropriate HTTP status codes.
     * This method is executed in a separate thread from the server's thread pool.
     * </p>
     */
    @Override
    public void run() {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()));
             OutputStream out = clientSocket.getOutputStream()) {

            int requestCount = 0;
            boolean keepAlive = true;

            while (keepAlive && requestCount < MAX_KEEP_ALIVE_REQUESTS) {
                clientSocket.setSoTimeout(KEEP_ALIVE_TIMEOUT_MS);

                String requestLine = in.readLine();
                if (requestLine == null || requestLine.isEmpty()) return;

                System.out.println("Request: " + requestLine);
                String[] tokens = requestLine.split(" ");

                if (tokens.length < 3 || !tokens[0].equals("GET")) {
                    sendError(out, 400, "Bad Request", false);
                    break;
                }

                // Read headers
                Map<String, String> headers = new HashMap<>();
                String line;
                while ((line = in.readLine()) != null && !line.isEmpty()) {
                    int colonIndex = line.indexOf(":");
                    if (colonIndex != -1) {
                        String name = line.substring(0, colonIndex).trim();
                        String value = line.substring(colonIndex + 1).trim();
                        headers.put(name.toLowerCase(), value);
                    }
                }

                keepAlive = "keep-alive".equalsIgnoreCase(headers.get("connection"));

                // index.html as default
                String path = tokens[1].equals("/") ? "/index.html" : tokens[1];
                File file = new File(rootDirectory, path).getCanonicalFile();

                // Prevent path traversal
                if (!file.getPath().startsWith(rootDirectory.getCanonicalPath())) {
                    sendError(out, 403, "Forbidden", keepAlive);
                    break;
                }

                if (!file.exists() || file.isDirectory()) {
                    sendError(out, 404, "Not Found", keepAlive);
                    break;
                }

                byte[] content = Files.readAllBytes(file.toPath());
                String contentType = Files.probeContentType(file.toPath());

                sendResponse(out, 200, "OK", content, contentType, keepAlive);
                ++requestCount;
            }

        } catch (IOException e) {
            e.printStackTrace();
        } finally {
            try {
                clientSocket.close();
            } catch (IOException ignore) {
            }
        }
    }

    private void sendResponse(OutputStream out, int statusCode, String statusText, byte[] content, String contentType, boolean keepAlive) throws IOException {
        String headers = "HTTP/1.1 " + statusCode + " " + statusText + "\r\n" +
                "Content-Length: " + content.length + "\r\n" +
                "Content-Type: " + contentType + "\r\n" +
                "Connection: " + (keepAlive ? "keep-alive" : "close") + "\r\n" +
                (keepAlive ? "Keep-Alive: timeout=" + (KEEP_ALIVE_TIMEOUT_MS / 1000) + ", max=" + MAX_KEEP_ALIVE_REQUESTS + "\r\n" : "") +
                "\r\n";

        out.write(headers.getBytes(StandardCharsets.UTF_8));
        out.write(content);
        out.flush();
    }

    private void sendError(OutputStream out, int statusCode, String statusText, boolean keepAlive) throws IOException {
        String errorHtml = "<html><body><h1>" + statusCode + " " + statusText + "</h1></body></html>";
        sendResponse(out, statusCode, statusText, errorHtml.getBytes(), "text/html", keepAlive);
    }

}
