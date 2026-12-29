package com.chromaengine.filters;

public class BrightnessFilter implements PixelFilter {
    private final int offset;

    public BrightnessFilter(double amount) {
        this.offset = (int) amount;
    }

    @Override
    public void apply(int[] pixels, int width, int height) {
        if (offset == 0)
            return;

        for (int i = 0; i < pixels.length; i++) {
            int argb = pixels[i];
            int a = (argb >> 24) & 0xFF;
            if (a == 0)
                continue;

            int r = PixelMath.clamp(((argb >> 16) & 0xFF) + offset);
            int g = PixelMath.clamp(((argb >> 8) & 0xFF) + offset);
            int b = PixelMath.clamp((argb & 0xFF) + offset);

            pixels[i] = PixelMath.argb(a, r, g, b);
        }
    }
}
