package web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;

public class StaticFileHandler implements HttpHandler {
    private File root;

    public StaticFileHandler(File rootDirectory) throws IOException {
        root = rootDirectory.getCanonicalFile();
        if (!root.isDirectory()) {
            throw new IOException("Frontend directory was not found: " + root.getPath());
        }
    }

    public void handle(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            send(exchange, 405, "Method not allowed", "text/plain; charset=UTF-8");
            return;
        }

        String requestedPath = exchange.getRequestURI().getPath();
        if (requestedPath == null || "/".equals(requestedPath)) {
            requestedPath = "/index.html";
        }

        File requestedFile = new File(root, requestedPath.substring(1)).getCanonicalFile();
        String rootPath = root.getPath() + File.separator;
        if (!requestedFile.getPath().startsWith(rootPath) || !requestedFile.isFile()) {
            send(exchange, 404, "File not found", "text/plain; charset=UTF-8");
            return;
        }

        byte[] content = Files.readAllBytes(requestedFile.toPath());
        String type = contentType(requestedFile.getName());
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.getResponseHeaders().set("Cache-Control", "no-cache");
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.sendResponseHeaders(200, content.length);
        exchange.getResponseBody().write(content);
        exchange.close();
    }

    private String contentType(String fileName) {
        String lower = fileName.toLowerCase();
        if (lower.endsWith(".html")) return "text/html; charset=UTF-8";
        if (lower.endsWith(".css")) return "text/css; charset=UTF-8";
        if (lower.endsWith(".js")) return "application/javascript; charset=UTF-8";
        if (lower.endsWith(".json")) return "application/json; charset=UTF-8";
        if (lower.endsWith(".svg")) return "image/svg+xml";
        return "application/octet-stream";
    }

    private void send(HttpExchange exchange, int status, String body, String type) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
