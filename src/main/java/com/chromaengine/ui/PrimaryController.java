package com.chromaengine.ui;

import com.chromaengine.core.ImageManager;
import javafx.concurrent.Task;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import java.util.concurrent.Executors;
import javafx.scene.control.Button;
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
import javafx.scene.control.ListView;
import javafx.scene.control.Slider;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.MenuButton;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.Alert;
import javafx.scene.image.ImageView;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.util.Optional;
import java.util.function.BooleanSupplier;

public final class PrimaryController {
    @FXML private ImageView imageView;
    @FXML private ScrollPane imageScrollPane;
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
    @FXML private Button undoButton;
    @FXML private Button redoButton;
    @FXML private Button commitButton;
    @FXML private Button compareButton;
    @FXML private Button resetButton;
    @FXML private Button saveButton;
    @FXML private Button closeButton;
    @FXML private MenuButton transformMenu;

    private final ImageManager imageManager = new ImageManager();
    private final javafx.animation.PauseTransition previewDebounce =
            new javafx.animation.PauseTransition(javafx.util.Duration.millis(45));
    private final java.util.concurrent.ExecutorService worker =
            Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("filter-preview").factory());
    private Task<int[]> pending;
    private WritableImage preview;
    private boolean configuring;
    private boolean comparing;
    private boolean busy;
    private double dragStartX;
    private double dragStartY;
    private File lastDirectory;
    private String currentImageName;

    @FXML
    public void initialize() {
        imageManager.setLogger(this::log);
        configureStrip();
        previewDebounce.setOnFinished(event -> applyFilter());
        primarySlider.valueProperty().addListener((observable, oldValue, newValue) -> sliderChanged());
        secondarySlider.valueProperty().addListener((observable, oldValue, newValue) -> sliderChanged());
        zoomSlider.valueProperty().addListener((observable, oldValue, newValue) ->
                zoomValue.setText(String.format(java.util.Locale.ROOT, "%.0f%%", newValue.doubleValue() * 100)));
        imageView.scaleXProperty().bind(zoomSlider.valueProperty());
        imageView.scaleYProperty().bind(zoomSlider.valueProperty());
        configurePanning();
        configureZoomGestures();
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
    private void zoomIn() { setZoom(zoomSlider.getValue() * 1.25); }

    @FXML
    private void zoomOut() { setZoom(zoomSlider.getValue() / 1.25); }

    @FXML
    private void fitImage() {
        if (!hasImage()) return;
        var bounds = imageScrollPane.getViewportBounds();
        double scale = Math.min(bounds.getWidth() / imageManager.getWidth(),
                bounds.getHeight() / imageManager.getHeight());
        if (scale <= 0) return;
        imageView.setTranslateX(0);
        imageView.setTranslateY(0);
        zoomSlider.setMin(Math.min(0.1, scale));
        setZoom(scale);
    }

    private void configurePanning() {
        imageView.setCursor(javafx.scene.Cursor.OPEN_HAND);
        imageView.setOnMousePressed(event -> {
            dragStartX = event.getSceneX() - imageView.getTranslateX();
            dragStartY = event.getSceneY() - imageView.getTranslateY();
            imageView.setCursor(javafx.scene.Cursor.CLOSED_HAND);
        });
        imageView.setOnMouseDragged(event -> {
            imageView.setTranslateX(event.getSceneX() - dragStartX);
            imageView.setTranslateY(event.getSceneY() - dragStartY);
        });
        imageView.setOnMouseReleased(event -> imageView.setCursor(javafx.scene.Cursor.OPEN_HAND));
    }

    private void configureCompareButton() {
        compareButton.setOnMousePressed(event -> {
            if (hasImage()) {
                comparing = true;
                imageView.setImage(javafx.embed.swing.SwingFXUtils.toFXImage(imageManager.getTrueOriginalImage(), null));
                statusLabel.setText("Showing original");
            }
        });
        compareButton.setOnMouseReleased(event -> {
            if (hasImage()) {
                comparing = false;
                imageView.setImage(preview);
                statusLabel.setText(busy ? "Updating preview" : "Previewing edits");
            }
        });
    }

    private void configureZoomGestures() {
        imageScrollPane.setOnScroll(event -> {
            if (hasImage() && event.isControlDown()) {
                setZoom(zoomSlider.getValue() * Math.pow(1.0015, event.getDeltaY()));
                event.consume();
            }
        });
        imageScrollPane.setOnZoom(event -> {
            if (hasImage()) {
                setZoom(zoomSlider.getValue() * event.getZoomFactor());
                event.consume();
            }
        });
    }

    private void setZoom(double value) {
        zoomSlider.setValue(Math.max(zoomSlider.getMin(), Math.min(zoomSlider.getMax(), value)));
    }

    private void configureDragAndDrop() {
        imageScrollPane.setOnDragOver(event -> {
            if (event.getDragboard().hasFiles() && isSupportedImage(event.getDragboard().getFiles().getFirst())) {
                event.acceptTransferModes(javafx.scene.input.TransferMode.COPY);
            }
            event.consume();
        });
        imageScrollPane.setOnDragEntered(event -> imageScrollPane.getStyleClass().add("drop-active"));
        imageScrollPane.setOnDragExited(event -> imageScrollPane.getStyleClass().remove("drop-active"));
        imageScrollPane.setOnDragDropped(event -> {
            imageScrollPane.getStyleClass().remove("drop-active");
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
        setControlVisible(primaryControl, option != null && option.hasPrimaryControl());
        setControlVisible(secondaryControl, option != null && option.hasSecondaryControl());
        if (option != null) {
            primaryLabel.setText(option.primaryLabel == null ? "" : option.primaryLabel);
            primarySlider.setMin(option.primaryMin);
            primarySlider.setMax(option.primaryMax);
            primarySlider.setValue(option.primaryDefault);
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
            imageView.setTranslateX(0);
            imageView.setTranslateY(0);
            zoomSlider.setValue(1);
            cancelEdit();
            updateImageInfo();
            statusLabel.setText("Image loaded");
            refreshImage();
            updateActions();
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
        var job = imageManager.previewJob(option.create(primarySlider.getValue(), secondarySlider.getValue()));
        Task<int[]> task = new Task<>() {
            @Override protected int[] call() {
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
            int[] result = task.getValue();
            System.arraycopy(result, 0, imageManager.getDisplayPixelData(), 0, result.length);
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
            imageView.setImage(null);
            imageView.setTranslateX(0);
            imageView.setTranslateY(0);
            zoomSlider.setValue(1);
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
        }
        preview.getPixelWriter().setPixels(0, 0, w, h, PixelFormat.getIntArgbInstance(),
                imageManager.getDisplayPixelData(), 0, w);
        if (!comparing) imageView.setImage(preview);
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
    private Stage stage() { return (Stage) imageView.getScene().getWindow(); }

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
        zoomSlider.setValue(1);
        refreshImage();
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
