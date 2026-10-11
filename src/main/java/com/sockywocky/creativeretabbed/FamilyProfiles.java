package com.sockywocky.creativeretabbed;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import com.sockywocky.creativeretabbed.autocombine.ProfileSet;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

public final class FamilyProfiles {
    // Constants
    private static final ResourceLocation FILE = ResourceLocation.fromNamespaceAndPath(ReTabbed.MODID,
            "families.json");
    private static final AtomicInteger VERSION = new AtomicInteger();

    // State
    private static volatile ProfileSet cached;

    private FamilyProfiles() {}

    // Profile access
    public static ProfileSet get() {
        ProfileSet snapshot = cached;
        if (snapshot == null) {
            snapshot = load();
            cached = snapshot;
        }
        return snapshot;
    }

    public static int version() {
        return VERSION.get();
    }

    public static void invalidate() {
        cached = null;
        VERSION.incrementAndGet();
    }

    // Loading from resources
    private static ProfileSet load() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getResourceManager() == null) {
            return ProfileSet.EMPTY;
        }
        Optional<Resource> resource = mc.getResourceManager().getResource(FILE);
        if (resource.isEmpty()) {
            ReTabbed.LOGGER.warn("[CRT] {} is missing; only same-mod combines will run", FILE);
            return ProfileSet.EMPTY;
        }
        try (InputStream in = resource.get().open();
                Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return ProfileSet.parse(reader, message -> ReTabbed.LOGGER.warn("[CRT] {}", message));
        } catch (IOException | RuntimeException e) {
            ReTabbed.LOGGER.warn("[CRT] could not read {}", FILE, e);
            return ProfileSet.EMPTY;
        }
    }
}
