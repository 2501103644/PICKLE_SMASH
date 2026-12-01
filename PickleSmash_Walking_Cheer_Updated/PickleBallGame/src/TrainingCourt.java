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

final class TrainingCourt {
<<<<<<< HEAD
=======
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

>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
    private enum Shot {
        NONE,
        HIT,
        SMASH
    }

    private enum State {
        READY,
<<<<<<< HEAD
=======
        TUTORIAL,
>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
        ACTIVE
    }

    private static final double PLAYER_LEFT_BOUND = 0.06;
    private static final double PLAYER_RIGHT_BOUND = 0.47;
    private static final double PLAYER_TOP_BOUND = 0.63;
    private static final double PLAYER_BOTTOM_BOUND = 0.85;
<<<<<<< HEAD
    private static final double[] OPPONENT_IDLE_FRAME_DURATIONS = {0.62, 0.62, 0.62, 0.62, 0.62, 0.62, 0.8, 1.15};
    private static final int SMASH_FRAME_COUNT = 8;
    private static final int[][] CHARACTER_BANDS = {
        {74, 332},
        {390, 660},
        {746, 1002}
    };

    private final BufferedImage background;
    private final BufferedImage[] opponentIdleFrames;
    private final BufferedImage[][] characterFrames;
=======
    private static final double NORMAL_SHOT_SPEED = 290.0;
    private static final double SMASH_SHOT_SPEED = 460.0;
    private static final double OPPONENT_SHOT_SPEED = 260.0;
    private static final double PLAYER_CONTACT_RADIUS = 38.0;
    private static final double[] OPPONENT_IDLE_FRAME_DURATIONS = {0.62, 0.62, 0.62, 0.62, 0.62, 0.62, 0.8, 1.15};
    private static final int TUTORIAL_PANEL_MAX_WIDTH = 780;
    private static final int TUTORIAL_PANEL_MAX_HEIGHT = 420;

    private BufferedImage background;
    private String backgroundAssetName;
    private final BufferedImage[] opponentIdleFrames;
    private final BufferedImage[][][] playerSprites;
>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
    private final BufferedImage[] smashFrames;
    private final BufferedImage[] normalHitFrames;
    private final Runnable exitAction;
    private final Rectangle2D.Double opponentCollisionBounds = new Rectangle2D.Double();

    private State state = State.READY;
<<<<<<< HEAD
=======
    private TutorialStage tutorialStage = TutorialStage.MOVEMENT;
>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
    private double playerX;
    private double playerY;
    private double walkAnimationTime;
    private double opponentIdleAnimationTime;
    private double opponentX;
    private double opponentY;
<<<<<<< HEAD
=======
    private double ballX;
    private double ballY;
    private double ballVelocityX;
    private double ballVelocityY;
    private double nextServeTimer;
>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
    private double shotAnimationTime;
    private double shotAnimationDuration;
    private double statusTimer;
    private String statusMessage = "";
<<<<<<< HEAD
=======
    private BallTarget ballTarget;
>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
    private Shot activeShot = Shot.NONE;
    private boolean shotConnected;
    private boolean keyUp;
    private boolean keyDown;
    private boolean keyLeft;
    private boolean keyRight;
    private boolean keyShift;
    private int playerDirection;
    private boolean moving;

<<<<<<< HEAD
    /*
     * The supplied sheet has eight frames per row. The first two rows are
     * four-frame directional walks; the last row is the eight-frame smash.
     */
    private static final int FRAMES_PER_DIRECTION = 4;
    private static final int NORMAL_HIT_FIRST_FRAME = 1;
    private static final int NORMAL_HIT_FRAME_COUNT = 4;
    private static final int NORMAL_HIT_IMPACT_FRAME = 2;
    private static final int SMASH_IMPACT_FRAME = 5;

    TrainingCourt(Runnable exitAction) {
        this.background = requireImage("Training court background image");
        this.opponentIdleFrames = OpponentIdleSprites.load();
        this.characterFrames = loadCharacterFrames(requireImage("training opponent"));
        this.smashFrames = loadSmashFrames(requireImage("smash animation"));
        this.normalHitFrames = new BufferedImage[NORMAL_HIT_FRAME_COUNT];
        System.arraycopy(characterFrames[2], NORMAL_HIT_FIRST_FRAME, normalHitFrames, 0, normalHitFrames.length);
=======
    private static final int NORMAL_HIT_FIRST_FRAME = 1;
    private static final int NORMAL_HIT_FRAME_COUNT = 4;
    private static final int NORMAL_HIT_IMPACT_FRAME = 2;
    private static final int SMASH_IMPACT_FRAME = 7;

    TrainingCourt(BufferedImage[][][] playerSprites, Runnable exitAction) {
        this.opponentIdleFrames = OpponentIdleSprites.load();
        this.playerSprites = requirePlayerSprites(playerSprites);
        this.smashFrames = loadSmashFrames(requireImage("smash animation"));
        this.normalHitFrames = new BufferedImage[NORMAL_HIT_FRAME_COUNT];
        System.arraycopy(smashFrames, NORMAL_HIT_FIRST_FRAME, normalHitFrames, 0, normalHitFrames.length);
>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
        if (exitAction == null) {
            throw new IllegalArgumentException("An exit action is required.");
        }
        this.exitAction = exitAction;
    }

<<<<<<< HEAD
    void initialize(int width, int height) {
=======
    void initialize(String backgroundAssetName, int width, int height) {
        if (backgroundAssetName == null || backgroundAssetName.isBlank()) {
            throw new IllegalArgumentException("A training court background is required.");
        }
        if (!backgroundAssetName.equals(this.backgroundAssetName)) {
            background = requireImage(backgroundAssetName);
            this.backgroundAssetName = backgroundAssetName;
        }
>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
        int courtWidth = Math.max(1, width);
        int courtHeight = Math.max(1, height);
        playerX = courtWidth * 0.27;
        playerY = courtHeight * 0.78;
        opponentX = courtWidth * 0.73;
        opponentY = courtHeight * 0.78;
        playerDirection = 3;
        walkAnimationTime = 0;
        opponentIdleAnimationTime = 0;
<<<<<<< HEAD
=======
        nextServeTimer = 0;
>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
        statusTimer = 0;
        activeShot = Shot.NONE;
        shotConnected = false;
        moving = false;
        clearMovementKeys();
        updateOpponentBounds();
<<<<<<< HEAD
        state = State.ACTIVE;
=======
        tutorialStage = TutorialStage.MOVEMENT;
        serveToPlayer(courtWidth, courtHeight);
        state = State.TUTORIAL;
>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
    }

    void update(double dt, int width, int height) {
        if (state != State.ACTIVE) {
            return;
        }

        int courtWidth = Math.max(1, width);
        int courtHeight = Math.max(1, height);
        opponentIdleAnimationTime += dt;
        statusTimer = Math.max(0, statusTimer - dt);
        updatePlayer(dt, courtWidth, courtHeight);
        updateOpponent(dt, courtWidth, courtHeight);
<<<<<<< HEAD
=======
        updateRally(dt, courtWidth, courtHeight);
>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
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
        drawCharacter(g, playerSprite, playerX, playerY, playerWidth, playerHeight, false);

        BufferedImage opponentSprite = getCurrentOpponentIdleSprite();
        int opponentHeight = getOpponentSpriteHeight(height);
        int opponentWidth = Math.max(1, (int) Math.round(
            opponentHeight * (double) opponentSprite.getWidth() / opponentSprite.getHeight()
        ));
        drawShadow(g, opponentX, opponentY, opponentWidth);
        drawCharacter(g, opponentSprite, opponentX, opponentY, opponentWidth, opponentHeight, false);

<<<<<<< HEAD
        drawHud(g, width, height);
=======
        if (state == State.TUTORIAL) {
            drawTutorialOverlay(g, width, height);
        } else {
            drawHud(g, width);
        }
>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
        g.dispose();
    }

    void keyPressed(KeyEvent event) {
        int code = event.getKeyCode();
        if (code == KeyEvent.VK_ESCAPE) {
            exit();
            return;
        }
<<<<<<< HEAD
=======
        if (state != State.ACTIVE) {
            return;
        }
>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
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
<<<<<<< HEAD
=======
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
>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
        if (button == MouseEvent.BUTTON1 && getExitButtonBounds(width).contains(x, y)) {
            exit();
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
<<<<<<< HEAD
        if (Math.abs(moveX) > Math.abs(moveY)) {
            playerDirection = moveX < 0 ? 2 : 3;
        } else {
            playerDirection = moveY < 0 ? 1 : 0;
        }
=======
>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf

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
<<<<<<< HEAD
=======
        if (ballTarget == BallTarget.OPPONENT) {
            desiredX = ballX + ballVelocityX * 0.10;
            desiredY = ballY + ballVelocityY * 0.10 + getOpponentSpriteHeight(height) * 0.52;
        }
>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
        desiredX = clamp(desiredX, width * 0.56, width * 0.88);
        desiredY = clamp(desiredY, height * 0.63, height * 0.85);
        opponentX = moveToward(opponentX, desiredX, 340.0 * dt);
        opponentY = moveToward(opponentY, desiredY, 230.0 * dt);
        updateOpponentBounds();
    }

<<<<<<< HEAD
=======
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

>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
    private void updateShotAnimation(double dt) {
        if (activeShot == Shot.NONE) {
            return;
        }
        shotAnimationTime += dt;
        if (shotConnected && shotAnimationTime >= shotAnimationDuration) {
            activeShot = Shot.NONE;
<<<<<<< HEAD
=======
            shotConnected = false;
>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
        } else if (!shotConnected) {
            statusMessage = activeShot == Shot.SMASH ? "SMASH READY" : "HIT READY";
            statusTimer = 0.1;
        }
    }

    private void startShot(Shot shot) {
        if (state != State.ACTIVE || shotConnected) {
            return;
        }
        activeShot = shot;
        shotConnected = false;
        shotAnimationTime = 0;
<<<<<<< HEAD
        shotAnimationDuration = shot == Shot.SMASH ? 0.72 : 0.42;
=======
        shotAnimationDuration = shot == Shot.SMASH ? 0.9 : 0.42;
>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
        statusMessage = shot == Shot.SMASH ? "POWER SMASH!" : "PADDLE HIT";
        statusTimer = 0.9;
    }

<<<<<<< HEAD
=======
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

>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
    private BufferedImage getCurrentPlayerSprite() {
        if (activeShot != Shot.NONE) {
            BufferedImage[] frames = getShotFrames(activeShot);
            int frame = Math.min(frames.length - 1, (int) (shotAnimationTime / 0.09));
            int impactFrame = activeShot == Shot.SMASH ? SMASH_IMPACT_FRAME : NORMAL_HIT_IMPACT_FRAME;
            if (!shotConnected && frame >= impactFrame) {
                frame = impactFrame;
            }
            return frames[frame];
        }
        if (!moving) {
<<<<<<< HEAD
            return characterFrames[2][0];
        }
        int frame = (int) (walkAnimationTime * 8) % FRAMES_PER_DIRECTION;
        if (playerDirection == 1) {
            return characterFrames[1][frame];
        }
        if (playerDirection == 0) {
            return characterFrames[1][frame + FRAMES_PER_DIRECTION];
        }
        return characterFrames[0][frame + (playerDirection == 3 ? FRAMES_PER_DIRECTION : 0)];
=======
            return playerSprites[0][playerDirection][0];
        }
        BufferedImage[] frames = playerSprites[1][playerDirection];
        int frame = (int) (walkAnimationTime * 8) % frames.length;
        return frames[frame];
>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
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
<<<<<<< HEAD
        BufferedImage sprite = getCurrentPlayerSprite();
=======
        BufferedImage sprite = playerSprites[0][playerDirection][0];
>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
        return Math.max(1, (int) Math.round(spriteHeight * (double) sprite.getWidth() / sprite.getHeight()));
    }

    private int getOpponentSpriteHeight(int height) {
        return Math.max(72, Math.min(132, (int) Math.round(height * 0.18)));
    }

<<<<<<< HEAD
=======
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

>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
    private void updateOpponentBounds() {
        opponentCollisionBounds.setRect(opponentX - 15, opponentY - 8, 30, 16);
    }

    private BufferedImage getCurrentOpponentIdleSprite() {
        double cycleDuration = 0;
        for (double duration : OPPONENT_IDLE_FRAME_DURATIONS) {
            cycleDuration += duration;
        }

        double frameTime = opponentIdleAnimationTime % cycleDuration;
        for (int i = 0; i < OPPONENT_IDLE_FRAME_DURATIONS.length; i++) {
            if (frameTime < OPPONENT_IDLE_FRAME_DURATIONS[i]) {
                return opponentIdleFrames[i];
            }
            frameTime -= OPPONENT_IDLE_FRAME_DURATIONS[i];
        }
        return opponentIdleFrames[0];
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

<<<<<<< HEAD
    private void drawHud(Graphics2D g, int width, int height) {
=======
    private void drawHud(Graphics2D g, int width) {
>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
        g.setColor(new Color(15, 23, 42, 225));
        g.fillRoundRect(18, 18, 360, 82, 14, 14);
        g.setColor(new Color(56, 189, 248));
        g.setStroke(new BasicStroke(2f));
        g.drawRoundRect(18, 18, 360, 82, 14, 14);
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 18));
        g.drawString("TRAINING COURT", 34, 43);
        g.setColor(new Color(203, 213, 225));
        g.setFont(new Font("SansSerif", Font.PLAIN, 12));
        g.drawString("WASD / Arrows: Move   Shift: Jog", 34, 62);
        g.drawString("Left Click: Hit   Right Click: Smash", 34, 81);
        if (statusTimer > 0) {
            g.setColor(new Color(253, 224, 71));
            g.setFont(new Font("SansSerif", Font.BOLD, 14));
            g.drawString(statusMessage, 220, 43);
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

<<<<<<< HEAD
=======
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

        String pageIndicator = (tutorialStage.ordinal() + 1) + " OF 3";
        int indicatorScale = stageScale - 1;
        int indicatorWidth = PickleBallHomeScreen.PixelFont.getWidth(pageIndicator, indicatorScale, 1);
        PickleBallHomeScreen.PixelFont.draw(
            g, pageIndicator, panel.x + panel.width - 22 - indicatorWidth,
            panel.y + panel.height - 18 - 7 * indicatorScale,
            indicatorScale, 1, new Color(250, 204, 21));

        int fontSize = Math.max(14, Math.min(24, panel.width / 32));
        g.setFont(new Font("Monospaced", Font.BOLD, fontSize));
        g.setColor(new Color(226, 232, 240));
        FontMetrics metrics = g.getFontMetrics();
        int textY = panel.y + 116;
        if (tutorialStage == TutorialStage.MOVEMENT) {
            textY = panel.y + 162;
        } else if (tutorialStage == TutorialStage.ACTIONS) {
            textY = panel.y + 200;
        }
        int maxTextWidth = panel.width - 56;
        for (String instruction : tutorialStage.instructions) {
            textY = drawWrappedCenteredText(
                g, instruction, panel.x + panel.width / 2, textY, maxTextWidth, metrics);
            textY += 8;
        }

        if (backButton != null) {
            drawTutorialButton(g, backButton, "BACK");
        }
        drawTutorialButton(g, okayButton, tutorialStage == TutorialStage.OBJECTIVE ? "OKAY" : "NEXT");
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

>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
    private Rectangle getExitButtonBounds(int width) {
        return new Rectangle(Math.max(12, width - 190), 24, 168, 42);
    }

    private void exit() {
<<<<<<< HEAD
        if (state != State.ACTIVE) {
=======
        if (state == State.READY) {
>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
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

<<<<<<< HEAD
    private static BufferedImage[][] loadCharacterFrames(BufferedImage sheet) {
        if (sheet.getWidth() < 8 || sheet.getHeight() < 16) {
            throw new IllegalStateException("The training player sprite sheet is too small.");
        }
        int cellWidth = sheet.getWidth() / 8;
        BufferedImage[][] frames = new BufferedImage[3][8];
        for (int row = 0; row < frames.length; row++) {
            int top = Math.max(0, (int) Math.round(sheet.getHeight() * CHARACTER_BANDS[row][0] / 1024.0));
            int bottom = Math.min(sheet.getHeight(), (int) Math.round(
                sheet.getHeight() * CHARACTER_BANDS[row][1] / 1024.0));
            for (int column = 0; column < frames[row].length; column++) {
                BufferedImage cell = sheet.getSubimage(column * cellWidth, top, cellWidth, bottom - top);
                frames[row][column] = OpponentIdleSprites.removeConnectedCheckerboard(cell);
            }
        }
        return frames;
    }

    private static BufferedImage[] loadSmashFrames(BufferedImage sheet) {
        if (sheet.getWidth() % SMASH_FRAME_COUNT != 0 || sheet.getHeight() <= 0) {
            throw new IllegalStateException("The smash animation sprite sheet must contain eight equal-width frames.");
        }

        int frameWidth = sheet.getWidth() / SMASH_FRAME_COUNT;
        int frameHeight = sheet.getHeight();
        BufferedImage[] frames = new BufferedImage[SMASH_FRAME_COUNT];
        for (int column = 0; column < frames.length; column++) {
            BufferedImage cell = sheet.getSubimage(column * frameWidth, 0, frameWidth, frameHeight);
            frames[column] = OpponentIdleSprites.removeConnectedCheckerboard(cell);
=======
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
>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
        }
        return frames;
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

<<<<<<< HEAD
=======
    private static double distance(double x1, double y1, double x2, double y2) {
        return Math.hypot(x1 - x2, y1 - y2);
    }

>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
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
<<<<<<< HEAD
=======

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

>>>>>>> ee8f3eb02be9138449be574c764ca6b1fbf1ebbf
}
