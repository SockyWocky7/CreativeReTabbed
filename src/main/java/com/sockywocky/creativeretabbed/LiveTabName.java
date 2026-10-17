package com.sockywocky.creativeretabbed;

import java.util.Optional;

import com.mojang.serialization.MapCodec;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;

public final class LiveTabName implements ComponentContents {

    // Constants
    private static final ComponentContents.Type<LiveTabName> TYPE =
            new ComponentContents.Type<>(MapCodec.unit(new LiveTabName(null)), "creativeretabbed:live_tab_name");

    // State
    private final ResourceLocation tabId;

    // Construction
    private LiveTabName(ResourceLocation tabId) {
        this.tabId = tabId;
    }

    public static Component of(ResourceLocation tabId) {
        return MutableComponent.create(new LiveTabName(tabId));
    }

    // Name lookup
    private String text() {
        TabLayout tab = TabLayoutStore.byId(tabId);
        return tab == null ? "" : tab.displayName();
    }

    // Component contents
    @Override
    public <T> Optional<T> visit(FormattedText.ContentConsumer<T> consumer) {
        return consumer.accept(text());
    }

    @Override
    public <T> Optional<T> visit(FormattedText.StyledContentConsumer<T> consumer, Style style) {
        return consumer.accept(style, text());
    }

    @Override
    public ComponentContents.Type<?> type() {
        return TYPE;
    }

    @Override
    public String toString() {
        return text();
    }
}
