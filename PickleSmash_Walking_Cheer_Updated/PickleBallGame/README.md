# PICKLE SMASH — Home Screen Live Court Demo

This is the current Home Screen development build. It keeps the menu visible while a small automatic pickleball rally plays in the background.

## Features in this build

- Home Screen menu: PLAY, AVATAR, SETTINGS, CREDITS, and EXIT.
- Settings screen: adjust music, sound FX, and background music levels (UI only; playback is not wired yet); choose Male or Female.
- Automatic court demonstration as soon as the program opens.
- Players stay within their own half of the blue court and move toward the ball.
- Four-frame walking animations play only while a player is moving.
- Paddle swing animation plays only after a confirmed ball-and-paddle contact.
- Ball flight steers toward the receiver's current paddle position.
- Pixel clouds move independently across the sky.
- The background spectators, buildings, court markings, and net stay still.
- Avatar presets tint the red player's jersey, including its walking frames.

## Project layout

- `src/PickleBallHomeScreen.java` — main Swing window, live demo loop, menu states, player movement, walk/swing animation states, ball physics, and moving clouds.
- `src/PickleSmashCityMap.java` — walkable town map opened from PLAY; uses directional idle and walk animations and adds camera-follow movement, collisions, and landmark prompts.
- `src/TrainingCourt.java` — training-court scene rendered and updated through the city map's existing game loop.
- `src/TileMap.java` — separate 64 x 36 ground, road, sidewalk, and water layers using 32-pixel tiles.
- `src/MapAssetRegistry.java` — named map asset keys and their paths inside the supplied map pack, including the playable character, animated NPCs, and flower/bush decorations for the editor.
- `src/MapEditor.java` — visual map editor for placing, resizing, dragging, removing, and layering registry assets and animated NPCs.
- `src/MapLayoutStore.java` — saves and loads edited map props as `assets/map/map-layout.csv`.
- `assets/map/` — supplied map pack. Keep its `Atlases/`, `Sprites/`, `Indexes/`, `References/`, and `Docs/` directories in this exact location; do not flatten or rename them.
- `assets/map/character/player_walk_sheet.png` — checkerboard-background character sheet; the city map and Training Court use its directional idle and walk frames.
- `assets/map/characters/npc_idle_sheet.png` — four-row NPC sheet used for animated, placeable map characters.
- `src/Main.java` — Pickle Smash application launcher; starts the home screen on Swing's event thread.
- `src/AssetLoader.java` — image loading, sprite sheet slicing, transparency processing, and jersey tinting.
- `assets/court_background.png` — city pickleball court background.
- `assets/barangaycourt.png`, `assets/citycourt.png`, and `assets/provincialcourt.png` — court backgrounds selected by Coach Crizy, Coach Jay, and Coach Z when starting a game from their NPC dialogue.
- `assets/walk_blue_0.png` — blue opponent sprite shown on the training court.
- `assets/smash animation.png` — eight-frame smash animation used for Training Court attacks.
- `assets/ball.png` — animated ball flight and impact frames on the Training Court.
- `assets/spritesheet.png` — original idle, ready, swing, and ball frames.
- `assets/walk_red_0.png` to `walk_red_3.png` — red player walking cycle.
- `assets/walk_blue_0.png` to `walk_blue_3.png` — blue player walking cycle.
- `assets/Training opponent1.png` — blue opponent idle poses for the live rally and Training Court.
- `assets/ui_elements.png` — original title/UI artwork sheet; the title is rendered as “PICKLE SMASH” in code.
- `ANIMATION_UPDATES.md` — how the new animation system works and how to tune it.

## Run in VS Code

1. Extract the ZIP file.
2. Open the inner `PickleBallGame` folder in VS Code.
3. Open the terminal in that folder.
4. Compile:
   ```bash
   javac -encoding UTF-8 -d bin src/*.java
   ```
5. Run:
   ```bash
   java -cp bin Main
   ```

## Map editor

Launch the visual editor with:

```bash
java -cp bin Main --editor
```

In VS Code, select **Run Map Editor** from the Run and Debug configuration list.

- Move the pointer to the desired spot on the map, select an asset in the left panel, then click **Add Asset**; the new asset appears centered at the last map pointer position.
- Click **Add Character** to choose one of the four animated NPCs and place it at the current map cursor. Select a character in the asset panel to preview its idle animation.
- NPCs display their character name above their head on the map and in the editor.
- The playable character appears at the spawn point. Select it and use **Resize (T)** or the width/height fields to change its size; saving applies the size to the city-map character. Moving the marker changes the next launch's spawn point.
- Asset choices show thumbnails; selecting one displays a larger preview with its source dimensions before adding it.
- The asset picker includes fences, flower patches, flower planters, and multiple bush/hedge designs.
- Drag the divider beside the asset panel to adjust its width, or click **Hide Assets** to expand the map view. Click **Show Assets** to restore the panel.
- Hold **Ctrl** and scroll the mouse wheel over the map to zoom in or out around the pointer.
- Hold **Space** and left-drag the map to pan around without moving assets.
- Drag an asset on the map to move it.
- Select an asset and press **R** or click **Rotate (R)** to rotate it 90 degrees clockwise; rotation is saved with the map layout.
- Selecting, moving, or resizing an asset preserves its layer. Change **Layer Y** explicitly to adjust its stacking order; overlapping clicks select the visually topmost asset.
- Press **T** or click **Resize (T)**, then drag the selected asset's yellow bottom-right handle to resize it proportionally.
- Use the arrow keys for 1-pixel nudges; hold SHIFT for 10-pixel nudges.
- Press **Ctrl+Z** or click **Undo (Ctrl+Z)** to reverse the last map edit.
- Use Delete or Backspace to remove the selected asset.
- Edit X, Y, layer Y, and blocking status in the properties panel. Width and height fields remain available for exact sizing.
- Click **Save** to write `assets/map/map-layout.csv`.
- If the city map is already open, it refreshes saved placements automatically. Otherwise, open the city map after saving.
- Use **Export PNG** to save a full-size map preview.

## Controls

- Home: UP/DOWN or W/S to select; ENTER or SPACE to activate.
- Settings: UP/DOWN to select, LEFT/RIGHT to adjust, click and drag volume sliders, or choose Male/Female. ESC or BACK returns Home.
- Avatar: LEFT/RIGHT or A/D to change preset; ENTER or ESC to return.
<<<<<<< HEAD
- City map: WASD or arrow keys to walk; hold SHIFT to jog. Use the mouse wheel or +/- to zoom, M for full-map view, and E or SPACE near a landmark to inspect it. ESC returns to Home (or closes an open landmark panel first).
- Training Court: WASD or arrow keys to move; hold SHIFT to jog. Left-click to hit the ball and right-click to smash; press ESC or click BACK TO TOWN to leave.
- City map: press 1–4 to warp between districts, F3 to toggle tile/collision/district debug overlays, and F12 to export a 2048 x 1152 PNG.
=======
- City map: WASD or arrow keys to walk; E or SPACE near a landmark to inspect it or an NPC to talk. NPC dialogue pages advance with NEXT (or E/SPACE); SKIP or ESC closes the conversation. Click PLAY in a coach's dialogue to open the level overlay with that level's three opponents; use PLAY MATCH to enter that level's court, or close with ESC or X. Coach Rey opens training directly. NPC auras mark talkable characters and highlight when you are close. Use the mouse wheel or +/- to zoom, M for full-map view. ESC returns to Home.
- Training court: WASD or arrow keys to move; hold SHIFT to jog. Left-click to hit and right-click to smash. Click BACK TO TOWN or press ESC to return to the map.
>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf

## Notes

The court preview runs automatically behind Home, Avatar, and Credits. PLAY opens the map in `PickleSmashCityMap.java`. Buildings, trees, and river water block movement; roads, sidewalks, courts, plaza, and dirt paths remain walkable. The map pack must be placed at `PickleBallGame/assets/map/` beside `assets/spritesheet.png`.
