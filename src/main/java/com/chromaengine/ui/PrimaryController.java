package com.chromaengine.ui;

import com.chromaengine.core.ImageManager;
import com.chromaengine.filters.AutoOutlineFilter;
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
import javafx.scene.control.MenuButton;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.Alert;
import javafx.scene.canvas.Canvas;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.util.Optional;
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
    @FXML private MenuButton transformMenu;

    private final ImageManager imageManager = new ImageManager();
    private final javafx.animation.PauseTransition previewDebounce =
            new javafx.animation.PauseTransition(javafx.util.Duration.millis(45));
    private final java.util.concurrent.ExecutorService worker =
            Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("filter-preview").factory());
    private Task<ImageManager.Preview> pending;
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
        customColor.setOnAction(event -> sliderChanged());
        expandCanvas.setOnAction(event -> sliderChanged());
        outlineColor.setOnAction(event -> sliderChanged());
        viewport = new ImageCanvas(workspace, canvas, zoomSlider, zoomValue);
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
                case TONE -> "M1 5 H6 M10 5 H19 M1 15 H11 M15 15 H19 M6 3 H10 V7 H6 Z M11 13 H15 V17 H11 Z";
                case TIME_OF_DAY -> "M1 14 H19 M5 14 A5 5 0 0 1 15 14 M10 3 V6 M2 6 L4 8 M18 6 L16 8 M5 18 H15";
                case SATURATION -> "M10 1 Q17 9 17 12 A7 7 0 1 1 3 12 Q3 9 10 1 Z M6 12 Q6 15 9 16";
                case GRAYSCALE -> "M10 2 A8 8 0 1 1 9.99 2 Z M10 2 V18 M7 4 V16 M4 6 V14";
                case INVERT -> "M2 2 H18 V18 H2 Z M2 18 L18 2 M8 15 H15 V8";
                case VIGNETTE -> "M2 2 H18 V18 H2 Z M10 5 A5 5 0 1 1 9.99 5 Z";
                case AUTO_OUTLINE -> "M1 1 H19 V19 H1 Z M6 6 H14 V14 H6 Z";
                case EDGES -> "M1 6 V1 H6 M14 1 H19 V6 M1 14 V19 H6 M14 19 H19 V14 M5 13 L9 7 L12 11 L15 8";
            });
            ToggleButton button = new ToggleButton(option.toString(), icon);
            button.setUserData(option);
            button.setToggleGroup(filters);
            button.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(button, Priority.ALWAYS);
            filterStrip.getChildren().add(button);
        }
        filters.selectedToggleProperty().addListener((obs, old, next) -> configureFilter(selectedFilter()));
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
        compareButton.setOnMousePressed(event -> {
            if (hasImage()) {
                comparing = true;
                viewport.show(javafx.embed.swing.SwingFXUtils.toFXImage(imageManager.getTrueOriginalImage(), null));
                statusLabel.setText("Showing original");
            }
        });
        compareButton.setOnMouseReleased(event -> {
            if (hasImage()) {
                comparing = false;
                viewport.show(preview);
                statusLabel.setText(busy ? "Updating preview" : "Previewing edits");
            }
        });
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
        cancelButton.setDisable(option == null);
        setControlVisible(hint, option == null || !option.hasPrimaryControl());
        hint.setText(option == null ? "Choose a filter to preview an edit" : "Invert all colors");
        if (option != null) reveal.playFromStart();
        configuring = true;
        boolean outline = option == FilterOption.AUTO_OUTLINE;
        setControlVisible(outlineControl, outline);
        primarySlider.setSnapToTicks(false);
        primarySlider.setMajorTickUnit(outline ? 1 : 50);
        primarySlider.setMinorTickCount(outline ? 0 : 3);
        setControlVisible(primaryControl, option != null && option.hasPrimaryControl());
        setControlVisible(secondaryControl, option != null && option.hasSecondaryControl());
        if (option != null) {
            primaryLabel.setText(option.primaryLabel == null ? "" : option.primaryLabel);
            primarySlider.setMin(option.primaryMin);
            primarySlider.setMax(option.primaryMax);
            primarySlider.setValue(option.primaryDefault);
            primarySlider.setSnapToTicks(outline);
            secondaryLabel.setText(option.secondaryLabel == null ? "" : option.secondaryLabel);
            secondarySlider.setMin(option.secondaryMin);
            secondarySlider.setMax(option.secondaryMax);
            secondarySlider.setValue(option.secondaryDefault);
        }
        configuring = false;
        updateSliderValues();
        if (hasImage() && option != null) {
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
        if (hasImage()) {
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

    private boolean loadImageFile(File selected) {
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
        chooser.setInitialFileName("processed_image.png");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("PNG image", "*.png"),
                new FileChooser.ExtensionFilter("JPEG image", "*.jpg", "*.jpeg"));
        applyLastDirectory(chooser);
        File destination = chooser.showSaveDialog(stage());
        if (destination != null) {
            lastDirectory = destination.getParentFile();
            String lowerName = destination.getName().toLowerCase(java.util.Locale.ROOT);
            String format = lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") ? "jpg" : "png";
            statusLabel.setText(imageManager.saveImage(destination.getAbsolutePath(), format)
                    ? "Export complete" : "Export failed");
        }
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
        var filter = option.create(primarySlider.getValue(), secondarySlider.getValue());
        int padding = 0;
        if (filter instanceof AutoOutlineFilter outline) {
            if (expandCanvas.isSelected()) padding = outline.thickness();
            if (customColor.isSelected()) {
                var color = outlineColor.getValue();
                int argb = ((int) Math.round(color.getOpacity() * 255) << 24)
                        | ((int) Math.round(color.getRed() * 255) << 16)
                        | ((int) Math.round(color.getGreen() * 255) << 8)
                        | (int) Math.round(color.getBlue() * 255);
                filter = new AutoOutlineFilter(outline.thickness(), argb);
            }
        }
        var job = imageManager.previewJob(filter, padding);
        Task<ImageManager.Preview> task = new Task<>() {
            @Override protected ImageManager.Preview call() {
                return job.get();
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
            imageManager.showPreview(task.getValue());
            refreshImage();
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
        imageManager.commitPreview();
        cancelEdit();
        log(option + " committed.");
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
        if (hasImage()) {
            previewDebounce.stop();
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
        if (hasImage()) {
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
        int w = imageManager.getWidth();
        int h = imageManager.getHeight();
        if (preview == null || preview.getWidth() != w || preview.getHeight() != h) {
            preview = new WritableImage(w, h);
            updateImageInfo();
        }
        preview.getPixelWriter().setPixels(0, 0, w, h, PixelFormat.getIntArgbInstance(),
                imageManager.getDisplayPixelData(), 0, w);
        if (!comparing) viewport.show(preview);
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
        setControlVisible(emptyState, !loaded);
        setControlVisible(closeButton, loaded);
        setControlVisible(zoomControl, loaded);
    }

    void shutdown() {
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
        if (!prepareTransform()) return;
        TextInputDialog dialog = new TextInputDialog(imageManager.getWidth() + " x " + imageManager.getHeight());
        dialog.initOwner(stage());
        dialog.setTitle("Nearest-neighbor resize");
        dialog.setHeaderText("Enter the new image dimensions");
        dialog.setContentText("Width × height:");
        Optional<String> input = dialog.showAndWait();
        if (input.isEmpty()) return;
        try {
            String[] parts = input.get().trim().toLowerCase(java.util.Locale.ROOT).split("\\s*[x×,]\\s*");
            if (parts.length != 2) throw new IllegalArgumentException();
            int newWidth = Integer.parseInt(parts[0]);
            int newHeight = Integer.parseInt(parts[1]);
            validateDimensions(newWidth, newHeight);
            finishTransform("Resized with nearest-neighbor sampling",
                    imageManager.resizeNearestNeighbor(newWidth, newHeight));
        } catch (IllegalArgumentException | ArithmeticException exception) {
            showInputError("Use positive dimensions such as 320 x 180.");
        }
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

    private static void validateDimensions(int width, int height) {
        if (width < 1 || height < 1 || width > 32768 || height > 32768
                || Math.multiplyExact((long) width, (long) height) > 100_000_000L) {
            throw new IllegalArgumentException();
        }
    }

    private void showInputError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR, message);
        alert.initOwner(stage());
        alert.setHeaderText("Invalid transform values");
        alert.showAndWait();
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
