import java.awt.image.BufferedImage;

final class GameplayServeSprites {
    private static final int FRAME_COUNT = 6;

    private GameplayServeSprites() {}

    static BufferedImage[] load(String assetName) {
        BufferedImage sheet = AssetLoader.loadImage(assetName);
        if (sheet == null) {
            throw new IllegalStateException("Could not load assets/" + assetName + ".png");
        }
        if (sheet.getWidth() % FRAME_COUNT != 0) {
            throw new IllegalStateException("The " + assetName + " sprite sheet must have six equal frames.");
        }

        BufferedImage transparentSheet = OpponentIdleSprites.removeConnectedCheckerboard(sheet);
        int contentTop = transparentSheet.getHeight();
        int contentBottom = -1;
        for (int y = 0; y < transparentSheet.getHeight(); y++) {
            int visiblePixels = 0;
            for (int x = 0; x < transparentSheet.getWidth(); x++) {
                if (((transparentSheet.getRGB(x, y) >>> 24) & 0xFF) > 20) {
                    visiblePixels++;
                }
            }
            if (visiblePixels >= 4) {
                contentTop = Math.min(contentTop, y);
                contentBottom = y;
            }
        }
        if (contentBottom < contentTop) {
            throw new IllegalStateException("The " + assetName + " sprite sheet has no visible frames.");
        }

        BufferedImage[] frames = new BufferedImage[FRAME_COUNT];
        int frameWidth = transparentSheet.getWidth() / FRAME_COUNT;
        int frameHeight = contentBottom - contentTop + 1;
        for (int frame = 0; frame < FRAME_COUNT; frame++) {
            frames[frame] = transparentSheet.getSubimage(
                frame * frameWidth, contentTop, frameWidth, frameHeight
            );
            if (!hasVisiblePixels(frames[frame])) {
                throw new IllegalStateException(
                    "The " + assetName + " sprite sheet is missing frame " + (frame + 1) + "."
                );
            }
        }
        return frames;
    }

    private static boolean hasVisiblePixels(BufferedImage frame) {
        for (int y = 0; y < frame.getHeight(); y++) {
            for (int x = 0; x < frame.getWidth(); x++) {
                if (((frame.getRGB(x, y) >>> 24) & 0xFF) > 20) {
                    return true;
                }
            }
        }
        return false;
    }
}
