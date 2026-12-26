package com.cramdungeon.desktop;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Music;
import com.cramdungeon.AnkiPrefs;
import com.watabou.noosa.Game;

import java.io.File;
import java.util.ArrayDeque;
import java.util.List;

/** Plays the sounds of a card one after another (mp3, ogg and wav). Render thread only. */
final class CardSounds {

    private final ArrayDeque<File> queue = new ArrayDeque<>();
    private Music player;

    void play(List<File> files) {
        stop();
        if (!AnkiPrefs.cardMuted()) {
            queue.addAll(files);
            next();
        }
    }

    void stop() {
        queue.clear();
        release();
    }

    private void next() {
        release();
        File file;
        while ((file = queue.poll()) != null) {
            try {
                player = Gdx.audio.newMusic(Gdx.files.absolute(file.getPath()));
                player.setVolume(AnkiPrefs.cardVolumeLevel());
                player.setOnCompletionListener(done -> {
                    if (done == player) {
                        next();
                    }
                });
                player.play();
                return;
            } catch (RuntimeException e) {
                // a kind of file the game can't play: on to the next one
                Game.reportException(e);
                release();
            }
        }
    }

    private void release() {
        if (player != null) {
            player.dispose();
            player = null;
        }
    }
}
