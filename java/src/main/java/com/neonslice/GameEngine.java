package com.neonslice;

import com.neonslice.models.Fruit;
import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.Stage;

import java.util.*;

public class GameEngine {

    // ── Layout ────────────────────────────────────────────────────
    private final int GAME_W;
    private final int GAME_H;
    private final int CAM_W;   // webcam panel width

    private GraphicsContext gc;
    private ImageView webcamView;
    private SocketServer server;

    // ── Game state ────────────────────────────────────────────────
    private enum State { MENU, PLAYING, PAUSED, GAMEOVER }
    private State state = State.MENU;

    private final List<Fruit>         fruits       = new ArrayList<>();
    private final List<double[]>      katanaTrail  = new ArrayList<>();   // slash trail
    private final List<FloatingScore> floats       = new ArrayList<>();

    private int    score = 0;
    private int    combo = 0;
    private int    lives = 5;

    private double timeScale        = 1.0;
    private long   freezeEndNs      = 0;
    private double shakeIntensity   = 0;

    private final Random rng = new Random();

    // ── Inner: floating score text ────────────────────────────────
    private static class FloatingScore {
        double x, y, alpha = 1.0;
        final String text;
        final Color  col;
        FloatingScore(double x, double y, String t, Color c) {
            this.x=x; this.y=y; text=t; col=c;
        }
        void update(double frameFactor)            { y -= 2.2 * frameFactor; alpha -= 0.025 * frameFactor; }
        boolean dead()           { return alpha <= 0; }
        void draw(GraphicsContext g) {
            g.setFont(Font.font("Arial", FontWeight.BOLD, 26));
            g.setFill(Color.color(col.getRed(), col.getGreen(), col.getBlue(),
                                  Math.max(0, alpha)));
            g.fillText(text, x, y);
        }
    }

    // ── Constructor ───────────────────────────────────────────────
    public GameEngine(int gameW, int gameH) {
        this.GAME_W = gameW;
        this.GAME_H = gameH;
        this.CAM_W  = (int)(gameW * 0.75);   // webcam = 75% of game panel width → bigger
    }

    // ── Entry point ───────────────────────────────────────────────
    public void start(Stage stage) {
        stage.setTitle("Neon Slice AI");

        webcamView = new ImageView();
        webcamView.setFitWidth(CAM_W);
        webcamView.setFitHeight(GAME_H);
        webcamView.setPreserveRatio(false);

        Canvas canvas = new Canvas(GAME_W, GAME_H);
        gc = canvas.getGraphicsContext2D();

        HBox root = new HBox(webcamView, canvas);
        root.setStyle("-fx-background-color: black;");

        stage.setScene(new Scene(root, CAM_W + GAME_W, GAME_H, Color.BLACK));
        stage.setResizable(false);
        stage.show();

        // TCP server
        server = new SocketServer(5005);
        Thread t = new Thread(server);
        t.setDaemon(true);
        t.start();

        stage.setOnCloseRequest(e -> { server.stop(); Platform.exit(); System.exit(0); });

        // Game loop
        new AnimationTimer() {
            long lastSpawn = 0;
            long lastTime = 0;
            @Override public void handle(long now) {
                if (lastTime == 0) {
                    lastTime = now;
                    return;
                }
                double elapsedSeconds = (now - lastTime) / 1_000_000_000.0;
                lastTime = now;

                // Clamp elapsed time to avoid huge jumps
                if (elapsedSeconds > 0.1) elapsedSeconds = 0.1;
                double frameFactor = elapsedSeconds * 60.0;

                update(now, frameFactor);
                draw();
                if (state == State.PLAYING && now - lastSpawn > 900_000_000L) {
                    if (fruits.size() < 4) spawnWave();
                    lastSpawn = now;
                }
            }
        }.start();
    }

    // ── Spawn ─────────────────────────────────────────────────────
    private void spawnWave() {
        int count = 1 + rng.nextInt(2);
        for (int i = 0; i < count; i++)
            fruits.add(new Fruit(GAME_W, GAME_H));
    }

    // ── Voice ─────────────────────────────────────────────────────
    private void speak(String msg) {
        new Thread(() -> {
            try {
                String cmd = "powershell -Command \"Add-Type -AssemblyName System.Speech;" +
                             "(New-Object System.Speech.Synthesis.SpeechSynthesizer).Speak('" + msg + "');\"";
                Runtime.getRuntime().exec(cmd);
            } catch (Exception ignored) {}
        }).start();
    }

    // ── Update ────────────────────────────────────────────────────
    private void update(long nowNs, double frameFactor) {
        // Sync webcam frame
        Image img = server.getCurrentImage();
        if (img != null) webcamView.setImage(img);

        String  gesture    = server.getCurrentGesture();
        boolean isSlashing = server.isSlashing();
        double  rawX       = server.getCurrentX();  // 0-1 normalised
        double  rawY       = server.getCurrentY();

        // Convert to game canvas coords
        double gx = rawX * GAME_W;
        double gy = rawY * GAME_H;
        boolean handPresent = rawX >= 0;

        // ── Gesture → state transitions ──
        if (gesture.equals("PALM")) {
            if (state == State.MENU || state == State.PAUSED) state = State.PLAYING;
            else if (state == State.GAMEOVER) resetGame();
        } else if (gesture.equals("FIST") && state == State.PLAYING) {
            state = State.PAUSED;
        } else if (gesture.equals("TWO_FINGERS") && state == State.PLAYING) {
            timeScale    = 0.1;
            freezeEndNs  = nowNs + 2_500_000_000L;
        }

        if (state != State.PLAYING) {
            katanaTrail.clear();
            return;
        }

        // Time-freeze fade back
        if (timeScale < 1.0 && nowNs > freezeEndNs)
            timeScale = Math.min(1.0, timeScale + 0.04 * frameFactor);

        // Screen shake decay
        if (shakeIntensity > 0) shakeIntensity = Math.max(0, shakeIntensity - 0.6 * frameFactor);

        // ── Katana trail ──────────────────────────────────────────
        // Always accumulate hand positions if hand is present to maintain trail history for collision and drawing
        if (handPresent) {
            katanaTrail.add(new double[]{gx, gy, isSlashing ? 1.0 : 0.0});
            if (katanaTrail.size() > 15) katanaTrail.remove(0);
        } else {
            katanaTrail.clear();
        }
        // ── Collision detection ───────────────────────────────────
        // Requires is_slashing AND at least 2 trail points
        if (isSlashing && katanaTrail.size() >= 2) {
            for (Fruit fruit : fruits) {
                if (fruit.sliced) continue;
                boolean hit = false;
                double slashAngle = 0;

                // Check 1: direct point-in-circle with generous buffer (+60px) for smooth slicing
                double dx = gx - fruit.x;
                double dy = gy - fruit.y;
                if (Math.sqrt(dx*dx + dy*dy) <= fruit.radius + 60) {
                    hit = true;
                    // Compute slash angle from the most recent segment
                    if (katanaTrail.size() >= 2) {
                        double[] A = katanaTrail.get(katanaTrail.size() - 2);
                        double[] B = katanaTrail.get(katanaTrail.size() - 1);
                        slashAngle = Math.atan2(B[1] - A[1], B[0] - A[0]);
                    }
                }

                // Check 2: each trail segment vs fruit circle with generous buffer (+60px)
                if (!hit) {
                    for (int i = 1; i < katanaTrail.size(); i++) {
                        double[] A = katanaTrail.get(i-1);
                        double[] B = katanaTrail.get(i);
                        if (B.length > 2 && B[2] == 1.0) {
                            if (segmentCircle(A[0], A[1], B[0], B[1],
                                              fruit.x, fruit.y, fruit.radius + 60)) {
                                hit = true;
                                slashAngle = Math.atan2(B[1] - A[1], B[0] - A[0]);
                                break;
                            }
                        }
                    }
                }

                if (hit) {
                    fruit.slice(slashAngle);
                    onFruitSliced(fruit);
                }
            }
        }

        // ── Physics update ────────────────────────────────────────
        Iterator<Fruit> it = fruits.iterator();
        while (it.hasNext()) {
            Fruit f = it.next();
            f.update(timeScale * frameFactor);
            if (f.isOffScreen(GAME_W, GAME_H)) {
                it.remove();
            }
        }

        // Floating scores
        floats.removeIf(FloatingScore::dead);
        floats.forEach(fs -> fs.update(frameFactor));
    }

    private void onFruitSliced(Fruit f) {
        if (f.isBomb) {
            lives--;
            combo        = 0;
            shakeIntensity = 18;
            floats.add(new FloatingScore(f.x, f.y, "BOMB!", Color.RED));
            speak("Watch out!");
            if (lives <= 0) {
                speak("Game Over!");
                state = State.GAMEOVER;
            }
        } else {
            int pts = 10 + combo * 2;
            score  += pts;
            combo++;
            shakeIntensity = (combo % 5 == 0) ? 6 : 0;
            floats.add(new FloatingScore(f.x, f.y, "+" + pts, Color.YELLOW));
            if      (combo == 3)  speak("Triple!");
            else if (combo == 5)  speak("Unstoppable!");
            else if (combo == 10) speak("Godlike!");
        }
    }

    // ── Draw ──────────────────────────────────────────────────────
    private void draw() {
        gc.save();

        if (shakeIntensity > 0) {
            gc.translate((rng.nextDouble()-0.5)*shakeIntensity,
                         (rng.nextDouble()-0.5)*shakeIntensity);
        }

        // Background
        if (timeScale < 1.0) gc.setFill(Color.rgb(70, 10, 55));
        else                  gc.setFill(Color.rgb(15, 30, 65));
        gc.fillRect(0, 0, GAME_W, GAME_H);

        // Subtle grid lines for depth
        gc.setStroke(Color.color(0.2, 0.4, 1.0, 0.07));
        gc.setLineWidth(1);
        for (int x = 0; x < GAME_W; x += 60)
            gc.strokeLine(x, 0, x, GAME_H);
        for (int y = 0; y < GAME_H; y += 60)
            gc.strokeLine(0, y, GAME_W, y);

        // Fruits
        fruits.forEach(f -> f.draw(gc));

        // ── Katana trail ──
        drawKatana();

        // Floating scores
        floats.forEach(fs -> fs.draw(gc));

        // HUD
        drawHud();
        if (state == State.MENU)
            drawOverlay("NEON SLICE AI", "Show OPEN PALM to Start");
        else if (state == State.PAUSED)
            drawOverlay("PAUSED", "Show OPEN PALM to Resume");
        else if (state == State.GAMEOVER)
            drawOverlay("GAME OVER", "Score: " + score + "   |   Show PALM to Retry");

        // Time-freeze overlay
        if (timeScale < 1.0) {
            gc.setFill(Color.color(0.8, 0, 0.9, 0.18));
            gc.fillRect(0, 0, GAME_W, GAME_H);
            gc.setFill(Color.color(1, 0.4, 1, 0.9));
            gc.setFont(Font.font("Arial", FontWeight.BOLD, 36));
            gc.fillText("⟳ TIME FREEZE", GAME_W/2.0 - 130, GAME_H - 50);
        }

        gc.restore();
    }

    private void drawKatana() {
        if (katanaTrail.size() < 2) return;
        int n = katanaTrail.size();

        // Pick blade colour by combo
        Color col = Color.rgb(0, 220, 255);
        if      (combo >= 10) col = Color.rgb(255, 210, 0);
        else if (combo >= 5)  col = Color.rgb(240, 0, 255);

        gc.setLineCap(StrokeLineCap.ROUND);
        gc.setLineJoin(StrokeLineJoin.ROUND);

        boolean isSlashing = server.isSlashing();

        for (int i = 1; i < n; i++) {
            double a = (double) i / n;            // 0→tail, 1→tip
            double[] from = katanaTrail.get(i-1);
            double[] to   = katanaTrail.get(i);

            if (isSlashing) {
                // Layer 1: soft outer glow (HUGE!)
                gc.setStroke(Color.color(col.getRed(), col.getGreen(), col.getBlue(), 0.25 * a));
                gc.setLineWidth(90 * a + 15);
                gc.strokeLine(from[0], from[1], to[0], to[1]);

                // Layer 2: colored core
                gc.setStroke(Color.color(col.getRed(), col.getGreen(), col.getBlue(), 0.8 * a));
                gc.setLineWidth(40 * a + 8);
                gc.strokeLine(from[0], from[1], to[0], to[1]);

                // Layer 3: thin sharp white-hot centre line
                gc.setStroke(Color.color(1, 1, 1, a));
                gc.setLineWidth(12 * a + 2);
                gc.strokeLine(from[0], from[1], to[0], to[1]);
            } else {
                // Not slashing: draw a very thin, faint, elegant guiding trail
                gc.setStroke(Color.color(col.getRed(), col.getGreen(), col.getBlue(), 0.15 * a));
                gc.setLineWidth(6 * a + 2);
                gc.strokeLine(from[0], from[1], to[0], to[1]);

                gc.setStroke(Color.color(1, 1, 1, 0.4 * a));
                gc.setLineWidth(2 * a + 1);
                gc.strokeLine(from[0], from[1], to[0], to[1]);
            }
        }

        // Draw a neat glowing pointer at the tip
        double[] tip = katanaTrail.get(n-1);
        if (isSlashing) {
            gc.setFill(Color.WHITE);
            gc.fillOval(tip[0] - 8, tip[1] - 8, 16, 16);
            gc.setStroke(col);
            gc.setLineWidth(3);
            gc.strokeOval(tip[0] - 12, tip[1] - 12, 24, 24);
        } else {
            gc.setFill(Color.color(col.getRed(), col.getGreen(), col.getBlue(), 0.6));
            gc.fillOval(tip[0] - 5, tip[1] - 5, 10, 10);
            gc.setStroke(Color.WHITE);
            gc.setLineWidth(1.5);
            gc.strokeOval(tip[0] - 7, tip[1] - 7, 14, 14);
        }
    }

    private void drawHud() {
        gc.setFont(Font.font("Arial", FontWeight.BOLD, 26));
        gc.setFill(Color.WHITE);
        gc.fillText("Score: " + score, 18, 38);

        if (combo > 1) {
            gc.setFill(Color.rgb(0, 255, 200));
            gc.fillText(combo + "x COMBO!", 18, 68);
        }

        // Lives
        gc.setFont(Font.font("Arial", FontWeight.BOLD, 24));
        for (int i = 0; i < lives; i++) {
            gc.setFill(Color.RED);
            gc.fillText("❤", GAME_W - 36 - i*32, 38);
        }
    }

    private void drawOverlay(String title, String sub) {
        gc.setFill(Color.color(0, 0, 0, 0.68));
        gc.fillRect(0, 0, GAME_W, GAME_H);
        gc.setFill(Color.rgb(0, 240, 255));
        gc.setFont(Font.font("Arial", FontWeight.BOLD, 58));
        gc.fillText(title, GAME_W/2.0 - 200, GAME_H/2.0 - 20);
        gc.setFill(Color.WHITE);
        gc.setFont(Font.font("Arial", FontWeight.NORMAL, 22));
        gc.fillText(sub, GAME_W/2.0 - 180, GAME_H/2.0 + 30);
    }

    private void resetGame() {
        fruits.clear();
        score = 0; combo = 0; lives = 5;
        timeScale = 1.0;
        state = State.PLAYING;
    }

    // ── Geometry helper ───────────────────────────────────────────
    private boolean segmentCircle(double ax, double ay, double bx, double by,
                                   double cx, double cy, double r) {
        double dx = bx-ax, dy = by-ay;
        double len2 = dx*dx + dy*dy;
        if (len2 == 0) {
            // Degenerate segment — just point check
            return Math.hypot(ax-cx, ay-cy) <= r;
        }
        double t = Math.max(0, Math.min(1, ((cx-ax)*dx + (cy-ay)*dy) / len2));
        double nx = ax + t*dx - cx;
        double ny = ay + t*dy - cy;
        return nx*nx + ny*ny <= r*r;
    }
}
