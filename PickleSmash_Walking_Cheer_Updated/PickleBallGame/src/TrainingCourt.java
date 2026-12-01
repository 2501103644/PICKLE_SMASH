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
    private final BufferedImage[] smashFrames;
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
    private double shotAnimationTime;
    private double shotAnimationDuration;
    private double statusTimer;
    private String statusMessage = "";
    private Shot activeShot = Shot.NONE;
    private boolean shotConnected;
    private boolean keyUp;
    private boolean keyDown;
    private boolean keyLeft;
    private boolean keyRight;
    private boolean keyShift;
    private int playerDirection;
    private boolean moving;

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
        statusTimer = 0;
        activeShot = Shot.NONE;
        shotConnected = false;
        moving = false;
        clearMovementKeys();
        updateOpponentBounds();
        state = State.ACTIVE;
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

        drawHud(g, width, height);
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
        desiredX = clamp(desiredX, width * 0.56, width * 0.88);
        desiredY = clamp(desiredY, height * 0.63, height * 0.85);
        opponentX = moveToward(opponentX, desiredX, 340.0 * dt);
        opponentY = moveToward(opponentY, desiredY, 230.0 * dt);
        updateOpponentBounds();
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
        shotAnimationDuration = shot == Shot.SMASH ? 0.72 : 0.42;
        statusMessage = shot == Shot.SMASH ? "POWER SMASH!" : "PADDLE HIT";
        statusTimer = 0.9;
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
        BufferedImage sprite = getCurrentPlayerSprite();
        return Math.max(1, (int) Math.round(spriteHeight * (double) sprite.getWidth() / sprite.getHeight()));
    }

    private int getOpponentSpriteHeight(int height) {
        return Math.max(72, Math.min(132, (int) Math.round(height * 0.18)));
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
        }
        return frames;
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
}
