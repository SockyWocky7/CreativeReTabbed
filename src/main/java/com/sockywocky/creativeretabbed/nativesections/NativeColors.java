package com.sockywocky.creativeretabbed.nativesections;

public final class NativeColors {

    // Constants
    public static final float NATIVE_SPLIT = 5f / 9f;

    // Construction
    private NativeColors() {
    }

    // Color math
    public static int shadowOf(int argb) {
        return (argb & 0xFF000000) | ((argb & 0xFCFCFC) >> 2);
    }
}
