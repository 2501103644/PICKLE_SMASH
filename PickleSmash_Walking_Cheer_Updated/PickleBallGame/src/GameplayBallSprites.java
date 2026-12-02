import java.awt.image.BufferedImage;

final class GameplayBallSprites {
    final BufferedImage idleFrame;
    final BufferedImage[] flightFrames;
    final BufferedImage impactFrame;

    private GameplayBallSprites(
            BufferedImage idleFrame, BufferedImage[] flightFrames, BufferedImage impactFrame) {
        this.idleFrame = idleFrame;
        this.flightFrames = flightFrames;
        this.impactFrame = impactFrame;
    }

    static GameplayBallSprites load() {
        BufferedImage homeSheet = AssetLoader.loadImage("spritesheet");
        if (homeSheet == null) {
            throw new IllegalStateException("Could not load assets/spritesheet.png");
        }
        BufferedImage[][] homeSprites = AssetLoader.extractSpriteGrid(
            AssetLoader.stripWhiteBackground(homeSheet, 22), 3, 3
        );
        if (homeSprites == null || homeSprites.length < 3 || homeSprites[2].length < 3) {
            throw new IllegalStateException("Could not extract ball frames from the Home Screen sprite sheet.");
        }
        BufferedImage[] flightFrames = homeSprites[2];

        BufferedImage impactSheet = AssetLoader.loadImage("gameplay_ball_animation");
        if (impactSheet == null) {
            throw new IllegalStateException("Could not load assets/gameplay_ball_animation.png");
        }
        if (impactSheet.getWidth() < 8) {
            throw new IllegalStateException("The gameplay ball sprite sheet has invalid dimensions.");
        }
        int impactLeft = impactSheet.getWidth() * 52 / 100;
        int impactTop = impactSheet.getHeight() * 49 / 100;
        int impactWidth = impactSheet.getWidth() * 16 / 100;
        int impactHeight = impactSheet.getHeight() * 24 / 100;
        BufferedImage impactFrame = cropToContent(impactSheet.getSubimage(
            impactLeft, impactTop, impactWidth, impactHeight
        ));
        return new GameplayBallSprites(flightFrames[0], flightFrames, impactFrame);
    }

    private static BufferedImage cropToContent(BufferedImage source) {
        int minX = source.getWidth();
        int minY = source.getHeight();
        int maxX = -1;
        int maxY = -1;
        for (int y = 0; y < source.getHeight(); y++) {
            for (int x = 0; x < source.getWidth(); x++) {
                if (((source.getRGB(x, y) >>> 24) & 0xFF) > 20) {
                    minX = Math.min(minX, x);
                    minY = Math.min(minY, y);
                    maxX = Math.max(maxX, x);
                    maxY = Math.max(maxY, y);
                }
            }
        }
        if (maxX < minX || maxY < minY) {
            throw new IllegalStateException("The gameplay ball sprite sheet contains an empty frame.");
        }
        return source.getSubimage(minX, minY, maxX - minX + 1, maxY - minY + 1);
    }
}
