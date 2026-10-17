package com.sockywocky.creativeretabbed.client.simulated;

import net.neoforged.fml.ModList;

public final class SimulatedSupport {
    // Constants
    public static final String MOD_ID = "simulated";

    // Construction
    private SimulatedSupport() {}

    public static boolean isLoaded() {
        return ModList.get().isLoaded(MOD_ID);
    }
}
