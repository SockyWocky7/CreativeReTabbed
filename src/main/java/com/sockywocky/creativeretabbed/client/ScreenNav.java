package com.sockywocky.creativeretabbed.client;

import java.util.Deque;
import java.util.LinkedList;
import java.util.function.Supplier;

import net.minecraft.client.gui.screens.Screen;

public final class ScreenNav {

    // State
    private static final Deque<Screen> STACK = new LinkedList<>();

    // Construction
    private ScreenNav() {}

    // Navigation
    public static void push(Screen from, Supplier<Screen> to) {
        if (ScreenSwoosh.busy()) {
            return;
        }
        STACK.push(from);
        ScreenSwoosh.drill(to);
    }

    public static void back() {
        if (ScreenSwoosh.busy()) {
            return;
        }
        Screen previous = STACK.poll();
        ScreenSwoosh.surface(previous);
        if (previous == null || !ours(previous)) {
            STACK.clear();
        }
    }

    public static void clear() {
        STACK.clear();
    }

    // Helpers
    private static boolean ours(Screen screen) {
        return screen.getClass().getName().startsWith("com.sockywocky.");
    }
}
