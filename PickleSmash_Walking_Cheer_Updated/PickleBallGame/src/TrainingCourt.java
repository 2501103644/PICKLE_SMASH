import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

final class TrainingCourt {
    private enum Side {
        PLAYER,
        OPPONENT
    }

    private enum BallTarget {
        PLAYER,
        OPPONENT
    }

    private enum RallyState {
        WAITING_FOR_SERVE,
        SERVE_FLIGHT,
        RECEIVER_BOUNCE_WAIT,
        RECEIVER_RETURN_FLIGHT,
        SERVER_BOUNCE_WAIT,
        PLAYER_BOUNCE_WAIT,
        OPPONENT_BOUNCE_WAIT,
        OPEN_RALLY,
        FAULT_PAUSE,
        GAME_OVER
    }

    private enum FaultReason {
        SERVE_FAULT("SERVICE FAULT: wrong box or kitchen."),
        FOOT_FAULT("SERVICE FOOT FAULT."),
        OUT("OUT."),
        EARLY_VOLLEY("TWO-BOUNCE FAULT."),
        DOUBLE_BOUNCE("DOUBLE BOUNCE."),
        KITCHEN_VOLLEY("KITCHEN FAULT."),
        KITCHEN_MOMENTUM("KITCHEN FAULT: momentum."),
        NET_TOUCH("NET TOUCH FAULT."),
        NET_HIT("NET FAULT.");

        private final String message;

        FaultReason(String message) {
            this.message = message;
        }
    }

    private enum TutorialStage {
        MOVEMENT(
            "MOVEMENT CONTROLS",
            "W moves up.",
            "A moves left.",
            "S moves down.",
            "D moves right.",
            "Press a movement key to start playing."
        ),
        ACTIONS(
            "GAME ACTIONS",
            "Left click serves and returns the ball.",
            "Right click smashes after the ball bounces."
        ),
        OBJECTIVE(
            "GAME OBJECTIVE",
            "Serve diagonally beyond the kitchen from behind the baseline.",
            "Let the serve and return bounce before volleying.",
            "Only the server scores. First to 11, win by 2."
        );

        private final String title;
        private final String[] instructions;

        TutorialStage(String title, String... instructions) {
            this.title = title;
            this.instructions = instructions;
        }
    }

    private enum Shot {
        NONE,
        HIT,
        SMASH
    }

    private enum State {
        READY,
        TUTORIAL,
        ACTIVE,
        PAUSED
    }

    private static final int DEFAULT_TARGET_SCORE = 11;
    private static final double COURT_LEFT = 0.06;
    private static final double COURT_RIGHT = 0.94;
    private static final double COURT_TOP = 0.63;
    private static final double COURT_MIDDLE = 0.74;
    private static final double COURT_BOTTOM = 0.85;
    private static final double NET_LINE = 0.50;
    private static final double PLAYER_KITCHEN_LINE = 0.40;
    private static final double OPPONENT_KITCHEN_LINE = 0.60;
    private static final double PLAYER_BASELINE_LIMIT = 0.14;
    private static final double OPPONENT_BASELINE_LIMIT = 0.86;
    private static final double PLAYER_LEFT_BOUND = COURT_LEFT;
    private static final double PLAYER_RIGHT_BOUND = NET_LINE;
    private static final double PLAYER_TOP_BOUND = 0.63;
    private static final double PLAYER_BOTTOM_BOUND = 0.85;
    private static final double BALL_LANDING_RADIUS = 12.0;
    private static final double BALL_GRAVITY = 1500.0;
    private static final double BALL_BOUNCE_HEIGHT_RATIO = 0.035;
    private static final double BALL_FLIGHT_ARC_DISTANCE_RATIO = 0.17;
    private static final double BALL_FLIGHT_ARC_MIN = 44.0;
    private static final double BALL_FLIGHT_ARC_MAX = 140.0;
    private static final double PLAYER_BOUNCE_WINDOW = 0.9;
    private static final double OPPONENT_RETURN_DELAY = 0.38;
    private static final double FAULT_PAUSE_DURATION = 1.6;
    private static final double VOLLEY_MOMENTUM_WINDOW = 0.45;
    private static final double NET_HEIGHT_RATIO = 0.012;
    private static final double NORMAL_SHOT_SPEED = 290.0;
    private static final double SMASH_SHOT_SPEED = 460.0;
    private static final double OPPONENT_SHOT_SPEED = 260.0;
    private static final double OPPONENT_SMASH_DURATION = 0.66;
    private static final double PLAYER_CONTACT_RADIUS = 38.0;
    private static final double SERVE_ANIMATION_DURATION = 0.66;
    private static final double SHOT_SPRITE_SCALE = 1.45;
    private static final double SHOT_FRAME_BOTTOM_PADDING = 0.17;
    private static final double OPPONENT_SWING_DURATION = 0.54;
    private static final int TUTORIAL_PANEL_MAX_WIDTH = 780;
    private static final int TUTORIAL_PANEL_MAX_HEIGHT = 420;
    private BufferedImage background;
    private String backgroundAssetName;
    private final BufferedImage[] opponentIdleFrames;
    private final BufferedImage[] opponentWalkFrames;
    private final BufferedImage[] opponentReadyFrames;
    private final BufferedImage[] opponentSwingFrames;
    private final BufferedImage[] opponentSmashFrames;
    private final BufferedImage[] malePlayerServeFrames;
    private BufferedImage[] femalePlayerServeFrames;
    private BufferedImage[] playerServeFrames;
    private BufferedImage[] femaleNormalHitFrames;
    private BufferedImage[] femaleSmashFrames;
    private final BufferedImage[] opponentServeFrames;
    private BufferedImage[][][] playerSprites;
    private final BufferedImage[] smashFrames;
    private final BufferedImage[] normalHitFrames;
    private final Runnable exitAction;
    private final PickleSmash replacementMatch;
    private final BackgroundMusic backgroundMusic;
    private final BackgroundMusic matchBackgroundMusic;
    private Runnable matchFinishedAction;
    private final int targetScore;
    private final boolean cityLevel;
    private final boolean provincialLevel;
    private final GameLevel gameLevel;
    private int opponentIndex;
    private final Rectangle2D.Double opponentCollisionBounds = new Rectangle2D.Double();
    private final Rectangle[] pauseMenuButtons = new Rectangle[4];

    private State state = State.READY;
    private TutorialStage tutorialStage = TutorialStage.MOVEMENT;
    private double playerX;
    private double playerY;
    private double walkAnimationTime;
    private double opponentIdleAnimationTime;
    private double opponentWalkAnimationTime;
    private double opponentSwingAnimationTime;
    private double opponentSwingTimer;
    private double serveAnimationTime;
    private double ballHeight;
    private double ballVerticalVelocity;
    private double ballFlightElapsed;
    private double ballFlightDuration;
    private double ballFlightArcHeight;
    private double ballFlightStartHeight;
    private double rallyStateTimer;
    private double playerVolleyMomentumTimer;
    private double opponentVolleyMomentumTimer;
    private double opponentX;
    private double opponentY;
    private double ballX;
    private double ballY;
    private double ballVelocityX;
    private double ballVelocityY;
    private double shotAnimationTime;
    private double shotAnimationDuration;
    private double statusTimer;
    private String statusMessage = "";
    private BallTarget ballTarget;
    private RallyState rallyState = RallyState.WAITING_FOR_SERVE;
    private FaultReason faultReason;
    private Side serveAnimationSide;
    private Side server = Side.PLAYER;
    private Side lastHitter = Side.PLAYER;
    private Shot opponentActiveShot = Shot.NONE;
    private int playerScore;
    private int opponentScore;
    private int bouncesSinceServe;
    private int bouncesOnCurrentSide;
    private double serveTargetX;
    private double serveTargetY;
    private Shot activeShot = Shot.NONE;
    private boolean shotConnected;
    private boolean keyUp;
    private boolean keyDown;
    private boolean keyLeft;
    private boolean keyRight;
    private boolean keyShift;
    private int playerDirection;
    private boolean moving;
    private boolean opponentMoving;
    private boolean musicEnabled = true;
    private int hoveredPauseMenuOption = -1;

    private static final int NORMAL_HIT_FIRST_FRAME = 1;
    private static final int NORMAL_HIT_FRAME_COUNT = 4;
    private static final int NORMAL_HIT_IMPACT_FRAME = 2;
    private static final int SMASH_IMPACT_FRAME = 7;
    private static final int SMASH_SHEET_REFERENCE_WIDTH = 1774;
    private static final int[] FEMALE_NORMAL_HIT_FRAME_INDEXES = { 0, 1, 2, 3, 7 };
    private static final int[] FEMALE_SMASH_FRAME_INDEXES = { 0, 1, 4, 5, 6, 7 };
    // Centers of each pose in the supplied strip; assigning whole shapes avoids slicing frame edges.
    private static final int[] SMASH_FRAME_CENTERS = {
            102, 312, 522, 746, 983, 1209, 1440, 1667
    };

    TrainingCourt(BufferedImage[][][] playerSprites, Runnable exitAction) {
        this(playerSprites, exitAction, DEFAULT_TARGET_SCORE);
    }

    TrainingCourt(BufferedImage[][][] playerSprites, Runnable exitAction, int targetScore) {
        this(playerSprites, exitAction, targetScore, 0);
    }

    TrainingCourt(BufferedImage[][][] playerSprites, Runnable exitAction, boolean barangayOpponentOne) {
        this(playerSprites, exitAction, DEFAULT_TARGET_SCORE,
                barangayOpponentOne ? 1 : 0);
    }

    TrainingCourt(
            BufferedImage[][][] playerSprites, Runnable exitAction, int targetScore,
            int barangayOpponentIndex) {
        this(playerSprites, exitAction, targetScore, barangayOpponentIndex, false);
    }

    TrainingCourt(
            BufferedImage[][][] playerSprites, Runnable exitAction, int targetScore,
            int opponentIndex, boolean cityLevel) {
        this(playerSprites, exitAction, targetScore, opponentIndex, cityLevel, false);
    }

    TrainingCourt(
            BufferedImage[][][] playerSprites, Runnable exitAction, int targetScore,
            int opponentIndex, boolean cityLevel, boolean provincialLevel) {
        this(playerSprites, exitAction, targetScore, opponentIndex, cityLevel, provincialLevel,
                null, null, null, null, 100);
    }

    TrainingCourt(
            BufferedImage[][][] playerSprites, Runnable exitAction, int targetScore,
            int opponentIndex, boolean cityLevel, boolean provincialLevel,
            Runnable continueAction, Runnable matchWonAction) {
        this(playerSprites, exitAction, targetScore, opponentIndex, cityLevel, provincialLevel,
                continueAction, matchWonAction, null, null, 100);
    }

    TrainingCourt(
            BufferedImage[][][] playerSprites, Runnable exitAction, int targetScore,
            int opponentIndex, boolean cityLevel, boolean provincialLevel,
            Runnable continueAction, Runnable matchWonAction,
            BackgroundMusic backgroundMusic, int soundEffectsVolume) {
        this(playerSprites, exitAction, targetScore, opponentIndex, cityLevel, provincialLevel,
                continueAction, matchWonAction, backgroundMusic, null, soundEffectsVolume);
    }

    TrainingCourt(
            BufferedImage[][][] playerSprites, Runnable exitAction, int targetScore,
            int opponentIndex, boolean cityLevel, boolean provincialLevel,
            Runnable continueAction, Runnable matchWonAction,
            BackgroundMusic backgroundMusic, BackgroundMusic matchBackgroundMusic,
            int soundEffectsVolume) {
        this(playerSprites, exitAction, targetScore,
                provincialLevel ? GameLevel.PROVINCIAL
                        : cityLevel ? GameLevel.CITY
                                : opponentIndex > 0 ? GameLevel.BARANGAY : GameLevel.TRAINING,
                opponentIndex, continueAction, matchWonAction,
                backgroundMusic, matchBackgroundMusic, soundEffectsVolume);
    }

    TrainingCourt(
            BufferedImage[][][] playerSprites, Runnable exitAction, int targetScore,
            GameLevel gameLevel, int opponentIndex,
            Runnable continueAction, Runnable matchFinishedAction,
            BackgroundMusic backgroundMusic, BackgroundMusic matchBackgroundMusic,
            int soundEffectsVolume) {
        if (targetScore < 1) {
            throw new IllegalArgumentException("The match target score must be at least one.");
        }
        if (gameLevel == null) {
            throw new IllegalArgumentException("A game level is required.");
        }
        if (opponentIndex < 0 || opponentIndex > 3
                || (gameLevel != GameLevel.TRAINING && opponentIndex == 0)) {
            throw new IllegalArgumentException("The opponent index must be between zero and three.");
        }
        this.targetScore = targetScore;
        this.gameLevel = gameLevel;
        this.cityLevel = gameLevel == GameLevel.CITY;
        this.provincialLevel = gameLevel == GameLevel.PROVINCIAL;
        this.backgroundMusic = backgroundMusic;
        this.matchBackgroundMusic = matchBackgroundMusic;
        this.opponentIndex = opponentIndex;
        if (gameLevel == GameLevel.CITY) {
            OpponentAnimationSprites opponentSprites = CityOpponentSprites.load(opponentIndex);
            this.opponentIdleFrames = opponentSprites.idleFrames;
            this.opponentWalkFrames = opponentSprites.walkFrames;
            this.opponentReadyFrames = opponentSprites.readyFrames;
            this.opponentSwingFrames = opponentSprites.hitFrames;
            this.opponentSmashFrames = opponentSprites.smashFrames;
            this.opponentServeFrames = opponentSprites.serveFrames;
        } else if (gameLevel == GameLevel.PROVINCIAL) {
            OpponentAnimationSprites opponentSprites =
                    BarangayOpponentSprites.loadProvincial(opponentIndex);
            this.opponentIdleFrames = opponentSprites.idleFrames;
            this.opponentWalkFrames = opponentSprites.walkFrames;
            this.opponentReadyFrames = opponentSprites.readyFrames;
            this.opponentSwingFrames = opponentSprites.hitFrames;
            this.opponentSmashFrames = opponentSprites.smashFrames;
            this.opponentServeFrames = opponentSprites.serveFrames;
        } else if (gameLevel == GameLevel.BARANGAY || opponentIndex > 1) {
            OpponentAnimationSprites opponentSprites;
            if (opponentIndex == 1) {
                opponentSprites = BarangayOpponentSprites
                        .loadBlueChibi(BlueChibiOpponentSprites.load());
            } else if (opponentIndex == 2) {
                opponentSprites = BarangayOpponentSprites
                        .load("levels/barangay/pink_pickleball_character");
            } else {
                opponentSprites = BarangayOpponentSprites
                        .load("levels/barangay/chibi_paddle_game_animation");
            }
            this.opponentIdleFrames = opponentSprites.idleFrames;
            this.opponentWalkFrames = opponentSprites.walkFrames;
            this.opponentReadyFrames = opponentSprites.readyFrames;
            this.opponentSwingFrames = opponentSprites.hitFrames;
            this.opponentSmashFrames = opponentSprites.smashFrames;
            this.opponentServeFrames = opponentSprites.serveFrames;
        } else {
            GameplayOpponentSprites opponentSprites = GameplayOpponentSprites.load();
            this.opponentIdleFrames = opponentSprites.idleFrames;
            this.opponentWalkFrames = opponentSprites.walkFrames;
            this.opponentReadyFrames = opponentSprites.readyFrames;
            this.opponentSwingFrames = opponentSprites.swingFrames;
            this.opponentServeFrames = GameplayServeSprites.load("opponent_serve");
            this.opponentSmashFrames = opponentServeFrames;
        }
        this.malePlayerServeFrames = GameplayServeSprites.load("player_serve");
        this.playerServeFrames = malePlayerServeFrames;
        this.playerSprites = requirePlayerSprites(playerSprites);
        this.smashFrames = loadSmashFrames(requireImage("smash animation"));
        this.normalHitFrames = new BufferedImage[NORMAL_HIT_FRAME_COUNT];
        System.arraycopy(smashFrames, NORMAL_HIT_FIRST_FRAME, normalHitFrames, 0, normalHitFrames.length);
        if (exitAction == null) {
            throw new IllegalArgumentException("An exit action is required.");
        }
        this.exitAction = exitAction;
        this.matchFinishedAction = matchFinishedAction;
        this.replacementMatch = new PickleSmash(
                true, this::leaveMatch, opponentIndex, gameLevel,
                continueAction, this::handleMatchFinished);
        this.replacementMatch.setSoundEffectsVolume(soundEffectsVolume);
        this.replacementMatch.setPlayerAnimationSprites(this.playerSprites);
        this.replacementMatch.setPlayerShotAnimationFrames(this.normalHitFrames, this.smashFrames);
    }

    void setPlayerCharacter(BufferedImage[][][] sprites, boolean female) {
        playerSprites = requirePlayerSprites(sprites);
        if (female) {
            if (femalePlayerServeFrames == null) {
                femalePlayerServeFrames = GameplayServeSprites.load("femaleserving");
            }
            if (femaleNormalHitFrames == null) {
                BufferedImage[] sheetFrames = GameplayServeSprites.loadFemaleSwingFrames();
                femaleNormalHitFrames = selectFrames(
                        sheetFrames, FEMALE_NORMAL_HIT_FRAME_INDEXES);
                femaleSmashFrames = selectFrames(sheetFrames, FEMALE_SMASH_FRAME_INDEXES);
            }
            playerServeFrames = femalePlayerServeFrames;
            replacementMatch.setPlayerShotAnimationFrames(
                    femaleNormalHitFrames, femaleSmashFrames, true);
        } else {
            playerServeFrames = malePlayerServeFrames;
            replacementMatch.setPlayerShotAnimationFrames(normalHitFrames, smashFrames);
        }
        replacementMatch.setPlayerAnimationSprites(playerSprites);
        replacementMatch.setPlayerServeAnimationFrames(playerServeFrames);
    }

    private static BufferedImage[] selectFrames(BufferedImage[] sheetFrames, int[] frameIndexes) {
        BufferedImage[] selectedFrames = new BufferedImage[frameIndexes.length];
        for (int i = 0; i < frameIndexes.length; i++) {
            selectedFrames[i] = sheetFrames[frameIndexes[i]];
        }
        return selectedFrames;
    }

    boolean usesBarangayOpponentOne() {
        return !cityLevel && !provincialLevel && opponentIndex == 1;
    }

    boolean usesBarangayOpponentIndex(int opponentIndex) {
        return gameLevel == GameLevel.BARANGAY && this.opponentIndex == opponentIndex;
    }

    boolean usesGameLevelOpponent(GameLevel level, int opponentIndex) {
        return gameLevel == level && this.opponentIndex == opponentIndex;
    }

    boolean usesCityOpponentIndex(int opponentIndex) {
        return cityLevel && this.opponentIndex == opponentIndex;
    }

    boolean usesProvincialOpponentIndex(int opponentIndex) {
        return provincialLevel && this.opponentIndex == opponentIndex;
    }

    void setOpponentIndex(int opponentIndex) {
        if (opponentIndex < 1 || opponentIndex > 3) {
            throw new IllegalArgumentException("The opponent index must be between 1 and 3.");
        }
        this.opponentIndex = opponentIndex;
        if (replacementMatch != null) {
            replacementMatch.setOpponentIndex(opponentIndex, gameLevel);
        }
    }

    void setPlayerDisplayName(String playerDisplayName) {
        replacementMatch.setPlayerDisplayName(playerDisplayName);
    }

    void setMatchScore(int you, int opponent) {
        if (replacementMatch != null) {
            replacementMatch.setMatchScore(you, opponent);
        }
    }

    void setMatchWonAction(Runnable matchWonAction) {
        this.matchFinishedAction = matchWonAction;
    }

    boolean didPlayerWin() {
        return replacementMatch.didPlayerWin();
    }

    void startRematch() {
        replacementMatch.startEmbeddedMatch();
        startMatchMusic();
    }

    void forcePlayerWin() {
        replacementMatch.forcePlayerWin();
    }

    int getOpponentIndex() {
        return opponentIndex;
    }

    void initialize(int width, int height) {
        String nextBackgroundAsset = gameLevel.getCourtAsset();
        if (!nextBackgroundAsset.equals(backgroundAssetName)) {
            background = requireImage(nextBackgroundAsset);
            backgroundAssetName = nextBackgroundAsset;
        }
        int courtWidth = Math.max(1, width);
        int courtHeight = Math.max(1, height);
        playerX = courtWidth * 0.27;
        playerY = courtHeight * 0.78;
        opponentX = courtWidth * 0.73;
        opponentY = courtHeight * 0.78;
        playerScore = 0;
        opponentScore = 0;
        server = Side.PLAYER;
        lastHitter = Side.PLAYER;
        rallyState = RallyState.WAITING_FOR_SERVE;
        faultReason = null;
        bouncesSinceServe = 0;
        bouncesOnCurrentSide = 0;
        playerDirection = 3;
        walkAnimationTime = 0;
        opponentIdleAnimationTime = 0;
        opponentWalkAnimationTime = 0;
        opponentSwingAnimationTime = 0;
        opponentSwingTimer = 0;
        serveAnimationTime = 0;
        serveAnimationSide = null;
        opponentMoving = false;
        opponentActiveShot = Shot.NONE;
        ballHeight = 0;
        ballVerticalVelocity = 0;
        ballFlightElapsed = 0;
        ballFlightDuration = 0;
        ballFlightArcHeight = 0;
        ballFlightStartHeight = 0;
        rallyStateTimer = 0;
        playerVolleyMomentumTimer = 0;
        opponentVolleyMomentumTimer = 0;
        statusTimer = 0;
        activeShot = Shot.NONE;
        shotConnected = false;
        moving = false;
        clearMovementKeys();
        positionServersForServe(courtWidth, courtHeight);
        updateOpponentBounds();
        tutorialStage = TutorialStage.MOVEMENT;
        ballTarget = null;
        statusMessage = "YOUR SERVE: " + getServingSideName();
        statusTimer = 2.0;
        state = State.TUTORIAL;
        replacementMatch.startEmbeddedMatch();
    }

    void update(double dt, int width, int height) {
        if (state == State.TUTORIAL) {
            opponentIdleAnimationTime += dt;
            return;
        }
        if (state != State.ACTIVE) return;
        replacementMatch.update(dt);
    }

    void render(Graphics2D graphics, int width, int height) {
        if (state != State.TUTORIAL) {
            replacementMatch.renderEmbedded(graphics, width, height);
            return;
        }
        Graphics2D g = (Graphics2D) graphics.create();
        g.setColor(new Color(10, 20, 42));
        g.fillRect(0, 0, width, height);

        double scale = Math.min((double) width / background.getWidth(), (double) height / background.getHeight());
        int backgroundWidth = (int) Math.round(background.getWidth() * scale);
        int backgroundHeight = (int) Math.round(background.getHeight() * scale);
        int backgroundX = (width - backgroundWidth) / 2;
        int backgroundY = (height - backgroundHeight) / 2;
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(background, backgroundX, backgroundY, backgroundWidth, backgroundHeight, null);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

        int playerHeight = getPlayerSpriteHeight(height);
        BufferedImage playerSprite = getCurrentPlayerSprite();
        int playerWidth = getSpriteWidth(playerSprite, playerHeight);
        if (serveAnimationSide != Side.PLAYER) {
            drawShadow(g, playerX, playerY, playerWidth);
        }
        if (serveAnimationSide == Side.PLAYER || activeShot == Shot.NONE) {
            drawCharacter(g, playerSprite, playerX, playerY, playerWidth, playerHeight, false);
        } else {
            int shotHeight = (int) Math.round(playerHeight * SHOT_SPRITE_SCALE);
            int shotWidth = (int) Math.round(playerWidth * SHOT_SPRITE_SCALE);
            double shotBottom = playerY + shotHeight * SHOT_FRAME_BOTTOM_PADDING;
            drawCharacter(g, playerSprite, playerX, shotBottom, shotWidth, shotHeight, false);
        }

        BufferedImage opponentSprite = getCurrentOpponentSprite();
        int opponentHeight = getOpponentSpriteHeight(height);
        int opponentWidth = getSpriteWidth(opponentSprite, opponentHeight);
        if (serveAnimationSide != Side.OPPONENT) {
            drawShadow(g, opponentX, opponentY, opponentWidth);
        }
        drawCharacter(g, opponentSprite, opponentX, opponentY, opponentWidth, opponentHeight, false);

        if (state == State.TUTORIAL) {
            drawTutorialOverlay(g, width, height);
        } else {
            drawHud(g, width, height);
            if (state == State.PAUSED) {
                drawPauseMenu(g, width, height);
            } else if (rallyState == RallyState.GAME_OVER) {
                drawGameOverOverlay(g, width, height);
            }
        }
        g.dispose();
    }

    void keyPressed(KeyEvent event) {
        if (state != State.TUTORIAL) {
            replacementMatch.keyPressed(event);
            return;
        }
        int code = event.getKeyCode();
        if (code == KeyEvent.VK_ESCAPE) {
            exit();
            return;
        }
        if (isMovementKey(code)) {
            state = State.ACTIVE;
            startMatchMusic();
            replacementMatch.keyPressed(event);
        }
    }

    private boolean isMovementKey(int code) {
        return code == KeyEvent.VK_W || code == KeyEvent.VK_UP
                || code == KeyEvent.VK_S || code == KeyEvent.VK_DOWN
                || code == KeyEvent.VK_A || code == KeyEvent.VK_LEFT
                || code == KeyEvent.VK_D || code == KeyEvent.VK_RIGHT;
    }

    void keyReleased(KeyEvent event) {
        if (state != State.TUTORIAL) {
            replacementMatch.keyReleased(event);
            return;
        }
        int code = event.getKeyCode();
        if (code == KeyEvent.VK_W || code == KeyEvent.VK_UP) keyUp = false;
        if (code == KeyEvent.VK_S || code == KeyEvent.VK_DOWN) keyDown = false;
        if (code == KeyEvent.VK_A || code == KeyEvent.VK_LEFT) keyLeft = false;
        if (code == KeyEvent.VK_D || code == KeyEvent.VK_RIGHT) keyRight = false;
        if (code == KeyEvent.VK_SHIFT) keyShift = false;
    }

    void clearPressedKeys() {
        clearMovementKeys();
        if (replacementMatch != null) {
            replacementMatch.clearPressedKeys();
        }
    }

    void mousePressed(int x, int y, int button, int width, int height) {
        if (state != State.TUTORIAL) {
            replacementMatch.handleMousePressed(x, y, button, width, height);
            return;
        }
        if (state == State.TUTORIAL) {
            if (button == MouseEvent.BUTTON1) {
                Rectangle backButton = getTutorialBackBounds(width, height);
                if (backButton != null && backButton.contains(x, y)) {
                    retreatTutorial();
                } else if (getTutorialOkayBounds(width, height).contains(x, y)) {
                    advanceTutorial();
                }
            }
            return;
        }
        if (state == State.PAUSED) {
            if (button == MouseEvent.BUTTON1) {
                handlePauseMenuClick(x, y, width, height);
            }
            return;
        }
        if (rallyState == RallyState.GAME_OVER) {
            if (button == MouseEvent.BUTTON1) {
                exit();
            }
            return;
        }
        if (button == MouseEvent.BUTTON1 && getExitButtonBounds(width).contains(x, y)) {
            state = State.PAUSED;
            hoveredPauseMenuOption = -1;
            clearMovementKeys();
            return;
        }
        if (button == MouseEvent.BUTTON1) {
            startShot(Shot.HIT, width, height);
        } else if (button == MouseEvent.BUTTON3) {
            startShot(Shot.SMASH, width, height);
        }
    }

    private void updatePlayer(double dt, int width, int height) {
        clampPlayerToCourt(width, height);
        double moveX = (keyRight ? 1 : 0) - (keyLeft ? 1 : 0);
        double moveY = (keyDown ? 1 : 0) - (keyUp ? 1 : 0);
        moving = moveX != 0 || moveY != 0;
        if (!moving) {
            updatePlayerLunge(dt, width, height);
            clampPlayerToCourt(width, height);
            checkPlayerContactFaults(width, height);
            return;
        }

        double length = Math.hypot(moveX, moveY);
        moveX /= length;
        moveY /= length;

        double speed = keyShift ? 320.0 : 210.0;
        double nextX = playerX + moveX * speed * dt;
        double nextY = playerY + moveY * speed * dt;
        if (!getPlayerCollisionBounds(nextX, nextY).intersects(opponentCollisionBounds)) {
            playerX = nextX;
            playerY = nextY;
        }
        updatePlayerLunge(dt, width, height);
        clampPlayerToCourt(width, height);
        walkAnimationTime += dt * (keyShift ? 1.5 : 1.0);
        checkPlayerContactFaults(width, height);
    }

    private void updatePlayerLunge(double dt, int width, int height) {
        if (activeShot == Shot.NONE || shotConnected
                || (ballTarget != BallTarget.PLAYER && !isPlayerBounceWaitState())) {
            return;
        }
        double paddleOffsetX = getPlayerPaddleX(height) - playerX;
        double targetX = ballX - paddleOffsetX;
        double targetY = ballY + getPlayerSpriteHeight(height) * 0.54;
        double lungeX = moveToward(playerX, targetX, 420.0 * dt);
        double lungeY = moveToward(playerY, targetY, 300.0 * dt);
        if (bouncesOnCurrentSide == 0) {
            lungeX = Math.min(lungeX, width * PLAYER_KITCHEN_LINE - 1.0);
        }
        if (!getPlayerCollisionBounds(lungeX, lungeY).intersects(opponentCollisionBounds)) {
            playerX = lungeX;
            playerY = lungeY;
        }
    }

    private void updateOpponent(double dt, int width, int height) {
        if (rallyState == RallyState.WAITING_FOR_SERVE || rallyState == RallyState.FAULT_PAUSE) {
            opponentMoving = false;
            return;
        }
        boolean opponentWaitingForBounce = isOpponentBounceWaitState();
        if (isBounceWaitState() && !opponentWaitingForBounce) {
            opponentMoving = false;
            return;
        }
        double desiredX = width * 0.73;
        double desiredY = height * 0.78;
        if (ballTarget == BallTarget.OPPONENT) {
            desiredX = ballX + ballVelocityX * 0.10;
            desiredY = ballY + ballVelocityY * 0.10 + getOpponentSpriteHeight(height) * 0.52;
        } else if (opponentWaitingForBounce) {
            BufferedImage sprite = opponentIdleFrames[0];
            double paddleOffsetX = getOpponentSpriteHeight(height)
                    * (double) sprite.getWidth() / sprite.getHeight() * 0.20;
            desiredX = ballX + paddleOffsetX;
            desiredY = ballY + getOpponentSpriteHeight(height) * 0.54;
        }
        double opponentHalfWidth = getOpponentSpriteWidth(height) * 0.5;
        desiredX = clamp(desiredX, width * NET_LINE + opponentHalfWidth, width * 0.88);
        desiredY = clamp(desiredY, height * COURT_TOP, height * COURT_BOTTOM);
        double nextX = moveToward(opponentX, desiredX, 340.0 * dt);
        double nextY = moveToward(opponentY, desiredY, 230.0 * dt);
        opponentMoving = Math.hypot(nextX - opponentX, nextY - opponentY) > 0.5;
        opponentX = nextX;
        opponentY = nextY;
        if (opponentMoving) {
            opponentWalkAnimationTime += dt;
        }
        updateOpponentBounds();
        checkOpponentContactFaults(width, height);
    }

    private void updateRally(double dt, int width, int height) {
        if (rallyState == RallyState.FAULT_PAUSE) {
            rallyStateTimer -= dt;
            if (rallyStateTimer <= 0) {
                prepareNextServe(width, height);
            }
            return;
        }

        if (rallyState == RallyState.WAITING_FOR_SERVE) {
            if (server == Side.OPPONENT) {
                if (serveAnimationSide == null) {
                    rallyStateTimer -= dt;
                    if (rallyStateTimer <= 0) {
                        beginServeAnimation(Side.OPPONENT);
                    }
                } else if (serveAnimationSide == Side.OPPONENT
                        && serveAnimationTime >= SERVE_ANIMATION_DURATION) {
                    serveAnimationSide = null;
                    startServe(Side.OPPONENT, width, height);
                }
            } else if (serveAnimationSide == Side.PLAYER
                    && serveAnimationTime >= SERVE_ANIMATION_DURATION) {
                serveAnimationSide = null;
                startServe(Side.PLAYER, width, height);
            }
            return;
        }

        if (isBounceWaitState()) {
            rallyStateTimer = Math.max(0, rallyStateTimer - dt);
            if (ballHeight == 0 && ballVerticalVelocity == 0) {
                bouncesSinceServe++;
                bouncesOnCurrentSide++;
                registerFault(getBounceWaitSide(), FaultReason.DOUBLE_BOUNCE);
                return;
            }
            if (isOpponentBounceWaitState()) {
                if (rallyStateTimer <= 0 && isOpponentWithinBallContact(height)) {
                    returnOpponentBall(width, height);
                }
            } else if (activeShot != Shot.NONE
                    && shotAnimationTime >= getShotImpactTime(activeShot)) {
                if (isPlayerWithinBallContact(height)) {
                    connectPlayerShot(width, height);
                } else {
                    missPlayerShot();
                }
            }
            return;
        }

        if (ballTarget == null) {
            return;
        }

        double targetX;
        double targetY;
        if (rallyState == RallyState.SERVE_FLIGHT
                || rallyState == RallyState.RECEIVER_RETURN_FLIGHT
                || rallyState == RallyState.OPEN_RALLY) {
            targetX = serveTargetX;
            targetY = serveTargetY;
        } else if (ballTarget == BallTarget.PLAYER) {
            targetX = getPlayerPaddleX(height);
            targetY = getPlayerPaddleY(height);
        } else {
            targetX = getOpponentPaddleX(height);
            targetY = getOpponentPaddleY(height);
        }
        double previousX = ballX;
        double previousY = ballY;
        double previousHeight = ballHeight;
        double previousTargetDistance = distance(ballX, ballY, targetX, targetY);
        steerBallToward(targetX, targetY, dt);
        double nextX = ballX + ballVelocityX * dt;
        double nextY = ballY + ballVelocityY * dt;
        double stepDistance = distance(ballX, ballY, nextX, nextY);
        boolean landingFlight = rallyState == RallyState.SERVE_FLIGHT
            || rallyState == RallyState.RECEIVER_RETURN_FLIGHT
            || rallyState == RallyState.OPEN_RALLY;
        boolean reachedLandingTarget = landingFlight && previousTargetDistance <= stepDistance;
        if (reachedLandingTarget) {
            ballX = targetX;
            ballY = targetY;
            ballFlightElapsed = ballFlightDuration;
        } else {
            ballX = nextX;
            ballY = nextY;
        }
        ballFlightElapsed += dt;
        updateBallFlightHeight();

        if (crossedNet(previousX, ballX, width)) {
            double crossingProgress = clamp(
                (width * NET_LINE - previousX) / (ballX - previousX), 0, 1
            );
            double crossingHeight = previousHeight + (ballHeight - previousHeight) * crossingProgress;
            if (crossingHeight <= height * NET_HEIGHT_RATIO) {
                ballX = width * NET_LINE;
                ballY = previousY + (ballY - previousY) * crossingProgress;
                ballHeight = crossingHeight;
                registerFault(lastHitter, FaultReason.NET_HIT);
                return;
            }
        }
        if (isBallOut(ballX, ballY, width, height)) {
            registerFault(lastHitter, FaultReason.OUT);
            return;
        }

        double targetDistance = distance(ballX, ballY, targetX, targetY);
        if (targetDistance <= BALL_LANDING_RADIUS) {
            ballX = targetX;
            ballY = targetY;
            handleBallLanding(ballTarget == BallTarget.PLAYER ? Side.PLAYER : Side.OPPONENT, width, height);
            return;
        }

        if (ballTarget == BallTarget.PLAYER
                && activeShot != Shot.NONE
                && shotAnimationTime >= getShotImpactTime(activeShot)) {
            if (isPlayerWithinBallContact(height)) {
                connectPlayerShot(width, height);
            } else {
                missPlayerShot();
            }
        } else if (rallyState == RallyState.OPEN_RALLY
                && ballTarget == BallTarget.OPPONENT
                && bouncesSinceServe >= 2
                && PickleSmash.hasBallBouncedOnCurrentSide(bouncesOnCurrentSide)
                && isOpponentWithinBallContact(height)) {
            returnOpponentBall(width, height);
        }
    }

    private void missPlayerShot() {
        activeShot = Shot.NONE;
        shotConnected = false;
        statusMessage = "MOVE CLOSER TO THE BALL";
        statusTimer = 0.8;
    }

    private void updateShotAnimation(double dt) {
        if (activeShot == Shot.NONE) {
            return;
        }
        shotAnimationTime += dt;
        if (shotAnimationTime >= shotAnimationDuration) {
            if (!shotConnected) {
                statusMessage = activeShot == Shot.SMASH ? "SMASH READY" : "HIT READY";
                statusTimer = 0.1;
            }
            activeShot = Shot.NONE;
            shotConnected = false;
        }
    }

    private void startShot(Shot shot, int width, int height) {
        if (state != State.ACTIVE || shotConnected || activeShot != Shot.NONE
                || serveAnimationSide != null || rallyState == RallyState.GAME_OVER) {
            return;
        }
        if (rallyState == RallyState.WAITING_FOR_SERVE && server == Side.PLAYER) {
            if (shot == Shot.SMASH) {
                statusMessage = "Use left click for an underhand serve.";
                statusTimer = 1.4;
                return;
            }
            beginServeAnimation(Side.PLAYER);
            statusMessage = "UNDERHAND SERVE";
            statusTimer = 1.0;
            return;
        }

        boolean incomingPlayerFlight = ballTarget == BallTarget.PLAYER
                && (rallyState == RallyState.SERVE_FLIGHT
                    || rallyState == RallyState.RECEIVER_RETURN_FLIGHT
                    || rallyState == RallyState.OPEN_RALLY);
        if (!isPlayerBounceWaitState() && !incomingPlayerFlight) {
            return;
        }
        if (!isPlayerWithinShotAssist(height)) {
            statusMessage = "MOVE CLOSER TO THE BALL";
            statusTimer = 0.8;
            return;
        }
        activeShot = shot;
        shotConnected = false;
        shotAnimationTime = 0;
        shotAnimationDuration = shot == Shot.SMASH ? 0.9 : 0.42;
        statusMessage = shot == Shot.SMASH ? "POWER SMASH!" : "PADDLE HIT";
        statusTimer = 0.9;
        connectPlayerShot(width, height);
        if (shotConnected) {
            shotAnimationTime = 0;
        }
    }

    private void connectPlayerShot(int width, int height) {
        boolean volley = bouncesOnCurrentSide == 0;
        if (volley && bouncesSinceServe < 2) {
            registerFault(Side.PLAYER, FaultReason.EARLY_VOLLEY);
            return;
        }
        if (volley && isPlayerInKitchen(width)) {
            registerFault(Side.PLAYER, FaultReason.KITCHEN_VOLLEY);
            return;
        }

        shotConnected = true;
        shotAnimationTime = getShotImpactTime(activeShot);
        ballTarget = BallTarget.OPPONENT;
        lastHitter = Side.PLAYER;
        bouncesOnCurrentSide = 0;
        if (volley) {
            playerVolleyMomentumTimer = VOLLEY_MOMENTUM_WINDOW;
        }
        if (rallyState == RallyState.RECEIVER_BOUNCE_WAIT) {
            rallyState = RallyState.RECEIVER_RETURN_FLIGHT;
        } else {
            rallyState = RallyState.OPEN_RALLY;
        }
        setRallyLandingTarget(Side.OPPONENT, width, height);
        boolean poweredShot = activeShot == Shot.SMASH;
        aimBallAt(
            serveTargetX,
            serveTargetY,
            poweredShot ? SMASH_SHOT_SPEED : NORMAL_SHOT_SPEED
        );
        statusMessage = poweredShot ? "SMASH!" : "NICE HIT!";
        statusTimer = 1.0;
    }

    private void returnOpponentBall(int width, int height) {
        boolean volley = bouncesOnCurrentSide == 0;
        if (volley && bouncesSinceServe < 2) {
            registerFault(Side.OPPONENT, FaultReason.EARLY_VOLLEY);
            return;
        }
        if (volley && isOpponentInKitchen(width)) {
            registerFault(Side.OPPONENT, FaultReason.KITCHEN_VOLLEY);
            return;
        }

        boolean fromReceiverBounce = rallyState == RallyState.RECEIVER_BOUNCE_WAIT;
        ballTarget = BallTarget.PLAYER;
        rallyState = fromReceiverBounce ? RallyState.RECEIVER_RETURN_FLIGHT : RallyState.OPEN_RALLY;
        lastHitter = Side.OPPONENT;
        bouncesOnCurrentSide = 0;
        if (volley) {
            opponentVolleyMomentumTimer = VOLLEY_MOMENTUM_WINDOW;
        }
        boolean poweredShot = rallyState == RallyState.OPEN_RALLY
                && bouncesSinceServe >= 2
                && ballHeight >= height * 0.01;
        opponentActiveShot = poweredShot ? Shot.SMASH : Shot.HIT;
        opponentSwingAnimationTime = 0;
        opponentSwingTimer = poweredShot ? OPPONENT_SMASH_DURATION : OPPONENT_SWING_DURATION;
        setRallyLandingTarget(Side.PLAYER, width, height);
        aimBallAt(
            serveTargetX,
            serveTargetY,
            poweredShot ? SMASH_SHOT_SPEED : OPPONENT_SHOT_SPEED
        );
    }

    private void setRallyLandingTarget(Side targetSide, int width, int height) {
        if (targetSide == Side.PLAYER) {
            serveTargetX = clamp(getPlayerPaddleX(height), width * 0.10, width * 0.44);
            serveTargetY = clamp(
                    getPlayerPaddleY(height),
                    height * COURT_TOP + BALL_LANDING_RADIUS,
                    height * COURT_BOTTOM - BALL_LANDING_RADIUS);
        } else {
            serveTargetX = clamp(width * 0.74, width * 0.56, width * 0.88);
            serveTargetY = clamp(
                    getOpponentPaddleY(height),
                    height * COURT_TOP + BALL_LANDING_RADIUS,
                    height * COURT_BOTTOM - BALL_LANDING_RADIUS);
        }
    }

    private boolean isPlayerWithinBallContact(int height) {
        return distance(ballX, ballY, getPlayerPaddleX(height), getPlayerPaddleY(height))
                <= getBallContactRadius(height);
    }

    private boolean isOpponentWithinBallContact(int height) {
        return distance(ballX, ballY, getOpponentPaddleX(height), getOpponentPaddleY(height))
                <= getBallContactRadius(height);
    }

    private boolean isPlayerWithinShotAssist(int height) {
        double reach = Math.max(getBallContactRadius(height) * 1.8, height * 0.085);
        return distance(ballX, ballY, getPlayerPaddleX(height), getPlayerPaddleY(height)) <= reach;
    }

    private double getBallContactRadius(int height) {
        return Math.max(PLAYER_CONTACT_RADIUS, height * 0.05);
    }

    private void startServe(Side servingSide, int width, int height) {
        if (servingSide != server) {
            return;
        }
        if (!isServerBehindBaselineAndOnCorrectSide(servingSide, width, height)) {
            registerFault(servingSide, FaultReason.FOOT_FAULT);
            return;
        }

        bouncesSinceServe = 0;
        bouncesOnCurrentSide = 0;
        rallyState = RallyState.SERVE_FLIGHT;
        lastHitter = servingSide;
        if (servingSide == Side.PLAYER) {
            ballX = getPlayerPaddleX(height);
            ballY = getPlayerPaddleY(height);
            ballTarget = BallTarget.OPPONENT;
            serveTargetX = width * 0.72;
            serveTargetY = getServeTargetY(servingSide, height);
        } else {
            ballX = getOpponentPaddleX(height);
            ballY = getOpponentPaddleY(height);
            ballTarget = BallTarget.PLAYER;
            serveTargetX = width * 0.28;
            serveTargetY = getServeTargetY(servingSide, height);
        }
        aimBallAt(serveTargetX, serveTargetY, OPPONENT_SHOT_SPEED);
        statusMessage = servingSide == Side.PLAYER ? "UNDERHAND SERVE" : "OPPONENT SERVES";
        statusTimer = 1.0;
    }

    private void beginServeAnimation(Side servingSide) {
        serveAnimationSide = servingSide;
        serveAnimationTime = 0;
        rallyStateTimer = 0;
    }

    private void handleBallLanding(Side landingSide, int width, int height) {
        if (isBallOut(ballX, ballY, width, height)) {
            registerFault(lastHitter, FaultReason.OUT);
            return;
        }
        if (rallyState == RallyState.SERVE_FLIGHT
                && !isServeInCorrectCourt(ballX, ballY, server, width, height)) {
            registerFault(server, FaultReason.SERVE_FAULT);
            return;
        }

        ballTarget = null;
        ballVelocityX = 0;
        ballVelocityY = 0;
        ballFlightElapsed = 0;
        ballFlightDuration = 0;
        ballFlightArcHeight = 0;
        ballFlightStartHeight = 0;
        ballHeight = 0;
        ballVerticalVelocity = Math.sqrt(2.0 * BALL_GRAVITY * height * BALL_BOUNCE_HEIGHT_RATIO);
        if (bouncesOnCurrentSide > 0) {
            bouncesSinceServe++;
            bouncesOnCurrentSide++;
            registerFault(landingSide, FaultReason.DOUBLE_BOUNCE);
            return;
        }
        bouncesSinceServe++;
        bouncesOnCurrentSide++;
        if (rallyState == RallyState.SERVE_FLIGHT) {
            rallyState = RallyState.RECEIVER_BOUNCE_WAIT;
            rallyStateTimer = getReceiverSide() == Side.PLAYER
                ? PLAYER_BOUNCE_WINDOW : OPPONENT_RETURN_DELAY;
            statusMessage = "SERVE BOUNCE";
        } else if (rallyState == RallyState.RECEIVER_RETURN_FLIGHT) {
            rallyState = RallyState.SERVER_BOUNCE_WAIT;
            rallyStateTimer = server == Side.PLAYER
                ? PLAYER_BOUNCE_WINDOW : OPPONENT_RETURN_DELAY;
            statusMessage = "RETURN BOUNCE";
        } else if (landingSide == Side.PLAYER) {
            rallyState = RallyState.PLAYER_BOUNCE_WAIT;
            rallyStateTimer = PLAYER_BOUNCE_WINDOW;
            statusMessage = "BALL BOUNCED — HIT NOW";
        } else {
            rallyState = RallyState.OPPONENT_BOUNCE_WAIT;
            rallyStateTimer = OPPONENT_RETURN_DELAY;
        }
        statusTimer = 1.2;
    }

    private void prepareNextServe(int width, int height) {
        ballTarget = null;
        serveAnimationSide = null;
        serveAnimationTime = 0;
        activeShot = Shot.NONE;
        shotConnected = false;
        bouncesSinceServe = 0;
        bouncesOnCurrentSide = 0;
        rallyState = RallyState.WAITING_FOR_SERVE;
        positionServersForServe(width, height);
        rallyStateTimer = server == Side.OPPONENT ? OPPONENT_RETURN_DELAY : 0;
        statusMessage = server == Side.PLAYER
            ? "YOUR SERVE: " + getServingSideName()
            : "OPPONENT SERVES: " + getServingSideName();
        statusTimer = 2.0;
    }

    private void registerFault(Side faultingSide, FaultReason reason) {
        if (rallyState == RallyState.FAULT_PAUSE || rallyState == RallyState.GAME_OVER) {
            return;
        }
        faultReason = reason;
        if (faultingSide == server) {
            server = getOtherSide(server);
            statusMessage = reason.message + " SIDE OUT — NO POINT. " + getSideName(server) + " SERVES.";
        } else {
            if (server == Side.PLAYER) {
                playerScore++;
            } else {
                opponentScore++;
            }
            statusMessage = reason.message + " POINT TO " + getSideName(server) + ".";
        }
        ballTarget = null;
        serveAnimationSide = null;
        serveAnimationTime = 0;
        ballVelocityX = 0;
        ballVelocityY = 0;
        activeShot = Shot.NONE;
        shotConnected = false;
        if (reason != FaultReason.NET_HIT) {
            ballHeight = 0;
        }
        ballVerticalVelocity = 0;
        ballFlightElapsed = 0;
        ballFlightDuration = 0;
        ballFlightArcHeight = 0;
        ballFlightStartHeight = 0;
        rallyStateTimer = FAULT_PAUSE_DURATION;
        rallyState = hasWinner() ? RallyState.GAME_OVER : RallyState.FAULT_PAUSE;
        statusTimer = FAULT_PAUSE_DURATION;
    }

    private void positionServersForServe(int width, int height) {
        playerX = width * 0.27;
        playerY = height * 0.78;
        opponentX = width * 0.73;
        opponentY = height * 0.78;
        if (server == Side.PLAYER) {
            playerX = width * 0.12;
            playerY = getServingLaneY(Side.PLAYER, height);
            playerDirection = 3;
        } else {
            opponentX = width * 0.88;
            opponentY = getServingLaneY(Side.OPPONENT, height);
        }
        ballX = server == Side.PLAYER ? getPlayerPaddleX(height) : getOpponentPaddleX(height);
        ballY = server == Side.PLAYER ? getPlayerPaddleY(height) : getOpponentPaddleY(height);
        ballHeight = 0;
        ballVerticalVelocity = 0;
        updateOpponentBounds();
    }

    private boolean isServerBehindBaselineAndOnCorrectSide(Side side, int width, int height) {
        boolean behindBaseline = side == Side.PLAYER
            ? playerX <= width * PLAYER_BASELINE_LIMIT
            : opponentX >= width * OPPONENT_BASELINE_LIMIT;
        double serveY = side == Side.PLAYER ? playerY : opponentY;
        double expectedY = getServingLaneY(side, height);
        boolean correctServiceSide = expectedY < height * COURT_MIDDLE
            ? serveY <= height * COURT_MIDDLE
            : serveY >= height * COURT_MIDDLE;
        return behindBaseline && correctServiceSide;
    }

    private double getServingLaneY(Side side, int height) {
        boolean rightSide = getScore(side) % 2 == 0;
        boolean bottomLane = side == Side.PLAYER ? rightSide : !rightSide;
        return height * (bottomLane ? 0.80 : 0.68);
    }

    private double getServeTargetY(Side servingSide, int height) {
        double serverY = getServingLaneY(servingSide, height);
        return height * (serverY < height * COURT_MIDDLE ? 0.80 : 0.68);
    }

    private boolean isServeInCorrectCourt(double x, double y, Side servingSide, int width, int height) {
        boolean beyondKitchen = servingSide == Side.PLAYER
            ? x > width * OPPONENT_KITCHEN_LINE && x <= width * COURT_RIGHT
            : x >= width * COURT_LEFT && x < width * PLAYER_KITCHEN_LINE;
        boolean inCourtWidth = y >= height * COURT_TOP && y <= height * COURT_BOTTOM;
        boolean targetIsTopLane = serveTargetY <= height * COURT_MIDDLE;
        boolean landingInCorrectLane = targetIsTopLane
            ? y <= height * COURT_MIDDLE
            : y >= height * COURT_MIDDLE;
        return beyondKitchen && inCourtWidth && landingInCorrectLane;
    }

    private boolean isBallOut(double x, double y, int width, int height) {
        return x < width * COURT_LEFT || x > width * COURT_RIGHT
            || y < height * COURT_TOP || y > height * COURT_BOTTOM;
    }

    private boolean crossedNet(double fromX, double toX, int width) {
        double netX = width * NET_LINE;
        return (fromX < netX && toX >= netX) || (fromX > netX && toX <= netX);
    }

    private boolean isBounceWaitState() {
        return rallyState == RallyState.RECEIVER_BOUNCE_WAIT
            || rallyState == RallyState.SERVER_BOUNCE_WAIT
            || rallyState == RallyState.PLAYER_BOUNCE_WAIT
            || rallyState == RallyState.OPPONENT_BOUNCE_WAIT;
    }

    private boolean isPlayerBounceWaitState() {
        return rallyState == RallyState.PLAYER_BOUNCE_WAIT
            || (rallyState == RallyState.RECEIVER_BOUNCE_WAIT && server == Side.OPPONENT)
            || (rallyState == RallyState.SERVER_BOUNCE_WAIT && server == Side.PLAYER);
    }

    private boolean isOpponentBounceWaitState() {
        return rallyState == RallyState.OPPONENT_BOUNCE_WAIT
            || (rallyState == RallyState.RECEIVER_BOUNCE_WAIT && server == Side.PLAYER)
            || (rallyState == RallyState.SERVER_BOUNCE_WAIT && server == Side.OPPONENT);
    }

    private Side getBounceWaitSide() {
        if (rallyState == RallyState.RECEIVER_BOUNCE_WAIT) {
            return getReceiverSide();
        }
        if (rallyState == RallyState.SERVER_BOUNCE_WAIT) {
            return server;
        }
        return rallyState == RallyState.PLAYER_BOUNCE_WAIT ? Side.PLAYER : Side.OPPONENT;
    }

    private boolean isRallyLive() {
        return rallyState != RallyState.WAITING_FOR_SERVE
            && rallyState != RallyState.FAULT_PAUSE
            && rallyState != RallyState.GAME_OVER;
    }

    private void checkPlayerContactFaults(int width, int height) {
        if (isRallyLive() && isPlayerTouchingNet(width, height)) {
            registerFault(Side.PLAYER, FaultReason.NET_TOUCH);
        } else if (playerVolleyMomentumTimer > 0 && isPlayerInKitchen(width)) {
            registerFault(Side.PLAYER, FaultReason.KITCHEN_MOMENTUM);
        }
    }

    private void checkOpponentContactFaults(int width, int height) {
        if (isRallyLive() && isOpponentTouchingNet(width, height)) {
            registerFault(Side.OPPONENT, FaultReason.NET_TOUCH);
        } else if (opponentVolleyMomentumTimer > 0 && isOpponentInKitchen(width)) {
            registerFault(Side.OPPONENT, FaultReason.KITCHEN_MOMENTUM);
        }
    }

    private boolean isPlayerInKitchen(int width) {
        return playerX >= width * PLAYER_KITCHEN_LINE;
    }

    private boolean isOpponentInKitchen(int width) {
        return opponentX <= width * OPPONENT_KITCHEN_LINE;
    }

    private boolean isPlayerTouchingNet(int width, int height) {
        return playerX + getPlayerSpriteWidth(getPlayerSpriteHeight(height)) * 0.5
            >= width * NET_LINE;
    }

    private boolean isOpponentTouchingNet(int width, int height) {
        return opponentX - getOpponentSpriteWidth(height) * 0.5
            <= width * NET_LINE;
    }

    private Side getReceiverSide() {
        return getOtherSide(server);
    }

    private Side getOtherSide(Side side) {
        return side == Side.PLAYER ? Side.OPPONENT : Side.PLAYER;
    }

    private int getScore(Side side) {
        return side == Side.PLAYER ? playerScore : opponentScore;
    }

    private String getServingSideName() {
        return getScore(server) % 2 == 0 ? "RIGHT / EVEN" : "LEFT / ODD";
    }

    private String getSideName(Side side) {
        return side == Side.PLAYER ? "YOU" : "OPPONENT";
    }

    private boolean hasWinner() {
        return playerScore >= targetScore && playerScore - opponentScore >= 2
            || opponentScore >= targetScore && opponentScore - playerScore >= 2;
    }

    private void steerBallToward(double targetX, double targetY, double dt) {
        double speed = Math.hypot(ballVelocityX, ballVelocityY);
        if (speed < 1.0) {
            speed = OPPONENT_SHOT_SPEED;
        }
        double dx = targetX - ballX;
        double dy = targetY - ballY;
        double distance = Math.max(1.0, Math.hypot(dx, dy));
        double desiredX = dx / distance * speed;
        double desiredY = dy / distance * speed;
        double blend = 1.0 - Math.exp(-2.2 * dt);
        ballVelocityX += (desiredX - ballVelocityX) * blend;
        ballVelocityY += (desiredY - ballVelocityY) * blend;
    }

    private void aimBallAt(double targetX, double targetY, double speed) {
        double dx = targetX - ballX;
        double dy = targetY - ballY;
        double distance = Math.max(1.0, Math.hypot(dx, dy));
        ballFlightStartHeight = ballHeight;
        ballFlightElapsed = 0;
        ballFlightDuration = distance / Math.max(1.0, speed);
        ballFlightArcHeight = clamp(
            distance * BALL_FLIGHT_ARC_DISTANCE_RATIO,
            BALL_FLIGHT_ARC_MIN,
            BALL_FLIGHT_ARC_MAX
        );
        ballVerticalVelocity = 0;
        ballVelocityX = dx / distance * speed;
        ballVelocityY = dy / distance * speed;
    }

    private void updateBallFlightHeight() {
        double progress = clamp(ballFlightElapsed / Math.max(0.01, ballFlightDuration), 0, 1);
        double arc = 4.0 * ballFlightArcHeight * progress * (1.0 - progress);
        ballHeight = ballFlightStartHeight * (1.0 - progress) + arc;
    }

    private void updateBallBounce(double dt) {
        if (ballVerticalVelocity == 0) {
            return;
        }
        ballHeight += ballVerticalVelocity * dt - 0.5 * BALL_GRAVITY * dt * dt;
        ballVerticalVelocity -= BALL_GRAVITY * dt;
        if (ballHeight <= 0) {
            ballHeight = 0;
            ballVerticalVelocity = 0;
        }
    }

    private BufferedImage getCurrentPlayerSprite() {
        if (serveAnimationSide == Side.PLAYER) {
            int frame = Math.min(
                playerServeFrames.length - 1,
                (int) (serveAnimationTime / (SERVE_ANIMATION_DURATION / playerServeFrames.length))
            );
            return playerServeFrames[frame];
        }
        if (activeShot != Shot.NONE) {
            BufferedImage[] frames = getShotFrames(activeShot);
            int frame = Math.min(frames.length - 1, (int) (shotAnimationTime / 0.09));
            return frames[frame];
        }
        if (!moving) {
            return playerSprites[0][playerDirection][0];
        }
        BufferedImage[] frames = playerSprites[1][playerDirection];
        int frame = (int) (walkAnimationTime * 8) % frames.length;
        return frames[frame];
    }

    private BufferedImage[] getShotFrames(Shot shot) {
        if (shot == Shot.SMASH) {
            return smashFrames;
        }
        return normalHitFrames;
    }

    private double getShotImpactTime(Shot shot) {
        return (shot == Shot.SMASH ? SMASH_IMPACT_FRAME : NORMAL_HIT_IMPACT_FRAME) * 0.09;
    }

    private int getPlayerSpriteHeight(int height) {
        return Math.max(72, Math.min(132, (int) Math.round(height * 0.18)));
    }

    private int getPlayerSpriteWidth(int spriteHeight) {
        BufferedImage sprite = playerSprites[0][playerDirection][0];
        return Math.max(1, (int) Math.round(spriteHeight * (double) sprite.getWidth() / sprite.getHeight()));
    }

    private int getSpriteWidth(BufferedImage sprite, int spriteHeight) {
        return Math.max(1, (int) Math.round(spriteHeight * (double) sprite.getWidth() / sprite.getHeight()));
    }

    private int getOpponentSpriteHeight(int height) {
        return Math.max(72, Math.min(132, (int) Math.round(height * 0.18)));
    }

    private int getOpponentSpriteWidth(int height) {
        BufferedImage sprite = opponentIdleFrames[0];
        return Math.max(1, (int) Math.round(
            getOpponentSpriteHeight(height) * (double) sprite.getWidth() / sprite.getHeight()
        ));
    }

    private double getPlayerPaddleX(int height) {
        double offset = getPlayerSpriteWidth(getPlayerSpriteHeight(height)) * 0.23;
        return playerX + (playerDirection == 2 ? -offset : offset);
    }

    private double getPlayerPaddleY(int height) {
        return playerY - getPlayerSpriteHeight(height) * 0.54;
    }

    private double getOpponentPaddleX(int height) {
        BufferedImage sprite = opponentIdleFrames[0];
        double spriteWidth = getOpponentSpriteHeight(height) * (double) sprite.getWidth() / sprite.getHeight();
        return opponentX - spriteWidth * 0.20;
    }

    private double getOpponentPaddleY(int height) {
        return opponentY - getOpponentSpriteHeight(height) * 0.54;
    }

    private void updateOpponentBounds() {
        opponentCollisionBounds.setRect(opponentX - 15, opponentY - 8, 30, 16);
    }

    private BufferedImage getCurrentOpponentSprite() {
        if (serveAnimationSide == Side.OPPONENT) {
            int frame = Math.min(
                opponentServeFrames.length - 1,
                (int) (serveAnimationTime / (SERVE_ANIMATION_DURATION / opponentServeFrames.length))
            );
            return opponentServeFrames[frame];
        }
        if (opponentSwingTimer > 0) {
            BufferedImage[] frames = opponentActiveShot == Shot.SMASH
                ? opponentSmashFrames
                : opponentSwingFrames;
            double duration = opponentActiveShot == Shot.SMASH
                ? OPPONENT_SMASH_DURATION
                : OPPONENT_SWING_DURATION;
            int frame = Math.min(
                frames.length - 1,
                (int) (opponentSwingAnimationTime / (duration / frames.length))
            );
            return frames[frame];
        }

        if (opponentMoving) {
            int frame = (int) (opponentWalkAnimationTime / 0.14) % opponentWalkFrames.length;
            return opponentWalkFrames[frame];
        }

        if (ballTarget == BallTarget.PLAYER) {
            int frame = (int) (opponentIdleAnimationTime / 0.28) % opponentReadyFrames.length;
            return opponentReadyFrames[frame];
        }

        int frame = (int) (opponentIdleAnimationTime / 0.42) % opponentIdleFrames.length;
        return opponentIdleFrames[frame];
    }

    private void clampPlayerToCourt(int width, int height) {
        int spriteHeight = getPlayerSpriteHeight(height);
        double spriteWidth = getPlayerSpriteWidth(spriteHeight);
        double minX = width * PLAYER_LEFT_BOUND + spriteWidth * 0.5;
        double maxX = width * PLAYER_RIGHT_BOUND - spriteWidth * 0.5;
        playerX = clamp(playerX, minX, maxX);
        playerY = clamp(playerY, height * PLAYER_TOP_BOUND, height * PLAYER_BOTTOM_BOUND);
    }

    private Rectangle2D.Double getPlayerCollisionBounds(double x, double y) {
        return new Rectangle2D.Double(x - 12, y - 10, 24, 14);
    }

    private void drawCharacter(
            Graphics2D g, BufferedImage sprite, double x, double y, int width, int height, boolean flip) {
        int left = (int) Math.round(x - width * 0.5);
        int top = (int) Math.round(y - height);
        if (flip) {
            g.drawImage(sprite, left + width, top, -width, height, null);
        } else {
            g.drawImage(sprite, left, top, width, height, null);
        }
    }

    private void drawShadow(Graphics2D g, double x, double y, int spriteWidth) {
        g.setColor(new Color(15, 23, 42, 105));
        g.fillOval((int) Math.round(x - spriteWidth / 3.0), (int) Math.round(y - 7),
            Math.max(1, spriteWidth * 2 / 3), 12);
    }

    private void drawHud(Graphics2D g, int width, int height) {
        Rectangle header = new Rectangle(24, 22, 340, 112);
        drawHudPanel(g, header);
        g.setColor(PickleBallHomeScreen.Palette.RIVAL_CYAN);
        g.fillRect(header.x + 8, header.y + 8, 4, header.height - 16);
        PickleBallHomeScreen.PixelFont.draw(
                g, "PICKLE SMASH", header.x + 22, header.y + 10, 2, 1,
                PickleBallHomeScreen.Palette.BALL_YELLOW);
        PickleBallHomeScreen.PixelFont.draw(
                g, "SINGLES / FIRST TO " + targetScore, header.x + 22, header.y + 29, 1, 1,
                PickleBallHomeScreen.Palette.TEXT_MUTED);
        PickleBallHomeScreen.PixelFont.draw(
                g, "YOU " + playerScore + " - " + opponentScore + " OPP",
                header.x + 22, header.y + 44, 2, 1,
                PickleBallHomeScreen.Palette.TEXT_WHITE);
        PickleBallHomeScreen.PixelFont.draw(
                g, "SERVER: " + getSideName(server) + " / " + getServingSideName(),
                header.x + 22, header.y + 66, 1, 1,
                PickleBallHomeScreen.Palette.RIVAL_CYAN);
        PickleBallHomeScreen.PixelFont.draw(
                g, "BOUNCES: " + bouncesSinceServe,
                header.x + 22, header.y + 80, 1, 1,
                PickleBallHomeScreen.Palette.TEXT_WHITE);
        String rallyLabel = getRallyStateLabel();
        if (!rallyLabel.isEmpty()) {
            PickleBallHomeScreen.PixelFont.draw(
                    g, rallyLabel, header.x + 22, header.y + 94, 1, 1,
                    rallyState == RallyState.FAULT_PAUSE
                            ? PickleBallHomeScreen.Palette.BALL_YELLOW
                            : PickleBallHomeScreen.Palette.TEXT_MUTED);
        }

        Rectangle exitButton = getExitButtonBounds(width);
        drawHudPanel(g, exitButton);
        PickleBallHomeScreen.PixelFont.drawCentered(
                g, "MENU", exitButton.x + exitButton.width / 2, exitButton.y + 10, 2, 1,
                PickleBallHomeScreen.Palette.BALL_YELLOW);
        PickleBallHomeScreen.PixelFont.drawCentered(
                g, "ESC / PAUSE", exitButton.x + exitButton.width / 2, exitButton.y + 35, 1, 1,
                PickleBallHomeScreen.Palette.TEXT_MUTED);

        String rallyStatus = statusTimer > 0 ? statusMessage : getRallyStateLabel();
        if (rallyStatus.isEmpty()) {
            rallyStatus = "RALLY IN PLAY";
        }
        int statusWidth = PickleBallHomeScreen.PixelFont.getWidth(rallyStatus, 2, 1) + 38;
        if (statusWidth <= width - 32) {
            int statusX = (width - statusWidth) / 2;
            int statusY = 30;
            drawHudPanel(g, new Rectangle(statusX, statusY, statusWidth, 36));
            Color statusColor = statusTimer > 0
                    ? PickleBallHomeScreen.Palette.BALL_YELLOW
                    : PickleBallHomeScreen.Palette.RIVAL_CYAN;
            g.setColor(statusColor);
            g.fillRect(statusX + 10, statusY + 14, 8, 8);
            PickleBallHomeScreen.PixelFont.draw(
                    g, rallyStatus, statusX + 26, statusY + 10, 2, 1,
                    PickleBallHomeScreen.Palette.TEXT_WHITE);
        }

        int controlWidth = Math.min(920, Math.max(1, width - 48));
        int controlHeight = 60;
        int controlX = (width - controlWidth) / 2;
        int controlY = Math.max(8, height - controlHeight - 22);
        Rectangle controls = new Rectangle(controlX, controlY, controlWidth, controlHeight);
        drawHudPanel(g, controls);
        String[] controlNames = { "MOVE", "SPRINT", "HIT", "SMASH" };
        String[] controlKeys = { "WASD / ARROWS", "SHIFT", "L-CLICK", "R-CLICK" };
        int sectionWidth = controlWidth / controlNames.length;
        for (int i = 0; i < controlNames.length; i++) {
            int sectionX = controlX + i * sectionWidth;
            if (i > 0) {
                g.setColor(new Color(71, 85, 105));
                g.drawLine(sectionX, controlY + 9, sectionX, controlY + controlHeight - 9);
            }
            int sectionCenter = sectionX + sectionWidth / 2;
            PickleBallHomeScreen.PixelFont.drawCentered(
                    g, controlNames[i], sectionCenter, controlY + 8, 1, 1,
                    PickleBallHomeScreen.Palette.TEXT_MUTED);
            int keyWidth = PickleBallHomeScreen.PixelFont.getWidth(controlKeys[i], 2, 1) + 16;
            int keyX = sectionCenter - keyWidth / 2;
            int keyY = controlY + 25;
            drawHudPanel(g, new Rectangle(keyX, keyY, keyWidth, 26));
            PickleBallHomeScreen.PixelFont.drawCentered(
                    g, controlKeys[i], sectionCenter, keyY + 6, 2, 1,
                    PickleBallHomeScreen.Palette.TEXT_WHITE);
        }
    }

    private void drawPauseMenu(Graphics2D g, int width, int height) {
        g.setColor(new Color(3, 10, 24, 205));
        g.fillRect(0, 0, width, height);

        double scale = Math.min(width / 320.0, height / 180.0);
        int offsetX = (int) Math.round((width - 320 * scale) / 2.0);
        int offsetY = (int) Math.round((height - 180 * scale) / 2.0);
        Graphics2D menu = (Graphics2D) g.create();
        menu.translate(offsetX, offsetY);
        menu.scale(scale, scale);
        menu.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        menu.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        menu.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);

        int panelX = 36;
        int panelY = 17;
        int panelWidth = 248;
        int panelHeight = 146;
        menu.setColor(PickleBallHomeScreen.Palette.BTN_OUTLINE);
        menu.fillRect(panelX - 2, panelY - 2, panelWidth + 4, panelHeight + 4);
        menu.setColor(PickleBallHomeScreen.Palette.MODAL_BG);
        menu.fillRect(panelX, panelY, panelWidth, panelHeight);
        menu.setColor(PickleBallHomeScreen.Palette.GOLD_TRIM);
        menu.drawRect(panelX, panelY, panelWidth - 1, panelHeight - 1);
        menu.fillRect(panelX + 12, panelY + 34, panelWidth - 24, 2);

        PickleBallHomeScreen.PixelFont.drawCentered(
                menu, "MATCH MENU", 160, panelY + 5, 2, 1,
                PickleBallHomeScreen.Palette.BALL_YELLOW);
        PickleBallHomeScreen.PixelFont.drawCentered(
                menu, "MATCH PAUSED", 160, panelY + 22, 1, 1,
                PickleBallHomeScreen.Palette.TEXT_MUTED);

        String[] options = { "RESUME", "RESTART", "MUSIC: " + (musicEnabled ? "ON" : "OFF"), "EXIT MATCH" };
        int buttonX = 68;
        int buttonWidth = 184;
        int buttonHeight = 16;
        int firstY = panelY + 40;
        int gap = 20;
        for (int i = 0; i < options.length; i++) {
            int buttonY = firstY + i * gap;
            Rectangle virtualBounds = new Rectangle(buttonX, buttonY, buttonWidth, buttonHeight);
            int screenX = offsetX + (int) Math.round(buttonX * scale);
            int screenY = offsetY + (int) Math.round(buttonY * scale);
            int screenWidth = (int) Math.round(buttonWidth * scale);
            int screenHeight = (int) Math.round(buttonHeight * scale);
            pauseMenuButtons[i] = new Rectangle(screenX, screenY, screenWidth, screenHeight);
            drawPauseMenuButton(menu, virtualBounds, options[i], i == hoveredPauseMenuOption);
        }
        PickleBallHomeScreen.PixelFont.drawCentered(
                menu, "ESC: RESUME", 160, panelY + 136, 1, 1,
                PickleBallHomeScreen.Palette.TEXT_MUTED);
        menu.dispose();
    }

    private void drawPauseMenuButton(Graphics2D g, Rectangle button, String label, boolean hovered) {
        Color outline = PickleBallHomeScreen.Palette.BTN_OUTLINE;
        Color background = hovered
                ? PickleBallHomeScreen.Palette.BTN_ACTIVE_BG
                : PickleBallHomeScreen.Palette.BTN_IDLE_BG;
        g.setColor(outline);
        g.fillRect(button.x - 1, button.y - 1, button.width + 2, button.height + 2);
        g.setColor(background);
        g.fillRect(button.x, button.y, button.width, button.height);
        g.setColor(hovered
                ? PickleBallHomeScreen.Palette.BTN_ACTIVE_HI
                : PickleBallHomeScreen.Palette.GOLD_TRIM);
        g.fillRect(button.x, button.y, button.width, 1);
        g.fillRect(button.x, button.y, 1, button.height);
        g.setColor(hovered
                ? PickleBallHomeScreen.Palette.BTN_ACTIVE_SH
                : PickleBallHomeScreen.Palette.BTN_IDLE_SH);
        g.fillRect(button.x, button.y + button.height - 1, button.width, 1);
        g.fillRect(button.x + button.width - 1, button.y, 1, button.height);
        if (!hovered) {
            g.setColor(PickleBallHomeScreen.Palette.BTN_IDLE_HI);
            g.drawRect(button.x + 1, button.y + 1, button.width - 3, button.height - 3);
        }
        PickleBallHomeScreen.PixelFont.drawCentered(
                g, label, button.x + button.width / 2, button.y + 5, 1, 1,
                hovered ? PickleBallHomeScreen.Palette.BTN_OUTLINE
                        : PickleBallHomeScreen.Palette.TEXT_WHITE);
    }

    private void handlePauseMenuClick(int x, int y, int width, int height) {
        for (int i = 0; i < pauseMenuButtons.length; i++) {
            Rectangle button = pauseMenuButtons[i];
            if (button == null || !button.contains(x, y)) {
                continue;
            }
            switch (i) {
                case 0 -> {
                    state = State.ACTIVE;
                    hoveredPauseMenuOption = -1;
                }
                case 1 -> restartMatch(width, height);
                case 2 -> {
                    musicEnabled = !musicEnabled;
                    if (matchBackgroundMusic != null) {
                        if (musicEnabled) {
                            matchBackgroundMusic.resume();
                        } else {
                            matchBackgroundMusic.pause();
                        }
                    }
                }
                case 3 -> exit();
                default -> throw new IllegalStateException("Unknown match-menu option: " + i);
            }
            return;
        }
    }

    private void restartMatch(int width, int height) {
        initialize(width, height);
        state = State.ACTIVE;
        startMatchMusic();
        hoveredPauseMenuOption = -1;
        statusMessage = "MATCH RESTARTED";
        statusTimer = 1.2;
    }

    int mouseMoved(int x, int y, int width, int height) {
        if (state != State.TUTORIAL) {
            return replacementMatch.handleMouseMoved(x, y);
        }
        int button = buttonAt(x, y, width, height);
        if (state == State.PAUSED) {
            hoveredPauseMenuOption = button >= 10 ? button - 10 : -1;
        }
        return button;
    }

    int buttonAt(int x, int y, int width, int height) {
        if (state != State.TUTORIAL) {
            return replacementMatch.buttonAt(x, y);
        }
        if (state == State.PAUSED) {
            for (int i = 0; i < pauseMenuButtons.length; i++) {
                Rectangle button = pauseMenuButtons[i];
                if (button != null && button.contains(x, y)) {
                    return 10 + i;
                }
            }
            return -1;
        }
        Rectangle backButton = getTutorialBackBounds(width, height);
        if (backButton != null && backButton.contains(x, y)) {
            return 1;
        }
        return getTutorialOkayBounds(width, height).contains(x, y) ? 0 : -1;
    }

    private void drawHudPanel(Graphics2D g, Rectangle bounds) {
        g.setColor(PickleBallHomeScreen.Palette.BTN_OUTLINE);
        g.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
        g.setColor(PickleBallHomeScreen.Palette.MODAL_BG);
        g.fillRect(bounds.x + 2, bounds.y + 2, bounds.width - 4, bounds.height - 4);
        g.setColor(PickleBallHomeScreen.Palette.GOLD_TRIM);
        g.drawRect(bounds.x + 2, bounds.y + 2, bounds.width - 5, bounds.height - 5);
    }

    private String getRallyStateLabel() {
        switch (rallyState) {
            case WAITING_FOR_SERVE:
                return "WAITING FOR SERVE";
            case SERVE_FLIGHT:
                return "SERVE IN FLIGHT";
            case RECEIVER_BOUNCE_WAIT:
                return "RECEIVER LETS BOUNCE";
            case RECEIVER_RETURN_FLIGHT:
                return "RETURN IN FLIGHT";
            case SERVER_BOUNCE_WAIT:
                return "SERVER LETS BOUNCE";
            case PLAYER_BOUNCE_WAIT:
                return "BALL BOUNCED";
            case OPPONENT_BOUNCE_WAIT:
                return "OPPONENT BOUNCED";
            case OPEN_RALLY:
                return "OPEN RALLY";
            case FAULT_PAUSE:
                return "FAULT";
            case GAME_OVER:
                return "GAME OVER";
            default:
                return "";
        }
    }

    private void drawGameOverOverlay(Graphics2D g, int width, int height) {
        g.setColor(new Color(4, 12, 28, 220));
        g.fillRect(0, 0, width, height);
        int panelWidth = Math.min(560, width - 40);
        int panelHeight = 210;
        int left = (width - panelWidth) / 2;
        int top = (height - panelHeight) / 2;
        g.setColor(new Color(10, 32, 65, 250));
        g.fillRoundRect(left, top, panelWidth, panelHeight, 18, 18);
        g.setColor(new Color(250, 204, 21));
        g.setStroke(new BasicStroke(3f));
        g.drawRoundRect(left, top, panelWidth, panelHeight, 18, 18);
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 30));
        String result = playerScore > opponentScore ? "YOU WIN!" : "OPPONENT WINS";
        FontMetrics metrics = g.getFontMetrics();
        g.drawString(result, left + (panelWidth - metrics.stringWidth(result)) / 2, top + 64);
        g.setFont(new Font("SansSerif", Font.BOLD, 22));
        String finalScore = playerScore + "  -  " + opponentScore;
        metrics = g.getFontMetrics();
        g.drawString(finalScore, left + (panelWidth - metrics.stringWidth(finalScore)) / 2, top + 108);
        g.setFont(new Font("SansSerif", Font.PLAIN, 16));
        String exitText = "Left click to return to town";
        metrics = g.getFontMetrics();
        g.drawString(exitText, left + (panelWidth - metrics.stringWidth(exitText)) / 2, top + 160);
    }

    private void drawTutorialOverlay(Graphics2D g, int width, int height) {
        Rectangle panel = getTutorialPanelBounds(width, height);
        Rectangle backButton = getTutorialBackBounds(width, height);
        Rectangle okayButton = getTutorialOkayBounds(width, height);
        g.setColor(new Color(4, 12, 28, 205));
        g.fillRect(0, 0, width, height);

        g.setColor(PickleBallHomeScreen.Palette.BTN_OUTLINE);
        g.fillRect(panel.x - 3, panel.y - 3, panel.width + 6, panel.height + 6);
        g.setColor(PickleBallHomeScreen.Palette.MODAL_BG);
        g.fillRect(panel.x, panel.y, panel.width, panel.height);
        g.setColor(PickleBallHomeScreen.Palette.GOLD_TRIM);
        g.drawRect(panel.x, panel.y, panel.width - 1, panel.height - 1);
        g.fillRect(panel.x + 18, panel.y + 18, Math.max(1, panel.width - 36), 4);

        int stageScale = panel.width >= 640 ? 3 : 2;
        PickleBallHomeScreen.PixelFont.drawCentered(
                g, tutorialStage.title, panel.x + panel.width / 2, panel.y + 55,
                stageScale, 1, PickleBallHomeScreen.Palette.BALL_YELLOW);

        int textScale = panel.width >= 640 ? 3 : 2;
        int textY = panel.y + 118;
        int maxTextWidth = panel.width - 80;
        for (String instruction : tutorialStage.instructions) {
            textY = drawWrappedPixelText(
                    g, instruction, panel.x + panel.width / 2, textY,
                    maxTextWidth, textScale, PickleBallHomeScreen.Palette.TEXT_WHITE) + 10;
        }

        if (backButton != null) {
            drawTutorialButton(g, backButton, "BACK", false);
        }
        drawTutorialButton(g, okayButton,
                tutorialStage == TutorialStage.OBJECTIVE ? "OKAY" : "NEXT", true);
        String pageIndicator = (tutorialStage.ordinal() + 1) + " OF 3";
        int indicatorWidth = PickleBallHomeScreen.PixelFont.getWidth(pageIndicator, 1, 1);
        PickleBallHomeScreen.PixelFont.draw(
            g, pageIndicator, panel.x + panel.width - indicatorWidth - 16,
            panel.y + panel.height - 18, 1, 1, PickleBallHomeScreen.Palette.BALL_YELLOW);
    }

    private int drawWrappedPixelText(
            Graphics2D g, String text, int centerX, int topY, int maxWidth, int scale, Color color) {
        StringBuilder line = new StringBuilder();
        for (String word : text.split("\\s+")) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (line.length() > 0
                    && PickleBallHomeScreen.PixelFont.getWidth(candidate, scale, 1) > maxWidth) {
                PickleBallHomeScreen.PixelFont.drawCentered(
                        g, line.toString(), centerX, topY, scale, 1, color);
                topY += scale * 7 + 10;
                line.setLength(0);
            }
            if (line.length() > 0) {
                line.append(' ');
            }
            line.append(word);
        }
        if (line.length() > 0) {
            PickleBallHomeScreen.PixelFont.drawCentered(
                    g, line.toString(), centerX, topY, scale, 1, color);
            topY += scale * 7 + 10;
        }
        return topY;
    }

    private void drawTutorialButton(Graphics2D g, Rectangle button, String label, boolean selected) {
        g.setColor(PickleBallHomeScreen.Palette.BTN_OUTLINE);
        g.fillRect(button.x - 2, button.y - 2, button.width + 4, button.height + 4);
        g.setColor(selected
                ? PickleBallHomeScreen.Palette.BTN_ACTIVE_BG
                : PickleBallHomeScreen.Palette.BTN_IDLE_BG);
        g.fillRect(button.x, button.y, button.width, button.height);
        g.setColor(selected
                ? PickleBallHomeScreen.Palette.BTN_ACTIVE_HI
                : PickleBallHomeScreen.Palette.GOLD_TRIM);
        g.fillRect(button.x, button.y, button.width, 2);
        g.fillRect(button.x, button.y, 2, button.height);
        g.setColor(selected
                ? PickleBallHomeScreen.Palette.BTN_ACTIVE_SH
                : PickleBallHomeScreen.Palette.BTN_IDLE_SH);
        g.fillRect(button.x, button.y + button.height - 2, button.width, 2);
        g.fillRect(button.x + button.width - 2, button.y, 2, button.height);
        PickleBallHomeScreen.PixelFont.drawCentered(
                g, label, button.x + button.width / 2,
                button.y + (button.height - 21) / 2, 3, 1,
                selected ? PickleBallHomeScreen.Palette.BTN_OUTLINE
                        : PickleBallHomeScreen.Palette.TEXT_WHITE);
    }

    private Rectangle getTutorialPanelBounds(int width, int height) {
        int panelWidth = Math.min(TUTORIAL_PANEL_MAX_WIDTH, Math.max(1, width - 32));
        int panelHeight = Math.min(TUTORIAL_PANEL_MAX_HEIGHT, Math.max(1, height - 32));
        return new Rectangle((width - panelWidth) / 2, (height - panelHeight) / 2, panelWidth, panelHeight);
    }

    private Rectangle getTutorialOkayBounds(int width, int height) {
        Rectangle panel = getTutorialPanelBounds(width, height);
        int buttonHeight = Math.min(48, Math.max(1, panel.height / 7));
        if (tutorialStage == TutorialStage.MOVEMENT) {
            int buttonWidth = Math.min(184, Math.max(1, panel.width - 48));
            return new Rectangle(
                panel.x + (panel.width - buttonWidth) / 2,
                panel.y + panel.height - buttonHeight - 22,
                buttonWidth,
                buttonHeight
            );
        }
        int buttonGap = 16;
        int buttonWidth = Math.min(184, Math.max(1, (panel.width - 64) / 2));
        int rowWidth = buttonWidth * 2 + buttonGap;
        return new Rectangle(
            panel.x + (panel.width - rowWidth) / 2 + buttonWidth + buttonGap,
            panel.y + panel.height - buttonHeight - 22,
            buttonWidth,
            buttonHeight
        );
    }

    private Rectangle getTutorialBackBounds(int width, int height) {
        if (tutorialStage == TutorialStage.MOVEMENT) {
            return null;
        }
        Rectangle panel = getTutorialPanelBounds(width, height);
        int buttonGap = 16;
        int buttonWidth = Math.min(184, Math.max(1, (panel.width - 64) / 2));
        int buttonHeight = Math.min(48, Math.max(1, panel.height / 7));
        int rowWidth = buttonWidth * 2 + buttonGap;
        return new Rectangle(
            panel.x + (panel.width - rowWidth) / 2,
            panel.y + panel.height - buttonHeight - 22,
            buttonWidth,
            buttonHeight
        );
    }

    private void advanceTutorial() {
        if (tutorialStage == TutorialStage.MOVEMENT) {
            tutorialStage = TutorialStage.ACTIONS;
        } else if (tutorialStage == TutorialStage.ACTIONS) {
            tutorialStage = TutorialStage.OBJECTIVE;
        } else {
            state = State.ACTIVE;
            startMatchMusic();
        }
    }

    private void retreatTutorial() {
        if (tutorialStage == TutorialStage.OBJECTIVE) {
            tutorialStage = TutorialStage.ACTIONS;
        } else if (tutorialStage == TutorialStage.ACTIONS) {
            tutorialStage = TutorialStage.MOVEMENT;
        }
    }

    private Rectangle getExitButtonBounds(int width) {
        int buttonWidth = Math.min(154, Math.max(1, width - 32));
        return new Rectangle(width - buttonWidth - 16, 22, buttonWidth, 54);
    }

    private void exit() {
        if (state == State.READY) {
            return;
        }
        state = State.READY;
        clearMovementKeys();
        leaveMatch();
    }

    private void startMatchMusic() {
        if (backgroundMusic != null) {
            backgroundMusic.pause();
        }
        if (matchBackgroundMusic != null) {
            if (musicEnabled) {
                matchBackgroundMusic.playFromBeginning();
            } else {
                matchBackgroundMusic.pause();
            }
        }
    }

    private void leaveMatch() {
        if (matchBackgroundMusic != null) {
            matchBackgroundMusic.pause();
        }
        if (backgroundMusic != null) {
            backgroundMusic.resume();
        }
        exitAction.run();
    }

    private void handleMatchFinished() {
        if (matchFinishedAction != null) {
            matchFinishedAction.run();
        }
    }

    private void clearMovementKeys() {
        keyUp = false;
        keyDown = false;
        keyLeft = false;
        keyRight = false;
        keyShift = false;
    }

    private static BufferedImage[] loadSmashFrames(BufferedImage sheet) {
        int frameCount = SMASH_FRAME_CENTERS.length;
        int sheetWidth = sheet.getWidth();
        int top = (int) Math.round(sheet.getHeight() * 0.34);
        int bottom = (int) Math.round(sheet.getHeight() * 0.76);
        if (sheetWidth == 0 || bottom <= top) {
            throw new IllegalStateException("The smash animation sprite sheet has invalid dimensions.");
        }

        BufferedImage transparentSheet = OpponentIdleSprites.removeConnectedCheckerboard(sheet);
        int frameHeight = bottom - top;
        int[] pixels = transparentSheet.getRGB(
                0, top, sheetWidth, frameHeight, null, 0, sheetWidth);
        int[] componentLabels = new int[pixels.length];
        int[] queue = new int[pixels.length];
        int[] frameCenters = new int[frameCount];
        for (int i = 0; i < frameCount; i++) {
            frameCenters[i] = (int) Math.round(
                    (double) SMASH_FRAME_CENTERS[i] * sheetWidth / SMASH_SHEET_REFERENCE_WIDTH);
        }

        List<SmashFrameComponent> components = new ArrayList<>();
        for (int start = 0; start < pixels.length; start++) {
            if ((pixels[start] >>> 24) == 0 || componentLabels[start] != 0) continue;

            int componentId = components.size() + 1;
            int head = 0;
            int tail = 0;
            int minX = sheetWidth;
            int maxX = -1;
            long totalX = 0;
            int pixelCount = 0;
            queue[tail++] = start;
            componentLabels[start] = componentId;

            while (head < tail) {
                int index = queue[head++];
                int x = index % sheetWidth;
                int y = index / sheetWidth;
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                totalX += x;
                pixelCount++;

                for (int yOffset = -1; yOffset <= 1; yOffset++) {
                    int neighborY = y + yOffset;
                    if (neighborY < 0 || neighborY >= frameHeight) continue;
                    for (int xOffset = -1; xOffset <= 1; xOffset++) {
                        if (xOffset == 0 && yOffset == 0) continue;
                        int neighborX = x + xOffset;
                        if (neighborX < 0 || neighborX >= sheetWidth) continue;
                        int neighbor = neighborY * sheetWidth + neighborX;
                        if ((pixels[neighbor] >>> 24) == 0 || componentLabels[neighbor] != 0) continue;
                        componentLabels[neighbor] = componentId;
                        queue[tail++] = neighbor;
                    }
                }
            }

            int frameIndex = findNearestSmashFrame(totalX / (double) pixelCount, frameCenters);
            components.add(new SmashFrameComponent(frameIndex, minX, maxX));
        }
        if (components.isEmpty()) {
            throw new IllegalStateException("The smash animation sprite sheet contains no visible frames.");
        }

        int maxDistanceFromFrameCenter = 0;
        for (SmashFrameComponent component : components) {
            int centerX = frameCenters[component.frameIndex];
            maxDistanceFromFrameCenter = Math.max(maxDistanceFromFrameCenter,
                    Math.max(centerX - component.minX, component.maxX - centerX));
        }
        int frameWidth = maxDistanceFromFrameCenter * 2 + 9;
        BufferedImage[] frames = new BufferedImage[frameCount];
        for (int i = 0; i < frames.length; i++) {
            frames[i] = new BufferedImage(frameWidth, frameHeight, BufferedImage.TYPE_INT_ARGB);
        }

        for (int index = 0; index < pixels.length; index++) {
            int componentId = componentLabels[index];
            if (componentId == 0) continue;
            int x = index % sheetWidth;
            int frameIndex = components.get(componentId - 1).frameIndex;
            int frameX = frameWidth / 2 + x - frameCenters[frameIndex];
            if (frameX < 0 || frameX >= frameWidth) {
                throw new IllegalStateException("A smash animation frame extends beyond its crop bounds.");
            }
            frames[frameIndex].setRGB(frameX, index / sheetWidth, pixels[index]);
        }
        return frames;
    }

    private static int findNearestSmashFrame(double centerX, int[] frameCenters) {
        int nearestFrame = 0;
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (int i = 0; i < frameCenters.length; i++) {
            double distance = Math.abs(centerX - frameCenters[i]);
            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearestFrame = i;
            }
        }
        return nearestFrame;
    }

    private static final class SmashFrameComponent {
        final int frameIndex;
        final int minX;
        final int maxX;

        SmashFrameComponent(int frameIndex, int minX, int maxX) {
            this.frameIndex = frameIndex;
            this.minX = minX;
            this.maxX = maxX;
        }
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static double distance(double x1, double y1, double x2, double y2) {
        return Math.hypot(x1 - x2, y1 - y2);
    }

    private static double moveToward(double current, double target, double maxStep) {
        double delta = target - current;
        return Math.abs(delta) <= maxStep ? target : current + Math.signum(delta) * maxStep;
    }

    private static BufferedImage requireImage(String name) {
        BufferedImage image = AssetLoader.loadImage(name);
        if (image == null) {
            throw new IllegalStateException("Could not load assets/" + name + ".png");
        }
        return image;
    }

    private static BufferedImage[][][] requirePlayerSprites(BufferedImage[][][] sprites) {
        if (sprites == null || sprites.length < 2) {
            throw new IllegalArgumentException("Idle and walk player animations are required.");
        }
        for (int animation = 0; animation < 2; animation++) {
            if (sprites[animation] == null || sprites[animation].length < 4) {
                throw new IllegalArgumentException("Player animations need four directions.");
            }
            for (int direction = 0; direction < 4; direction++) {
                BufferedImage[] frames = sprites[animation][direction];
                if (frames == null || frames.length == 0) {
                    throw new IllegalArgumentException("Player animation frames cannot be empty.");
                }
                for (BufferedImage frame : frames) {
                    if (frame == null) {
                        throw new IllegalArgumentException("Player animation frames cannot be null.");
                    }
                }
            }
        }
        return sprites;
    }

}
