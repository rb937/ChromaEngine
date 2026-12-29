package com.chromaengine.core;

import com.chromaengine.filters.PixelFilter;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.awt.Graphics2D;
import java.io.File;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Objects;
import java.util.Arrays;

public class ImageManager {

    private static final int MAX_HISTORY = 20;

    private BufferedImage currentImage;
    private int[] displayPixelData;
    private int[] originalPixelData;
    private ImageState trueOriginalState;
    private int width;
    private int height;
    private final Deque<ImageState> undoHistory = new ArrayDeque<>();
    private final Deque<ImageState> redoHistory = new ArrayDeque<>();

    private Logger logger = (message) -> {
    };

    public void setLogger(Logger logger) {
        this.logger = Objects.requireNonNullElse(logger, message -> { });
    }

    public boolean loadImage(String filePath) {
        try {
            File file = new File(Objects.requireNonNull(filePath, "filePath"));
            BufferedImage rawImage = ImageIO.read(file);

            if (rawImage == null) {
                logger.log("Could not open image: unsupported or invalid file.");
                return false;
            }

            this.width = rawImage.getWidth();
            this.height = rawImage.getHeight();

            currentImage = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = currentImage.createGraphics();
            try {
                graphics.drawImage(rawImage, 0, 0, null);
            } finally {
                graphics.dispose();
            }

            displayPixelData = ((DataBufferInt) currentImage.getRaster().getDataBuffer()).getData();

            originalPixelData = displayPixelData.clone();
            trueOriginalState = snapshot(displayPixelData, width, height);
            undoHistory.clear();
            redoHistory.clear();

            logger.log("Loaded " + file.getName() + " · " + width + " × " + height);
            logger.log("Memory mapped " + originalPixelData.length + " pixels for high-speed processing.");

            return true;

        } catch (IOException | RuntimeException e) {
            logger.log("Failed to load image: " + e.getMessage());
            return false;
        }
    }

    public boolean saveImage(String filePath, String format) {

        try {
            if (currentImage == null) {
                logger.log("Nothing to export.");
                return false;
            }

            File outputFile = new File(Objects.requireNonNull(filePath, "filePath"));
            String normalizedFormat = Objects.requireNonNull(format, "format").toLowerCase(Locale.ROOT);
            BufferedImage imageToWrite = currentImage;

            if (normalizedFormat.equals("jpg") || normalizedFormat.equals("jpeg")) {
                imageToWrite = new BufferedImage(getWidth(), getHeight(), BufferedImage.TYPE_INT_RGB);
                Graphics2D graphics = imageToWrite.createGraphics();
                try {
                    graphics.drawImage(currentImage, 0, 0, null);
                } finally {
                    graphics.dispose();
                }
            }

            boolean writerFound = ImageIO.write(imageToWrite, normalizedFormat, outputFile);
            if (!writerFound) {
                logger.log("No image writer is available for format: " + normalizedFormat);
                return false;
            }

            logger.log("Successfully exported image to: " + filePath);
            return true;

        } catch (IOException | RuntimeException e) {
            logger.log("Failed to save image: " + e.getMessage());
            return false;
        }
    }

    public void resetToOriginal() {
        if (currentImage == null) {
            logger.log("Warning: Cannot reset, no image loaded.");
            return;
        }
        showPreview(new Preview(width, height, originalPixelData));
    }

    public BufferedImage getTrueOriginalImage() {
        return trueOriginalState == null ? null : imageFromState(trueOriginalState);
    }

    public void hardReset() {
        if (currentImage == null) {
            logger.log("Warning: Cannot hard reset, no image loaded.");
            return;
        }
        installCommittedState(trueOriginalState);
        undoHistory.clear();
        redoHistory.clear();
    }

    public record Preview(int width, int height, int[] pixels) {}

    public Supplier<Preview> previewJob(PixelFilter filter, int padding) {
        int[] committed = originalPixelData;
        int w = width;
        int h = height;
        return () -> {
            int outWidth = w + 2 * padding;
            int outHeight = h + 2 * padding;
            int[] result;
            if (padding == 0) {
                result = committed.clone();
            } else {
                result = new int[Math.multiplyExact(outWidth, outHeight)];
                for (int y = 0; y < h; y++) {
                    System.arraycopy(committed, y * w, result, (y + padding) * outWidth + padding, w);
                }
            }
            filter.apply(result, outWidth, outHeight);
            return new Preview(outWidth, outHeight, result);
        };
    }

    public void showPreview(Preview preview) {
        if (preview.width() != getWidth() || preview.height() != getHeight()) {
            currentImage = new BufferedImage(preview.width(), preview.height(), BufferedImage.TYPE_INT_ARGB);
            displayPixelData = ((DataBufferInt) currentImage.getRaster().getDataBuffer()).getData();
        }
        System.arraycopy(preview.pixels(), 0, displayPixelData, 0, displayPixelData.length);
    }

    public void commitPreview() {
        if (currentImage == null) {
            return;
        }
        pushBounded(undoHistory, new ImageState(width, height, originalPixelData));
        redoHistory.clear();
        width = getWidth();
        height = getHeight();
        originalPixelData = displayPixelData.clone();
    }

    public boolean undo() {
        if (undoHistory.isEmpty() || currentImage == null) {
            return false;
        }
        pushBounded(redoHistory, new ImageState(width, height, originalPixelData));
        restoreCommittedState(undoHistory.removeLast());
        return true;
    }

    public boolean redo() {
        if (redoHistory.isEmpty() || currentImage == null) {
            return false;
        }
        pushBounded(undoHistory, new ImageState(width, height, originalPixelData));
        restoreCommittedState(redoHistory.removeLast());
        return true;
    }

    private void restoreCommittedState(ImageState state) {
        installCommittedState(state);
    }

    private static void pushBounded(Deque<ImageState> history, ImageState state) {
        if (history.size() == MAX_HISTORY) {
            history.removeFirst();
        }
        history.addLast(state);
    }

    public void unloadImage() {
        if (currentImage == null) {
            logger.log("Warning: No image to unload.");
            return;
        }
        currentImage = null;
        displayPixelData = null;
        originalPixelData = null;
        trueOriginalState = null;
        undoHistory.clear();
        redoHistory.clear();
        width = 0;
        height = 0;
        logger.log("Image unloaded and memory released.");
    }

    public int[] getDisplayPixelData() {
        return displayPixelData;
    }

    public BufferedImage getCurrentImage() {
        return currentImage;
    }

    public int getCommittedWidth() { return width; }

    public int getCommittedHeight() { return height; }

    public int getWidth() {
        return currentImage == null ? 0 : currentImage.getWidth();
    }

    public int getHeight() {
        return currentImage == null ? 0 : currentImage.getHeight();
    }

    public boolean canUndo() {
        return !undoHistory.isEmpty();
    }

    public boolean canRedo() {
        return !redoHistory.isEmpty();
    }

    public boolean hasPreviewChanges() {
        return currentImage != null && !Arrays.equals(displayPixelData, originalPixelData);
    }

    public boolean hasChangesFromImport() {
        return currentImage != null && (getWidth() != trueOriginalState.width()
                || getHeight() != trueOriginalState.height()
                || !Arrays.equals(displayPixelData, trueOriginalState.pixels()));
    }

    public boolean flipHorizontal() {
        if (currentImage == null) return false;
        int[] transformed = new int[originalPixelData.length];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                transformed[y * width + (width - 1 - x)] = originalPixelData[y * width + x];
            }
        }
        commitTransform(width, height, transformed);
        return true;
    }

    public boolean flipVertical() {
        if (currentImage == null) return false;
        int[] transformed = new int[originalPixelData.length];
        for (int y = 0; y < height; y++) {
            System.arraycopy(originalPixelData, y * width, transformed, (height - 1 - y) * width, width);
        }
        commitTransform(width, height, transformed);
        return true;
    }

    public boolean rotateClockwise() {
        if (currentImage == null) return false;
        int newWidth = height;
        int newHeight = width;
        int[] transformed = new int[originalPixelData.length];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int targetX = height - 1 - y;
                int targetY = x;
                transformed[targetY * newWidth + targetX] = originalPixelData[y * width + x];
            }
        }
        commitTransform(newWidth, newHeight, transformed);
        return true;
    }

    public boolean rotateCounterClockwise() {
        if (currentImage == null) return false;
        int newWidth = height;
        int newHeight = width;
        int[] transformed = new int[originalPixelData.length];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int targetX = y;
                int targetY = width - 1 - x;
                transformed[targetY * newWidth + targetX] = originalPixelData[y * width + x];
            }
        }
        commitTransform(newWidth, newHeight, transformed);
        return true;
    }

    public boolean resizeNearestNeighbor(int newWidth, int newHeight) {
        if (currentImage == null || newWidth < 1 || newHeight < 1) return false;
        int[] transformed = new int[Math.multiplyExact(newWidth, newHeight)];
        for (int y = 0; y < newHeight; y++) {
            int sourceY = Math.min(height - 1, (int) ((long) y * height / newHeight));
            for (int x = 0; x < newWidth; x++) {
                int sourceX = Math.min(width - 1, (int) ((long) x * width / newWidth));
                transformed[y * newWidth + x] = originalPixelData[sourceY * width + sourceX];
            }
        }
        commitTransform(newWidth, newHeight, transformed);
        return true;
    }

    private void commitTransform(int newWidth, int newHeight, int[] pixels) {
        pushBounded(undoHistory, new ImageState(width, height, originalPixelData));
        redoHistory.clear();
        installCommittedState(new ImageState(newWidth, newHeight, pixels));
    }

    private void installCommittedState(ImageState state) {
        width = state.width();
        height = state.height();
        currentImage = imageFromState(state);
        displayPixelData = ((DataBufferInt) currentImage.getRaster().getDataBuffer()).getData();
        originalPixelData = state.pixels();
    }

    private static BufferedImage imageFromState(ImageState state) {
        BufferedImage image = new BufferedImage(state.width(), state.height(), BufferedImage.TYPE_INT_ARGB);
        int[] target = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        System.arraycopy(state.pixels(), 0, target, 0, target.length);
        return image;
    }

    private static ImageState snapshot(int[] pixels, int width, int height) {
        return new ImageState(width, height, pixels.clone());
    }

    private record ImageState(int width, int height, int[] pixels) {
    }
}
