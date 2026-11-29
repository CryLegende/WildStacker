package com.bgsoftware.wildstacker.utils.holograms;

/**
 * How client-side stack holograms look (config section "holograms").
 */
public final class HologramStyle {

    private final int background;
    private final boolean shadow;
    private final boolean seeThrough;
    private final String billboard;
    private final int viewDistance;

    public HologramStyle(int background, boolean shadow, boolean seeThrough, String billboard, int viewDistance) {
        this.background = background;
        this.shadow = shadow;
        this.seeThrough = seeThrough;
        this.billboard = billboard;
        this.viewDistance = viewDistance;
    }

    /**
     * Background colour, ARGB (0 = none).
     */
    public int getBackground() {
        return background;
    }

    public boolean hasShadow() {
        return shadow;
    }

    public boolean isSeeThrough() {
        return seeThrough;
    }

    /**
     * FIXED, VERTICAL, HORIZONTAL or CENTER.
     */
    public String getBillboard() {
        return billboard;
    }

    /**
     * How far players see the hologram, in blocks.
     */
    public int getViewDistance() {
        return viewDistance;
    }

}
