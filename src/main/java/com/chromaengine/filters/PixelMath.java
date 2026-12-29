package com.chromaengine.filters;

final class PixelMath {
    private PixelMath() {
    }

    static int clamp(int value) {
        return Math.min(255, Math.max(0, value));
    }

    static int mix(int from, int to, double amount) {
        return clamp((int) Math.round(from + (to - from) * amount));
    }

    static int argb(int alpha, int red, int green, int blue) {
        return (alpha << 24) | (clamp(red) << 16) | (clamp(green) << 8) | clamp(blue);
    }
}
