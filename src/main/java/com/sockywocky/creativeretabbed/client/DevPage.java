package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.ReTabbed;
import com.sockywocky.creativeretabbed.SectionCatalog;
import com.sockywocky.creativeretabbed.TabLayoutStore;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class DevPage {

    enum Kind { TOGGLE, CHOICE, ACTION }

    static final class Item {
        final String key;
        final String label;
        final Kind kind;
        private BooleanSupplier on = () -> false;
        private boolean normal;
        private Consumer<Boolean> set = value -> {};
        private Runnable run = () -> {};
        private Supplier<List<String>> choices = List::of;
        private Supplier<String> picked = () -> "";
        private Consumer<String> pick = value -> {};
        private Supplier<String> blocked = () -> null;

        private Item(String label, Kind kind) {
            this.key = "dev." + label;
            this.label = label;
            this.kind = kind;
        }

        private Item needs(Supplier<String> reason) {
            this.blocked = reason;
            return this;
        }

        String blocked() {
            return blocked.get();
        }

        boolean on() {
            return on.getAsBoolean();
        }

        List<String> choices() {
            return choices.get();
        }

        String picked() {
            return picked.get();
        }

        void pick(String value) {
            pick.accept(value);
        }

        boolean isDefault() {
            return switch (kind) {
                case TOGGLE -> on() == normal;
                case CHOICE -> picked().equals(choices().get(0));
                case ACTION -> true;
            };
        }

        void reset() {
            if (isDefault()) {
                return;
            }
            if (kind == Kind.TOGGLE) {
                set.accept(normal);
            } else {
                pick(choices().get(0));
            }
        }

        void press() {
            if (kind == Kind.TOGGLE) {
                set.accept(!on());
            } else {
                run.run();
            }
        }
    }

    record Group(String title, List<Item> items) {

        List<Item> matching(String needle) {
            if (title.toLowerCase(Locale.ROOT).contains(needle)) {
                return items;
            }
            return items.stream().filter(item -> item.label.toLowerCase(Locale.ROOT).contains(needle)).toList();
        }
    }

    // Constants
    private static final long LOADING_HOLD_MS = 5000;
    private static final String NEEDS_WORLD = "Needs a creative world";
    private static final ResourceLocation STALE_ID = ResourceLocation.fromNamespaceAndPath("crt_removed_mod", "old_section");

    // State
    private static int emptyLine;

    // Construction
    private DevPage() {}

    private static Item toggle(String label, BooleanSupplier on, Consumer<Boolean> set) {
        Item item = new Item(label, Kind.TOGGLE);
        item.on = on;
        item.set = set;
        return item;
    }

    private static Item toggle(String label, ModConfigSpec.BooleanValue value) {
        Item item = toggle(label, value::get, on -> {
            value.set(on);
            Config.save();
        });
        item.normal = value.getDefault();
        return item;
    }

    private static Item action(String label, Runnable run) {
        Item item = new Item(label, Kind.ACTION);
        item.run = run;
        return item;
    }

    private static Item choice(String label, Supplier<List<String>> choices, Supplier<String> picked,
            Consumer<String> pick) {
        Item item = new Item(label, Kind.CHOICE);
        item.choices = choices;
        item.picked = picked;
        item.pick = pick;
        return item;
    }

    static List<Group> build(AllSettingsScreen screen, MenuPopup popup, ModContainer mod) {
        List<Group> groups = new ArrayList<>();
        groups.add(new Group("Switches", switches()));
        groups.add(new Group("Popups & Messages", popups(popup)));
        groups.add(new Group("Demos", tours(screen, mod)));
        groups.add(new Group("Creative Menu Hints", hints()));
        groups.add(new Group("Scenarios", scenarios(screen, mod)));
        groups.add(selectedBanner());
        groups.add(new Group("Screens", screens(screen)));
        groups.add(new Group("Maintenance", maintenance()));
        return groups;
    }

    private static List<Item> switches() {
        return List.of(
                toggle("Local Testing", Config.DEV_LOCAL_TESTING),
                toggle("Simulate Offline", RemoteFetch::offline, RemoteFetch::setOffline),
                fakeUpdate(),
                toggle("Mark All Banners New", BannerNotices::testing, on -> BannerNotices.toggleTest()),
                toggle("Unrestricted Banner Pools", Config.DEV_ALL_BANNER_POOLS),
                toggle("No Free Tab Slots", () -> TabLayoutStore.pretendFull, on -> TabLayoutStore.pretendFull = on),
                toggle("Real Cache Cooldown", () -> ClearCacheCooldown.enforced, on -> ClearCacheCooldown.enforced = on),
                toggle("Banner Draw Log", Config.BANNER_DRAW_DIAGNOSTICS),
                toggle("Text Editor", Config.DEV_TEXT_EDITOR),
                toggle("Text Outlines", TextEditorOverlay::showingBoxes, on -> TextEditorOverlay.toggleBoxes())
                        .needs(() -> TextEditorOverlay.enabled() ? null : "Turn on Text Editor first"));
    }

    private static Item fakeUpdate() {
        Item item = toggle("Fake Update", Config.DEV_FAKE_UPDATE);
        Consumer<Boolean> set = item.set;
        item.set = on -> {
            if (on) {
                Config.setUpdateHidden("");
            }
            set.accept(on);
        };
        return item;
    }

    private static List<Item> popups(MenuPopup popup) {
        return List.of(
                action("Thank-You", () -> popup.test("", MenuPopup.Kind.WELCOME)),
                action("Update", () -> popup.test(UpdateCheck.sampleNotes(3), MenuPopup.Kind.UPDATE)),
                action("Update, Long Notes", () -> popup.test(UpdateCheck.sampleNotes(40), MenuPopup.Kind.UPDATE)),
                action("Update, No Notes", () -> popup.test("", MenuPopup.Kind.UPDATE)),
                action("Update, Then Thank-You", () -> popup.test(UpdateCheck.sampleNotes(3),
                        MenuPopup.Kind.UPDATE, MenuPopup.Kind.WELCOME)),
                action("Clear Cache Warning", () -> popup.test("", MenuPopup.Kind.CLEAR_CACHE)),
                action("Success Message", () -> Feedback.applied(Component.literal("Saved"))),
                action("Error Message", () -> Feedback.error(Component.literal("Something went wrong"))),
                action("Long Message", () -> Feedback.error(Component.literal(
                        "This message is far longer than any real one, to see what happens at the edges of the screen"))));
    }

    private static List<Item> tours(Screen screen, ModContainer mod) {
        SectionCatalog.Entry section = anySection();
        return List.of(
                tour("Main Menu", Config.Tour.MENU,
                        () -> ScreenSwoosh.drill(() -> new SectionColorsScreen(screen, mod))),
                tour("Add Section", Config.Tour.ADD_SECTION, () -> ScreenSwoosh.drill(
                        () -> new SectionColorsScreen(screen, mod).testPane(new AddSectionScreen()))),
                tour("Tab Studio", Config.Tour.STUDIO, () -> ScreenSwoosh.drill(() -> new TabStudioScreen(screen))),
                tour("Tab Editor", Config.Tour.EDITOR, () -> ScreenNav.push(screen, DevPage::tabEditor)),
                tour("Tab Arranger", Config.Tour.ARRANGER, () -> ScreenNav.push(screen, TabArrangerScreen::new)),
                bannerTour(screen, mod, section, "Banner Editor", Config.Tour.BANNER, LayerDraft.Fill.SOLID),
                bannerTour(screen, mod, section, "Banner Images", Config.Tour.BANNER_IMAGE, LayerDraft.Fill.IMAGE),
                bannerTour(screen, mod, section, "Banner Colors", Config.Tour.BANNER_COLOR, LayerDraft.Fill.SOLID));
    }

    private static Item tour(String label, Config.Tour tour, Runnable open) {
        return action(label, () -> {
            MenuTour.test(tour);
            open.run();
        });
    }

    private static Item bannerTour(Screen screen, ModContainer mod, SectionCatalog.Entry section, String label,
            Config.Tour tour, LayerDraft.Fill fill) {
        return tour(label, tour, () -> ScreenNav.push(screen,
                () -> new SectionColorsScreen(screen, mod).testEditor(section, fill)))
                .needs(() -> section == null ? "No sections to edit" : null);
    }

    private static List<Item> hints() {
        return List.of(
                hint("Tab Hint", CreativeHint.Kind.EDIT_TAB),
                hint("Sections Hint", CreativeHint.Kind.EDIT_SECTIONS),
                hint("Combine Notice", CreativeHint.Kind.REVIEW_AUTO),
                toggle("Keep Hints Open", CreativeHint::pinned, CreativeHint::pin),
                action("Reset Seen Hints", () -> {
                    CreativeHint.replay();
                    Config.setAutoNoticeShows(0);
                    Feedback.info(Component.literal("Hints reset"));
                }));
    }

    private static Item hint(String label, CreativeHint.Kind kind) {
        return action(label, () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(new CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(),
                    mc.options.operatorItemsTab().get()));
            CreativeHint.preview(kind);
        }).needs(DevPage::worldNeeded);
    }

    private static List<Item> scenarios(Screen screen, ModContainer mod) {
        return List.of(
                action("First Launch", () -> {
                    Config.batch(() -> {
                        Config.setWelcomeSeen(false);
                        Config.setUpdateSeen("");
                        Config.setUpdateHidden("");
                        Config.setAutoNoticeShows(0);
                        CreativeHint.replay();
                        MenuTour.replayAll();
                    });
                    ScreenSwoosh.drill(() -> new SectionColorsScreen(screen, mod));
                }),
                action("Empty Main Menu", () -> ScreenSwoosh.drill(
                        () -> new SectionColorsScreen(screen, mod).testEmpty(emptyLine++))),
                action("Main Menu Loading", () -> ScreenSwoosh.drill(
                        () -> new SectionColorsScreen(screen, mod).testLoading(LOADING_HOLD_MS))),
                action("Tab Studio Loading", () -> ScreenSwoosh.drill(
                        () -> new TabStudioScreen(screen).testLoading(LOADING_HOLD_MS))),
                action("Loading Ring", LoadingSpinner::preview),
                action("Stale Section", () -> {
                    Config.setSectionName(STALE_ID, "Old Section");
                    ScreenSwoosh.drill(() -> new SectionColorsScreen(screen, mod));
                }),
                action("Spill Icons", () -> ScreenNav.push(screen, () -> tabEditor().testSpill(false))),
                action("Snap Divider", () -> ScreenNav.push(screen, () -> tabEditor().testSpill(true))),
                action("Easter Egg Hint", () -> {
                    Config.setEasterEggMenu(Config.EasterEggMenu.NEW);
                    ScreenNav.push(screen, DevPage::tabEditor);
                }),
                action("Reset Easter Eggs", () -> {
                    Config.setEasterEggs(true);
                    Config.setEasterEggMenu(Config.EasterEggMenu.HIDDEN);
                    Feedback.info(Component.literal("Easter eggs reset"));
                }),
                action("Organize Failed Chat", () -> {
                    Minecraft.getInstance().player.displayClientMessage(
                            Component.translatable("creativeretabbed.organize.failed").withStyle(ChatFormatting.RED),
                            false);
                    Feedback.info(Component.literal("Sent to chat"));
                }).needs(() -> Minecraft.getInstance().player == null ? "Needs a world" : null));
    }

    private static Group selectedBanner() {
        SectionCatalog.Entry entry = SectionColorsScreen.lastSelected();
        Supplier<String> selected = () -> entry == null ? "Select a section in the main menu first" : null;
        return new Group(entry == null ? "Selected Banner" : "Selected Banner: " + entry.name().getString(), List.of(
                action("Screenshot Banner", () -> SectionColorsScreen.screenshot(entry, false)).needs(selected),
                action("Screenshot Text", () -> SectionColorsScreen.screenshot(entry, true)).needs(selected),
                action("Copy Style", () -> ColorPickerScreen.copyStyleFrom(entry.id())).needs(selected),
                action("Paste Style", () -> ColorPickerScreen.pasteStyleOnto(entry.id())).needs(() -> {
                    if (entry == null) {
                        return selected.get();
                    }
                    if (!ColorPickerScreen.styleEditable(entry.id())) {
                        return "This section has no style of its own";
                    }
                    return ColorPickerScreen.hasCopiedStyle() ? null : "Copy a style first";
                })));
    }

    private static List<Item> screens(Screen screen) {
        return List.of(
                action("Assign Banners", () -> ScreenNav.push(screen, BannerAssignmentScreen::new)),
                action("Old Credits", () -> ScreenNav.push(screen, CreditsScreen::new)),
                action("Old Text Credits", () -> ScreenNav.push(screen, TextBannerCreditsScreen::new)),
                action("Dev Code", () -> ScreenNav.push(screen, DevCodeScreen::new)));
    }

    private static List<Item> maintenance() {
        return List.of(
                action("Reload Local Files", DevPage::reloadLocal)
                        .needs(() -> RemoteBanners.isLocalTesting() ? null : "Turn on Local Testing first"),
                action("Fetch Online Files", () -> {
                    RemoteCache.syncAll();
                    UpdateCheck.recheck();
                    Feedback.info(Component.literal("Fetching"));
                }),
                action("Rebuild Tabs", DevPage::rebuildTabs),
                action("Rebuild Icons", () -> {
                    IconAtlas.invalidate();
                    Feedback.info(Component.literal("Icons cleared"));
                }),
                action("Copy Diagnostics", Diagnostics::copyToClipboard),
                action("Lock Dev Mode", DevMode::lock));
    }

    private static void reloadLocal() {
        RemoteBanners.refreshLocal();
        RemoteBannerPools.refreshLocal();
        RemoteBoxTextures.refreshLocal();
        BannerTextures.invalidateRemoteCache();
        BoxTextures.invalidateRemoteCache();
        Feedback.info(Component.literal("Local files reloaded"));
    }

    private static void rebuildTabs() {
        long start = Util.getMillis();
        boolean done = ReTabbed.organize(ClientRegistries.displayParams());
        long took = Util.getMillis() - start;
        Feedback.status(Component.literal((done ? "Tabs rebuilt in " : "Rebuild failed after ") + took + " ms"), done);
    }

    // Shared targets
    private static String worldNeeded() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.gameMode != null && mc.gameMode.hasInfiniteItems() ? null : NEEDS_WORLD;
    }

    private static TabEditorScreen tabEditor() {
        return new TabEditorScreen(CreativeModeTabs.BUILDING_BLOCKS.location());
    }

    private static SectionCatalog.Entry anySection() {
        SectionCatalog.Entry selected = SectionColorsScreen.lastSelected();
        if (selected != null && ColorPickerScreen.styleEditable(selected.id())) {
            return selected;
        }
        for (SectionCatalog.Entry entry : SectionCatalog.colorables()) {
            if (!entry.parent() && ColorPickerScreen.styleEditable(entry.id())) {
                return entry;
            }
        }
        return null;
    }

    // Opening from the hotkey
    public static boolean open(Screen from) {
        if (!DevMode.isUnlocked() || ScreenSwoosh.busy()
                || !(from == null || from instanceof CreativeModeInventoryScreen || DevMode.acceptsGesture(from))) {
            return false;
        }
        if (from instanceof TextEditScreen || from instanceof DevCodeScreen) {
            return false;
        }
        if (from instanceof AllSettingsScreen settings) {
            settings.showDevPage();
            return true;
        }
        ModList.get().getModContainerById(ReTabbed.MODID).ifPresent(mod -> ScreenSwoosh.drill(
                () -> new AllSettingsScreen(from, mod).follow(SettingsCatalog.DEV_SECTION)));
        return true;
    }

    static void clearSession() {
        RemoteFetch.setOffline(false);
        TabLayoutStore.pretendFull = false;
        ClearCacheCooldown.enforced = false;
        CreativeHint.pin(false);
        MenuTour.test(null);
        if (BannerNotices.testing()) {
            BannerNotices.toggleTest();
        }
    }
}
