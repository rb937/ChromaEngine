package com.chromaengine.filters;

public record OrphanPixelFilter(int minimumAgreement, boolean protectHighlights) implements PixelFilter {
    public OrphanPixelFilter {
        if (minimumAgreement < 2 || minimumAgreement > 8) {
            throw new IllegalArgumentException("Agreement must be between 2 and 8 neighbors");
        }
    }

    @Override
    public void apply(int[] pixels, int width, int height) {
        int[] source = pixels.clone();
        int[] colors = new int[8];
        int[] votes = new int[8];
        for (int y = 0; y < height; y++) {
            if (Thread.currentThread().isInterrupted()) return;
            nextPixel:
            for (int x = 0; x < width; x++) {
                int index = y * width + x;
                int center = source[index];
                if ((center >>> 24) == 0) continue;
                int count = 0;
                for (int ny = Math.max(0, y - 1); ny <= Math.min(height - 1, y + 1); ny++) {
                    for (int nx = Math.max(0, x - 1); nx <= Math.min(width - 1, x + 1); nx++) {
                        if (nx == x && ny == y) continue;
                        int neighbor = source[ny * width + nx];
                        if ((neighbor >>> 24) == 0) neighbor = 0;
                        else if ((neighbor & 0xffffff) == (center & 0xffffff)) continue nextPixel;
                        int slot = 0;
                        while (slot < count && colors[slot] != neighbor) slot++;
                        if (slot == count) {
                            colors[count] = neighbor;
                            votes[count++] = 0;
                        }
                        votes[slot]++;
                    }
                }
                int best = 0, winner = 0;
                boolean tie = false;
                for (int i = 0; i < count; i++) {
                    if (votes[i] > best) {
                        best = votes[i];
                        winner = colors[i];
                        tie = false;
                    } else if (votes[i] == best) {
                        tie = true;
                    }
                }
                if (tie || best < minimumAgreement) continue;
                if (protectHighlights && luma(center) >= 192 && luma(center) > luma(winner)) continue;
                pixels[index] = winner == 0 ? 0 : (center & 0xff000000) | (winner & 0xffffff);
            }
        }
    }

    private static int luma(int pixel) {
        return (54 * ((pixel >>> 16) & 255) + 183 * ((pixel >>> 8) & 255) + 19 * (pixel & 255)) >>> 8;
    }
}
