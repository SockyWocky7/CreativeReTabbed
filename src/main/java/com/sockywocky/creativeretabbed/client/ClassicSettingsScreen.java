package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.IntSupplier;

import com.sockywocky.creativeretabbed.Links;
import com.sockywocky.creativeretabbed.Config;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.common.ModConfigSpec;

public class ClassicSettingsScreen extends Screen {

    // Constants

    private static final String UITEXT = "neoforge.configuration.uitext.";
    private static final int ROW_W = 310;
    private static final int HALF_W = 150;
    private static final int COLUMN = 160;
    private static final int ROW_H = 25;
    private static final int SWATCH = 20;

    // State
    private final Screen parent;
    private HeaderAndFooterLayout layout;
    private OptionList list;
    private boolean builtUnlocked;
    private boolean hasNewBanners;

    // Construction
    public ClassicSettingsScreen(Screen parent, ModContainer container) {
        super(Component.translatable(UITEXT + "title", container.getModInfo().getDisplayName()));
        this.parent = parent;
    }

    // Building the widgets
    @Override
    protected void init() {
        double restoreScroll = list != null ? list.getScrollAmount() : 0;
        builtUnlocked = DevMode.isUnlocked();
        hasNewBanners = BannerNotices.total() > 0;
        layout = new HeaderAndFooterLayout(this);
        layout.addTitleHeader(this.title, this.font);
        list = layout.addToContents(new OptionList(this.minecraft, this.width, layout));

        // Category buttons
        for (SettingsCatalog.Category category : SettingsCatalog.build()) {
            list.add(Row.of(this, Button.builder(section(category.label()),
                            b -> ScreenSwoosh.drill(() -> new CategoryScreen(this, category)))
                    .width(ROW_W).build()));
        }

        // Links and tools
        MutableComponent credits = Component.translatable("creativeretabbed.colors.credits");
        if (hasNewBanners) {
            credits.append(" ").append(Component.translatable("creativeretabbed.colors.credits.new")
                    .withStyle(ChatFormatting.YELLOW));
        }
        list.add(Row.of(this));
        list.add(Row.of(this,
                Button.builder(Component.translatable("creativeretabbed.integrations.title"),
                        b -> ScreenSwoosh.drill(() -> new InfoScreen(this, InfoPane.Kind.INTEGRATIONS,
                                Component.translatable("creativeretabbed.integrations.title"))))
                        .width(HALF_W).build(),
                Button.builder(credits,
                        b -> ScreenNav.push(this, () -> new CreditsScreen())).width(HALF_W).build()));
        list.add(Row.of(this,
                Button.builder(Component.translatable("creativeretabbed.bugreport.title"),
                        b -> ScreenNav.push(this, () -> new BugReportScreen())).width(HALF_W).build(),
                Button.builder(Component.translatable("creativeretabbed.colors.credits.clearCache"),
                        b -> RemoteCache.clearAllReporting()).width(HALF_W).build()));
        list.add(Row.of(this,
                Button.builder(Component.translatable("creativeretabbed.tour.replay"),
                                b -> AllSettingsScreen.replayTours())
                        .tooltip(Tooltip.create(Component.translatable("creativeretabbed.tour.replay.tooltip")))
                        .width(HALF_W).build()));
        list.add(Row.of(this,
                Button.builder(Component.translatable("creativeretabbed.settings.discord"),
                        ConfirmLinkScreen.confirmLink(this, Links.DISCORD)).width(HALF_W).build(),
                Button.builder(Component.translatable("creativeretabbed.settings.github"),
                        ConfirmLinkScreen.confirmLink(this, Links.GITHUB)).width(HALF_W).build()));
        // Folder and update rows
        Button folder = Button.builder(Component.translatable("creativeretabbed.settings.openFolder"),
                b -> Util.getPlatform().openPath(FMLPaths.CONFIGDIR.get())).width(HALF_W).build();
        if (UpdateCheck.available()) {
            list.add(Row.of(this, folder, Button.builder(
                            Component.translatable("creativeretabbed.settings.update")
                                    .withStyle(ChatFormatting.GREEN),
                            ConfirmLinkScreen.confirmLink(this, UpdateCheck.pageUrl()))
                    .tooltip(Tooltip.create(Component.translatable("creativeretabbed.settings.update.tooltip",
                            UpdateCheck.latestVersion())))
                    .width(HALF_W).build()));
        } else {
            list.add(Row.of(this, folder));
        }

        layout.addToFooter(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).width(200).build());
        layout.visitWidgets(this::addRenderableWidget);
        repositionElements();
        list.setScrollAmount(restoreScroll);
    }

    @Override
    public void tick() {
        super.tick();
        if (hasNewBanners != (BannerNotices.total() > 0)) rebuildWidgets();
    }

    // Layout
    @Override
    protected void repositionElements() {
        if (builtUnlocked != DevMode.isUnlocked()) {
            rebuildWidgets();
            return;
        }
        layout.arrangeElements();
        if (list != null) {
            list.updateSize(this.width, layout);
        }
    }

    // Closing
    @Override
    public void onClose() {
        Config.save();
        ScreenSwoosh.push(() -> parent);
    }

    // Helpers
    private static Component section(Component label) {
        return Component.translatable(UITEXT + "section", label);
    }

    private static Component tooltip(SettingsCatalog.Option option) {
        MutableComponent text = Component.empty().append(option.title().copy().withStyle(ChatFormatting.BOLD));
        if (!option.description().getString().isBlank()) {
            text.append("\n\n").append(option.description());
        }
        ModConfigSpec.Range<?> range = option.spec().getRange();
        if (range != null) {
            text.append("\n\n").append(Component.translatable(UITEXT + "rangetooltip", range.toString())
                    .withStyle(ChatFormatting.GRAY));
        }
        return text;
    }

    // Category options screen
    static final class CategoryScreen extends Screen {

        // State
        private final Screen parent;
        private final SettingsCatalog.Category category;
        private HeaderAndFooterLayout layout;
        private final Map<ModConfigSpec.ConfigValue<?>, Object> openedWith = new IdentityHashMap<>();
        private final List<EditBox> boxes = new ArrayList<>();
        private OptionList list;
        private Button undoButton;
        private Button resetButton;

        // Construction
        CategoryScreen(Screen parent, SettingsCatalog.Category category) {
            super(Component.translatable(UITEXT + "breadcrumb.order", parent.getTitle(),
                    ConfigurationScreen.CRUMB_SEPARATOR, category.label()));
            this.parent = parent;
            this.category = category;
            for (SettingsCatalog.Option option : options()) {
                openedWith.put(option.value(), option.current());
            }
        }

        // Option access
        private List<SettingsCatalog.Option> options() {
            List<SettingsCatalog.Option> out = new ArrayList<>();
            for (SettingsCatalog.Group group : category.groups()) {
                out.addAll(group.options());
            }
            return out;
        }

        // Building the widgets
        @Override
        protected void init() {
            double restoreScroll = list != null ? list.getScrollAmount() : 0;
            boxes.clear();
            layout = new HeaderAndFooterLayout(this);
            layout.addTitleHeader(this.title, this.font);
            list = layout.addToContents(new OptionList(this.minecraft, this.width, layout));

            // Group headers and options
            boolean headed = category.groups().size() > 1;
            for (SettingsCatalog.Group group : category.groups()) {
                if (headed) {
                    list.add(Row.of(this, new StringWidget(ROW_W, Button.DEFAULT_HEIGHT,
                            group.title().copy().withStyle(ChatFormatting.UNDERLINE), this.font).alignLeft()));
                }
                for (SettingsCatalog.Option option : group.options()) {
                    addOption(option);
                }
            }

            // Footer buttons
            undoButton = Button.builder(Component.translatable(UITEXT + "undo"), b -> undo())
                    .tooltip(Tooltip.create(Component.translatable(UITEXT + "undo.tooltip")))
                    .width(Button.SMALL_WIDTH).build();
            resetButton = Button.builder(Component.translatable(UITEXT + "reset"), b -> reset())
                    .tooltip(Tooltip.create(Component.translatable(UITEXT + "reset.tooltip")))
                    .width(Button.SMALL_WIDTH).build();
            LinearLayout footer = layout.addToFooter(LinearLayout.horizontal().spacing(8));
            footer.addChild(undoButton);
            footer.addChild(resetButton);
            footer.addChild(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                    .width(Button.SMALL_WIDTH).build());
            layout.visitWidgets(this::addRenderableWidget);
            repositionElements();
            list.setScrollAmount(restoreScroll);
        }

        // Option rows
        private void addOption(SettingsCatalog.Option option) {
            Tooltip tip = Tooltip.create(tooltip(option));
            StringWidget label = new StringWidget(HALF_W, Button.DEFAULT_HEIGHT, option.title(), this.font).alignLeft();
            label.setTooltip(tip);
            switch (option.kind()) {
                case TOGGLE -> list.add(Row.of(this, label, CycleButton.onOffBuilder(Boolean.TRUE.equals(option.current()))
                        .displayOnlyValue()
                        .withTooltip(value -> tip)
                        .create(0, 0, HALF_W, Button.DEFAULT_HEIGHT, option.title(),
                                (button, value) -> SettingsCatalog.apply(option, value))));
                case CHOICE -> {
                    Enum<?>[] values = SettingsCatalog.choices(option);
                    Object current = option.current();
                    Enum<?> initial = current instanceof Enum<?> value ? value : values.length > 0 ? values[0] : null;
                    if (initial == null) {
                        list.add(Row.of(this, label));
                        return;
                    }
                    list.add(Row.of(this, label, CycleButton.<Enum<?>>builder(
                                    value -> Component.literal(SettingsCatalog.choiceLabel(value)))
                            .withValues(Arrays.asList(values))
                            .withInitialValue(initial)
                            .displayOnlyValue()
                            .withTooltip(value -> tip)
                            .create(0, 0, HALF_W, Button.DEFAULT_HEIGHT, option.title(),
                                    (button, value) -> SettingsCatalog.apply(option, value))));
                }
                case SLIDER -> {
                    OptionSlider slider = new OptionSlider(option);
                    slider.setTooltip(tip);
                    list.add(Row.of(this, label, slider));
                }
                case NUMBER, TEXT -> list.add(Row.of(this, label, box(option, HALF_W, tip)));
                case COLOR -> {
                    EditBox box = box(option, HALF_W - SWATCH - 4, tip);
                    list.add(new Row(this, List.of(label, box, new Swatch(() -> {
                        Object parsed = SettingsCatalog.parse(option, box.getValue());
                        Object shown = parsed != null ? parsed : option.current();
                        return shown instanceof Integer argb ? argb : 0;
                    })), new int[] { 0, COLUMN, COLUMN + HALF_W - SWATCH }));
                }
                case LIST -> list.add(Row.of(this, label, Button.builder(
                                Component.translatable(UITEXT + "section",
                                        Component.translatable(UITEXT + "sectiontext")),
                                b -> ScreenNav.push(this, () -> new SettingsListScreen(option)))
                        .tooltip(tip).width(HALF_W).build()));
            }
        }

        // Text fields
        private EditBox box(SettingsCatalog.Option option, int width, Tooltip tip) {
            EditBox box = new EditBox(this.font, width, Button.DEFAULT_HEIGHT, option.title()) {
                @Override
                public void setFocused(boolean focused) {
                    super.setFocused(focused);
                    if (!focused && SettingsCatalog.parse(option, getValue()) == null) {
                        Feedback.error(SettingsCatalog.invalidValue(option));
                        setValue(SettingsCatalog.display(option));
                    }
                }
            };
            box.setMaxLength(256);
            box.setValue(SettingsCatalog.display(option));
            box.setTooltip(tip);
            box.setResponder(text -> {
                Object parsed = SettingsCatalog.parse(option, text);
                if (parsed != null) {
                    if (!Objects.equals(parsed, option.current())) {
                        SettingsCatalog.stage(option, parsed);
                    }
                    box.setTextColor(EditBox.DEFAULT_TEXT_COLOR);
                    box.setTooltip(tip);
                } else {
                    box.setTooltip(Tooltip.create(SettingsCatalog.invalidValue(option)));
                    box.setTextColor(0xFFFF5555);
                }
            });
            boxes.add(box);
            return box;
        }

        // Undo and reset
        private void undo() {
            for (SettingsCatalog.Option option : options()) {
                Object original = openedWith.get(option.value());
                if (!Objects.equals(option.current(), original)) {
                    SettingsCatalog.stage(option, original);
                }
            }
            Config.save();
            rebuildWidgets();
        }

        private void reset() {
            for (SettingsCatalog.Option option : options()) {
                if (!option.isDefault()) {
                    SettingsCatalog.stage(option, option.spec().correct(null));
                }
            }
            Config.save();
            rebuildWidgets();
        }

        // Button state
        private boolean changed() {
            for (SettingsCatalog.Option option : options()) {
                if (!Objects.equals(option.current(), openedWith.get(option.value()))) {
                    return true;
                }
            }
            return false;
        }

        private boolean anyNonDefault() {
            for (SettingsCatalog.Option option : options()) {
                if (!option.isDefault()) {
                    return true;
                }
            }
            return false;
        }

        // Rendering
        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            if (undoButton != null) {
                undoButton.active = changed();
            }
            if (resetButton != null) {
                resetButton.active = anyNonDefault();
            }
            super.render(g, mouseX, mouseY, partialTick);
        }

        // Layout
        @Override
        protected void repositionElements() {
            layout.arrangeElements();
            if (list != null) {
                list.updateSize(this.width, layout);
            }
        }

        // Closing
        @Override
        public void onClose() {
            for (EditBox box : boxes) {
                if (box.isFocused()) box.setFocused(false);
            }
            Config.save();
            if (menuContentChanged()) {
                Presets.applyLive();
            }
            ScreenSwoosh.surface(() -> parent);
        }

        // Change check
        private boolean menuContentChanged() {
            for (Map.Entry<ModConfigSpec.ConfigValue<?>, Object> entry : openedWith.entrySet()) {
                if (SettingsCatalog.affectsMenu(entry.getKey())
                        && !Objects.equals(entry.getKey().get(), entry.getValue())) {
                    return true;
                }
            }
            return false;
        }
    }

    // Info pages screen
    static final class InfoScreen extends Screen {

        // State
        private final Screen parent;
        private final InfoPane.Kind kind;
        private final InfoPane pane = new InfoPane(this);
        private HeaderAndFooterLayout layout;

        // Construction
        InfoScreen(Screen parent, InfoPane.Kind kind, Component title) {
            super(title);
            this.parent = parent;
            this.kind = kind;
        }

        // Building the widgets
        @Override
        protected void init() {
            layout = new HeaderAndFooterLayout(this);
            layout.addTitleHeader(this.title, this.font);
            layout.addToFooter(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).width(200).build());
            layout.visitWidgets(this::addRenderableWidget);
            repositionElements();
        }

        // Layout
        @Override
        protected void repositionElements() {
            layout.arrangeElements();
            int width = Math.min(ROW_W + 40, this.width - 20);
            pane.setBounds((this.width - width) / 2, layout.getHeaderHeight(), width, layout.getContentHeight());
            pane.build(kind, this.font);
        }

        // Rendering
        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            super.render(g, mouseX, mouseY, partialTick);
            pane.render(g, this.font, mouseX, mouseY);
            Component tip = pane.hoverTip();
            if (tip != null) {
                g.renderTooltip(this.font, this.font.split(tip, 200), mouseX, mouseY);
            }
        }

        // Input
        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (super.mouseClicked(mouseX, mouseY, button)) {
                return true;
            }
            return button == 0 && pane.mouseClicked(mouseX, mouseY);
        }

        @Override
        public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
            return pane.mouseDragged(mouseY) || super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }

        @Override
        public boolean mouseReleased(double mouseX, double mouseY, int button) {
            pane.mouseReleased();
            return super.mouseReleased(mouseX, mouseY, button);
        }

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
            return pane.mouseScrolled(mouseX, mouseY, scrollY)
                    || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }

        // Closing
        @Override
        public void onClose() {
            ScreenSwoosh.surface(() -> parent);
        }
    }

    // Scrollable option list
    private static final class OptionList extends ContainerObjectSelectionList<Row> {
        // State
        private final ListGlide glide = new ListGlide();

        // Construction
        OptionList(Minecraft minecraft, int width, HeaderAndFooterLayout layout) {
            super(minecraft, width, layout.getContentHeight(), layout.getHeaderHeight(), ROW_H);
            this.centerListVertically = false;
        }

        // Adding rows
        void add(Row row) {
            addEntry(row);
        }

        // Scrolling and dragging
        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
            glide.beginScroll(this);
            boolean handled = super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
            glide.endScroll(this);
            return handled;
        }

        @Override
        public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
            glide.beginScroll(this);
            boolean handled = super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
            glide.endScroll(this);
            return handled;
        }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            glide.beforeRender(this);
            super.renderWidget(g, mouseX, mouseY, partialTick);
        }

        // Layout
        @Override
        public int getRowWidth() {
            return ROW_W;
        }
    }

    private static final class Row extends ContainerObjectSelectionList.Entry<Row> {

        // State
        private final Screen screen;
        private final List<AbstractWidget> widgets;
        private final int[] offsets;

        // Construction
        Row(Screen screen, List<AbstractWidget> widgets, int[] offsets) {
            this.screen = screen;
            this.widgets = RowChildren.of(widgets.toArray(new AbstractWidget[0]));
            this.offsets = offsets;
        }

        // Factory
        static Row of(Screen screen, AbstractWidget... widgets) {
            int[] offsets = new int[widgets.length];
            for (int i = 0; i < widgets.length; i++) {
                offsets[i] = i * COLUMN;
            }
            return new Row(screen, Arrays.asList(widgets), offsets);
        }

        // Rendering
        @Override
        public void render(GuiGraphics g, int index, int top, int left, int width, int height, int mouseX,
                int mouseY, boolean hovering, float partialTick) {
            int x = screen.width / 2 - ROW_W / 2;
            for (int i = 0; i < widgets.size(); i++) {
                AbstractWidget widget = widgets.get(i);
                widget.setPosition(x + offsets[i], top);
                widget.render(g, mouseX, mouseY, partialTick);
            }
        }

        // Focus and narration
        @Override
        public List<? extends GuiEventListener> children() {
            return widgets;
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return widgets;
        }
    }

    private static final class OptionSlider extends AbstractSliderButton {

        private final SettingsCatalog.Option option;

        // Construction
        OptionSlider(SettingsCatalog.Option option) {
            super(0, 0, HALF_W, Button.DEFAULT_HEIGHT, Component.empty(), SettingsCatalog.sliderFraction(option));
            this.option = option;
            updateMessage();
        }

        // Value text
        @Override
        protected void updateMessage() {
            setMessage(Component.literal(SettingsCatalog.display(option)));
        }

        // Applying values
        @Override
        protected void applyValue() {
            Object value = SettingsCatalog.sliderValue(option, this.value);
            if (value != null && !Objects.equals(value, option.current())) {
                SettingsCatalog.stage(option, value);
            }
        }

        // Release
        @Override
        public void onRelease(double mouseX, double mouseY) {
            super.onRelease(mouseX, mouseY);
            Config.save();
        }
    }

    // Color preview swatch
    private static final class Swatch extends AbstractWidget {

        private final IntSupplier color;

        // Construction
        Swatch(IntSupplier color) {
            super(0, 0, SWATCH, Button.DEFAULT_HEIGHT, Component.empty());
            this.color = color;
            this.active = false;
        }

        // Rendering
        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX();
            int y = getY();
            g.fill(x, y, x + SWATCH, y + getHeight(), 0xFFA0A0A0);
            g.fill(x + 1, y + 1, x + SWATCH - 1, y + getHeight() - 1, 0xFF000000);
            g.fill(x + 2, y + 2, x + SWATCH - 2, y + getHeight() - 2, 0xFF000000 | (color.getAsInt() & 0x00FFFFFF));
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
        }
    }
}
