package com.ecofootprint.web;

import com.ecofootprint.exception.DataAccessException;
import com.ecofootprint.exception.InvalidActivityException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * [Unit II - Abstract class + overriding] [Unit III - try / catch / finally]
 *
 * Base class for every /api/... endpoint. handle() is written once here and
 * does the common work: reading the request, choosing GET/POST/PUT/DELETE,
 * turning the result into JSON and converting exceptions into HTTP errors.
 *
 * Subclasses override only the methods they support. Anything not overridden
 * falls back to the default here, which answers "405 Method Not Allowed".
 */
public abstract class ApiHandler implements HttpHandler {

    protected Object get(Request req) throws Exception { throw new MethodNotAllowed(); }
    protected Object post(Request req) throws Exception { throw new MethodNotAllowed(); }
    protected Object put(Request req) throws Exception { throw new MethodNotAllowed(); }
    protected Object delete(Request req) throws Exception { throw new MethodNotAllowed(); }

    @Override
    public final void handle(HttpExchange exchange) throws IOException {   // final: subclasses can't break this flow
        long start = System.nanoTime();
        int status = 200;
        Object result;
        try {
            Request req = new Request(exchange);
            result = switch (req.method()) {
                case "GET" -> get(req);
                case "POST" -> post(req);
                case "PUT" -> put(req);
                case "DELETE" -> delete(req);
                default -> throw new MethodNotAllowed();
            };
        } catch (InvalidActivityException e) {          // our checked exception -> 400
            status = 400;
            result = error(e.getMessage(), e.getField());
        } catch (IllegalArgumentException e) {          // bad input (includes NumberFormatException)
            status = 400;
            result = error(e.getMessage(), null);
        } catch (MethodNotAllowed e) {
            status = 405;
            result = error("Method not allowed", null);
        } catch (DataAccessException e) {               // database problem -> 500
            status = 500;
            result = error("Database error, please try again", null);
            e.printStackTrace();
        } catch (Exception e) {                          // anything unexpected
            status = 500;
            result = error("Something went wrong", null);
            e.printStackTrace();
        } finally {
            // finally ALWAYS runs - success or failure - so every request is logged
            long ms = (System.nanoTime() - start) / 1_000_000;
            System.out.printf("[%s] %s %s -> %d (%d ms)%n", Thread.currentThread().getName(),
                    exchange.getRequestMethod(), exchange.getRequestURI().getPath(), status, ms);
        }
        send(exchange, status, Json.write(result));
    }

    private static Map<String, Object> error(String message, String field) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("error", message);
        if (field != null) {
            m.put("field", field);
        }
        return m;
    }

    static void send(HttpExchange ex, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    /** Small private exception used only inside the web layer. */
    protected static class MethodNotAllowed extends Exception {
    }
}
