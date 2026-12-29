package com.chromaengine.ui;

import javafx.scene.Cursor;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.paint.ImagePattern;

final class ImageCanvas {
    private final Canvas canvas;
    private final Slider zoom;
    private final Label percent;
    private final ImagePattern checks = checkerboard();
    private Image image;
    private double x, y, mouseX, mouseY;
    private java.util.function.BiConsumer<Integer,Integer> picker;
    private boolean sampling;
    private boolean fitting;
    private boolean settingZoom;

    ImageCanvas(Pane pane, Canvas canvas, Slider zoom, Label percent) {
        this.canvas = canvas;
        this.zoom = zoom;
        this.percent = percent;
        canvas.widthProperty().bind(pane.widthProperty());
        canvas.heightProperty().bind(pane.heightProperty());
        canvas.widthProperty().addListener(o -> resized());
        canvas.heightProperty().addListener(o -> resized());
        zoom.valueProperty().addListener((o, before, after) -> {
            if (!settingZoom) scale(before.doubleValue(), after.doubleValue(), canvas.getWidth()/2, canvas.getHeight()/2);
        });
        canvas.setOnScroll(e -> {
            if (image == null) return;
            if (e.isControlDown() || e.isShortcutDown()) {
                zoomAt(Math.pow(1.003, e.getDeltaY()), e.getX(), e.getY());
            } else {
                pan(x + e.getDeltaX(), y + e.getDeltaY());
            }
            e.consume();
        });
        canvas.setOnZoom(e -> {
            zoomAt(e.getZoomFactor(), e.getX(), e.getY());
            e.consume();
        });
        canvas.setOnMousePressed(e -> {
            sampling = picker != null && e.isPrimaryButtonDown();
            if (sampling) {
                pick(e.getX(), e.getY());
                return;
            }
            mouseX = e.getX() - x;
            mouseY = e.getY() - y;
            if (image != null) canvas.setCursor(Cursor.CLOSED_HAND);
        });
        canvas.setOnMouseDragged(e -> {
            if (!sampling) pan(e.getX() - mouseX, e.getY() - mouseY);
        });
        canvas.setOnMouseReleased(e -> {
            sampling = false;
            updateCursor();
        });
    }

    void setPicker(java.util.function.BiConsumer<Integer,Integer> picker) {
        this.picker = picker;
        updateCursor();
    }

    void pick(double px, double py) {
        if (picker == null || image == null) return;
        int ix = (int) Math.floor((px - Math.round(x)) / zoom.getValue());
        int iy = (int) Math.floor((py - Math.round(y)) / zoom.getValue());
        if (ix >= 0 && iy >= 0 && ix < image.getWidth() && iy < image.getHeight()) picker.accept(ix, iy);
    }

    private void updateCursor() {
        canvas.setCursor(image == null ? Cursor.DEFAULT : picker == null ? Cursor.OPEN_HAND : Cursor.CROSSHAIR);
    }

    void show(Image next) {
        image = next;
        updateCursor();
        draw();
    }

    void fit() {
        fitting = true;
        resized();
    }

    private void resized() {
        if (fitting && image != null && canvas.getWidth() > 0 && canvas.getHeight() > 0) {
            double ratio = Math.min(canvas.getWidth()/image.getWidth(), canvas.getHeight()/image.getHeight());
            settingZoom = true;
            zoom.setValue(ratio >= 1 ? Math.floor(ratio) : ratio);
            settingZoom = false;
            x = y = 0;
        }
        draw();
    }

    void zoomAt(double factor, double px, double py) {
        if (image == null) return;
        double old = zoom.getValue();
        double next = Math.clamp(old * factor, zoom.getMin(), zoom.getMax());
        if (next == old) return;
        double anchorX = (px - x)/old;
        double anchorY = (py - y)/old;
        settingZoom = true;
        zoom.setValue(next);
        settingZoom = false;
        pan(px - anchorX * next, py - anchorY * next);
    }

    private void scale(double old, double next, double px, double py) {
        pan(px - (px - x)*next/old, py - (py - y)*next/old);
    }

    void pan(double left, double top) {
        if (image == null) return;
        fitting = false;
        x = left;
        y = top;
        draw();
    }

    private static double bound(double offset, double size, double space) {
        return size <= space ? Math.floor((space - size)/2) : Math.clamp(offset, space - size, 0);
    }

    private void draw() {
        var g = canvas.getGraphicsContext2D();
        double w = canvas.getWidth(), h = canvas.getHeight();
        g.clearRect(0, 0, w, h);
        if (image == null) return;
        double z = zoom.getValue();
        double iw = image.getWidth()*z, ih = image.getHeight()*z;
        x = bound(x, iw, w);
        y = bound(y, ih, h);
        percent.setText(Math.round(z*100) + "%");
        g.setFill(checks);
        g.fillRect(Math.round(x), Math.round(y), iw, ih);
        g.setImageSmoothing(false);
        g.drawImage(image, Math.round(x), Math.round(y), iw, ih);
    }

    private static ImagePattern checkerboard() {
        var tile = new WritableImage(20, 20);
        var light = Color.web("#515563");
        var dark = Color.web("#373b47");
        for (int y = 0; y < 20; y++)
            for (int x = 0; x < 20; x++)
                tile.getPixelWriter().setColor(x, y, (x < 10) == (y < 10) ? light : dark);
        return new ImagePattern(tile, 0, 0, 20, 20, false);
    }
}
