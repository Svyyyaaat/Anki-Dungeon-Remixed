package com.cramdungeon;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/** Gets one big file in the background. It only has its name once all of it is there and right. */
class Download extends Thread {

    private static final int TIMEOUT_MS = 20_000;

    private final String url;
    private final File file;
    private final long size;
    private final String sha256; // may be null

    private volatile long done;
    private volatile boolean stopped;
    private volatile boolean failed;
    private volatile boolean finished;

    Download(String url, File file, long size, String sha256) {
        super("Download");
        setDaemon(true);
        this.url = url;
        this.file = file;
        this.size = size;
        this.sha256 = sha256;
    }

    int percent() {
        return size <= 0 ? 0 : (int) Math.min(100, done * 100 / size);
    }

    boolean failed() {
        return failed;
    }

    boolean finished() {
        return finished;
    }

    void cancel() {
        stopped = true;
    }

    @Override
    public void run() {
        final File part = new File(file.getPath() + ".part");
        try {
            if (!isRight(file)) {
                fetch(part);
                if (stopped) return;
                if (!isRight(part)) throw new IOException("the file is damaged");
                if (file.exists() && !file.delete() || !part.renameTo(file)) {
                    throw new IOException("can't write " + file);
                }
            }
            finished = true;
        } catch (IOException | RuntimeException e) {
            System.err.println("[update] download failed: " + e);
            failed = true;
        } finally {
            part.delete();
        }
    }

    private void fetch(File to) throws IOException {
        final File folder = to.getParentFile();
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("can't make " + folder);
        final HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(TIMEOUT_MS);
        connection.setReadTimeout(TIMEOUT_MS);
        try {
            if (connection.getResponseCode() != 200) {
                throw new IOException("reply " + connection.getResponseCode());
            }
            try (InputStream in = connection.getInputStream(); OutputStream out = new FileOutputStream(to)) {
                final byte[] buffer = new byte[64 * 1024];
                int read;
                while (!stopped && (read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                    done += read;
                }
            }
        } finally {
            connection.disconnect();
        }
    }

    /** Also for one that was downloaded earlier: it isn't fetched again then. */
    private boolean isRight(File there) throws IOException {
        if (!there.isFile() || there.length() != size) return false;
        if (sha256 == null) return true;
        final MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
        try (InputStream in = new FileInputStream(there)) {
            final byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) digest.update(buffer, 0, read);
        }
        final StringBuilder hex = new StringBuilder();
        for (byte b : digest.digest()) hex.append(String.format(Locale.ROOT, "%02x", b));
        return hex.toString().equalsIgnoreCase(sha256);
    }
}
