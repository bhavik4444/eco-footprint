package com.ecofootprint.web;

import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.Map;

/** Wraps an HttpExchange and gives easy access to query parameters and the JSON body. */
public class Request {

    private static final int MAX_BODY = 16 * 1024;

    private final HttpExchange exchange;
    private final Map<String, String> query = new HashMap<>();
    private Map<String, Object> body;

    public Request(HttpExchange exchange) {
        this.exchange = exchange;
        String raw = exchange.getRequestURI().getRawQuery();
        if (raw != null) {
            for (String pair : raw.split("&")) {
                int eq = pair.indexOf('=');
                if (eq > 0) {
                    query.put(decode(pair.substring(0, eq)), decode(pair.substring(eq + 1)));
                }
            }
        }
    }

    public String method() {
        return exchange.getRequestMethod().toUpperCase();
    }

    public String param(String name) {
        return query.get(name);
    }

    /** Required parameter - throws IllegalArgumentException (unchecked) if missing. */
    public String require(String name) {
        String v = param(name);
        if (v == null || v.isBlank()) {
            v = bodyString(name);
        }
        if (v == null || v.isBlank()) {
            throw new IllegalArgumentException("Missing parameter: " + name);
        }
        return v;
    }

    public LocalDate dateParam(String name) {
        String v = param(name);
        if (v == null || v.isBlank()) {
            v = bodyString(name);
        }
        if (v == null || v.isBlank()) {
            return LocalDate.now();
        }
        try {
            return LocalDate.parse(v);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Date must look like 2026-12-03");
        }
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> body() throws IOException {
        if (body == null) {
            try (InputStream in = exchange.getRequestBody()) {
                byte[] bytes = in.readNBytes(MAX_BODY + 1);
                if (bytes.length > MAX_BODY) {
                    throw new IllegalArgumentException("Request body too large");
                }
                Object parsed = Json.parse(new String(bytes, StandardCharsets.UTF_8));
                if (!(parsed instanceof Map)) {
                    throw new IllegalArgumentException("Expected a JSON object");
                }
                body = (Map<String, Object>) parsed;
            }
        }
        return body;
    }

    public String bodyString(String key) {
        try {
            Object v = body().get(key);
            if (v == null) return null;
            if (v instanceof Double d && d == Math.rint(d)) return String.valueOf(d.longValue());
            return String.valueOf(v);
        } catch (IOException e) {
            return null;
        }
    }

    public double bodyDouble(String key) {
        String v = bodyString(key);
        if (v == null || v.isBlank()) {
            throw new IllegalArgumentException("Missing value: " + key);
        }
        try {
            return Double.parseDouble(v);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(key + " must be a number");
        }
    }

    private static String decode(String s) {
        return URLDecoder.decode(s, StandardCharsets.UTF_8);
    }
}
