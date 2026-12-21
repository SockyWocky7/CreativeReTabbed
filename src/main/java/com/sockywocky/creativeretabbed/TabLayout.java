package com.sockywocky.creativeretabbed;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public record TabLayout(String tab, String name, String icon, int nextSectionId,
        List<Entry> entries, List<String> removed, boolean seeded) {

    // Constants
    public static final int SECTION_NAME_LIMIT = 64;
    public static final String SLOT_PREFIX = "custom_";

    public record Entry(Integer section, String title, String item, String source) {

        public static Entry section(int id, String title) {
            return new Entry(id, title, null, null);
        }

        public static Entry section(int id, String title, String source) {
            return new Entry(id, title, null, source);
        }

        public static Entry item(String itemId) {
            return new Entry(null, null, itemId, null);
        }

        public ResourceLocation sourceId() {
            return source == null || source.isBlank() ? null : ResourceLocation.tryParse(source);
        }

        public boolean isSection() {
            return section != null;
        }

        public boolean isItem() {
            return item != null && !item.isBlank();
        }
    }

    // Factories and slot ids
    public static TabLayout empty(ResourceLocation tabId, String name, String icon) {
        boolean custom = slotOf(tabId) >= 0;
        return new TabLayout(tabId.toString(), name, icon, 0, List.of(), List.of(), custom);
    }

    public static ResourceLocation idForSlot(int slot) {
        return ResourceLocation.fromNamespaceAndPath(ReTabbed.MODID, SLOT_PREFIX + slot);
    }

    public static int slotOf(ResourceLocation id) {
        if (id == null || !ReTabbed.MODID.equals(id.getNamespace())) {
            return -1;
        }
        String path = id.getPath();
        if (!path.startsWith(SLOT_PREFIX) || path.indexOf('/') >= 0) {
            return -1;
        }
        try {
            return Integer.parseInt(path.substring(SLOT_PREFIX.length()));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    // Identity and slot checks
    public ResourceLocation id() {
        ResourceLocation parsed = ResourceLocation.tryParse(tab);
        return parsed == null ? idForSlot(0) : parsed;
    }

    public int slot() {
        return slotOf(id());
    }

    public boolean isCustom() {
        return slot() >= 0;
    }

    // Section ids
    public ResourceLocation sectionId(int sectionId) {
        ResourceLocation base = id();
        int slot = slotOf(base);
        if (slot >= 0) {
            return ResourceLocation.fromNamespaceAndPath(ReTabbed.MODID,
                    SLOT_PREFIX + slot + "/s" + sectionId);
        }
        return ResourceLocation.fromNamespaceAndPath(ReTabbed.MODID,
                base.getNamespace() + "/" + base.getPath() + "/s" + sectionId);
    }

    public static ResourceLocation ownerOfSectionId(ResourceLocation sectionId) {
        if (sectionId == null || !ReTabbed.MODID.equals(sectionId.getNamespace())) {
            return null;
        }
        String path = sectionId.getPath();
        int lastSlash = path.lastIndexOf("/s");
        if (lastSlash < 0) {
            return null;
        }
        String suffix = path.substring(lastSlash + 2);
        if (suffix.isEmpty() || !suffix.chars().allMatch(Character::isDigit)) {
            return null;
        }
        String owner = path.substring(0, lastSlash);
        int split = owner.indexOf('/');
        if (split < 0) {
            return ResourceLocation.fromNamespaceAndPath(ReTabbed.MODID, owner);
        }
        return ResourceLocation.tryParse(owner.substring(0, split) + ":" + owner.substring(split + 1));
    }

    // Section sources
    public boolean hasSourcedSections() {
        for (Entry entry : safeEntries()) {
            if (entry.isSection() && entry.sourceId() != null) {
                return true;
            }
        }
        return false;
    }

    public ResourceLocation sectionIdFor(Entry entry) {
        ResourceLocation source = entry.sourceId();
        return source != null ? source : sectionId(entry.section());
    }

    // Rebuilding copies
    public TabLayout withSeeded(List<Entry> newEntries, int newNextSectionId) {
        return rebuilt(name, icon, newNextSectionId, List.copyOf(newEntries), safeRemoved(), true);
    }

    private TabLayout rebuilt(String newName, String newIcon, int newNextSectionId, List<Entry> newEntries,
            List<String> newRemoved, boolean newSeeded) {
        return new TabLayout(tab, newName, newIcon, newNextSectionId, newEntries, newRemoved, newSeeded);
    }

    // Safe accessors
    public List<Entry> safeEntries() {
        return entries == null ? List.of() : entries;
    }

    public List<String> safeRemoved() {
        return removed == null ? List.of() : removed;
    }

    public Set<String> removedSet() {
        return new LinkedHashSet<>(safeRemoved());
    }

    // Names and icons
    public String nameOverride() {
        return name == null || name.isBlank() ? null : name;
    }

    public String displayName() {
        String override = nameOverride();
        if (override != null) {
            return override;
        }
        int slot = slot();
        return slot >= 0
                ? Component.translatable("creativeretabbed.tabs.defaultTabName", slot + 1).getString()
                : id().toString();
    }

    public String iconOverride() {
        return icon == null || icon.isBlank() ? null : icon;
    }

    public ItemStack iconStack() {
        Item item = resolveItem(icon);
        if (item != null) {
            return new ItemStack(item);
        }
        return isCustom() ? new ItemStack(Items.CHEST) : ItemStack.EMPTY;
    }

    // Resolved items
    public List<ItemStack> resolvedItems() {
        List<ItemStack> out = new ArrayList<>();
        for (Entry entry : safeEntries()) {
            if (!entry.isItem()) {
                continue;
            }
            Item item = resolveItem(entry.item());
            if (item != null) {
                out.add(new ItemStack(item));
            }
        }
        return out;
    }

    public record Group(Integer sectionId, String source, String title, List<ItemStack> items) {

        public ResourceLocation sourceId() {
            return source == null || source.isBlank() ? null : ResourceLocation.tryParse(source);
        }
    }

    // Grouping entries into sections
    public ResourceLocation idForGroup(Group group) {
        ResourceLocation source = group.sourceId();
        if (source != null) {
            return source;
        }
        return group.sectionId() == null ? id() : sectionId(group.sectionId());
    }

    public List<Group> groups() {
        List<Group> out = new ArrayList<>();
        Integer currentId = null;
        String currentSource = null;
        String currentTitle = displayName();
        List<ItemStack> current = new ArrayList<>();
        for (Entry entry : safeEntries()) {
            if (entry.isSection()) {
                if (!current.isEmpty()) {
                    out.add(new Group(currentId, currentSource, currentTitle, List.copyOf(current)));
                }
                current = new ArrayList<>();
                currentId = entry.section();
                currentSource = entry.source();
                currentTitle = entry.title() == null || entry.title().isBlank() ? "Section" : entry.title();
            } else if (entry.isItem()) {
                Item item = resolveItem(entry.item());
                if (item != null) {
                    current.add(new ItemStack(item));
                }
            }
        }
        if (!current.isEmpty() || out.isEmpty()) {
            out.add(new Group(currentId, currentSource, currentTitle, List.copyOf(current)));
        }
        return out;
    }

    // Counts
    public int itemCount() {
        int n = 0;
        for (Entry entry : safeEntries()) {
            if (entry.isItem()) {
                n++;
            }
        }
        return n;
    }

    public int missingItemCount() {
        int n = 0;
        for (Entry entry : safeEntries()) {
            if (entry.isItem() && resolveItem(entry.item()) == null) {
                n++;
            }
        }
        return n;
    }

    public int sectionCount() {
        int n = 0;
        for (Entry entry : safeEntries()) {
            if (entry.isSection()) {
                n++;
            }
        }
        return n;
    }

    public Map<String, Integer> itemCounts() {
        Map<String, Integer> counts = new HashMap<>();
        for (Entry entry : safeEntries()) {
            if (entry.isItem()) {
                counts.merge(entry.item(), 1, Integer::sum);
            }
        }
        return counts;
    }

    // Entry lookups
    public static int indexOfSame(List<Entry> entries, Entry target) {
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i) == target) {
                return i;
            }
        }
        return -1;
    }

    // Copies with changes
    public boolean isEmptyOverride() {
        return safeEntries().isEmpty() && safeRemoved().isEmpty()
                && nameOverride() == null && iconOverride() == null;
    }

    public TabLayout withName(String newName) {
        return rebuilt(newName, icon, nextSectionId, safeEntries(), safeRemoved(), seeded);
    }

    public TabLayout withIcon(String newIcon) {
        return rebuilt(name, newIcon, nextSectionId, safeEntries(), safeRemoved(), seeded);
    }

    // Reordering sections
    public TabLayout withSectionsOrdered(List<ResourceLocation> order) {
        List<Entry> src = safeEntries();
        if (src.isEmpty() || order == null || order.size() < 2) {
            return this;
        }

        // Split entries into section blocks
        List<List<Entry>> blocks = new ArrayList<>();
        List<Entry> current = null;
        for (Entry entry : src) {
            if (entry.isSection() || current == null) {
                if (current != null) {
                    blocks.add(current);
                }
                current = new ArrayList<>();
            }
            current.add(entry);
        }
        if (current != null) {
            blocks.add(current);
        }

        // Rank blocks by the wanted order
        Map<ResourceLocation, Integer> rank = new HashMap<>();
        for (int i = 0; i < order.size(); i++) {
            rank.putIfAbsent(order.get(i), i);
        }
        List<Integer> slots = new ArrayList<>();
        List<List<Entry>> movable = new ArrayList<>();
        for (int i = 0; i < blocks.size(); i++) {
            ResourceLocation id = blockSectionId(blocks.get(i));
            if (id != null && rank.containsKey(id)) {
                slots.add(i);
                movable.add(blocks.get(i));
            }
        }
        if (movable.size() < 2) {
            return this;
        }

        movable.sort(Comparator.comparingInt(b -> rank.get(blockSectionId(b))));
        for (int i = 0; i < slots.size(); i++) {
            blocks.set(slots.get(i), movable.get(i));
        }

        List<Entry> out = new ArrayList<>(src.size());
        for (List<Entry> block : blocks) {
            out.addAll(block);
        }
        return out.equals(src) ? this : withEntries(out);
    }

    private ResourceLocation blockSectionId(List<Entry> block) {
        Entry head = block.isEmpty() ? null : block.get(0);
        return head == null || !head.isSection() ? null : sectionIdFor(head);
    }

    // Replacing entries
    public TabLayout withEntries(List<Entry> newEntries) {
        return rebuilt(name, icon, nextSectionId, List.copyOf(newEntries), safeRemoved(), seeded);
    }

    public TabLayout withEntriesAndRemoved(List<Entry> newEntries, List<String> newRemoved) {
        return rebuilt(name, icon, nextSectionId, List.copyOf(newEntries), List.copyOf(newRemoved), seeded);
    }

    public TabLayout withSeeded(List<Entry> newEntries) {
        return rebuilt(name, icon, nextSectionId, List.copyOf(newEntries), safeRemoved(), true);
    }

    // Section edits
    public TabLayout withSectionTitle(ResourceLocation sectionId, String title) {
        List<Entry> updated = new ArrayList<>(safeEntries());
        boolean changed = false;
        for (int i = 0; i < updated.size(); i++) {
            Entry entry = updated.get(i);
            if (entry.isSection() && sectionIdFor(entry).equals(sectionId)) {
                updated.set(i, new Entry(entry.section(), title, null, entry.source()));
                changed = true;
            }
        }
        return changed ? withEntries(updated) : this;
    }

    // Folding a tab in
    public TabLayout withTabFolded(ResourceLocation source, String title, List<String> itemIds) {
        String sourceKey = source.toString();
        for (Entry entry : safeEntries()) {
            if (entry.isSection() && sourceKey.equals(entry.source())) {
                return this;
            }
        }
        Set<String> claimed = new LinkedHashSet<>(safeRemoved());
        for (Entry entry : safeEntries()) {
            if (entry.isItem()) {
                claimed.add(entry.item());
            }
        }
        List<Entry> added = new ArrayList<>();
        for (String itemId : itemIds) {
            if (claimed.add(itemId)) {
                added.add(Entry.item(itemId));
            }
        }
        if (added.isEmpty()) {
            return this;
        }
        List<Entry> updated = new ArrayList<>(safeEntries());
        updated.add(Entry.section(nextSectionId, title, sourceKey));
        updated.addAll(added);
        return rebuilt(name, icon, nextSectionId + 1, List.copyOf(updated), safeRemoved(), seeded);
    }

    // Duplicating sections
    public TabLayout withSectionDuplicated(Entry header, boolean withItems) {
        List<Entry> src = safeEntries();
        int start = indexOfSame(src, header);
        if (start < 0 || !header.isSection()) {
            return this;
        }
        List<Entry> copy = new ArrayList<>();
        copy.add(Entry.section(nextSectionId, header.title()));
        int end = start + 1;
        for (; end < src.size() && !src.get(end).isSection(); end++) {
            if (withItems && src.get(end).isItem()) {
                copy.add(Entry.item(src.get(end).item()));
            }
        }
        List<Entry> updated = new ArrayList<>(src);
        updated.addAll(end, copy);
        return rebuilt(name, icon, nextSectionId + 1, List.copyOf(updated), safeRemoved(), seeded);
    }

    // Adding and inserting entries
    public TabLayout withSectionAdded(String title) {
        List<Entry> updated = new ArrayList<>(safeEntries());
        updated.add(Entry.section(nextSectionId, title));
        return rebuilt(name, icon, nextSectionId + 1, List.copyOf(updated), safeRemoved(), seeded);
    }

    public TabLayout withEntryInserted(Entry entry, int index) {
        if (entry == null || !entry.isItem()) {
            return this;
        }
        List<Entry> updated = new ArrayList<>(safeEntries());
        if (index < 0 || index > updated.size()) {
            updated.add(entry);
        } else {
            updated.add(index, entry);
        }
        List<String> stillRemoved = new ArrayList<>(safeRemoved());
        stillRemoved.remove(entry.item());
        return withEntriesAndRemoved(updated, stillRemoved);
    }

    // Removing entries
    public TabLayout withEntriesRemoved(List<Entry> doomed) {
        if (doomed == null || doomed.isEmpty()) {
            return this;
        }
        List<Entry> updated = new ArrayList<>(safeEntries().size());
        Set<Entry> selected = new ReferenceOpenHashSet<>(doomed);
        Set<String> lostItems = new ObjectLinkedOpenHashSet<>(doomed.size());
        for (Entry entry : safeEntries()) {
            if (selected.contains(entry)) {
                if (entry.isItem()) {
                    lostItems.add(entry.item());
                }
                continue;
            }
            updated.add(entry);
        }
        if (isCustom() || lostItems.isEmpty()) {
            return withEntries(updated);
        }
        for (Entry kept : updated) {
            if (kept.isItem()) {
                lostItems.remove(kept.item());
            }
        }
        for (String previous : safeRemoved()) {
            lostItems.remove(previous);
        }
        List<String> nowRemoved = new ArrayList<>(safeRemoved().size() + lostItems.size());
        nowRemoved.addAll(safeRemoved());
        nowRemoved.addAll(lostItems);
        return rebuilt(name, icon, nextSectionId, Collections.unmodifiableList(updated),
                Collections.unmodifiableList(nowRemoved), seeded);
    }

    // Reconciling with produced items
    public TabLayout reconciledWith(List<String> producedIds) {
        Set<String> known = new LinkedHashSet<>();
        for (Entry entry : safeEntries()) {
            if (entry.isItem()) {
                known.add(entry.item());
            }
        }
        known.addAll(safeRemoved());
        List<Entry> appended = null;
        for (String id : producedIds) {
            if (known.add(id)) {
                if (appended == null) {
                    appended = new ArrayList<>(safeEntries());
                }
                appended.add(Entry.item(id));
            }
        }
        return appended == null ? this : withSeeded(appended);
    }

    // Item lookup
    private static Item resolveItem(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        ResourceLocation parsed = ResourceLocation.tryParse(id);
        if (parsed == null) {
            return null;
        }
        Item item = BuiltInRegistries.ITEM.get(parsed);
        return item == Items.AIR ? null : item;
    }
}

