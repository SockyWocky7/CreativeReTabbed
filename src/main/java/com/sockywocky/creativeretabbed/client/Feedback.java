package com.sockywocky.creativeretabbed.client;

import net.minecraft.network.chat.Component;

public final class Feedback {
    private Feedback() {}

    // Sounds
    public static void click() {
        UiSound.click();
    }

    // Notices
    public static void applied(Component message) {
        post(message, Notice.GREEN);
    }

    public static void error(Component message) {
        post(message, Notice.RED);
    }

    public static void info(Component message) {
        post(message, Notice.GREEN);
    }

    public static void removed(Component message) {
        post(message, Notice.RED);
    }

    public static void status(Component message, boolean positive) {
        post(message, positive ? Notice.GREEN : Notice.RED);
    }

    // Helpers
    private static void post(Component message, int rgb) {
        Notice.show(message, rgb);
    }
}
