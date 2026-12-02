import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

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
        BufferedImage sheet = AssetLoader.loadImage("gameplay_ball_animation");
        if (sheet == null) {
            throw new IllegalStateException("Could not load assets/gameplay_ball_animation.png");
        }
        if (sheet.getWidth() < 8) {
            throw new IllegalStateException("The gameplay ball sprite sheet has invalid dimensions.");
        }

        List<int[]> rows = findContentRows(sheet);
        if (rows.isEmpty()) {
            throw new IllegalStateException("Could not find flight frames in the gameplay ball sprite sheet.");
        }
        int[] flightRow = rows.get(0);
        BufferedImage[] flightFrames = new BufferedImage[8];
        for (int column = 0; column < flightFrames.length; column++) {
            int left = (int) Math.round((double) column * sheet.getWidth() / flightFrames.length);
            int right = (int) Math.round((double) (column + 1) * sheet.getWidth() / flightFrames.length);
            BufferedImage cell = sheet.getSubimage(
                left, flightRow[0], right - left, flightRow[1] - flightRow[0] + 1
            );
            flightFrames[column] = cropToContent(cell);
        }
        int impactLeft = sheet.getWidth() * 52 / 100;
        int impactTop = sheet.getHeight() * 49 / 100;
        int impactWidth = sheet.getWidth() * 16 / 100;
        int impactHeight = sheet.getHeight() * 24 / 100;
        BufferedImage impactFrame = cropToContent(sheet.getSubimage(
            impactLeft, impactTop, impactWidth, impactHeight
        ));
        return new GameplayBallSprites(flightFrames[0], flightFrames, impactFrame);
    }

    private static List<int[]> findContentRows(BufferedImage sheet) {
        List<int[]> rows = new ArrayList<>();
        int start = -1;
        for (int y = 0; y < sheet.getHeight(); y++) {
            int count = 0;
            for (int x = 0; x < sheet.getWidth(); x++) {
                if (((sheet.getRGB(x, y) >>> 24) & 0xFF) > 20) {
                    count++;
                }
            }
            if (count >= 4) {
                if (start < 0) {
                    start = y;
                }
            } else if (start >= 0) {
                appendRow(rows, start, y - 1);
                start = -1;
            }
        }
        if (start >= 0) {
            appendRow(rows, start, sheet.getHeight() - 1);
        }
        return rows;
    }

    private static void appendRow(List<int[]> rows, int start, int end) {
        if (end - start + 1 < 12) {
            return;
        }
        if (!rows.isEmpty() && start - rows.get(rows.size() - 1)[1] <= 16) {
            rows.get(rows.size() - 1)[1] = end;
        } else {
            rows.add(new int[] {start, end});
        }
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
