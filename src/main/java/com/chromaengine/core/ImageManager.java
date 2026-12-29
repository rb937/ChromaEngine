package com.chromaengine.core;

import com.chromaengine.filters.PixelFilter;
import com.chromaengine.filters.Palette;
import com.chromaengine.filters.PixelArtFilter;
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
    private ImageState savedState;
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
            savedState = trueOriginalState;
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

    public boolean hasUnsavedChanges() {
        return currentImage != null && (getWidth() != savedState.width() || getHeight() != savedState.height()
                || !Arrays.equals(displayPixelData, savedState.pixels()));
    }

    public boolean saveImage(String filePath, String format) {
        return saveImage(filePath, format, 1);
    }

    public boolean saveImage(String filePath, String format, int scale) {

        try {
            if (currentImage == null) {
                logger.log("Nothing to export.");
                return false;
            }

            File outputFile = new File(Objects.requireNonNull(filePath, "filePath"));
            String normalizedFormat = Objects.requireNonNull(format, "format").toLowerCase(Locale.ROOT);
            if (scale != 1 && scale != 2 && scale != 4 && scale != 8) {
                throw new IllegalArgumentException("Unsupported scale");
            }
            int w = Math.multiplyExact(getWidth(), scale), h = Math.multiplyExact(getHeight(), scale);
            if (scale > 1 && ((long) w * h > 100_000_000 || w > 32768 || h > 32768)) {
                throw new IllegalArgumentException("Export exceeds 32,768 px per side or 100 MP");
            }
            BufferedImage imageToWrite = currentImage;
            if (scale > 1) {
                imageToWrite = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
                int[] output = ((DataBufferInt) imageToWrite.getRaster().getDataBuffer()).getData();
                for (int y = 0; y < getHeight(); y++) {
                    int row = y * scale * w;
                    for (int x = 0; x < getWidth(); x++) {
                        int start = row + x * scale;
                        Arrays.fill(output, start, start + scale, displayPixelData[y * getWidth() + x]);
                    }
                    for (int line = 1; line < scale; line++) {
                        System.arraycopy(output, row, output, row + line * w, w);
                    }
                }
            }

            if (normalizedFormat.equals("jpg") || normalizedFormat.equals("jpeg")) {
                BufferedImage source = imageToWrite;
                imageToWrite = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
                Graphics2D graphics = imageToWrite.createGraphics();
                try {
                    graphics.drawImage(source, 0, 0, null);
                } finally {
                    graphics.dispose();
                }
            }

            boolean writerFound = ImageIO.write(imageToWrite, normalizedFormat, outputFile);
            if (!writerFound) {
                logger.log("No image writer is available for format: " + normalizedFormat);
                return false;
            }

            savedState = hasPreviewChanges() ? snapshot(displayPixelData, getWidth(), getHeight())
                    : new ImageState(width, height, originalPixelData);
            logger.log("Exported at " + scale + "× to " + filePath);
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

    public int sampleCommitted(int x, int y) {
        if (x < 0 || y < 0 || x >= width || y >= height) return 0;
        return originalPixelData[y * width + x];
    }

    public Supplier<Palette> paletteJob() {
        int[] committed = originalPixelData;
        return () -> Palette.extract(committed);
    }

    public record Preview(int width, int height, int[] pixels, int changed, int[] highlights) {
        Preview(int width, int height, int[] pixels) {
            this(width, height, pixels, -1, null);
        }
    }

    public Supplier<Preview> previewJob(PixelFilter filter, int padding, boolean highlight) {
        var job = previewJob(filter, padding);
        int[] committed = originalPixelData;
        int w = width, h = height;
        return () -> {
            var result = job.get();
            if (result.width() != w + padding * 2 || result.height() != h + padding * 2) return result;
            int[] mask = highlight ? new int[result.pixels().length] : null;
            int changed = 0;
            for (int y = 0; y < result.height(); y++) {
                if (Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
                for (int x = 0; x < result.width(); x++) {
                    int i = y * result.width() + x;
                    int before = x < padding || y < padding || x >= w + padding || y >= h + padding
                            ? 0 : committed[(y - padding) * w + x - padding];
                    boolean different = result.pixels()[i] != before;
                    if (different) changed++;
                    if (highlight) mask[i] = different ? 0xffff427e : (before & 0xff000000) | ((before & 0xfcfcfc) >>> 2);
                }
            }
            return new Preview(result.width(), result.height(), result.pixels(), changed, mask);
        };
    }

    public Supplier<Preview> previewJob(PixelFilter filter, int padding) {
        int[] committed = originalPixelData;
        int w = width;
        int h = height;
        return () -> {
            if (filter instanceof PixelArtFilter art) {
                return new Preview(Math.ceilDiv(w, art.block()), Math.ceilDiv(h, art.block()),
                        art.downsample(committed, w, h));
            }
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
        savedState = null;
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
