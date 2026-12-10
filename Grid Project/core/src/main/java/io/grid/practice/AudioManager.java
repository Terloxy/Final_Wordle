package io.grid.practice;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;

public class AudioManager {
    private Sound correct, wrong, gameOver, start, tick;

    public void load() {
        correct = loadIfPresent("correct.mp3");
        if (correct == null) correct = loadIfPresent("coin_sound.mp3");
        wrong = loadIfPresent("wrong.mp3");
        gameOver = loadIfPresent("game_over.mp3");
        if (gameOver == null) gameOver = loadIfPresent("coin_sound.mp3");
        start = loadIfPresent("start.mp3");
        tick = loadFirstPresent("tick.mp3", "clock_tick.mp3", "timer_tick.mp3");
    }

    private Sound loadFirstPresent(String... names) {
        for (String name : names) {
            Sound sound = loadIfPresent(name);
            if (sound != null) return sound;
        }
        return null;
    }

    private Sound loadIfPresent(String name) {
        if (Gdx.files.internal(name).exists()) return Gdx.audio.newSound(Gdx.files.internal(name));
        return null;
    }

    public void playCorrect() { if (correct != null) correct.play(0.7f); }
    public void playWrong() { if (wrong != null) wrong.play(0.5f); }
    public void playGameOver() { if (gameOver != null) gameOver.play(0.8f); }
    public void playStart() { if (start != null) start.play(0.6f); }
    public void playTick() { if (tick != null) tick.play(0.35f); }

    public void dispose() {
        if (correct != null) correct.dispose();
        if (wrong != null) wrong.dispose();
        if (gameOver != null) gameOver.dispose();
        if (start != null) start.dispose();
        if (tick != null) tick.dispose();
    }
}
