import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;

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
        SERVE_FAULT("Serve was out or landed in the kitchen."),
        FOOT_FAULT("Serve from behind the baseline on the correct serving side."),
        OUT("Ball landed out."),
        EARLY_VOLLEY("Let the serve and return bounce first."),
        DOUBLE_BOUNCE("Second bounce before the ball was returned."),
        KITCHEN_VOLLEY("Volleying in the kitchen is a fault."),
        KITCHEN_MOMENTUM("Volley momentum carried into the kitchen."),
        NET_TOUCH("Touched the net while the ball was live."),
        NET_HIT("Ball clipped the net.");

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
            "D moves right."
        ),
        ACTIONS(
            "GAME ACTIONS",
            "Left click serves and returns the ball.",
            "Right click smashes after both required bounces."
        ),
        OBJECTIVE(
            "GAME OBJECTIVE",
            "Serve diagonally beyond the kitchen from behind the baseline.",
            "The serve and return must each bounce before volleying.",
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
        ACTIVE
    }

    private static final int DEFAULT_TARGET_SCORE = 11;
    private static final int REQUIRED_BOUNCES = 2;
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
    private static final double BALL_FLIGHT_ARC_DISTANCE_RATIO = 0.11;
    private static final double BALL_FLIGHT_ARC_MIN = 28.0;
    private static final double BALL_FLIGHT_ARC_MAX = 84.0;
    private static final double BALL_IMPACT_FLASH_DURATION = 0.16;
    private static final double PLAYER_BOUNCE_WINDOW = 0.9;
    private static final double OPPONENT_RETURN_DELAY = 0.38;
    private static final double FAULT_PAUSE_DURATION = 1.6;
    private static final double VOLLEY_MOMENTUM_WINDOW = 0.45;
    private static final double NET_HEIGHT_RATIO = 0.012;
    private static final double NORMAL_SHOT_SPEED = 290.0;
    private static final double SMASH_SHOT_SPEED = 460.0;
    private static final double OPPONENT_SHOT_SPEED = 260.0;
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
    private final BufferedImage[] playerServeFrames;
    private final BufferedImage[] opponentServeFrames;
    private final BufferedImage ballIdleSprite;
    private final BufferedImage[] ballFlightFrames;
    private final BufferedImage ballImpactSprite;
    private final BufferedImage[][][] playerSprites;
    private final BufferedImage[] smashFrames;
    private final BufferedImage[] normalHitFrames;
    private final Runnable exitAction;
    private final int targetScore;
    private final Rectangle2D.Double opponentCollisionBounds = new Rectangle2D.Double();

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
    private double ballAnimationTime;
    private double ballHeight;
    private double ballVerticalVelocity;
    private double ballFlightElapsed;
    private double ballFlightDuration;
    private double ballFlightArcHeight;
    private double ballFlightStartHeight;
    private double ballImpactTimer;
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
    private int playerScore;
    private int opponentScore;
    private int rallyBounces;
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

    private static final int NORMAL_HIT_FIRST_FRAME = 1;
    private static final int NORMAL_HIT_FRAME_COUNT = 4;
    private static final int NORMAL_HIT_IMPACT_FRAME = 2;
    private static final int SMASH_IMPACT_FRAME = 7;

    TrainingCourt(BufferedImage[][][] playerSprites, Runnable exitAction) {
        this(playerSprites, exitAction, DEFAULT_TARGET_SCORE);
    }

    TrainingCourt(BufferedImage[][][] playerSprites, Runnable exitAction, int targetScore) {
        if (targetScore < 1) {
            throw new IllegalArgumentException("The match target score must be at least one.");
        }
        this.targetScore = targetScore;
        GameplayOpponentSprites opponentSprites = GameplayOpponentSprites.load();
        this.opponentIdleFrames = opponentSprites.idleFrames;
        this.opponentWalkFrames = opponentSprites.walkFrames;
        this.opponentReadyFrames = opponentSprites.readyFrames;
        this.opponentSwingFrames = opponentSprites.swingFrames;
        this.playerServeFrames = GameplayServeSprites.load("player_serve");
        this.opponentServeFrames = GameplayServeSprites.load("opponent_serve");
        GameplayBallSprites ballSprites = GameplayBallSprites.load();
        this.ballIdleSprite = ballSprites.idleFrame;
        this.ballFlightFrames = ballSprites.flightFrames;
        this.ballImpactSprite = ballSprites.impactFrame;
        this.playerSprites = requirePlayerSprites(playerSprites);
        this.smashFrames = loadSmashFrames(requireImage("smash animation"));
        this.normalHitFrames = new BufferedImage[NORMAL_HIT_FRAME_COUNT];
        System.arraycopy(smashFrames, NORMAL_HIT_FIRST_FRAME, normalHitFrames, 0, normalHitFrames.length);
        if (exitAction == null) {
            throw new IllegalArgumentException("An exit action is required.");
        }
        this.exitAction = exitAction;
    }

    void initialize(String backgroundAssetName, int width, int height) {
        if (backgroundAssetName == null || backgroundAssetName.isBlank()) {
            throw new IllegalArgumentException("A training court background is required.");
        }
        if (!backgroundAssetName.equals(this.backgroundAssetName)) {
            background = requireImage(backgroundAssetName);
            this.backgroundAssetName = backgroundAssetName;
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
        rallyBounces = 0;
        playerDirection = 3;
        walkAnimationTime = 0;
        opponentIdleAnimationTime = 0;
        opponentWalkAnimationTime = 0;
        opponentSwingAnimationTime = 0;
        opponentSwingTimer = 0;
        serveAnimationTime = 0;
        serveAnimationSide = null;
        opponentMoving = false;
        ballAnimationTime = 0;
        ballHeight = 0;
        ballVerticalVelocity = 0;
        ballFlightElapsed = 0;
        ballFlightDuration = 0;
        ballFlightArcHeight = 0;
        ballFlightStartHeight = 0;
        ballImpactTimer = 0;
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
    }

    void update(double dt, int width, int height) {
        if (state != State.ACTIVE || rallyState == RallyState.GAME_OVER) {
            return;
        }

        int courtWidth = Math.max(1, width);
        int courtHeight = Math.max(1, height);
        opponentIdleAnimationTime += dt;
        if (serveAnimationSide != null) {
            serveAnimationTime = Math.min(SERVE_ANIMATION_DURATION, serveAnimationTime + dt);
        }
        if (opponentSwingTimer > 0) {
            opponentSwingAnimationTime += dt;
            opponentSwingTimer = Math.max(0, opponentSwingTimer - dt);
        }
        ballAnimationTime += dt;
        updateBallBounce(dt);
        ballImpactTimer = Math.max(0, ballImpactTimer - dt);
        playerVolleyMomentumTimer = Math.max(0, playerVolleyMomentumTimer - dt);
        opponentVolleyMomentumTimer = Math.max(0, opponentVolleyMomentumTimer - dt);
        statusTimer = Math.max(0, statusTimer - dt);
        updatePlayer(dt, courtWidth, courtHeight);
        if (rallyState == RallyState.WAITING_FOR_SERVE && server == Side.PLAYER) {
            ballX = getPlayerPaddleX(courtHeight);
            ballY = getPlayerPaddleY(courtHeight);
        }
        if (rallyState == RallyState.FAULT_PAUSE || rallyState == RallyState.GAME_OVER) {
            updateRally(dt, courtWidth, courtHeight);
            return;
        }
        updateOpponent(dt, courtWidth, courtHeight);
        updateRally(dt, courtWidth, courtHeight);
        updateShotAnimation(dt);
    }

    void render(Graphics2D graphics, int width, int height) {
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

        if (serveAnimationSide == null) {
            BufferedImage ballSprite = getCurrentBallSprite();
            int ballSpriteHeight = getBallSpriteHeight(height);
            int ballWidth = getSpriteWidth(ballSprite, ballSpriteHeight);
            drawBallShadow(g, ballX, ballY, ballWidth, this.ballHeight);
            if (ballImpactTimer > 0) {
                drawBallImpact(g, ballX, ballY - this.ballHeight, ballWidth, ballImpactTimer);
            }
            g.drawImage(
                ballSprite,
                (int) Math.round(ballX - ballWidth * 0.5),
                (int) Math.round(ballY - this.ballHeight - ballSpriteHeight * 0.5),
                ballWidth,
                ballSpriteHeight,
                null
            );
        }

        if (state == State.TUTORIAL) {
            drawTutorialOverlay(g, width, height);
        } else {
            drawHud(g, width);
            if (rallyState == RallyState.GAME_OVER) {
                drawGameOverOverlay(g, width, height);
            }
        }
        g.dispose();
    }

    void keyPressed(KeyEvent event) {
        int code = event.getKeyCode();
        if (code == KeyEvent.VK_ESCAPE) {
            exit();
            return;
        }
        if (state != State.ACTIVE) {
            return;
        }
        if (code == KeyEvent.VK_W || code == KeyEvent.VK_UP) keyUp = true;
        if (code == KeyEvent.VK_S || code == KeyEvent.VK_DOWN) keyDown = true;
        if (code == KeyEvent.VK_A || code == KeyEvent.VK_LEFT) keyLeft = true;
        if (code == KeyEvent.VK_D || code == KeyEvent.VK_RIGHT) keyRight = true;
        if (code == KeyEvent.VK_SHIFT) keyShift = true;
    }

    void keyReleased(KeyEvent event) {
        int code = event.getKeyCode();
        if (code == KeyEvent.VK_W || code == KeyEvent.VK_UP) keyUp = false;
        if (code == KeyEvent.VK_S || code == KeyEvent.VK_DOWN) keyDown = false;
        if (code == KeyEvent.VK_A || code == KeyEvent.VK_LEFT) keyLeft = false;
        if (code == KeyEvent.VK_D || code == KeyEvent.VK_RIGHT) keyRight = false;
        if (code == KeyEvent.VK_SHIFT) keyShift = false;
    }

    void mousePressed(int x, int y, int button, int width, int height) {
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
        if (rallyState == RallyState.GAME_OVER) {
            if (button == MouseEvent.BUTTON1) {
                exit();
            }
            return;
        }
        if (button == MouseEvent.BUTTON1 && getExitButtonBounds(width).contains(x, y)) {
            exit();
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
        clampPlayerToCourt(width, height);
        walkAnimationTime += dt * (keyShift ? 1.5 : 1.0);
        checkPlayerContactFaults(width, height);
    }

    private void updateOpponent(double dt, int width, int height) {
        if (rallyState == RallyState.WAITING_FOR_SERVE || rallyState == RallyState.FAULT_PAUSE) {
            opponentMoving = false;
            return;
        }
        if (isBounceWaitState()) {
            opponentMoving = false;
            return;
        }
        double desiredX = width * 0.73;
        double desiredY = height * 0.78;
        if (ballTarget == BallTarget.OPPONENT) {
            desiredX = ballX + ballVelocityX * 0.10;
            desiredY = ballY + ballVelocityY * 0.10 + getOpponentSpriteHeight(height) * 0.52;
        }
        double opponentHalfWidth = getOpponentSpriteWidth(height) * 0.5;
        desiredX = clamp(desiredX, width * NET_LINE + opponentHalfWidth, width * 0.88);
        desiredY = clamp(desiredY, height * 0.63, height * 0.85);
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
            rallyStateTimer -= dt;
            if ((rallyState == RallyState.RECEIVER_BOUNCE_WAIT && server == Side.PLAYER)
                    || (rallyState == RallyState.SERVER_BOUNCE_WAIT && server == Side.OPPONENT)
                    || rallyState == RallyState.OPPONENT_BOUNCE_WAIT) {
                if (rallyStateTimer <= 0) {
                    returnOpponentBall(width, height);
                }
            } else if (activeShot != Shot.NONE
                    && shotAnimationTime >= getShotImpactTime(activeShot)) {
                connectPlayerShot(width, height);
            } else if (rallyStateTimer <= 0) {
                registerFault(Side.PLAYER, FaultReason.DOUBLE_BOUNCE);
            }
            return;
        }

        if (ballTarget == null) {
            return;
        }

        double targetX;
        double targetY;
        if (rallyState == RallyState.SERVE_FLIGHT) {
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
            || rallyState == RallyState.RECEIVER_RETURN_FLIGHT;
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
        if (ballTarget == BallTarget.PLAYER
                && rallyBounces < REQUIRED_BOUNCES
                && activeShot != Shot.NONE
                && shotAnimationTime >= getShotImpactTime(activeShot)
                && targetDistance <= PLAYER_CONTACT_RADIUS) {
            registerFault(Side.PLAYER, FaultReason.EARLY_VOLLEY);
            return;
        }

        if (rallyState == RallyState.SERVE_FLIGHT
                && targetDistance <= BALL_LANDING_RADIUS) {
            ballX = targetX;
            ballY = targetY;
            handleBallLanding(ballTarget == BallTarget.PLAYER ? Side.PLAYER : Side.OPPONENT, width, height);
        } else if (rallyState == RallyState.RECEIVER_RETURN_FLIGHT
                && targetDistance <= BALL_LANDING_RADIUS) {
            ballX = targetX;
            ballY = targetY;
            handleBallLanding(ballTarget == BallTarget.PLAYER ? Side.PLAYER : Side.OPPONENT, width, height);
        } else if (rallyState == RallyState.OPEN_RALLY
                && ballTarget == BallTarget.PLAYER
                && activeShot != Shot.NONE
                && shotAnimationTime >= getShotImpactTime(activeShot)
                && targetDistance <= PLAYER_CONTACT_RADIUS) {
            if (isPlayerInKitchen(width)) {
                registerFault(Side.PLAYER, FaultReason.KITCHEN_VOLLEY);
            } else {
                playerVolleyMomentumTimer = VOLLEY_MOMENTUM_WINDOW;
                connectPlayerShot(width, height);
            }
        } else if (rallyState == RallyState.OPEN_RALLY
                && ballTarget == BallTarget.PLAYER
                && targetDistance <= BALL_LANDING_RADIUS) {
            handleBallLanding(Side.PLAYER, width, height);
        } else if (rallyState == RallyState.OPEN_RALLY
                && ballTarget == BallTarget.OPPONENT
                && targetDistance <= PLAYER_CONTACT_RADIUS) {
            if (isOpponentInKitchen(width)) {
                registerFault(Side.OPPONENT, FaultReason.KITCHEN_VOLLEY);
            } else {
                opponentVolleyMomentumTimer = VOLLEY_MOMENTUM_WINDOW;
                returnOpponentBall(width, height);
            }
        }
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

        boolean playerMaySwing = isPlayerBounceWaitState()
            || (rallyState == RallyState.OPEN_RALLY && ballTarget == BallTarget.PLAYER)
            || (ballTarget == BallTarget.PLAYER
                && (rallyState == RallyState.SERVE_FLIGHT
                    || rallyState == RallyState.RECEIVER_RETURN_FLIGHT));
        if (!playerMaySwing) {
            return;
        }
        activeShot = shot;
        shotConnected = false;
        shotAnimationTime = 0;
        shotAnimationDuration = shot == Shot.SMASH ? 0.9 : 0.42;
        statusMessage = shot == Shot.SMASH ? "POWER SMASH!" : "PADDLE HIT";
        statusTimer = 0.9;
    }

    private void connectPlayerShot(int width, int height) {
        boolean volley = ballTarget == BallTarget.PLAYER;
        if (volley && rallyBounces < REQUIRED_BOUNCES) {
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
        ballImpactTimer = BALL_IMPACT_FLASH_DURATION;
        if (rallyState == RallyState.RECEIVER_BOUNCE_WAIT) {
            rallyState = RallyState.RECEIVER_RETURN_FLIGHT;
        } else {
            rallyState = RallyState.OPEN_RALLY;
        }
        boolean poweredShot = activeShot == Shot.SMASH;
        aimBallAt(
            getOpponentPaddleX(height),
            getOpponentPaddleY(height),
            poweredShot ? SMASH_SHOT_SPEED : NORMAL_SHOT_SPEED
        );
        statusMessage = poweredShot ? "SMASH!" : "NICE HIT!";
        statusTimer = 1.0;
    }

    private void returnOpponentBall(int width, int height) {
        boolean fromReceiverBounce = rallyState == RallyState.RECEIVER_BOUNCE_WAIT;
        boolean fromOpenRallyVolley = rallyState == RallyState.OPEN_RALLY;
        if (fromOpenRallyVolley && isOpponentInKitchen(width)) {
            registerFault(Side.OPPONENT, FaultReason.KITCHEN_VOLLEY);
            return;
        }
        if (fromOpenRallyVolley) {
            opponentVolleyMomentumTimer = VOLLEY_MOMENTUM_WINDOW;
        }

        ballTarget = BallTarget.PLAYER;
        rallyState = fromReceiverBounce ? RallyState.RECEIVER_RETURN_FLIGHT : RallyState.OPEN_RALLY;
        lastHitter = Side.OPPONENT;
        opponentSwingAnimationTime = 0;
        opponentSwingTimer = OPPONENT_SWING_DURATION;
        ballImpactTimer = BALL_IMPACT_FLASH_DURATION;
        aimBallAt(getPlayerPaddleX(height), getPlayerPaddleY(height), OPPONENT_SHOT_SPEED);
    }

    private void startServe(Side servingSide, int width, int height) {
        if (servingSide != server) {
            return;
        }
        if (!isServerBehindBaselineAndOnCorrectSide(servingSide, width, height)) {
            registerFault(servingSide, FaultReason.FOOT_FAULT);
            return;
        }

        rallyBounces = 0;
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
        ballImpactTimer = BALL_IMPACT_FLASH_DURATION;
        aimBallAt(serveTargetX, serveTargetY, OPPONENT_SHOT_SPEED);
        statusMessage = servingSide == Side.PLAYER ? "UNDERHAND SERVE" : "OPPONENT SERVES";
        statusTimer = 1.0;
    }

    private void beginServeAnimation(Side servingSide) {
        serveAnimationSide = servingSide;
        serveAnimationTime = 0;
        rallyStateTimer = 0;
        ballImpactTimer = 0;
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
        ballImpactTimer = BALL_IMPACT_FLASH_DURATION;
        rallyBounces++;
        if (rallyState == RallyState.SERVE_FLIGHT) {
            rallyState = RallyState.RECEIVER_BOUNCE_WAIT;
            rallyStateTimer = getReceiverSide() == Side.PLAYER
                ? PLAYER_BOUNCE_WINDOW : OPPONENT_RETURN_DELAY;
            statusMessage = "SERVE BOUNCE 1/2";
        } else if (rallyState == RallyState.RECEIVER_RETURN_FLIGHT) {
            rallyState = RallyState.SERVER_BOUNCE_WAIT;
            rallyStateTimer = server == Side.PLAYER
                ? PLAYER_BOUNCE_WINDOW : OPPONENT_RETURN_DELAY;
            statusMessage = "RETURN BOUNCE 2/2";
        } else if (landingSide == Side.PLAYER) {
            rallyState = RallyState.PLAYER_BOUNCE_WAIT;
            rallyStateTimer = PLAYER_BOUNCE_WINDOW;
            statusMessage = rallyBounces < REQUIRED_BOUNCES
                ? "LET THE RETURN BOUNCE"
                : "BALL BOUNCED — HIT NOW";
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
        rallyBounces = 0;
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
        boolean sideOut = faultingSide == server;
        if (sideOut) {
            server = getOtherSide(server);
            statusMessage = "FAULT: " + reason.message + " SERVICE TO " + getSideName(server) + ".";
        } else {
            if (server == Side.PLAYER) {
                playerScore++;
            } else {
                opponentScore++;
            }
            statusMessage = "FAULT: " + reason.message + " POINT TO " + getSideName(server) + ".";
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
        ballImpactTimer = reason == FaultReason.NET_HIT ? BALL_IMPACT_FLASH_DURATION : 0;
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
        return getScore(server) % 2 == 0 ? "RIGHT" : "LEFT";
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

    private int getBallSpriteHeight(int height) {
        return Math.max(18, Math.min(34, (int) Math.round(height * 0.04)));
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
            int frame = Math.min(
                opponentSwingFrames.length - 1,
                (int) (opponentSwingAnimationTime / (OPPONENT_SWING_DURATION / opponentSwingFrames.length))
            );
            return opponentSwingFrames[frame];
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

    private BufferedImage getCurrentBallSprite() {
        if (ballTarget == null && ballVerticalVelocity == 0) {
            return ballIdleSprite;
        }
        int frame = (int) (ballAnimationTime / 0.08) % ballFlightFrames.length;
        return ballFlightFrames[frame];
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

    private void drawBallShadow(Graphics2D g, double x, double y, int ballWidth, double elevation) {
        double shadowScale = clamp(0.35 + elevation / 180.0, 0.35, 1.0);
        int alpha = (int) Math.round(100 * shadowScale);
        int shadowWidth = Math.max(8, (int) Math.round(ballWidth * 0.9 * shadowScale));
        int shadowHeight = Math.max(4, (int) Math.round(ballWidth * 0.26 * shadowScale));
        g.setColor(new Color(15, 23, 42, alpha));
        g.fillOval(
            (int) Math.round(x - shadowWidth * 0.5),
            (int) Math.round(y - shadowHeight * 0.5),
            shadowWidth,
            shadowHeight
        );
    }

    private void drawBallImpact(Graphics2D g, double x, double y, int ballWidth, double timer) {
        double progress = clamp(timer / BALL_IMPACT_FLASH_DURATION, 0, 1);
        int impactHeight = Math.max(1, (int) Math.round(ballWidth * (1.6 + (1.0 - progress) * 1.2)));
        int impactWidth = Math.max(1, (int) Math.round(
            impactHeight * (double) ballImpactSprite.getWidth() / ballImpactSprite.getHeight()
        ));
        Composite originalComposite = g.getComposite();
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) progress));
        g.drawImage(
            ballImpactSprite,
            (int) Math.round(x - impactWidth * 0.5),
            (int) Math.round(y - impactHeight * 0.5),
            impactWidth,
            impactHeight,
            null
        );
        g.setComposite(originalComposite);
    }

    private void drawHud(Graphics2D g, int width) {
        int panelWidth = Math.min(450, Math.max(300, width - 24));
        int panelHeight = 190;
        g.setColor(new Color(15, 23, 42, 225));
        g.fillRoundRect(18, 18, panelWidth, panelHeight, 14, 14);
        g.setColor(new Color(56, 189, 248));
        g.setStroke(new BasicStroke(2f));
        g.drawRoundRect(18, 18, panelWidth, panelHeight, 14, 14);
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 16));
        g.drawString("SINGLES  •  TO " + targetScore, 34, 41);
        g.setFont(new Font("SansSerif", Font.BOLD, 18));
        g.drawString("YOU  " + playerScore + "  -  " + opponentScore + "  OPP", 34, 65);
        g.setColor(new Color(203, 213, 225));
        g.setFont(new Font("SansSerif", Font.PLAIN, 12));
        g.drawString("SERVER: " + getSideName(server) + "   SERVING: " + getServingSideName(), 34, 86);
        g.drawString("BOUNCES: " + Math.min(rallyBounces, REQUIRED_BOUNCES) + "/" + REQUIRED_BOUNCES
            + "   " + getRallyStateLabel(), 34, 106);
        g.drawString("WASD / Arrows: Move   Shift: Jog", 34, 124);
        g.drawString("Left Click: Serve / Hit   Right Click: Smash", 34, 141);
        if (statusTimer > 0 || rallyState == RallyState.FAULT_PAUSE) {
            g.setColor(new Color(253, 224, 71));
            g.setFont(new Font("SansSerif", Font.BOLD, 12));
            FontMetrics feedbackMetrics = g.getFontMetrics();
            int maxFeedbackWidth = panelWidth - 32;
            StringBuilder line = new StringBuilder();
            int feedbackY = 160;
            for (String word : statusMessage.split("\\s+")) {
                String candidate = line.length() == 0 ? word : line + " " + word;
                if (line.length() > 0 && feedbackMetrics.stringWidth(candidate) > maxFeedbackWidth) {
                    g.drawString(line.toString(), 34, feedbackY);
                    feedbackY += feedbackMetrics.getHeight();
                    line.setLength(0);
                }
                if (line.length() > 0) {
                    line.append(' ');
                }
                line.append(word);
            }
            if (line.length() > 0 && feedbackY <= 188) {
                g.drawString(line.toString(), 34, feedbackY);
            }
        }

        Rectangle exitButton = getExitButtonBounds(width);
        g.setColor(new Color(15, 23, 42, 230));
        g.fillRoundRect(exitButton.x, exitButton.y, exitButton.width, exitButton.height, 12, 12);
        g.setColor(new Color(250, 204, 21));
        g.drawRoundRect(exitButton.x, exitButton.y, exitButton.width, exitButton.height, 12, 12);
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 14));
        FontMetrics metrics = g.getFontMetrics();
        String label = "BACK TO TOWN";
        g.drawString(label, exitButton.x + (exitButton.width - metrics.stringWidth(label)) / 2,
            exitButton.y + (exitButton.height + metrics.getAscent() - metrics.getDescent()) / 2);
        g.dispose();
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

        g.setColor(new Color(56, 189, 248));
        g.fillRect(panel.x - 4, panel.y - 4, panel.width + 8, panel.height + 8);
        g.setColor(new Color(10, 32, 65, 250));
        g.fillRect(panel.x, panel.y, panel.width, panel.height);
        g.setColor(new Color(250, 204, 21));
        g.fillRect(panel.x + 18, panel.y + 18, Math.max(1, panel.width - 36), 4);

        int stageScale = panel.width >= 640 ? 3 : 2;
        PickleBallHomeScreen.PixelFont.drawCentered(
            g, tutorialStage.title, panel.x + panel.width / 2, panel.y + 66,
            stageScale, 1, Color.WHITE);

        int fontSize = Math.max(14, Math.min(24, panel.width / 32));
        g.setFont(new Font("Monospaced", Font.BOLD, fontSize));
        g.setColor(new Color(226, 232, 240));
        FontMetrics metrics = g.getFontMetrics();
        int textY = panel.y + 104;
        int maxTextWidth = panel.width - 56;
        if (tutorialStage != TutorialStage.OBJECTIVE) {
            int lineCount = 0;
            for (String instruction : tutorialStage.instructions) {
                lineCount += getWrappedLineCount(instruction, maxTextWidth, metrics);
            }
            int lineAdvance = metrics.getHeight() + 4;
            int blockHeight = metrics.getAscent() + metrics.getDescent()
                + Math.max(0, lineCount - 1) * lineAdvance
                + Math.max(0, tutorialStage.instructions.length - 1) * 8;
            int instructionAreaTop = panel.y + 110;
            int instructionAreaBottom = okayButton.y - 20;
            int instructionAreaHeight = Math.max(0, instructionAreaBottom - instructionAreaTop);
            textY = instructionAreaTop
                + Math.max(0, (instructionAreaHeight - blockHeight) / 2)
                + metrics.getAscent();
        }
        for (String instruction : tutorialStage.instructions) {
            textY = drawWrappedCenteredText(
                g, instruction, panel.x + panel.width / 2, textY, maxTextWidth, metrics);
            textY += 8;
        }

        if (backButton != null) {
            drawTutorialButton(g, backButton, "BACK");
        }
        drawTutorialButton(g, okayButton, tutorialStage == TutorialStage.OBJECTIVE ? "OKAY" : "NEXT");
        String pageIndicator = (tutorialStage.ordinal() + 1) + " OF 3";
        int indicatorWidth = PickleBallHomeScreen.PixelFont.getWidth(pageIndicator, 1, 1);
        PickleBallHomeScreen.PixelFont.draw(
            g, pageIndicator, panel.x + panel.width - indicatorWidth - 16,
            panel.y + panel.height - 18, 1, 1, new Color(250, 204, 21));
    }

    private int getWrappedLineCount(String text, int maxWidth, FontMetrics metrics) {
        int lineCount = 0;
        StringBuilder line = new StringBuilder();
        for (String word : text.split("\\s+")) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (line.length() > 0 && metrics.stringWidth(candidate) > maxWidth) {
                lineCount++;
                line.setLength(0);
            }
            if (line.length() > 0) {
                line.append(' ');
            }
            line.append(word);
        }
        if (line.length() > 0) {
            lineCount++;
        }
        return lineCount;
    }

    private void drawTutorialButton(Graphics2D g, Rectangle button, String label) {
        g.setColor(new Color(250, 204, 21));
        g.fillRect(button.x - 3, button.y - 3, button.width + 6, button.height + 6);
        g.setColor(new Color(14, 165, 233));
        g.fillRect(button.x, button.y, button.width, button.height);
        PickleBallHomeScreen.PixelFont.drawCentered(
            g, label, button.x + button.width / 2,
            button.y + (button.height - 21) / 2, 3, 1, Color.WHITE);
    }

    private int drawWrappedCenteredText(
            Graphics2D g, String text, int centerX, int baseline, int maxWidth, FontMetrics metrics) {
        StringBuilder line = new StringBuilder();
        for (String word : text.split("\\s+")) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (line.length() > 0 && metrics.stringWidth(candidate) > maxWidth) {
                g.drawString(line.toString(), centerX - metrics.stringWidth(line.toString()) / 2, baseline);
                baseline += metrics.getHeight() + 4;
                line.setLength(0);
            }
            if (line.length() > 0) {
                line.append(' ');
            }
            line.append(word);
        }
        if (line.length() > 0) {
            g.drawString(line.toString(), centerX - metrics.stringWidth(line.toString()) / 2, baseline);
            baseline += metrics.getHeight() + 4;
        }
        return baseline;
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
        return new Rectangle(Math.max(12, width - 190), 24, 168, 42);
    }

    private void exit() {
        if (state == State.READY) {
            return;
        }
        state = State.READY;
        clearMovementKeys();
        exitAction.run();
    }

    private void clearMovementKeys() {
        keyUp = false;
        keyDown = false;
        keyLeft = false;
        keyRight = false;
        keyShift = false;
    }

    private static BufferedImage[] loadSmashFrames(BufferedImage sheet) {
        int frameCount = 8;
        int sheetWidth = sheet.getWidth();
        int frameWidth = (sheetWidth + frameCount - 1) / frameCount;
        int top = (int) Math.round(sheet.getHeight() * 0.34);
        int bottom = (int) Math.round(sheet.getHeight() * 0.76);
        if (frameWidth == 0 || bottom <= top) {
            throw new IllegalStateException("The smash animation sprite sheet has invalid dimensions.");
        }

        BufferedImage[] frames = new BufferedImage[frameCount];
        for (int column = 0; column < frames.length; column++) {
            int left = (int) Math.round((double) column * sheetWidth / frameCount);
            int right = (int) Math.round((double) (column + 1) * sheetWidth / frameCount);
            int cellWidth = right - left;
            if (cellWidth <= 0) {
                throw new IllegalStateException("The smash animation sprite sheet has invalid frame boundaries.");
            }

            BufferedImage cell = sheet.getSubimage(left, top, cellWidth, bottom - top);
            BufferedImage cleanedCell = OpponentIdleSprites.removeConnectedCheckerboard(cell);
            BufferedImage frame = new BufferedImage(frameWidth, bottom - top, BufferedImage.TYPE_INT_ARGB);
            frame.getRaster().setRect((frameWidth - cellWidth) / 2, 0, cleanedCell.getRaster());
            frames[column] = frame;
        }
        return frames;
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
