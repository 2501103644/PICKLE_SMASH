import java.awt.image.BufferedImage;

final class GameplayServeSprites {
    private static final int FRAME_COUNT = 5;

    private GameplayServeSprites() {}

    static BufferedImage[] load(String assetName) {
        BufferedImage sheet = AssetLoader.loadImage(assetName);
        if (sheet == null) {
            throw new IllegalStateException("Could not load assets/" + assetName + ".png");
        }
        if (sheet.getWidth() < FRAME_COUNT) {
            throw new IllegalStateException("The " + assetName + " sprite sheet must contain five frames.");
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
        int frameHeight = contentBottom - contentTop + 1;
        for (int frame = 0; frame < FRAME_COUNT; frame++) {
            int frameLeft = (int) Math.round(frame * transparentSheet.getWidth() / (double) FRAME_COUNT);
            int frameRight = (int) Math.round(
                    (frame + 1) * transparentSheet.getWidth() / (double) FRAME_COUNT);
            frames[frame] = removeBallPixels(transparentSheet.getSubimage(
                frameLeft, contentTop, frameRight - frameLeft, frameHeight
            ));
            if (!hasVisiblePixels(frames[frame])) {
                throw new IllegalStateException(
                    "The " + assetName + " sprite sheet is missing frame " + (frame + 1) + "."
                );
            }
        }
        return frames;
    }

    private static BufferedImage removeBallPixels(BufferedImage source) {
        int width = source.getWidth();
        int height = source.getHeight();
        int[] pixels = source.getRGB(0, 0, width, height, null, 0, width);
        boolean[] ballPixels = new boolean[pixels.length];
        for (int i = 0; i < pixels.length; i++) {
            int alpha = (pixels[i] >>> 24) & 0xFF;
            int red = (pixels[i] >>> 16) & 0xFF;
            int green = (pixels[i] >>> 8) & 0xFF;
            int blue = pixels[i] & 0xFF;
            ballPixels[i] = alpha > 20 && red > 185 && green > 155 && blue < 100;
        }

        BufferedImage cleaned = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        cleaned.setRGB(0, 0, width, height, pixels, 0, width);
        int edge = 3;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (!ballPixels[y * width + x]) {
                    continue;
                }
                for (int offsetY = -edge; offsetY <= edge; offsetY++) {
                    for (int offsetX = -edge; offsetX <= edge; offsetX++) {
                        if (offsetX * offsetX + offsetY * offsetY > edge * edge) {
                            continue;
                        }
                        int targetX = x + offsetX;
                        int targetY = y + offsetY;
                        if (targetX >= 0 && targetX < width && targetY >= 0 && targetY < height) {
                            cleaned.setRGB(targetX, targetY, 0);
                        }
                    }
                }
            }
        }
        return cleaned;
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
