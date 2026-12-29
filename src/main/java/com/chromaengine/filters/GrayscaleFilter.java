package com.chromaengine.filters;

public class GrayscaleFilter implements PixelFilter {
    private double intensity;

    public GrayscaleFilter(double intensity) {
        this.intensity = intensity / 100.0;
    }

    @Override
    public void apply(int[] pixels, int width, int height) {
        for (int i = 0; i < pixels.length; i++) {
            int argb = pixels[i];
            int a = (argb >> 24) & 0xFF;
            int r = (argb >> 16) & 0xFF;
            int g = (argb >> 8) & 0xFF;
            int b = argb & 0xFF;

            int gray = (int) (0.299 * r + 0.587 * g + 0.114 * b);

            int finalR = (int) (r * (1 - intensity) + gray * intensity);
            int finalG = (int) (g * (1 - intensity) + gray * intensity);
            int finalB = (int) (b * (1 - intensity) + gray * intensity);

            r = PixelMath.clamp(finalR);
            g = PixelMath.clamp(finalG);
            b = PixelMath.clamp(finalB);

            pixels[i] = PixelMath.argb(a, r, g, b);
        }
    }
}
