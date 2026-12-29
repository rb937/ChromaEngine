package com.chromaengine.filters;

public record AutoOutlineFilter(int thickness, Integer customArgb) implements PixelFilter {
    public AutoOutlineFilter {
        if (thickness < 1 || thickness > 8) throw new IllegalArgumentException("Thickness must be 1 to 8 px");
    }

    @Override
    public void apply(int[] pixels, int width, int height) {
        int[] source = pixels.clone();
        byte[] nearest = new byte[pixels.length];
        for (int y = 0; y < height; y++) {
            if (Thread.currentThread().isInterrupted()) return;
            for (int x = 0; x < width; x++) {
                int i = y * width + x;
                if ((source[i] >>> 24) == 0 || !isBoundary(source, width, height, x, y)) continue;
                int color = customArgb != null ? customArgb : 0xff000000 | ((source[i] & 0xfefefe) >>> 1);
                for (int dy = -thickness; dy <= thickness; dy++) {
                    if (y + dy < 0 || y + dy >= height) continue;
                    for (int dx = -thickness; dx <= thickness; dx++) {
                        if (x + dx < 0 || x + dx >= width) continue;
                        int distance = dx * dx + dy * dy;
                        if (distance > thickness * thickness) continue;
                        int j = i + dy * width + dx;
                        if ((source[j] >>> 24) != 0 || (nearest[j] != 0 && nearest[j] <= distance)) continue;
                        nearest[j] = (byte) distance;
                        pixels[j] = color;
                    }
                }
            }
        }
    }

    private static boolean isBoundary(int[] source, int width, int height, int x, int y) {
        int i = y * width + x;
        return (x > 0 && (source[i - 1] >>> 24) == 0)
                || (x + 1 < width && (source[i + 1] >>> 24) == 0)
                || (y > 0 && (source[i - width] >>> 24) == 0)
                || (y + 1 < height && (source[i + width] >>> 24) == 0);
    }
}
