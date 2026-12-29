package com.chromaengine.ui;

import com.chromaengine.filters.*;

enum FilterOption {
    TONE("Tone", "Contrast", -99, 99, 0, "Brightness", -100, 100, 0, ContrastFilter::new),
    TIME_OF_DAY("Time of Day", "Night  ↔  Day", -100, 100, 0, "Brightness", -100, 100, 0,
            (primary, secondary) -> chain(new TimeOfDayFilter(primary), new BrightnessFilter(secondary))),
    SATURATION("Color", "Saturation", -100, 100, 0, "Vibrance", -100, 100, 0, SaturationFilter::new),
    GRAYSCALE("Grayscale", "Intensity", 0, 100, 100, null, 0, 0, 0, (primary, secondary) -> new GrayscaleFilter(primary)),
    INVERT("Invert Colors", null, 0, 0, 0, null, 0, 0, 0, (primary, secondary) -> new InvertFilter()),
    VIGNETTE("Vignette", "White  ↔  Black", -100, 100, 0, null, 0, 0, 0, (primary, secondary) -> new VignetteFilter(primary)),
    EDGES("Edge Outline", "Detection threshold", 10, 240, 80, "Black  ↔  Local color", -100, 100, -100,
            EdgeOutlineFilter::new),
    AUTO_OUTLINE("Auto Outline", "Thickness (px)", 1, 8, 1, null, 0, 0, 0,
            (primary, secondary) -> new AutoOutlineFilter((int) Math.round(primary), null)),
    CLEANUP("Cleanup", "Matching neighbors (min)", 2, 8, 5, null, 0, 0, 0,
            (primary, secondary) -> new OrphanPixelFilter((int) Math.round(primary), true)),
    PIXEL_ART("Pixel Art", "Block (px)", 1, 64, 4, "Palette size", 4, 64, 16,
            (block, colors) -> new PixelArtFilter((int) Math.round(block), (int) Math.round(colors), false)),
    LIGHTING("Lighting", "Light angle (°)", 0, 360, 135, "Strength (%)", 0, 100, 55, LightingFilter::new),
    REPLACE("Replace Color", "Tolerance (%)", 0, 100, 0, null, 0, 0, 0,
            (primary, secondary) -> { throw new IllegalStateException("Source and target colors required"); });

    private final String displayName;
    final String primaryLabel;
    final double primaryMin;
    final double primaryMax;
    final double primaryDefault;
    final String secondaryLabel;
    final double secondaryMin;
    final double secondaryMax;
    final double secondaryDefault;
    private final FilterFactory factory;

    FilterOption(String displayName, String primaryLabel, double primaryMin, double primaryMax,
                 double primaryDefault, String secondaryLabel, double secondaryMin,
                 double secondaryMax, double secondaryDefault, FilterFactory factory) {
        this.displayName = displayName;
        this.primaryLabel = primaryLabel;
        this.primaryMin = primaryMin;
        this.primaryMax = primaryMax;
        this.primaryDefault = primaryDefault;
        this.secondaryLabel = secondaryLabel;
        this.secondaryMin = secondaryMin;
        this.secondaryMax = secondaryMax;
        this.secondaryDefault = secondaryDefault;
        this.factory = factory;
    }

    PixelFilter create(double primary, double secondary) { return factory.create(primary, secondary); }
    boolean hasPrimaryControl() { return primaryLabel != null; }
    boolean hasSecondaryControl() { return secondaryLabel != null; }

    @Override public String toString() { return displayName; }

    private static PixelFilter chain(PixelFilter first, PixelFilter second) {
        return (pixels, width, height) -> {
            first.apply(pixels, width, height);
            second.apply(pixels, width, height);
        };
    }

    @FunctionalInterface
    private interface FilterFactory { PixelFilter create(double primary, double secondary); }
}
