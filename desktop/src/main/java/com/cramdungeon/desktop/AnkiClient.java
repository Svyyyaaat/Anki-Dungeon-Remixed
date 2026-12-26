package com.cramdungeon.desktop;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Asks the Cram Dungeon add-on in Anki (see anki-addon/). Blocks, so not for the render thread. */
final class AnkiClient {

    /** Anki was reached, but couldn't do it. Asking again won't help. */
    static class RefusedException extends IOException {
        RefusedException(String message) {
            super(message);
        }
    }

    private static final int PORT = Integer.getInteger("cram.anki.port", 8766);
    private static final int CONNECT_MS = 1000;
    // the add-on gives up after 30 seconds itself, e.g. while Anki syncs
    static final int REPLY_MS = 35_000;

    private AnkiClient() {
    }

    /** The "result" is in the returned object under that name; it may be null. */
    static JSONObject ask(String action, JSONObject params, int replyMs) throws IOException {
        byte[] body = new JSONObject().put("action", action).put("params", params)
                .toString().getBytes(StandardCharsets.UTF_8);
        HttpURLConnection c = (HttpURLConnection)
                new URL("http://127.0.0.1:" + PORT + "/").openConnection(Proxy.NO_PROXY);
        c.setConnectTimeout(CONNECT_MS);
        c.setReadTimeout(replyMs);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("X-Cram-Dungeon", "1");
        c.setFixedLengthStreamingMode(body.length);
        try (OutputStream out = c.getOutputStream()) {
            out.write(body);
        }
        if (c.getResponseCode() != 200) {
            throw new IOException("unexpected reply " + c.getResponseCode() + " on port " + PORT);
        }
        JSONObject reply;
        try (InputStream in = c.getInputStream()) {
            reply = new JSONObject(new String(readAll(in), StandardCharsets.UTF_8));
        } catch (JSONException e) {
            throw new IOException("not the add-on on port " + PORT, e);
        }
        if (reply.has("error")) {
            String error = reply.optString("error");
            if (error.startsWith("NotReady") || error.startsWith("TimeoutError")) {
                throw new IOException("Anki is closing or busy: " + error);
            }
            throw new RefusedException(error);
        }
        return reply;
    }

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        in.transferTo(out);
        return out.toByteArray();
    }
}
