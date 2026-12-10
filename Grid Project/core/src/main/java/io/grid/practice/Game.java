package io.grid.practice;

import com.badlogic.gdx.math.MathUtils;

public class Game {
    public enum State { MENU, LOGIN, PLAYING, GAME_OVER, WON }

    private final Player player;
    private final WordBank words;
    private String target;
    private String[][] guesses = new String[6][5];
    private int[] rowStates = new int[6]; // number of submitted rows
    private int currentRow;
    private String currentGuess = "";
    private float timeLeft;
    private float roundLimit;
    private int roundNumber;
    private State state = State.MENU;
    private String status = "Guess the five-letter word!";

    public Game(Player player, WordBank words) {
        this.player = player;
        this.words = words;
    }

    public void start() {
        player.resetScore();
        roundNumber = 1;
        state = State.PLAYING;
        nextWord();
    }

    private void nextWord() {
        target = words.randomWord();
        guesses = new String[6][5];
        rowStates = new int[6];
        currentRow = 0;
        currentGuess = "";
        roundLimit = Math.max(1.0f, 40.0f - (roundNumber - 1));
        timeLeft = roundLimit;
        status = "Type a five-letter word and press ENTER";
    }

    public void update(float delta) {
        if (state != State.PLAYING) return;
        timeLeft -= delta;
        if (timeLeft <= 0) {
            timeLeft = 0;
            state = State.GAME_OVER;
            status = "Time is up! The word was " + target;
        }
    }

    public void addLetter(char c) {
        if (state == State.PLAYING && currentGuess.length() < 5 && c >= 'A' && c <= 'Z') {
            currentGuess += c;
        }
    }

    public void backspace() {
        if (state == State.PLAYING && currentGuess.length() > 0)
            currentGuess = currentGuess.substring(0, currentGuess.length() - 1);
    }

    public boolean submitGuess() {
        if (state != State.PLAYING) return false;
        if (!words.isValid(currentGuess)) {
            status = "Enter exactly five letters.";
            return false;
        }
        if (!words.isInWordList(currentGuess)) {
            status = "Word not found. Try another!!!";
            return false;
        }
        for (int i = 0; i < 5; i++) guesses[currentRow][i] = currentGuess.substring(i, i + 1);
        rowStates[currentRow] = 1;
        if (currentGuess.equals(target)) {
            player.addPoint();
            if (player.getScore() >= 10) {
                state = State.WON;
                status = "You solved 10 words. You win!";
            } else {
                roundNumber++;
                nextWord();
                status = "CORRECT! +1 POINT — next round: " + ((int) roundLimit) + " seconds";
            }
            return true;
        }
        currentRow++;
        currentGuess = "";
        if (currentRow >= 6) {
            status = "No guesses left. The word was " + target;
            state = State.GAME_OVER;
        } else {
            status = "Not quite. Keep going!";
        }
        return false;
    }

    public int tileColor(int row, int col) {
        if (rowStates[row] == 0 || guesses[row][col] == null) return 0;
        char letter = guesses[row][col].charAt(0);
        if (letter == target.charAt(col)) return 2; // Green: exact position.

        int targetCount = 0;
        int greenCount = 0;
        for (int i = 0; i < 5; i++) {
            if (target.charAt(i) == letter) targetCount++;
            if (guesses[row][i].charAt(0) == letter && target.charAt(i) == letter) greenCount++;
        }
        int remaining = targetCount - greenCount;
        // green then yellow then gray yup yup yup this is code rot
        for (int i = 0; i <= col; i++) {
            if (guesses[row][i].charAt(0) == letter && target.charAt(i) != letter) {
                if (remaining > 0) {
                    if (i == col) return 1;
                    remaining--;
                } else if (i == col) {
                    return 3; // WRONG
                }
            }
        }
        return 3;
    }

    public Player getPlayer() { return player; }
    public String getTarget() { return target; }
    public String getCurrentGuess() { return currentGuess; }
    public String getCell(int r, int c) {
        if (rowStates[r] == 1 && guesses[r][c] != null) return guesses[r][c];
        if (r == currentRow && c < currentGuess.length()) return currentGuess.substring(c, c + 1);
        return "";
    }
    public float getTimeLeft() { return timeLeft; }
    public float getRoundLimit() { return roundLimit; }
    public int getRoundNumber() {
        return roundNumber;
    }

    public int getCurrentRow() {
        return currentRow;
    }
    public State getState() { return state; }
    public void setState(State s) { state = s; }
    public String getStatus() { return status; }
}
