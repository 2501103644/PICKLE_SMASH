import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

final class GameplayOpponentSprites extends OpponentAnimationSprites {
    private static final int IDLE = 0;
    private static final int WALK_RIGHT = 1;
    private static final int WALK_LEFT = 2;
    private static final int SMASH = 3;
    private static final int SERVE = 4;
    private static final int HIT = 5;

    private static final int REFERENCE_WIDTH = 1536;
    private static final int REFERENCE_HEIGHT = 1024;
    private static final int[][] FRAME_CENTERS = {
            { 83, 227, 369, 513 },
            { 690, 832, 971, 1100, 1224, 1344, 1463 },
            { 72, 196, 314, 433, 551, 669, 789 },
            { 937, 1083, 1247, 1449 },
            { 79, 211, 341, 489, 637, 774 },
            { 929, 1062, 1190, 1320, 1458 }
    };
    private static final int[][] FRAME_VERTICAL_BOUNDS = {
            { 80, 325 },
            { 80, 325 },
            { 370, 650 },
            { 370, 650 },
            { 705, 1010 },
            { 705, 1010 }
    };
    private static GameplayOpponentSprites cached;

    final BufferedImage[] walkRightFrames;
    final BufferedImage[] walkLeftFrames;
    final BufferedImage[] swingFrames;

    private static final class Component {
        final int strip;
        final int frame;
        final boolean splitAcrossFrames;

        Component(int strip, int frame, boolean splitAcrossFrames) {
            this.strip = strip;
            this.frame = frame;
            this.splitAcrossFrames = splitAcrossFrames;
        }
    }

    private GameplayOpponentSprites(BufferedImage[][] strips) {
        this(
                strips[IDLE],
                strips[WALK_RIGHT],
                strips[WALK_LEFT],
                strips[IDLE],
                strips[SMASH],
                strips[SERVE],
                strips[HIT]);
    }

    private GameplayOpponentSprites(
            BufferedImage[] idleFrames,
            BufferedImage[] walkRightFrames,
            BufferedImage[] walkLeftFrames,
            BufferedImage[] readyFrames,
            BufferedImage[] smashFrames,
            BufferedImage[] serveFrames,
            BufferedImage[] hitFrames) {
        super(
                idleFrames,
                walkLeftFrames,
                readyFrames,
                smashFrames,
                serveFrames,
                hitFrames);
        this.walkRightFrames = walkRightFrames;
        this.walkLeftFrames = walkLeftFrames;
        swingFrames = hitFrames;
    }

    static synchronized GameplayOpponentSprites load() {
        if (cached != null) return cached;

        BufferedImage sheet = AssetLoader.loadImage("gameplay_opponent");
        if (sheet == null) {
            throw new IllegalStateException("Could not load assets/gameplay_opponent.png");
        }
        cached = fromImage(sheet);
        return cached;
    }

    static GameplayOpponentSprites fromImage(BufferedImage sheet) {
        if (sheet == null) {
            throw new IllegalArgumentException("An opponent animation sheet is required.");
        }
        if (sheet.getWidth() == REFERENCE_WIDTH && sheet.getHeight() == REFERENCE_HEIGHT) {
            BufferedImage transparentSheet = OpponentIdleSprites.removeConnectedCheckerboard(sheet);
            return new GameplayOpponentSprites(extractStrips(transparentSheet));
        }
        if (sheet.getWidth() != 1344 || sheet.getHeight() != 756) {
            throw new IllegalStateException(
                    "The opponent sprite sheet must be 1536 by 1024 or 1344 by 756 pixels.");
        }

        BufferedImage transparentSheet =
                OpponentIdleSprites.removeConnectedWhiteFringe(sheet);
        int rowHeight = transparentSheet.getHeight() / 4;
        BufferedImage[] idleFrames = extractRow(transparentSheet, 0, rowHeight, 4);
        BufferedImage[] walkFrames = extractRow(transparentSheet, 1, rowHeight, 4);
        BufferedImage[] readyFrames = extractRow(transparentSheet, 2, rowHeight, 4);
        BufferedImage[] swingFrames = extractRow(transparentSheet, 3, rowHeight, 6);
        return new GameplayOpponentSprites(
                idleFrames, walkFrames, walkFrames, readyFrames, swingFrames, readyFrames, swingFrames);
    }

    BufferedImage[] walkFrames(boolean movingRight) {
        return movingRight ? walkRightFrames : walkLeftFrames;
    }

    private static BufferedImage[] extractRow(
            BufferedImage sheet, int row, int rowHeight, int expectedFrames) {
        BufferedImage rowImage = sheet.getSubimage(
                0, row * rowHeight, sheet.getWidth(), rowHeight);
        BufferedImage[][] frames = AssetLoader.extractSpriteGrid(rowImage, 1, expectedFrames);
        if (frames == null || frames[0].length != expectedFrames) {
            throw new IllegalStateException(
                    "Could not extract all " + expectedFrames + " frames from gameplay opponent row "
                            + (row + 1) + ".");
        }
        return frames[0];
    }

    private static BufferedImage[][] extractStrips(BufferedImage sheet) {
        int width = sheet.getWidth();
        int height = sheet.getHeight();
        int pixelCount = width * height;
        int[] pixels = sheet.getRGB(0, 0, width, height, null, 0, width);
        int[] labels = new int[pixelCount];
        int[] queue = new int[pixelCount];
        List<Component> components = new ArrayList<>();

        for (int start = 0; start < pixelCount; start++) {
            if ((pixels[start] >>> 24) == 0 || labels[start] != 0) continue;

            int componentId = components.size() + 1;
            int head = 0;
            int tail = 0;
            int minX = width;
            int maxX = -1;
            int minY = height;
            int maxY = -1;
            int count = 0;
            long totalX = 0;
            long totalY = 0;
            queue[tail++] = start;
            labels[start] = componentId;

            while (head < tail) {
                int index = queue[head++];
                int x = index % width;
                int y = index / width;
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minY = Math.min(minY, y);
                maxY = Math.max(maxY, y);
                totalX += x;
                totalY += y;
                count++;

                for (int yOffset = -1; yOffset <= 1; yOffset++) {
                    int neighborY = y + yOffset;
                    if (neighborY < 0 || neighborY >= height) continue;
                    for (int xOffset = -1; xOffset <= 1; xOffset++) {
                        if (xOffset == 0 && yOffset == 0) continue;
                        int neighborX = x + xOffset;
                        if (neighborX < 0 || neighborX >= width) continue;
                        int neighbor = neighborY * width + neighborX;
                        if ((pixels[neighbor] >>> 24) == 0 || labels[neighbor] != 0) continue;
                        labels[neighbor] = componentId;
                        queue[tail++] = neighbor;
                    }
                }
            }

            int strip = findStrip(totalX / (double) count, totalY / (double) count);
            int frame = strip < 0 ? -1
                    : findNearestFrame(totalX / (double) count, FRAME_CENTERS[strip]);
            boolean split = strip == HIT && maxX - minX > 200;
            components.add(new Component(strip, frame, split));
        }

        int[][] maxFrameDistances = new int[FRAME_CENTERS.length][];
        int[][] framePixelCounts = new int[FRAME_CENTERS.length][];
        for (int strip = 0; strip < FRAME_CENTERS.length; strip++) {
            maxFrameDistances[strip] = new int[FRAME_CENTERS[strip].length];
            framePixelCounts[strip] = new int[FRAME_CENTERS[strip].length];
        }

        for (int index = 0; index < pixelCount; index++) {
            int componentId = labels[index];
            if (componentId == 0) continue;
            Component component = components.get(componentId - 1);
            if (component.strip < 0) continue;

            int x = index % width;
            int frame = component.splitAcrossFrames
                    ? findNearestFrame(x, FRAME_CENTERS[component.strip])
                    : component.frame;
            int distance = Math.abs(x - FRAME_CENTERS[component.strip][frame]);
            maxFrameDistances[component.strip][frame] =
                    Math.max(maxFrameDistances[component.strip][frame], distance);
            framePixelCounts[component.strip][frame]++;
        }

        BufferedImage[][] strips = new BufferedImage[FRAME_CENTERS.length][];
        for (int strip = 0; strip < strips.length; strip++) {
            strips[strip] = new BufferedImage[FRAME_CENTERS[strip].length];
            int stripWidth = 0;
            for (int frame = 0; frame < FRAME_CENTERS[strip].length; frame++) {
                if (framePixelCounts[strip][frame] == 0) {
                    throw new IllegalStateException(
                            "A gameplay opponent animation frame could not be extracted.");
                }
                stripWidth = Math.max(
                        stripWidth, maxFrameDistances[strip][frame] * 2 + 9);
            }
            int stripHeight = FRAME_VERTICAL_BOUNDS[strip][1]
                    - FRAME_VERTICAL_BOUNDS[strip][0];
            for (int frame = 0; frame < strips[strip].length; frame++) {
                strips[strip][frame] = new BufferedImage(
                        stripWidth, stripHeight, BufferedImage.TYPE_INT_ARGB);
            }
        }

        for (int index = 0; index < pixelCount; index++) {
            int componentId = labels[index];
            if (componentId == 0) continue;
            Component component = components.get(componentId - 1);
            if (component.strip < 0) continue;

            int x = index % width;
            int y = index / width;
            int strip = component.strip;
            int frame = component.splitAcrossFrames
                    ? findNearestFrame(x, FRAME_CENTERS[strip])
                    : component.frame;
            int frameX = strips[strip][frame].getWidth() / 2
                    + x - FRAME_CENTERS[strip][frame];
            int frameY = y - FRAME_VERTICAL_BOUNDS[strip][0];
            if (frameX < 0 || frameX >= strips[strip][frame].getWidth()
                    || frameY < 0 || frameY >= strips[strip][frame].getHeight()) {
                throw new IllegalStateException(
                        "A gameplay opponent animation frame extends beyond its crop bounds: "
                                + "strip=" + strip + ", frame=" + frame + ", source=("
                                + x + "," + y + "), crop=(" + frameX + "," + frameY + ").");
            }
            strips[strip][frame].setRGB(frameX, frameY, pixels[index]);
        }
        return strips;
    }

    private static int findStrip(double centerX, double centerY) {
        if (centerY >= 80 && centerY < 325) return centerX < 601 ? IDLE : WALK_RIGHT;
        if (centerY >= 400 && centerY < 650) return centerX < 855 ? WALK_LEFT : SMASH;
        if (centerY >= 735 && centerY < 1005) return centerX < 853 ? SERVE : HIT;
        return -1;
    }

    private static int findNearestFrame(double x, int[] frameCenters) {
        int nearestFrame = 0;
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (int frame = 0; frame < frameCenters.length; frame++) {
            double distance = Math.abs(x - frameCenters[frame]);
            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearestFrame = frame;
            }
        }
        return nearestFrame;
    }
}
