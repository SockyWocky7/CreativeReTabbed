package com.sockywocky.creativeretabbed.client;

import java.util.function.Consumer;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class ItemPickerScreen extends Screen {

    // State
    private final Consumer<String> onPicked;
    private EditBox search;
    private ItemGridWidget grid;

    // Construction
    public ItemPickerScreen(Consumer<String> onPicked) {
        super(Component.translatable("creativeretabbed.tabs.pickItem"));
        this.onPicked = onPicked;
    }

    // Layout
    @Override
    protected void init() {
        int w = MenuLayout.panelWidth(this.width);
        int x = MenuLayout.panelX(this.width);

        search = new SearchBox(this.font, x, MenuLayout.ROW_1, w, MenuLayout.ROW_H,
                Component.translatable("creativeretabbed.tabs.searchItems"));
        search.setHint(ItemLibrary.searchHint(this.font, w - SearchBox.ICON_W));
        search.setResponder(s -> grid.setEntries(ItemLibrary.search(s)));
        addRenderableWidget(search);

        int top = MenuLayout.nextRow(MenuLayout.ROW_1);
        int bottom = MenuLayout.listBottom(this.height, 0);
        draggingScrollbar = false;
        grid = new ItemGridWidget(x, top, w, bottom - top);
        grid.setEntries(ItemLibrary.search(""));
        grid.setOnClick(entry -> {
            onPicked.accept(entry.id());
            onClose();
        });
        addRenderableWidget(grid);

        addRenderableWidget(GlassButton.of(Component.translatable("gui.cancel"), b -> onClose())
                .bounds(x, MenuLayout.doneY(this.height), w, MenuLayout.ROW_H).build());
    }

    private boolean draggingScrollbar;

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == 0 && grid.overScrollbar(x, y)) {
            draggingScrollbar = true;
            grid.dragScrollbar(y);
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (button == 0 && draggingScrollbar) {
            grid.dragScrollbar(y);
            return true;
        }
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (button == 0 && draggingScrollbar) {
            draggingScrollbar = false;
            return true;
        }
        return super.mouseReleased(x, y, button);
    }

    // Closing
    @Override
    public void onClose() {
        ScreenNav.back();
    }

    // Rendering
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(this.font, this.title, this.width / 2, MenuLayout.TITLE_Y, 0xFFFFFFFF);
        Component tip = grid.tooltipAt(mouseX, mouseY);
        if (tip != null) {
            g.renderTooltip(this.font, tip, mouseX, mouseY);
        }
    }
}
