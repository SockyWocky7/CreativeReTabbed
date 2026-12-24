package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.ReTabbed;
import com.sockywocky.creativeretabbed.TabSearchIndex;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;

public final class ItemLibrary {

    // Value types
    public record Entry(String id, String modId, String name, String lowerName, ItemStack stack) {}

    public record Group(String modId, String displayName, List<Entry> entries) {}

    // Cached state
    private static List<Entry> all;
    private static Map<String, Entry> byId;
    private static List<String> modIds;
    private static List<Entry> creative;
    private static long creativeRevision;
    private static Language language;
    private static boolean creativeGrouped;
    private static final Map<String, String> modNames = new HashMap<>();
    private static String lastQuery = "";
    private static List<Entry> lastResult;

    // Construction
    private ItemLibrary() {}

    // Lookups
    public static synchronized List<Entry> all() {
        checkLanguage();
        if (all == null) {
            build();
        }
        return all;
    }

    public static synchronized Entry byId(String id) {
        checkLanguage();
        if (all == null) {
            build();
        }
        return byId.get(id);
    }

    public static ItemStack stackOf(String id) {
        Entry entry = byId(id);
        return entry == null ? ItemStack.EMPTY : entry.stack();
    }

    public static synchronized List<String> modIds() {
        checkLanguage();
        if (modIds == null) {
            TreeSet<String> ids = new TreeSet<>();
            for (Entry entry : all()) {
                ids.add(entry.modId());
            }
            modIds = List.copyOf(ids);
        }
        return modIds;
    }

    // Cache reset
    public static synchronized void invalidate() {
        all = null;
        byId = null;
        modIds = null;
        creative = null;
        language = null;
        modNames.clear();
        lastQuery = "";
        lastResult = null;
    }

    // Building the full item list
    private static void checkLanguage() {
        if (language != null && language != Language.getInstance()) {
            invalidate();
        }
    }

    private static void build() {
        language = Language.getInstance();
        List<Entry> out = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (item == Items.AIR) {
                continue;
            }
            ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
            if (key == null) {
                continue;
            }
            ItemStack stack = new ItemStack(item);
            String name;
            try {
                name = stack.getHoverName().getString();
            } catch (Throwable t) {
                name = key.getPath();
            }
            out.add(new Entry(key.toString(), key.getNamespace(), name,
                    name.toLowerCase(Locale.ROOT), stack));
            LoadingWork.pulse();
        }
        out.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
        all = List.copyOf(out);
        Map<String, Entry> index = new HashMap<>(out.size() * 2);
        for (Entry entry : out) {
            index.put(entry.id(), entry);
        }
        byId = index;
    }

    // Creative tab items
    public static synchronized List<Entry> obtainable() {
        checkLanguage();
        long revision = TabSearchIndex.revision();
        boolean grouped = Config.libraryGroupByMod();
        if (creative == null || revision != creativeRevision || grouped != creativeGrouped) {
            creativeRevision = revision;
            creativeGrouped = grouped;
            lastQuery = "";
            lastResult = null;
            Set<Item> items = creativeItems();
            List<Entry> out = new ArrayList<>(items.size());
            if (grouped) {
                Map<String, List<Entry>> byMod = new LinkedHashMap<>();
                byMod.put("minecraft", new ArrayList<>());
                for (Item item : items) {
                    Entry entry = entryOf(item);
                    if (entry != null) {
                        byMod.computeIfAbsent(entry.modId(), k -> new ArrayList<>()).add(entry);
                    }
                }
                for (List<Entry> group : byMod.values()) {
                    out.addAll(group);
                }
            } else {
                for (Entry entry : all()) {
                    if (items.contains(entry.stack().getItem())) {
                        out.add(entry);
                    }
                }
            }
            creative = List.copyOf(out);
            ReTabbed.LOGGER.debug("[CRT] item library: {} of {} registered items are in a creative tab",
                    creative.size(), all().size());
        }
        return creative;
    }

    private static Entry entryOf(Item item) {
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
        return key == null ? null : byId(key.toString());
    }

    // Grouping by mod
    public static List<Group> grouped(List<Entry> entries) {
        List<Group> out = new ArrayList<>();
        String current = null;
        List<Entry> run = null;
        for (Entry entry : entries) {
            if (!entry.modId().equals(current)) {
                if (run != null) {
                    out.add(new Group(current, modName(current), List.copyOf(run)));
                }
                current = entry.modId();
                run = new ArrayList<>();
            }
            run.add(entry);
        }
        if (run != null) {
            out.add(new Group(current, modName(current), List.copyOf(run)));
        }
        return out;
    }

    public static synchronized String modName(String modId) {
        return modNames.computeIfAbsent(modId, id -> {
            if ("minecraft".equals(id)) {
                return "Minecraft";
            }
            try {
                return ModList.get().getModContainerById(id)
                        .map(c -> c.getModInfo().getDisplayName())
                        .orElse(id);
            } catch (Throwable t) {
                return id;
            }
        });
    }

    private static Set<Item> creativeItems() {
        Set<Item> out = new LinkedHashSet<>();
        for (CreativeModeTab tab : CreativeModeTabs.allTabs()) {
            if (tab.getType() != CreativeModeTab.Type.CATEGORY) {
                continue;
            }
            try {
                for (ItemStack stack : tab.getDisplayItems()) {
                    out.add(stack.getItem());
                }
            } catch (Throwable ignored) {
            }
        }
        out.remove(Items.AIR);
        return out;
    }

    // Search
    public static synchronized List<Entry> search(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            lastQuery = "";
            lastResult = obtainable();
            return lastResult;
        }
        char mode = q.charAt(0) == '@' || q.charAt(0) == '#' ? q.charAt(0) : ' ';
        String needle = mode == ' ' ? q : q.substring(1).trim();
        List<Entry> base = obtainable();
        if (lastResult != null && lastQuery.equals(q)) {
            return lastResult;
        }
        List<Entry> source = narrowableFrom(q, mode, base);
        List<Entry> out = new ArrayList<>();
        for (Entry entry : source) {
            boolean hit = switch (mode) {
                case '@' -> entry.modId().contains(needle);
                case '#' -> hasTagContaining(entry, needle);
                default -> entry.lowerName().contains(needle) || entry.id().contains(needle);
            };
            if (hit) {
                out.add(entry);
            }
        }
        lastQuery = q;
        lastResult = List.copyOf(out);
        return lastResult;
    }

    private static List<Entry> narrowableFrom(String q, char mode, List<Entry> base) {
        if (lastResult != null && !lastQuery.isEmpty()
                && modeOf(lastQuery) == mode
                && q.startsWith(lastQuery)) {
            return lastResult;
        }
        return base;
    }

    private static char modeOf(String q) {
        return q.isEmpty() || (q.charAt(0) != '@' && q.charAt(0) != '#') ? ' ' : q.charAt(0);
    }

    private static boolean hasTagContaining(Entry entry, String needle) {
        try {
            return entry.stack().getItem().builtInRegistryHolder().tags()
                    .anyMatch(tag -> tag.location().toString().contains(needle));
        } catch (Throwable t) {
            return false;
        }
    }

    // Search hint text
    public static Component searchHint(Font font, int boxWidth) {
        Component full = searchHint("creativeretabbed.tabs.searchItems");
        if (font.width(full) <= boxWidth - 8) {
            return full;
        }
        Component brief = searchHint("creativeretabbed.tabs.searchShort");
        return font.width(brief) <= boxWidth - 8 ? brief : Component.translatable("creativeretabbed.tabs.searchShort");
    }

    private static Component searchHint(String key) {
        return Component.translatable(key)
                .append(Component.literal("  "))
                .append(Component.translatable("creativeretabbed.tabs.searchItems.syntax")
                        .withStyle(ChatFormatting.DARK_GRAY));
    }

    public static List<Entry> ofMod(String modId) {
        List<Entry> out = new ArrayList<>();
        for (Entry entry : all()) {
            if (entry.modId().equals(modId)) {
                out.add(entry);
            }
        }
        return out;
    }
}
