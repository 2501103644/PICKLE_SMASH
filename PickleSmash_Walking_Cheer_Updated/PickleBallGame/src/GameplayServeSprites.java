import java.awt.image.BufferedImage;

final class GameplayServeSprites {
    private static final int FRAME_COUNT = 5;

    private GameplayServeSprites() {}

    static BufferedImage[] load(String assetName) {
        return loadFrames(assetName, FRAME_COUNT, false);
    }

    static BufferedImage[] loadSheetFrames(String assetName, int frameCount) {
        return loadFrames(assetName, frameCount, true);
    }

    static BufferedImage[] loadFemaleSwingFrames() {
        BufferedImage[] frames = loadSheetFrames("femaleswing", 8);
        BufferedImage overlappingNeighborFrame = frames[5];
        int cropWidth = (int) Math.ceil(overlappingNeighborFrame.getWidth() * 0.20);
        int cropHeight = (int) Math.ceil(overlappingNeighborFrame.getHeight() * 0.60);
        for (int y = 0; y < cropHeight; y++) {
            for (int x = 0; x < cropWidth; x++) {
                overlappingNeighborFrame.setRGB(x, y, 0);
            }
        }
        return frames;
    }

    private static BufferedImage[] loadFrames(
            String assetName, int frameCount, boolean separateNeighbors) {
        if (frameCount <= 0) {
            throw new IllegalArgumentException("The sprite sheet frame count must be positive.");
        }
        BufferedImage sheet = AssetLoader.loadImage(assetName);
        if (sheet == null) {
            throw new IllegalStateException("Could not load assets/" + assetName + ".png");
        }
        if (sheet.getWidth() < frameCount) {
            throw new IllegalStateException(
                    "The " + assetName + " sprite sheet must contain at least "
                            + frameCount + " frames.");
        }

        BufferedImage transparentSheet =
                removeConnectedDarkBackground(
                        OpponentIdleSprites.removeConnectedCheckerboard(sheet));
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
        int frameHeight = contentBottom - contentTop + 1;
        int[] frameBoundaries = separateNeighbors
                ? findFrameBoundaries(transparentSheet, frameCount)
                : null;
        if (separateNeighbors) {
            return extractFramesAtBoundaries(
                    transparentSheet, frameBoundaries, contentTop, frameHeight);
        }
        for (int frame = 0; frame < frameCount; frame++) {
            int frameLeft = (int) Math.round(frame * transparentSheet.getWidth()
                    / (double) frameCount);
            int frameRight = (int) Math.round((frame + 1) * transparentSheet.getWidth()
                    / (double) frameCount);
            BufferedImage frameImage = transparentSheet.getSubimage(
                    frameLeft, contentTop, frameRight - frameLeft, frameHeight);
            frames[frame] = removeBallPixels(frameImage);
            if (!hasVisiblePixels(frames[frame])) {
                throw new IllegalStateException(
                    "The " + assetName + " sprite sheet is missing frame " + (frame + 1) + "."
                );
            }
        }
        return frames;
    }

    private static BufferedImage[] extractFramesAtBoundaries(
            BufferedImage sheet, int[] boundaries, int contentTop, int frameHeight) {
        BufferedImage[] frames = new BufferedImage[boundaries.length - 1];
        for (int frame = 0; frame < frames.length; frame++) {
            int left = boundaries[frame];
            int frameWidth = boundaries[frame + 1] - left;
            frames[frame] = sheet.getSubimage(left, contentTop, frameWidth, frameHeight);
            if (!hasVisiblePixels(frames[frame])) {
                throw new IllegalStateException(
                        "The sprite sheet is missing artwork for frame " + (frame + 1) + ".");
            }
        }
        return frames;
    }

    private static int[] findFrameBoundaries(BufferedImage sheet, int frameCount) {
        int width = sheet.getWidth();
        int height = sheet.getHeight();
        int[] columnCounts = new int[width];
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                if (((sheet.getRGB(x, y) >>> 24) & 0xFF) > 20) {
                    columnCounts[x]++;
                }
            }
        }

        int[] boundaries = new int[frameCount + 1];
        boundaries[frameCount] = width;
        int nominalFrameWidth = width / frameCount;
        int searchRadius = Math.max(1, nominalFrameWidth / 6);
        for (int boundary = 1; boundary < frameCount; boundary++) {
            int nominalX = (int) Math.round(boundary * width / (double) frameCount);
            int firstX = Math.max(boundaries[boundary - 1] + 1, nominalX - searchRadius);
            int lastX = Math.min(width - (frameCount - boundary), nominalX + searchRadius);
            int bestX = firstX;
            int minPixels = Integer.MAX_VALUE;
            int bestDistance = Integer.MAX_VALUE;
            for (int x = firstX; x <= lastX; x++) {
                int distance = Math.abs(x - nominalX);
                if (columnCounts[x] < minPixels
                        || (columnCounts[x] == minPixels && distance < bestDistance)) {
                    bestX = x;
                    minPixels = columnCounts[x];
                    bestDistance = distance;
                }
            }
            boundaries[boundary] = bestX;
        }
        return boundaries;
    }

    private static BufferedImage removeConnectedDarkBackground(BufferedImage source) {
        int width = source.getWidth();
        int height = source.getHeight();
        int[] pixels = source.getRGB(0, 0, width, height, null, 0, width);
        int[] queue = new int[pixels.length];
        int tail = 0;

        for (int x = 0; x < width; x++) {
            tail = enqueueDarkBackgroundPixel(pixels, queue, tail, x);
            tail = enqueueDarkBackgroundPixel(
                    pixels, queue, tail, (height - 1) * width + x);
        }
        for (int y = 1; y < height - 1; y++) {
            tail = enqueueDarkBackgroundPixel(pixels, queue, tail, y * width);
            tail = enqueueDarkBackgroundPixel(
                    pixels, queue, tail, y * width + width - 1);
        }

        int head = 0;
        while (head < tail) {
            int index = queue[head++];
            int x = index % width;
            if (x > 0) tail = enqueueDarkBackgroundPixel(pixels, queue, tail, index - 1);
            if (x + 1 < width) {
                tail = enqueueDarkBackgroundPixel(pixels, queue, tail, index + 1);
            }
            if (index >= width) {
                tail = enqueueDarkBackgroundPixel(pixels, queue, tail, index - width);
            }
            if (index + width < pixels.length) {
                tail = enqueueDarkBackgroundPixel(pixels, queue, tail, index + width);
            }
        }

        BufferedImage cleaned = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        cleaned.setRGB(0, 0, width, height, pixels, 0, width);
        return cleaned;
    }

    private static int enqueueDarkBackgroundPixel(
            int[] pixels, int[] queue, int tail, int index) {
        int argb = pixels[index];
        int red = (argb >>> 16) & 0xFF;
        int green = (argb >>> 8) & 0xFF;
        int blue = argb & 0xFF;
        int minimum = Math.min(red, Math.min(green, blue));
        int maximum = Math.max(red, Math.max(green, blue));
        if ((argb >>> 24) == 0 || maximum > 20 || maximum - minimum > 12) {
            return tail;
        }
        pixels[index] = argb & 0x00FFFFFF;
        queue[tail] = index;
        return tail + 1;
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
