package com.neonslice.models;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.ArcType;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class Fruit {
    public double x, y;
    public double vx, vy;
    public double radius;
    public boolean isBomb;
    public boolean sliced = false;

    // Fruit type
    public enum FruitType { WATERMELON, MANGO, ORANGE, APPLE, BOMB }
    public FruitType type;

    // Sliced pieces drift
    public double[] p1 = {0, 0};
    public double[] p2 = {0, 0};
    private double gravity = 0.0;   // float upwards

    public double cutAngle = 0;
    public double angle1 = 0;
    public double angle2 = 0;
    private double rotSpeed1 = 0;
    private double rotSpeed2 = 0;
    private double p1vx = 0, p1vy = 0;
    private double p2vx = 0, p2vy = 0;

    private List<Particle> particles = new ArrayList<>();
    private static final Random RNG = new Random();

    public Fruit(double sw, double sh) {
        this.radius = 32 + RNG.nextDouble() * 16;
        this.x = radius + RNG.nextDouble() * (sw - 2 * radius);
        this.y = sh + radius;

        // ── MUCH SLOWER upward velocity ──────────────────────────
        this.vy = -(7 + RNG.nextDouble() * 3.5);    // was 10-15, now 7-10.5
        this.vx = (sw / 2 - x) * 0.008 + (RNG.nextDouble() - 0.5) * 1.5;

        this.isBomb = RNG.nextDouble() < 0.15;

        if (isBomb) {
            type = FruitType.BOMB;
        } else {
            FruitType[] types = {
                FruitType.WATERMELON,
                FruitType.MANGO,
                FruitType.ORANGE,
                FruitType.APPLE
            };
            type = types[RNG.nextInt(types.length)];
        }
    }

    public void update(double dt) {
        if (!sliced) {
            x  += vx * dt;
            y  += vy * dt;
            vy += gravity * dt;
        } else {
            p1[0] += p1vx * dt;  p1[1] += p1vy * dt + gravity * dt;
            p2[0] += p2vx * dt;  p2[1] += p2vy * dt + gravity * dt;
            angle1 += rotSpeed1 * dt;
            angle2 += rotSpeed2 * dt;
            y  += vy * dt;
            vy += gravity * dt;
            particles.forEach(p -> p.update(dt));
        }
    }

    public void draw(GraphicsContext gc) {
        if (!sliced) drawWhole(gc);
        else         drawSliced(gc);
    }

    // ── Draw whole fruit ─────────────────────────────────────────
    private void drawWhole(GraphicsContext gc) {
        double r = radius;
        switch (type) {
            case WATERMELON -> drawWatermelon(gc, x, y, r, false);
            case MANGO      -> drawMango(gc, x, y, r, false);
            case ORANGE     -> drawOrange(gc, x, y, r, false);
            case APPLE      -> drawApple(gc, x, y, r, false);
            case BOMB       -> drawBomb(gc, x, y, r);
        }
    }

    // ── Draw sliced halves ───────────────────────────────────────
    private void drawSliced(GraphicsContext gc) {
        double cutDeg = Math.toDegrees(cutAngle);
        switch (type) {
            case WATERMELON -> {
                drawWatermelonHalf(gc, x + p1[0], y + p1[1], radius, true, cutDeg + angle1);
                drawWatermelonHalf(gc, x + p2[0], y + p2[1], radius, false, cutDeg + angle2);
            }
            case MANGO -> {
                drawMangoHalf(gc, x + p1[0], y + p1[1], radius, true, cutDeg + angle1);
                drawMangoHalf(gc, x + p2[0], y + p2[1], radius, false, cutDeg + angle2);
            }
            case ORANGE -> {
                drawOrangeHalf(gc, x + p1[0], y + p1[1], radius, true, cutDeg + angle1);
                drawOrangeHalf(gc, x + p2[0], y + p2[1], radius, false, cutDeg + angle2);
            }
            case APPLE -> {
                drawAppleHalf(gc, x + p1[0], y + p1[1], radius, true, cutDeg + angle1);
                drawAppleHalf(gc, x + p2[0], y + p2[1], radius, false, cutDeg + angle2);
            }
            default -> {}
        }
        particles.forEach(p -> p.draw(gc));
    }

    // ════════════════════════════════════════════════════════════
    // WATERMELON
    private void drawWatermelon(GraphicsContext gc, double cx, double cy, double r, boolean half) {
        // Green rind
        gc.setFill(Color.rgb(34, 139, 34));
        gc.fillOval(cx - r, cy - r, r*2, r*2);
        // Dark green stripes
        gc.setStroke(Color.rgb(0, 80, 0));
        gc.setLineWidth(2);
        for (int i = -1; i <= 1; i++) {
            double sx = cx + i * r * 0.5;
            gc.strokeLine(sx, cy - r, sx, cy + r);
        }
        // Red flesh (slightly smaller)
        gc.setFill(Color.rgb(220, 40, 60));
        gc.fillOval(cx - r*0.82, cy - r*0.82, r*1.64, r*1.64);
        // Seeds
        gc.setFill(Color.rgb(20, 10, 10));
        double[][] seeds = {{0,-r*0.35},{-r*0.3,r*0.1},{r*0.3,r*0.1},{0,r*0.3}};
        for (double[] s : seeds)
            gc.fillOval(cx + s[0]-3, cy + s[1]-5, 5, 8);
        // Shine
        gc.setFill(Color.color(1,1,1,0.25));
        gc.fillOval(cx - r*0.45, cy - r*0.45, r*0.35, r*0.25);
    }

    private void drawWatermelonHalf(GraphicsContext gc, double cx, double cy, double r, boolean left, double angle) {
        gc.save();
        gc.translate(cx, cy);
        gc.rotate(angle);
        int start = left ? 90 : 270;
        gc.setFill(Color.rgb(34, 139, 34));
        gc.fillArc(-r, -r, r*2, r*2, start, 180, ArcType.CHORD);
        gc.setFill(Color.rgb(220, 40, 60));
        gc.fillArc(-r*0.82, -r*0.82, r*1.64, r*1.64, start, 180, ArcType.CHORD);
        gc.setFill(Color.rgb(20,10,10));
        gc.fillOval((left?-r*0.3:r*0.1)-3, -4, 5, 8);
        gc.restore();
    }

    // ════════════════════════════════════════════════════════════
    // MANGO
    private void drawMango(GraphicsContext gc, double cx, double cy, double r, boolean half) {
        // Body (slightly oval)
        gc.setFill(Color.rgb(255, 160, 0));
        gc.fillOval(cx - r*0.85, cy - r, r*1.7, r*2);
        // Yellow centre blush
        gc.setFill(Color.rgb(255, 220, 60));
        gc.fillOval(cx - r*0.5, cy - r*0.55, r, r);
        // Stem
        gc.setStroke(Color.rgb(80, 50, 10));
        gc.setLineWidth(3);
        gc.strokeLine(cx, cy - r, cx, cy - r - 12);
        // Shine
        gc.setFill(Color.color(1,1,1,0.3));
        gc.fillOval(cx - r*0.35, cy - r*0.4, r*0.3, r*0.2);
    }

    private void drawMangoHalf(GraphicsContext gc, double cx, double cy, double r, boolean left, double angle) {
        gc.save();
        gc.translate(cx, cy);
        gc.rotate(angle);
        int start = left ? 90 : 270;
        gc.setFill(Color.rgb(255, 160, 0));
        gc.fillArc(-r*0.85, -r, r*1.7, r*2, start, 180, ArcType.CHORD);
        // Flesh inner
        gc.setFill(Color.rgb(255, 215, 50));
        gc.fillArc(-r*0.6, -r*0.75, r*1.2, r*1.5, start, 180, ArcType.CHORD);
        // Seed
        gc.setFill(Color.rgb(180,120,30));
        gc.fillOval(-6, -r*0.3, 12, r*0.6);
        gc.restore();
    }

    // ════════════════════════════════════════════════════════════
    // ORANGE
    private void drawOrange(GraphicsContext gc, double cx, double cy, double r, boolean half) {
        gc.setFill(Color.rgb(255, 140, 0));
        gc.fillOval(cx-r, cy-r, r*2, r*2);
        // Texture dots
        gc.setFill(Color.rgb(230, 115, 0));
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            gc.fillOval(cx + Math.cos(a)*r*0.55 - 2, cy + Math.sin(a)*r*0.55 - 2, 4, 4);
        }
        gc.setStroke(Color.rgb(200,100,0));
        gc.setLineWidth(1);
        gc.strokeOval(cx-r*0.5, cy-r*0.5, r, r);
        // Stem
        gc.setStroke(Color.rgb(60,120,30));
        gc.setLineWidth(3);
        gc.strokeLine(cx, cy-r, cx, cy-r-10);
        gc.setFill(Color.color(1,1,1,0.28));
        gc.fillOval(cx-r*0.38, cy-r*0.4, r*0.28, r*0.2);
    }

    private void drawOrangeHalf(GraphicsContext gc, double cx, double cy, double r, boolean left, double angle) {
        gc.save();
        gc.translate(cx, cy);
        gc.rotate(angle);
        int start = left ? 90 : 270;
        gc.setFill(Color.rgb(255, 140, 0));
        gc.fillArc(-r, -r, r*2, r*2, start, 180, ArcType.CHORD);
        gc.setFill(Color.rgb(255, 200, 100));
        gc.fillArc(-r*0.65, -r*0.65, r*1.3, r*1.3, start, 180, ArcType.CHORD);
        // Segments
        gc.setStroke(Color.rgb(230,140,0));
        gc.setLineWidth(1.5);
        for (int i = 0; i < 4; i++) {
            double a = Math.toRadians(start + i*45);
            gc.strokeLine(0, 0, Math.cos(a)*r*0.65, Math.sin(a)*r*0.65);
        }
        gc.restore();
    }

    // ════════════════════════════════════════════════════════════
    // APPLE
    private void drawApple(GraphicsContext gc, double cx, double cy, double r, boolean half) {
        gc.setFill(Color.rgb(210, 30, 30));
        gc.fillOval(cx-r, cy-r*0.92, r*2, r*1.9);
        // Leaf
        gc.setFill(Color.rgb(50, 160, 50));
        gc.fillOval(cx, cy-r-4, r*0.5, r*0.35);
        // Stem
        gc.setStroke(Color.rgb(100, 60, 10));
        gc.setLineWidth(3);
        gc.strokeLine(cx, cy-r, cx+2, cy-r-14);
        // Shine
        gc.setFill(Color.color(1,1,1,0.32));
        gc.fillOval(cx-r*0.38, cy-r*0.42, r*0.28, r*0.2);
    }

    private void drawAppleHalf(GraphicsContext gc, double cx, double cy, double r, boolean left, double angle) {
        gc.save();
        gc.translate(cx, cy);
        gc.rotate(angle);
        int start = left ? 90 : 270;
        gc.setFill(Color.rgb(210,30,30));
        gc.fillArc(-r, -r*0.92, r*2, r*1.9, start, 180, ArcType.CHORD);
        gc.setFill(Color.rgb(255,230,200));
        gc.fillArc(-r*0.65, -r*0.65, r*1.3, r*1.25, start, 180, ArcType.CHORD);
        // Core
        gc.setFill(Color.rgb(220,200,150));
        gc.fillOval(-4, -r*0.25, 8, r*0.5);
        gc.restore();
    }

    // ════════════════════════════════════════════════════════════
    // BOMB
    private void drawBomb(GraphicsContext gc, double cx, double cy, double r) {
        gc.setFill(Color.rgb(15, 15, 15));
        gc.fillOval(cx-r, cy-r, r*2, r*2);
        // Red glow ring
        gc.setStroke(Color.rgb(255, 60, 0));
        gc.setLineWidth(3);
        gc.strokeOval(cx-r, cy-r, r*2, r*2);
        // Skull cross (simple X)
        gc.setStroke(Color.rgb(255, 60, 0));
        gc.setLineWidth(3);
        gc.strokeLine(cx-r*0.4, cy-r*0.4, cx+r*0.4, cy+r*0.4);
        gc.strokeLine(cx+r*0.4, cy-r*0.4, cx-r*0.4, cy+r*0.4);
        // Fuse
        gc.setStroke(Color.rgb(180, 130, 30));
        gc.setLineWidth(3);
        gc.strokeLine(cx+r*0.3, cy-r, cx+r*0.5, cy-r-16);
        // Spark
        gc.setFill(Color.ORANGE);
        gc.fillOval(cx+r*0.5-4, cy-r-20, 8, 8);
    }

    // ── Slice trigger ────────────────────────────────────────────
    public void slice() {
        slice(0.0);
    }

    public void slice(double slashAngle) {
        if (sliced) return;
        sliced = true;
        this.cutAngle = slashAngle;

        double perpAngle = slashAngle + Math.PI / 2.0;
        double driftSpeed = 2.5;

        p1vx = -Math.cos(perpAngle) * driftSpeed;
        p1vy = -Math.sin(perpAngle) * driftSpeed;
        p2vx = Math.cos(perpAngle) * driftSpeed;
        p2vy = Math.sin(perpAngle) * driftSpeed;

        rotSpeed1 = -3.0 - RNG.nextDouble() * 5.0;
        rotSpeed2 = 3.0 + RNG.nextDouble() * 5.0;

        if (!isBomb) {
            Color juiceCol = switch(type) {
                case WATERMELON -> Color.rgb(220,40,60);
                case MANGO      -> Color.rgb(255,200,0);
                case ORANGE     -> Color.rgb(255,140,0);
                case APPLE      -> Color.rgb(255,80,80);
                default         -> Color.WHITE;
            };
            for (int i = 0; i < 22; i++) {
                particles.add(new Particle(x, y, juiceCol, slashAngle));
            }
        }
    }

    public boolean isOffScreen(double sw, double sh) { return y > sh + radius*2 || y < -radius*2 || x < -radius*2 || x > sw + radius*2; }

    // ── Particle ─────────────────────────────────────────────────
    private static class Particle {
        double px, py, pvx, pvy, pr, alpha = 1.0;
        Color col;
        Particle(double x, double y, Color c, double slashAngle) {
            px=x; py=y; col=c;
            double speed = RNG.nextDouble() * 8 + 2;
            double spreadAngle = slashAngle + (RNG.nextDouble() - 0.5) * 0.5;
            pvx = Math.cos(spreadAngle) * speed + (RNG.nextDouble() - 0.5) * 2;
            pvy = Math.sin(spreadAngle) * speed + (RNG.nextDouble() - 0.5) * 2;
            pr  = RNG.nextDouble()*5+2;
        }
        void update(double dt) { px += pvx * dt; py += pvy * dt; pvy += 0.18 * dt; alpha -= 0.022 * dt; }
        void draw(GraphicsContext gc) {
            if (alpha>0) {
                gc.setFill(Color.color(col.getRed(),col.getGreen(),col.getBlue(),Math.max(0,alpha)));
                gc.fillOval(px, py, pr, pr);
            }
        }
    }
}
