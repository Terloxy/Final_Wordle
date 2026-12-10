package io.grid.practice;

public class Player {
    private String username;
    private int score;

    public Player(String username) {
        this.username = username;
        this.score = 0;
    }

    public String getUsername() { return username; }
    public int getScore() { return score; }
    public void addPoint() { score++; }
    public void resetScore() { score = 0; }
}
