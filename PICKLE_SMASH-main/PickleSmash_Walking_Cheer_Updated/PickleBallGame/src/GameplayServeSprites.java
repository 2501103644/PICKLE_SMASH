import java.awt.image.BufferedImage;

final class GameplayServeSprites {
    private static final int FRAME_COUNT = 6;

    private GameplayServeSprites() {}

    static BufferedImage[] load(String assetName) {
        return load(assetName, FRAME_COUNT, false);
    }

    static BufferedImage[] load(String assetName, int frameCount, boolean darkBackground) {
        if (frameCount < 1) {
            throw new IllegalArgumentException("A serve animation must have at least one frame.");
        }
        BufferedImage sheet = AssetLoader.loadImage(assetName);
        if (sheet == null) {
            throw new IllegalStateException("Could not load assets/" + assetName + ".png");
        }
        if (sheet.getWidth() < frameCount) {
            throw new IllegalStateException(
                    "The " + assetName + " sprite sheet is too narrow for " + frameCount + " frames.");
        }

        BufferedImage transparentSheet = darkBackground
                ? removeConnectedDarkBackground(sheet)
                : OpponentIdleSprites.removeConnectedCheckerboard(sheet);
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

        BufferedImage[] frames = new BufferedImage[frameCount];
        int frameCanvasWidth = (transparentSheet.getWidth() + frameCount - 1) / frameCount;
        int frameHeight = contentBottom - contentTop + 1;
        for (int frame = 0; frame < frameCount; frame++) {
            int frameLeft = (int) Math.round(frame * transparentSheet.getWidth() / (double) frameCount);
            int frameRight = (int) Math.round((frame + 1) * transparentSheet.getWidth() / (double) frameCount);
            BufferedImage croppedFrame = transparentSheet.getSubimage(
                    frameLeft, contentTop, frameRight - frameLeft, frameHeight);
            if (!darkBackground) {
                croppedFrame = removeBallPixels(croppedFrame);
            }
            frames[frame] = new BufferedImage(
                    frameCanvasWidth, frameHeight, BufferedImage.TYPE_INT_ARGB);
            int frameOffset = (frameCanvasWidth - croppedFrame.getWidth()) / 2;
            frames[frame].setRGB(
                    frameOffset, 0, croppedFrame.getWidth(), frameHeight,
                    croppedFrame.getRGB(0, 0, croppedFrame.getWidth(), frameHeight,
                            null, 0, croppedFrame.getWidth()),
                    0, croppedFrame.getWidth());
            if (!hasVisiblePixels(frames[frame])) {
                throw new IllegalStateException(
                    "The " + assetName + " sprite sheet is missing frame " + (frame + 1) + "."
                );
            }
        }
        return frames;
    }

    private static BufferedImage removeConnectedDarkBackground(BufferedImage source) {
        int width = source.getWidth();
        int height = source.getHeight();
        int[] pixels = source.getRGB(0, 0, width, height, null, 0, width);
        int[] queue = new int[pixels.length];
        int tail = 0;
        for (int x = 0; x < width; x++) {
            tail = enqueueDarkPixel(pixels, queue, tail, x);
            tail = enqueueDarkPixel(pixels, queue, tail, (height - 1) * width + x);
        }
        for (int y = 1; y < height - 1; y++) {
            tail = enqueueDarkPixel(pixels, queue, tail, y * width);
            tail = enqueueDarkPixel(pixels, queue, tail, y * width + width - 1);
        }

        int head = 0;
        while (head < tail) {
            int index = queue[head++];
            int x = index % width;
            if (x > 0) tail = enqueueDarkPixel(pixels, queue, tail, index - 1);
            if (x + 1 < width) tail = enqueueDarkPixel(pixels, queue, tail, index + 1);
            if (index >= width) tail = enqueueDarkPixel(pixels, queue, tail, index - width);
            if (index + width < pixels.length) {
                tail = enqueueDarkPixel(pixels, queue, tail, index + width);
            }
        }

        BufferedImage transparent = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        transparent.setRGB(0, 0, width, height, pixels, 0, width);
        return transparent;
    }

    private static int enqueueDarkPixel(int[] pixels, int[] queue, int tail, int index) {
        int pixel = pixels[index];
        int red = (pixel >>> 16) & 0xFF;
        int green = (pixel >>> 8) & 0xFF;
        int blue = pixel & 0xFF;
        if ((pixel >>> 24) > 0 && red <= 16 && green <= 16 && blue <= 16) {
            pixels[index] = 0;
            queue[tail++] = index;
        }
        return tail;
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
