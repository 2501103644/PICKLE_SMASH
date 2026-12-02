import java.awt.image.BufferedImage;

final class BlueChibiOpponentSprites {
    private static final String ASSET_NAME = "levels/barangay/blue_chibi_paddle_sports";
    private static final int FRAME_HEIGHT = 128;
    private static final int[] ROW_TOP_TRIM = { 0, 0, 0, 0, 8, 8 };
    private static final int[] ROW_BOTTOM_EXTENSION = { 0, 0, 0, 0, 8, 0 };
    // The source sheet uses uneven frame spacing and reserves its left edge for row labels.
    private static final int[][][] FRAME_BOUNDS = {
            { { 136, 226 }, { 264, 350 }, { 397, 488 }, { 536, 625 }, { 678, 765 } },
            { { 130, 217 }, { 247, 326 }, { 340, 441 }, { 458, 566 },
                    { 593, 681 }, { 699, 793 }, { 809, 896 }, { 920, 1014 } },
            { { 127, 210 }, { 239, 318 }, { 362, 439 }, { 476, 565 },
                    { 588, 669 }, { 680, 784 } },
            { { 127, 243 }, { 267, 395 }, { 425, 555 }, { 560, 705 },
                    { 712, 854 }, { 855, 1018 } },
            { { 145, 240 }, { 287, 382 }, { 440, 540 }, { 559, 684 },
                    { 728, 855 }, { 880, 975 } },
            { { 136, 228 }, { 294, 390 }, { 400, 573 }, { 574, 700 }, { 730, 842 } }
    };

    final BufferedImage[] idleFrames;
    final BufferedImage[] walkFrames;
    final BufferedImage[] readyFrames;
    final BufferedImage[] smashFrames;
    final BufferedImage[] serveFrames;
    final BufferedImage[] hitFrames;

    private BlueChibiOpponentSprites(BufferedImage[][] rows) {
        idleFrames = rows[0];
        walkFrames = rows[1];
        readyFrames = rows[2];
        smashFrames = rows[3];
        serveFrames = rows[4];
        hitFrames = rows[5];
    }

    static BlueChibiOpponentSprites load() {
        BufferedImage sheet = AssetLoader.loadImage(ASSET_NAME);
        if (sheet == null) {
            throw new IllegalStateException("Could not load assets/" + ASSET_NAME + ".png");
        }
        if (sheet.getWidth() < 1024 || sheet.getHeight() != FRAME_HEIGHT * FRAME_BOUNDS.length) {
            throw new IllegalStateException("The blue chibi opponent sprite sheet has invalid dimensions.");
        }

        BufferedImage transparentSheet = OpponentIdleSprites.removeConnectedCheckerboard(sheet);
        BufferedImage[][] rows = new BufferedImage[FRAME_BOUNDS.length][];
        for (int row = 0; row < FRAME_BOUNDS.length; row++) {
            rows[row] = new BufferedImage[FRAME_BOUNDS[row].length];
            for (int frame = 0; frame < FRAME_BOUNDS[row].length; frame++) {
                int left = FRAME_BOUNDS[row][frame][0];
                int right = FRAME_BOUNDS[row][frame][1];
                int frameHeight = FRAME_HEIGHT + ROW_BOTTOM_EXTENSION[row] - ROW_TOP_TRIM[row];
                BufferedImage sprite = transparentSheet.getSubimage(
                        left, row * FRAME_HEIGHT + ROW_TOP_TRIM[row], right - left + 1, frameHeight);
                if (!hasVisiblePixels(sprite)) {
                    throw new IllegalStateException(
                            "The blue chibi opponent sprite sheet is missing row " + (row + 1)
                                    + ", frame " + (frame + 1) + ".");
                }
                rows[row][frame] = sprite;
            }
        }
        return new BlueChibiOpponentSprites(rows);
    }

    private static boolean hasVisiblePixels(BufferedImage frame) {
        for (int y = 0; y < frame.getHeight(); y++) {
            for (int x = 0; x < frame.getWidth(); x++) {
                if (((frame.getRGB(x, y) >>> 24) & 0xFF) > 20) return true;
            }
        }
        return false;
    }
}
