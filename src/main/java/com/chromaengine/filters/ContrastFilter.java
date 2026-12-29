package com.chromaengine.filters;

public final class ContrastFilter implements PixelFilter {
    private final double contrast;
    private final int brightness;

    public ContrastFilter(double contrast, double brightness) {
        double clamped = Math.max(-99, Math.min(99, contrast));
        this.contrast = (259 * (clamped + 255)) / (255 * (259 - clamped));
        this.brightness = (int) Math.round(brightness);
    }

    @Override
    public void apply(int[] pixels, int width, int height) {
        for (int i = 0; i < pixels.length; i++) {
            int pixel = pixels[i];
            int alpha = pixel >>> 24;
            if (alpha == 0) {
                continue;
            }
            int red = PixelMath.clamp((int) Math.round(contrast * (((pixel >>> 16) & 0xFF) - 128) + 128) + brightness);
            int green = PixelMath.clamp((int) Math.round(contrast * (((pixel >>> 8) & 0xFF) - 128) + 128) + brightness);
            int blue = PixelMath.clamp((int) Math.round(contrast * ((pixel & 0xFF) - 128) + 128) + brightness);
            pixels[i] = PixelMath.argb(alpha, red, green, blue);
        }
    }
}
