package com.sockywocky.creativeretabbed.client;

import java.util.List;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

final class MiniTextComponent {

    // Construction
    private MiniTextComponent() {}

    // Conversion
    static Component of(String raw) {
        return of(MiniText.parse(raw));
    }

    static Component of(List<MiniText.Span> spans) {
        MutableComponent out = Component.empty();
        for (MiniText.Span span : spans) {
            Style style = Style.EMPTY;
            if (span.rgb() != MiniText.NO_COLOR) {
                style = style.withColor(TextColor.fromRgb(span.rgb()));
            }
            int flags = span.flags();
            if ((flags & MiniText.BOLD) != 0) {
                style = style.withBold(true);
            }
            if ((flags & MiniText.ITALIC) != 0) {
                style = style.withItalic(true);
            }
            if ((flags & MiniText.UNDERLINED) != 0) {
                style = style.withUnderlined(true);
            }
            if ((flags & MiniText.STRIKETHROUGH) != 0) {
                style = style.withStrikethrough(true);
            }
            if ((flags & MiniText.OBFUSCATED) != 0) {
                style = style.withObfuscated(true);
            }
            out.append(Component.literal(span.text()).withStyle(style));
        }
        return out;
    }
}
