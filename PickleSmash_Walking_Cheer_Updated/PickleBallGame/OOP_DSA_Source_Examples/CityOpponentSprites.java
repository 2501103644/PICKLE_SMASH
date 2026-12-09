import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

// OOP - Inheritance: City sprites reuse the shared opponent-animation base type.
final class CityOpponentSprites extends OpponentAnimationSprites {
    private static final int[][] ROW_BOUNDS = {
            { 52, 220 },
            { 292, 460 },
            { 538, 768 }
    };
    private static final int[][] SECTION_BOUNDS = {
            { 0, 440, 4 },
            { 488, 1152, 7 },
            { 0, 602, 7 },
            { 600, 1152, 5 },
            { 0, 612, 6 },
            { 620, 1152, 5 }
    };
    private static final int[][] SMASH_FRAME_BOUNDS = {
            { 600, 700, 810, 925, 1035, 1152 },
            { 600, 725, 840, 955, 1060, 1152 },
            { 600, 750, 880, 1020, 1152 }
    };
    private static final int[][] HIT_FRAME_BOUNDS = {
            { 620, 720, 820, 920, 1025, 1152 },
            { 620, 730, 835, 940, 1045, 1152 },
            { 620, 730, 835, 940, 1045, 1152 }
    };
    private static final int CANVAS_WIDTH = 192;
    private static final int CANVAS_HEIGHT = 256;
    private static final int CANVAS_BASELINE = 248;
    private static final int EDGE_ARTIFACT_MARGIN = 18;

    private CityOpponentSprites(BufferedImage[][] rows) {
        super(rows[0], rows[1], rows[2], rows[3], rows[4], rows[5]);
    }

    static CityOpponentSprites load(int opponentIndex) {
        if (opponentIndex < 1 || opponentIndex > 3) {
            throw new IllegalArgumentException("City opponent index must be between 1 and 3.");
        }
        BufferedImage sheet = AssetLoader.loadImage("levels/city/opponent" + opponentIndex);
        if (sheet == null) {
            throw new IllegalStateException(
                    "Could not load assets/levels/city/opponent" + opponentIndex + ".png");
        }
        if (sheet.getWidth() != 1152 || sheet.getHeight() != 768) {
            throw new IllegalStateException("A City opponent sprite sheet has invalid dimensions.");
        }

        BufferedImage transparentSheet = opponentIndex == 3
                ? OpponentIdleSprites.removeConnectedCheckerboard(sheet)
                : sheet;
        BufferedImage[][] rows = new BufferedImage[6][];
        for (int row = 0; row < SECTION_BOUNDS.length; row++) {
            int[] section = SECTION_BOUNDS[row];
            int frameCount = row == 3 && opponentIndex == 3 ? 4 : section[2];
            int rowTop = ROW_BOUNDS[row / 2][0];
            int rowBottom = ROW_BOUNDS[row / 2][1];
            int boundaryTop = row >= 3 ? rowTop + (rowBottom - rowTop) / 2 : rowTop;
            int[] bounds;
            if (row == 3) {
                bounds = SMASH_FRAME_BOUNDS[opponentIndex - 1];
            } else if (row == 5) {
                bounds = HIT_FRAME_BOUNDS[opponentIndex - 1];
            } else {
                bounds = findFrameBounds(
                        transparentSheet, section[0], section[1], frameCount,
                        boundaryTop, rowBottom);
            }
            rows[row] = new BufferedImage[frameCount];
            for (int frame = 0; frame < frameCount; frame++) {
                rows[row][frame] = cropFrame(
                        transparentSheet, bounds[frame], bounds[frame + 1],
                        rowTop, rowBottom, row == 3 || row == 5);
            }
        }
        return new CityOpponentSprites(rows);
    }

    private static int[] findFrameBounds(
            BufferedImage sheet, int start, int end, int frameCount, int top, int bottom) {
        int[] bounds = new int[frameCount + 1];
        bounds[0] = start;
        bounds[frameCount] = end;
        int nominalWidth = (end - start) / frameCount;
        int searchRadius = Math.max(12, Math.min(36, nominalWidth / 3));
        for (int frame = 1; frame < frameCount; frame++) {
            int nominal = start + (int) Math.round((end - start) * frame / (double) frameCount);
            int searchStart = Math.max(bounds[frame - 1] + 8, nominal - searchRadius);
            int searchEnd = Math.min(end - (frameCount - frame) * 8, nominal + searchRadius);
            int bestX = nominal;
            int lowestOccupancy = Integer.MAX_VALUE;
            for (int x = searchStart; x <= searchEnd; x++) {
                int occupancy = 0;
                for (int y = top; y < bottom; y++) {
                    if ((sheet.getRGB(x, y) >>> 24) != 0) occupancy++;
                }
                if (occupancy < lowestOccupancy) {
                    lowestOccupancy = occupancy;
                    bestX = x;
                }
            }
            bounds[frame] = bestX;
        }
        return bounds;
    }

    private static BufferedImage cropFrame(
            BufferedImage sheet, int left, int right, int top, int bottom,
            boolean trimSideArtifacts) {
        int width = right - left;
        int height = bottom - top;
        int[] pixels = sheet.getRGB(left, top, width, height, null, 0, width);
        if (trimSideArtifacts) {
            int edgePadding = Math.min(8, width / 12);
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < edgePadding; x++) {
                    pixels[y * width + x] &= 0x00FFFFFF;
                    pixels[y * width + width - 1 - x] &= 0x00FFFFFF;
                }
            }
        }
        int coreSize = 0;
        boolean[] visited = new boolean[pixels.length];
        int[] componentLabels = new int[pixels.length];
        int[] queue = new int[pixels.length];
        List<Boolean> componentTouchesSide = new ArrayList<>();
        int largestComponentId = 0;
        double coreCenterX = width / 2.0;
        int coreBottom = height - 1;
        for (int start = 0; start < pixels.length; start++) {
            if (visited[start] || (pixels[start] >>> 24) == 0) continue;
            int head = 0;
            int tail = 0;
            int size = 0;
            int minX = width;
            int maxX = -1;
            int maxY = -1;
            boolean touchesSide = false;
            int componentId = componentTouchesSide.size() + 1;
            queue[tail++] = start;
            visited[start] = true;
            while (head < tail) {
                int index = queue[head++];
                componentLabels[index] = componentId;
                size++;
                int x = index % width;
                int y = index / width;
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                maxY = Math.max(maxY, y);
                touchesSide |= x == 0 || x == width - 1;
                if (x > 0) tail = enqueueAlpha(pixels, visited, queue, tail, index - 1);
                if (x + 1 < width) tail = enqueueAlpha(pixels, visited, queue, tail, index + 1);
                if (y > 0) tail = enqueueAlpha(pixels, visited, queue, tail, index - width);
                if (y + 1 < height) tail = enqueueAlpha(pixels, visited, queue, tail, index + width);
            }
            componentTouchesSide.add(touchesSide);
            if (size > coreSize) {
                coreSize = size;
                largestComponentId = componentId;
                coreCenterX = (minX + maxX + 1) / 2.0;
                coreBottom = maxY;
            }
        }

        for (int index = 0; index < pixels.length; index++) {
            int componentId = componentLabels[index];
            if (componentId > 0 && componentId != largestComponentId
                    && componentTouchesSide.get(componentId - 1)) {
                pixels[index] &= 0x00FFFFFF;
            }
        }

        int contentLeft = width;
        int contentTop = height;
        int contentRight = -1;
        int contentBottom = -1;
        for (int index = 0; index < pixels.length; index++) {
            if ((pixels[index] >>> 24) == 0) continue;
            contentLeft = Math.min(contentLeft, index % width);
            contentRight = Math.max(contentRight, index % width);
            contentTop = Math.min(contentTop, index / width);
            contentBottom = Math.max(contentBottom, index / width);
        }
        if (contentRight < contentLeft || contentBottom < contentTop || coreSize == 0) {
            throw new IllegalStateException("A City opponent animation frame is empty.");
        }

        int contentWidth = contentRight - contentLeft + 1;
        int contentHeight = contentBottom - contentTop + 1;
        double maxExtent = Math.max(
                coreCenterX - contentLeft,
                contentRight - coreCenterX + 1);
        double scale = Math.min(
                (CANVAS_WIDTH / 2.0 - 4.0) / maxExtent,
                (CANVAS_BASELINE - 10.0) / contentHeight);
        int drawWidth = Math.max(1, (int) Math.round(contentWidth * scale));
        int drawHeight = Math.max(1, (int) Math.round(contentHeight * scale));
        int destinationX = (int) Math.round(
                CANVAS_WIDTH / 2.0 - (coreCenterX - contentLeft) * scale);
        int destinationY = CANVAS_BASELINE - (int) Math.round(
                (coreBottom - contentTop) * scale);

        BufferedImage cleanedCrop = new BufferedImage(
                width, height, BufferedImage.TYPE_INT_ARGB);
        cleanedCrop.setRGB(0, 0, width, height, pixels, 0, width);
        BufferedImage frame = new BufferedImage(
                CANVAS_WIDTH, CANVAS_HEIGHT, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = frame.createGraphics();
        graphics.drawImage(
                cleanedCrop,
                destinationX, destinationY, destinationX + drawWidth, destinationY + drawHeight,
                contentLeft, contentTop, contentRight + 1, contentBottom + 1,
                null);
        graphics.dispose();
        for (int y = 0; y < CANVAS_HEIGHT; y++) {
            for (int x = 0; x < EDGE_ARTIFACT_MARGIN; x++) {
                frame.setRGB(x, y, 0);
                frame.setRGB(CANVAS_WIDTH - 1 - x, y, 0);
            }
        }
        return frame;
    }

    private static int enqueueAlpha(
            int[] pixels, boolean[] visited, int[] queue, int tail, int index) {
        if (visited[index] || (pixels[index] >>> 24) == 0) return tail;
        visited[index] = true;
        queue[tail] = index;
        return tail + 1;
    }
}
