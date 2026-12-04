package com.exodius_software.stepdoc.core.publish;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/** A local HTTP server that answers with canned responses, in order, and records the requests. */
final class LocalConfluenceServer implements AutoCloseable {

    record Request(String method, String uri, String authorization, String body) {
    }

    private final Deque<String[]> answers = new ArrayDeque<>();
    final List<Request> requests = new ArrayList<>();
    private final HttpServer server;

    LocalConfluenceServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", this::handle);
        server.start();
    }

    /** The address of the site, with the given context path. */
    URI site(String contextPath) {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + contextPath);
    }

    void answer(int status, String body) {
        answers.add(new String[] {String.valueOf(status), body});
    }

    @Override
    public void close() {
        server.stop(0);
    }

    private void handle(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        requests.add(new Request(exchange.getRequestMethod(), exchange.getRequestURI().toString(),
                exchange.getRequestHeaders().getFirst("Authorization"), body));
        String[] answer = answers.isEmpty() ? new String[] {"500", "no answer prepared"} : answers.removeFirst();
        byte[] bytes = answer[1].getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(Integer.parseInt(answer[0]), bytes.length == 0 ? -1 : bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
