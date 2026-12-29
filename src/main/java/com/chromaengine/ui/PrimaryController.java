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
import javafx.scene.control.ComboBox;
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
    @FXML private ComboBox<FilterOption> filterModeDropdown;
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
    @FXML private javafx.scene.layout.VBox zoomControl;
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
        filterModeDropdown.getItems().setAll(FilterOption.values());
        previewDebounce.setOnFinished(event -> applyFilter());
        filterModeDropdown.valueProperty().addListener((observable, oldValue, newValue) -> configureFilter(newValue));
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

    private static void setControlVisible(javafx.scene.layout.VBox control, boolean visible) {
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
            filterModeDropdown.getSelectionModel().clearSelection();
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
        FilterOption option = filterModeDropdown.getValue();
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
            filterModeDropdown.getSelectionModel().clearSelection();
            statusLabel.setText("Preview failed");
        });
        worker.execute(task);
    }

    @FXML
    private void commitLayer() {
        FilterOption option = filterModeDropdown.getValue();
        if (busy || !hasImage() || option == null) return;
        imageManager.commitPreview();
        filterModeDropdown.getSelectionModel().clearSelection();
        log(option + " committed.");
        statusLabel.setText("Edit committed");
        updateActions();
    }

    @FXML
    private void undo() {
        previewDebounce.stop();
        if (imageManager.undo()) {
            filterModeDropdown.getSelectionModel().clearSelection();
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
            filterModeDropdown.getSelectionModel().clearSelection();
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
            filterModeDropdown.getSelectionModel().clearSelection();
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
            filterModeDropdown.getSelectionModel().clearSelection();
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
        zoomControl.setVisible(loaded);
        zoomControl.setManaged(loaded);
    }

    void shutdown() {
        cancelPreview();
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
        filterModeDropdown.getSelectionModel().clearSelection();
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
