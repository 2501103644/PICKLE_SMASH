# OOP and DSA Java Source Examples

This folder contains copies of selected Java source files from `src`, annotated with comments naming the OOP and DSA lessons at example locations. The original game files remain in `src` and are not moved or changed by these study comments.

These are study copies, not a second source folder for building the game. Compile the game from `src` only; compiling these copies together with `src` can cause duplicate-class errors.

## Object-Oriented Programming

- `PlayerProgress.java` — encapsulation: progress data is private and is accessed or changed through methods. It also owns match-reward and unlock behavior.
- `Opponent.java` — a model class that keeps each opponent's index, name, and difficulty together.
- `GameLevel.java` — enum-based level model; each level composes its reward data with a list of `Opponent` objects.
- `OpponentAnimationSprites.java` — abstraction: shared sprite data and structure for opponent animation sets.
- `CityOpponentSprites.java` and `BarangayOpponentSprites.java` — inheritance: level-specific sprite classes extend `OpponentAnimationSprites`.
- `TrainingCourt.java` — encapsulates court behavior and uses polymorphism through the common `OpponentAnimationSprites` type.
- `ProgressSaveManager.java` — separation of responsibilities: persistence is handled outside the player progression model.
- `PickleSmash.java` — combines state and behavior for the actual match screen.
- `TileMap.java` — encapsulates tile-layer data and map drawing/collision behavior.

## Data Structures and Algorithms

- `PlayerProgress.java` — `EnumMap<GameLevel, boolean[]>` stores opponent completion by level; a boolean array tracks the three opponents for each level.
- `GameLevel.java` — `List<Opponent>` stores the opponents belonging to a level.
- `PickleBallHomeScreen.java` — `ArrayList` stores game entities; `HashMap` maps menu actions to handlers and button hitboxes; `ArrayDeque` stores recent trail points.
- `PickleSmash.java` — `HashSet` stores pressed keys without duplicates; lists store match callouts and effects.
- `AssetLoader.java` — `Queue` and `ArrayDeque` support breadth-first directory traversal; lists collect sprite-frame bands.
- `BarangayOpponentSprites.java` — a FIFO queue performs flood fill to find connected sprite-pixel components.
- `MapLayoutStore.java` — a list stores map-layout entries while they are loaded and saved.
- `TileMap.java` — two-dimensional arrays represent tile layers; lists store road definitions; nested loops scan grid cells.

## Tree data structures

No tree data structure (such as a binary tree, `TreeMap`, or `TreeSet`) is used in these examples. The trees visible on the game map are visual assets, not a tree data structure. The queue-based directory search and pixel flood fill are the implemented traversal examples.

For a plain-text concept-to-file list, see `OOP_DSA_File_List.txt`.

## Original source location

The original files are in `src/`. Compare these copies with those files when studying a topic; make gameplay changes in `src/`, not in this reference folder.
