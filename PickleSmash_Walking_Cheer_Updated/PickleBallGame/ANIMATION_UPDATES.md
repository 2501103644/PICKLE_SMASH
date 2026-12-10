# Pickle Smash — Walking & Crowd Animation Update

This update keeps the project in its Home Screen / live-preview stage. The rally still runs automatically behind the Home, Avatar, and Credits screens. No PLAY press is required to see the court demo.

## Player walking animation

- Added four separate walking frames for the red player and four for the blue player.
- The walk cycle advances every 0.12 seconds while the player is actually changing position.
- When a player stops, the animation returns to the idle pose.
- A ready pose can replace the walk pose when the ball is approaching.
- A confirmed paddle hit has the highest priority, so the swing pose interrupts the walk cycle and plays only after contact.
- The blue walking frames are oriented to match the original blue idle artwork; the existing right-player horizontal flip turns the player toward the net.
- Red jersey tinting also applies to the red walk frames when changing avatar presets.

## Crowd animation

The animated crowd overlay has been removed. Spectators painted into the court background remain static.

## Opponent animations

- The blue opponent uses the original idle pose from `spritesheet.png` on the home screen. Training Court uses the idle, walking, ready, and swing poses from `assets/gameplay_opponent.png`.
- The sprite sheet's white background is removed and its four pose rows are sliced when the game loads. Training Court selects walking, ready, and swing animations from the opponent's movement and rally state; AI and collision behavior are unchanged.

## Gameplay ball

- Training Court displays the supplied ball sprite during play, animating its eight flight frames while the rally is active and using a flight frame while waiting to serve.
- The ball visibly arcs between hits, casts a shadow that stays on the court, and bounces on each landing; the sheet's star frame marks paddle, court, and net impacts.
- Male player and opponent serves play their matching serving animations before the ball launches. Female players use the five-frame `assets/femaleserving.png` sequence; its dark sheet background is removed while preserving each frame's spacing and proportions.
- Female left-click hits and right-click smashes use separate ordered pose sequences from the eight-frame `assets/femaleswing.png` sheet. Frame cuts follow the artwork gaps to exclude neighboring poses; the overlapping left-edge fragment in the smash follow-through is cleared without shifting the character. Both sequences finish on the recovery pose before returning to idle.
- Singles rules now govern Training Court rallies, including serve and return bounces, legal service courts, kitchen volleys, faults, and side-out scoring. The simplified 2D ball movement still does not model true 3D height or drop-serve mechanics.

## New assets

`assets/` now contains:

- `walk_red_0.png` through `walk_red_3.png`
- `walk_blue_0.png` through `walk_blue_3.png`
- `gameplay_opponent.png` — source sheet for the blue opponent's Training Court animations
- `gameplay_ball_animation.png` — eight flight frames and an impact effect for the Training Court ball
- `player_serve.png` — five-frame player serve animation used during actual matches
- `opponent_serve.png` — six-frame opponent serve animation

The walk frames are already cropped and saved as transparent PNGs. The opponent sheet is cleaned and sliced into transparent poses when the game loads. Keep the walk-frame file names unchanged because `PickleBallHomeScreen.java` loads them by name.

## Tuning the animation

In `SpriteAnimator.update(double dt)`, change `0.12` to make player steps faster or slower. A smaller number makes the walk cycle faster.


## Run in VS Code

Open the inner `PickleBallGame` folder, then run:

```bash
javac -encoding UTF-8 -d bin src/*.java
java -cp bin PickleBallHomeScreen
```
