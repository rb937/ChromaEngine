package com.chromaengine.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

final class ResizeDialog extends Dialog<ResizeDialog.Size> {
    record Size(int width, int height) {}

    private final int width;
    private final int height;
    private final TextField widthField = new TextField();
    private final TextField heightField = new TextField();
    private final CheckBox lock = new CheckBox("Keep aspect ratio");
    private final Label feedback = new Label();
    private final ButtonType resize = new ButtonType("Resize", ButtonBar.ButtonData.OK_DONE);
    private boolean updating;

    ResizeDialog(Window owner, int width, int height) {
        this.width = width;
        this.height = height;
        initOwner(owner);
        setTitle("Resize image");
        var pane = getDialogPane();
        pane.getStylesheets().addAll(owner.getScene().getStylesheets());
        pane.getStyleClass().add("app-root");
        pane.getButtonTypes().addAll(resize, ButtonType.CANCEL);
        pane.lookupButton(resize).getStyleClass().add("primary");

        var scales = new HBox(6);
        for (double factor : new double[]{0.5, 1, 2, 3, 4, 8}) {
            var button = new Button(factor == 0.5 ? "½×" : (int) factor + "×");
            button.setOnAction(e -> setSize(scaled(width, factor), scaled(height, factor)));
            scales.getChildren().add(button);
        }
        var presets = new HBox(6);
        for (int edge : new int[]{16, 32, 64, 128, 256, 512}) {
            var button = new Button(Integer.toString(edge));
            button.setOnAction(e -> {
                double factor = (double) edge / Math.max(width, height);
                if (lock.isSelected()) setSize(scaled(width, factor), scaled(height, factor));
                else setSize(edge, edge);
            });
            presets.getChildren().add(button);
        }
        var presetLabel = new Label("Longest side (px)");
        lock.setSelected(true);
        lock.setOnAction(e -> {
            presetLabel.setText(lock.isSelected() ? "Longest side (px)" : "Square size (px)");
            changed(true);
        });
        var fields = new HBox(10, field("Width (px)", widthField), field("Height (px)", heightField));
        fields.setAlignment(Pos.CENTER_LEFT);
        widthField.textProperty().addListener(o -> changed(true));
        heightField.textProperty().addListener(o -> changed(false));
        var content = new VBox(10, new Label("Nearest neighbor   ·   " + width + " × " + height + " px"),
                scales, presetLabel, presets, fields, lock, feedback);
        content.setPadding(new Insets(16, 16, 4, 16));
        feedback.getStyleClass().add("value-pill");
        pane.setContent(content);
        setSize(width, height);
        setResultConverter(button -> button == resize ? new Size(number(widthField), number(heightField)) : null);
    }

    private static VBox field(String name, TextField input) {
        input.setAccessibleText(name);
        input.setPrefColumnCount(10);
        input.setTextFormatter(new TextFormatter<>(change ->
                change.getControlNewText().matches("[0-9]{0,6}") ? change : null));
        return new VBox(5, new Label(name), input);
    }

    private static int number(TextField field) {
        return field.getText().isEmpty() ? 0 : Integer.parseInt(field.getText());
    }

    private static int scaled(int value, double factor) {
        return (int) Math.max(1, Math.min(999999, Math.round(value * factor)));
    }

    private void setSize(int w, int h) {
        updating = true;
        widthField.setText(Integer.toString(w));
        heightField.setText(Integer.toString(h));
        updating = false;
        validateSize();
    }

    private void changed(boolean fromWidth) {
        if (updating) return;
        int value = number(fromWidth ? widthField : heightField);
        if (lock.isSelected() && value > 0) {
            updating = true;
            if (fromWidth) heightField.setText(Integer.toString(scaled(height, (double) value / width)));
            else widthField.setText(Integer.toString(scaled(width, (double) value / height)));
            updating = false;
        }
        validateSize();
    }

    private void validateSize() {
        int w = number(widthField), h = number(heightField);
        boolean valid = w > 0 && h > 0 && w <= 32768 && h <= 32768 && (long) w * h <= 100_000_000;
        boolean unchanged = w == width && h == height;
        getDialogPane().lookupButton(resize).setDisable(!valid || unchanged);
        feedback.setText(!valid ? "Use 1–32,768 px per side, up to 100 MP."
                : unchanged ? "Original size" : "New size   " + w + " × " + h + " px");
    }
}
