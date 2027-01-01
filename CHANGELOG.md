# Changelog

## [0.1.1] - 2026-12-30

### Added
- Label above opponent's card strip now displays current amount of cards they got right and how many are required to win the game.

### Fixed
- Three chips get taken away from UI when claiming a card instead of all.

## [0.1.0] - 2026-12-09

### Added
- Song Set 'Christmas (DE)'.
- Input for exact year in game mode 'Expert'.
- Think bubble to display current inputs of opponent players.

### Changed
- More compact layout for the opponents pane.

### Fixed
- Current player in info bar now set in thread.

## [0.0.9] - 2026-11-29

### Added
- Song Set 'Radio Heart (UK)'.
- Sets that got added in the most recent version get marked with a "NEW!" label inside SetManagerView.
- Circle to display time thats left until steal countdown finishes.

### Changed
- Song sets now load with own csv "csv/.songSets.csv" - like this, Database.java doesn't have to be changed when a set gets added, edited or removed.
- Database file now saved under "user.home" path.
- Instead of decreasing card width, card strip pane now gets scrollable if no space for new card is left.

### Fixed
- Checkbox in SetManagerView.java replaced with ToggleSwitch.
- Games with less than 1000 songs selected no longer crash.
- Cards in opponent's player pane don't change colors for every data transfer.
- Network command for card strip update only sends when changes where made for better performance.
- Cards in opponent's player pane now get placed in a new row if there's not enough space horizontally.
- Steal countdown visible again.
- Steal card in local multiplayer visible again.

### Removed
- Sets 'Deutschrock Expansion' and 'Punk Expansion' deactivated for now.


## [0.0.8] - 2026-11-15

### Added
- Different game modes, feauturing different difficulties
- Dummy settings, only card amount and chip amount works for now, others will be added later
- Song Set 'Hits Made in Germany', feauturing songs from Germany
- Song Set 'Wacken', feauturing rock and metal hits from one of Germany's biggest festivals.
- Session Manager for session IDs

### Changed
- Game Settings are now centralized in one class
- Some dialogs now take the existing stage instead of creating a new window for accessibility
- Reworked layout for game setup
- 'Move Time' is now 'Turn Time'
- Set Images now with less padding
- Nordics Rock Set updated Image and Description
- Parts of logic that were inside GameView class moved to GameLogic

### Fixed
- If song isn't available in user's country, the game now asks the user if they want to skip the song without losing a chip
- No update dialog with current version anymore because of suffix
- Dragging on StealView doesn't draw card on GameView anymore
