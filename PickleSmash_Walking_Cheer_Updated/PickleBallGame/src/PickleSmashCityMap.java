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

    private enum Scene {
        TOWN_MAP,
        TRAINING_COURT,
        LEVEL_SELECT,
        REWARD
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

    // Pre-rendered terrain, roads, and river tiles
    private BufferedImage worldBaseCache;
    private final TileMap tileMap = new TileMap();
    private final MapAssetRegistry mapAssets;
    private final BufferedImage[] levelSelectionTrophies = new BufferedImage[4];
    private final BufferedImage[][] levelSelectionCharacters = new BufferedImage[4][3];
    private final BufferedImage[][] lockedLevelSelectionCharacters = new BufferedImage[4][3];
    private long mapLayoutModified = Long.MIN_VALUE;
    private long mapLayoutLength = -1;
    private long lastMapLayoutCheck;
    private BufferedImage[][][] basePlayerAnimationSprites;
    private BufferedImage[][][] playerAnimationSprites;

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
    private final Rectangle[] levelSelectionTabBounds = {
            new Rectangle(), new Rectangle(), new Rectangle(), new Rectangle()
    };
    private final Rectangle[] levelSelectionPlayBounds = {
            new Rectangle(), new Rectangle(), new Rectangle(), new Rectangle()
    };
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
    private int dialoguePageIndex = 0;
    private int dialogueTypedCharacters = 0;
    private double dialogueTypeTimer = 0.0;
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
        npcTypingSound.setVolume(75);
        setPreferredSize(new Dimension(WINDOW_WIDTH, WINDOW_HEIGHT));
        setBackground(new Color(12, 20, 36));
        setFocusable(true);
        setFocusTraversalKeysEnabled(false);
        mapAssets = new MapAssetRegistry();
        loadLevelSelectionAssets();
        loadPlayerSprites();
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
        setPlayerJerseyColor(new Color(220, 38, 38));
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
        BufferedImage characterSheet = requireLevelSelectionImage("champion_characters_sheet");
        if (characterSheet.getWidth() < 960 || characterSheet.getHeight() < 768) {
            throw new IllegalStateException("Barangay champion character sheet must be at least 960x768 pixels.");
        }

        int[] sheetRows = { 0, 0, 1, 2 };
        for (int levelRow = 0; levelRow < levelSelectionCharacters.length; levelRow++) {
            int sheetRow = sheetRows[levelRow];
            for (int character = 0; character < levelSelectionCharacters[levelRow].length; character++) {
                int sourceX = 192 + character * 256;
                BufferedImage opponent = characterSheet.getSubimage(
                        sourceX, sheetRow * 256, 256, 256);
                levelSelectionCharacters[levelRow][character] = opponent;
                lockedLevelSelectionCharacters[levelRow][character] =
                        createLockedOpponentSprite(opponent);
            }
        }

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
        playerAnimationSprites = new BufferedImage[basePlayerAnimationSprites.length][][];
        for (int animation = 0; animation < basePlayerAnimationSprites.length; animation++) {
            playerAnimationSprites[animation] = new BufferedImage[basePlayerAnimationSprites[animation].length][];
            for (int direction = 0; direction < basePlayerAnimationSprites[animation].length; direction++) {
                playerAnimationSprites[animation][direction] = new BufferedImage[basePlayerAnimationSprites[animation][direction].length];
                for (int frame = 0; frame < basePlayerAnimationSprites[animation][direction].length; frame++) {
                    playerAnimationSprites[animation][direction][frame] = AssetLoader.tintRedJersey(
                            basePlayerAnimationSprites[animation][direction][frame], jerseyColor);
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
        int spriteWidth = playerSpriteWidth > 0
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
                            false, false)
                    : playerProgress.recordMatchResult(gameLevel, opponentIndex, won);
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
            int levelRow = cityLevel ? 1 : provincialLevel ? 0 : 2;
            Runnable continueAction = opponentIndex > 0
                    ? () -> continueToNextOpponent(levelRow, opponentIndex)
                    : null;
            Runnable matchWonAction = opponentIndex > 0
                    ? () -> AdminCommandState.recordOpponentWin(levelRow, opponentIndex)
                    : null;
            trainingCourt = new TrainingCourt(
                    playerAnimationSprites, this::leaveTrainingCourt,
<<<<<<< HEAD
                    11, gameLevel, opponentIndex,
                    null, matchFinishedAction,
                    backgroundMusic, matchBackgroundMusic, soundEffectsVolume);
        } else {
            trainingCourt.setMatchWonAction(matchFinishedAction);
=======
                    11, opponentIndex, cityLevel, provincialLevel,
                    continueAction, matchWonAction);
>>>>>>> 8de4c355585ab10bef10ef0f8e4861818a7df253
        }
        trainingCourt.initialize(
                getWidth() > 0 ? getWidth() : WINDOW_WIDTH,
                getHeight() > 0 ? getHeight() : WINDOW_HEIGHT);
        nearbyLandmark = null;
        currentScene = Scene.TRAINING_COURT;
        requestFocusInWindow();
    }

    private void continueToNextOpponent(int currentLevelRow, int currentOpponentIndex) {
        int nextProgressionIndex = (2 - currentLevelRow) * 3 + currentOpponentIndex;
        if (nextProgressionIndex >= 9) {
            leaveTrainingCourt();
            return;
        }

        selectedLevelRow = 2 - nextProgressionIndex / 3;
        selectedOpponentIndex = nextProgressionIndex % 3 + 1;
        selectedCourtBackgroundAsset = getLevelCourtBackground(selectedLevelRow);
        currentScene = Scene.LEVEL_SELECT;
        clearMovementInput();
        requestFocusInWindow();
        repaint();
    }

    private String getLevelCourtBackground(int levelRow) {
        return switch (levelRow) {
            case 0 -> "provincial_level_court";
            case 1 -> "city_level_court";
            case 2 -> "barangay_court";
            default -> throw new IllegalStateException("Unknown level selection row: " + levelRow);
        };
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
                    "Welcome, player! I am Coach Rey. Click Play to visit the training court and practice your pickleball skills.",
                    "Keep your eyes on the ball and stay light on your feet.",
                    "First, work on a controlled serve. Do not swing too hard.",
                    "When the return comes back, move into position and prepare early.",
                    "Good luck in the next match. Come back if you need more advice!"
            };
            case "npc_pink_athlete" -> new String[] {
                    "Hi! I am Coach Crizy. Pickleball is easy to start and exciting to master.",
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
        updateNpcTypingSound();
    }

    private void closeDialogue() {
        activeDialogue = null;
        dialoguePageIndex = 0;
        dialogueTypedCharacters = 0;
        dialogueTypeTimer = 0.0;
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
        animTime += dt;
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
            // Top-Right Live Mini-Map Radar
            int radarW = 224;
            int radarH = 126;
            int rx = vw - radarW - 16;
            int ry = 16;
            drawPixelPanel(g, rx - 8, ry - 8, radarW + 16, radarH + 36);

            g.drawImage(worldBaseCache, rx, ry, radarW, radarH, null);

            // Camera viewport rectangle on radar
            double viewWorldW = vw / camZoom;
            double viewWorldH = vh / camZoom;
            int vRectX = rx + (int) (((camX - viewWorldW * 0.5) / WORLD_WIDTH) * radarW);
            int vRectY = ry + (int) (((camY - viewWorldH * 0.5) / WORLD_HEIGHT) * radarH);
            int vRectW = (int) ((viewWorldW / WORLD_WIDTH) * radarW);
            int vRectH = (int) ((viewWorldH / WORLD_HEIGHT) * radarH);
            g.setColor(PickleBallHomeScreen.Palette.BALL_YELLOW);
            g.setStroke(new BasicStroke(2f));
            g.drawRect(vRectX, vRectY, vRectW, vRectH);

            // Player dot on radar
            int dotX = rx + (int) ((playerX / WORLD_WIDTH) * radarW);
            int dotY = ry + (int) ((playerY / WORLD_HEIGHT) * radarH);
            g.setColor(PickleBallHomeScreen.Palette.BTN_OUTLINE);
            g.fillRect(dotX - 5, dotY - 5, 10, 10);
            g.setColor(PickleBallHomeScreen.Palette.RIVAL_CYAN);
            g.fillRect(dotX - 3, dotY - 3, 6, 6);
            drawPixelCentered(g, "WORLD RADAR / M FULL MAP",
                    rx + radarW / 2, ry + radarH + 9, 1, 1, PickleBallHomeScreen.Palette.TEXT_MUTED);

            // Player profile card, positioned immediately left of the radar
            int statusW = 330;
            int statusH = 104;
            int statusX = Math.max(16, rx - statusW - 10);
            int statusY = ry;
            drawPixelPanel(g, statusX, statusY, statusW, statusH);
            int profilePortraitX = statusX + 12;
            int profilePortraitY = statusY + 17;
            int profilePortraitW = 52;
            int profilePortraitH = 52;
            g.setColor(new Color(7, 13, 28, 220));
            g.fillRect(profilePortraitX - 3, profilePortraitY - 3,
                    profilePortraitW + 6, profilePortraitH + 6);
            g.setColor(PickleBallHomeScreen.Palette.RIVAL_CYAN);
            g.drawRect(profilePortraitX - 3, profilePortraitY - 3,
                    profilePortraitW + 6, profilePortraitH + 6);
            BufferedImage profilePortrait = playerAnimationSprites[0][0][0];
            int faceHeight = Math.max(1, profilePortrait.getHeight() * 44 / 100);
            int facePadding = 4;
            double faceScale = Math.min(
                    (profilePortraitW - facePadding * 2) / (double) profilePortrait.getWidth(),
                    (profilePortraitH - facePadding * 2) / (double) faceHeight);
            int faceDrawWidth = (int) Math.round(profilePortrait.getWidth() * faceScale);
            int faceDrawHeight = (int) Math.round(faceHeight * faceScale);
            int faceDrawX = profilePortraitX + (profilePortraitW - faceDrawWidth) / 2;
            int faceDrawY = profilePortraitY + (profilePortraitH - faceDrawHeight) / 2;
            g.drawImage(profilePortrait, faceDrawX, faceDrawY,
                    faceDrawX + faceDrawWidth, faceDrawY + faceDrawHeight,
                    0, 0, profilePortrait.getWidth(), faceHeight, null);

            int profileTextX = statusX + 74;
            PickleBallHomeScreen.PixelFont.draw(
                    g, "PLAYER PROFILE", profileTextX, statusY + 10, 2, 1,
                    PickleBallHomeScreen.Palette.BALL_YELLOW);
            PickleBallHomeScreen.PixelFont.draw(
                    g, playerProfileName, profileTextX, statusY + 34, 1, 1,
                    PickleBallHomeScreen.Palette.TEXT_WHITE);
            PickleBallHomeScreen.PixelFont.draw(
                    g, "LEVEL " + playerProgress.getPlayerLevel(), profileTextX, statusY + 61, 1, 1,
                    PickleBallHomeScreen.Palette.RIVAL_CYAN);
            int coinIconX = profileTextX + 108;
            int coinIconY = statusY + 58;
            g.setColor(PickleBallHomeScreen.Palette.BALL_YELLOW);
            g.fillOval(coinIconX, coinIconY, 12, 12);
            g.setColor(new Color(120, 53, 15));
            g.drawOval(coinIconX, coinIconY, 12, 12);
            PickleBallHomeScreen.PixelFont.draw(
                    g, Long.toString(playerProgress.getCoins()), coinIconX + 16, statusY + 61, 1, 1,
                    PickleBallHomeScreen.Palette.BALL_YELLOW);
            long expRequired = playerProgress.getExperienceRequiredForNextLevel();
            PickleBallHomeScreen.PixelFont.draw(
                    g, "EXP " + playerProgress.getExperienceIntoLevel() + " / "
                            + (expRequired == 0 ? "MAX" : expRequired),
                    profileTextX, statusY + 77, 1, 1,
                    PickleBallHomeScreen.Palette.TEXT_WHITE);
            g.setColor(new Color(30, 41, 59));
            g.fillRect(profileTextX, statusY + 87, statusW - 88, 6);
            double expProgress = expRequired == 0 ? 1.0
                    : playerProgress.getExperienceIntoLevel() / (double) expRequired;
            g.setColor(PickleBallHomeScreen.Palette.RIVAL_CYAN);
            g.fillRect(profileTextX, statusY + 87,
                    (int) Math.round((statusW - 88) * Math.max(0, Math.min(1, expProgress))), 6);
            if (!progressStatusMessage.isEmpty()) {
                PickleBallHomeScreen.PixelFont.draw(
                        g, progressStatusMessage, statusX, statusY + statusH + 10, 1, 1,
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
                        : "E INSPECT " + nearbyLandmark.title;
                int promptScale = vw >= 700 ? 2 : 1;
                int pw = PickleBallHomeScreen.PixelFont.getWidth(prompt, promptScale, 1) + 32;
                drawPixelButton(g, (vw - pw) / 2, vh - 90, pw, 36, prompt, true, promptScale);
            }
        }

        // Active Landmark RPG Dialogue Box
        if (activeDialogue != null) {
            int dw = Math.min(720, vw - 48);
            int dh = 135;
            int dx = (vw - dw) / 2;
            int dy = vh - dh - 52;

            drawPixelPanel(g, dx, dy, dw, dh);
            int textX = dx + 18;
            int textWidth = dw - 36;

            if (activeDialogue.npc && activeDialogue.portraitAssetKey != null) {
                BufferedImage portrait = mapAssets.get(activeDialogue.portraitAssetKey);
                int portraitSize = Math.min(112, dh - 24);
                int portraitX = dx + 12;
                int portraitY = dy + (dh - portraitSize) / 2;

                g.setColor(new Color(7, 13, 28, 220));
                g.fillRect(portraitX - 4, portraitY - 4, portraitSize + 8, portraitSize + 8);
                g.setColor(PickleBallHomeScreen.Palette.RIVAL_CYAN);
                g.drawRect(portraitX - 4, portraitY - 4, portraitSize + 8, portraitSize + 8);
                g.drawImage(portrait, portraitX, portraitY,
                        portraitX + portraitSize, portraitY + portraitSize,
                        0, 0, portrait.getWidth(), portrait.getHeight(), null);

                textX = dx + portraitSize + 34;
                textWidth = dw - (portraitSize + 52);
            }

            PickleBallHomeScreen.PixelFont.draw(
                    g, activeDialogue.title, textX, dy + 13, 2, 1,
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
            drawWrappedPixelText(g, visibleText, textX, dy + 54, textWidth, 19, 2, 1,
                    PickleBallHomeScreen.Palette.TEXT_WHITE);

            if (activeDialogue.npc) {
                int buttonHeight = 26;
                int buttonGap = 10;
                int buttonY = dy + dh - buttonHeight - 8;
                int buttonsRight = dx + dw - 14;
                dialoguePlayButtonBounds.setBounds(buttonsRight - 84, buttonY, 84, buttonHeight);
                dialogueSkipButtonBounds.setBounds(
                        dialoguePlayButtonBounds.x - buttonGap - 70,
                        buttonY, 70, buttonHeight);
                dialogueNextButtonBounds.setBounds(
                        dialogueSkipButtonBounds.x - buttonGap - 76,
                        buttonY, 76, buttonHeight);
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
                drawPixelButton(g, dialoguePlayButtonBounds.x, dialoguePlayButtonBounds.y,
                        dialoguePlayButtonBounds.width, dialoguePlayButtonBounds.height,
                        "PLAY", true, 2);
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
<<<<<<< HEAD
                selectedOpponentIndex = Math.min(
                        Math.max(1, selectedOpponentIndex),
                        Math.max(1, getUnlockedOpponentCount(selectedLevelRow)));
=======
                AdminCommandState.resetProgress();
                selectedOpponentIndex = 1;
>>>>>>> 8de4c355585ab10bef10ef0f8e4861818a7df253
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
                360, 61, 2, 1, PickleBallHomeScreen.Palette.TEXT_WHITE);

        drawLevelSelectionTabs(panel, panelX, panelY, scale);
        PickleBallHomeScreen.PixelFont.drawCentered(
                panel, "OPPONENT PROGRESSION", 360, 176, 1, 1,
                PickleBallHomeScreen.Palette.TEXT_MUTED);
        drawLevelSelectionRow(panel, selectedLevelRow);

        levelSelectionCloseButtonBounds.setBounds(
                panelX + (int) Math.round(680 * scale),
                panelY + (int) Math.round(10 * scale),
                (int) Math.round(28 * scale),
                (int) Math.round(28 * scale));
        drawPixelButton(panel, 680, 10, 28, 28, "X", false, 2);
        levelSelectionPlayButtonBounds.setBounds(
<<<<<<< HEAD
                panelX + (int) Math.round(240 * scale),
                panelY + (int) Math.round(417 * scale),
                (int) Math.round(240 * scale),
                (int) Math.round(42 * scale));
        boolean playable = isOpponentUnlocked(selectedLevelRow, selectedOpponentIndex);
        drawPixelButton(panel, 240, 417, 240, 42,
                playable ? "PLAY MATCH" : "LOCKED", playable, 2);
=======
                panelX + (int) Math.round(174 * scale),
                panelY + (int) Math.round(332 * scale),
                (int) Math.round(172 * scale),
                (int) Math.round(38 * scale));
        boolean selectedOpponentUnlocked = AdminCommandState.isOpponentUnlocked(
                selectedLevelRow, selectedOpponentIndex);
        drawPixelButton(
                panel, 174, 332, 172, 38,
                selectedOpponentUnlocked ? "PLAY MATCH" : "LOCKED",
                selectedOpponentUnlocked, 2);
>>>>>>> 8de4c355585ab10bef10ef0f8e4861818a7df253
        PickleBallHomeScreen.PixelFont.drawCentered(
                panel, "ESC / X TO CLOSE", 360, 476, 1, 1,
                PickleBallHomeScreen.Palette.TEXT_MUTED);
        panel.dispose();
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

    private void drawLevelSelectionTabs(Graphics2D g, int panelX, int panelY, double scale) {
        String[] shortNames = { "TRAINING", "BARANGAY", "CITY", "PROVINCIAL" };
        int cardX = 20;
        for (int levelRow = 0; levelRow < GameLevel.values().length; levelRow++) {
            int x = cardX + levelRow * 170;
            boolean unlocked = isLevelUnlocked(levelRow);
            int completed = playerProgress.getCompletedOpponentCount(getGameLevel(levelRow));
            boolean selected = levelRow == selectedLevelRow;
            g.setColor(selected ? new Color(31, 71, 94) : new Color(25, 42, 67, 245));
            g.fillRect(x, 82, 160, 82);
            g.setColor(unlocked ? selected ? new Color(74, 222, 128)
                    : PickleBallHomeScreen.Palette.GOLD_TRIM : new Color(71, 85, 105));
            g.setStroke(new BasicStroke(selected ? 2.5f : 1.5f));
            g.drawRect(x, 82, 159, 81);

            BufferedImage illustration = unlocked
                    ? levelSelectionCharacters[levelRow][0]
                    : lockedLevelSelectionCharacters[levelRow][0];
            g.drawImage(illustration, x + 7, 91, 48, 48, null);
            PickleBallHomeScreen.PixelFont.draw(
                    g, shortNames[levelRow], x + 60, 94, 1, 1,
                    unlocked ? PickleBallHomeScreen.Palette.TEXT_WHITE
                            : PickleBallHomeScreen.Palette.TEXT_MUTED);
            PickleBallHomeScreen.PixelFont.draw(
                    g, unlocked ? completed + "/3 COMPLETED" : "LOCKED",
                    x + 60, 110, 1, 1, unlocked
                            ? PickleBallHomeScreen.Palette.BALL_YELLOW
                            : PickleBallHomeScreen.Palette.TEXT_MUTED);
            g.setColor(new Color(30, 41, 59));
            g.fillRect(x + 60, 125, 90, 6);
            g.setColor(unlocked ? new Color(34, 197, 94) : new Color(71, 85, 105));
            g.fillRect(x + 60, 125,
                    unlocked ? (int) Math.round(90 * completed / 3.0) : 0, 6);
            int nextOpponent = Math.max(1,
                    Math.min(3, playerProgress.getNextOpponentIndex(getGameLevel(levelRow))));
            boolean playable = isOpponentUnlocked(levelRow, nextOpponent);
            drawPixelButton(g, x + 98, 139, 54, 18,
                    playable ? "PLAY" : "LOCKED", playable, 1);
            levelSelectionTabBounds[levelRow].setBounds(
                    panelX + (int) Math.round(x * scale),
                    panelY + (int) Math.round(82 * scale),
                    (int) Math.round(160 * scale),
                    (int) Math.round(82 * scale));
            levelSelectionPlayBounds[levelRow].setBounds(
                    panelX + (int) Math.round((x + 98) * scale),
                    panelY + (int) Math.round(139 * scale),
                    (int) Math.round(54 * scale),
                    (int) Math.round(18 * scale));
        }
    }

    private void drawLevelSelectionRow(Graphics2D g, int levelRow) {
<<<<<<< HEAD
        int[] cardXs = { 24, 256, 488 };
        GameLevel level = getGameLevel(levelRow);
        for (int opponentIndex = 1; opponentIndex <= 3; opponentIndex++) {
            int cardX = cardXs[opponentIndex - 1];
            int cardY = 194;
            int cardWidth = 208;
            int cardHeight = 204;
            boolean unlocked = isOpponentUnlocked(levelRow, opponentIndex);
            boolean defeated = playerProgress.isOpponentDefeated(level, opponentIndex);
            boolean selected = selectedOpponentIndex == opponentIndex;
=======
        int[] centers = { 112, 260, 408 };
        int centerY = 210;
        int radius = 32;

        for (int character = 0; character < centers.length - 1; character++) {
            int cardRight = centers[character] + 56;
            int nextCardLeft = centers[character + 1] - 56;
            drawLevelSelectionArrow(g, cardRight + 2, centerY, nextCardLeft - 2);
        }

        for (int character = 0; character < centers.length; character++) {
            int centerX = centers[character];
            boolean locked = !AdminCommandState.isOpponentUnlocked(levelRow, character + 1);
            boolean selected = selectedOpponentIndex == character + 1;
            int cardX = centerX - 56;
            int cardY = 145;
>>>>>>> 8de4c355585ab10bef10ef0f8e4861818a7df253
            g.setColor(new Color(0, 0, 0, 90));
            g.fillRect(cardX + 3, cardY + 4, cardWidth, cardHeight);
            g.setColor(unlocked ? new Color(25, 42, 67, 245) : new Color(15, 23, 42, 225));
            g.fillRect(cardX, cardY, cardWidth, cardHeight);
            g.setColor(!unlocked ? new Color(71, 85, 105)
                    : selected ? new Color(74, 222, 128) : PickleBallHomeScreen.Palette.GOLD_TRIM);
            g.setStroke(new BasicStroke(selected ? 3f : 1.5f));
            g.drawRect(cardX + 1, cardY + 1, cardWidth - 2, cardHeight - 2);
            PickleBallHomeScreen.PixelFont.drawCentered(
                    g, "OPPONENT " + opponentIndex,
                    cardX + cardWidth / 2, cardY + 10, 1, 1,
                    PickleBallHomeScreen.Palette.BALL_YELLOW);
            g.setColor(new Color(15, 23, 42));
            g.fillOval(cardX + 78, cardY + 23, 52, 52);
            BufferedImage opponent = unlocked
                    ? levelSelectionCharacters[levelRow][opponentIndex - 1]
                    : lockedLevelSelectionCharacters[levelRow][opponentIndex - 1];
            g.drawImage(opponent, cardX + 80, cardY + 24, 48, 48, null);
            if (!unlocked) {
                drawOpponentLock(g, cardX + 121, cardY + 67);
            }
<<<<<<< HEAD
=======
            g.setColor(locked ? new Color(30, 41, 59) : new Color(15, 23, 42));
            g.fillOval(centerX - radius, centerY - radius, radius * 2, radius * 2);
            BufferedImage opponent = locked
                    ? lockedLevelSelectionCharacters[levelRow][character]
                    : levelSelectionCharacters[levelRow][character];
            g.drawImage(opponent, centerX - 26, centerY - 27, 52, 52, null);
            g.setColor(locked
                    ? new Color(100, 116, 139)
                    : PickleBallHomeScreen.Palette.BALL_YELLOW);
            g.setStroke(new BasicStroke(locked ? 2f : 3f));
            g.drawOval(centerX - radius, centerY - radius, radius * 2, radius * 2);

            if (locked) {
                drawOpponentLock(g, centerX + 20, centerY + 20);
            }

            String label = LEVEL_OPPONENT_NAMES[levelRow][character];
            Color labelColor = locked
                    ? new Color(148, 163, 184)
                    : PickleBallHomeScreen.Palette.BALL_YELLOW;
>>>>>>> 8de4c355585ab10bef10ef0f8e4861818a7df253
            PickleBallHomeScreen.PixelFont.drawCentered(
                    g, level.getOpponent(opponentIndex).getName(),
                    cardX + cardWidth / 2, cardY + 83, 1, 1,
                    unlocked ? PickleBallHomeScreen.Palette.TEXT_WHITE
                            : PickleBallHomeScreen.Palette.TEXT_MUTED);
            PickleBallHomeScreen.PixelFont.drawCentered(
                    g, level.getOpponent(opponentIndex).getDifficulty(),
                    cardX + cardWidth / 2, cardY + 100, 1, 1,
                    PickleBallHomeScreen.Palette.RIVAL_CYAN);
            String status = defeated ? "COMPLETED" : unlocked ? "AVAILABLE" : "LOCKED";
            PickleBallHomeScreen.PixelFont.drawCentered(
                    g, status, cardX + cardWidth / 2, cardY + 119, 1, 1,
                    defeated ? new Color(74, 222, 128) : unlocked
                            ? PickleBallHomeScreen.Palette.BALL_YELLOW
                            : PickleBallHomeScreen.Palette.TEXT_MUTED);
            PickleBallHomeScreen.PixelFont.drawCentered(
                    g, "COINS " + level.getCoinReward() + "  EXP " + level.getExperienceReward(),
                    cardX + cardWidth / 2, cardY + 139, 1, 1,
                    PickleBallHomeScreen.Palette.TEXT_WHITE);
            opponentSelectionCardBounds[opponentIndex - 1].setBounds(
                    cardX, cardY, cardWidth, cardHeight);
        }
    }

    private void drawRewardOverlay(Graphics2D g, int vw, int vh) {
        double scale = Math.min(0.9, Math.min((vw - 32.0) / 620.0, (vh - 32.0) / 480.0));
        scale = Math.max(0.1, scale);
        int panelX = (vw - (int) Math.round(620 * scale)) / 2;
        int panelY = (vh - (int) Math.round(480 * scale)) / 2;
        g.setColor(new Color(0, 0, 0, 175));
        g.fillRect(0, 0, vw, vh);

        Graphics2D panel = (Graphics2D) g.create();
        panel.translate(panelX, panelY);
        panel.scale(scale, scale);
        enablePixelArtRendering(panel);
        panel.setColor(new Color(15, 23, 42, 250));
        panel.fillRect(0, 0, 620, 480);
        panel.setColor(PickleBallHomeScreen.Palette.GOLD_TRIM);
        panel.setStroke(new BasicStroke(2f));
        panel.drawRect(1, 1, 617, 477);

        boolean won = lastMatchResult != null && lastMatchResult.won;
        boolean champion = won && lastMatchResult.provincialChampion;
        String heading = champion ? "PROVINCIAL CHAMPION!"
                : won ? "VICTORY!" : "DEFEAT";
        Color headingColor = won ? PickleBallHomeScreen.Palette.BALL_YELLOW
                : new Color(248, 113, 113);
        PickleBallHomeScreen.PixelFont.drawCentered(
                panel, heading, 310, 35, champion ? 3 : 4, 1, headingColor);
        PickleBallHomeScreen.PixelFont.drawCentered(
                panel, lastMatchWasTutorial ? "TRAINING TUTORIAL"
                        : getLevelSelectionTitle(lastMatchLevel.ordinal()).toUpperCase()
                                + " - " + lastMatchLevel.getOpponent(lastMatchOpponentIndex).getName(),
                310, 80, 1, 1, PickleBallHomeScreen.Palette.TEXT_WHITE);

        if (won && lastMatchResult.levelCompleted) {
            PickleBallHomeScreen.PixelFont.drawCentered(
                    panel, champion ? "ALL LEVELS CLEARED!" : "LEVEL COMPLETED!",
                    310, 112, 2, 1, PickleBallHomeScreen.Palette.RIVAL_CYAN);
        }
        if (lastMatchResult != null && lastMatchResult.didLevelUp()) {
            int pulse = (int) Math.round(Math.sin(animTime * 9) * 2);
            PickleBallHomeScreen.PixelFont.drawCentered(
                    panel, "LEVEL UP!  " + lastMatchResult.currentPlayerLevel,
                    310, 140 + pulse, 2, 1, new Color(74, 222, 128));
        } else if (won && lastMatchWasTutorial) {
            PickleBallHomeScreen.PixelFont.drawCentered(
                    panel, "PRACTICE MATCH - NO PROGRESSION REWARDS",
                    310, 140, 1, 1, PickleBallHomeScreen.Palette.TEXT_MUTED);
        } else if (won && !lastMatchResult.firstVictory) {
            PickleBallHomeScreen.PixelFont.drawCentered(
                    panel, "REPLAY - REWARDS ALREADY CLAIMED",
                    310, 140, 1, 1, PickleBallHomeScreen.Palette.TEXT_MUTED);
        }

        panel.setColor(new Color(25, 42, 67, 245));
        panel.fillRect(45, 165, 530, 107);
        panel.setColor(new Color(71, 85, 105));
        panel.drawRect(45, 165, 530, 107);
        drawRewardStat(panel, "COINS EARNED", "+" + (won ? lastMatchResult.coinsEarned : 0), 74, 187);
        drawRewardStat(panel, "EXP EARNED", "+" + (won ? lastMatchResult.experienceEarned : 0), 340, 187);
        drawRewardStat(panel, "TOTAL COINS", Long.toString(playerProgress.getCoins()), 74, 231);
        drawRewardStat(panel, "TOTAL EXP", Long.toString(playerProgress.getTotalExperience()),
                340, 231);

        long required = playerProgress.getExperienceRequiredForNextLevel();
        PickleBallHomeScreen.PixelFont.draw(
                panel, "PLAYER LEVEL " + playerProgress.getPlayerLevel(),
                48, 302, 2, 1, PickleBallHomeScreen.Palette.RIVAL_CYAN);
        String expText = required == 0 ? "MAX LEVEL"
                : playerProgress.getExperienceIntoLevel() + " / " + required + " EXP";
        PickleBallHomeScreen.PixelFont.draw(
                panel, expText, 48, 328, 1, 1, PickleBallHomeScreen.Palette.TEXT_WHITE);
        panel.setColor(new Color(30, 41, 59));
        panel.fillRect(48, 340, 524, 12);
        double progress = required == 0 ? 1.0
                : playerProgress.getExperienceIntoLevel() / (double) required;
        panel.setColor(PickleBallHomeScreen.Palette.RIVAL_CYAN);
        panel.fillRect(48, 340, (int) Math.round(524 * Math.max(0, Math.min(1, progress))), 12);
        if (!progressStatusMessage.isEmpty()) {
            PickleBallHomeScreen.PixelFont.drawCentered(
                    panel, progressStatusMessage, 310, 374, 1, 1,
                    new Color(248, 113, 113));
        }

        String[] labels = { "CONTINUE", "REMATCH", "LEVEL SELECT" };
        int[] buttonXs = { 34, 222, 410 };
        for (int button = 0; button < labels.length; button++) {
            drawPixelButton(panel, buttonXs[button], 405, 176, 42, labels[button], false, 1);
            rewardButtonBounds[button].setBounds(
                    panelX + (int) Math.round(buttonXs[button] * scale),
                    panelY + (int) Math.round(405 * scale),
                    (int) Math.round(176 * scale),
                    (int) Math.round(42 * scale));
        }
        panel.dispose();
    }

    private void drawRewardStat(Graphics2D g, String title, String value, int x, int y) {
        PickleBallHomeScreen.PixelFont.draw(
                g, title, x, y, 1, 1, PickleBallHomeScreen.Palette.TEXT_MUTED);
        PickleBallHomeScreen.PixelFont.draw(
                g, value, x, y + 22, 2, 1, PickleBallHomeScreen.Palette.BALL_YELLOW);
    }

    private void openRewardLevelSelection(boolean continueProgression) {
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

    private int getLevelSelectionTabAt(Point point) {
        for (int level = 0; level < levelSelectionTabBounds.length; level++) {
            if (levelSelectionTabBounds[level].contains(point)) {
                return level;
            }
        }
        return -1;
    }

    private int getLevelSelectionPlayAt(Point point) {
        for (int level = 0; level < levelSelectionPlayBounds.length; level++) {
            if (levelSelectionPlayBounds[level].contains(point)) {
                return level;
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

    private void drawLevelSelectionArrow(Graphics2D g, int startX, int centerY, int endX) {
        g.setColor(new Color(148, 163, 184));
        g.setStroke(new BasicStroke(2f));
        g.drawLine(startX, centerY, endX - 5, centerY);
        g.drawLine(endX - 10, centerY - 5, endX - 5, centerY);
        g.drawLine(endX - 10, centerY + 5, endX - 5, centerY);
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

    private int getFirstUnlockedOpponent(int levelRow) {
        for (int opponentIndex = 1; opponentIndex <= 3; opponentIndex++) {
            if (AdminCommandState.isOpponentUnlocked(levelRow, opponentIndex)) {
                return opponentIndex;
            }
        }
        return 1;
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
                        openRewardLevelSelection(true);
                    } else if (button == 1) {
                        trainingCourt.startRematch();
                        currentScene = Scene.TRAINING_COURT;
                    } else {
                        openRewardLevelSelection(false);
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
<<<<<<< HEAD
                    && isOpponentUnlocked(selectedLevelRow, selectedOpponentIndex)) {
                enterTrainingCourt(getGameLevel(selectedLevelRow), selectedOpponentIndex);
            } else if (SwingUtilities.isLeftMouseButton(e)) {
                int playLevel = getLevelSelectionPlayAt(e.getPoint());
                if (playLevel >= 0) {
                    selectLevel(playLevel);
                    if (isOpponentUnlocked(selectedLevelRow, selectedOpponentIndex)) {
                        enterTrainingCourt(getGameLevel(selectedLevelRow), selectedOpponentIndex);
                    }
                    repaint();
                    return;
                }
                int levelRow = getLevelSelectionTabAt(e.getPoint());
                if (levelRow >= 0) {
                    selectLevel(levelRow);
                    repaint();
                    return;
                }
                int opponentIndex = getLevelSelectionCardAt(e.getPoint());
                if (opponentIndex >= 0
                        && isOpponentUnlocked(selectedLevelRow, opponentIndex + 1)) {
=======
                    && selectedCourtBackgroundAsset != null
                    && AdminCommandState.isOpponentUnlocked(
                            selectedLevelRow, selectedOpponentIndex)) {
                enterTrainingCourt(selectedCourtBackgroundAsset,
                        selectedOpponentIndex,
                        selectedLevelRow == 1,
                        selectedLevelRow == 0);
            } else if (SwingUtilities.isLeftMouseButton(e)) {
                int opponentIndex = getLevelSelectionCardAt(e.getPoint());
                if (opponentIndex >= 0
                        && AdminCommandState.isOpponentUnlocked(
                                selectedLevelRow, opponentIndex + 1)) {
>>>>>>> 8de4c355585ab10bef10ef0f8e4861818a7df253
                    selectedOpponentIndex = opponentIndex + 1;
                    repaint();
                }
            }
            return;
        }
        if (SwingUtilities.isLeftMouseButton(e) && activeDialogue != null
                && dialogueSkipButtonBounds.contains(e.getPoint())) {
            closeDialogue();
            return;
        }
        if (SwingUtilities.isLeftMouseButton(e) && activeDialogue != null
                && dialogueNextButtonBounds.contains(e.getPoint())) {
            advanceNpcDialogue();
            return;
        }
        if (SwingUtilities.isLeftMouseButton(e) && activeDialogue != null
                && dialoguePlayButtonBounds.contains(e.getPoint())) {
            String backgroundAssetName = getTrainingCourtBackgroundAsset(activeDialogue);
            int levelRow = getLevelSelectionRow(activeDialogue);
            if (backgroundAssetName != null && levelRow >= 0) {
<<<<<<< HEAD
                selectLevel(levelRow);
=======
                selectedLevelRow = levelRow;
                selectedCourtBackgroundAsset = backgroundAssetName;
                selectedOpponentIndex = getFirstUnlockedOpponent(levelRow);
>>>>>>> 8de4c355585ab10bef10ef0f8e4861818a7df253
                enterLevelSelection();
            } else if (backgroundAssetName != null) {
                enterTrainingCourt(backgroundAssetName);
            } else {
                closeDialogue();
            }
            return;
        }
        if (SwingUtilities.isLeftMouseButton(e)
                && backButtonBounds.contains(e.getPoint())) {
            returnToHome();
            return;
        }
        if (SwingUtilities.isRightMouseButton(e) || fullMapOverview) {
            isDraggingCam = true;
            lastMouseX = e.getX();
            lastMouseY = e.getY();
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
            int cardPlay = getLevelSelectionPlayAt(point);
            if (cardPlay >= 0) {
                int opponent = Math.max(1,
                        Math.min(3, playerProgress.getNextOpponentIndex(getGameLevel(cardPlay))));
                return isOpponentUnlocked(cardPlay, opponent) ? "level-card-play-" + cardPlay : null;
            }
            int level = getLevelSelectionTabAt(point);
            if (level >= 0) {
                return "level-tab-" + level;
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