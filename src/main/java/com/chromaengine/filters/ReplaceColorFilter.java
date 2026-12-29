package com.chromaengine.filters;

public record ReplaceColorFilter(int source, int target, int tolerance, boolean keepShading) implements PixelFilter {
    public ReplaceColorFilter {
        if (tolerance < 0 || tolerance > 100) throw new IllegalArgumentException("Tolerance must be 0 to 100");
    }

    @Override public void apply(int[] pixels, int width, int height) {
        int sr = source >> 16 & 255, sg = source >> 8 & 255, sb = source & 255;
        int tr = target >> 16 & 255, tg = target >> 8 & 255, tb = target & 255;
        double limit = 3 * Math.pow(tolerance * 2.55, 2);
        int base = Math.max(sr, Math.max(sg, sb));
        for (int i = 0; i < pixels.length; i++) {
            if ((i & 8191) == 0 && Thread.currentThread().isInterrupted()) return;
            int pixel = pixels[i];
            if ((pixel >>> 24) == 0) continue;
            int r = pixel >> 16 & 255, g = pixel >> 8 & 255, b = pixel & 255;
            int dr = r - sr, dg = g - sg, db = b - sb;
            if (dr*dr + dg*dg + db*db > limit + 1e-6) continue;
            int brightness = keepShading ? Math.max(r, Math.max(g,b)) : base;
            double amount = brightness == base ? 0 : brightness < base
                    ? 1 - (double) brightness / base : (double) (brightness - base) / (255 - base);
            int shade = brightness < base ? 0 : 255;
            pixels[i] = PixelMath.argb(pixel >>> 24, PixelMath.mix(tr, shade, amount),
                    PixelMath.mix(tg, shade, amount), PixelMath.mix(tb, shade, amount));
        }
    }
}
