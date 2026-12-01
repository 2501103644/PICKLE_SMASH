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
    private enum BallTarget {
        PLAYER,
        OPPONENT
    }

    private enum Shot {
        NONE,
        HIT,
        SMASH
    }

    private enum State {
        READY,
        ACTIVE
    }

    private static final double PLAYER_LEFT_BOUND = 0.06;
    private static final double PLAYER_RIGHT_BOUND = 0.47;
    private static final double PLAYER_TOP_BOUND = 0.63;
    private static final double PLAYER_BOTTOM_BOUND = 0.85;
    private static final double NORMAL_SHOT_SPEED = 290.0;
    private static final double SMASH_SHOT_SPEED = 460.0;
    private static final double OPPONENT_SHOT_SPEED = 260.0;
    private static final double PLAYER_CONTACT_RADIUS = 38.0;
    private static final double[] OPPONENT_IDLE_FRAME_DURATIONS = {0.62, 0.62, 0.62, 0.62, 0.62, 0.62, 0.8, 1.15};

    private final BufferedImage background;
    private final BufferedImage[] opponentIdleFrames;
    private final BufferedImage[][][] playerSprites;
    private final BufferedImage[] smashFrames;
    private final BufferedImage[] ballIdleFrames;
    private final BufferedImage[] ballSpeedFrames;
    private final BufferedImage[] ballImpactFrames;
    private final BufferedImage[] normalHitFrames;
    private final Runnable exitAction;
    private final Rectangle2D.Double opponentCollisionBounds = new Rectangle2D.Double();

    private State state = State.READY;
    private double playerX;
    private double playerY;
    private double walkAnimationTime;
    private double opponentIdleAnimationTime;
    private double opponentX;
    private double opponentY;
    private double ballX;
    private double ballY;
    private double ballVelocityX;
    private double ballVelocityY;
    private double ballAnimationTime;
    private double ballImpactTimer;
    private double nextServeTimer;
    private double shotAnimationTime;
    private double shotAnimationDuration;
    private double statusTimer;
    private String statusMessage = "";
    private BallTarget ballTarget;
    private Shot activeShot = Shot.NONE;
    private boolean shotConnected;
    private boolean poweredBall;
    private boolean keyUp;
    private boolean keyDown;
    private boolean keyLeft;
    private boolean keyRight;
    private boolean keyShift;
    private int playerDirection;
    private boolean moving;

    private static final int NORMAL_HIT_FIRST_FRAME = 1;
    private static final int NORMAL_HIT_FRAME_COUNT = 4;
    private static final int NORMAL_HIT_IMPACT_FRAME = 2;
    private static final int SMASH_IMPACT_FRAME = 7;

    TrainingCourt(BufferedImage[][][] playerSprites, Runnable exitAction) {
        this.background = requireImage("Training court background image");
        this.opponentIdleFrames = OpponentIdleSprites.load();
        this.playerSprites = requirePlayerSprites(playerSprites);
        this.smashFrames = loadSmashFrames(requireImage("smash animation"));
        this.normalHitFrames = new BufferedImage[NORMAL_HIT_FRAME_COUNT];
        System.arraycopy(smashFrames, NORMAL_HIT_FIRST_FRAME, normalHitFrames, 0, normalHitFrames.length);
        BufferedImage[][] ballFrames = loadBallFrames(requireImage("ball"));
        this.ballIdleFrames = ballFrames[0];
        this.ballSpeedFrames = ballFrames[1];
        this.ballImpactFrames = ballFrames[2];
        if (exitAction == null) {
            throw new IllegalArgumentException("An exit action is required.");
        }
        this.exitAction = exitAction;
    }

    void initialize(int width, int height) {
        int courtWidth = Math.max(1, width);
        int courtHeight = Math.max(1, height);
        playerX = courtWidth * 0.27;
        playerY = courtHeight * 0.78;
        opponentX = courtWidth * 0.73;
        opponentY = courtHeight * 0.78;
        playerDirection = 3;
        walkAnimationTime = 0;
        opponentIdleAnimationTime = 0;
        ballAnimationTime = 0;
        ballImpactTimer = 0;
        nextServeTimer = 0;
        statusTimer = 0;
        activeShot = Shot.NONE;
        shotConnected = false;
        poweredBall = false;
        moving = false;
        clearMovementKeys();
        updateOpponentBounds();
        serveToPlayer(courtWidth, courtHeight);
        state = State.ACTIVE;
    }

    void update(double dt, int width, int height) {
        if (state != State.ACTIVE) {
            return;
        }

        int courtWidth = Math.max(1, width);
        int courtHeight = Math.max(1, height);
        opponentIdleAnimationTime += dt;
        ballAnimationTime += dt;
        ballImpactTimer = Math.max(0, ballImpactTimer - dt);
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
        drawCharacter(g, playerSprite, playerX, playerY, playerWidth, playerHeight, false);

        BufferedImage opponentSprite = getCurrentOpponentIdleSprite();
        int opponentHeight = getOpponentSpriteHeight(height);
        int opponentWidth = Math.max(1, (int) Math.round(
            opponentHeight * (double) opponentSprite.getWidth() / opponentSprite.getHeight()
        ));
        drawShadow(g, opponentX, opponentY, opponentWidth);
        drawCharacter(g, opponentSprite, opponentX, opponentY, opponentWidth, opponentHeight, false);

        drawBall(g, height);
        drawHud(g, width);
        g.dispose();
    }

    void keyPressed(KeyEvent event) {
        int code = event.getKeyCode();
        if (code == KeyEvent.VK_ESCAPE) {
            exit();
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
        if (Math.abs(moveX) > Math.abs(moveY)) {
            playerDirection = moveX < 0 ? 2 : 3;
        } else {
            playerDirection = moveY < 0 ? 1 : 0;
        }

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
        opponentX = moveToward(opponentX, desiredX, 340.0 * dt);
        opponentY = moveToward(opponentY, desiredY, 230.0 * dt);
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
        if (shotConnected && shotAnimationTime >= shotAnimationDuration) {
            activeShot = Shot.NONE;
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
        shotAnimationDuration = shot == Shot.SMASH ? 0.9 : 0.42;
        statusMessage = shot == Shot.SMASH ? "POWER SMASH!" : "PADDLE HIT";
        statusTimer = 0.9;
    }

    private void connectPlayerShot(int height) {
        shotConnected = true;
        shotAnimationTime = getShotImpactTime(activeShot);
        ballTarget = BallTarget.OPPONENT;
        poweredBall = activeShot == Shot.SMASH;
        aimBallAt(
            getOpponentPaddleX(height),
            getOpponentPaddleY(height),
            poweredBall ? SMASH_SHOT_SPEED : NORMAL_SHOT_SPEED
        );
        ballImpactTimer = 0.2;
        statusMessage = poweredBall ? "SMASH!" : "NICE HIT!";
        statusTimer = 1.0;
    }

    private void returnBallToPlayer(int width, int height) {
        ballTarget = BallTarget.PLAYER;
        poweredBall = false;
        aimBallAt(getPlayerPaddleX(height), getPlayerPaddleY(height), OPPONENT_SHOT_SPEED);
        ballImpactTimer = 0.16;
    }

    private void serveToPlayer(int width, int height) {
        ballX = getOpponentPaddleX(height);
        ballY = getOpponentPaddleY(height);
        ballTarget = BallTarget.PLAYER;
        poweredBall = false;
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
            int impactFrame = activeShot == Shot.SMASH ? SMASH_IMPACT_FRAME : NORMAL_HIT_IMPACT_FRAME;
            if (!shotConnected && frame >= impactFrame) {
                frame = impactFrame;
            }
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

    private void drawBall(Graphics2D g, int height) {
        if (ballTarget == null) {
            return;
        }
        g.setColor(new Color(15, 23, 42, 100));
        g.fillOval((int) Math.round(ballX - 8), (int) Math.round(ballY + 9), 16, 6);

        BufferedImage sprite;
        int size;
        if (ballImpactTimer > 0) {
            int frame = Math.min(ballImpactFrames.length - 1, (int) ((0.2 - ballImpactTimer) * 24));
            sprite = ballImpactFrames[frame];
            size = Math.max(40, (int) Math.round(height * 0.075));
        } else if (poweredBall) {
            sprite = ballSpeedFrames[(int) (ballAnimationTime * 14) % ballSpeedFrames.length];
            size = Math.max(24, (int) Math.round(height * 0.045));
        } else {
            sprite = ballIdleFrames[(int) (ballAnimationTime * 9) % ballIdleFrames.length];
            size = Math.max(22, (int) Math.round(height * 0.04));
        }

        double aspect = (double) sprite.getWidth() / sprite.getHeight();
        int drawWidth = Math.max(1, (int) Math.round(size * aspect));
        int drawHeight = size;
        boolean flip = ballVelocityX < 0 && ballImpactTimer <= 0;
        int drawX = (int) Math.round(ballX - drawWidth / 2.0);
        int drawY = (int) Math.round(ballY - drawHeight / 2.0);
        if (flip) {
            g.drawImage(sprite, drawX + drawWidth, drawY, -drawWidth, drawHeight, null);
        } else {
            g.drawImage(sprite, drawX, drawY, drawWidth, drawHeight, null);
        }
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

    private void drawHud(Graphics2D g, int width) {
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

    private Rectangle getExitButtonBounds(int width) {
        return new Rectangle(Math.max(12, width - 190), 24, 168, 42);
    }

    private void exit() {
        if (state != State.ACTIVE) {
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
        int cellWidth = sheet.getWidth() / frameCount;
        int top = (int) Math.round(sheet.getHeight() * 0.34);
        int bottom = (int) Math.round(sheet.getHeight() * 0.76);
        if (cellWidth == 0 || bottom <= top) {
            throw new IllegalStateException("The smash animation sprite sheet has invalid dimensions.");
        }

        BufferedImage[] frames = new BufferedImage[frameCount];
        for (int column = 0; column < frames.length; column++) {
            BufferedImage cell = sheet.getSubimage(column * cellWidth, top, cellWidth, bottom - top);
            frames[column] = OpponentIdleSprites.removeConnectedCheckerboard(cell);
        }
        return frames;
    }

    private static BufferedImage[][] loadBallFrames(BufferedImage sheet) {
        int cellWidth = sheet.getWidth() / 6;
        int cellHeight = sheet.getHeight() / 3;
        BufferedImage[][] frames = new BufferedImage[3][];
        for (int row = 0; row < frames.length; row++) {
            int count = row == 2 ? 5 : 6;
            frames[row] = new BufferedImage[count];
            for (int column = 0; column < count; column++) {
                BufferedImage cell = sheet.getSubimage(
                    column * cellWidth, row * cellHeight, cellWidth, cellHeight);
                frames[row][column] = trimToContent(
                    OpponentIdleSprites.removeConnectedCheckerboard(cell));
            }
        }
        return frames;
    }

    private static BufferedImage trimToContent(BufferedImage image) {
        int minX = image.getWidth();
        int minY = image.getHeight();
        int maxX = -1;
        int maxY = -1;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (((image.getRGB(x, y) >>> 24) & 0xFF) > 20) {
                    minX = Math.min(minX, x);
                    minY = Math.min(minY, y);
                    maxX = Math.max(maxX, x);
                    maxY = Math.max(maxY, y);
                }
            }
        }
        if (maxX < minX || maxY < minY) {
            throw new IllegalStateException("A ball sprite frame is empty.");
        }
        int left = Math.max(0, minX - 2);
        int top = Math.max(0, minY - 2);
        int right = Math.min(image.getWidth(), maxX + 3);
        int bottom = Math.min(image.getHeight(), maxY + 3);
        BufferedImage trimmed = new BufferedImage(right - left, bottom - top, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = trimmed.createGraphics();
        graphics.drawImage(image, 0, 0, right - left, bottom - top, left, top, right, bottom, null);
        graphics.dispose();
        return trimmed;
    }

    private static double distance(double x1, double y1, double x2, double y2) {
        return Math.hypot(x1 - x2, y1 - y2);
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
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
