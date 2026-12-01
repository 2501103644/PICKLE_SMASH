import java.awt.image.BufferedImage;

final class OpponentIdleSprites {
    private OpponentIdleSprites() {
    }

    static BufferedImage[] load() {
        BufferedImage sheet = AssetLoader.loadImage("Training opponent1");
        if (sheet == null) {
            throw new IllegalStateException("Could not load assets/Training opponent1.png");
        }

        BufferedImage[][] frames = AssetLoader.extractSpriteGrid(removeConnectedCheckerboard(sheet), 1, 8);
        if (frames == null || frames[0].length != 8) {
            throw new IllegalStateException("Could not extract all eight opponent idle poses.");
        }
        return frames[0];
    }

    static BufferedImage removeConnectedCheckerboard(BufferedImage source) {
        int width = source.getWidth();
        int height = source.getHeight();
        int[] pixels = source.getRGB(0, 0, width, height, null, 0, width);
        int[] queue = new int[pixels.length];
        int tail = 0;

        for (int x = 0; x < width; x++) {
            tail = enqueueCheckerboardPixel(pixels, queue, tail, x);
            tail = enqueueCheckerboardPixel(pixels, queue, tail, (height - 1) * width + x);
        }
        for (int y = 1; y < height - 1; y++) {
            tail = enqueueCheckerboardPixel(pixels, queue, tail, y * width);
            tail = enqueueCheckerboardPixel(pixels, queue, tail, y * width + width - 1);
        }

        int head = 0;
        while (head < tail) {
            int index = queue[head++];
            int x = index % width;
            if (x > 0) tail = enqueueCheckerboardPixel(pixels, queue, tail, index - 1);
            if (x + 1 < width) tail = enqueueCheckerboardPixel(pixels, queue, tail, index + 1);
            if (index >= width) tail = enqueueCheckerboardPixel(pixels, queue, tail, index - width);
            if (index + width < pixels.length) {
                tail = enqueueCheckerboardPixel(pixels, queue, tail, index + width);
            }
        }

        BufferedImage cleaned = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        cleaned.setRGB(0, 0, width, height, pixels, 0, width);
        return cleaned;
    }

    private static int enqueueCheckerboardPixel(int[] pixels, int[] queue, int tail, int index) {
        int argb = pixels[index];
        if ((argb >>> 24) == 0 || !isLightNeutral(argb)) return tail;
        pixels[index] = argb & 0x00FFFFFF;
        queue[tail] = index;
        return tail + 1;
    }

    private static boolean isLightNeutral(int argb) {
        int red = (argb >>> 16) & 0xFF;
        int green = (argb >>> 8) & 0xFF;
        int blue = argb & 0xFF;
        int minimum = Math.min(red, Math.min(green, blue));
        int maximum = Math.max(red, Math.max(green, blue));
        return minimum >= 210 && maximum - minimum <= 20;
    }
}
