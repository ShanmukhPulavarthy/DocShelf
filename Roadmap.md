# Roadmap

Current public release: **v4.0**. Next: **v4.0.1** (finished, coming soon).

Versioning:
- `v4.0.x` - bug fixes, haptics, and small UI polish
- `v4.x` - feature batches
- `v5.0` - major architectural changes

## v4.0.1 (finished, coming soon)
- [x] Update contact email to `shanmukh.pulavarthy@gmail.com`
- [x] Add missing haptics (What's New button, folder back button, add/new folder/cancel, toolbar overflow)
- [x] Clip hover/press ripples to rounded corners in grouped settings cards
- [x] Keep the active document-type underline stable when returning from Settings
- [x] Dark theme by default
- [x] APKs without the dependency-info block (needed for IzzyOnDroid)
- [x] Two-finger select on the home screen keeps going past the first file
- [x] Settings rows as M3 Expressive segmented cards with a morphing press highlight
- [x] Smoother Back from Settings; Back haptics in Backup & sharing and Features

## v4.0.2
- [ ] Back slides the page out to the right (mirror of opening) instead of a quick fade
- [ ] What's new uses the same expressive shapes as the Features page
- [ ] Smooth closing of the What's new dropdowns (no jitter)
- [ ] Recently deleted: red "Delete all" button with a bin icon
- [ ] PDF preview and thumbnails in Recently deleted and the Document cleaner
- [ ] Rename Document cleaner to Duplicate cleaner (decided)
- [ ] Share DocShelf: a ready message with a short intro and the GitHub link
- [ ] Check predictive back on every Settings page
- [ ] Slightly smaller launcher icon artwork so round icon masks never clip the tilted book

## Needs a phone connected (USB debugging)
- [ ] Full on-phone check of 3.5–4.0 features (backup/import, haptics fallback on realme, widget, shortcut restore, folder exclusions, duplicates)
- [ ] True progressive blur behind bars (needs a library download and on-phone measuring)

## v4.1.0
- [ ] Fix upper-region zoom/pan bounds in PDF popup preview
- [ ] Allow deleting duplicates directly inside Find Duplicates (with preview and default selection)
- [ ] Position delete/rename/star confirmation banners above the toolbar
- [ ] Keep the selection toolbar visible above the keyboard while searching
- [ ] Long-press the selected file count to preview selected items (with a subtle visual hint)
- [ ] Update the active selection count immediately after deleting duplicates from Settings
- [ ] Show restored files immediately and scroll back to their original position
- [ ] Show the full original filename while renaming, and refocus the keyboard after closing a preview
- [ ] Match the home screen `+` button animation and size inside folders
- [ ] Rename dialog shows the keywords that put a file into smart folders, with "don't add to <folder>"
- [ ] Choice dialogs (shake action, drag-select) become small pop-ups anchored to their row

## v4.2.0
- [ ] Add manual accent color presets alongside dynamic wallpaper colors
- [ ] AMOLED theme replaces Black: pure black background with softly tinted Material cards
- [ ] Expressive theme picker: one outer card, even spacing, mini-preview tiles, morphing buttons, separate Dark and AMOLED icons
- [ ] Neater app icon tray: one tray card holding a horizontal row of equal cards, each with a squircle icon and its name below (no carousel)
- [ ] More coloured app icons (pink, blue, green, yellow…), with dark versions
- [ ] Playful shapes in Features and What's new: slow spin, taps speed it up and stack, ripple and haptics
- [ ] Material-coloured shapes on the Features page (like the README cards)
- [ ] Folder card redesign: real folder-shaped cards (symbol in the centre, name below, keywords on press-and-hold)
- [ ] A symbol for every folder (chosen when creating or editing), shown on its card and home screen shortcut
- [ ] More home screen shortcut icon choices (colours and backgrounds)
- [ ] Roadmap row in Settings that opens Roadmap.md on GitHub (no network use inside the app)
- [ ] Give each document type its own selection checkmark shape
- [ ] Add an option to apply app icon changes on next launch instead of restarting immediately
- [ ] Subtle gyroscope tilt on the Settings footer card (active only inside Settings)
- [ ] Custom app font switching (presets, system font, Fonts picker with empty-state handling, stock file manager files, and a Change Font action on single-font selection)
- [ ] Updated Easter egg flow (10-tap unlock, late-stage hint only, larger card-bounded celebration without footer overlap, and a one-time re-discovery reset for the new font feature)

## v4.5.0
- [ ] Tablets and foldables: two-pane layout (list + preview), wider file grids, centred Settings, tested on an unfolded screen
- [ ] All shortcuts pre-selected by default in Restore Shortcuts
- [ ] Allow re-adding folder shortcuts after renaming, marking duplicates in Restore Shortcuts
- [ ] Pinned folders: choose whether their home screen shortcut opens the pinned tab or the Folders view
- [ ] Faster cold-launch path for home screen document and folder shortcuts
- [ ] Auto-scroll to or open newly created folders
- [ ] Toggle to show or hide Frequently Opened under Starred
- [ ] Interactive first-run walkthrough with animations and haptics (skippable; design to be discussed first)
- [ ] Version card that opens the GitHub Releases page (no automatic update check, stays offline)
- [ ] Alphabetical fast-scroll bar for long file and folder lists
- [ ] Calendar date filter: show files and shelves from a chosen date range
- [ ] After a fingerprint import, suggest renaming matched files to the names in the backup (with Undo)

## v5.0.0
- [ ] Shelves (e.g. "Semester 1", "Tax year 2025", "Old job"): group folders into a shelf and archive it when it's no longer current
  - one shelf per folder; archived files rank last in search; "Hide from Home" per shelf (off by default)
  - smart folders freeze while their shelf is archived
  - scrollable shelf bar in Folders (Active · All · each shelf · Archived)
  - same folder name allowed in different shelves, shown as "Maths · Semester 1" where names clash
  - main Shelves switch in Settings for people who only want a document viewer (hides, never deletes)
  - archive loose files from a date range too; shortcuts, widgets, pinned tabs and backups all handled
  - v4.x data migrates with no loss
- [ ] Direct in-app widget picker (pin with preview; instructions where launchers can't pin)
- [ ] Full-text PDF search, offline, background indexing with progress, respects shelves (based on open-source code the user will share)

## Ideas to discuss first (no version yet)
- [ ] Drag and drop selected files onto folder chips
- [ ] Create a real Android folder from a DocShelf folder (copies or links?)
- [ ] Floating PDF bubbles: several PDFs float on screen for fast switching
- [ ] Quick Settings tile
