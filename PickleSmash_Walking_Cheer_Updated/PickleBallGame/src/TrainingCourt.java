import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;

final class TrainingCourt {
    private enum BallTarget {
        PLAYER,
        OPPONENT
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
            "Left Mouse Click hits the ball.",
            "Right Mouse Click performs a powerful smash."
        ),
        OBJECTIVE(
            "GAME OBJECTIVE",
            "Hit the ball over the net and into your opponent's court.",
            "Score points by making your opponent miss.",
            "Use your movement and smash skills to win the match."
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

    private static final double PLAYER_LEFT_BOUND = 0.06;
    private static final double PLAYER_RIGHT_BOUND = 0.47;
    private static final double PLAYER_TOP_BOUND = 0.63;
    private static final double PLAYER_BOTTOM_BOUND = 0.85;
    private static final double NORMAL_SHOT_SPEED = 290.0;
    private static final double SMASH_SHOT_SPEED = 460.0;
    private static final double OPPONENT_SHOT_SPEED = 260.0;
    private static final double PLAYER_CONTACT_RADIUS = 38.0;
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
    private final BufferedImage[][][] playerSprites;
    private final BufferedImage[] smashFrames;
    private final BufferedImage[] normalHitFrames;
    private final Runnable exitAction;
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
    private double opponentX;
    private double opponentY;
    private double ballX;
    private double ballY;
    private double ballVelocityX;
    private double ballVelocityY;
    private double nextServeTimer;
    private double shotAnimationTime;
    private double shotAnimationDuration;
    private double statusTimer;
    private String statusMessage = "";
    private BallTarget ballTarget;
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

    TrainingCourt(BufferedImage[][][] playerSprites, Runnable exitAction) {
        GameplayOpponentSprites opponentSprites = GameplayOpponentSprites.load();
        this.opponentIdleFrames = opponentSprites.idleFrames;
        this.opponentWalkFrames = opponentSprites.walkFrames;
        this.opponentReadyFrames = opponentSprites.readyFrames;
        this.opponentSwingFrames = opponentSprites.swingFrames;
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
        playerDirection = 3;
        walkAnimationTime = 0;
        opponentIdleAnimationTime = 0;
        opponentWalkAnimationTime = 0;
        opponentSwingAnimationTime = 0;
        opponentSwingTimer = 0;
        opponentMoving = false;
        nextServeTimer = 0;
        statusTimer = 0;
        activeShot = Shot.NONE;
        shotConnected = false;
        moving = false;
        clearMovementKeys();
        updateOpponentBounds();
        tutorialStage = TutorialStage.MOVEMENT;
        serveToPlayer(courtWidth, courtHeight);
        state = State.TUTORIAL;
    }

    void update(double dt, int width, int height) {
        if (state != State.ACTIVE) {
            return;
        }

        int courtWidth = Math.max(1, width);
        int courtHeight = Math.max(1, height);
        opponentIdleAnimationTime += dt;
        if (opponentSwingTimer > 0) {
            opponentSwingAnimationTime += dt;
            opponentSwingTimer = Math.max(0, opponentSwingTimer - dt);
        }
        statusTimer = Math.max(0, statusTimer - dt);
        updatePlayer(dt, courtWidth, courtHeight);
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
        int playerWidth = getPlayerSpriteWidth(playerHeight);
        BufferedImage playerSprite = getCurrentPlayerSprite();
        drawShadow(g, playerX, playerY, playerWidth);
        if (activeShot == Shot.NONE) {
            drawCharacter(g, playerSprite, playerX, playerY, playerWidth, playerHeight, false);
        } else {
            int shotHeight = (int) Math.round(playerHeight * SHOT_SPRITE_SCALE);
            int shotWidth = (int) Math.round(playerWidth * SHOT_SPRITE_SCALE);
            double shotBottom = playerY + shotHeight * SHOT_FRAME_BOTTOM_PADDING;
            drawCharacter(g, playerSprite, playerX, shotBottom, shotWidth, shotHeight, false);
        }

        BufferedImage opponentSprite = getCurrentOpponentSprite();
        int opponentHeight = getOpponentSpriteHeight(height);
        int opponentWidth = Math.max(1, (int) Math.round(
            opponentHeight * (double) opponentSprite.getWidth() / opponentSprite.getHeight()
        ));
        drawShadow(g, opponentX, opponentY, opponentWidth);
        drawCharacter(g, opponentSprite, opponentX, opponentY, opponentWidth, opponentHeight, false);

        if (state == State.TUTORIAL) {
            drawTutorialOverlay(g, width, height);
        } else {
            drawHud(g, width, height);
            if (state == State.PAUSED) {
                drawPauseMenu(g, width, height);
            }
        }
        g.dispose();
    }

    void keyPressed(KeyEvent event) {
        int code = event.getKeyCode();
        if (code == KeyEvent.VK_ESCAPE) {
            if (state == State.ACTIVE) {
                state = State.PAUSED;
                hoveredPauseMenuOption = -1;
                clearMovementKeys();
            } else if (state == State.PAUSED) {
                state = State.ACTIVE;
                hoveredPauseMenuOption = -1;
            } else {
                exit();
            }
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
        if (state == State.PAUSED) {
            if (button == MouseEvent.BUTTON1) {
                handlePauseMenuClick(x, y, width, height);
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
            startShot(Shot.HIT);
        } else if (button == MouseEvent.BUTTON3) {
            startShot(Shot.SMASH);
        }
    }

    private void updatePlayer(double dt, int width, int height) {
        clampPlayerToCourt(width, height);
        double moveX = (keyRight ? 1 : 0) - (keyLeft ? 1 : 0);
        double moveY = (keyDown ? 1 : 0) - (keyUp ? 1 : 0);
        moving = moveX != 0 || moveY != 0;
        if (!moving) {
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
    }

    private void updateOpponent(double dt, int width, int height) {
        double desiredX = width * 0.73;
        double desiredY = height * 0.78;
        if (ballTarget == BallTarget.OPPONENT) {
            desiredX = ballX + ballVelocityX * 0.10;
            desiredY = ballY + ballVelocityY * 0.10 + getOpponentSpriteHeight(height) * 0.52;
        }
        desiredX = clamp(desiredX, width * 0.56, width * 0.88);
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
    }

    private void updateRally(double dt, int width, int height) {
        if (ballTarget == null) {
            nextServeTimer -= dt;
            if (nextServeTimer <= 0) {
                serveToPlayer(width, height);
            }
            return;
        }

        double targetX = ballTarget == BallTarget.PLAYER
            ? getPlayerPaddleX(height)
            : getOpponentPaddleX(height);
        double targetY = ballTarget == BallTarget.PLAYER
            ? getPlayerPaddleY(height)
            : getOpponentPaddleY(height);
        steerBallToward(targetX, targetY, dt);
        ballX += ballVelocityX * dt;
        ballY += ballVelocityY * dt;

        if (ballTarget == BallTarget.OPPONENT
                && distance(ballX, ballY, targetX, targetY) <= PLAYER_CONTACT_RADIUS) {
            returnBallToPlayer(width, height);
        } else if (ballTarget == BallTarget.PLAYER
                && activeShot != Shot.NONE
                && shotAnimationTime >= getShotImpactTime(activeShot)
                && distance(ballX, ballY, targetX, targetY) <= PLAYER_CONTACT_RADIUS) {
            connectPlayerShot(height);
        }

        if (ballX < width * 0.06 || ballX > width * 0.94
                || ballY < height * 0.54 || ballY > height * 0.90) {
            endRally();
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

    private void startShot(Shot shot) {
        if (state != State.ACTIVE || shotConnected) {
            return;
        }
        activeShot = shot;
        shotConnected = false;
        shotAnimationTime = 0;
        shotAnimationDuration = shot == Shot.SMASH ? 0.9 : 0.42;
        statusMessage = shot == Shot.SMASH ? "POWER SMASH!" : "PADDLE HIT";
        statusTimer = 0.9;
    }

    private void connectPlayerShot(int height) {
        shotConnected = true;
        shotAnimationTime = getShotImpactTime(activeShot);
        ballTarget = BallTarget.OPPONENT;
        boolean poweredShot = activeShot == Shot.SMASH;
        aimBallAt(
            getOpponentPaddleX(height),
            getOpponentPaddleY(height),
            poweredShot ? SMASH_SHOT_SPEED : NORMAL_SHOT_SPEED
        );
        statusMessage = poweredShot ? "SMASH!" : "NICE HIT!";
        statusTimer = 1.0;
    }

    private void returnBallToPlayer(int width, int height) {
        ballTarget = BallTarget.PLAYER;
        opponentSwingAnimationTime = 0;
        opponentSwingTimer = OPPONENT_SWING_DURATION;
        aimBallAt(getPlayerPaddleX(height), getPlayerPaddleY(height), OPPONENT_SHOT_SPEED);
    }

    private void serveToPlayer(int width, int height) {
        ballX = getOpponentPaddleX(height);
        ballY = getOpponentPaddleY(height);
        ballTarget = BallTarget.PLAYER;
        aimBallAt(getPlayerPaddleX(height), getPlayerPaddleY(height), OPPONENT_SHOT_SPEED);
    }

    private void endRally() {
        ballTarget = null;
        nextServeTimer = 0.75;
        activeShot = Shot.NONE;
        shotConnected = false;
        statusMessage = "NEXT BALL";
        statusTimer = 0.7;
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
        ballVelocityX = dx / distance * speed;
        ballVelocityY = dy / distance * speed;
    }

    private BufferedImage getCurrentPlayerSprite() {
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

    private int getOpponentSpriteHeight(int height) {
        return Math.max(72, Math.min(132, (int) Math.round(height * 0.18)));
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
        Rectangle header = new Rectangle(24, 22, 252, 60);
        drawHudPanel(g, header);
        g.setColor(PickleBallHomeScreen.Palette.RIVAL_CYAN);
        g.fillRect(header.x + 8, header.y + 8, 4, header.height - 16);
        PickleBallHomeScreen.PixelFont.draw(
                g, "PICKLE SMASH", header.x + 22, header.y + 12, 2, 1,
                PickleBallHomeScreen.Palette.BALL_YELLOW);
        PickleBallHomeScreen.PixelFont.draw(
                g, "COURT MATCH / LIVE PLAY", header.x + 22, header.y + 39, 1, 1,
                PickleBallHomeScreen.Palette.TEXT_MUTED);

        Rectangle exitButton = getExitButtonBounds(width);
        drawHudPanel(g, exitButton);
        PickleBallHomeScreen.PixelFont.drawCentered(
                g, "MENU", exitButton.x + exitButton.width / 2, exitButton.y + 10, 2, 1,
                PickleBallHomeScreen.Palette.BALL_YELLOW);
        PickleBallHomeScreen.PixelFont.drawCentered(
                g, "ESC / PAUSE", exitButton.x + exitButton.width / 2, exitButton.y + 35, 1, 1,
                PickleBallHomeScreen.Palette.TEXT_MUTED);

        String rallyStatus = statusTimer > 0 ? statusMessage : "RALLY IN PLAY";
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
                case 2 -> musicEnabled = !musicEnabled;
                case 3 -> exit();
                default -> throw new IllegalStateException("Unknown match-menu option: " + i);
            }
            return;
        }
    }

    private void restartMatch(int width, int height) {
        initialize(backgroundAssetName, width, height);
        state = State.ACTIVE;
        hoveredPauseMenuOption = -1;
        statusMessage = "MATCH RESTARTED";
        statusTimer = 1.2;
    }

    boolean mouseMoved(int x, int y) {
        if (state != State.PAUSED) {
            return false;
        }
        int nextHoveredOption = -1;
        for (int i = 0; i < pauseMenuButtons.length; i++) {
            Rectangle button = pauseMenuButtons[i];
            if (button != null && button.contains(x, y)) {
                nextHoveredOption = i;
                break;
            }
        }
        hoveredPauseMenuOption = nextHoveredOption;
        return nextHoveredOption >= 0;
    }

    private void drawHudPanel(Graphics2D g, Rectangle bounds) {
        g.setColor(PickleBallHomeScreen.Palette.BTN_OUTLINE);
        g.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
        g.setColor(PickleBallHomeScreen.Palette.MODAL_BG);
        g.fillRect(bounds.x + 2, bounds.y + 2, bounds.width - 4, bounds.height - 4);
        g.setColor(PickleBallHomeScreen.Palette.GOLD_TRIM);
        g.drawRect(bounds.x + 2, bounds.y + 2, bounds.width - 5, bounds.height - 5);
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
