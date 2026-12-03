import java.awt.image.BufferedImage;

final class GameplayOpponentSprites {
    final BufferedImage[] idleFrames;
    final BufferedImage[] walkFrames;
    final BufferedImage[] readyFrames;
    final BufferedImage[] swingFrames;

    private GameplayOpponentSprites(
            BufferedImage[] idleFrames,
            BufferedImage[] walkFrames,
            BufferedImage[] readyFrames,
            BufferedImage[] swingFrames) {
        this.idleFrames = idleFrames;
        this.walkFrames = walkFrames;
        this.readyFrames = readyFrames;
        this.swingFrames = swingFrames;
    }

    static GameplayOpponentSprites load() {
        BufferedImage sheet = AssetLoader.loadImage("gameplay_opponent");
        if (sheet == null) {
            throw new IllegalStateException("Could not load assets/gameplay_opponent.png");
        }

        BufferedImage transparentSheet = OpponentIdleSprites.removeConnectedCheckerboard(sheet);
        int rowHeight = sheet.getHeight() / 4;
        if (sheet.getWidth() == 0 || rowHeight == 0 || sheet.getHeight() % 4 != 0) {
            throw new IllegalStateException("The gameplay opponent sprite sheet has invalid dimensions.");
        }

        return new GameplayOpponentSprites(
            extractRow(transparentSheet, 0, rowHeight, 4),
            extractRow(transparentSheet, 1, rowHeight, 4),
            extractRow(transparentSheet, 2, rowHeight, 4),
            extractRow(transparentSheet, 3, rowHeight, 6)
        );
    }

    private static BufferedImage[] extractRow(
            BufferedImage sheet, int row, int rowHeight, int expectedFrames) {
        BufferedImage rowImage = sheet.getSubimage(
            0, row * rowHeight, sheet.getWidth(), rowHeight
        );
        BufferedImage[][] frames = AssetLoader.extractSpriteGrid(rowImage, 1, expectedFrames);
        if (frames == null || frames[0].length != expectedFrames) {
            throw new IllegalStateException(
                "Could not extract all " + expectedFrames + " frames from gameplay opponent row " + (row + 1) + "."
            );
        }
        return frames[0];
    }
}
