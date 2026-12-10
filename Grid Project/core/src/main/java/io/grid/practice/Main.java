package io.grid.practice;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;

public class Main extends ApplicationAdapter {
    private ShapeRenderer shapes;
    private SpriteBatch batch;
    private BitmapFont font;
    private Game game;
    private AudioManager audio;
    private FirebaseService firebase;
    private String username = "Player";
    private String email = "";
    private String password = "";
    private boolean enteringPassword;
    private boolean createAccount;
    private String cloudMessage = "Cloud login is optional until Firebase is configured.";
    private float animationTime;
    private boolean scoreSubmitted;
    private String leaderboard = "Sign in to see the cloud Top 3.";
    private float feedbackTimer;
    private int feedbackRow;
    private int lastTimerSecond = -1;
    private int lastTimerRound = -1;

    @Override
    public void create() {
        shapes = new ShapeRenderer();
        batch = new SpriteBatch();
        font = new BitmapFont();
        font.getData().setScale(1.35f);
        audio = new AudioManager();
        audio.load();
        firebase = new FirebaseService();
        game = new Game(new Player(username), new WordBank());

        Gdx.input.setInputProcessor(new InputAdapter() {
            @Override public boolean keyTyped(char character) {
                if (game.getState() == Game.State.LOGIN) {
                    if (!Character.isISOControl(character)) {
                        if (enteringPassword && password.length() < 48) password += character;
                        else if (!enteringPassword && email.length() < 64) email += character;
                    }
                    return true;
                }
                if (game.getState() == Game.State.PLAYING) {
                    if (character >= 'a' && character <= 'z') character = Character.toUpperCase(character);
                    if (character >= 'A' && character <= 'Z') game.addLetter(character);
                    return true;
                }
                return false;
            }
            @Override public boolean keyDown(int keycode) {
                if (game.getState() == Game.State.MENU) {
                    if (keycode == Input.Keys.ENTER) game.setState(Game.State.LOGIN);
                    if (keycode == Input.Keys.SPACE) startGame();
                    return true;
                }
                if (game.getState() == Game.State.LOGIN) {
                    if (keycode == Input.Keys.BACKSPACE) {
                        if (enteringPassword && password.length() > 0) password = password.substring(0, password.length() - 1);
                        else if (!enteringPassword && email.length() > 0) email = email.substring(0, email.length() - 1);
                    }
                    if (keycode == Input.Keys.TAB) enteringPassword = !enteringPassword;
                    if (keycode == Input.Keys.F1) createAccount = !createAccount;
                    if (keycode == Input.Keys.ENTER) {
                        if (!enteringPassword) enteringPassword = true;
                        else authenticate();
                    }
                    if (keycode == Input.Keys.ESCAPE) game.setState(Game.State.MENU);
                    return true;
                }
                if (game.getState() == Game.State.PLAYING) {
                    if (keycode == Input.Keys.BACKSPACE) game.backspace();
                    if (keycode == Input.Keys.ENTER || keycode == Input.Keys.NUMPAD_ENTER) submitCurrentGuess();
                    return true;
                }
                if (game.getState() == Game.State.GAME_OVER || game.getState() == Game.State.WON) {
                    if (keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE) startGame();
                    if (keycode == Input.Keys.ESCAPE) game.setState(Game.State.MENU);
                    return true;
                }
                return false;
            }
        });
    }

    private void submitCurrentGuess() {
        Game.State oldState = game.getState();
        boolean solved = game.submitGuess();
        if (solved) audio.playCorrect(); else audio.playWrong();
        feedbackRow = solved ? Math.max(0, game.getCurrentRow()) : Math.max(0, Math.min(5, game.getCurrentRow() - 1));
        if (oldState == Game.State.PLAYING && game.getState() != Game.State.PLAYING) {
            audio.playGameOver();
            uploadFinalScore();
        }
        feedbackTimer = 0.35f;
    }

    private void startGame() {
        scoreSubmitted = false;
        game.getPlayer().resetScore();
        game.start();
        lastTimerRound = game.getRoundNumber();
        lastTimerSecond = (int) Math.ceil(game.getTimeLeft());
        audio.playStart();
    }

    private void authenticate() {
        if (email.trim().length() == 0 || password.length() == 0) {
            cloudMessage = "Enter email, then press TAB and enter password.";
            return;
        }
        cloudMessage = "Connecting to Firebase...";
        FirebaseService.Callback cb = new FirebaseService.Callback() {
            public void complete(final boolean success, final String message) {
                Gdx.app.postRunnable(new Runnable() {
                    public void run() {
                        cloudMessage = message;
                        if (success) {
                            username = email.substring(0, email.indexOf('@'));
                            game = new Game(new Player(username), new WordBank());
                            game.setState(Game.State.MENU);
                            firebase.getTopThree(new FirebaseService.Callback() {
                                public void complete(final boolean loaded, final String result) {
                                    Gdx.app.postRunnable(new Runnable() {
                                        public void run() {
                                            leaderboard = result;
                                        }
                                    });
                                }
                            });
                        }
                    }
                });
            }
        };
        if (createAccount) firebase.createAccount(email.trim(), password, cb);
        else firebase.signIn(email.trim(), password, cb);
    }

    @Override
    public void render() {
        float delta = Math.min(Gdx.graphics.getDeltaTime(), 0.05f);
        animationTime += delta;
        Game.State beforeUpdate = game.getState();
        game.update(delta);
        if (game.getState() == Game.State.PLAYING) {
            int round = game.getRoundNumber();
            int shownSecond = (int) Math.ceil(game.getTimeLeft());
            if (round != lastTimerRound) {
                lastTimerRound = round;
                lastTimerSecond = shownSecond;
            } else if (lastTimerSecond >= 0 && shownSecond < lastTimerSecond) {
                audio.playTick();
                lastTimerSecond = shownSecond;
            }
        }
        if (beforeUpdate == Game.State.PLAYING && game.getState() != Game.State.PLAYING) {
            audio.playGameOver();
            uploadFinalScore();
        }
        if (feedbackTimer > 0) feedbackTimer = Math.max(0, feedbackTimer - delta);
        Gdx.gl.glClearColor(0.055f, 0.075f, 0.11f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        drawBackground();

        batch.begin();
        if (game.getState() == Game.State.MENU) drawMenu();
        else if (game.getState() == Game.State.LOGIN) drawLogin();
        else if (game.getState() == Game.State.PLAYING) drawGame();
        else drawGameOver();
        batch.end();
    }

    private void drawBackground() {
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(new Color(0.07f, 0.10f, 0.15f, 1));
        shapes.rect(0, 0, 800, 600);
        // Subtle decorative grid, matching the original tile-based project.
        shapes.setColor(new Color(0.10f, 0.14f, 0.20f, 0.55f));
        for (int x = 0; x < 800; x += 40) shapes.rect(x, 0, 1, 600);
        for (int y = 0; y < 600; y += 40) shapes.rect(0, y, 800, 1);
        shapes.end();
    }

    private void uploadFinalScore() {
        if (scoreSubmitted) return;
        scoreSubmitted = true;
        if (firebase.isConfigured() && firebase.isSignedIn()) {
            firebase.saveScore(game.getPlayer().getUsername(), game.getPlayer().getScore(),
                new FirebaseService.Callback() {
                    public void complete(final boolean ok, final String message) {
                        Gdx.app.postRunnable(new Runnable() {
                            public void run() { cloudMessage = message; }
                        });
                        if (ok) {
                            firebase.getTopThree(new FirebaseService.Callback() {
                                public void complete(final boolean loaded, final String result) {
                                    Gdx.app.postRunnable(new Runnable() {
                                        public void run() { leaderboard = result; }
                                    });
                                }
                            });
                        }
                    }
                });
        } else if (!firebase.isSignedIn()) {
            cloudMessage = "Local score only — sign in from the welcome menu to upload scores.";
        }
    }

    private void drawMenu() {
        text("WORD RUSH", 290, 465, Color.WHITE);
        text("A timed five-letter word challenge", 220, 410, Color.LIGHT_GRAY);
        text("Press ENTER to log in / create an account", 190, 320, Color.CYAN);
        text("Press SPACE to play a local game", 220, 275, Color.WHITE);
        text("Cloud: " + cloudMessage, 55, 125, Color.LIGHT_GRAY);
        drawLeaderboard(leaderboard, 55, 95);
        text("Round 1 starts at 40 seconds; each new round has 1 second less.", 130, 205, Color.LIGHT_GRAY);
        text("Best score is uploaded to Firebase after the run when signed in.", 112, 165, Color.LIGHT_GRAY);
    }

    private void drawLogin() {
        text("PLAYER LOGIN", 295, 475, Color.WHITE);
        text("Email address: " + email + (enteringPassword ? "" : "  <"), 180, 390, Color.CYAN);
        String hidden = "";
        for (int i=0; i<password.length(); i++) hidden += "*";
        text("Password: " + hidden + (enteringPassword ? "  <" : ""), 180, 340, Color.CYAN);
        text("Enter a valid email. TAB switches fields; BACKSPACE deletes.", 105, 265, Color.LIGHT_GRAY);
        text("Password must be at least 6 characters. F1 toggles account mode.", 70, 220, Color.LIGHT_GRAY);
        text(createAccount ? "Mode: CREATE ACCOUNT" : "Mode: SIGN IN", 260, 180, Color.YELLOW);
        drawWrappedMessage(cloudMessage, 70, 112, 76, 20, Color.WHITE);
        drawLeaderboard(leaderboard, 80, 45);
    }

    private void drawGame() {
        text("WORD RUSH", 50, 555, Color.WHITE);
        text("SCORE: " + game.getPlayer().getScore(), 50, 515, Color.GREEN);
        text("ROUND: " + game.getRoundNumber(), 280, 515, Color.WHITE);
        int secondsLeft = (int) Math.ceil(game.getTimeLeft());
        text("TIME LEFT: " + secondsLeft + "s", 525, 515,
            secondsLeft <= 5 ? Color.RED : Color.CYAN);

        // end the spritebatch before shaperenderer takes everything ever
        // final girl
        batch.end();
        float left = 300, bottom = 90, size = 54, gap = 8;
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        for (int r = 0; r < 6; r++) {
            for (int c = 0; c < 5; c++) {
                int colorCode = game.tileColor(r, c);
                Color tile = new Color(0.18f, 0.22f, 0.28f, 1);
                if (colorCode == 2) tile = new Color(0.20f, 0.62f, 0.38f, 1);
                if (colorCode == 1) tile = new Color(0.78f, 0.63f, 0.20f, 1);
                if (colorCode == 3) tile = new Color(0.28f, 0.31f, 0.36f, 1);
                if (r == feedbackRow && feedbackTimer > 0) {
                    float glow = feedbackTimer / 0.35f * 0.16f;
                    tile = new Color(Math.min(1, tile.r + glow), Math.min(1, tile.g + glow), Math.min(1, tile.b + glow), 1);
                }
                if (r == game.getCurrentRow() && game.getCurrentGuess().length() > c) {
                    float pulse = 0.04f * (float) Math.sin(animationTime * 7);
                    tile = new Color(Math.min(1, tile.r + pulse), Math.min(1, tile.g + pulse), Math.min(1, tile.b + pulse), 1);
                }
                shapes.setColor(tile);
                shapes.rect(left + c * (size + gap), bottom + (5 - r) * (size + gap), size, size);
            }
        }
        shapes.end();
        batch.begin();

        // put ur letters on the actual tiles so u can see what u guessed
        for (int r = 0; r < 6; r++) {
            for (int c = 0; c < 5; c++) {
                String cell = game.getCell(r, c);
                if (!cell.isEmpty()) {
                    float x = left + c * (size + gap) + 17;
                    float y = bottom + (5 - r) * (size + gap) + 36;
                    font.setColor(Color.WHITE);
                    font.draw(batch, cell, x, y);
                }
            }
        }
        text(game.getStatus(), 125, 65, Color.WHITE);
        text("Type A-Z • BACKSPACE deletes • ENTER submits your guess", 105, 30, Color.LIGHT_GRAY);
    }

    private void drawGameOver() {
        text(game.getState() == Game.State.WON ? "YOU WIN!" : "GAME OVER", 300, 465,
            game.getState() == Game.State.WON ? Color.GREEN : Color.RED);
        text("FINAL SCORE: " + game.getPlayer().getScore(), 275, 400, Color.WHITE);
        text("You completed " + game.getPlayer().getScore() + " words.", 265, 350, Color.CYAN);
        text(game.getStatus(), 150, 295, Color.LIGHT_GRAY);
        text(game.getState() == Game.State.WON ? "Great job! Press ENTER or SPACE to play again" : "Press ENTER or SPACE to restart", 155, 205, Color.GREEN);
        text("Press ESC to return to the welcome menu", 185, 160, Color.LIGHT_GRAY);
        text(cloudMessage, 100, 90, Color.WHITE);
        drawLeaderboard(leaderboard, 100, 40);
    }


    private void drawWrappedMessage(String value, float x, float y, int maxChars, float lineGap, Color color) {
        if (value == null) return;
        String remaining = value;
        int line = 0;
        while (!remaining.isEmpty() && line < 3) {
            int cut = Math.min(maxChars, remaining.length());
            if (cut < remaining.length()) {
                int space = remaining.lastIndexOf(' ', cut);
                if (space > 0) cut = space;
            }
            text(remaining.substring(0, cut), x, y - line * lineGap, color);
            remaining = remaining.substring(cut).trim();
            line++;
        }
    }

    private void drawLeaderboard(String value, float x, float y) {
        String[] lines = value.split("\\n");
        for (int i = 0; i < lines.length; i++) text(lines[i], x, y - i * 22, Color.YELLOW);
    }

    private void text(String value, float x, float y, Color color) {
        font.setColor(color);
        font.draw(batch, value, x, y);
    }

    @Override public void resize(int width, int height) {}
    @Override public void pause() {}
    @Override public void resume() {}

    @Override
    public void dispose() {
        shapes.dispose();
        batch.dispose();
        font.dispose();
        audio.dispose();
    }
}
