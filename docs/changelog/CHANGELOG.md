# Creative: Re-Tabbed 2.0

### Added
- Full walkthrough and tutorials for using config menus inside of config menus.
- New Enhanced banner Editor.
- Tab Studio: edit any tab, create your own tabs, rename tabs, change the order of tabs, and move individual items between tabs.
- Sections inside any tab. Drag a header to move the whole section, right-click drag it to move only the header and split a section between rows, Ctrl+click to rename it.
- Right-click a section header to edit its text or banner, sort its items (A to Z, Z to A, tab order, by mod), move the section up or down by one or two, duplicate it, or remove the banner with or without its items.
- Item library in the tab editor, searchable with `@mod` and `#tag`.
- Undo / redo in the tab editor with Ctrl+Z and Ctrl+Y.
- Undo / redo in the section list, with buttons at the top. It also covers Reset All, Reset to Pack and applying a preset, until you close the game.
- Two tab editor layouts: Top Bar (default) and Side Bar.
- "Edit Selected Tab" keybind (unbound by default) and a first-time hint on creative tabs.
- Tab Arranger: drag creative tabs into any order, with a Board layout that shows every page at once.
- Mod Auto-Combines: mods with lots of creative tabs (like Oritech) fold into one tab, and Farmer's Delight addons fold into its tab.
- Mod Auto-Combines settings page to turn combining off per mod, pick the main tab, and see why a tab was combined.
- Search button in the creative menu that filters the open tab and its sections.
- New Section List layout that replaces the scrollbar, with a toggle button to switch back
- Smooth scrolling.
- Fading slot highlight.
- Layered color editor for the banner, box, text, lower text, outline and shadow.
- Gradients with line, mirror and circle shapes and up to 6 color stops.
- New dither patterns: bands, 8x8 and noise, with step count and pixel size options.
- Gradients on drop shadows.
- Banner picker now includes art and GUI sprites from other mods, and can show 2 banners per row.
- Renaming for any section or tab, including ones from other mods.
- "Clean Up Missing" button to clear leftover settings for removed mods.
- "Reset to Pack" button to restore the layout your modpack's script set up.
- Accent color setting with hue and saturation sliders.
- All Settings screen with search, categories, Integrations, Credits and Clear Cache.
- Animation settings to turn each animation off.
- Update popup with the changelog and download links when a new version is out.
- Bug report page with a Copy Diagnostics button.
- KubeJS support: fold tabs, set names, colors and banners from a startup script.
- EMI++ support.
- Create Simulated support.
- Translations for Spanish, French, Portuguese (Brazil), Russian and Chinese (Simplified).

### Changed
- Requires NeoForge 21.1.233 or newer.
- Create is no longer required.
- The Barebones preset now removes every section.
- Rainbow mode and the rainbow preset were removed.

### Fixed
- Fixed items going missing from sections when a mod's tab filled in late. Sections now pick up items added later.
- Fixed items from another section going over into other sections.
- Fixed search and Create's "in item group" filter not working on folded tabs.
- Fixed Create's "in item group" filter changing or breaking when tabs are opened, combined, renamed or edited. It now always uses each tab's original items and name.
- Fixed a second world or server keeping the first world's items. Tabs are now re-sorted on join.
- Fixed tab layouts being wiped by a crash. A broken save file is now backed up instead of overwritten.
- Fixed low FPS in the creative menu with lots of sections.
- Fixed excessive stuttering within config menus.
- Fixed banners being slightly squished and text banners being slightly stretched.

**Thank you for your support! <3   |   I hope you enjoy the update!**
