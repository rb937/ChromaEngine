package com.chromaengine.ui;

import com.chromaengine.filters.Palette;
import javafx.geometry.Pos;
import javafx.scene.input.MouseButton;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import java.util.function.IntConsumer;

final class PaletteBar extends HBox {
    private static final int PAGE = 14;
    private final Label summary = new Label();
    private final HBox chips = new HBox(4);
    private final Button previous = new Button("‹");
    private final Button next = new Button("›");
    private final IntConsumer select;
    private final IntConsumer replace;
    private Palette palette;
    private int offset;

    PaletteBar(IntConsumer select, IntConsumer replace) {
        super(7);
        this.select = select;
        this.replace = replace;
        chips.setAlignment(Pos.CENTER_LEFT);
        setAlignment(Pos.CENTER_LEFT);
        previous.setAccessibleText("Previous colors");
        next.setAccessibleText("Next colors");
        previous.setOnAction(e -> { offset -= PAGE; render(); });
        next.setOnAction(e -> { offset += PAGE; render(); });
        getChildren().addAll(previous, chips, next, summary);
        loading();
    }

    void loading() {
        chips.getChildren().clear();
        summary.setText("Reading colors…");
        previous.setDisable(true);
        next.setDisable(true);
    }

    void show(Palette palette) {
        this.palette = palette;
        offset = 0;
        render();
    }

    private void render() {
        int end = Math.min(offset + PAGE, palette.colors().size());
        previous.setDisable(offset == 0);
        next.setDisable(end == palette.colors().size());
        chips.getChildren().clear();
        for (var swatch : palette.colors().subList(offset, end)) {
            String hex = String.format("#%06X", swatch.rgb());
            var chip = new Button();
            chip.getStyleClass().add("swatch");
            chip.setStyle("-fx-background-color: " + hex);
            String label = String.format("%s  ·  %,d px", hex, swatch.count());
            chip.setAccessibleText(label);
            chip.setTooltip(new Tooltip(label + "\nClick for From, right-click for To"));
            chip.setOnMouseClicked(event -> {
                if (event.getButton() == MouseButton.SECONDARY) replace.accept(swatch.rgb());
            });
            chip.setOnAction(e -> select.accept(swatch.rgb()));
            chips.getChildren().add(chip);
        }
        summary.setText(end == 0 ? "No visible colors" : palette.unique() == 1 ? "1 color"
                : String.format("%d–%d of %,d colors", offset+1,end,palette.unique()));
        summary.setTooltip(new Tooltip(String.format("%,d transparent pixels. Showing up to 256 most frequent colors.",palette.transparent())));
    }
}
