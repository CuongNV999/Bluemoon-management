package com.bluemoon.util;

import javafx.animation.AnimationTimer;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

import java.util.Random;

/** Tuyết rơi hai lớp: hạt nhỏ rõ nét ở gần, hạt lớn mờ rơi chậm ở xa. */
public final class SnowEffect {

    private SnowEffect() {}

    public static void attach(Pane layer, int count) {
        layer.setMouseTransparent(true);
        Random rnd = new Random();

        Circle[] flakes = new Circle[count];
        double[] xFrac = new double[count];
        double[] y = new double[count];
        double[] speed = new double[count];
        double[] drift = new double[count];
        double[] phase = new double[count];

        for (int i = 0; i < count; i++) {
            boolean far = i % 4 == 0; // 1/4 số hạt là hạt lớn, mờ, rơi chậm
            Circle flake;
            if (far) {
                flake = new Circle(4 + rnd.nextDouble() * 3, Color.web("#ffffff", 0.18 + rnd.nextDouble() * 0.17));
                flake.setEffect(new GaussianBlur(2.5));
                speed[i] = 14 + rnd.nextDouble() * 16;
            } else {
                flake = new Circle(1.2 + rnd.nextDouble() * 1.6, Color.web("#ffffff", 0.55 + rnd.nextDouble() * 0.35));
                speed[i] = 30 + rnd.nextDouble() * 32;
            }
            flakes[i] = flake;
            xFrac[i] = rnd.nextDouble();
            y[i] = rnd.nextDouble() * 560;
            drift[i] = 8 + rnd.nextDouble() * 14;
            phase[i] = rnd.nextDouble() * Math.PI * 2;
            layer.getChildren().add(flake);
        }

        AnimationTimer timer = new AnimationTimer() {
            private long last = 0;
            private double t = 0;

            @Override
            public void handle(long now) {
                if (last == 0) { last = now; return; }
                double dt = Math.min((now - last) / 1e9, 0.05);
                last = now;
                t += dt;

                double w = layer.getWidth();
                double h = layer.getHeight();
                if (w <= 0 || h <= 0) return;

                for (int i = 0; i < flakes.length; i++) {
                    y[i] += speed[i] * dt;
                    if (y[i] > h + 12) {
                        y[i] = -12;
                        xFrac[i] = rnd.nextDouble();
                    }
                    flakes[i].setCenterX(xFrac[i] * w + Math.sin(t * 0.9 + phase[i]) * drift[i]);
                    flakes[i].setCenterY(y[i]);
                }
            }
        };
        timer.start();

        // Dừng hoạt ảnh khi màn hình đăng nhập bị đóng
        layer.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene == null) timer.stop();
        });
    }
}