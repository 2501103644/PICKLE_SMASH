# PICKLE SMASH — Home Screen Live Court Demo

This is the current Home Screen development build. It keeps the menu visible while a small automatic pickleball rally plays in the background.

## Features in this build

- Home Screen menu: PLAY, AVATAR, SETTINGS, CREDITS, and EXIT.
- Settings screen: adjust button and match sound effects, plus background music volume.
- Four-level progression: Training has one opponent; Barangay, City, and Provincial each have three sequential opponents. Winning Training unlocks Barangay opponent one; completing a three-opponent level unlocks the next level.
- First-time victories award level-based coins and EXP. Player level, opponent completions, coins, and EXP persist in `%USERPROFILE%\.pickle-smash\player-progress.properties`; replays do not duplicate rewards.
- The Sari-Sari Store displays eleven supplied pixel-art characters in a selectable grid and equips them after purchase. Purchases, equipped characters, coins, and progression share the same saved player profile.
- Level selection shows the chosen level's completion progress, opponent status, difficulty, and rewards. Match results include victory/defeat rewards, level-up progress, and the Provincial Champion finale.
- Stadium Rock Rally loops on the Home Screen; Map Tropical Groove loops on the City & Town Map. The Background Music setting adjusts both tracks.
- Bubble Pop plays once when hovering over interactive buttons throughout the game; the sound-effects slider controls its volume.
- Retro Click plays when activating interactive buttons throughout the game.
- Typing Demo Slow loops while NPC dialogue is being revealed and stops when the text finishes or the conversation closes.
- Automatic court demonstration as soon as the program opens.
- Players stay within their own half of the blue court and move toward the ball.
- Four-frame walking animations play only while a player is moving.
- Paddle swing animation plays only after a confirmed ball-and-paddle contact.
- Ball flight steers toward the receiver's current paddle position.
- Training Court follows singles pickleball scoring and rally rules: diagonal serves, the two-bounce rule, kitchen volley restrictions, side-out scoring to 11 by 2, and a visible score/server/fault/game-over HUD. The ball arcs between paddle hits, shows a ground shadow, and visibly bounces on court landings.
- Pixel clouds move independently across the sky.
- The background spectators, buildings, court markings, and net stay still.
- Avatar presets tint the red player's jersey, including its walking frames.

## Project layout

- `src/PickleBallHomeScreen.java` — main Swing window, live demo loop, menu states, player movement, walk/swing animation states, ball physics, and moving clouds.
- `src/PickleSmashCityMap.java` — walkable town map opened from PLAY; uses directional idle and walk animations and adds camera-follow movement, collisions, and landmark prompts.
- `src/TrainingCourt.java` — training-court scene rendered and updated through the city map's existing game loop.
- `src/GameLevel.java` and `src/Opponent.java` — level and opponent definitions, reward values, names, and difficulty labels.
- `src/PlayerProgress.java` — progression rules, first-win reward accounting, opponent unlocks, and EXP-based player levels.
- `src/ProgressSaveManager.java` — atomic load/save of player progression in the user profile directory.
- `src/ShopInterface.java` and `src/ShopCharacter.java` — character shop UI and purchasable character catalog.
- `src/PlayerData.java` — adapter that saves shop purchases and equipment through the existing player progression system.
- `src/TileMap.java` — separate 64 x 36 ground, road, sidewalk, and water layers using 32-pixel tiles.
- `src/MapAssetRegistry.java` — named map asset keys and their paths inside the supplied map pack, including the playable character, animated NPCs, and flower/bush decorations for the editor.
- `src/MapEditor.java` — visual map editor for placing, resizing, dragging, removing, and layering registry assets and animated NPCs.
- `src/MapLayoutStore.java` — saves and loads edited map props as `assets/map/map-layout.csv`.
- `assets/map/` — supplied map pack. Keep its `Atlases/`, `Sprites/`, `Indexes/`, `References/`, and `Docs/` directories in this exact location; do not flatten or rename them.
- `assets/map/character/player_walk_sheet.png` — checkerboard-background character sheet; the city map and Training Court use its directional idle and walk frames.
- `assets/map/characters/npc_idle_sheet.png` — four-row NPC sheet used for animated, placeable map characters.
- `assets/audio/stadium_rock_rally.wav` — looping Home Screen background music.
- `assets/audio/map_tropical_groove.wav` — looping City & Town Map background music.
- `assets/audio/match_energy.wav` — looping Training Court and level match background music.
- `assets/audio/bubble_pop.wav` — Home Screen menu button hover sound.
- `assets/audio/retro_click.wav` — Home Screen button click sound.
- `assets/audio/npc_typing.wav` — NPC dialogue typing sound.
- `assets/audio/victory_sound.wav` — match victory sound effect.
- `assets/audio/game_over.wav` — match loss sound effect.
- `src/Main.java` — Pickle Smash application launcher; starts the home screen on Swing's event thread.
- `src/AssetLoader.java` — image loading, sprite sheet slicing, transparency processing, and jersey tinting.
- `assets/trainingcourt.png` — replacement background used only in the Training Court tutorial and live match, behind the player and opponent; its pictured net replaces the generated gameplay net.
- `assets/barangay_court.png` — Barangay-level background used in its tutorial and live matches, behind the player and opponent; its pictured net replaces the generated gameplay net.
- `assets/city_level_court.png` — City-level background used in its tutorial and live matches, behind the player and opponent; its pictured net replaces the generated gameplay net.
- `assets/provincial_level_court.png` — Provincial-level background used in its tutorial and live matches, behind the player and opponent; its pictured net replaces the generated gameplay net.
- `assets/court_background.png` — city pickleball court background.
- `assets/barangaymap.jpg`, `assets/citymap.jpg`, and `assets/provincialmap.jpg` — previous level court backgrounds retained as assets; standard Training Court matches use `trainingcourt.png`.
- `assets/walk_blue_0.png` — blue opponent sprite shown on the training court.
- `assets/smash animation.png` — eight-frame smash animation used for Training Court attacks.
- `assets/gameplay_ball_animation.png` — supplied eight-frame flight animation and impact effect for the Training Court ball.
- `assets/player_serve.png` — five-frame red player serve animation used during actual matches; `assets/opponent_serve.png` remains the blue opponent's six-frame serve animation.
- `assets/femaleserving.png` — five-frame female player serve animation used when the female character is selected.
- `assets/femaleswing.png` — eight-frame female swing and smash poses assigned to normal hits and powerful smashes.
- `assets/spritesheet.png` — original idle, ready, swing, and ball frames.
- `assets/walk_red_0.png` to `walk_red_3.png` — red player walking cycle.
- `assets/walk_blue_0.png` to `walk_blue_3.png` — blue player walking cycle.
- `assets/gameplay_opponent.png` — blue opponent idle, walking, ready, and swing poses for Training Court.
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
- Settings: UP/DOWN to select, LEFT/RIGHT to adjust sliders or switch the selected gender, click and drag volume sliders, or click the Male/Female buttons. The highlighted gender is used for the playable character and stays synchronized with the gender selection screen. ESC or BACK returns Home.
- Avatar: LEFT/RIGHT or A/D to change preset; ENTER or ESC to return.
- City map: WASD or arrow keys to walk; hold SHIFT to jog. Use E or SPACE near a landmark to inspect it or an NPC to talk. Near the Sari-Sari Store, use E/SPACE or click the interaction prompt to open the character shop; Back restores the map at the same position. Advance dialogue with NEXT or E/SPACE; SKIP launches the same match route as PLAY, while ESC closes the dialogue. PLAY opens the level selector for level coaches; Coach Rey starts the next Training match. NPC auras highlight talkable characters when nearby. Use the mouse wheel or +/- to zoom and M for full-map view. Press 1–4 to warp between districts, F3 to toggle tile/collision/district overlays, and F12 to export a 2048 x 1152 PNG. ESC returns to Home.
- Level and opponent selection: choose a level card to view its three opponents, status, difficulty, and first-win rewards. Select an available or defeated opponent and press PLAY MATCH; match results offer CONTINUE, REMATCH, and LEVEL SELECT.
- Training Court: WASD or arrow keys to move; hold SHIFT to jog. Left-click from behind the baseline to serve, then left-click to hit; right-click to smash. The serve and return must each bounce before volleying. Click BACK TO TOWN or press ESC to return to the map.
- Match editor: During a live match, press F2 to pause and edit the actual gameplay scene. Add assets from the shared map asset library, drag assets or characters to reposition them, use T and the yellow corner handle to resize assets, R to rotate selected assets, and +/- to resize a selected character. **BG** imports a full-scene image (including its court), while **PLAYER** and **OPPONENT** replace the live character animation sheets. Player sheets must use the existing 1152 x 380+ layout; opponent sheets must use the existing 1536 x 1024 layout. Ctrl+S or Save writes `assets/match-layout.csv`; imported art is stored alongside it as `assets/match-background.png`, `assets/match-player-sheet.png`, and `assets/match-opponent-sheet.png`. Reset restores the built-in art; Done or F2 returns to play.

## Training Court rule assumptions

- The current 2D court uses approximate court, service-lane, and kitchen boundaries mapped to its background artwork.
- Serves use a simplified underhand launch; drop serves and full 3D ball physics are not modeled.
- Ball flight uses a 2D arc with a height-based net check and animated court bounces; kitchen and player-net contact use approximate positions mapped to the background.
- The default target is 11 points, win by 2. `TrainingCourt` also accepts a target score in its constructor for alternate game lengths.

## Notes

The court preview runs automatically behind Home, Avatar, and Credits. PLAY opens the map in `PickleSmashCityMap.java`. Buildings, trees, and river water block movement; roads, sidewalks, courts, plaza, and dirt paths remain walkable. The map pack must be placed at `PickleBallGame/assets/map/` beside `assets/spritesheet.png`.
