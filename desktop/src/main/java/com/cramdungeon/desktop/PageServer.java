package com.cramdungeon.desktop;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Executors;

/**
 * Hands the card page to the web panel, along with what it refers to: its own look (_cram/...)
 * and the card's pictures and fonts, straight from Anki's media folder.
 */
final class PageServer {

    private static final String CHROME = "_cram/";
    /** Stands for the address of a page in it. */
    static final String ADDRESS = "%%ADDRESS%%";
    /** The game's own pictures are pixel art, and have this many pixels for each of theirs. */
    static final int ENLARGED = 12;

    // other programs on this computer can reach the server too, but don't know this
    private final String secret = "/" + UUID.randomUUID() + "/";
    private final HttpServer server;
    private volatile byte[] page = new byte[0];
    private volatile File media;
    private int pages;

    PageServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(Executors.newFixedThreadPool(4, r -> {
            Thread t = new Thread(r, "card-pages");
            t.setDaemon(true);
            return t;
        }));
        server.createContext(secret, this::serve);
        server.start();
    }

    /** Its thread would keep the game running after its window is closed. */
    void stop() {
        server.stop(0);
    }

    void media(File folder) {
        media = folder;
    }

    /** Returns the address of the page. */
    String page(String html) {
        String address = "http://127.0.0.1:" + server.getAddress().getPort() + secret + "?" + (++pages);
        page = html.replace(ADDRESS, address).getBytes(StandardCharsets.UTF_8);
        return address;
    }

    /** The file in Anki's media folder, or null if it isn't there. */
    File mediaFile(String name) {
        File folder = media;
        if (folder == null || name.isEmpty() || name.contains("/") || name.contains("\\") || name.equals("..")) {
            return null;
        }
        File f = new File(folder, name);
        return f.isFile() ? f : null;
    }

    private void serve(HttpExchange x) throws IOException {
        try (x) {
            String path = x.getRequestURI().getPath().substring(secret.length());
            if (path.isEmpty()) {
                reply(x, "text/html; charset=utf-8", page, false);
                return;
            }
            try (InputStream in = open(path)) {
                if (in == null) {
                    x.sendResponseHeaders(404, -1);
                } else {
                    // the game's own pictures and fonts stay the same, a card's may be changed in Anki
                    reply(x, mimeType(path), AnkiClient.readAll(in), path.startsWith(CHROME));
                }
            }
        }
    }

    private InputStream open(String path) throws IOException {
        if (path.startsWith(CHROME)) {
            String name = path.substring(CHROME.length());
            if (name.contains("..")) {
                return null;
            }
            FileHandle asset = Gdx.files.internal(name.startsWith("fonts/") ? name : "anki/" + name);
            if (!asset.exists()) {
                return null;
            }
            return name.endsWith(".png") ? enlarged(asset.readBytes()) : asset.read();
        }
        File f = mediaFile(path);
        return f != null ? new FileInputStream(f) : null;
    }

    private static InputStream enlarged(byte[] png) throws IOException {
        Pixmap small = new Pixmap(png, 0, png.length);
        int w = small.getWidth(), h = small.getHeight();
        Pixmap big = new Pixmap(w * ENLARGED, h * ENLARGED, Pixmap.Format.RGBA8888);
        big.setBlending(Pixmap.Blending.None);
        big.setFilter(Pixmap.Filter.NearestNeighbour);
        big.drawPixmap(small, 0, 0, w, h, 0, 0, w * ENLARGED, h * ENLARGED);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        PixmapIO.PNG writer = new PixmapIO.PNG();
        writer.setFlipY(false);
        writer.write(out, big);
        writer.dispose();
        small.dispose();
        big.dispose();
        return new ByteArrayInputStream(out.toByteArray());
    }

    private static void reply(HttpExchange x, String type, byte[] body, boolean keep) throws IOException {
        x.getResponseHeaders().set("Content-Type", type);
        x.getResponseHeaders().set("Cache-Control", keep ? "max-age=86400" : "no-store");
        x.sendResponseHeaders(200, body.length == 0 ? -1 : body.length);
        x.getResponseBody().write(body);
    }

    private static String mimeType(String name) {
        switch (name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT)) {
            case "svg":
                return "image/svg+xml";
            case "webp":
                return "image/webp";
            case "ttf":
                return "font/ttf";
            case "otf":
                return "font/otf";
            case "woff":
                return "font/woff";
            case "woff2":
                return "font/woff2";
            case "css":
                return "text/css";
            case "js":
                return "text/javascript";
            default:
                String type = URLConnection.guessContentTypeFromName(name);
                return type != null ? type : "application/octet-stream";
        }
    }
}
