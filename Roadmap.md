# Roadmap

Current public baseline: **v4.0.0** (first public release after internal builds).

Versioning:
- `v4.0.x` - bug fixes, haptics, and small UI polish
- `v4.x` - feature batches
- `v5.0` - major architectural changes

## v4.0.x
- [ ] Update contact email to `shanmukh.pulavarthy@gmail.com`
- [ ] Add missing haptics (What's New button, folder back button, add/new folder/cancel, toolbar overflow)
- [ ] Clip hover/press ripples to rounded corners in grouped settings cards
- [ ] Keep the active document-type underline stable when returning from Settings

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

## v4.2.0
- [ ] Add manual accent color presets alongside dynamic wallpaper colors
- [ ] Animate grouped settings row corners on press/hover using a shared component
- [ ] Give each document type its own selection checkmark shape
- [ ] Add an option to apply app icon changes on next launch instead of restarting immediately
- [ ] Subtle gyroscope tilt on the Settings footer card (active only inside Settings)
- [ ] Custom app font switching (presets, system font, Fonts picker with empty-state handling, stock file manager files, and a Change Font action on single-font selection)
- [ ] Updated Easter egg flow (10-tap unlock, late-stage hint only, larger card-bounded celebration without footer overlap, and a one-time re-discovery reset for the new font feature)

## v4.5.0
- [ ] Select-all option by default in Restore Shortcuts
- [ ] Allow re-adding folder shortcuts after renaming, marking duplicates in Restore Shortcuts
- [ ] Option to pick shortcut priority when a folder is pinned to the type bar
- [ ] Faster cold-launch path for home screen document and folder shortcuts
- [ ] Auto-scroll to or open newly created folders
- [ ] Toggle to show or hide Frequently Opened under Starred
- [ ] Interactive first-run walkthrough with animations and haptics (skippable)
- [ ] GitHub release update check (redirects to the release page; separate from any future Play Store build)

## v5.0.0
- [ ] Semester containers to group folders, keyword rules, and files together, with isolated search and carry-over support
- [ ] Direct in-app widget picker
