import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.locks.LockSupport;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.*;

/**
 * ============================================================================
 * PICKLE SMASH — WALKABLE TILE-BASED TOWN MAP (JAVA 2D / SWING)
 * ============================================================================
 * Features:
 * - 64 x 36 world made from separate 32-pixel ground, road, and water layers
 * - Connected training, Barangay, residential, plaza, city, church, farm, and
 * provincial districts using the supplied map asset pack
 * - Walkable 4-directional character (WASD / Arrow Keys)
 * - Smooth Zoomed-In Follow Camera (Mouse Wheel or +/- to zoom, M for Full Map)
 * - Interactive Landmark Inspection ([E] or [SPACE])
 *
 * Compile & Run:
 * See the project README for the full javac and Main launch commands.
 * ============================================================================
 */
public class PickleSmashCityMap extends JPanel
        implements Runnable, KeyListener, MouseWheelListener, MouseMotionListener, MouseListener {
    private static final double REWARD_EXPERIENCE_ANIMATION_SECONDS = 1.5;

    private enum Scene {
        TOWN_MAP,
        TRAINING_COURT,
        LEVEL_SELECT,
        REWARD,
        SHOP
    }

    private static final Logger LOGGER = Logger.getLogger(PickleSmashCityMap.class.getName());

    // ------------------------------------------------------------------------
    // 1. HD WORLD & VIEWPORT CONSTANTS (16:9 FULL HD ASPECT RATIO)
    // ------------------------------------------------------------------------
    public static final int WORLD_WIDTH = TileMap.WORLD_WIDTH;
    public static final int WORLD_HEIGHT = TileMap.WORLD_HEIGHT;
    public static final int WINDOW_WIDTH = 1280;
    public static final int WINDOW_HEIGHT = 720;
    private static final String[][] LEVEL_OPPONENT_NAMES = {
            { "Steve", "Jamy", "William" },
            { "Vlad", "Julaysa", "Jai" },
            { "Dex", "Lexie", "Manny" }
    };

    private static String getMapOpponentName(GameLevel level, int opponentIndex) {
        if (level == null || opponentIndex < 1 || opponentIndex > 3) {
            return "";
        }
        int nameRow = level.ordinal() - 1;
        if (nameRow < 0 || nameRow >= LEVEL_OPPONENT_NAMES.length) {
            return level.getOpponent(opponentIndex).getName();
        }
        return LEVEL_OPPONENT_NAMES[nameRow][opponentIndex - 1];
    }

    // Pre-rendered terrain, roads, and river tiles
    private BufferedImage worldBaseCache;
    private final TileMap tileMap = new TileMap();
    private final MapAssetRegistry mapAssets;
    private final BufferedImage[] levelSelectionTrophies = new BufferedImage[4];
    private final BufferedImage[] levelSelectionCourts = new BufferedImage[4];
    private final BufferedImage[][] levelSelectionCharacters = new BufferedImage[4][3];
    private final BufferedImage[][] lockedLevelSelectionCharacters = new BufferedImage[4][3];
    private long mapLayoutModified = Long.MIN_VALUE;
    private long mapLayoutLength = -1;
    private long lastMapLayoutCheck;
    private BufferedImage[][][] basePlayerAnimationSprites;
    private BufferedImage[][][] baseFemalePlayerAnimationSprites;
    private BufferedImage[][][] playerAnimationSprites;
    private Color playerJerseyColor = new Color(220, 38, 38);
    private boolean femalePlayerSelected;

    // Game loop state
    private Thread gameThread;
    private volatile boolean running = false;
    private double animTime = 0.0;
    private Runnable exitAction;
    private final ButtonSound buttonHoverSound;
    private final ButtonSound buttonClickSound;
    private final BackgroundMusic backgroundMusic;
    private final BackgroundMusic matchBackgroundMusic;
    private final int soundEffectsVolume;
    private final boolean ownsButtonSounds;
    private final Rectangle backButtonBounds = new Rectangle(16, 16, 118, 46);
    private final Rectangle dialoguePlayButtonBounds = new Rectangle();
    private final Rectangle dialogueNextButtonBounds = new Rectangle();
    private final Rectangle dialogueSkipButtonBounds = new Rectangle();
    private final Rectangle levelSelectionCloseButtonBounds = new Rectangle();
    private final Rectangle levelSelectionPlayButtonBounds = new Rectangle();
    private final Rectangle interactionButtonBounds = new Rectangle();
    private final Rectangle[] opponentSelectionCardBounds = {
            new Rectangle(), new Rectangle(), new Rectangle()
    };
    private final Rectangle[] rewardButtonBounds = {
            new Rectangle(), new Rectangle(), new Rectangle()
    };
    private boolean backButtonHovered = false;
    private String hoveredButtonId;
    private FocusAdapter focusLossListener;

    // ------------------------------------------------------------------------
    // 2. CAMERA STATE (SMOOTH ZOOM-IN & CHARACTER TRACKING)
    // ------------------------------------------------------------------------
    private double camX = 620;
    private double camY = 300;
    private double camZoom = 1.75; // Default zoomed-in close-up scale
    private double targetZoom = 1.75;
    private double savedZoom = 1.75;
    private boolean fullMapOverview = false;

    // Optional mouse drag panning when in Full Map Overview
    private boolean isDraggingCam = false;
    private int lastMouseX, lastMouseY;

    // ------------------------------------------------------------------------
    // 3. WALKABLE CHARACTER STATE
    // ------------------------------------------------------------------------
    private double playerX = 620;
    private double playerY = 300;
    private int playerSpriteWidth;
    private int playerSpriteHeight = 80;
    private int playerDir = 0; // 0=Down, 1=Up, 2=Left, 3=Right
    private double walkAnimTimer = 0.0;
    private boolean isMoving = false;
    private String playerProfileName = "PADDLE PRO";
    private final PlayerProgress playerProgress;
    private final ProgressSaveManager progressSaveManager;
    private final PlayerData playerData;
    private String progressStatusMessage = "";

    // Input flags
    private boolean keyUp, keyDown, keyLeft, keyRight, keySpaceDown;

    // ------------------------------------------------------------------------
    // 4. WORLD ENTITIES, COLLISION & INTERACTIVE LANDMARKS
    // ------------------------------------------------------------------------
    private final List<Rectangle2D.Double> solidColliders = new ArrayList<>();
    private final List<WorldProp> depthSortedProps = new ArrayList<>();
    private final List<Landmark> landmarks = new ArrayList<>();
    private final List<Landmark> npcLandmarks = new ArrayList<>();
    private final List<PinBanner> pinBanners = new ArrayList<>();

    private Landmark nearbyLandmark = null;
    private Landmark activeDialogue = null;
    private final BackgroundMusic npcTypingSound =
            new BackgroundMusic("audio/npc_typing.wav", false);
    private boolean npcTypingAudioActive;
    private volatile Scene currentScene = Scene.TOWN_MAP;
    private int selectedLevelRow = GameLevel.TRAINING.ordinal();
    private int selectedOpponentIndex = 1;
    private String selectedCourtBackgroundAsset;
    private TrainingCourt trainingCourt;
    private PlayerProgress.VictoryResult lastMatchResult;
    private GameLevel lastMatchLevel;
    private int lastMatchOpponentIndex;
    private boolean lastMatchWasTutorial;
    private boolean rewardExperienceAnimating;
    private double rewardExperienceAnimationElapsed;
    private long rewardExperienceAnimationStart;
    private long rewardExperienceAnimationEnd;
    private int dialoguePageIndex = 0;
    private int dialogueTypedCharacters = 0;
    private double dialogueTypeTimer = 0.0;
    private boolean storylineIntroDialogue;
    private boolean adminVisible;
    private String adminInput = "";
    private String adminStatus = "TAB / CTRL+0: ADMIN COMMANDS";

    // Helper data structures
    private static class Landmark {
        final String title;
        final String zoneTag;
        final String description;
        final String portraitAssetKey;
        final String[] dialoguePages;
        final double interactX;
        final double interactY;
        final double radius;
        final boolean npc;
        final double indicatorWidth;
        final double indicatorHeight;

        Landmark(String title, String zoneTag, String description, double x, double y, double r) {
            this(title, zoneTag, description, null, null, x, y, r, false, 0, 0);
        }

        Landmark(String title, String zoneTag, String description, String portraitAssetKey,
                String[] dialoguePages, double x, double y, double r,
                boolean npc, double indicatorWidth, double indicatorHeight) {
            this.title = title;
            this.zoneTag = zoneTag;
            this.description = description;
            this.portraitAssetKey = portraitAssetKey;
            this.dialoguePages = dialoguePages;
            this.interactX = x;
            this.interactY = y;
            this.radius = r;
            this.npc = npc;
            this.indicatorWidth = indicatorWidth;
            this.indicatorHeight = indicatorHeight;
        }
    }

    private static class PinBanner {
        final String label;
        final double x;
        final double y;

        PinBanner(String label, double x, double y) {
            this.label = label;
            this.x = x;
            this.y = y;
        }
    }

    @FunctionalInterface
    private interface PropRenderer {
        void draw(Graphics2D g, double time);
    }

    private static class WorldProp {
        final double sortY;
        final PropRenderer renderer;

        WorldProp(double sortY, PropRenderer renderer) {
            this.sortY = sortY;
            this.renderer = renderer;
        }
    }

    // ------------------------------------------------------------------------
    // 5. CONSTRUCTOR & INITIALIZATION
    // ------------------------------------------------------------------------
    public PickleSmashCityMap() {
        this(new ButtonSound("audio/bubble_pop.wav"),
                new ButtonSound("audio/retro_click.wav"), null, null, 100, true);
    }

    public PickleSmashCityMap(ButtonSound buttonHoverSound, ButtonSound buttonClickSound) {
        this(buttonHoverSound, buttonClickSound, null, null, 100, false);
    }

    public PickleSmashCityMap(
            ButtonSound buttonHoverSound, ButtonSound buttonClickSound,
            BackgroundMusic backgroundMusic, int soundEffectsVolume) {
        this(buttonHoverSound, buttonClickSound, backgroundMusic, null, soundEffectsVolume, false);
    }

    public PickleSmashCityMap(
            ButtonSound buttonHoverSound, ButtonSound buttonClickSound,
            BackgroundMusic backgroundMusic, BackgroundMusic matchBackgroundMusic,
            int soundEffectsVolume) {
        this(buttonHoverSound, buttonClickSound, backgroundMusic, matchBackgroundMusic,
                soundEffectsVolume, false);
    }

    private PickleSmashCityMap(
            ButtonSound buttonHoverSound, ButtonSound buttonClickSound,
            BackgroundMusic backgroundMusic, BackgroundMusic matchBackgroundMusic,
            int soundEffectsVolume, boolean ownsButtonSounds) {
        this.buttonHoverSound = Objects.requireNonNull(buttonHoverSound, "buttonHoverSound");
        this.buttonClickSound = Objects.requireNonNull(buttonClickSound, "buttonClickSound");
        this.backgroundMusic = backgroundMusic;
        this.matchBackgroundMusic = matchBackgroundMusic;
        this.soundEffectsVolume = Math.max(0, Math.min(100, soundEffectsVolume));
        this.ownsButtonSounds = ownsButtonSounds;
        progressSaveManager = new ProgressSaveManager();
        PlayerProgress loadedProgress;
        try {
            loadedProgress = progressSaveManager.load();
        } catch (IOException ex) {
            LOGGER.log(Level.SEVERE, "Could not load player progression.", ex);
            loadedProgress = new PlayerProgress();
            progressStatusMessage = "PROGRESS SAVE COULD NOT BE LOADED.";
        }
        playerProgress = loadedProgress;
        playerData = new PlayerData(playerProgress, progressSaveManager);
        npcTypingSound.setVolume(75);
        setPreferredSize(new Dimension(WINDOW_WIDTH, WINDOW_HEIGHT));
        setBackground(new Color(12, 20, 36));
        setFocusable(true);
        setFocusTraversalKeysEnabled(false);
        mapAssets = new MapAssetRegistry();
        loadLevelSelectionAssets();
        loadPlayerSprites();
        applyEquippedCharacter();
        buildWorldData();
        respawnAtTrainingBuilding();
        bakeStaticHDWorldLayer();

        camX = playerX;
        camY = playerY;
    }

    @Override
    public void addNotify() {
        super.addNotify();
        addKeyListener(this);
        addMouseWheelListener(this);
        addMouseMotionListener(this);
        addMouseListener(this);
        focusLossListener = new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                clearMovementInput();
            }
        };
        addFocusListener(focusLossListener);
    }

    @Override
    public void removeNotify() {
        removeKeyListener(this);
        removeMouseWheelListener(this);
        removeMouseMotionListener(this);
        removeMouseListener(this);
        if (focusLossListener != null) {
            removeFocusListener(focusLossListener);
            focusLossListener = null;
        }
        super.removeNotify();
    }

    private void respawnAtTrainingBuilding() {
        double x = 180;
        double y = 58;
        double width = 369;
        double height = 171;
        int rotationDegrees = 0;
        boolean foundTrainingBuilding = false;
        MapLayoutStore.Entry playerEntry = null;

        List<MapLayoutStore.Entry> layout = MapLayoutStore.load();
        if (layout != null) {
            for (MapLayoutStore.Entry entry : layout) {
                if (MapLayoutStore.PLAYER_CHARACTER_ASSET_KEY.equals(entry.assetKey)) {
                    playerEntry = entry;
                } else if ("training_building".equals(entry.assetKey)
                        && entry.width > 0 && entry.height > 0 && !foundTrainingBuilding) {
                    x = entry.x;
                    y = entry.y;
                    width = entry.width;
                    height = entry.height;
                    rotationDegrees = entry.rotationDegrees;
                    foundTrainingBuilding = true;
                }
            }
        }

        if (playerEntry != null) {
            playerSpriteWidth = Math.max(1, playerEntry.width);
            playerSpriteHeight = Math.max(1, playerEntry.height);
            playerX = playerEntry.x + playerSpriteWidth / 2.0;
            playerY = playerEntry.y + playerSpriteHeight;
        } else {
            double radians = Math.toRadians(rotationDegrees);
            double rotatedHeight = Math.abs(width * Math.sin(radians))
                    + Math.abs(height * Math.cos(radians));
            playerSpriteWidth = 0;
            playerSpriteHeight = 80;
            playerX = x + width / 2.0;
            playerY = y + height / 2.0 + rotatedHeight / 2.0 + 32.0;
        }
        playerDir = 0;
        walkAnimTimer = 0.0;
        isMoving = false;
    }

    private void loadPlayerSprites() {
        BufferedImage spriteSheet = AssetLoader.loadImage("map/character/player_walk_sheet");
        if (spriteSheet == null) {
            throw new IllegalStateException("Could not load assets/map/character/player_walk_sheet.png");
        }

        int[][] animationRows = {
                { 68, 200 },
                { 240, 380 }
        };
        int[][] directionColumns = {
                { 80, 344 },
                { 355, 620 },
                { 625, 890 },
                { 900, 1152 }
        };
        int[] sheetDirectionByPlayerDirection = { 0, 1, 2, 3 };
        basePlayerAnimationSprites = new BufferedImage[animationRows.length][4][];

        for (int animation = 0; animation < animationRows.length; animation++) {
            for (int direction = 0; direction < sheetDirectionByPlayerDirection.length; direction++) {
                int[] column = directionColumns[sheetDirectionByPlayerDirection[direction]];
                basePlayerAnimationSprites[animation][direction] = extractCharacterFrames(
                        spriteSheet, animationRows[animation][0], animationRows[animation][1],
                        column[0], column[1]);
            }
        }
        BufferedImage femaleSpriteSheet = AssetLoader.loadImage("female_animation2");
        if (femaleSpriteSheet == null) {
            throw new IllegalStateException("Could not load assets/female_animation2.png");
        }
        baseFemalePlayerAnimationSprites = extractFemaleAnimationSprites(femaleSpriteSheet);
        setPlayerJerseyColor(new Color(220, 38, 38));
    }

    static BufferedImage[][][] extractFemaleAnimationSprites(BufferedImage sheet) {
        if (sheet == null || sheet.getWidth() < 1152 || sheet.getHeight() < 768) {
            throw new IllegalArgumentException(
                    "Female animation sheets must be at least 1152 by 768 pixels.");
        }

        int[][] animationRows = {
                { 68, 196 },
                { 238, 375 }
        };
        double scaleY = sheet.getHeight() / 768.0;
        double scaleX = sheet.getWidth() / 1152.0;
        BufferedImage[][][] frames = new BufferedImage[animationRows.length][4][4];
        int maxFrameWidth = 0;
        int maxFrameHeight = 0;
        double[][] frameCenters = {
                { 107, 174, 238, 303 },
                { 386, 450, 513, 576 },
                { 663, 726, 790, 853 },
                { 932, 996, 1058, 1120 }
        };

        for (int animation = 0; animation < animationRows.length; animation++) {
            int top = (int) Math.round(animationRows[animation][0] * scaleY);
            int bottom = (int) Math.round(animationRows[animation][1] * scaleY);
            for (int direction = 0; direction < 4; direction++) {
                for (int frame = 0; frame < 4; frame++) {
                    int sheetFrame = direction * 4 + frame;
                    double[] centers = frameCenters[direction];
                    double cellLeft = frame == 0
                            ? centers[0] - (centers[1] - centers[0]) / 2.0
                            : (centers[frame - 1] + centers[frame]) / 2.0;
                    double cellRight = frame == 3
                            ? centers[3] + (centers[3] - centers[2]) / 2.0
                            : (centers[frame] + centers[frame + 1]) / 2.0;
                    int left = (int) Math.round(cellLeft * scaleX);
                    int right = (int) Math.round(cellRight * scaleX);
                    int minX = right;
                    int maxX = left - 1;
                    int minY = bottom;
                    int maxY = top - 1;

                    for (int y = top; y < bottom; y++) {
                        for (int x = left; x < right; x++) {
                            if (!isSheetBackground(sheet.getRGB(x, y))) {
                                minX = Math.min(minX, x);
                                maxX = Math.max(maxX, x);
                                minY = Math.min(minY, y);
                                maxY = Math.max(maxY, y);
                            }
                        }
                    }
                    if (maxX < minX || maxY < minY) {
                        throw new IllegalStateException(
                                "Female animation frame " + sheetFrame + " is empty.");
                    }

                    int cropLeft = Math.max(left, minX - 2);
                    int cropTop = Math.max(top, minY - 2);
                    int cropRight = Math.min(right, maxX + 3);
                    int cropBottom = Math.min(bottom, maxY + 3);
                    BufferedImage cropped = sheet.getSubimage(
                            cropLeft, cropTop, cropRight - cropLeft, cropBottom - cropTop);
                    BufferedImage character = removeSheetBackground(cropped);
                    frames[animation][direction][frame] = character;
                    maxFrameWidth = Math.max(maxFrameWidth, character.getWidth());
                    maxFrameHeight = Math.max(maxFrameHeight, character.getHeight());
                }
            }
        }

        for (int animation = 0; animation < frames.length; animation++) {
            for (int direction = 0; direction < frames[animation].length; direction++) {
                for (int frame = 0; frame < frames[animation][direction].length; frame++) {
                    BufferedImage character = frames[animation][direction][frame];
                    BufferedImage aligned = new BufferedImage(
                            maxFrameWidth, maxFrameHeight, BufferedImage.TYPE_INT_ARGB);
                    Graphics2D graphics = aligned.createGraphics();
                    graphics.drawImage(character,
                            (maxFrameWidth - character.getWidth()) / 2,
                            (maxFrameHeight - character.getHeight()) / 2, null);
                    graphics.dispose();
                    frames[animation][direction][frame] = aligned;
                }
            }
        }
        return frames;
    }

    static BufferedImage[][][] extractPlayerAnimationSprites(BufferedImage spriteSheet) {
        if (spriteSheet == null || spriteSheet.getWidth() < 1152 || spriteSheet.getHeight() < 380) {
            throw new IllegalArgumentException(
                    "Player animation sheets must be at least 1152 by 380 pixels and use the game animation layout.");
        }

        int[][] animationRows = { { 68, 200 }, { 240, 380 } };
        int[][] directionColumns = {
                { 80, 344 }, { 355, 620 }, { 625, 890 }, { 900, 1152 }
        };
        BufferedImage[][][] frames = new BufferedImage[animationRows.length][directionColumns.length][];
        for (int animation = 0; animation < animationRows.length; animation++) {
            for (int direction = 0; direction < directionColumns.length; direction++) {
                int[] column = directionColumns[direction];
                frames[animation][direction] = extractCharacterFrames(
                        spriteSheet, animationRows[animation][0], animationRows[animation][1],
                        column[0], column[1]);
            }
        }
        return frames;
    }

    private void loadLevelSelectionAssets() {
        levelSelectionTrophies[0] = requireLevelSelectionImage("champion_trophy");
        levelSelectionTrophies[1] = requireLevelSelectionImage("silver_trophy");
        levelSelectionTrophies[2] = requireLevelSelectionImage("bronze_trophy");
        levelSelectionTrophies[3] = levelSelectionTrophies[0];
        for (GameLevel level : GameLevel.values()) {
            BufferedImage court = AssetLoader.loadImage(level.getCourtAsset());
            if (court == null) {
                throw new IllegalStateException(
                        "Could not load assets/" + level.getCourtAsset() + ".png");
            }
            levelSelectionCourts[level.ordinal()] = court;
        }
        BufferedImage characterSheet = requireLevelSelectionImage("champion_characters_sheet");
        if (characterSheet.getWidth() < 960 || characterSheet.getHeight() < 768) {
            throw new IllegalStateException("Barangay champion character sheet must be at least 960x768 pixels.");
        }

        int[] sheetRowOffsets = { 0, 0, 240, 480 };
        for (int levelRow = 0; levelRow < levelSelectionCharacters.length; levelRow++) {
            int sourceY = sheetRowOffsets[levelRow];
            for (int character = 0; character < levelSelectionCharacters[levelRow].length; character++) {
                int sourceX = 192 + character * 256;
                BufferedImage opponentCrop = characterSheet.getSubimage(
                        sourceX, sourceY, 256, 256);
                BufferedImage opponent = cleanOpponentCrop(opponentCrop);
                levelSelectionCharacters[levelRow][character] = opponent;
                lockedLevelSelectionCharacters[levelRow][character] =
                        createLockedOpponentSprite(opponent);
            }
        }

    }

    static BufferedImage cleanOpponentCrop(BufferedImage source) {
        int width = source.getWidth();
        int height = source.getHeight();
        int[] pixels = source.getRGB(0, 0, width, height, null, 0, width);
        int[] componentLabels = new int[pixels.length];
        int[] queue = new int[pixels.length];
        List<Boolean> componentsTouchingEdge = new ArrayList<>();
        int largestComponentId = 0;
        int largestComponentSize = 0;

        for (int start = 0; start < pixels.length; start++) {
            if ((pixels[start] >>> 24) == 0 || componentLabels[start] != 0) {
                continue;
            }
            int componentId = componentsTouchingEdge.size() + 1;
            int queueHead = 0;
            int queueTail = 0;
            int componentSize = 0;
            boolean touchesEdge = false;
            queue[queueTail++] = start;
            componentLabels[start] = componentId;

            while (queueHead < queueTail) {
                int index = queue[queueHead++];
                componentSize++;
                int x = index % width;
                int y = index / width;
                touchesEdge |= x == 0 || x == width - 1 || y == 0 || y == height - 1;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        if (dx == 0 && dy == 0) {
                            continue;
                        }
                        int neighborX = x + dx;
                        int neighborY = y + dy;
                        if (neighborX < 0 || neighborX >= width
                                || neighborY < 0 || neighborY >= height) {
                            continue;
                        }
                        int neighbor = neighborY * width + neighborX;
                        if ((pixels[neighbor] >>> 24) != 0
                                && componentLabels[neighbor] == 0) {
                            componentLabels[neighbor] = componentId;
                            queue[queueTail++] = neighbor;
                        }
                    }
                }
            }

            componentsTouchingEdge.add(touchesEdge);
            if (componentSize > largestComponentSize) {
                largestComponentSize = componentSize;
                largestComponentId = componentId;
            }
        }

        if (largestComponentId == 0) {
            throw new IllegalArgumentException("Opponent sprite crop contains no visible pixels.");
        }

        for (int index = 0; index < pixels.length; index++) {
            int componentId = componentLabels[index];
            if (componentId != 0 && componentId != largestComponentId
                    && componentsTouchingEdge.get(componentId - 1)) {
                pixels[index] &= 0x00FFFFFF;
            }
        }

        BufferedImage cleaned = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        cleaned.setRGB(0, 0, width, height, pixels, 0, width);
        return cleaned;
    }

    private BufferedImage createLockedOpponentSprite(BufferedImage source) {
        BufferedImage locked = new BufferedImage(
                source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < source.getHeight(); y++) {
            for (int x = 0; x < source.getWidth(); x++) {
                int pixel = source.getRGB(x, y);
                int alpha = (pixel >>> 24) * 210 / 255;
                int red = (pixel >>> 16) & 0xFF;
                int green = (pixel >>> 8) & 0xFF;
                int blue = pixel & 0xFF;
                int gray = ((red * 30 + green * 59 + blue * 11) / 100) * 55 / 100 + 45;
                locked.setRGB(x, y, (alpha << 24) | (gray << 16) | (gray << 8) | gray);
            }
        }
        return locked;
    }

    private BufferedImage requireLevelSelectionImage(String assetName) {
        BufferedImage image = AssetLoader.loadImage("levels/barangay/" + assetName);
        if (image == null) {
            throw new IllegalStateException("Could not load assets/levels/barangay/" + assetName + ".png");
        }
        return image;
    }

    static BufferedImage[] extractPlayerIdleFrames(BufferedImage sheet) {
        return extractCharacterFrames(sheet, 68, 200, 80, 344);
    }

    private static BufferedImage[] extractCharacterFrames(
            BufferedImage sheet, int top, int bottom, int left, int right) {
        List<int[]> bands = new ArrayList<>();
        int bandStart = -1;
        for (int x = left; x < right; x++) {
            int differentPixels = 0;
            for (int y = top; y < bottom; y++) {
                if (!isSheetBackground(sheet.getRGB(x, y))) {
                    differentPixels++;
                }
            }
            boolean active = differentPixels >= 20;
            if (active && bandStart < 0) {
                bandStart = x;
            } else if (!active && bandStart >= 0) {
                addFrameBand(bands, bandStart, x - 1);
                bandStart = -1;
            }
        }
        if (bandStart >= 0) {
            addFrameBand(bands, bandStart, right - 1);
        }
        if (bands.size() < 3 || bands.size() > 4) {
            throw new IllegalStateException(
                    "Could not identify the character frames in the city-map sprite sheet.");
        }

        BufferedImage[] frames = new BufferedImage[bands.size()];
        int maxFrameWidth = 0;
        int maxFrameHeight = 0;
        Rectangle[] bounds = new Rectangle[bands.size()];
        for (int frame = 0; frame < bands.size(); frame++) {
            int minY = bottom;
            int maxY = top - 1;
            int minX = bands.get(frame)[0];
            int maxX = bands.get(frame)[1];
            for (int y = top; y < bottom; y++) {
                for (int x = minX; x <= maxX; x++) {
                    if (!isSheetBackground(sheet.getRGB(x, y))) {
                        minY = Math.min(minY, y);
                        maxY = Math.max(maxY, y);
                    }
                }
            }
            if (maxY < minY) {
                throw new IllegalStateException("The city-map sprite sheet contains an empty character frame.");
            }
            bounds[frame] = new Rectangle(minX, minY, maxX - minX + 1, maxY - minY + 1);
            maxFrameWidth = Math.max(maxFrameWidth, bounds[frame].width);
            maxFrameHeight = Math.max(maxFrameHeight, bounds[frame].height);
        }

        for (int frame = 0; frame < bounds.length; frame++) {
            Rectangle frameBounds = bounds[frame];
            BufferedImage cropped = sheet.getSubimage(
                    frameBounds.x, frameBounds.y, frameBounds.width, frameBounds.height);
            BufferedImage transparentFrame = removeSheetBackground(cropped);
            BufferedImage alignedFrame = new BufferedImage(
                    maxFrameWidth, maxFrameHeight, BufferedImage.TYPE_INT_ARGB);
            Graphics2D frameGraphics = alignedFrame.createGraphics();
            frameGraphics.drawImage(transparentFrame,
                    (maxFrameWidth - frameBounds.width) / 2,
                    maxFrameHeight - frameBounds.height, null);
            frameGraphics.dispose();
            frames[frame] = alignedFrame;
        }
        return frames;
    }

    private static void addFrameBand(List<int[]> bands, int start, int end) {
        if (end - start + 1 >= 18) {
            bands.add(new int[] { start, end });
        }
    }

    private static BufferedImage removeSheetBackground(BufferedImage source) {
        int width = source.getWidth();
        int height = source.getHeight();
        BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        boolean[] visited = new boolean[width * height];
        int[] queue = new int[width * height];
        int queueEnd = 0;

        for (int x = 0; x < width; x++) {
            queueEnd = enqueueBackgroundPixel(source, visited, queue, queueEnd, x, 0);
            queueEnd = enqueueBackgroundPixel(source, visited, queue, queueEnd, x, height - 1);
        }
        for (int y = 1; y < height - 1; y++) {
            queueEnd = enqueueBackgroundPixel(source, visited, queue, queueEnd, 0, y);
            queueEnd = enqueueBackgroundPixel(source, visited, queue, queueEnd, width - 1, y);
        }

        for (int cursor = 0; cursor < queueEnd; cursor++) {
            int x = queue[cursor] % width;
            int y = queue[cursor] / width;
            if (x > 0) {
                queueEnd = enqueueBackgroundPixel(source, visited, queue, queueEnd, x - 1, y);
            }
            if (x + 1 < width) {
                queueEnd = enqueueBackgroundPixel(source, visited, queue, queueEnd, x + 1, y);
            }
            if (y > 0) {
                queueEnd = enqueueBackgroundPixel(source, visited, queue, queueEnd, x, y - 1);
            }
            if (y + 1 < height) {
                queueEnd = enqueueBackgroundPixel(source, visited, queue, queueEnd, x, y + 1);
            }
        }

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (!visited[y * width + x]) {
                    result.setRGB(x, y, source.getRGB(x, y));
                }
            }
        }
        return result;
    }

    private static int enqueueBackgroundPixel(
            BufferedImage source, boolean[] visited, int[] queue,
            int queueEnd, int x, int y) {
        int index = y * source.getWidth() + x;
        if (!visited[index] && isSheetBackground(source.getRGB(x, y))) {
            visited[index] = true;
            queue[queueEnd++] = index;
        }
        return queueEnd;
    }

    private static boolean isSheetBackground(int pixel) {
        if ((pixel >>> 24) == 0) {
            return true;
        }
        int red = (pixel >>> 16) & 0xFF;
        int green = (pixel >>> 8) & 0xFF;
        int blue = pixel & 0xFF;
        return Math.min(red, Math.min(green, blue)) >= 185
                && Math.max(red, Math.max(green, blue))
                        - Math.min(red, Math.min(green, blue)) <= 22;
    }

    public void setPlayerJerseyColor(Color jerseyColor) {
        if (jerseyColor == null) {
            throw new IllegalArgumentException("Jersey color cannot be null.");
        }
        playerJerseyColor = jerseyColor;
        refreshPlayerAnimationSprites();
    }

    public void setPlayerFemale(boolean female) {
        femalePlayerSelected = female;
        refreshPlayerAnimationSprites();
    }

    private void refreshPlayerAnimationSprites() {
        if (femalePlayerSelected) {
            playerAnimationSprites = new BufferedImage[baseFemalePlayerAnimationSprites.length][][];
            for (int animation = 0; animation < baseFemalePlayerAnimationSprites.length; animation++) {
                playerAnimationSprites[animation] = new BufferedImage[baseFemalePlayerAnimationSprites[animation].length][];
                for (int direction = 0; direction < baseFemalePlayerAnimationSprites[animation].length; direction++) {
                    playerAnimationSprites[animation][direction] = new BufferedImage[baseFemalePlayerAnimationSprites[animation][direction].length];
                    for (int frame = 0; frame < baseFemalePlayerAnimationSprites[animation][direction].length; frame++) {
                        playerAnimationSprites[animation][direction][frame] = AssetLoader.tintRedJersey(
                                baseFemalePlayerAnimationSprites[animation][direction][frame],
                                playerJerseyColor);
                    }
                }
            }
            return;
        }

        playerAnimationSprites = new BufferedImage[basePlayerAnimationSprites.length][][];
        for (int animation = 0; animation < basePlayerAnimationSprites.length; animation++) {
            playerAnimationSprites[animation] = new BufferedImage[basePlayerAnimationSprites[animation].length][];
            for (int direction = 0; direction < basePlayerAnimationSprites[animation].length; direction++) {
                playerAnimationSprites[animation][direction] = new BufferedImage[basePlayerAnimationSprites[animation][direction].length];
                for (int frame = 0; frame < basePlayerAnimationSprites[animation][direction].length; frame++) {
                    playerAnimationSprites[animation][direction][frame] = AssetLoader.tintRedJersey(
                            basePlayerAnimationSprites[animation][direction][frame], playerJerseyColor);
                }
            }
        }
    }

    public void setPlayerProfileName(String profileName) {
        if (profileName == null || profileName.isEmpty()) {
            throw new IllegalArgumentException("Player profile name cannot be empty.");
        }
        playerProfileName = profileName;
    }

    void showStorylineIntro() {
        for (Landmark npc : npcLandmarks) {
            if ("npc_blue_headband".equals(npc.portraitAssetKey)) {
                openDialogue(npc);
                storylineIntroDialogue = true;
                return;
            }
        }

        String[] dialoguePages = getNpcDialoguePages("npc_blue_headband");
        openDialogue(new Landmark(
                mapAssets.getNpcDisplayName("npc_blue_headband"),
                "TRAINING DISTRICT",
                dialoguePages[0],
                "npc_blue_headband",
                dialoguePages,
                playerX,
                playerY,
                0,
                true,
                0,
                0));
        storylineIntroDialogue = true;
    }

    /**
     * Configures all buildings, trees, collisions, pins, and interactive landmarks
     * to match the exact layout of the Pickle Smash town & city map.
     */
    private void buildWorldData() {
        solidColliders.clear();
        depthSortedProps.clear();
        landmarks.clear();
        pinBanners.clear();

        addMapSpriteProp("training_building", 180, 58, 369, 171, 229);
        addBuildingCollision(292, 105, 150, 88, 52);
        pinBanners.add(new PinBanner("TRAINING CAMPUS", 365, 85));
        landmarks.add(new Landmark(
                "TRAINING CAMPUS", "TRAINING DISTRICT",
                "The town's pickleball training campus.", 500, 268, 100));

        addMapSpriteProp("barangay_hall", 750, 58, 430, 193, 251);
        addBuildingCollision(827, 108, 274, 100, 56);
        pinBanners.add(new PinBanner("BARANGAY LEVEL", 985, 115));
        addWavingFlagProp(782, 118, 74);
        landmarks.add(new Landmark(
                "BARANGAY HALL", "BARANGAY LEVEL",
                "The barangay hall and nearby homes.", 1070, 270, 100));

        addMapSpriteProp("house_red_roof", 1325, 97, 122, 180, 277);
        addBuildingCollision(1350, 199, 72, 64, 34);
        addMapSpriteProp("house_blue_roof", 1490, 113, 122, 150, 263);
        addBuildingCollision(1517, 195, 68, 51, 34);
        addMapSpriteProp("office_tower", 1620, 105, 112, 150, 255);
        addBuildingCollision(1645, 190, 62, 52, 30);
        addMapSpriteProp("house_red_roof", 1740, 116, 105, 155, 271);
        addBuildingCollision(1762, 205, 59, 49, 30);
        pinBanners.add(new PinBanner("RESIDENTIAL STRIP", 1560, 115));

        addMapSpriteProp("sari_sari_shop", 180, 423, 156, 154, 577);
        addBuildingCollision(215, 487, 86, 74, 34);
        addMapSpriteProp("house_red_roof", 357, 418, 110, 164, 582);
        addBuildingCollision(380, 510, 62, 60, 32);
        addMapSpriteProp("house_blue_roof", 493, 434, 112, 138, 572);
        addBuildingCollision(516, 505, 66, 52, 32);
        addMapSpriteProp("street_sign", 292, 515, 38, 42, 557);
        pinBanners.add(new PinBanner("SARI-SARI STORE", 425, 385));
        landmarks.add(new Landmark(
                "SARI-SARI SHOP", "MARKET DISTRICT",
                "A neighborhood stop for snacks and refreshments between pickleball matches.", 293, 558, 96));

        addFountainProp(745, 342, 246, 252, 594);
        addSolidBox(850, 444, 38, 38);
        addMapSpriteProp("bench", 770, 542, 62, 32, 574);
        addMapSpriteProp("bench", 904, 542, 62, 32, 574);
        addMapSpriteProp("street_lamp", 728, 410, 22, 72, 482);
        addMapSpriteProp("street_lamp", 981, 410, 22, 72, 482);
        pinBanners.add(new PinBanner("FOUNTAIN PLAZA", 975, 385));
        landmarks.add(new Landmark(
                "CENTRAL FOUNTAIN PLAZA", "TOWN SQUARE",
                "A paved town square linking the neighborhoods and the main road network.", 880, 580, 112));

        addMapSpriteProp("city_level_complex", 1325, 340, 365, 236, 576);
        addMapSpriteProp("office_tower", 1710, 378, 104, 170, 548);
        addBuildingCollision(1375, 423, 250, 104, 66);
        addBuildingCollision(1731, 465, 57, 57, 30);
        pinBanners.add(new PinBanner("CITY SPORTS COMPLEX", 1505, 368));
        landmarks.add(new Landmark(
                "CITY SPORTS COMPLEX", "CITY LEVEL",
                "The modern sports district, connected to the rest of town by paved streets.", 1640, 572, 112));

        addMapSpriteProp("house_red_roof", 180, 704, 122, 180, 884);
        addBuildingCollision(207, 808, 68, 61, 34);
        addMapSpriteProp("house_blue_roof", 285, 735, 122, 150, 885);
        addBuildingCollision(313, 818, 67, 52, 34);
        addMapSpriteProp("house_red_roof", 468, 710, 122, 180, 890);
        addBuildingCollision(495, 814, 68, 61, 34);
        addMapSpriteProp("palm_tree", 558, 780, 74, 101, 881);
        pinBanners.add(new PinBanner("RESIDENTIAL HOMES", 425, 700));

        addMapSpriteProp("church", 730, 692, 172, 189, 881);
        addBuildingCollision(782, 773, 70, 90, 38);
        addMapSpriteProp("wooden_house", 1000, 716, 179, 155, 871);
        addBuildingCollision(1040, 788, 95, 62, 42);
        addMapSpriteProp("crop_rows", 988, 874, 216, 142, 1016);
        addSolidBox(988, 874, 216, 142);
        pinBanners.add(new PinBanner("CHURCH & FARM", 970, 700));
        landmarks.add(new Landmark(
                "VILLAGE CHURCH", "CHURCH DISTRICT",
                "A small village church beside traditional homes and walking paths.", 862, 880, 100));
        landmarks.add(new Landmark(
                "COMMUNITY FARM", "AGRICULTURAL GROVE",
                "Vegetable plots and a wooden farmhouse sit along the southern town road.", 1178, 972, 100));

        addMapSpriteProp("provincial_pavilion", 1310, 724, 485, 209, 933);
        addSolidBox(1374, 810, 22, 88);
        addSolidBox(1720, 810, 22, 88);
        addMapSpriteProp("bench", 1390, 945, 66, 34, 976);
        addMapSpriteProp("street_lamp", 1764, 812, 22, 72, 884);
        pinBanners.add(new PinBanner("PROVINCIAL LEVEL", 1575, 700));
        addWavingFlagProp(1438, 730, 70);
        addWavingFlagProp(1748, 730, 70);
        landmarks.add(new Landmark(
                "PROVINCIAL SPORTS PAVILION", "PROVINCIAL LEVEL",
                "The open-air provincial pickleball pavilion and its nearby community grounds.", 1620, 980, 115));

        addTreeProp(1120, 555, "tree_large", 74, 108);
        addTreeProp(560, 918, "tree_large", 77, 112);
        addTreeProp(1170, 920, "tree_large", 76, 110);
        addTreeProp(1815, 980, "palm_tree", 72, 98);
        applyMapLayoutOverride();
    }

    private void applyMapLayoutOverride() {
        java.util.List<MapLayoutStore.Entry> layout = MapLayoutStore.load();
        if (layout == null) {
            return;
        }

        depthSortedProps.clear();
        solidColliders.clear();
        npcLandmarks.clear();
        nearbyLandmark = null;
        if (activeDialogue != null && activeDialogue.npc) {
            closeDialogue();
        }
        playerSpriteWidth = 0;
        playerSpriteHeight = 80;
        for (MapLayoutStore.Entry entry : layout) {
            if (MapLayoutStore.PLAYER_CHARACTER_ASSET_KEY.equals(entry.assetKey)) {
                playerSpriteWidth = Math.max(1, entry.width);
                playerSpriteHeight = Math.max(1, entry.height);
                continue;
            }
            if (mapAssets.isNpcCharacter(entry.assetKey)) {
                String npcName = mapAssets.getNpcDisplayName(entry.assetKey);
                String[] dialoguePages = getNpcDialoguePages(entry.assetKey);
                String levelTag = getNpcLevelTag(
                        entry.x + entry.width / 2.0, entry.y + entry.height);
                npcLandmarks.add(new Landmark(
                        npcName,
                        levelTag == null ? "TOWN RESIDENT" : levelTag,
                        dialoguePages[0],
                        entry.assetKey,
                        dialoguePages,
                        entry.x + entry.width / 2.0,
                        entry.y + entry.height,
                        MapLayoutStore.NPC_INTERACTION_RADIUS,
                        true,
                        Math.max(1, entry.width * MapLayoutStore.NPC_INTERACTION_AURA_WIDTH_SCALE),
                        Math.max(1, entry.height * MapLayoutStore.NPC_INTERACTION_AURA_HEIGHT_SCALE)));
            }
            if (entry.blocking || MapLayoutStore.isBlockingAsset(entry.assetKey)) {
                double radians = Math.toRadians(entry.rotationDegrees);
                double colliderWidth = Math.abs(entry.width * Math.cos(radians))
                        + Math.abs(entry.height * Math.sin(radians));
                double colliderHeight = Math.abs(entry.width * Math.sin(radians))
                        + Math.abs(entry.height * Math.cos(radians));
                double centerX = entry.x + entry.width / 2.0;
                double centerY = entry.y + entry.height / 2.0;
                addSolidBox(centerX - colliderWidth / 2.0, centerY - colliderHeight / 2.0,
                        colliderWidth, colliderHeight);
            }
            final MapLayoutStore.Entry prop = entry;
            final String npcName = mapAssets.getNpcDisplayName(prop.assetKey);
            depthSortedProps.add(new WorldProp(
                    prop.sortY,
                    (g, time) -> {
                        BufferedImage sprite = mapAssets.getFrame(prop.assetKey, (long) (time * 1000));
                        Graphics2D rotatedGraphics = (Graphics2D) g.create();
                        rotatedGraphics.rotate(Math.toRadians(prop.rotationDegrees),
                                prop.x + prop.width / 2.0, prop.y + prop.height / 2.0);
                        rotatedGraphics.drawImage(sprite, prop.x, prop.y, prop.width, prop.height, null);
                        if ("fountain".equals(prop.assetKey)) {
                            drawFountainEffect(rotatedGraphics, time,
                                    prop.x, prop.y, prop.width, prop.height);
                        }
                        rotatedGraphics.dispose();
                        if (!npcName.isEmpty()) {
                            drawNpcNameTag(g, npcName, prop.x + prop.width / 2, prop.y - 16, 1);
                        }
                    }));
        }
        java.io.File layoutFile = MapLayoutStore.getLayoutFile();
        mapLayoutModified = layoutFile.isFile() ? layoutFile.lastModified() : Long.MIN_VALUE;
        mapLayoutLength = layoutFile.isFile() ? layoutFile.length() : -1;
        repaint();
    }

    private String getNpcLevelTag(double x, double y) {
        Landmark closestLevelLandmark = null;
        double closestDistance = Double.POSITIVE_INFINITY;
        for (Landmark landmark : landmarks) {
            if (!"TRAINING DISTRICT".equals(landmark.zoneTag)
                    && !"BARANGAY LEVEL".equals(landmark.zoneTag)
                    && !"CITY LEVEL".equals(landmark.zoneTag)
                    && !"PROVINCIAL LEVEL".equals(landmark.zoneTag)) {
                continue;
            }
            double distance = Math.hypot(x - landmark.interactX, y - landmark.interactY);
            if (distance < closestDistance) {
                closestLevelLandmark = landmark;
                closestDistance = distance;
            }
        }
        return closestDistance <= 260 && closestLevelLandmark != null
                ? closestLevelLandmark.zoneTag
                : null;
    }

    private void checkForMapLayoutChanges(long now) {
        if (now - lastMapLayoutCheck < 500_000_000L) {
            return;
        }
        lastMapLayoutCheck = now;
        java.io.File layoutFile = MapLayoutStore.getLayoutFile();
        long modified = layoutFile.isFile() ? layoutFile.lastModified() : Long.MIN_VALUE;
        long length = layoutFile.isFile() ? layoutFile.length() : -1;
        if (modified == mapLayoutModified && length == mapLayoutLength) {
            return;
        }
        mapLayoutModified = modified;
        mapLayoutLength = length;
        if (modified != Long.MIN_VALUE) {
            SwingUtilities.invokeLater(this::applyMapLayoutOverride);
        }
    }

    private void addSolidBox(double x, double y, double w, double h) {
        solidColliders.add(new Rectangle2D.Double(x, y, w, h));
    }

    private void addMapSpriteProp(String assetKey, int x, int y, int width, int height, double sortY) {
        BufferedImage sprite = mapAssets.get(assetKey);
        depthSortedProps.add(new WorldProp(
                sortY, (g, t) -> g.drawImage(sprite, x, y, width, height, null)));
    }

    private void addFountainProp(int x, int y, int width, int height, double sortY) {
        BufferedImage sprite = mapAssets.get("fountain");
        depthSortedProps.add(new WorldProp(
                sortY, (g, time) -> {
                    g.drawImage(sprite, x, y, width, height, null);
                    drawFountainEffect(g, time, x, y, width, height);
                }));
    }

    private void drawFountainEffect(Graphics2D g, double time,
            int x, int y, int width, int height) {
        Graphics2D water = (Graphics2D) g.create();
        water.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        double centerX = x + width * 0.50;
        double topY = y + height * 0.39;
        double basinTopY = y + height * 0.55;
        double basinBottomY = y + height * 0.63;
        double sideSpread = width * 0.13;

        water.setStroke(new BasicStroke(Math.max(2f, (float) (width * 0.018f)),
                BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        water.setColor(new Color(125, 225, 255, 230));
        water.drawLine((int) centerX, (int) topY, (int) centerX, (int) basinTopY);

        double phase = (time * 1.7) % 1.0;
        for (int i = 0; i < 9; i++) {
            double offsetPhase = (phase + i * 0.117) % 1.0;
            double side = (i % 2 == 0 ? -1.0 : 1.0) * sideSpread * (0.45 + (i % 4) * 0.17);
            double startX = centerX + side * 0.18;
            double startY = topY + 4;
            double endX = centerX + side;
            double endY = basinTopY - height * 0.04;
            double t = offsetPhase;
            double dropletX = startX + (endX - startX) * t;
            double dropletY = startY + (endY - startY) * t;
            double arc = Math.sin(t * Math.PI) * height * 0.025;
            dropletY -= arc;

            water.setColor(new Color(166, 236, 255, 210));
            water.fillOval((int) (dropletX - 2.5), (int) (dropletY - 2.5), 5, 5);
        }

        for (int i = 0; i < 3; i++) {
            double ripple = (phase + i / 3.0) % 1.0;
            int rippleWidth = (int) (width * (0.12 + ripple * 0.16));
            int rippleHeight = (int) (height * (0.018 + ripple * 0.018));
            water.setColor(new Color(210, 248, 255, (int) (170 * (1.0 - ripple))));
            water.setStroke(new BasicStroke(2f));
            water.drawOval((int) centerX - rippleWidth / 2,
                    (int) basinBottomY - rippleHeight / 2,
                    rippleWidth, rippleHeight);
        }

        water.dispose();
    }

    private void addWavingFlagProp(int x, int y, int width) {
        int height = Math.max(20, width / 2);
        depthSortedProps.add(new WorldProp(y + height + 6, (g, time) -> {
            Graphics2D flag = (Graphics2D) g.create();
            flag.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int poleWidth = Math.max(2, width / 35);
            int clothX = x + poleWidth;
            double wave = Math.sin(time * 4.0) * width * 0.035;
            flag.setColor(new Color(226, 232, 240));
            flag.setStroke(new BasicStroke(poleWidth, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            flag.drawLine(x, y - 3, x, y + height + 6);

            Path2D upperHalf = new Path2D.Double();
            upperHalf.moveTo(clothX, y);
            upperHalf.curveTo(clothX + width * 0.35, y + wave,
                    clothX + width * 0.68, y - wave, clothX + width, y + wave * 0.3);
            upperHalf.lineTo(clothX + width, y + height / 2.0 + wave * 0.3);
            upperHalf.curveTo(clothX + width * 0.68, y + height / 2.0 - wave,
                    clothX + width * 0.35, y + height / 2.0 + wave, clothX, y + height / 2.0);
            upperHalf.closePath();
            flag.setColor(new Color(0, 56, 168));
            flag.fill(upperHalf);

            Path2D lowerHalf = new Path2D.Double();
            lowerHalf.moveTo(clothX, y + height / 2.0);
            lowerHalf.curveTo(clothX + width * 0.35, y + height / 2.0 + wave,
                    clothX + width * 0.68, y + height / 2.0 - wave,
                    clothX + width, y + height / 2.0 + wave * 0.3);
            lowerHalf.lineTo(clothX + width, y + height + wave * 0.3);
            lowerHalf.curveTo(clothX + width * 0.68, y + height - wave,
                    clothX + width * 0.35, y + height + wave, clothX, y + height);
            lowerHalf.closePath();
            flag.setColor(new Color(206, 17, 38));
            flag.fill(lowerHalf);

            Polygon triangle = new Polygon(
                    new int[] { clothX, clothX + width / 3, clothX + width / 3 },
                    new int[] { y + height / 2, y + (int) (height * 0.16), y + (int) (height * 0.84) },
                    3);
            flag.setColor(Color.WHITE);
            flag.fillPolygon(triangle);
            flag.setColor(new Color(252, 209, 22));
            flag.fillOval(clothX + width / 9, y + height / 2 - height / 10,
                    Math.max(3, width / 7), Math.max(3, height / 5));
            flag.dispose();
        }));
    }

    private void addBuildingCollision(double x, double y, double width, double height, double doorGap) {
        double wallHeight = Math.max(12, height - 20);
        double sideWidth = Math.max(0, (width - doorGap) / 2);
        addSolidBox(x, y, width, wallHeight);
        addSolidBox(x, y + wallHeight, sideWidth, height - wallHeight);
        addSolidBox(x + width - sideWidth, y + wallHeight, sideWidth, height - wallHeight);
    }

    private void addTreeProp(int centerX, int baseY, String assetKey, int width, int height) {
        addSolidBox(centerX - 11, baseY - 15, 22, 16);
        addMapSpriteProp(assetKey, centerX - width / 2, baseY - height, width, height, baseY);
    }

    // ------------------------------------------------------------------------
    // 6. STATIC TILE LAYER BAKER
    // ------------------------------------------------------------------------
    private void bakeStaticHDWorldLayer() {
        worldBaseCache = new BufferedImage(WORLD_WIDTH, WORLD_HEIGHT, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = worldBaseCache.createGraphics();
        enablePixelArtRendering(g);
        tileMap.draw(g, mapAssets);
        g.dispose();
    }

    // ------------------------------------------------------------------------
    // ------------------------------------------------------------------------
    // 7. WALKABLE CHARACTER RENDERER (DIRECTIONAL ANIMATION SHEET)
    // ------------------------------------------------------------------------
    private void drawWalkableCharacter(Graphics2D g, double x, double y) {
        int px = (int) Math.round(x);
        int py = (int) Math.round(y);
        int animation = isMoving ? 1 : 0;
        BufferedImage[] frames = playerAnimationSprites[animation][playerDir];
        int frame = isMoving
                ? (int) (walkAnimTimer * 8) % frames.length
                : 0;
        BufferedImage sprite = frames[frame];
        int spriteHeight = playerSpriteHeight;
        int spriteWidth = !femalePlayerSelected && playerSpriteWidth > 0
                ? playerSpriteWidth
                : Math.max(1, (int) Math.round(
                        spriteHeight * (double) sprite.getWidth() / sprite.getHeight()));

        g.setColor(new Color(15, 23, 42, 110));
        g.fillOval(px - spriteWidth / 3, py - 7, spriteWidth * 2 / 3, 12);

        int left = px - spriteWidth / 2;
        int top = py - spriteHeight;
        g.drawImage(sprite, left, top, spriteWidth, spriteHeight, null);
        drawNpcNameTag(g, playerProfileName, px, top - 16, 1);
    }

    // ------------------------------------------------------------------------
    // 8. PIXEL-STYLE LOCATION PIN BANNERS
    // ------------------------------------------------------------------------
    private void drawPinBanner(Graphics2D g, PinBanner pin) {
        int textScale = 2;
        int textW = PickleBallHomeScreen.PixelFont.getWidth(pin.label, textScale, 1);
        int boxW = textW + 48;
        int boxH = 38;
        int bx = (int) (pin.x - boxW / 2.0);
        int by = (int) (pin.y - boxH / 2.0);

        g.setColor(new Color(15, 23, 42, 150));
        g.fillRect(bx + 3, by + 3, boxW, boxH);
        drawPixelPanel(g, bx, by, boxW, boxH);

        g.setColor(PickleBallHomeScreen.Palette.BTN_OUTLINE);
        g.fillRect(bx + 9, by + 9, 16, 16);
        g.setColor(PickleBallHomeScreen.Palette.BALL_YELLOW);
        g.fillRect(bx + 12, by + 12, 10, 10);
        PickleBallHomeScreen.PixelFont.draw(
                g, pin.label, bx + 32, by + 10, textScale, 1, PickleBallHomeScreen.Palette.TEXT_WHITE);
    }

    // ------------------------------------------------------------------------
    // 9. GAME LOOP, MOVEMENT, COLLISION & CAMERA FOLLOW UPDATE
    // ------------------------------------------------------------------------
    public void start() {
        if (running)
            return;
        running = true;
        gameThread = new Thread(this, "PickleSmashTownMapLoop");
        gameThread.start();
    }

    public void stop() {
        running = false;
        stopRewardExperienceAnimation();
        closeDialogue();
        npcTypingSound.close();
        if (ownsButtonSounds) {
            buttonHoverSound.close();
            buttonClickSound.close();
        }
        clearMovementInput();
        if (gameThread != null)
            gameThread.interrupt();
    }

    public void setExitAction(Runnable exitAction) {
        this.exitAction = exitAction;
    }

    private String getTrainingCourtBackgroundAsset(Landmark landmark) {
        if (landmark == null || !landmark.npc || landmark.portraitAssetKey == null) {
            return null;
        }
        return switch (landmark.portraitAssetKey) {
            case "npc_blue_headband" -> "Training court background image";
            case "npc_pink_athlete" -> "barangaymap";
            case "npc_glasses_backpack" -> "citymap";
            case "npc_purple_cap" -> "provincialmap";
            default -> null;
        };
    }

    private int getLevelSelectionRow(Landmark landmark) {
        if (landmark == null || !landmark.npc) {
            return -1;
        }

        return switch (landmark.zoneTag) {
            case "TRAINING DISTRICT" -> GameLevel.TRAINING.ordinal();
            case "BARANGAY LEVEL" -> GameLevel.BARANGAY.ordinal();
            case "CITY LEVEL" -> GameLevel.CITY.ordinal();
            case "PROVINCIAL LEVEL" -> GameLevel.PROVINCIAL.ordinal();
            default -> -1;
        };
    }

    private void enterTrainingCourt(String backgroundAssetName) {
        enterTrainingCourt(GameLevel.TRAINING, 0);
    }

    private void enterTrainingCourt(String backgroundAssetName, boolean barangayOpponentOne) {
        enterTrainingCourt(GameLevel.BARANGAY, barangayOpponentOne ? 1 : 2);
    }

    private void enterTrainingCourt(GameLevel gameLevel, int opponentIndex) {
        clearMovementInput();
        closeDialogue();
        boolean sameOpponentContext = trainingCourt != null
                && trainingCourt.usesGameLevelOpponent(gameLevel, opponentIndex);
        Runnable matchFinishedAction = () -> {
            boolean won = trainingCourt.didPlayerWin();
            lastMatchLevel = gameLevel;
            lastMatchOpponentIndex = Math.max(1, opponentIndex);
            lastMatchWasTutorial = opponentIndex == 0;
            lastMatchResult = opponentIndex == 0
                    ? new PlayerProgress.VictoryResult(
                            won, false, 0, 0,
                            playerProgress.getPlayerLevel(), playerProgress.getPlayerLevel(),
                            false, false, null)
                    : playerProgress.recordMatchResult(gameLevel, opponentIndex, won);
            startRewardExperienceAnimation();
            if (won) {
                try {
                    progressSaveManager.save(playerProgress);
                    progressStatusMessage = "";
                } catch (IOException ex) {
                    LOGGER.log(Level.SEVERE, "Could not save player progression.", ex);
                    progressStatusMessage = "PROGRESS SAVE FAILED.";
                }
            }
            if (matchBackgroundMusic != null) {
                matchBackgroundMusic.pause();
            }
            if (backgroundMusic != null) {
                backgroundMusic.resume();
            }
            clearMovementInput();
            currentScene = Scene.REWARD;
            repaint();
        };
        if (!sameOpponentContext) {
            trainingCourt = new TrainingCourt(
                    playerAnimationSprites, this::leaveTrainingCourt,
                    11, gameLevel, opponentIndex,
                    null, matchFinishedAction,
                    backgroundMusic, matchBackgroundMusic, soundEffectsVolume);
        } else {
            trainingCourt.setMatchWonAction(matchFinishedAction);
        }
        trainingCourt.setPlayerDisplayName(playerProfileName);
        trainingCourt.setPlayerCharacter(playerAnimationSprites, femalePlayerSelected);
        trainingCourt.initialize(
                getWidth() > 0 ? getWidth() : WINDOW_WIDTH,
                getHeight() > 0 ? getHeight() : WINDOW_HEIGHT);
        nearbyLandmark = null;
        currentScene = Scene.TRAINING_COURT;
        requestFocusInWindow();
    }

    private void enterLevelSelection() {
        clearMovementInput();
        closeDialogue();
        nearbyLandmark = null;
        currentScene = Scene.LEVEL_SELECT;
        requestFocusInWindow();
    }

    private void leaveLevelSelection() {
        levelSelectionCloseButtonBounds.setBounds(0, 0, 0, 0);
        levelSelectionPlayButtonBounds.setBounds(0, 0, 0, 0);
        selectedCourtBackgroundAsset = null;
        currentScene = Scene.TOWN_MAP;
        clearMovementInput();
        requestFocusInWindow();
    }

    private void leaveTrainingCourt() {
        clearMovementInput();
        nearbyLandmark = null;
        currentScene = Scene.TOWN_MAP;
        requestFocusInWindow();
    }

    private void openShop() {
        if (nearbyLandmark == null || !isStoreLandmark(nearbyLandmark)) {
            return;
        }
        java.awt.Window window = SwingUtilities.getWindowAncestor(this);
        if (!(window instanceof JFrame frame)) {
            progressStatusMessage = "SHOP WINDOW COULD NOT BE OPENED.";
            return;
        }
        clearMovementInput();
        closeDialogue();
        nearbyLandmark = null;
        currentScene = Scene.SHOP;
        ShopInterface.open(frame, playerData, this::leaveShop, this::applyEquippedCharacter,
                femalePlayerSelected);
    }

    private void leaveShop() {
        interactionButtonBounds.setBounds(0, 0, 0, 0);
        currentScene = Scene.TOWN_MAP;
        clearMovementInput();
        requestFocusInWindow();
    }

    private void applyEquippedCharacter() {
        ShopCharacter character = ShopCharacter.byId(playerData.getEquipped());
        setPlayerFemale(character.female);
        setPlayerJerseyColor(character.getJerseyColor());
        if (trainingCourt != null) {
            trainingCourt.setPlayerCharacter(playerAnimationSprites, character.female);
        }
    }

    private static boolean isStoreLandmark(Landmark landmark) {
        return landmark != null && "SARI-SARI SHOP".equals(landmark.title);
    }

    private void returnToHome() {
        if (exitAction != null) {
            exitAction.run();
            return;
        }

        java.awt.Window window = SwingUtilities.getWindowAncestor(this);
        if (window != null) {
            window.dispose();
        }
    }

    @Override
    public void run() {
        long lastTime = System.nanoTime();
        while (running) {
            long now = System.nanoTime();
            double dt = Math.min(0.05, (now - lastTime) / 1_000_000_000.0);
            lastTime = now;

            checkForMapLayoutChanges(now);
            update(dt);
            repaint();

            LockSupport.parkNanos(16_000_000L);
            if (Thread.currentThread().isInterrupted()) {
                running = false;
            }
        }
    }

    private String[] getNpcDialoguePages(String assetKey) {
        return switch (assetKey) {
            case "npc_blue_headband" -> new String[] {
                    "Hi there! Welcome to Pickle Smash! Let me tell you how I got started.",
                    "I used to watch pickleball from behind a fence, until one day a ball flew my way and I smashed it right back. That's how I met Coach Crizy!",
                    "First things first, you've got to train. Coach taught me how to serve, dink, volley and smash. Trust me, I missed a lot at the start, so don't worry if you do too!"
            };
            case "npc_pink_athlete" -> new String[] {
                    "Hi! I am Coach Rie. Pickleball is easy to start and exciting to master.",
                    "Try to use short steps instead of crossing your feet while moving.",
                    "At the kitchen line, keep your paddle in front and wait calmly.",
                    "Passing shots should stay low. Dinks should stay soft and high over the net.",
                    "Practice one skill at a time, and your confidence will grow!"
            };
            case "npc_glasses_backpack" -> new String[] {
                    "Hello, I am Coach Jay. Today we will review court strategy.",
                    "Communication is important during doubles. Call shots before they collide.",
                    "When your partner moves forward, move forward together.",
                    "A well-placed shot is often better than a very powerful shot.",
                    "Remember to enjoy the game and respect every opponent."
            };
            default -> new String[] {
                    "Hey! I am Coach Z. There is always something new to learn.",
                    "Use a relaxed grip and let the paddle move naturally.",
                    "Aim for open space instead of always hitting toward your opponent.",
                    "After each practice, take a moment to check what went well.",
                    "Keep training, stay positive, and have fun on the court!"
            };
        };
    }

    private void openDialogue(Landmark landmark) {
        activeDialogue = landmark;
        dialoguePageIndex = 0;
        dialogueTypedCharacters = 0;
        dialogueTypeTimer = 0.0;
        storylineIntroDialogue = false;
        updateNpcTypingSound();
    }

    private void closeDialogue() {
        activeDialogue = null;
        dialoguePageIndex = 0;
        dialogueTypedCharacters = 0;
        dialogueTypeTimer = 0.0;
        storylineIntroDialogue = false;
        updateNpcTypingSound();
        dialoguePlayButtonBounds.setBounds(0, 0, 0, 0);
        dialogueNextButtonBounds.setBounds(0, 0, 0, 0);
        dialogueSkipButtonBounds.setBounds(0, 0, 0, 0);
    }

    private void advanceDialogue() {
        if (activeDialogue == null) {
            return;
        }
        closeDialogue();
    }

    private void advanceNpcDialogue() {
        if (activeDialogue == null || !activeDialogue.npc) {
            return;
        }
        String text = getActiveDialogueText();
        if (dialogueTypedCharacters < text.length()) {
            dialogueTypedCharacters = text.length();
            dialogueTypeTimer = 0.0;
            updateNpcTypingSound();
            return;
        }

        String[] pages = activeDialogue.dialoguePages;
        if (pages != null && dialoguePageIndex + 1 < pages.length) {
            dialoguePageIndex++;
            dialogueTypedCharacters = 0;
            dialogueTypeTimer = 0.0;
            updateNpcTypingSound();
            return;
        }
        closeDialogue();
    }

    private String getActiveDialogueText() {
        if (activeDialogue == null) {
            return "";
        }
        if (activeDialogue.npc && activeDialogue.dialoguePages != null) {
            return activeDialogue.dialoguePages[dialoguePageIndex];
        }
        return activeDialogue.description;
    }

    private void updateNpcTypingSound() {
        boolean shouldPlay = activeDialogue != null
                && activeDialogue.npc
                && dialogueTypedCharacters < getActiveDialogueText().length();
        if (shouldPlay == npcTypingAudioActive) {
            return;
        }
        npcTypingAudioActive = shouldPlay;
        if (shouldPlay) {
            npcTypingSound.playFromBeginning();
        } else {
            npcTypingSound.pause();
        }
    }

    private void update(double dt) {
        if (currentScene == Scene.TRAINING_COURT) {
            trainingCourt.update(dt, getWidth(), getHeight());
            return;
        }
        if (currentScene == Scene.SHOP) {
            return;
        }
        animTime += dt;
        if (currentScene == Scene.REWARD) {
            updateRewardExperienceAnimation(dt);
        } else {
            stopRewardExperienceAnimation();
        }
        if (currentScene != Scene.TOWN_MAP) {
            return;
        }
        if (activeDialogue != null && activeDialogue.npc) {
            String text = getActiveDialogueText();
            if (dialogueTypedCharacters < text.length()) {
                dialogueTypeTimer += dt;
                int charactersToAdd = (int) (dialogueTypeTimer * 38.0);
                if (charactersToAdd > 0) {
                    dialogueTypeTimer -= charactersToAdd / 38.0;
                    dialogueTypedCharacters = Math.min(
                            text.length(), dialogueTypedCharacters + charactersToAdd);
                }
            }
        }
        updateNpcTypingSound();

        // 1. Character Movement (paused while reading landmark dialogue)
        double mx = 0, my = 0;
        if (activeDialogue == null) {
            if (keyUp)
                my -= 1;
            if (keyDown)
                my += 1;
            if (keyLeft)
                mx -= 1;
            if (keyRight)
                mx += 1;
        }

        boolean hasMovementInput = (mx != 0 || my != 0);

        if (hasMovementInput) {
            double len = Math.hypot(mx, my);
            mx /= len;
            my /= len;

            if (Math.abs(mx) > Math.abs(my)) {
                playerDir = (mx < 0) ? 2 : 3;
            } else {
                playerDir = (my < 0) ? 1 : 0;
            }

            double previousX = playerX;
            double previousY = playerY;
            moveWithCollision(mx * 210.0 * dt, my * 210.0 * dt);
            isMoving = (Math.abs(playerX - previousX) > 0.001
                    || Math.abs(playerY - previousY) > 0.001);
            if (isMoving) {
                walkAnimTimer += dt;
            } else {
                walkAnimTimer = 0.0;
            }
        } else {
            isMoving = false;
            walkAnimTimer = 0.0;
        }

        // 2. Smooth Zoom Interpolation & Character Follow Camera
        camZoom += (targetZoom - camZoom) * (1.0 - Math.exp(-10.0 * dt));

        if (!fullMapOverview && !isDraggingCam) {
            double followLerp = 1.0 - Math.exp(-8.5 * dt);
            camX += (playerX - camX) * followLerp;
            camY += (playerY - camY) * followLerp;
        }

        // Clamp camera inside world bounds
        double halfViewW = (getWidth() / camZoom) * 0.5;
        double halfViewH = (getHeight() / camZoom) * 0.5;
        if (halfViewW * 2 >= WORLD_WIDTH) {
            camX = WORLD_WIDTH * 0.5;
        } else {
            camX = Math.max(halfViewW, Math.min(WORLD_WIDTH - halfViewW, camX));
        }
        if (halfViewH * 2 >= WORLD_HEIGHT) {
            camY = WORLD_HEIGHT * 0.5;
        } else {
            camY = Math.max(halfViewH, Math.min(WORLD_HEIGHT - halfViewH, camY));
        }

        // 3. Detect the nearest landmark or NPC in interaction range.
        Landmark best = null;
        double bestDist = Double.MAX_VALUE;
        for (Landmark npc : npcLandmarks) {
            double d = Math.hypot(playerX - npc.interactX, playerY - npc.interactY);
            if (d <= npc.radius && d < bestDist) {
                best = npc;
                bestDist = d;
            }
        }
        if (best == null) {
            for (Landmark lm : landmarks) {
                double d = Math.hypot(playerX - lm.interactX, playerY - lm.interactY);
                if (d <= lm.radius && d < bestDist) {
                    best = lm;
                    bestDist = d;
                }
            }
        }
        nearbyLandmark = best;
    }

    private double getMinimumZoom() {
        int viewportWidth = getWidth() > 0 ? getWidth() : WINDOW_WIDTH;
        int viewportHeight = getHeight() > 0 ? getHeight() : WINDOW_HEIGHT;
        return Math.max((double) viewportWidth / WORLD_WIDTH, (double) viewportHeight / WORLD_HEIGHT);
    }

    private void moveWithCollision(double dx, double dy) {
        if (dx != 0) {
            if (!checkCollision(playerX + dx, playerY)) {
                playerX += dx;
            } else {
                // Gentle corner sliding
                for (double nudge = 4; nudge <= 14; nudge += 4) {
                    if (!checkCollision(playerX + dx, playerY - nudge)) {
                        playerY -= 2;
                        playerX += dx * 0.7;
                        break;
                    }
                    if (!checkCollision(playerX + dx, playerY + nudge)) {
                        playerY += 2;
                        playerX += dx * 0.7;
                        break;
                    }
                }
            }
        }
        if (dy != 0) {
            if (!checkCollision(playerX, playerY + dy)) {
                playerY += dy;
            } else {
                for (double nudge = 4; nudge <= 14; nudge += 4) {
                    if (!checkCollision(playerX - nudge, playerY + dy)) {
                        playerX -= 2;
                        playerY += dy * 0.7;
                        break;
                    }
                    if (!checkCollision(playerX + nudge, playerY + dy)) {
                        playerX += 2;
                        playerY += dy * 0.7;
                        break;
                    }
                }
            }
        }
    }

    private boolean checkCollision(double px, double py) {
        Rectangle2D.Double footBox = new Rectangle2D.Double(px - 12, py - 10, 24, 14);
        if (tileMap.blocks(footBox))
            return true;
        for (Rectangle2D.Double box : solidColliders) {
            if (footBox.intersects(box))
                return true;
        }
        return false;
    }

    // ------------------------------------------------------------------------
    // 10. RENDER PIPELINE (HD WORLD + CAMERA + HUD + MINIMAP)
    // ------------------------------------------------------------------------
    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0;
        enableHighQuality(g);

        int vw = getWidth();
        int vh = getHeight();

        if (currentScene == Scene.TRAINING_COURT) {
            trainingCourt.render(g, vw, vh);
            if (adminVisible) {
                drawAdminCommandOverlay(g, vw, vh);
            }
            return;
        }
        // 1. Apply Camera Transform (Zoom In & Follow Character)
        Graphics2D worldG = (Graphics2D) g.create();
        worldG.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        worldG.translate(vw * 0.5, vh * 0.5);
        worldG.scale(camZoom, camZoom);
        worldG.translate(-camX, -camY);

        renderCompleteWorldScene(worldG);
        worldG.dispose();

        if (activeDialogue != null) {
            g.setColor(new Color(0, 0, 0, 90));
            g.fillRect(0, 0, vw, vh);
        }

        // 2. Render Crisp Screen-Space HUD Overlay
        drawScreenHUD(g, vw, vh);
        if (currentScene == Scene.LEVEL_SELECT) {
            drawLevelSelectionOverlay(g, vw, vh);
        } else if (currentScene == Scene.REWARD) {
            drawRewardOverlay(g, vw, vh);
        }
        if (adminVisible) {
            drawAdminCommandOverlay(g, vw, vh);
        }
    }

    private void renderCompleteWorldScene(Graphics2D g) {
        // Draw the tile layers baked at native world resolution.
        g.drawImage(worldBaseCache, 0, 0, null);
        drawNpcInteractionCircles(g);

        // Depth-sort the map props, then keep the player visible above them.
        List<WorldProp> frameList = new ArrayList<>(depthSortedProps);
        frameList.sort(Comparator.comparingDouble(p -> p.sortY));

        for (WorldProp prop : frameList) {
            prop.renderer.draw(g, animTime);
        }

        drawWalkableCharacter(g, playerX, playerY);

        if (fullMapOverview) {
            for (PinBanner pin : pinBanners) {
                drawPinBanner(g, pin);
            }
        }

    }

    private void drawNpcInteractionCircles(Graphics2D g) {
        for (Landmark npc : npcLandmarks) {
            boolean inRange = nearbyLandmark == npc;
            Color color = inRange
                    ? PickleBallHomeScreen.Palette.BALL_YELLOW
                    : PickleBallHomeScreen.Palette.RIVAL_CYAN;
            int alpha = inRange ? 210 : 115;
            Ellipse2D.Double circle = new Ellipse2D.Double(
                    npc.interactX - npc.indicatorWidth / 2.0,
                    npc.interactY - npc.indicatorHeight / 2.0,
                    npc.indicatorWidth,
                    npc.indicatorHeight);
            g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), inRange ? 24 : 12));
            g.fill(circle);
            g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha));
            g.setStroke(new BasicStroke(inRange ? 3f : 2f));
            g.draw(circle);
        }
    }

    private void drawNpcNameTag(Graphics2D g, String name, int centerX, int topY, int scale) {
        int spacing = 1;
        int padding = 4;
        int boxWidth = PickleBallHomeScreen.PixelFont.getWidth(name, scale, spacing) + padding * 2;
        int boxHeight = scale * 7 + 6;
        int boxX = centerX - boxWidth / 2;
        g.setColor(new Color(9, 18, 38, 220));
        g.fillRect(boxX, topY, boxWidth, boxHeight);
        g.setColor(PickleBallHomeScreen.Palette.RIVAL_CYAN);
        g.drawRect(boxX, topY, boxWidth, boxHeight);
        PickleBallHomeScreen.PixelFont.drawCentered(
                g, name, centerX, topY + 3, scale, spacing, PickleBallHomeScreen.Palette.TEXT_WHITE);
    }

    private void drawScreenHUD(Graphics2D g, int vw, int vh) {
        drawPixelButton(g, backButtonBounds.x, backButtonBounds.y,
                backButtonBounds.width, backButtonBounds.height, "< BACK", backButtonHovered, 2);

        if (!fullMapOverview) {
            double hudScale = Math.max(0.25,
                    Math.min(1.0, Math.min(Math.min(vw / 1280.0, vh / 720.0),
                            (vw - 32.0) / 556.0)));
            int margin = Math.max(8, (int) Math.round(16 * hudScale));
            int headerH = Math.max(22, (int) Math.round(28 * hudScale));
            int radarW = (int) Math.round(212 * hudScale);
            int radarMapH = (int) Math.round(112 * hudScale);
            int radarFooterH = Math.max(23, (int) Math.round(28 * hudScale));
            int radarX = vw - radarW - margin;
            int radarY = margin;
            int radarH = headerH + radarMapH + radarFooterH;

            drawPixelPanel(g, radarX, radarY, radarW, radarH);
            g.setColor(new Color(220, 38, 38));
            g.fillRect(radarX + 3, radarY + 3, radarW - 6, headerH - 3);
            drawPixelCentered(g, "WORLD RADAR", radarX + radarW / 2,
                    radarY + (headerH - 7) / 2, 1, 1, PickleBallHomeScreen.Palette.TEXT_WHITE);

            int mapX = radarX + 8;
            int mapY = radarY + headerH + 7;
            int mapW = radarW - 16;
            int mapH = radarMapH - 12;
            g.drawImage(worldBaseCache, mapX, mapY, mapW, mapH, null);

            double viewWorldW = vw / camZoom;
            double viewWorldH = vh / camZoom;
            int vRectX = mapX + (int) (((camX - viewWorldW * 0.5) / WORLD_WIDTH) * mapW);
            int vRectY = mapY + (int) (((camY - viewWorldH * 0.5) / WORLD_HEIGHT) * mapH);
            int vRectW = (int) ((viewWorldW / WORLD_WIDTH) * mapW);
            int vRectH = (int) ((viewWorldH / WORLD_HEIGHT) * mapH);
            g.setColor(PickleBallHomeScreen.Palette.BALL_YELLOW);
            g.setStroke(new BasicStroke(Math.max(1f, (float) hudScale)));
            g.drawRect(vRectX, vRectY, vRectW, vRectH);

            int dotX = mapX + (int) ((playerX / WORLD_WIDTH) * mapW);
            int dotY = mapY + (int) ((playerY / WORLD_HEIGHT) * mapH);
            int dotSize = Math.max(4, (int) Math.round(7 * hudScale));
            g.setColor(PickleBallHomeScreen.Palette.BTN_OUTLINE);
            g.fillRect(dotX - dotSize / 2 - 1, dotY - dotSize / 2 - 1,
                    dotSize + 2, dotSize + 2);
            g.setColor(PickleBallHomeScreen.Palette.RIVAL_CYAN);
            g.fillRect(dotX - dotSize / 2, dotY - dotSize / 2, dotSize, dotSize);

            int footerY = mapY + mapH + 7;
            int keyWidth = Math.max(18, (int) Math.round(24 * hudScale));
            int keyHeight = Math.max(16, (int) Math.round(19 * hudScale));
            int footerContentWidth = keyWidth + 8
                    + PickleBallHomeScreen.PixelFont.getWidth("FULL MAP", 1, 1);
            int footerX = radarX + (radarW - footerContentWidth) / 2;
            g.setColor(new Color(248, 250, 252));
            g.fillRect(footerX, footerY, keyWidth, keyHeight);
            g.setColor(new Color(15, 23, 42));
            g.drawRect(footerX, footerY, keyWidth, keyHeight);
            drawPixelCentered(g, "M", footerX + keyWidth / 2,
                    footerY + (keyHeight - 7) / 2, 1, 1, new Color(15, 23, 42));
            PickleBallHomeScreen.PixelFont.draw(g, "FULL MAP",
                    footerX + keyWidth + 8, footerY + (keyHeight - 7) / 2, 1, 1,
                    PickleBallHomeScreen.Palette.TEXT_WHITE);

            int profileW = (int) Math.round(300 * hudScale);
            int profileH = (int) Math.round(112 * hudScale);
            int profileGap = Math.max(8, (int) Math.round(12 * hudScale));
            int profileX = radarX - profileW - profileGap;
            int profileY = margin;
            drawPixelPanel(g, profileX, profileY, profileW, profileH);
            int profileHeaderH = Math.max(24, (int) Math.round(30 * hudScale));
            g.setColor(new Color(220, 38, 38));
            g.fillRect(profileX + 3, profileY + 3, profileW - 6, profileHeaderH - 3);

            String coinText = Long.toString(playerProgress.getCoins());
            int coinTextWidth = PickleBallHomeScreen.PixelFont.getWidth(coinText, 1, 1);
            int coinChipW = coinTextWidth + 30;
            int coinChipX = profileX + profileW - coinChipW - 10;
            g.setColor(PickleBallHomeScreen.Palette.GOLD_TRIM);
            g.fillRect(coinChipX, profileY + 7, coinChipW, profileHeaderH - 11);
            g.setColor(PickleBallHomeScreen.Palette.BTN_OUTLINE);
            g.fillRect(coinChipX + 2, profileY + 9, coinChipW - 4, profileHeaderH - 15);
            int coinSize = Math.max(9, (int) Math.round(12 * hudScale));
            int coinX = coinChipX + 6;
            int coinY = profileY + 11;
            g.setColor(PickleBallHomeScreen.Palette.BALL_YELLOW);
            g.fillOval(coinX, coinY, coinSize, coinSize);
            g.setColor(new Color(120, 53, 15));
            g.drawOval(coinX, coinY, coinSize, coinSize);
            PickleBallHomeScreen.PixelFont.draw(g, coinText,
                    coinX + coinSize + 5, profileY + (profileHeaderH - 7) / 2,
                    1, 1, PickleBallHomeScreen.Palette.BALL_YELLOW);

            int nameSpace = Math.max(0, coinChipX - profileX - 16);
            String displayName = playerProfileName;
            while (!displayName.isEmpty()
                    && PickleBallHomeScreen.PixelFont.getWidth(displayName, 2, 1) > nameSpace) {
                displayName = displayName.substring(0, displayName.length() - 1);
            }
            PickleBallHomeScreen.PixelFont.draw(g, displayName,
                    profileX + 10, profileY + (profileHeaderH - 14) / 2,
                    2, 1, PickleBallHomeScreen.Palette.TEXT_WHITE);

            int bodyY = profileY + profileHeaderH;
            int portraitX = profileX + 11;
            int portraitY = bodyY + 7;
            int portraitW = Math.max(38, (int) Math.round(46 * hudScale));
            int portraitH = Math.max(35, (int) Math.round(48 * hudScale));
            g.setColor(new Color(7, 13, 28, 220));
            g.fillRect(portraitX, portraitY, portraitW, portraitH);
            g.setColor(PickleBallHomeScreen.Palette.RIVAL_CYAN);
            g.drawRect(portraitX, portraitY, portraitW, portraitH);

            BufferedImage[] portraitFrames = playerAnimationSprites[0][0];
            BufferedImage portrait = portraitFrames[
                    (int) (animTime * 2.0) % portraitFrames.length];
            double portraitScale = Math.min(
                    (portraitW - 6) / (double) portrait.getWidth(),
                    (portraitH - 4) / (double) portrait.getHeight());
            int portraitDrawW = Math.max(1, (int) Math.round(portrait.getWidth() * portraitScale));
            int portraitDrawH = Math.max(1, (int) Math.round(portrait.getHeight() * portraitScale));
            int portraitDrawX = portraitX + (portraitW - portraitDrawW) / 2;
            int portraitDrawY = portraitY + (portraitH - portraitDrawH) / 2;
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.drawImage(portrait, portraitDrawX, portraitDrawY,
                    portraitDrawW, portraitDrawH, null);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BILINEAR);

            int level = playerProgress.getPlayerLevel();
            int badgeW = Math.max(38, PickleBallHomeScreen.PixelFont.getWidth("LV " + level, 1, 1) + 10);
            int badgeH = Math.max(15, (int) Math.round(18 * hudScale));
            int badgeX = portraitX + (portraitW - badgeW) / 2;
            int badgeY = portraitY + portraitH - badgeH + 3;
            g.setColor(new Color(34, 197, 94));
            g.fillRect(badgeX, badgeY, badgeW, badgeH);
            g.setColor(new Color(15, 23, 42));
            g.drawRect(badgeX, badgeY, badgeW, badgeH);
            drawPixelCentered(g, "LV " + level, badgeX + badgeW / 2,
                    badgeY + (badgeH - 7) / 2, 1, 1, new Color(15, 23, 42));

            int expX = portraitX + portraitW + 12;
            int expW = profileX + profileW - 12 - expX;
            int expY = bodyY + 10;
            long expRequired = playerProgress.getExperienceRequiredForNextLevel();
            long expIntoLevel = playerProgress.getExperienceIntoLevel();
            PickleBallHomeScreen.PixelFont.draw(g,
                    "EXP " + expIntoLevel + " / " + (expRequired == 0 ? "MAX" : expRequired),
                    expX, expY, 1, 1, PickleBallHomeScreen.Palette.TEXT_WHITE);

            int barY = bodyY + 30;
            int barH = Math.max(10, (int) Math.round(14 * hudScale));
            g.setColor(new Color(7, 13, 28));
            g.fillRect(expX, barY, expW, barH);
            double expProgress = expRequired == 0 ? 1.0
                    : expIntoLevel / (double) expRequired;
            int filledW = (int) Math.round((expW - 2)
                    * Math.max(0, Math.min(1, expProgress)));
            g.setColor(new Color(56, 189, 248));
            g.fillRect(expX + 1, barY + 1, filledW, barH - 2);
            if (filledW > 0) {
                Graphics2D stripeGraphics = (Graphics2D) g.create();
                stripeGraphics.clipRect(expX + 1, barY + 1, filledW, barH - 2);
                stripeGraphics.setColor(new Color(186, 230, 253, 150));
                int stripeOffset = (int) (animTime * 14) % 12;
                for (int stripeX = expX - barH + stripeOffset;
                        stripeX < expX + filledW; stripeX += 12) {
                    stripeGraphics.fillPolygon(
                            new int[] { stripeX, stripeX + 5, stripeX + barH + 5, stripeX + barH },
                            new int[] { barY + barH - 1, barY + barH - 1,
                                    barY + 1, barY + 1 }, 4);
                }
                stripeGraphics.dispose();
                g.setColor(new Color(248, 250, 252));
                g.fillRect(expX + filledW, barY + 1, 2, barH - 2);
            }
            g.setColor(new Color(248, 250, 252));
            g.drawRect(expX, barY, expW, barH);

            String nextLevelText = expRequired == 0 ? "MAX LEVEL"
                    : playerProgress.getExperienceUntilNextLevel() + " EXP TO LEVEL " + (level + 1);
            PickleBallHomeScreen.PixelFont.draw(g, nextLevelText,
                    expX, bodyY + 56, 1, 1, PickleBallHomeScreen.Palette.RIVAL_CYAN);

            if (!progressStatusMessage.isEmpty()) {
                PickleBallHomeScreen.PixelFont.draw(
                        g, progressStatusMessage, profileX, profileY + profileH + 8, 1, 1,
                        new Color(248, 113, 113));
            }
        }

        if (!fullMapOverview) {
            // Bottom Controls Bar
            String controlsText = "WASD / ARROWS WALK   E / SPACE INTERACT   M MAP   SCROLL / PLUS / MINUS ZOOM";
            int controlScale = vw >= 1100 ? 2 : 1;
            int barW = Math.min(vw - 32,
                    PickleBallHomeScreen.PixelFont.getWidth(controlsText, controlScale, 1) + 32);
            int barX = (vw - barW) / 2;
            drawPixelPanel(g, barX, vh - 42, barW, 32);
            drawPixelCentered(g, controlsText, vw / 2, vh - 33, controlScale, 1,
                    PickleBallHomeScreen.Palette.TEXT_WHITE);

            if (nearbyLandmark != null && activeDialogue == null) {
                String prompt = nearbyLandmark.npc
                        ? "E TALK TO " + nearbyLandmark.title
                        : isStoreLandmark(nearbyLandmark)
                                ? "E / CLICK OPEN CHARACTER SHOP"
                                : "E INSPECT " + nearbyLandmark.title;
                int promptScale = vw >= 700 ? 2 : 1;
                int pw = PickleBallHomeScreen.PixelFont.getWidth(prompt, promptScale, 1) + 32;
                interactionButtonBounds.setBounds((vw - pw) / 2, vh - 90, pw, 36);
                drawPixelButton(g, interactionButtonBounds.x, interactionButtonBounds.y,
                        interactionButtonBounds.width, interactionButtonBounds.height,
                        prompt, true, promptScale);
            } else {
                interactionButtonBounds.setBounds(0, 0, 0, 0);
            }
        }

        // Active Landmark RPG Dialogue Box
        if (activeDialogue != null) {
            int dw = Math.min(720, vw - 48);
            int dh = storylineIntroDialogue ? 160 : 135;
            int dx = (vw - dw) / 2;
            int dy = vh - dh - 52;

            drawPixelPanel(g, dx, dy, dw, dh);
            int textX = dx + 18;
            int textWidth = dw - 36;

            if (activeDialogue.npc && activeDialogue.portraitAssetKey != null) {
                BufferedImage portrait;
                if (storylineIntroDialogue) {
                    BufferedImage[] playerPortraitFrames = playerAnimationSprites[0][0];
                    portrait = playerPortraitFrames[
                            (int) (animTime * 2.0) % playerPortraitFrames.length];
                } else {
                    portrait = mapAssets.get(activeDialogue.portraitAssetKey);
                }
                int portraitSize = Math.min(112, dh - 24);
                int portraitX = dx + 12;
                int portraitY = dy + (dh - portraitSize) / 2;

                g.setColor(new Color(7, 13, 28, 220));
                g.fillRect(portraitX - 4, portraitY - 4, portraitSize + 8, portraitSize + 8);
                g.setColor(PickleBallHomeScreen.Palette.RIVAL_CYAN);
                g.drawRect(portraitX - 4, portraitY - 4, portraitSize + 8, portraitSize + 8);
                double portraitScale = Math.min(
                        portraitSize / (double) portrait.getWidth(),
                        portraitSize / (double) portrait.getHeight());
                int portraitWidth = Math.max(1,
                        (int) Math.round(portrait.getWidth() * portraitScale));
                int portraitHeight = Math.max(1,
                        (int) Math.round(portrait.getHeight() * portraitScale));
                int portraitDrawX = portraitX + (portraitSize - portraitWidth) / 2;
                int portraitDrawY = portraitY + (portraitSize - portraitHeight) / 2;
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                g.drawImage(portrait, portraitDrawX, portraitDrawY,
                        portraitWidth, portraitHeight, null);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BILINEAR);

                textX = dx + portraitSize + 34;
                textWidth = dw - (portraitSize + 52);
            }

            PickleBallHomeScreen.PixelFont.draw(
                    g, storylineIntroDialogue ? playerProfileName : activeDialogue.title,
                    textX, dy + 13, 2, 1,
                    PickleBallHomeScreen.Palette.BALL_YELLOW);
            String dialogueStatus = activeDialogue.zoneTag;
            if (activeDialogue.npc && activeDialogue.dialoguePages != null) {
                dialogueStatus += " / PAGE " + (dialoguePageIndex + 1) + "/"
                        + activeDialogue.dialoguePages.length + " / CLICK NEXT OR SKIP";
            }
            if (!activeDialogue.npc) {
                dialogueStatus += " / E SPACE ESC CLOSE";
            }
            PickleBallHomeScreen.PixelFont.draw(
                    g, dialogueStatus, textX, dy + 39, 1, 1,
                    PickleBallHomeScreen.Palette.RIVAL_CYAN);
            String visibleText = getActiveDialogueText();
            if (activeDialogue.npc) {
                visibleText = visibleText.substring(0, Math.min(
                        dialogueTypedCharacters, visibleText.length()));
            }
            int textScale = storylineIntroDialogue && textWidth < 500 ? 1 : 2;
            int textLineHeight = textScale == 2 ? 19 : 12;
            drawWrappedPixelText(g, visibleText, textX, dy + 54, textWidth,
                    textLineHeight, textScale, 1,
                    PickleBallHomeScreen.Palette.TEXT_WHITE);

            if (activeDialogue.npc) {
                int buttonHeight = 26;
                int buttonGap = 10;
                int buttonY = dy + dh - buttonHeight - 8;
                int buttonsRight = dx + dw - 14;
                if (storylineIntroDialogue) {
                    dialoguePlayButtonBounds.setBounds(0, 0, 0, 0);
                    dialogueSkipButtonBounds.setBounds(
                            buttonsRight - 70, buttonY, 70, buttonHeight);
                    dialogueNextButtonBounds.setBounds(
                            dialogueSkipButtonBounds.x - buttonGap - 76,
                            buttonY, 76, buttonHeight);
                } else {
                    dialoguePlayButtonBounds.setBounds(
                            buttonsRight - 84, buttonY, 84, buttonHeight);
                    dialogueSkipButtonBounds.setBounds(
                            dialoguePlayButtonBounds.x - buttonGap - 70,
                            buttonY, 70, buttonHeight);
                    dialogueNextButtonBounds.setBounds(
                            dialogueSkipButtonBounds.x - buttonGap - 76,
                            buttonY, 76, buttonHeight);
                }
                String nextLabel = activeDialogue.dialoguePages != null
                        && dialoguePageIndex == activeDialogue.dialoguePages.length - 1
                        ? "DONE"
                        : "NEXT";
                drawPixelButton(g, dialogueNextButtonBounds.x, dialogueNextButtonBounds.y,
                        dialogueNextButtonBounds.width, dialogueNextButtonBounds.height,
                        nextLabel, false, 2);
                drawPixelButton(g, dialogueSkipButtonBounds.x, dialogueSkipButtonBounds.y,
                        dialogueSkipButtonBounds.width, dialogueSkipButtonBounds.height,
                        "SKIP", false, 2);
                if (!storylineIntroDialogue) {
                    drawPixelButton(g, dialoguePlayButtonBounds.x, dialoguePlayButtonBounds.y,
                            dialoguePlayButtonBounds.width, dialoguePlayButtonBounds.height,
                            "PLAY", true, 2);
                }
            } else {
                dialoguePlayButtonBounds.setBounds(0, 0, 0, 0);
                dialogueNextButtonBounds.setBounds(0, 0, 0, 0);
                dialogueSkipButtonBounds.setBounds(0, 0, 0, 0);
            }
        } else {
            dialoguePlayButtonBounds.setBounds(0, 0, 0, 0);
            dialogueNextButtonBounds.setBounds(0, 0, 0, 0);
            dialogueSkipButtonBounds.setBounds(0, 0, 0, 0);
        }

    }

    private void executeAdminCommand(String command) {
        String[] parts = command.trim().toLowerCase().split("\\s+");
        if (parts.length == 0 || parts[0].isEmpty()) {
            adminStatus = "Enter a command.";
            return;
        }
        switch (parts[0]) {
            case "unlock" -> {
                AdminCommandState.opponentsUnlocked = true;
                adminStatus = "All opponents unlocked.";
            }
            case "lock" -> {
                AdminCommandState.opponentsUnlocked = false;
                selectedOpponentIndex = Math.min(
                        Math.max(1, selectedOpponentIndex),
                        Math.max(1, getUnlockedOpponentCount(selectedLevelRow)));
                adminStatus = "Opponent locks restored.";
            }
            case "opponent", "enemy" -> {
                if (parts.length != 2) {
                    adminStatus = "Usage: opponent <1|2|3>";
                    break;
                }
                try {
                    int opponentIndex = Integer.parseInt(parts[1]);
                    if (opponentIndex < 1 || opponentIndex > 3) {
                        adminStatus = "Opponent must be 1, 2, or 3.";
                        break;
                    }
                    if (trainingCourt != null) {
                        trainingCourt.setOpponentIndex(opponentIndex);
                        selectedOpponentIndex = opponentIndex;
                        adminStatus = "Opponent changed to " + opponentIndex + ".";
                    } else {
                        adminStatus = "Opponent switching requires an active match.";
                    }
                } catch (NumberFormatException ignored) {
                    adminStatus = "Usage: opponent <1|2|3>";
                }
            }
            case "score" -> {
                if (parts.length != 3) {
                    adminStatus = "Usage: score <you> <opponent>";
                    break;
                }
                try {
                    int you = Integer.parseInt(parts[1]);
                    int opponent = Integer.parseInt(parts[2]);
                    if (you < 0 || opponent < 0 || you > 99 || opponent > 99) {
                        adminStatus = "Scores must be between 0 and 99.";
                        break;
                    }
                    if (trainingCourt != null) {
                        trainingCourt.setMatchScore(you, opponent);
                        adminStatus = "Score set to " + you + "-" + opponent + ".";
                    } else {
                        adminStatus = "Score setting requires an active match.";
                    }
                } catch (NumberFormatException ignored) {
                    adminStatus = "Usage: score <you> <opponent>";
                }
            }
            case "win" -> {
                if (trainingCourt != null && currentScene == Scene.TRAINING_COURT) {
                    trainingCourt.forcePlayerWin();
                    adminStatus = "Match won.";
                } else {
                    adminStatus = "Win requires an active match.";
                }
            }
            default -> adminStatus = "Unknown command: " + parts[0];
        }
        adminInput = "";
    }

    private void drawAdminCommandOverlay(Graphics2D g, int vw, int vh) {
        int panelWidth = 430;
        int panelHeight = 132;
        int panelX = (vw - panelWidth) / 2;
        int panelY = vh - panelHeight - 34;
        g.setColor(new Color(2, 6, 23, 238));
        g.fillRect(panelX, panelY, panelWidth, panelHeight);
        g.setColor(PickleBallHomeScreen.Palette.GOLD_TRIM);
        g.setStroke(new BasicStroke(2f));
        g.drawRect(panelX + 1, panelY + 1, panelWidth - 3, panelHeight - 3);
        PickleBallHomeScreen.PixelFont.draw(
                g, "ADMIN COMMAND", panelX + 18, panelY + 18, 2, 1,
                PickleBallHomeScreen.Palette.BALL_YELLOW);
        drawAdminUnlockCheck(g, panelX + 322, panelY + 9);
        g.setColor(new Color(15, 23, 42));
        g.fillRect(panelX + 18, panelY + 48, panelWidth - 36, 28);
        g.setColor(PickleBallHomeScreen.Palette.TEXT_WHITE);
        g.drawRect(panelX + 18, panelY + 48, panelWidth - 36, 28);
        PickleBallHomeScreen.PixelFont.draw(
                g, "> " + adminInput + "_", panelX + 28, panelY + 58, 2, 1,
                PickleBallHomeScreen.Palette.TEXT_WHITE);
        PickleBallHomeScreen.PixelFont.draw(
                g, adminStatus, panelX + 18, panelY + 94, 1, 1,
                PickleBallHomeScreen.Palette.TEXT_MUTED);
    }

    private void drawAdminUnlockCheck(Graphics2D g, int x, int y) {
        g.setColor(AdminCommandState.opponentsUnlocked
                ? new Color(34, 197, 94)
                : new Color(71, 85, 105));
        g.drawRect(x, y, 14, 14);
        if (AdminCommandState.opponentsUnlocked) {
            g.setColor(new Color(74, 222, 128));
            g.setStroke(new BasicStroke(2.5f));
            g.drawLine(x + 3, y + 7, x + 6, y + 10);
            g.drawLine(x + 6, y + 10, x + 12, y + 3);
        }
        PickleBallHomeScreen.PixelFont.draw(
                g, "UNLOCKED", x + 20, y + 3, 1, 1,
                AdminCommandState.opponentsUnlocked
                        ? new Color(74, 222, 128)
                        : PickleBallHomeScreen.Palette.TEXT_MUTED);
    }

    private void drawLevelSelectionOverlay(Graphics2D g, int vw, int vh) {
        GameLevel selectedLevel = getGameLevel(selectedLevelRow);
        if (selectedLevel != GameLevel.TRAINING) {
            drawTournamentLevelSelectionOverlay(g, vw, vh, selectedLevel);
            return;
        }

        double scale = Math.min(0.9, Math.min((vw - 32.0) / 720.0, (vh - 32.0) / 500.0));
        scale = Math.max(0.1, scale);
        int panelWidth = (int) Math.round(720 * scale);
        int panelHeight = (int) Math.round(500 * scale);
        int panelX = (vw - panelWidth) / 2;
        int panelY = (vh - panelHeight) / 2;

        g.setColor(new Color(0, 0, 0, 150));
        g.fillRect(0, 0, vw, vh);

        Graphics2D panel = (Graphics2D) g.create();
        panel.translate(panelX, panelY);
        panel.scale(scale, scale);
        enablePixelArtRendering(panel);
        panel.setColor(new Color(15, 23, 42, 250));
        panel.fillRect(0, 0, 720, 500);
        panel.setColor(PickleBallHomeScreen.Palette.GOLD_TRIM);
        panel.setStroke(new BasicStroke(2f));
        panel.drawRect(1, 1, 717, 497);

        BufferedImage trophy = levelSelectionTrophies[selectedLevelRow];
        int trophyHeight = 42;
        int trophyWidth = Math.max(1,
                (int) Math.round(trophyHeight * trophy.getWidth() / (double) trophy.getHeight()));
        panel.drawImage(trophy, (720 - trophyWidth) / 2, 8, trophyWidth, trophyHeight, null);
        PickleBallHomeScreen.PixelFont.drawCentered(
                panel, getLevelSelectionTitle(selectedLevelRow).toUpperCase(),
                360, 60, 3, 1, PickleBallHomeScreen.Palette.TEXT_WHITE);

        drawLevelSelectionRow(panel, panelX, panelY, scale, selectedLevelRow);

        levelSelectionCloseButtonBounds.setBounds(
                panelX + (int) Math.round(680 * scale),
                panelY + (int) Math.round(10 * scale),
                (int) Math.round(28 * scale),
                (int) Math.round(28 * scale));
        drawPixelButton(panel, 680, 10, 28, 28, "X", false, 2);
        boolean playable = isOpponentUnlocked(selectedLevelRow, selectedOpponentIndex);
        levelSelectionPlayButtonBounds.setBounds(
                panelX + (int) Math.round(240 * scale),
                panelY + (int) Math.round(340 * scale),
                (int) Math.round(240 * scale),
                (int) Math.round(48 * scale));
        drawPixelButton(panel, 240, 340, 240, 48,
                playable ? "PLAY MATCH" : "LOCKED", playable, 2);
        PickleBallHomeScreen.PixelFont.drawCentered(
                panel, "ESC / X TO CLOSE", 360, 456, 2, 1,
                PickleBallHomeScreen.Palette.TEXT_MUTED);
        panel.dispose();
    }

    private void drawTournamentLevelSelectionOverlay(
            Graphics2D g, int vw, int vh, GameLevel level) {
        double scale = Math.min(1.05,
                Math.min((vw - 32.0) / 900.0, (vh - 32.0) / 540.0));
        scale = Math.max(0.1, scale);
        int panelWidth = (int) Math.round(900 * scale);
        int panelHeight = (int) Math.round(540 * scale);
        int panelX = (vw - panelWidth) / 2;
        int panelY = (vh - panelHeight) / 2;

        g.setColor(new Color(0, 0, 0, 170));
        g.fillRect(0, 0, vw, vh);

        Graphics2D panel = (Graphics2D) g.create();
        panel.translate(panelX, panelY);
        panel.scale(scale, scale);
        enablePixelArtRendering(panel);
        panel.setColor(new Color(15, 23, 42, 250));
        panel.fillRect(0, 0, 900, 540);
        panel.setColor(PickleBallHomeScreen.Palette.GOLD_TRIM);
        panel.setStroke(new BasicStroke(3f));
        panel.drawRect(2, 2, 895, 535);

        drawTournamentBanner(panel, panelX, panelY, scale, level);
        drawSelectedOpponentCourt(panel, level);
        drawTournamentOpponentList(panel, panelX, panelY, scale, level);
        drawTournamentChallengeButton(panel, panelX, panelY, scale, level);
        PickleBallHomeScreen.PixelFont.drawCentered(
                panel, "ESC / X TO CLOSE", 450, 520, 2, 1,
                PickleBallHomeScreen.Palette.TEXT_MUTED);
        panel.dispose();
    }

    private void drawTournamentBanner(
            Graphics2D g, int panelX, int panelY, double scale, GameLevel level) {
        int x = 14;
        int y = 14;
        int width = 872;
        int height = 92;
        Color bannerColor = switch (level) {
            case BARANGAY -> new Color(211, 51, 45);
            case CITY -> new Color(39, 93, 177);
            case PROVINCIAL -> new Color(38, 105, 78);
            case TRAINING -> throw new IllegalArgumentException(
                    "Training does not use the tournament selection screen.");
        };
        g.setColor(bannerColor);
        g.fillRect(x, y, width, height);
        g.setColor(PickleBallHomeScreen.Palette.GOLD_TRIM);
        g.setStroke(new BasicStroke(3f));
        g.drawRect(x, y, width, height);

        PickleBallHomeScreen.PixelFont.draw(
                g, "TOURNAMENT " + level.ordinal(), 38, 29, 1, 1,
                PickleBallHomeScreen.Palette.TEXT_WHITE);
        PickleBallHomeScreen.PixelFont.draw(
                g, level.getDisplayName(), 38, 48, 4, 1,
                PickleBallHomeScreen.Palette.TEXT_WHITE);

        int completed = playerProgress.getCompletedOpponentCount(level);
        PickleBallHomeScreen.PixelFont.draw(
                g, "DEFEATED " + completed + "/" + level.getOpponentCount(),
                674, 30, 2, 1, PickleBallHomeScreen.Palette.TEXT_WHITE);
        for (int opponent = 1; opponent <= level.getOpponentCount(); opponent++) {
            int progressX = 686 + (opponent - 1) * 38;
            boolean defeated = playerProgress.isOpponentDefeated(level, opponent);
            g.setColor(defeated ? new Color(34, 128, 83) : new Color(19, 31, 55));
            g.fillRect(progressX, 58, 31, 17);
            g.setColor(defeated ? new Color(137, 255, 190)
                    : PickleBallHomeScreen.Palette.TEXT_WHITE);
            g.setStroke(new BasicStroke(2f));
            g.drawRect(progressX, 58, 31, 17);
        }

        levelSelectionCloseButtonBounds.setBounds(
                panelX + (int) Math.round(838 * scale),
                panelY + (int) Math.round(36 * scale),
                (int) Math.round(36 * scale),
                (int) Math.round(36 * scale));
        drawPixelButton(g, 838, 36, 36, 36, "X", false, 3);
    }

    private void drawSelectedOpponentCourt(Graphics2D g, GameLevel level) {
        int x = 20;
        int y = 120;
        int width = 392;
        int height = 390;
        boolean unlocked = isOpponentUnlocked(level.ordinal(), selectedOpponentIndex);
        boolean defeated = playerProgress.isOpponentDefeated(level, selectedOpponentIndex);
        BufferedImage opponent = unlocked
                ? levelSelectionCharacters[level.ordinal()][selectedOpponentIndex - 1]
                : lockedLevelSelectionCharacters[level.ordinal()][selectedOpponentIndex - 1];

        g.setColor(new Color(8, 15, 31));
        g.fillRect(x, y, width, height);
        g.setColor(PickleBallHomeScreen.Palette.GOLD_TRIM);
        g.setStroke(new BasicStroke(2f));
        g.drawRect(x, y, width, height);

        String name = getMapOpponentName(level, selectedOpponentIndex);
        int nameScale = PickleBallHomeScreen.PixelFont.getWidth(name, 2, 1) <= 275 ? 2 : 1;
        PickleBallHomeScreen.PixelFont.draw(
                g, name, x + 12, y + 13, nameScale, 1,
                unlocked ? PickleBallHomeScreen.Palette.TEXT_WHITE
                        : PickleBallHomeScreen.Palette.TEXT_MUTED);
        drawDifficultyPill(g, x + width - 112, y + 9,
                level.getOpponent(selectedOpponentIndex).getDifficulty(),
                unlocked ? PickleBallHomeScreen.Palette.RIVAL_CYAN
                        : new Color(71, 85, 105));

        int courtX = x + 4;
        int courtY = y + 42;
        int courtWidth = width - 8;
        int courtHeight = 251;
        drawCoverImage(g, levelSelectionCourts[level.ordinal()],
                courtX, courtY, courtWidth, courtHeight);
        if (!unlocked) {
            g.setColor(new Color(12, 18, 35, 95));
            g.fillRect(courtX, courtY, courtWidth, courtHeight);
        }

        int spriteSize = 188;
        int spriteX = x + (width - spriteSize) / 2;
        int spriteY = courtY + courtHeight - spriteSize;
        g.drawImage(opponent, spriteX, spriteY,
                spriteX + spriteSize, spriteY + spriteSize,
                0, 0, opponent.getWidth(), opponent.getHeight(), null);
        if (!unlocked) {
            drawOpponentLock(g, x + width / 2 + 57, courtY + courtHeight - 36);
        }

        int footerY = y + 293;
        g.setColor(new Color(13, 23, 43));
        g.fillRect(x + 4, footerY, width - 8, 93);
        g.setColor(new Color(71, 85, 105));
        g.drawLine(x + 4, footerY, x + width - 4, footerY);
        PickleBallHomeScreen.PixelFont.draw(
                g, "FIRST WIN", x + 15, footerY + 35, 1, 1,
                PickleBallHomeScreen.Palette.TEXT_WHITE);
        drawCoinIcon(g, x + 105, footerY + 25, 20);
        PickleBallHomeScreen.PixelFont.draw(
                g, level.getCoinReward() + " COINS", x + 133, footerY + 31, 2, 1,
                PickleBallHomeScreen.Palette.TEXT_WHITE);
        drawExperienceIcon(g, x + 274, footerY + 25, 20);
        PickleBallHomeScreen.PixelFont.draw(
                g, level.getExperienceReward() + " EXP", x + 302, footerY + 31, 2, 1,
                PickleBallHomeScreen.Palette.TEXT_WHITE);
        if (defeated) {
            drawSelectionCheck(g, x + width - 32, y + height - 19);
        }

    }

    private void drawDifficultyPill(Graphics2D g, int x, int y, String difficulty, Color color) {
        int width = PickleBallHomeScreen.PixelFont.getWidth(difficulty, 1, 1) + 18;
        g.setColor(color);
        g.fillRect(x, y, width, 24);
        PickleBallHomeScreen.PixelFont.drawCentered(
                g, difficulty, x + width / 2, y + 8, 1, 1,
                new Color(15, 23, 42));
    }

    private void drawCoverImage(Graphics2D g, BufferedImage image, int x, int y, int width, int height) {
        Graphics2D clipped = (Graphics2D) g.create();
        clipped.clipRect(x, y, width, height);
        clipped.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        double imageScale = Math.max(width / (double) image.getWidth(),
                height / (double) image.getHeight());
        int drawWidth = (int) Math.ceil(image.getWidth() * imageScale);
        int drawHeight = (int) Math.ceil(image.getHeight() * imageScale);
        clipped.drawImage(image,
                x + (width - drawWidth) / 2, y + (height - drawHeight) / 2,
                drawWidth, drawHeight, null);
        clipped.dispose();
    }

    private void drawTournamentOpponentList(
            Graphics2D g, int panelX, int panelY, double scale, GameLevel level) {
        int x = 430;
        int y = 120;
        int width = 446;
        int height = 92;
        int gap = 10;

        for (int opponentIndex = 1; opponentIndex <= level.getOpponentCount(); opponentIndex++) {
            int cardY = y + (opponentIndex - 1) * (height + gap);
            if (opponentIndex > 1) {
                drawOpponentOrderArrow(g, x + width / 2, cardY - gap / 2);
            }
            boolean unlocked = isOpponentUnlocked(level.ordinal(), opponentIndex);
            boolean defeated = playerProgress.isOpponentDefeated(level, opponentIndex);
            boolean selected = selectedOpponentIndex == opponentIndex;
            if (selected) {
                g.setColor(new Color(255, 202, 40, 45));
                g.fillRect(x - 4, cardY - 4, width + 8, height + 8);
            }
            g.setColor(selected ? new Color(43, 61, 111)
                    : unlocked ? new Color(25, 42, 67) : new Color(18, 27, 43));
            g.fillRect(x, cardY, width, height);
            g.setColor(selected ? PickleBallHomeScreen.Palette.GOLD_TRIM
                    : defeated ? new Color(74, 222, 128)
                            : unlocked ? new Color(71, 85, 105)
                                    : new Color(55, 67, 87));
            g.setStroke(new BasicStroke(selected ? 3f : 2f));
            g.drawRect(x + 1, cardY + 1, width - 2, height - 2);

            int spriteSize = 72;
            BufferedImage sprite = unlocked
                    ? levelSelectionCharacters[level.ordinal()][opponentIndex - 1]
                    : lockedLevelSelectionCharacters[level.ordinal()][opponentIndex - 1];
            g.drawImage(sprite, x + 12, cardY + 9,
                    x + 12 + spriteSize, cardY + 9 + spriteSize,
                    0, 0, sprite.getWidth(), sprite.getHeight(), null);
            if (!unlocked) {
                drawOpponentLock(g, x + 72, cardY + 69);
            }

            String opponentName = opponentIndex + ". " + getMapOpponentName(level, opponentIndex);
            int nameScale = PickleBallHomeScreen.PixelFont.getWidth(opponentName, 2, 1) <= 258
                    ? 2 : 1;
            PickleBallHomeScreen.PixelFont.draw(
                    g, opponentName, x + 94, cardY + 15, nameScale, 1,
                    unlocked ? PickleBallHomeScreen.Palette.TEXT_WHITE
                            : PickleBallHomeScreen.Palette.TEXT_MUTED);

            int starY = cardY + 55;
            for (int star = 0; star < opponentIndex; star++) {
                drawProgressionStar(g, x + 104 + star * 17, starY, 6,
                        unlocked ? PickleBallHomeScreen.Palette.BALL_YELLOW
                                : new Color(91, 103, 120));
            }
            PickleBallHomeScreen.PixelFont.draw(
                    g, level.getOpponent(opponentIndex).getDifficulty(),
                    x + 105 + opponentIndex * 17, cardY + 42, 1, 1,
                    unlocked ? PickleBallHomeScreen.Palette.RIVAL_CYAN
                            : PickleBallHomeScreen.Palette.TEXT_MUTED);

            if (defeated) {
                drawSelectionCheck(g, x + width - 18, cardY + 17);
                PickleBallHomeScreen.PixelFont.draw(
                        g, "DEFEATED", x + width - 82, cardY + 58, 1, 1,
                        new Color(74, 222, 128));
            } else if (unlocked) {
                if (level == GameLevel.BARANGAY) {
                    PickleBallHomeScreen.PixelFont.drawCentered(
                            g, selected ? "SELECTED" : "AVAILABLE",
                            x + width - 48, cardY + 50, 1, 1,
                            selected ? PickleBallHomeScreen.Palette.BALL_YELLOW
                                    : PickleBallHomeScreen.Palette.RIVAL_CYAN);
                } else {
                    drawPixelButton(g, x + width - 82, cardY + 34, 70, 27, "READY", true, 1);
                }
            } else {
                String requirement = getOpponentUnlockRequirement(level, opponentIndex);
                drawWrappedPixelText(
                        g, requirement, x + 94, cardY + 68,
                        width - 106, 12, 1, 1,
                        new Color(248, 113, 113));
            }

            opponentSelectionCardBounds[opponentIndex - 1].setBounds(
                    panelX + (int) Math.round(x * scale),
                    panelY + (int) Math.round(cardY * scale),
                    (int) Math.round(width * scale),
                    (int) Math.round(height * scale));
        }
    }

    private void drawOpponentOrderArrow(Graphics2D g, int centerX, int centerY) {
        g.setColor(PickleBallHomeScreen.Palette.GOLD_TRIM);
        g.setStroke(new BasicStroke(2f));
        g.drawLine(centerX, centerY - 4, centerX, centerY + 3);
        g.drawLine(centerX - 3, centerY, centerX, centerY + 3);
        g.drawLine(centerX + 3, centerY, centerX, centerY + 3);
    }

    private void drawTournamentChallengeButton(
            Graphics2D g, int panelX, int panelY, double scale, GameLevel level) {
        int x = 430;
        int y = 426;
        int width = 446;
        int height = 82;
        boolean unlocked = isOpponentUnlocked(level.ordinal(), selectedOpponentIndex);
        boolean defeated = playerProgress.isOpponentDefeated(level, selectedOpponentIndex);
        levelSelectionPlayButtonBounds.setBounds(
                panelX + (int) Math.round(x * scale),
                panelY + (int) Math.round(y * scale),
                (int) Math.round(width * scale),
                (int) Math.round(height * scale));

        if (unlocked) {
            drawPixelButton(g, x, y, width, height,
                    defeated ? "REMATCH >" : "CHALLENGE >", true, 4);
            return;
        }

        g.setColor(new Color(24, 34, 52));
        g.fillRect(x, y, width, height);
        g.setColor(new Color(71, 85, 105));
        g.setStroke(new BasicStroke(2f));
        g.drawRect(x + 1, y + 1, width - 2, height - 2);
        drawWrappedPixelText(
                g, getOpponentUnlockRequirement(level, selectedOpponentIndex),
                x + 20, y + 22, width - 40, 16, 2, 1,
                PickleBallHomeScreen.Palette.TEXT_MUTED);
    }

    private String getLevelUnlockRequirement(GameLevel level) {
        GameLevel prerequisite = GameLevel.values()[level.ordinal() - 1];
        int prerequisiteOpponents = prerequisite.getOpponentCount();
        return "DEFEAT "
                + (prerequisiteOpponents == 1 ? "THE " : "ALL " + prerequisiteOpponents + " ")
                + prerequisite.getDisplayName()
                + (prerequisiteOpponents == 1 ? " OPPONENT" : " OPPONENTS");
    }

    private String getOpponentUnlockRequirement(GameLevel level, int opponentIndex) {
        if (!isLevelUnlocked(level.ordinal())) {
            return getLevelUnlockRequirement(level);
        }
        return "DEFEAT OPPONENT " + (opponentIndex - 1);
    }

    private void drawProgressionStar(Graphics2D g, int centerX, int centerY, int radius, Color color) {
        Polygon star = new Polygon();
        for (int point = 0; point < 10; point++) {
            double angle = -Math.PI / 2 + point * Math.PI / 5;
            int pointRadius = point % 2 == 0 ? radius : Math.max(2, radius / 2);
            star.addPoint(
                    centerX + (int) Math.round(Math.cos(angle) * pointRadius),
                    centerY + (int) Math.round(Math.sin(angle) * pointRadius));
        }
        g.setColor(color);
        g.fillPolygon(star);
    }

    private String getLevelSelectionTitle(int levelRow) {
        return getGameLevel(levelRow).getDisplayName();
    }

    private GameLevel getGameLevel(int levelRow) {
        if (levelRow < 0 || levelRow >= GameLevel.values().length) {
            throw new IllegalStateException("Unknown level selection row: " + levelRow);
        }
        return GameLevel.values()[levelRow];
    }

    private void drawLevelSelectionRow(
            Graphics2D g, int panelX, int panelY, double scale, int levelRow) {
        for (Rectangle cardBounds : opponentSelectionCardBounds) {
            cardBounds.setBounds(0, 0, 0, 0);
        }
        GameLevel level = getGameLevel(levelRow);
        int[] cardXs = level.getOpponentCount() == 1
                ? new int[] { 256 }
                : new int[] { 24, 256, 488 };
        for (int opponentIndex = 1; opponentIndex <= level.getOpponentCount(); opponentIndex++) {
            int cardX = cardXs[opponentIndex - 1];
            int cardY = 132;
            int cardWidth = 208;
            int cardHeight = 178;
            boolean unlocked = isOpponentUnlocked(levelRow, opponentIndex);
            boolean defeated = playerProgress.isOpponentDefeated(level, opponentIndex);
            boolean selected = selectedOpponentIndex == opponentIndex;
            g.setColor(unlocked ? new Color(25, 42, 67) : new Color(18, 27, 43));
            g.fillRect(cardX, cardY, cardWidth, cardHeight);
            g.setColor(!unlocked ? new Color(71, 85, 105)
                    : selected ? new Color(74, 222, 128) : new Color(71, 85, 105));
            g.setStroke(new BasicStroke(selected ? 2.5f : 1.5f));
            g.drawRect(cardX + 1, cardY + 1, cardWidth - 2, cardHeight - 2);
            PickleBallHomeScreen.PixelFont.drawCentered(
                    g, "OPPONENT " + opponentIndex,
                    cardX + cardWidth / 2, cardY + 10, 2, 1,
                    PickleBallHomeScreen.Palette.BALL_YELLOW);
            g.setColor(new Color(15, 23, 42));
            g.fillOval(cardX + 78, cardY + 28, 52, 52);
            BufferedImage opponent = unlocked
                    ? levelSelectionCharacters[levelRow][opponentIndex - 1]
                    : lockedLevelSelectionCharacters[levelRow][opponentIndex - 1];
            g.drawImage(opponent, cardX + 80, cardY + 29, 48, 48, null);
            if (!unlocked) {
                drawOpponentLock(g, cardX + 121, cardY + 70);
            }
            String opponentName = getMapOpponentName(level, opponentIndex);
            int nameScale = PickleBallHomeScreen.PixelFont.getWidth(opponentName, 2, 1)
                    <= cardWidth - 12 ? 2 : 1;
            PickleBallHomeScreen.PixelFont.drawCentered(
                    g, opponentName,
                    cardX + cardWidth / 2, cardY + 87, nameScale, 1,
                    unlocked ? PickleBallHomeScreen.Palette.TEXT_WHITE
                            : PickleBallHomeScreen.Palette.TEXT_MUTED);
            PickleBallHomeScreen.PixelFont.drawCentered(
                    g, level.getOpponent(opponentIndex).getDifficulty(),
                    cardX + cardWidth / 2, cardY + 108, 2, 1,
                    PickleBallHomeScreen.Palette.RIVAL_CYAN);
            String status = defeated ? "COMPLETED" : unlocked ? "AVAILABLE" : "LOCKED";
            PickleBallHomeScreen.PixelFont.drawCentered(
                    g, status, cardX + cardWidth / 2, cardY + 130, 2, 1,
                    defeated ? new Color(74, 222, 128) : unlocked
                            ? PickleBallHomeScreen.Palette.BALL_YELLOW
                            : PickleBallHomeScreen.Palette.TEXT_MUTED);
            opponentSelectionCardBounds[opponentIndex - 1].setBounds(
                    panelX + (int) Math.round(cardX * scale),
                    panelY + (int) Math.round(cardY * scale),
                    (int) Math.round(cardWidth * scale),
                    (int) Math.round(cardHeight * scale));
        }
    }

    private void drawRewardOverlay(Graphics2D g, int vw, int vh) {
        double scale = Math.min(1.05, Math.min((vw - 32.0) / 1100.0, (vh - 32.0) / 660.0));
        scale = Math.max(0.1, scale);
        int panelX = (vw - (int) Math.round(1100 * scale)) / 2;
        int panelY = (vh - (int) Math.round(660 * scale)) / 2;
        g.setColor(new Color(0, 0, 0, 175));
        g.fillRect(0, 0, vw, vh);

        Graphics2D panel = (Graphics2D) g.create();
        panel.translate(panelX, panelY);
        panel.scale(scale, scale);
        enablePixelArtRendering(panel);
        panel.setColor(new Color(15, 23, 42, 250));
        panel.fillRect(0, 0, 1100, 660);
        panel.setColor(PickleBallHomeScreen.Palette.GOLD_TRIM);
        panel.setStroke(new BasicStroke(4f));
        panel.drawRect(2, 2, 1095, 655);

        boolean won = lastMatchResult != null && lastMatchResult.won;
        boolean champion = won && lastMatchResult.provincialChampion;
        GameLevel level = lastMatchLevel == null ? GameLevel.TRAINING : lastMatchLevel;
        int opponentIndex = Math.max(1,
                Math.min(level.getOpponentCount(), lastMatchOpponentIndex));

        drawVictoryBanner(panel, level, opponentIndex, won, champion);
        drawVictoryOpponentCourt(panel, level, opponentIndex, won);
        drawVictoryRewardCard(panel, 396, 180, 306, 184, true,
                won ? lastMatchResult.coinsEarned : 0, playerProgress.getCoins());
        drawVictoryRewardCard(panel, 718, 180, 340, 184, false,
                won ? lastMatchResult.experienceEarned : 0,
                playerProgress.getTotalExperience());
        drawRewardNotice(panel, 396, 380, 662, 52, won);
        drawVictoryExperiencePanel(panel, 44, 454, 1012, 100);
        if (!progressStatusMessage.isEmpty()) {
            PickleBallHomeScreen.PixelFont.draw(
                    panel, progressStatusMessage, 50, 564, 1, 1,
                    new Color(248, 113, 113));
        }

        int[] buttonXs = { 44, 316, 588 };
        int[] buttonWidths = { 252, 252, 468 };
        String[] labels = { "LEVEL SELECT", "REMATCH", "CONTINUE >" };
        for (int button = 0; button < labels.length; button++) {
            drawPixelButton(panel, buttonXs[button], 580, buttonWidths[button], 64,
                    labels[button], button == 2, 3);
            rewardButtonBounds[button].setBounds(
                    panelX + (int) Math.round(buttonXs[button] * scale),
                    panelY + (int) Math.round(580 * scale),
                    (int) Math.round(buttonWidths[button] * scale),
                    (int) Math.round(64 * scale));
        }
        panel.dispose();
    }

    private void drawVictoryBanner(
            Graphics2D g, GameLevel level, int opponentIndex, boolean won, boolean champion) {
        g.setColor(new Color(211, 51, 45));
        g.fillRect(18, 18, 1064, 144);
        g.setColor(PickleBallHomeScreen.Palette.GOLD_TRIM);
        g.setStroke(new BasicStroke(4f));
        g.drawRect(18, 18, 1064, 144);
        g.fillRect(20, 156, 1060, 5);

        String heading = champion ? "PROVINCIAL CHAMPION!" : won ? "VICTORY!" : "DEFEAT";
        int headingScale = champion ? 4 : 6;
        while (headingScale > 2
                && PickleBallHomeScreen.PixelFont.getWidth(heading, headingScale, 1) > 720) {
            headingScale--;
        }
        Color headingColor = won ? PickleBallHomeScreen.Palette.BALL_YELLOW
                : new Color(255, 190, 96);
        PickleBallHomeScreen.PixelFont.drawCentered(
                g, heading, 550, 44, headingScale, 1, headingColor);
        if (won) {
            drawProgressionStar(g, 344, 78, 30, PickleBallHomeScreen.Palette.BALL_YELLOW);
            drawProgressionStar(g, 756, 78, 30, PickleBallHomeScreen.Palette.BALL_YELLOW);
        }

        String opponentName = lastMatchWasTutorial ? "TRAINING TUTORIAL"
                : getMapOpponentName(level, opponentIndex);
        String subtitle = level.getDisplayName() + " - " + opponentName;
        PickleBallHomeScreen.PixelFont.drawCentered(
                g, subtitle, 550, 119, 2, 1, PickleBallHomeScreen.Palette.TEXT_WHITE);
    }

    private void drawVictoryOpponentCourt(
            Graphics2D g, GameLevel level, int opponentIndex, boolean won) {
        int x = 44;
        int y = 180;
        int width = 330;
        int height = 252;
        g.setColor(new Color(7, 14, 30));
        g.fillRect(x, y, width, height);
        drawCoverImage(g, levelSelectionCourts[level.ordinal()],
                x + 4, y + 4, width - 8, height - 8);

        BufferedImage opponent = levelSelectionCharacters[level.ordinal()][opponentIndex - 1];
        int spriteSize = 184;
        int spriteX = x + (width - spriteSize) / 2;
        int spriteY = y + height - spriteSize - 3;
        g.drawImage(opponent, spriteX, spriteY,
                spriteX + spriteSize, spriteY + spriteSize,
                0, 0, opponent.getWidth(), opponent.getHeight(), null);
        g.setColor(new Color(248, 250, 252));
        g.setStroke(new BasicStroke(3f));
        g.drawRect(x + 1, y + 1, width - 2, height - 2);
        drawMatchResultStamp(g, x + width / 2, y + height - 46,
                won ? "DEFEATED" : "DEFEAT", won);
    }

    private void drawMatchResultStamp(
            Graphics2D g, int centerX, int centerY, String label, boolean won) {
        Graphics2D stamp = (Graphics2D) g.create();
        stamp.rotate(-0.12, centerX, centerY);
        int width = label.length() > 7 ? 206 : 156;
        int height = 42;
        stamp.setColor(new Color(255, 255, 255));
        stamp.fillRect(centerX - width / 2 - 3, centerY - height / 2 - 3,
                width + 6, height + 6);
        stamp.setColor(won ? new Color(211, 51, 45) : new Color(75, 85, 99));
        stamp.fillRect(centerX - width / 2, centerY - height / 2, width, height);
        PickleBallHomeScreen.PixelFont.drawCentered(
                stamp, label, centerX, centerY - 4, 2, 1, Color.WHITE);
        stamp.dispose();
    }

    private void drawVictoryRewardCard(
            Graphics2D g, int x, int y, int width, int height,
            boolean coin, int earned, long total) {
        Color accent = coin ? PickleBallHomeScreen.Palette.GOLD_TRIM
                : PickleBallHomeScreen.Palette.RIVAL_CYAN;
        g.setColor(new Color(17, 29, 61));
        g.fillRect(x, y, width, height);
        g.setColor(accent);
        g.setStroke(new BasicStroke(4f));
        g.drawRect(x + 1, y + 1, width - 2, height - 2);

        int iconSize = 46;
        String earnedText = "+" + earned;
        String rewardLabel = coin ? "COINS" : "EXP";
        int amountScale = 4;
        int labelScale = 2;
        int earnedTextWidth = PickleBallHomeScreen.PixelFont.getWidth(earnedText, amountScale, 1);
        int rewardLabelWidth = PickleBallHomeScreen.PixelFont.getWidth(rewardLabel, labelScale, 1);
        int iconTextGap = 10;
        int textGap = 10;
        int rewardRowWidth = iconSize + iconTextGap + earnedTextWidth
                + textGap + rewardLabelWidth;
        int rewardRowX = x + (width - rewardRowWidth) / 2;
        int iconY = y + 32;
        if (coin) {
            drawCoinIcon(g, rewardRowX, iconY, iconSize);
        } else {
            drawExperienceIcon(g, rewardRowX, iconY, iconSize);
        }

        int amountX = rewardRowX + iconSize + iconTextGap;
        int amountY = iconY + (iconSize - 7 * amountScale) / 2;
        PickleBallHomeScreen.PixelFont.draw(
                g, earnedText, amountX, amountY, amountScale, 1, accent);
        PickleBallHomeScreen.PixelFont.draw(
                g, rewardLabel, amountX + earnedTextWidth + textGap,
                iconY + (iconSize - 7 * labelScale) / 2,
                labelScale, 1, PickleBallHomeScreen.Palette.TEXT_WHITE);
        PickleBallHomeScreen.PixelFont.drawCentered(
                g, "TOTAL " + total, x + width / 2, y + 126, 2, 1,
                new Color(203, 213, 225));
    }

    private void drawRewardNotice(
            Graphics2D g, int x, int y, int width, int height, boolean won) {
        String newOpponent = lastMatchResult == null
                ? null : lastMatchResult.newlyUnlockedOpponentName;
        String message = null;
        boolean isNewUnlock = newOpponent != null;
        if (isNewUnlock) {
            message = "OPPONENT UNLOCKED: " + newOpponent;
        } else if (won && lastMatchResult.levelCompleted) {
            message = lastMatchResult.provincialChampion
                    ? "ALL LEVELS CLEARED!" : "LEVEL COMPLETED!";
        } else if (won && lastMatchWasTutorial) {
            message = "PRACTICE MATCH - NO PROGRESSION REWARDS";
        } else if (won && !lastMatchResult.firstVictory) {
            message = "REPLAY - REWARDS ALREADY CLAIMED";
        }
        if (message == null) {
            return;
        }

        g.setColor(new Color(38, 55, 116));
        g.fillRect(x, y, width, height);
        g.setColor(isNewUnlock ? Color.WHITE : new Color(96, 116, 179));
        g.setStroke(new BasicStroke(3f));
        g.drawRect(x + 1, y + 1, width - 2, height - 2);

        if (isNewUnlock) {
            g.setColor(PickleBallHomeScreen.Palette.BALL_YELLOW);
            g.fillRect(x + 18, y + 11, 72, 30);
            PickleBallHomeScreen.PixelFont.drawCentered(
                    g, "NEW", x + 54, y + 20, 2, 1,
                    PickleBallHomeScreen.Palette.BTN_OUTLINE);
            int scale = PickleBallHomeScreen.PixelFont.getWidth(message, 2, 1)
                    <= width - 132 ? 2 : 1;
            PickleBallHomeScreen.PixelFont.draw(
                    g, message, x + 108, y + 19, scale, 1,
                    PickleBallHomeScreen.Palette.TEXT_WHITE);
        } else {
            PickleBallHomeScreen.PixelFont.drawCentered(
                    g, message, x + width / 2, y + 20, 1, 1,
                    PickleBallHomeScreen.Palette.TEXT_WHITE);
        }
    }

    private void drawVictoryExperiencePanel(Graphics2D g, int x, int y, int width, int height) {
        long displayedExperience = getDisplayedRewardExperience();
        PlayerProgress.ExperienceProgress progress =
                PlayerProgress.getExperienceProgressAt(displayedExperience);
        boolean didLevelUp = lastMatchResult != null && lastMatchResult.didLevelUp();

        g.setColor(new Color(17, 29, 61));
        g.fillRect(x, y, width, height);
        g.setColor(new Color(57, 72, 125));
        g.setStroke(new BasicStroke(4f));
        g.drawRect(x + 1, y + 1, width - 2, height - 2);

        int badgeX = x + 20;
        int badgeY = y + 12;
        g.setColor(didLevelUp ? new Color(71, 222, 128)
                : new Color(43, 61, 111));
        g.fillRect(badgeX, badgeY, 62, height - 24);
        PickleBallHomeScreen.PixelFont.drawCentered(
                g, "LV", badgeX + 31, badgeY + 9, 1, 1,
                didLevelUp ? new Color(15, 23, 42) : PickleBallHomeScreen.Palette.TEXT_WHITE);
        PickleBallHomeScreen.PixelFont.drawCentered(
                g, Integer.toString(progress.playerLevel), badgeX + 31, badgeY + 28, 3, 1,
                didLevelUp ? new Color(15, 23, 42) : PickleBallHomeScreen.Palette.TEXT_WHITE);

        if (didLevelUp) {
            if (((int) (animTime * 4) & 1) == 0) {
                PickleBallHomeScreen.PixelFont.draw(
                        g, "LEVEL UP!", x + 100, y + 18, 2, 1,
                        new Color(74, 222, 128));
            }
        } else {
            PickleBallHomeScreen.PixelFont.draw(
                    g, "EXPERIENCE", x + 100, y + 18, 1, 1,
                    PickleBallHomeScreen.Palette.TEXT_MUTED);
        }

        String expText = progress.experienceRequiredForNextLevel == 0
                ? "MAX LEVEL"
                : progress.experienceIntoLevel + " / "
                        + progress.experienceRequiredForNextLevel + " EXP";
        PickleBallHomeScreen.PixelFont.draw(
                g, expText, x + width - 196, y + 18, 1, 1,
                PickleBallHomeScreen.Palette.TEXT_WHITE);

        double fill = progress.experienceRequiredForNextLevel == 0 ? 1.0
                : progress.experienceIntoLevel
                        / (double) progress.experienceRequiredForNextLevel;
        drawAnimatedExperienceBar(g, x + 100, y + 52, width - 124, 22, fill);
    }

    private void drawAnimatedExperienceBar(
            Graphics2D g, int x, int y, int width, int height, double progress) {
        g.setColor(new Color(8, 15, 31));
        g.fillRect(x, y, width, height);
        int fillWidth = (int) Math.round(width * Math.max(0, Math.min(1, progress)));
        if (fillWidth > 0) {
            g.setColor(new Color(91, 205, 255));
            g.fillRect(x, y, fillWidth, height);
            Shape previousClip = g.getClip();
            g.clipRect(x, y, fillWidth, height);
            g.setColor(new Color(175, 233, 255));
            int stripeOffset = rewardExperienceAnimating
                    ? (int) Math.floor((animTime * 30) % 18) : 0;
            for (int stripeX = x - height + stripeOffset;
                    stripeX < x + fillWidth; stripeX += 18) {
                Polygon stripe = new Polygon(
                        new int[] { stripeX, stripeX + 7, stripeX + 7 + height, stripeX + height },
                        new int[] { y + height, y + height, y, y }, 4);
                g.fillPolygon(stripe);
            }
            g.setClip(previousClip);
            g.setColor(Color.WHITE);
            g.fillRect(x + fillWidth - 3, y, 3, height);
        }
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(3f));
        g.drawRect(x, y, width, height);
    }

    private long getDisplayedRewardExperience() {
        if (!rewardExperienceAnimating) {
            return playerProgress.getTotalExperience();
        }
        double fraction = Math.min(1.0,
                rewardExperienceAnimationElapsed / REWARD_EXPERIENCE_ANIMATION_SECONDS);
        long gained = rewardExperienceAnimationEnd - rewardExperienceAnimationStart;
        return rewardExperienceAnimationStart + Math.round(gained * fraction);
    }

    private void startRewardExperienceAnimation() {
        stopRewardExperienceAnimation();
        if (lastMatchResult == null || !lastMatchResult.won || !lastMatchResult.firstVictory
                || lastMatchResult.experienceEarned <= 0) {
            return;
        }
        rewardExperienceAnimationEnd = playerProgress.getTotalExperience();
        rewardExperienceAnimationStart = Math.max(
                0, rewardExperienceAnimationEnd - lastMatchResult.experienceEarned);
        if (rewardExperienceAnimationEnd > rewardExperienceAnimationStart) {
            rewardExperienceAnimationElapsed = 0;
            rewardExperienceAnimating = true;
        }
    }

    private void updateRewardExperienceAnimation(double dt) {
        if (!rewardExperienceAnimating) {
            return;
        }
        rewardExperienceAnimationElapsed = Math.min(
                REWARD_EXPERIENCE_ANIMATION_SECONDS,
                rewardExperienceAnimationElapsed + Math.max(0, dt));
        if (rewardExperienceAnimationElapsed >= REWARD_EXPERIENCE_ANIMATION_SECONDS) {
            rewardExperienceAnimating = false;
        }
    }

    private void stopRewardExperienceAnimation() {
        rewardExperienceAnimating = false;
    }

    private void drawCoinIcon(Graphics2D g, int x, int y, int size) {
        int unit = Math.max(1, size / 14);
        int[] rowWidths = { 6, 10, 12, 14, 14, 14, 14, 14, 14, 14, 12, 10, 6 };
        int iconWidth = 14 * unit;
        int iconHeight = rowWidths.length * unit;
        int originX = x + (size - iconWidth) / 2;
        int originY = y + getRewardIconBobOffset() + (size - iconHeight) / 2;
        Color outline = new Color(86, 51, 0);
        Color gold = new Color(255, 184, 0);
        Color highlight = new Color(255, 229, 107);
        Color shade = new Color(201, 121, 0);
        for (int row = 0; row < rowWidths.length; row++) {
            int rowWidth = rowWidths[row] * unit;
            int rowX = originX + (iconWidth - rowWidth) / 2;
            int rowY = originY + row * unit;
            g.setColor(outline);
            g.fillRect(rowX, rowY, rowWidth, unit);
            if (rowWidth > 2 * unit) {
                g.setColor(row < 4 ? highlight : gold);
                g.fillRect(rowX + unit, rowY, rowWidth - 2 * unit, unit);
            }
        }
        g.setColor(shade);
        g.fillRect(originX + 9 * unit, originY + 4 * unit, 2 * unit, 6 * unit);
        g.setColor(highlight);
        g.fillRect(originX + 4 * unit, originY + 2 * unit, 3 * unit, unit);
        PickleBallHomeScreen.PixelFont.drawCentered(
                g, "C", x + size / 2, originY + iconHeight / 2 - 3,
                Math.max(1, unit), 1, outline);
    }

    private void drawExperienceIcon(Graphics2D g, int x, int y, int size) {
        int bob = getRewardIconBobOffset();
        int centerX = x + size / 2;
        int centerY = y + size / 2 + bob;
        int radius = Math.max(4, size / 2 - 1);
        drawProgressionStar(g, centerX, centerY, radius, new Color(8, 57, 91));
        drawProgressionStar(g, centerX, centerY, Math.max(3, radius - Math.max(2, size / 9)),
                new Color(56, 189, 248));
        g.setColor(new Color(191, 244, 255));
        int highlightSize = Math.max(2, size / 8);
        g.fillRect(centerX - highlightSize, centerY - size / 4,
                highlightSize, highlightSize);
    }

    private int getRewardIconBobOffset() {
        return (int) Math.round(Math.sin(animTime * 3.2) * 2.0);
    }

    private void openRewardLevelSelection(boolean continueProgression) {
        stopRewardExperienceAnimation();
        GameLevel targetLevel = lastMatchLevel == null ? GameLevel.TRAINING : lastMatchLevel;
        if (continueProgression && lastMatchResult != null && lastMatchResult.won
                && lastMatchResult.levelCompleted) {
            GameLevel nextLevel = targetLevel.getNextLevel();
            if (nextLevel != null && playerProgress.isLevelUnlocked(nextLevel)) {
                targetLevel = nextLevel;
            }
        }
        selectLevel(targetLevel.ordinal());
        currentScene = Scene.LEVEL_SELECT;
        repaint();
    }

    private int getUnlockedOpponentCount(int levelRow) {
        return AdminCommandState.opponentsUnlocked ? 3
                : isLevelUnlocked(levelRow)
                        ? playerProgress.getNextOpponentIndex(getGameLevel(levelRow)) : 0;
    }

    private boolean isLevelUnlocked(int levelRow) {
        return AdminCommandState.opponentsUnlocked
                || playerProgress.isLevelUnlocked(getGameLevel(levelRow));
    }

    private boolean isOpponentUnlocked(int levelRow, int opponentIndex) {
        return AdminCommandState.opponentsUnlocked
                || playerProgress.isOpponentUnlocked(getGameLevel(levelRow), opponentIndex);
    }

    private void drawSelectionCheck(Graphics2D g, int centerX, int centerY) {
        g.setColor(new Color(22, 163, 74));
        g.fillOval(centerX - 8, centerY - 8, 16, 16);
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(2f));
        g.drawLine(centerX - 4, centerY, centerX - 1, centerY + 3);
        g.drawLine(centerX - 1, centerY + 3, centerX + 5, centerY - 4);
    }

    private int getLevelSelectionCardAt(Point point) {
        for (int opponent = 0; opponent < opponentSelectionCardBounds.length; opponent++) {
            if (opponentSelectionCardBounds[opponent].contains(point)) {
                return opponent;
            }
        }
        return -1;
    }

    private void selectLevel(int levelRow) {
        selectedLevelRow = levelRow;
        selectedCourtBackgroundAsset = getGameLevel(levelRow).getCourtAsset();
        int nextOpponent = playerProgress.getNextOpponentIndex(getGameLevel(levelRow));
        selectedOpponentIndex = Math.max(1, Math.min(3, nextOpponent));
    }

    private void drawOpponentLock(Graphics2D g, int centerX, int centerY) {
        g.setColor(new Color(15, 23, 42, 240));
        g.fillOval(centerX - 13, centerY - 13, 26, 26);
        g.setColor(new Color(203, 213, 225));
        g.setStroke(new BasicStroke(2f));
        g.drawArc(centerX - 5, centerY - 9, 10, 11, 0, 180);
        g.fillRoundRect(centerX - 8, centerY - 3, 16, 13, 2, 2);
        g.setColor(new Color(51, 65, 85));
        g.fillOval(centerX - 1, centerY + 1, 3, 3);
        g.fillRect(centerX, centerY + 3, 1, 4);
    }

    private static void drawPixelPanel(Graphics2D g, int x, int y, int w, int h) {
        g.setColor(PickleBallHomeScreen.Palette.BTN_OUTLINE);
        g.fillRect(x, y, w, h);
        g.setColor(PickleBallHomeScreen.Palette.MODAL_BG);
        g.fillRect(x + 2, y + 2, w - 4, h - 4);
        g.setColor(PickleBallHomeScreen.Palette.GOLD_TRIM);
        g.drawRect(x + 2, y + 2, w - 5, h - 5);
    }

    private static void drawPixelButton(
            Graphics2D g, int x, int y, int w, int h, String label, boolean selected, int scale) {
        g.setColor(PickleBallHomeScreen.Palette.BTN_OUTLINE);
        g.fillRect(x, y, w, h);
        g.setColor(selected
                ? PickleBallHomeScreen.Palette.BTN_ACTIVE_BG
                : PickleBallHomeScreen.Palette.BTN_IDLE_BG);
        g.fillRect(x + 2, y + 2, w - 4, h - 4);

        g.setColor(selected
                ? PickleBallHomeScreen.Palette.BTN_ACTIVE_HI
                : PickleBallHomeScreen.Palette.GOLD_TRIM);
        g.fillRect(x + 2, y + 2, w - 4, 2);
        g.fillRect(x + 2, y + 2, 2, h - 4);
        g.setColor(selected
                ? PickleBallHomeScreen.Palette.BTN_ACTIVE_SH
                : PickleBallHomeScreen.Palette.BTN_IDLE_SH);
        g.fillRect(x + 2, y + h - 4, w - 4, 2);
        g.fillRect(x + w - 4, y + 2, 2, h - 4);

        Color textColor = selected
                ? PickleBallHomeScreen.Palette.BTN_OUTLINE
                : PickleBallHomeScreen.Palette.TEXT_WHITE;
        int textY = y + (h - 7 * scale) / 2;
        drawPixelCentered(g, label, x + w / 2, textY, scale, 1, textColor);
    }

    private static void drawPixelCentered(
            Graphics2D g, String text, int centerX, int y, int scale, int spacing, Color color) {
        PickleBallHomeScreen.PixelFont.drawCentered(g, text, centerX, y, scale, spacing, color);
    }

    private static void drawWrappedPixelText(
            Graphics2D g, String text, int x, int y, int maxWidth, int lineHeight,
            int scale, int spacing, Color color) {
        String[] words = text.split(" ");
        StringBuilder line = new StringBuilder();
        int curY = y;
        for (String word : words) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (PickleBallHomeScreen.PixelFont.getWidth(candidate, scale, spacing) > maxWidth
                    && line.length() > 0) {
                PickleBallHomeScreen.PixelFont.draw(g, line.toString(), x, curY, scale, spacing, color);
                line = new StringBuilder(word);
                curY += lineHeight;
            } else {
                line = new StringBuilder(candidate);
            }
        }
        if (line.length() > 0) {
            PickleBallHomeScreen.PixelFont.draw(g, line.toString(), x, curY, scale, spacing, color);
        }
    }

    // ------------------------------------------------------------------------
    // 11. GRAPHICS & TEXT HELPERS
    // ------------------------------------------------------------------------
    private static void enableHighQuality(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    }

    private static void enablePixelArtRendering(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
    }

    // ------------------------------------------------------------------------
    // 12. KEYBOARD & MOUSE INPUT HANDLERS
    // ------------------------------------------------------------------------
    private void clearMovementInput() {
        keyUp = false;
        keyDown = false;
        keyLeft = false;
        keyRight = false;
        keySpaceDown = false;
        isMoving = false;
        walkAnimTimer = 0.0;
        if (trainingCourt != null) {
            trainingCourt.clearPressedKeys();
        }
    }

    @Override
    public void keyPressed(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.VK_TAB
                || (e.isControlDown() && e.getKeyCode() == KeyEvent.VK_0)) {
            adminVisible = !adminVisible;
            if (adminVisible) {
                adminInput = "";
                adminStatus = "Commands: unlock | opponent 1-3 | score YOU OPP | win";
            }
            clearMovementInput();
            repaint();
            return;
        }
        if (adminVisible) {
            int code = e.getKeyCode();
            if (code == KeyEvent.VK_ESCAPE) {
                adminVisible = false;
            } else if (code == KeyEvent.VK_ENTER) {
                executeAdminCommand(adminInput);
            } else if (code == KeyEvent.VK_BACK_SPACE && !adminInput.isEmpty()) {
                adminInput = adminInput.substring(0, adminInput.length() - 1);
            } else {
                char typed = e.getKeyChar();
                if (typed >= 32 && typed != 127 && adminInput.length() < 48) {
                    adminInput += typed;
                }
            }
            repaint();
            return;
        }
        if (currentScene == Scene.TRAINING_COURT) {
            trainingCourt.keyPressed(e);
            return;
        }

        int code = e.getKeyCode();
        if (currentScene == Scene.LEVEL_SELECT) {
            if (code == KeyEvent.VK_ESCAPE || code == KeyEvent.VK_BACK_SPACE) {
                leaveLevelSelection();
            }
            return;
        }
        if (currentScene == Scene.REWARD) {
            if (code == KeyEvent.VK_ESCAPE || code == KeyEvent.VK_BACK_SPACE) {
                openRewardLevelSelection(false);
            } else if (code == KeyEvent.VK_ENTER) {
                openRewardLevelSelection(true);
            }
            return;
        }
        if (code == KeyEvent.VK_W || code == KeyEvent.VK_UP)
            keyUp = true;
        if (code == KeyEvent.VK_S || code == KeyEvent.VK_DOWN)
            keyDown = true;
        if (code == KeyEvent.VK_A || code == KeyEvent.VK_LEFT)
            keyLeft = true;
        if (code == KeyEvent.VK_D || code == KeyEvent.VK_RIGHT)
            keyRight = true;
        if (code == KeyEvent.VK_EQUALS || code == KeyEvent.VK_ADD) {
            fullMapOverview = false;
            targetZoom = Math.min(3.6, targetZoom + 0.25);
            savedZoom = targetZoom;
        } else if (code == KeyEvent.VK_MINUS || code == KeyEvent.VK_SUBTRACT) {
            fullMapOverview = false;
            targetZoom = Math.max(getMinimumZoom(), targetZoom - 0.25);
            savedZoom = targetZoom;
        } else if (code == KeyEvent.VK_M) {
            clearMovementInput();
            fullMapOverview = !fullMapOverview;
            if (fullMapOverview) {
                savedZoom = targetZoom;
                targetZoom = Math.max(0.4,
                        Math.min((double) getWidth() / WORLD_WIDTH, (double) getHeight() / WORLD_HEIGHT));
            } else {
                targetZoom = Math.max(1.4, savedZoom);
            }
        } else if (code == KeyEvent.VK_E) {
            clearMovementInput();
            if (activeDialogue != null) {
                if (activeDialogue.npc) {
                    advanceNpcDialogue();
                } else {
                    advanceDialogue();
                }
            } else if (isStoreLandmark(nearbyLandmark)) {
                openShop();
            } else if (nearbyLandmark != null) {
                openDialogue(nearbyLandmark);
            }
        } else if (code == KeyEvent.VK_SPACE && !keySpaceDown) {
            clearMovementInput();
            keySpaceDown = true;
            if (activeDialogue != null) {
                if (activeDialogue.npc) {
                    advanceNpcDialogue();
                } else {
                    advanceDialogue();
                }
            } else if (isStoreLandmark(nearbyLandmark)) {
                openShop();
            } else if (nearbyLandmark != null) {
                openDialogue(nearbyLandmark);
            }
        } else if (code == KeyEvent.VK_ESCAPE) {
            clearMovementInput();
            if (activeDialogue != null) {
                closeDialogue();
            } else {
                returnToHome();
            }
        }
    }

    @Override
    public void keyReleased(KeyEvent e) {
        if (currentScene == Scene.TRAINING_COURT) {
            trainingCourt.keyReleased(e);
            return;
        }
        if (currentScene == Scene.LEVEL_SELECT) {
            return;
        }

        int code = e.getKeyCode();
        if (code == KeyEvent.VK_W || code == KeyEvent.VK_UP)
            keyUp = false;
        if (code == KeyEvent.VK_S || code == KeyEvent.VK_DOWN)
            keyDown = false;
        if (code == KeyEvent.VK_A || code == KeyEvent.VK_LEFT)
            keyLeft = false;
        if (code == KeyEvent.VK_D || code == KeyEvent.VK_RIGHT)
            keyRight = false;
        if (code == KeyEvent.VK_SPACE)
            keySpaceDown = false;

        if (!keyUp && !keyDown && !keyLeft && !keyRight) {
            isMoving = false;
            walkAnimTimer = 0.0;
        }
    }

    @Override
    public void keyTyped(KeyEvent e) {
    }

    @Override
    public void mouseWheelMoved(MouseWheelEvent e) {
        if (currentScene == Scene.TRAINING_COURT
                || currentScene == Scene.LEVEL_SELECT) {
            return;
        }
        fullMapOverview = false;
        double delta = (e.getWheelRotation() < 0) ? 0.22 : -0.22;
        targetZoom = Math.max(getMinimumZoom(), Math.min(3.6, targetZoom + delta));
        savedZoom = targetZoom;
    }

    @Override
    public void mousePressed(MouseEvent e) {
        requestFocusInWindow();
        if (SwingUtilities.isLeftMouseButton(e) && getButtonIdAt(e.getPoint()) != null) {
            buttonClickSound.play();
        }
        if (currentScene == Scene.TRAINING_COURT) {
            trainingCourt.mousePressed(e.getX(), e.getY(), e.getButton(), getWidth(), getHeight());
            return;
        }
        if (currentScene == Scene.REWARD) {
            if (!SwingUtilities.isLeftMouseButton(e)) {
                return;
            }
            for (int button = 0; button < rewardButtonBounds.length; button++) {
                if (rewardButtonBounds[button].contains(e.getPoint())) {
                    if (button == 0) {
                        openRewardLevelSelection(false);
                    } else if (button == 1) {
                        stopRewardExperienceAnimation();
                        trainingCourt.startRematch();
                        currentScene = Scene.TRAINING_COURT;
                    } else {
                        openRewardLevelSelection(true);
                    }
                    repaint();
                    return;
                }
            }
            return;
        }
        if (currentScene == Scene.LEVEL_SELECT) {
            if (SwingUtilities.isLeftMouseButton(e)
                    && levelSelectionCloseButtonBounds.contains(e.getPoint())) {
                leaveLevelSelection();
            } else if (SwingUtilities.isLeftMouseButton(e)
                    && levelSelectionPlayButtonBounds.contains(e.getPoint())
                    && isOpponentUnlocked(selectedLevelRow, selectedOpponentIndex)) {
                enterTrainingCourt(getGameLevel(selectedLevelRow), selectedOpponentIndex);
            } else if (SwingUtilities.isLeftMouseButton(e)) {
                int opponentIndex = getLevelSelectionCardAt(e.getPoint());
                if (opponentIndex >= 0
                        && (selectedLevelRow != GameLevel.TRAINING.ordinal()
                                || isOpponentUnlocked(selectedLevelRow, opponentIndex + 1))) {
                    selectedOpponentIndex = opponentIndex + 1;
                    repaint();
                }
            }
            return;
        }
        if (SwingUtilities.isLeftMouseButton(e) && activeDialogue != null
                && dialogueSkipButtonBounds.contains(e.getPoint())) {
            playFromNpcDialogue();
            return;
        }
        if (SwingUtilities.isLeftMouseButton(e) && activeDialogue != null
                && dialogueNextButtonBounds.contains(e.getPoint())) {
            advanceNpcDialogue();
            return;
        }
        if (SwingUtilities.isLeftMouseButton(e) && activeDialogue != null
                && dialoguePlayButtonBounds.contains(e.getPoint())) {
            playFromNpcDialogue();
            return;
        }
        if (SwingUtilities.isLeftMouseButton(e)
                && backButtonBounds.contains(e.getPoint())) {
            returnToHome();
            return;
        }
        if (SwingUtilities.isLeftMouseButton(e)
                && interactionButtonBounds.contains(e.getPoint())
                && isStoreLandmark(nearbyLandmark)) {
            openShop();
            return;
        }
        if (SwingUtilities.isRightMouseButton(e) || fullMapOverview) {
            isDraggingCam = true;
            lastMouseX = e.getX();
            lastMouseY = e.getY();
        }
    }

    private void playFromNpcDialogue() {
        String backgroundAssetName = getTrainingCourtBackgroundAsset(activeDialogue);
        int levelRow = getLevelSelectionRow(activeDialogue);
        if (backgroundAssetName != null && levelRow >= 0) {
            if (levelRow == GameLevel.TRAINING.ordinal()) {
                enterTrainingCourt(
                        GameLevel.TRAINING,
                        playerProgress.getNextOpponentIndex(GameLevel.TRAINING));
            } else {
                selectLevel(levelRow);
                enterLevelSelection();
            }
        } else if (backgroundAssetName != null) {
            enterTrainingCourt(backgroundAssetName);
        } else {
            closeDialogue();
        }
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        isDraggingCam = false;
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        if (isDraggingCam) {
            double dx = (e.getX() - lastMouseX) / camZoom;
            double dy = (e.getY() - lastMouseY) / camZoom;
            camX -= dx;
            camY -= dy;
            lastMouseX = e.getX();
            lastMouseY = e.getY();
        }
    }

    @Override
    public void mouseMoved(MouseEvent e) {
        if (currentScene == Scene.TRAINING_COURT) {
            int hoveredButton = trainingCourt.mouseMoved(
                    e.getX(), e.getY(), getWidth(), getHeight());
            updateButtonHover(hoveredButton < 0 ? null : "match-" + hoveredButton);
            setCursor(hoveredButton >= 0 ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                    : Cursor.getDefaultCursor());
            repaint();
            return;
        }
        String buttonId = getButtonIdAt(e.getPoint());
        updateButtonHover(buttonId);
        boolean hovered = buttonId != null;
        if (hovered != backButtonHovered) {
            backButtonHovered = hovered;
            setCursor(hovered ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                    : Cursor.getDefaultCursor());
            repaint();
        }
    }

    @Override
    public void mouseClicked(MouseEvent e) {
    }

    @Override
    public void mouseEntered(MouseEvent e) {
    }

    @Override
    public void mouseExited(MouseEvent e) {
        updateButtonHover(null);
        backButtonHovered = false;
        setCursor(Cursor.getDefaultCursor());
    }

    private void updateButtonHover(String buttonId) {
        if (Objects.equals(hoveredButtonId, buttonId)) {
            return;
        }
        hoveredButtonId = buttonId;
        if (buttonId != null) {
            buttonHoverSound.play();
        }
    }

    private String getButtonIdAt(Point point) {
        if (currentScene == Scene.TRAINING_COURT) {
            int button = trainingCourt.buttonAt(point.x, point.y, getWidth(), getHeight());
            return button < 0 ? null : "match-" + button;
        }
        if (currentScene == Scene.REWARD) {
            for (int button = 0; button < rewardButtonBounds.length; button++) {
                if (rewardButtonBounds[button].contains(point)) {
                    return "reward-" + button;
                }
            }
            return null;
        }
        if (currentScene == Scene.LEVEL_SELECT) {
            if (levelSelectionCloseButtonBounds.contains(point)) {
                return "level-close";
            }
            if (levelSelectionPlayButtonBounds.contains(point)) {
                return isOpponentUnlocked(selectedLevelRow, selectedOpponentIndex)
                        ? "level-play" : null;
            }
            int card = getLevelSelectionCardAt(point);
            return card >= 0 && isOpponentUnlocked(selectedLevelRow, card + 1)
                    ? "opponent-" + card : null;
        }
        if (activeDialogue != null) {
            if (dialoguePlayButtonBounds.contains(point)) {
                return "dialogue-play";
            }
            if (dialogueNextButtonBounds.contains(point)) {
                return "dialogue-next";
            }
            if (dialogueSkipButtonBounds.contains(point)) {
                return "dialogue-skip";
            }
        }
        if (interactionButtonBounds.contains(point)
                && isStoreLandmark(nearbyLandmark)) {
            return "store-open";
        }
        return backButtonBounds.contains(point) ? "map-back" : null;
    }

    // ------------------------------------------------------------------------
    // 13. MAIN ENTRY POINT
    // ------------------------------------------------------------------------
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("Pickle Smash — Town Map");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

            PickleSmashCityMap mapPanel = new PickleSmashCityMap();
            frame.setContentPane(mapPanel);
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);

            mapPanel.requestFocusInWindow();
            mapPanel.start();
        });
    }
}