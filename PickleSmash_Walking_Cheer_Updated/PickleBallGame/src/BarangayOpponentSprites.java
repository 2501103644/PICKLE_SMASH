import java.awt.image.BufferedImage;

final class BarangayOpponentSprites {
    private static final int[][] FRAME_REGIONS = {
            { 0, 72, 590, 300, 4 },
            { 0, 380, 800, 620, 6 },
            { 0, 72, 590, 300, 4 },
            { 800, 380, 1536, 620, 5 },
            { 0, 720, 800, 950, 6 },
            { 800, 720, 1536, 950, 5 }
    };

    final BufferedImage[] idleFrames;
    final BufferedImage[] walkFrames;
    final BufferedImage[] readyFrames;
    final BufferedImage[] smashFrames;
    final BufferedImage[] serveFrames;
    final BufferedImage[] hitFrames;

    private BarangayOpponentSprites(BufferedImage[][] rows) {
        idleFrames = rows[0];
        walkFrames = rows[1];
        readyFrames = rows[2];
        smashFrames = rows[3];
        serveFrames = rows[4];
        hitFrames = rows[5];
    }

    private BarangayOpponentSprites(
            BufferedImage[] idleFrames,
            BufferedImage[] walkFrames,
            BufferedImage[] readyFrames,
            BufferedImage[] smashFrames,
            BufferedImage[] serveFrames,
            BufferedImage[] hitFrames) {
        this.idleFrames = idleFrames;
        this.walkFrames = walkFrames;
        this.readyFrames = readyFrames;
        this.smashFrames = smashFrames;
        this.serveFrames = serveFrames;
        this.hitFrames = hitFrames;
    }

    static BarangayOpponentSprites loadBlueChibi(BlueChibiOpponentSprites sprites) {
        return new BarangayOpponentSprites(
                sprites.idleFrames,
                sprites.walkFrames,
                sprites.readyFrames,
                sprites.smashFrames,
                sprites.serveFrames,
                sprites.hitFrames);
    }

    static BarangayOpponentSprites load(String assetName) {
        BufferedImage sheet = AssetLoader.loadImage(assetName);
        if (sheet == null) {
            throw new IllegalStateException("Could not load assets/" + assetName + ".png");
        }
        if (sheet.getWidth() < 1536 || sheet.getHeight() < 950) {
            throw new IllegalStateException("The Barangay opponent sprite sheet has invalid dimensions.");
        }

        BufferedImage transparentSheet = OpponentIdleSprites.removeConnectedCheckerboard(sheet, 190);
        BufferedImage[][] rows = new BufferedImage[FRAME_REGIONS.length][];
        for (int row = 0; row < FRAME_REGIONS.length; row++) {
            int[] region = FRAME_REGIONS[row];
            int frameCount = region[4];
            int regionWidth = region[2] - region[0];
            int regionHeight = region[3] - region[1];
            rows[row] = new BufferedImage[frameCount];
            for (int frame = 0; frame < frameCount; frame++) {
                int left = region[0] + frame * regionWidth / frameCount;
                int right = region[0] + (frame + 1) * regionWidth / frameCount;
                BufferedImage sprite = transparentSheet.getSubimage(
                        left,
                        region[1],
                        right - left,
                        regionHeight);
                rows[row][frame] = sprite;
            }
        }
        return new BarangayOpponentSprites(rows);
    }
}
