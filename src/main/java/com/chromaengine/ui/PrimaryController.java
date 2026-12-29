package com.chromaengine.ui;

import com.chromaengine.core.ImageManager;
import com.chromaengine.filters.AutoOutlineFilter;
import com.chromaengine.filters.OrphanPixelFilter;
import com.chromaengine.filters.PixelArtFilter;
import com.chromaengine.filters.Palette;
import com.chromaengine.filters.ReplaceColorFilter;
import javafx.scene.paint.Color;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ColorPicker;
import javafx.concurrent.Task;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import java.util.concurrent.Executors;
import javafx.scene.control.Label;
import javafx.fxml.FXML;
import javafx.animation.FadeTransition;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.util.Duration;
import javafx.scene.control.Button;
import javafx.scene.control.ListView;
import javafx.scene.control.Slider;
import javafx.scene.layout.Pane;

import javafx.scene.canvas.Canvas;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;

import java.io.File;
import java.util.function.BooleanSupplier;

public final class PrimaryController {
    @FXML private Canvas canvas;
    @FXML private Pane workspace;
    private ImageCanvas viewport;
    @FXML private HBox filterStrip;
    @FXML private HBox settings;
    @FXML private VBox emptyState;
    @FXML private Label hint;
    @FXML private Button cancelButton;
    private final ToggleGroup filters = new ToggleGroup();
    private final FadeTransition reveal = new FadeTransition(Duration.millis(135));

    @FXML private Slider primarySlider;
    @FXML private Slider secondarySlider;
    @FXML private Slider zoomSlider;
    @FXML private javafx.scene.layout.VBox outlineControl;
    @FXML private CheckBox expandCanvas;
    @FXML private CheckBox customColor;
    @FXML private CheckBox protectHighlights;
    @FXML private CheckBox dither;
    @FXML private ColorPicker outlineColor;
    @FXML private Label primaryLabel;
    @FXML private Label secondaryLabel;
    @FXML private Label primaryValue;
    @FXML private Label secondaryValue;
    @FXML private Label imageInfoLabel;
    @FXML private Label statusLabel;
    @FXML private Label zoomValue;
    @FXML private ListView<String> logListView;
    @FXML private HBox zoomControl;
    @FXML private javafx.scene.layout.VBox primaryControl;
    @FXML private javafx.scene.layout.VBox secondaryControl;
    @FXML private javafx.scene.control.Button undoButton;
    @FXML private javafx.scene.control.Button redoButton;
    @FXML private javafx.scene.control.Button commitButton;
    @FXML private javafx.scene.control.Button compareButton;
    @FXML private javafx.scene.control.Button resetButton;
    @FXML private javafx.scene.control.Button saveButton;
    @FXML private javafx.scene.control.Button closeButton;
    @FXML private HBox transformMenu;
    @FXML private HBox groups;
    @FXML private Label previewStats;
    @FXML private CheckBox highlight;
    @FXML private ToggleButton eyedropper;
    @FXML private ColorPicker sourceColor;
    @FXML private ColorPicker targetColor;
    @FXML private HBox replaceControls;
    @FXML private CheckBox shading;
    private PaletteBar paletteBar;
    private Task<Palette> paletteTask;
    private boolean sourceChosen;
    private boolean targetChosen;
    private record TimedPreview(ImageManager.Preview result, long millis) {}
    private final ToggleGroup categories = new ToggleGroup();

    private final ImageManager imageManager = new ImageManager();
    private final javafx.animation.PauseTransition previewDebounce =
            new javafx.animation.PauseTransition(javafx.util.Duration.millis(45));
    private final java.util.concurrent.ExecutorService worker =
            Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("filter-preview").factory());
    private Task<TimedPreview> pending;
    private WritableImage preview;
    private boolean configuring;
    private boolean comparing;
    private boolean busy;
    private File lastDirectory;
    private String currentImageName;

    @FXML
    public void initialize() {
        imageManager.setLogger(this::log);
        configureStrip();
        previewDebounce.setOnFinished(event -> applyFilter());
        primarySlider.valueProperty().addListener((observable, oldValue, newValue) -> sliderChanged());
        secondarySlider.valueProperty().addListener((observable, oldValue, newValue) -> sliderChanged());
        outlineColor.setValue(javafx.scene.paint.Color.BLACK);
        outlineColor.disableProperty().bind(customColor.selectedProperty().not());
        dither.setOnAction(event -> sliderChanged());
        protectHighlights.setOnAction(event -> sliderChanged());
        customColor.setOnAction(event -> sliderChanged());
        expandCanvas.setOnAction(event -> sliderChanged());
        outlineColor.setOnAction(event -> sliderChanged());
        viewport = new ImageCanvas(workspace, canvas, zoomSlider, zoomValue);
        configureColors();
        configureDragAndDrop();
        configureCompareButton();
        configureFilter(null);
        updateActions();
        log("Ready. Open an image to begin.");
    }

    private void configureStrip() {
        reveal.setNode(settings);
        reveal.setFromValue(0.55);
        reveal.setToValue(1);
        for (FilterOption option : FilterOption.values()) {
            SVGPath icon = new SVGPath();
            icon.getStyleClass().add("glyph");
            icon.setContent(switch (option) {
                case REPLACE -> "M3 15 L13 5 L16 8 L6 18 H3 Z M11 3 L18 10 M14 5 L17 2 L19 4 L16 7";
                case TONE -> "M1 5 H6 M10 5 H19 M1 15 H11 M15 15 H19 M6 3 H10 V7 H6 Z M11 13 H15 V17 H11 Z";
                case TIME_OF_DAY -> "M1 14 H19 M5 14 A5 5 0 0 1 15 14 M10 3 V6 M2 6 L4 8 M18 6 L16 8 M5 18 H15";
                case SATURATION -> "M10 1 Q17 9 17 12 A7 7 0 1 1 3 12 Q3 9 10 1 Z M6 12 Q6 15 9 16";
                case GRAYSCALE -> "M10 2 A8 8 0 1 1 9.99 2 Z M10 2 V18 M7 4 V16 M4 6 V14";
                case INVERT -> "M2 2 H18 V18 H2 Z M2 18 L18 2 M8 15 H15 V8";
                case VIGNETTE -> "M2 2 H18 V18 H2 Z M10 5 A5 5 0 1 1 9.99 5 Z";
                case LIGHTING -> "M10 5 A5 5 0 1 0 10.01 5 Z M10 0 V3 M10 17 V20 M0 10 H3 M17 10 H20 M3 3 L5 5 M15 15 L17 17 M3 17 L5 15 M15 5 L17 3";
                case PIXEL_ART -> "M1 1 H8 V8 H1 Z M12 1 H19 V8 H12 Z M1 12 H8 V19 H1 Z M12 12 H19 V19 H12 Z";
                case CLEANUP -> "M1 3 H5 V7 H1 Z M9 11 H13 V15 H9 Z M15 1 V7 M12 4 H18 M2 15 V19 M0 17 H4";
                case AUTO_OUTLINE -> "M1 1 H19 V19 H1 Z M6 6 H14 V14 H6 Z";
                case EDGES -> "M1 6 V1 H6 M14 1 H19 V6 M1 14 V19 H6 M14 19 H19 V14 M5 13 L9 7 L12 11 L15 8";
            });
            ToggleButton button = new ToggleButton(option.toString());
            button.setGraphic(icon);
            if (option == FilterOption.REPLACE) button.setId("replaceButton");
            button.setUserData(option);
            button.setToggleGroup(filters);
            button.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(button, Priority.ALWAYS);
            filterStrip.getChildren().add(button);
        }
        for (ToolGroup group : ToolGroup.values()) {
            var tab = new ToggleButton(group.title);
            tab.setUserData(group);
            tab.setToggleGroup(categories);
            tab.setOnAction(event -> {
                if (!tab.isSelected()) tab.setSelected(true);
                else showGroup(group);
            });
            groups.getChildren().add(tab);
        }
        categories.selectToggle(categories.getToggles().getFirst());
        showGroup(ToolGroup.ADJUST);
        filters.selectedToggleProperty().addListener((obs, old, next) -> configureFilter(selectedFilter()));
    }

    private void configureColors() {
        paletteBar = new PaletteBar(this::chooseSource, value -> {
            targetColor.setValue(Color.rgb(value >> 16, value >> 8 & 255, value & 255));
            chooseTarget();
        });
        filterStrip.getChildren().add(paletteBar);
        setControlVisible(paletteBar, false);
        sourceColor.setValue(Color.BLACK);
        targetColor.setValue(Color.BLACK);
        sourceColor.setOnAction(e -> chooseSource(rgb(sourceColor.getValue())));
        targetColor.setOnAction(e -> chooseTarget());
        shading.setOnAction(e -> sliderChanged());
        highlight.setOnAction(e -> sliderChanged());
        eyedropper.selectedProperty().addListener((obs, old, active) ->
                viewport.setPicker(active ? this::sampleSource : null));
    }

    private static int rgb(Color color) {
        return ((int) Math.round(color.getRed() * 255) << 16)
                | ((int) Math.round(color.getGreen() * 255) << 8)
                | (int) Math.round(color.getBlue() * 255);
    }

    private void chooseTarget() {
        targetChosen = true;
        if (sourceChosen) sliderChanged();
    }

    private void sampleSource(int x, int y) {
        if (comparing) return;
        int pixel = imageManager.sampleCommitted(x, y);
        if ((pixel >>> 24) == 0) {
            statusLabel.setText("Pick a visible pixel");
            return;
        }
        chooseSource(pixel & 0xffffff);
    }

    private void chooseSource(int rgb) {
        Color color = Color.rgb(rgb >> 16, rgb >> 8 & 255, rgb & 255);
        sourceColor.setValue(color);
        sourceChosen = true;
        eyedropper.setSelected(false);
        if (!targetChosen) {
            targetColor.setValue(color);
            statusLabel.setText("Choose a replacement color");
        } else sliderChanged();
    }

    private void readPalette() {
        paletteBar.loading();
        var job = imageManager.paletteJob();
        var task = new Task<Palette>() {
            @Override protected Palette call() { return job.get(); }
        };
        paletteTask = task;
        task.setOnSucceeded(e -> {
            if (paletteTask == task) paletteBar.show(task.getValue());
        });
        task.setOnFailed(e -> {
            if (paletteTask == task) {
                paletteBar.show(new Palette(0, 0, java.util.List.of()));
                log("Palette extraction failed: " + task.getException());
            }
        });
        worker.execute(task);
    }

    private void showGroup(ToolGroup group) {
        cancelEdit();
        boolean transform = group == ToolGroup.TRANSFORM;
        setControlVisible(transformMenu, transform);
        setControlVisible(filterStrip, !transform);
        for (var button : filterStrip.getChildren()) {
            if (button.getUserData() instanceof FilterOption option)
                setControlVisible(button, ToolGroup.of(option) == group);
        }
        hint.setText(transform ? "Transforms apply immediately. Use Undo to reverse."
                : "Choose a filter to preview an edit");
        setControlVisible(commitButton, !transform);
        setControlVisible(cancelButton, !transform);
        if (group == ToolGroup.SPRITES && hasImage()) {
            filters.selectToggle(filters.getToggles().get(FilterOption.REPLACE.ordinal()));
        }
    }

    private FilterOption selectedFilter() {
        var toggle = filters.getSelectedToggle();
        return toggle == null ? null : (FilterOption) toggle.getUserData();
    }

    @FXML
    private void cancelEdit() {
        filters.selectToggle(null);
    }

    @FXML
    private void zoomIn() { zoomSlider.setValue(zoomSlider.getValue() * 1.25); }

    @FXML
    private void zoomOut() { zoomSlider.setValue(zoomSlider.getValue() / 1.25); }

    @FXML
    private void fitImage() { viewport.fit(); }

    private void configureCompareButton() {
        compareButton.setOnMousePressed(event -> compare(true));
        compareButton.setOnMouseReleased(event -> compare(false));
    }

    private void compare(boolean original) {
        if (!hasImage() || comparing == original) return;
        comparing = original;
        viewport.show(original ? javafx.embed.swing.SwingFXUtils.toFXImage(imageManager.getTrueOriginalImage(), null)
                : preview);
        statusLabel.setText(original ? "Showing original" : busy ? "Updating preview" : "Current image");
    }

    void configureWindow(Stage window) {
        var scene = window.getScene();
        var keys = scene.getAccelerators();
        for (int i = 0; i < groups.getChildren().size(); i++) {
            var tab = (ToggleButton) groups.getChildren().get(i);
            keys.put(KeyCombination.valueOf("Alt+" + (i + 1)), tab::fire);
        }
        keys.put(KeyCombination.valueOf("Shortcut+O"), this::openImage);
        keys.put(KeyCombination.valueOf("Shortcut+S"), saveButton::fire);
        keys.put(KeyCombination.valueOf("Shortcut+Z"), undoButton::fire);
        keys.put(KeyCombination.valueOf("Shortcut+Y"), redoButton::fire);
        keys.put(KeyCombination.valueOf("Shortcut+Shift+Z"), redoButton::fire);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.B && !event.isShortcutDown() && hasImage()) {
                compare(true);
                event.consume();
            }
        });
        scene.addEventFilter(KeyEvent.KEY_RELEASED, event -> {
            if (event.getCode() == KeyCode.B && comparing) {
                compare(false);
                event.consume();
            }
        });
        window.focusedProperty().addListener((obs, was, focused) -> {
            if (!focused) compare(false);
        });
        window.setOnCloseRequest(event -> {
            if (!confirmDiscard()) event.consume();
        });
    }

    private boolean confirmDiscard() {
        if (!busy && !imageManager.hasUnsavedChanges()) return true;
        var discard = new ButtonType("Discard");
        var alert = new Alert(Alert.AlertType.CONFIRMATION,
                "Choose Cancel to return to the editor and save first.", ButtonType.CANCEL, discard);
        alert.initOwner(stage());
        alert.setTitle("Unsaved changes");
        alert.setHeaderText("Discard unsaved changes to " + currentImageName + "?");
        return alert.showAndWait().orElse(ButtonType.CANCEL) == discard;
    }

    private void configureDragAndDrop() {
        workspace.setOnDragOver(event -> {
            if (event.getDragboard().hasFiles() && isSupportedImage(event.getDragboard().getFiles().getFirst())) {
                event.acceptTransferModes(javafx.scene.input.TransferMode.COPY);
            }
            event.consume();
        });
        workspace.setOnDragEntered(event -> workspace.getStyleClass().add("drop-active"));
        workspace.setOnDragExited(event -> workspace.getStyleClass().remove("drop-active"));
        workspace.setOnDragDropped(event -> {
            workspace.getStyleClass().remove("drop-active");
            boolean loaded = event.getDragboard().hasFiles()
                    && loadImageFile(event.getDragboard().getFiles().getFirst());
            event.setDropCompleted(loaded);
            event.consume();
        });
    }

    private static boolean isSupportedImage(File file) {
        String name = file.getName().toLowerCase(java.util.Locale.ROOT);
        return name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg")
                || name.endsWith(".bmp") || name.endsWith(".gif");
    }

    private void configureFilter(FilterOption option) {
        cancelPreview();
        if (paletteTask != null) paletteTask.cancel();
        paletteTask = null;
        boolean replace = option == FilterOption.REPLACE;
        sourceChosen = targetChosen = false;
        eyedropper.setSelected(replace);
        highlight.setSelected(false);
        previewStats.setText("");
        setControlVisible(highlight, option != null && option != FilterOption.PIXEL_ART);
        setControlVisible(replaceControls, replace);
        setControlVisible(paletteBar, replace);
        cancelButton.setDisable(option == null);
        setControlVisible(hint, option == null || !option.hasPrimaryControl());
        hint.setText(option == null ? "Choose a filter to preview an edit" : "Invert all colors");
        if (option != null) reveal.playFromStart();
        configuring = true;
        boolean outline = option == FilterOption.AUTO_OUTLINE;
        boolean cleanup = option == FilterOption.CLEANUP;
        boolean pixelArt = option == FilterOption.PIXEL_ART;
        boolean discrete = outline || cleanup || pixelArt;
        setControlVisible(dither, pixelArt);
        secondarySlider.setSnapToTicks(false);
        secondarySlider.setMajorTickUnit(pixelArt ? 1 : 50);
        secondarySlider.setMinorTickCount(pixelArt ? 0 : 3);
        setControlVisible(protectHighlights, cleanup);
        setControlVisible(outlineControl, outline);
        primarySlider.setSnapToTicks(false);
        primarySlider.setMajorTickUnit(discrete ? 1 : 50);
        primarySlider.setMinorTickCount(discrete ? 0 : 3);
        setControlVisible(primaryControl, option != null && option.hasPrimaryControl());
        setControlVisible(secondaryControl, option != null && option.hasSecondaryControl());
        if (option != null) {
            primaryLabel.setText(option.primaryLabel == null ? "" : option.primaryLabel);
            primarySlider.setMin(option.primaryMin);
            primarySlider.setMax(option.primaryMax);
            primarySlider.setValue(option.primaryDefault);
            primarySlider.setSnapToTicks(discrete);
            secondaryLabel.setText(option.secondaryLabel == null ? "" : option.secondaryLabel);
            secondarySlider.setMin(option.secondaryMin);
            secondarySlider.setMax(option.secondaryMax);
            secondarySlider.setValue(option.secondaryDefault);
            secondarySlider.setSnapToTicks(pixelArt);
        }
        configuring = false;
        updateSliderValues();
        if (hasImage() && replace) {
            imageManager.resetToOriginal();
            refreshImage();
            sourceColor.setValue(Color.BLACK);
            targetColor.setValue(Color.BLACK);
            statusLabel.setText("Pick a pixel or palette color");
            readPalette();
            updateActions();
        } else if (hasImage() && option != null) {
            applyFilter();
        } else {
            if (hasImage()) {
                imageManager.resetToOriginal();
                refreshImage();
                statusLabel.setText("No active preview");
            }
            updateActions();
        }
    }

    private static void setControlVisible(javafx.scene.Node control, boolean visible) {
        control.setVisible(visible);
        control.setManaged(visible);
    }

    private void sliderChanged() {
        if (configuring) return;
        updateSliderValues();
        if (selectedFilter() == FilterOption.REPLACE && (!sourceChosen || !targetChosen)) return;
        if (hasImage()) {
            previewStats.setText("");
            statusLabel.setText("Updating preview");
            if (pending != null) pending.cancel();
            pending = null;
            busy = true;
            saveButton.setDisable(true);
            commitButton.setDisable(true);
            previewDebounce.playFromStart();
        }
    }

    private void updateSliderValues() {
        primaryValue.setText(formatValue(primarySlider.getValue()));
        secondaryValue.setText(formatValue(secondarySlider.getValue()));
    }

    private static String formatValue(double value) {
        return String.format(java.util.Locale.ROOT, "%.0f", value);
    }

    @FXML
    private void openImage() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Open image");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                "Images", "*.png", "*.jpg", "*.jpeg", "*.bmp", "*.gif"));
        applyLastDirectory(chooser);
        File selected = chooser.showOpenDialog(stage());
        if (selected != null) {
            loadImageFile(selected);
        }
    }

    boolean loadImageFile(File selected) {
        if (!confirmDiscard()) return false;
        compare(false);
        lastDirectory = selected.getParentFile();
        if (imageManager.loadImage(selected.getAbsolutePath())) {
            currentImageName = selected.getName();
            cancelEdit();
            updateImageInfo();
            statusLabel.setText("Image loaded");
            updateActions();
            workspace.getParent().layout();
            refreshImage();
            viewport.fit();
            return true;
        }
        return false;
    }

    @FXML
    private void saveImage() {
        if (busy || !hasImage()) return;
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export processed image");
        chooser.setInitialFileName("processed_image");
        for (int scale : new int[]{1, 2, 4, 8}) {
            String size = scale + "×  (" + imageManager.getWidth() * scale + " × "
                    + imageManager.getHeight() * scale + ")";
            chooser.getExtensionFilters().addAll(
                    new FileChooser.ExtensionFilter("PNG " + size, "*.png"),
                    new FileChooser.ExtensionFilter("JPEG " + size, "*.jpg", "*.jpeg"));
        }
        chooser.setSelectedExtensionFilter(chooser.getExtensionFilters().getFirst());
        applyLastDirectory(chooser);
        File destination = chooser.showSaveDialog(stage());
        if (destination == null) return;
        lastDirectory = destination.getParentFile();
        int index = chooser.getExtensionFilters().indexOf(chooser.getSelectedExtensionFilter());
        int scale = 1 << (index / 2);
        String name = destination.getName().toLowerCase(java.util.Locale.ROOT);
        String format = index % 2 == 1 ? "jpg" : "png";
        if (name.endsWith(".png")) format = "png";
        else if (name.endsWith(".jpg") || name.endsWith(".jpeg")) format = "jpg";
        else {
            destination = new File(lastDirectory, destination.getName() + "." + format);
            if (destination.exists()) {
                var alert = new Alert(Alert.AlertType.CONFIRMATION,
                        "Replace " + destination.getName() + "?");
                alert.initOwner(stage());
                if (alert.showAndWait().orElse(null) != ButtonType.OK) return;
            }
        }
        statusLabel.setText(imageManager.saveImage(destination.getAbsolutePath(), format, scale)
                ? "Exported at " + scale + "×" : "Export failed. See activity log");
    }

    private void cancelPreview() {
        previewDebounce.stop();
        if (pending != null) pending.cancel();
        pending = null;
        busy = false;
    }

    private void applyFilter() {
        if (!hasImage()) return;
        FilterOption option = selectedFilter();
        if (option == null) return;
        var filter = option == FilterOption.REPLACE
                ? new ReplaceColorFilter(rgb(sourceColor.getValue()), rgb(targetColor.getValue()),
                        (int) Math.round(primarySlider.getValue()), shading.isSelected())
                : option.create(primarySlider.getValue(), secondarySlider.getValue());
        if (filter instanceof OrphanPixelFilter cleanup && !protectHighlights.isSelected()) {
            filter = new OrphanPixelFilter(cleanup.minimumAgreement(), false);
        }
        if (filter instanceof PixelArtFilter art && dither.isSelected()) {
            filter = new PixelArtFilter(art.block(), art.colors(), true);
        }
        int padding = 0;
        if (filter instanceof AutoOutlineFilter outline) {
            if (expandCanvas.isSelected()) padding = outline.thickness();
            if (customColor.isSelected()) {
                var color = outlineColor.getValue();
                int argb = ((int) Math.round(color.getOpacity() * 255) << 24) | rgb(color);
                filter = new AutoOutlineFilter(outline.thickness(), argb);
            }
        }
        var job = imageManager.previewJob(filter, padding, highlight.isSelected());
        Task<TimedPreview> task = new Task<>() {
            @Override protected TimedPreview call() {
                long start = System.nanoTime();
                var result = job.get();
                return new TimedPreview(result, (System.nanoTime() - start) / 1_000_000);
            }
        };
        pending = task;
        busy = true;
        statusLabel.setText("Updating preview");
        saveButton.setDisable(true);
        commitButton.setDisable(true);
        task.setOnSucceeded(event -> {
            if (pending != task || task.isCancelled()) return;
            pending = null;
            busy = false;
            var result = task.getValue().result();
            imageManager.showPreview(result);
            refreshImage(result.highlights());
            String changes = result.changed() < 0 ? result.width() + " × " + result.height() + " px"
                    : String.format("%,d px changed", result.changed());
            long millis = task.getValue().millis();
            previewStats.setText(changes + "  ·  " + (millis == 0 ? "<1" : millis) + " ms");
            if (!comparing) statusLabel.setText(option + " preview");
            updateActions();
        });
        task.setOnFailed(event -> {
            if (pending != task) return;
            log("Preview failed: " + task.getException());
            cancelEdit();
            statusLabel.setText("Preview failed");
        });
        worker.execute(task);
    }

    @FXML
    private void commitLayer() {
        FilterOption option = selectedFilter();
        if (busy || !hasImage() || option == null) return;
        String stats = previewStats.getText();
        imageManager.commitPreview();
        cancelEdit();
        log(option + " applied  ·  " + stats);
        statusLabel.setText("Edit committed");
        updateActions();
    }

    @FXML
    private void undo() {
        previewDebounce.stop();
        if (imageManager.undo()) {
            cancelEdit();
            refreshImage();
            updateImageInfo();
            statusLabel.setText("Undid last edit");
        }
        updateActions();
    }

    @FXML
    private void redo() {
        previewDebounce.stop();
        if (imageManager.redo()) {
            cancelEdit();
            refreshImage();
            updateImageInfo();
            statusLabel.setText("Redid edit");
        }
        updateActions();
    }

    @FXML
    private void resetImage() {
        if (hasImage() && confirmDiscard()) {
            previewDebounce.stop();
            compare(false);
            imageManager.hardReset();
            cancelEdit();
            refreshImage();
            updateImageInfo();
            log("Restored the imported image.");
            statusLabel.setText("Original restored");
            updateActions();
        }
    }

    @FXML
    private void closeImage() {
        if (hasImage() && confirmDiscard()) {
            previewDebounce.stop();
            cancelPreview();
            comparing = false;
            preview = null;
            imageManager.unloadImage();
            viewport.show(null);
            imageInfoLabel.setText("No image open");
            currentImageName = null;
            statusLabel.setText("Ready");
            cancelEdit();
            updateActions();
        }
    }

    private void refreshImage() {
        refreshImage(null);
    }

    private void refreshImage(int[] highlights) {
        int w = imageManager.getWidth();
        int h = imageManager.getHeight();
        boolean resized = preview == null || preview.getWidth() != w || preview.getHeight() != h;
        if (resized) {
            preview = new WritableImage(w, h);
            updateImageInfo();
        }
        preview.getPixelWriter().setPixels(0, 0, w, h, PixelFormat.getIntArgbInstance(),
                highlights == null ? imageManager.getDisplayPixelData() : highlights, 0, w);
        if (!comparing) {
            viewport.show(preview);
            if (resized) viewport.fit();
        }
    }

    private void updateActions() {
        boolean loaded = hasImage();
        undoButton.setDisable(!loaded || !imageManager.canUndo());
        redoButton.setDisable(!loaded || !imageManager.canRedo());
        compareButton.setDisable(!loaded);
        commitButton.setDisable(busy || !loaded || !imageManager.hasPreviewChanges());
        resetButton.setDisable(!loaded || !imageManager.hasChangesFromImport());
        saveButton.setDisable(busy || !loaded);
        closeButton.setDisable(!loaded);
        transformMenu.setDisable(!loaded);
        filterStrip.setDisable(!loaded);
        groups.setDisable(!loaded);
        setControlVisible(emptyState, !loaded);
        setControlVisible(closeButton, loaded);
        setControlVisible(zoomControl, loaded);
    }

    void shutdown() {
        if (paletteTask != null) paletteTask.cancel();
        cancelPreview();
        reveal.stop();
        worker.shutdownNow();
    }

    private boolean hasImage() { return imageManager.getCurrentImage() != null; }
    private Stage stage() { return (Stage) workspace.getScene().getWindow(); }

    private void applyLastDirectory(FileChooser chooser) {
        if (lastDirectory != null && lastDirectory.isDirectory()) {
            chooser.setInitialDirectory(lastDirectory);
        }
    }

    @FXML
    private void rotateLeft() {
        applyTransform("Rotated left", imageManager::rotateCounterClockwise);
    }

    @FXML
    private void rotateRight() {
        applyTransform("Rotated right", imageManager::rotateClockwise);
    }

    @FXML
    private void flipHorizontal() {
        applyTransform("Flipped horizontally", imageManager::flipHorizontal);
    }

    @FXML
    private void flipVertical() {
        applyTransform("Flipped vertically", imageManager::flipVertical);
    }

    @FXML
    private void resizeImage() {
        if (!hasImage()) return;
        var dialog = new ResizeDialog(stage(), imageManager.getCommittedWidth(), imageManager.getCommittedHeight());
        dialog.showAndWait().ifPresent(size -> applyTransform(
                "Resized to " + size.width() + " × " + size.height() + " px",
                () -> imageManager.resizeNearestNeighbor(size.width(), size.height())));
    }

    private void applyTransform(String message, BooleanSupplier operation) {
        if (prepareTransform()) {
            finishTransform(message, operation.getAsBoolean());
        }
    }

    private boolean prepareTransform() {
        if (!hasImage()) return false;
        previewDebounce.stop();
        cancelEdit();
        return true;
    }

    private void finishTransform(String message, boolean transformed) {
        if (!transformed) return;
        refreshImage();
        viewport.fit();
        updateImageInfo();
        updateActions();
        statusLabel.setText(message);
        log(message + ".");
    }

    private void updateImageInfo() {
        imageInfoLabel.setText(currentImageName + "  ·  " + imageManager.getWidth() + " × " + imageManager.getHeight());
    }

    private void log(String message) {
        logListView.getItems().add(message);
        if (logListView.getItems().size() > 200) {
            logListView.getItems().remove(0, logListView.getItems().size() - 200);
        }
        logListView.scrollTo(logListView.getItems().size() - 1);
    }
}
