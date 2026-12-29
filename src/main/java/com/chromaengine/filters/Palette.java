package com.chromaengine.filters;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.concurrent.CancellationException;

public record Palette(int unique, int transparent, List<Swatch> colors) {
    public record Swatch(int rgb, int count) {}
    private static final int LIMIT = 256;
    private static final Comparator<Swatch> ORDER = Comparator.comparingInt(Swatch::count).reversed()
            .thenComparingInt(Swatch::rgb);

    public static Palette extract(int[] pixels) {
        int[] visible = new int[pixels.length];
        int n = 0;
        for (int pixel : pixels) if ((pixel >>> 24) != 0) visible[n++] = pixel & 0xffffff;
        if (Thread.currentThread().isInterrupted()) throw new CancellationException();
        Arrays.sort(visible, 0, n);
        var top = new PriorityQueue<Swatch>(LIMIT, ORDER.reversed());
        int unique = 0;
        for (int i = 0; i < n;) {
            if (Thread.currentThread().isInterrupted()) throw new CancellationException();
            int start = i++;
            while (i < n && visible[i] == visible[start]) i++;
            unique++;
            int count = i - start;
            if (top.size() == LIMIT && top.element().count() >= count) continue;
            if (top.size() == LIMIT) top.remove();
            top.add(new Swatch(visible[start], count));
        }
        return new Palette(unique, pixels.length - n, top.stream().sorted(ORDER).toList());
    }
}
