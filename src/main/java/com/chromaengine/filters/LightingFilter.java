package com.chromaengine.filters;

public record LightingFilter(double angle, double strength) implements PixelFilter {
    @Override public void apply(int[] pixels, int width, int height) {
        if (strength == 0) return;
        int stride = width + 2;
        int[] depth = new int[Math.multiplyExact(stride, height + 2)];
        for (int y = 0; y < height; y++) {
            if (Thread.currentThread().isInterrupted()) return;
            for (int x = 0; x < width; x++) {
                int i = (y + 1) * stride + x + 1;
                if ((pixels[y * width + x] >>> 24) != 0) {
                    depth[i] = Math.min(3 + Math.min(depth[i-1], depth[i-stride]),
                            4 + Math.min(depth[i-stride-1], depth[i-stride+1]));
                }
            }
        }
        for (int y = height; y > 0; y--) {
            if (Thread.currentThread().isInterrupted()) return;
            for (int x = width; x > 0; x--) {
                int i = y * stride + x;
                depth[i] = Math.min(depth[i], Math.min(3 + Math.min(depth[i+1], depth[i+stride]),
                        4 + Math.min(depth[i+stride-1], depth[i+stride+1])));
            }
        }
        double lx = Math.cos(Math.toRadians(angle)), ly = -Math.sin(Math.toRadians(angle));
        for (int y = 0; y < height; y++) {
            if (Thread.currentThread().isInterrupted()) return;
            for (int x = 0; x < width; x++) {
                int i = (y + 1) * stride + x + 1;
                int j = y * width + x;
                int c = pixels[j];
                if (depth[i] == 0 || ((c >> 16 & 255) == (c >> 8 & 255) && (c >> 8 & 255) == (c & 255))) continue;
                int nx = depth[i-stride-1] + 2*depth[i-1] + depth[i+stride-1]
                        - depth[i-stride+1] - 2*depth[i+1] - depth[i+stride+1];
                int ny = depth[i-stride-1] + 2*depth[i-stride] + depth[i-stride+1]
                        - depth[i+stride-1] - 2*depth[i+stride] - depth[i+stride+1];
                double light = (nx * lx + ny * ly) / Math.sqrt(nx*nx + ny*ny + 144);
                if (Math.abs(light) < 1e-6) continue;
                double level = Math.abs(light) > 0.55 ? 1 : 0.35;
                pixels[j] = shade(c, light > 0, level * strength / 100);
            }
        }
    }

    private static int shade(int pixel, boolean lit, double amount) {
        double r = (pixel >> 16 & 255) / 255.0, g = (pixel >> 8 & 255) / 255.0, b = (pixel & 255) / 255.0;
        double max = Math.max(r, Math.max(g,b)), range = max - Math.min(r, Math.min(g,b));
        double hue = 60 * (max == r ? (g-b)/range : max == g ? (b-r)/range + 2 : (r-g)/range + 4);
        double delta = ((lit ? 55 : 250) - hue + 540) % 360 - 180;
        hue = (hue + 360 + 0.35 * amount * delta) % 360;
        double value = lit ? max + (1-max)*amount*0.65 : max*(1-amount*0.55);
        double chroma = value * range/max * (lit ? 1-amount*0.28 : 1);
        return PixelMath.argb(pixel >>> 24, channel(hue,5,value,chroma),
                channel(hue,3,value,chroma), channel(hue,1,value,chroma));
    }

    private static int channel(double hue, int offset, double value, double chroma) {
        double k = (offset + hue / 60) % 6;
        return (int) Math.round(255 * (value - chroma * Math.max(0, Math.min(1, Math.min(k,4-k)))));
    }
}
