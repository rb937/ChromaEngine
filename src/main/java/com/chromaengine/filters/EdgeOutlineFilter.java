package com.chromaengine.filters;

public final class EdgeOutlineFilter implements PixelFilter {
    private static final int[] SOBEL_X = {-1, 0, 1, -2, 0, 2, -1, 0, 1};
    private static final int[] SOBEL_Y = {-1, -2, -1, 0, 0, 0, 1, 2, 1};

    private final double threshold;
    private final double localColorAmount;

    public EdgeOutlineFilter(double threshold, double colorStyle) {
        this.threshold = Math.max(0, threshold);
        this.localColorAmount = Math.max(0, Math.min(1, (colorStyle + 100) / 200.0));
    }

    @Override
    public void apply(int[] pixels, int width, int height) {
        if (width == 0 || height == 0) {
            return;
        }

        int[] source = pixels;
        boolean[] edges = detectEdges(source, width, height);

        for (int i = 0; i < pixels.length; i++) {
            if (!edges[i]) {
                continue;
            }
            int alpha = source[i] >>> 24;
            if (alpha == 0) {
                continue;
            }

            int red = (source[i] >>> 16) & 0xFF;
            int green = (source[i] >>> 8) & 0xFF;
            int blue = source[i] & 0xFF;
            pixels[i] = PixelMath.argb(alpha,
                    (int) Math.round(red * 0.45 * localColorAmount),
                    (int) Math.round(green * 0.45 * localColorAmount),
                    (int) Math.round(blue * 0.45 * localColorAmount));
        }
    }

    private boolean[] detectEdges(int[] source, int width, int height) {
        double[] blurred = blurLuminance(source, width, height);
        double[] gradientX = new double[source.length];
        double[] gradientY = new double[source.length];
        double[] magnitude = new double[source.length];
        boolean[] edges = new boolean[source.length];

        for (int y = 0; y < height; y++) {
            if (Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
            for (int x = 0; x < width; x++) {
                double horizontal = 0;
                double vertical = 0;
                int kernelIndex = 0;

                for (int offsetY = -1; offsetY <= 1; offsetY++) {
                    for (int offsetX = -1; offsetX <= 1; offsetX++) {
                        int sampleX = Math.max(0, Math.min(width - 1, x + offsetX));
                        int sampleY = Math.max(0, Math.min(height - 1, y + offsetY));
                        double luminance = blurred[sampleY * width + sampleX];
                        horizontal += luminance * SOBEL_X[kernelIndex];
                        vertical += luminance * SOBEL_Y[kernelIndex];
                        kernelIndex++;
                    }
                }

                int index = y * width + x;
                gradientX[index] = horizontal;
                gradientY[index] = vertical;
                magnitude[index] = Math.hypot(horizontal, vertical) / 4.0;
            }
        }

        for (int y = 0; y < height; y++) {
            if (Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
            for (int x = 0; x < width; x++) {
                int index = y * width + x;
                double current = magnitude[index];
                if (current < threshold) {
                    continue;
                }

                double angle = Math.toDegrees(Math.atan2(gradientY[index], gradientX[index]));
                if (angle < 0) {
                    angle += 180;
                }

                double first;
                double second;
                if (angle < 22.5 || angle >= 157.5) {
                    first = sampleMagnitude(magnitude, width, height, x - 1, y);
                    second = sampleMagnitude(magnitude, width, height, x + 1, y);
                } else if (angle < 67.5) {
                    first = sampleMagnitude(magnitude, width, height, x - 1, y + 1);
                    second = sampleMagnitude(magnitude, width, height, x + 1, y - 1);
                } else if (angle < 112.5) {
                    first = sampleMagnitude(magnitude, width, height, x, y - 1);
                    second = sampleMagnitude(magnitude, width, height, x, y + 1);
                } else {
                    first = sampleMagnitude(magnitude, width, height, x - 1, y - 1);
                    second = sampleMagnitude(magnitude, width, height, x + 1, y + 1);
                }

                edges[index] = current >= first && current > second;
            }
        }
        return edges;
    }

    private static double[] blurLuminance(int[] source, int width, int height) {
        int[] weights = {1, 2, 1, 2, 4, 2, 1, 2, 1};
        double[] result = new double[source.length];
        for (int y = 0; y < height; y++) {
            if (Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
            for (int x = 0; x < width; x++) {
                double total = 0;
                int weightIndex = 0;
                for (int offsetY = -1; offsetY <= 1; offsetY++) {
                    for (int offsetX = -1; offsetX <= 1; offsetX++) {
                        int sampleX = Math.max(0, Math.min(width - 1, x + offsetX));
                        int sampleY = Math.max(0, Math.min(height - 1, y + offsetY));
                        total += luminance(source[sampleY * width + sampleX]) * weights[weightIndex++];
                    }
                }
                result[y * width + x] = total / 16.0;
            }
        }
        return result;
    }

    private static double sampleMagnitude(double[] magnitude, int width, int height, int x, int y) {
        int sampleX = Math.max(0, Math.min(width - 1, x));
        int sampleY = Math.max(0, Math.min(height - 1, y));
        return magnitude[sampleY * width + sampleX];
    }

    private static double luminance(int pixel) {
        int red = (pixel >>> 16) & 0xFF;
        int green = (pixel >>> 8) & 0xFF;
        int blue = pixel & 0xFF;
        return 0.299 * red + 0.587 * green + 0.114 * blue;
    }
}
