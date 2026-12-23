package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.ReTabbed;
import com.sockywocky.creativeretabbed.TabLayout;
import com.sockywocky.creativeretabbed.TabLayoutStore;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.ModConfigSpec;

final class SetupHistory {

    // Constants
    private static final int LIMIT = 64;

    private record State(Map<ModConfigSpec.ConfigValue<?>, Object> values,
            Map<ResourceLocation, TabLayout> layouts) {
        boolean isEmpty() {
            return values.isEmpty() && layouts.isEmpty();
        }
    }

    // State
    private static final Deque<State> PAST = new ArrayDeque<>();
    private static final Deque<State> FUTURE = new ArrayDeque<>();
    private static State known;

    // Construction
    private SetupHistory() {}

    // Queries
    static boolean canUndo() {
        return !PAST.isEmpty();
    }

    static boolean canRedo() {
        return !FUTURE.isEmpty();
    }

    // Recording
    static void begin() {
        known = capture();
    }

    static void record() {
        State now = capture();
        State step = known == null ? null : changes(known, now);
        known = now;
        if (step != null && !step.isEmpty()) {
            push(PAST, step);
            FUTURE.clear();
        }
    }

    // Stepping
    static boolean undo() {
        return undo(Presets::refresh);
    }

    static boolean redo() {
        return redo(Presets::refresh);
    }

    static boolean undo(Consumer<Set<ResourceLocation>> refresh) {
        return step(PAST, FUTURE, refresh);
    }

    static boolean redo(Consumer<Set<ResourceLocation>> refresh) {
        return step(FUTURE, PAST, refresh);
    }

    private static boolean step(Deque<State> from, Deque<State> to, Consumer<Set<ResourceLocation>> refresh) {
        record();
        State target = from.peek();
        if (target == null) {
            return false;
        }
        State before = known;
        if (!target.layouts().isEmpty()) {
            Map<ResourceLocation, TabLayout> layouts = new LinkedHashMap<>(before.layouts());
            target.layouts().forEach((id, layout) -> {
                if (layout == null) {
                    layouts.remove(id);
                } else {
                    layouts.put(id, layout);
                }
            });
            try {
                TabLayoutStore.replaceAll(List.copyOf(layouts.values()));
            } catch (IOException e) {
                ReTabbed.LOGGER.error("[CRT] failed to restore tab layouts", e);
                Feedback.error(Component.translatable("creativeretabbed.bannerStudio.saveFailed"));
                return false;
            }
        }
        Config.batch(() -> {
            target.values().forEach(SetupHistory::set);
            Config.save();
        });
        from.pop();
        try {
            refresh.accept(target.layouts().keySet());
        } catch (RuntimeException | LinkageError e) {
            ReTabbed.LOGGER.warn("[CRT] setup restored but could not refresh the creative tabs", e);
        }
        known = capture();
        push(to, changes(before, known));
        return true;
    }

    @SuppressWarnings("unchecked")
    private static void set(ModConfigSpec.ConfigValue<?> value, Object to) {
        ((ModConfigSpec.ConfigValue<Object>) value).set(to);
    }

    private static void push(Deque<State> stack, State step) {
        stack.push(step);
        while (stack.size() > LIMIT) {
            stack.removeLast();
        }
    }

    // Capturing
    private static State capture() {
        Map<ModConfigSpec.ConfigValue<?>, Object> values = new LinkedHashMap<>();
        for (ModConfigSpec.ConfigValue<?> value : Config.setupValues()) {
            Object now = value.get();
            values.put(value, now instanceof List<?> list ? List.copyOf(list) : now);
        }
        Map<ResourceLocation, TabLayout> layouts = new LinkedHashMap<>();
        for (TabLayout layout : TabLayoutStore.all()) {
            layouts.put(layout.id(), layout);
        }
        return new State(values, layouts);
    }

    private static State changes(State before, State after) {
        Map<ModConfigSpec.ConfigValue<?>, Object> values = new LinkedHashMap<>();
        before.values().forEach((value, old) -> {
            if (!old.equals(after.values().get(value))) {
                values.put(value, old);
            }
        });
        Map<ResourceLocation, TabLayout> layouts = new HashMap<>();
        Set<ResourceLocation> ids = new LinkedHashSet<>(before.layouts().keySet());
        ids.addAll(after.layouts().keySet());
        for (ResourceLocation id : ids) {
            TabLayout old = before.layouts().get(id);
            if (!Objects.equals(old, after.layouts().get(id))) {
                layouts.put(id, old);
            }
        }
        return new State(values, layouts);
    }
}
