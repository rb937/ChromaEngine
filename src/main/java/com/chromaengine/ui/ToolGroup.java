package com.chromaengine.ui;

enum ToolGroup {
    ADJUST("Adjust"), EFFECTS("Effects"), PIXELS("Pixel Art"), SPRITES("Sprite Tools"), TRANSFORM("Transform");

    final String title;

    ToolGroup(String title) { this.title = title; }

    static ToolGroup of(FilterOption option) {
        return switch (option) {
            case REPLACE -> SPRITES;
            case TONE, SATURATION, GRAYSCALE, INVERT -> ADJUST;
            case TIME_OF_DAY, VIGNETTE, EDGES, AUTO_OUTLINE -> EFFECTS;
            case CLEANUP, PIXEL_ART, LIGHTING -> PIXELS;
        };
    }
}
