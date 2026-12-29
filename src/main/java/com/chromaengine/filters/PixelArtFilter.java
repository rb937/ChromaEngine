package com.chromaengine.filters;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.concurrent.CancellationException;

public record PixelArtFilter(int block, int colors, boolean dither) implements PixelFilter {
    public PixelArtFilter {
        if (block < 1 || block > 64 || colors < 4 || colors > 64) throw new IllegalArgumentException();
    }

    public int[] downsample(int[] source, int width, int height) {
        int w = Math.ceilDiv(width, block), h = Math.ceilDiv(height, block);
        int[] result = new int[w * h];
        for (int y = 0; y < height; y += block) {
            checkCancelled();
            for (int x = 0; x < width; x += block) {
                int a = 0, r = 0, g = 0, b = 0, count = 0;
                for (int j = y; j < Math.min(height, y + block); j++) {
                    for (int i = x; i < Math.min(width, x + block); i++) {
                        int c = source[j * width + i];
                        if ((c >>> 24) == 0) continue;
                        a += c >>> 24;
                        r += c >> 16 & 255;
                        g += c >> 8 & 255;
                        b += c & 255;
                        count++;
                    }
                }
                if (count > 0) result[y / block * w + x / block] =
                        PixelMath.argb(a / count, r / count, g / count, b / count);
            }
        }
        apply(result, w, h);
        return result;
    }

    private static void checkCancelled() {
        if (Thread.currentThread().isInterrupted()) throw new CancellationException();
    }

    private record Box(int start, int end, int shift, int span, int average) {
        long score() { return (long) span * (end - start); }
    }

    private static Box measure(int[] samples, int start, int end) {
        int shift = 0, span = 0, average = 0;
        for (int channel = 0; channel <= 16; channel += 8) {
            int min = 255, max = 0;
            long sum = 0;
            for (int i = start; i < end; i++) {
                int v = samples[i] >> channel & 255;
                sum += v;
                min = Math.min(min, v);
                max = Math.max(max, v);
            }
            average |= (int) (sum / (end - start)) << channel;
            if (max - min > span) {
                shift = channel;
                span = max - min;
            }
        }
        return new Box(start, end, shift, span, average);
    }

    private int[] palette(int[] pixels) {
        int[] samples = new int[pixels.length];
        int count = 0;
        for (int c : pixels) if ((c >>> 24) != 0) samples[count++] = c & 0xffffff;
        if (count == 0) return new int[0];
        var boxes = new ArrayList<Box>();
        boxes.add(measure(samples, 0, count));
        while (boxes.size() < colors) {
            checkCancelled();
            Box box = boxes.stream().max(Comparator.comparingLong(Box::score)).orElseThrow();
            if (box.span == 0) break;
            int[] histogram = new int[256];
            for (int i = box.start; i < box.end; i++) histogram[samples[i] >> box.shift & 255]++;
            int split = 0, total = 0, closest = Integer.MAX_VALUE;
            for (int i = 0; i < 255; i++) {
                total += histogram[i];
                int delta = Math.abs(box.end - box.start - 2 * total);
                if (total > 0 && total < box.end - box.start && delta < closest) {
                    closest = delta;
                    split = i;
                }
            }
            int mid = box.start;
            for (int i = box.start; i < box.end; i++) {
                if ((samples[i] >> box.shift & 255) <= split) {
                    int temp = samples[mid];
                    samples[mid++] = samples[i];
                    samples[i] = temp;
                }
            }
            boxes.remove(box);
            boxes.add(measure(samples, box.start, mid));
            boxes.add(measure(samples, mid, box.end));
        }
        return boxes.stream().mapToInt(Box::average).toArray();
    }

    private static final int[] BAYER = {0,8,2,10,12,4,14,6,3,11,1,9,15,7,13,5};

    @Override public void apply(int[] pixels, int width, int height) {
        int[] palette = palette(pixels);
        for (int y = 0; y < height; y++) {
            checkCancelled();
            for (int x = 0; x < width; x++) {
                int i = y * width + x, c = pixels[i];
                if ((c >>> 24) == 0) continue;
                int bias = dither ? BAYER[(y & 3) * 4 + (x & 3)] * 4 - 30 : 0;
                int best = Integer.MAX_VALUE;
                for (int color : palette) {
                    int r = (c >> 16 & 255) + bias - (color >> 16);
                    int g = (c >> 8 & 255) + bias - (color >> 8 & 255);
                    int b = (c & 255) + bias - (color & 255);
                    int distance = r*r + g*g + b*b;
                    if (distance < best) {
                        best = distance;
                        pixels[i] = (c & 0xff000000) | color;
                    }
                }
            }
        }
    }
}
