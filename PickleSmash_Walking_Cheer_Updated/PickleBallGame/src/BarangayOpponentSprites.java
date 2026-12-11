import java.awt.image.BufferedImage;
import java.awt.Graphics2D;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

final class BarangayOpponentSprites extends OpponentAnimationSprites {
    private static final int[][] ROW_BOUNDS = {
            { 72, 300 },
            { 72, 300 },
            { 380, 610 },
            { 380, 610 },
            { 695, 950 },
            { 695, 950 }
    };
    private static final int[][][] PINK_FRAME_BOUNDS = {
            { { 0, 159 }, { 159, 290 }, { 290, 425 }, { 425, 590 } },
            { { 610, 771 }, { 780, 906 }, { 917, 1045 }, { 1045, 1165 },
                    { 1175, 1305 }, { 1305, 1420 }, { 1420, 1536 } },
            { { 0, 131 }, { 131, 239 }, { 239, 338 }, { 338, 443 },
                    { 443, 551 }, { 551, 662 }, { 662, 800 } },
            { { 800, 945 }, { 945, 1090 }, { 1060, 1250 }, { 1250, 1390 }, { 1390, 1536 } },
            { { 0, 136 }, { 136, 263 }, { 263, 389 }, { 389, 544 },
                    { 544, 668 }, { 668, 810 } },
            { { 800, 956 }, { 956, 1084 }, { 1084, 1208 }, { 1208, 1360 }, { 1360, 1536 } }
    };
    private static final int[][][] BLUE_FRAME_BOUNDS = {
            { { 0, 152 }, { 152, 285 }, { 285, 423 }, { 423, 590 } },
            { { 640, 785 }, { 785, 916 }, { 916, 1049 }, { 1049, 1177 },
                    { 1177, 1301 }, { 1301, 1415 }, { 1415, 1536 } },
            { { 0, 130 }, { 130, 239 }, { 239, 350 }, { 350, 458 },
                    { 458, 564 }, { 564, 670 }, { 670, 790 } },
            { { 790, 947 }, { 947, 1070 }, { 1070, 1265 }, { 1265, 1384 }, { 1384, 1536 } },
            { { 0, 131 }, { 131, 269 }, { 269, 403 }, { 403, 544 },
                    { 544, 681 }, { 681, 810 } },
            { { 800, 948 }, { 948, 1091 }, { 1091, 1213 }, { 1213, 1350 }, { 1350, 1536 } }
    };
    private static final int[][] PROVINCIAL_ROW_BOUNDS = {
            { 75, 305 },
            { 395, 635 },
            { 725, 1000 }
    };
    private static final int[][][] PROVINCIAL_FRAME_BOUNDARIES = {
            {
                { 0, 152, 301, 446, 620 },
                { 660, 802, 918, 1040, 1176, 1302, 1412, 1536 },
                { 0, 134, 246, 365, 480, 594, 714, 840 },
                { 820, 1000, 1140, 1348, 1536 },
                { 0, 145, 277, 414, 557, 690, 840 },
                { 840, 1002, 1126, 1261, 1394, 1536 }
            },
            {
                { 0, 157, 302, 452, 620 },
                { 660, 794, 921, 1058, 1185, 1303, 1421, 1536 },
                { 0, 136, 246, 359, 472, 579, 691, 840 },
                { 820, 1000, 1140, 1280, 1536 },
                { 0, 153, 281, 426, 572, 706, 840 },
                { 840, 990, 1115, 1257, 1406, 1536 }
            },
            {
                { 0, 136, 277, 412, 620 },
                { 660, 822, 938, 1054, 1176, 1296, 1413, 1536 },
                { 0, 132, 261, 374, 483, 598, 724, 840 },
                { 820, 1000, 1140, 1325, 1536 },
                { 0, 144, 280, 439, 580, 715, 840 },
                { 840, 1005, 1132, 1267, 1405, 1536 }
            }
    };
    private static final int CANVAS_WIDTH = 192;
    private static final int CANVAS_HEIGHT = 256;
    private static final int CANVAS_BASELINE = 248;
    private static final int CROP_PADDING = 4;

    private static final class CleanedCrop {
        final BufferedImage image;
        final int originX;
        final int originY;
        final double coreCenterX;
        final int coreBottom;

        CleanedCrop(
                BufferedImage image, int originX, int originY, double coreCenterX, int coreBottom) {
            this.image = image;
            this.originX = originX;
            this.originY = originY;
            this.coreCenterX = coreCenterX;
            this.coreBottom = coreBottom;
        }
    }

    private BarangayOpponentSprites(BufferedImage[][] rows) {
        this(rows[0], rows[1], rows[2], rows[3], rows[4], rows[5]);
    }

    private BarangayOpponentSprites(
            BufferedImage[] idleFrames,
            BufferedImage[] walkFrames,
            BufferedImage[] readyFrames,
            BufferedImage[] smashFrames,
            BufferedImage[] serveFrames,
            BufferedImage[] hitFrames) {
        super(idleFrames, walkFrames, readyFrames, smashFrames, serveFrames, hitFrames);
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
            throw new IllegalStateException("The opponent animation sprite sheet has invalid dimensions.");
        }

        boolean provincial = assetName.startsWith("levels/provincial/opponent");
        BufferedImage transparentSheet = OpponentIdleSprites.removeConnectedCheckerboard(sheet, 190);
        if (provincial) {
            removeProvincialAnimationLabels(transparentSheet);
        } else {
            removeAnimationLabels(transparentSheet);
        }
        int[][][] frameBounds;
        int[][] frameBoundaries;
        if (assetName.endsWith("pink_pickleball_character")) {
            frameBounds = PINK_FRAME_BOUNDS;
            frameBoundaries = null;
        } else if (assetName.endsWith("chibi_paddle_game_animation")) {
            frameBounds = BLUE_FRAME_BOUNDS;
            frameBoundaries = null;
        } else if (provincial) {
            int opponentNumber = assetName.charAt(assetName.length() - 1) - '1';
            if (opponentNumber < 0 || opponentNumber >= PROVINCIAL_FRAME_BOUNDARIES.length) {
                throw new IllegalArgumentException(
                        "Unknown Provincial opponent sprite sheet: " + assetName);
            }
            frameBoundaries = PROVINCIAL_FRAME_BOUNDARIES[opponentNumber];
            frameBounds = null;
        } else {
            throw new IllegalArgumentException("Unknown Barangay opponent sprite sheet: " + assetName);
        }
        int rowCount;
        if (provincial) {
            if (frameBoundaries == null) {
                throw new IllegalStateException("Provincial opponent frame boundaries are missing.");
            }
            rowCount = frameBoundaries.length;
        } else {
            if (frameBounds == null) {
                throw new IllegalStateException("Barangay opponent frame bounds are missing.");
            }
            rowCount = frameBounds.length;
        }
        BufferedImage[][] rows = new BufferedImage[rowCount][];
        for (int row = 0; row < rowCount; row++) {
            int[] rowBounds;
            int frameCount;
            if (provincial) {
                if (frameBoundaries == null) {
                    throw new IllegalStateException("Provincial opponent frame boundaries are missing.");
                }
                rowBounds = PROVINCIAL_ROW_BOUNDS[row / 2];
                frameCount = frameBoundaries[row].length - 1;
            } else {
                if (frameBounds == null) {
                    throw new IllegalStateException("Barangay opponent frame bounds are missing.");
                }
                rowBounds = ROW_BOUNDS[row];
                frameCount = frameBounds[row].length;
            }
            rows[row] = new BufferedImage[frameCount];
            for (int frame = 0; frame < frameCount; frame++) {
                int left;
                int right;
                if (provincial) {
                    if (frameBoundaries == null) {
                        throw new IllegalStateException("Provincial opponent frame boundaries are missing.");
                    }
                    left = frameBoundaries[row][frame];
                    right = frameBoundaries[row][frame + 1];
                } else {
                    if (frameBounds == null) {
                        throw new IllegalStateException("Barangay opponent frame bounds are missing.");
                    }
                    left = frameBounds[row][frame][0];
                    right = frameBounds[row][frame][1];
                }
                int framePadding = assetName.endsWith("pink_pickleball_character")
                        && row == 5 && (frame == 2 || frame == 3) ? 6 : 0;
                rows[row][frame] = cropCenteredFrame(
                        transparentSheet,
                        Math.max(0, left - framePadding),
                        Math.min(sheet.getWidth(), right + framePadding),
                        rowBounds[0],
                        rowBounds[1],
                        provincial);
            }
        }
        return new BarangayOpponentSprites(rows);
    }

    static OpponentAnimationSprites loadProvincial(int opponentIndex) {
        if (opponentIndex < 1 || opponentIndex > 3) {
            throw new IllegalArgumentException("Provincial opponent index must be between 1 and 3.");
        }
        return load("levels/provincial/opponent" + opponentIndex);
    }

    private static void removeAnimationLabels(BufferedImage sheet) {
        for (int y = 640; y < 720; y++) {
            for (int x = 0; x < 170; x++) {
                sheet.setRGB(x, y, sheet.getRGB(x, y) & 0x00FFFFFF);
            }
            for (int x = 790; x < 960; x++) {
                sheet.setRGB(x, y, sheet.getRGB(x, y) & 0x00FFFFFF);
            }
        }
    }

    private static void removeProvincialAnimationLabels(BufferedImage sheet) {
        clearLabelArea(sheet, 0, 210, 0, 74);
        clearLabelArea(sheet, 680, 1040, 0, 74);
        clearLabelArea(sheet, 0, 325, 320, 395);
        clearLabelArea(sheet, 810, 1060, 320, 395);
        clearLabelArea(sheet, 0, 235, 650, 725);
        clearLabelArea(sheet, 825, 1070, 650, 725);
    }

    private static void clearLabelArea(
            BufferedImage sheet, int left, int right, int top, int bottom) {
        for (int y = top; y < bottom; y++) {
            for (int x = left; x < right; x++) {
                sheet.setRGB(x, y, sheet.getRGB(x, y) & 0x00FFFFFF);
            }
        }
    }

    private static BufferedImage cropCenteredFrame(
            BufferedImage sheet, int left, int right, int top, int bottom,
            boolean scaleToTarget) {
        CleanedCrop cleanedCrop = removeCropArtifacts(sheet, left, right, top, bottom);
        BufferedImage crop = cleanedCrop.image;
        int contentLeft = right;
        int contentTop = bottom;
        int contentRight = left - 1;
        int contentBottom = top - 1;
        for (int y = 0; y < crop.getHeight(); y++) {
            for (int x = 0; x < crop.getWidth(); x++) {
                if ((crop.getRGB(x, y) >>> 24) == 0) continue;
                contentLeft = Math.min(contentLeft, x + cleanedCrop.originX);
                contentTop = Math.min(contentTop, y + cleanedCrop.originY);
                contentRight = Math.max(contentRight, x + cleanedCrop.originX);
                contentBottom = Math.max(contentBottom, y + cleanedCrop.originY);
            }
        }
        if (contentRight < contentLeft || contentBottom < contentTop) {
            throw new IllegalStateException("A Barangay opponent animation frame is empty.");
        }

        contentLeft = Math.max(cleanedCrop.originX, contentLeft - CROP_PADDING);
        contentTop = Math.max(cleanedCrop.originY, contentTop - CROP_PADDING);
        contentRight = Math.min(
                cleanedCrop.originX + crop.getWidth() - 1, contentRight + CROP_PADDING);
        contentBottom = Math.min(
                cleanedCrop.originY + crop.getHeight() - 1, contentBottom + CROP_PADDING);
        int contentWidth = contentRight - contentLeft + 1;
        int contentHeight = contentBottom - contentTop + 1;
        double horizontalExtent = Math.max(
                cleanedCrop.coreCenterX - contentLeft,
                contentRight - cleanedCrop.coreCenterX + 1);
        double scale = Math.min(
                (CANVAS_WIDTH / 2.0 - 4.0) / horizontalExtent,
                (CANVAS_BASELINE - (scaleToTarget ? 10.0 : 4.0)) / contentHeight);
        if (!scaleToTarget) {
            scale = Math.min(1.0, scale);
        }
        int drawWidth = Math.max(1, (int) Math.round(contentWidth * scale));
        int drawHeight = Math.max(1, (int) Math.round(contentHeight * scale));

        BufferedImage frame = new BufferedImage(
                CANVAS_WIDTH, CANVAS_HEIGHT, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = frame.createGraphics();
        int x = (int) Math.round(CANVAS_WIDTH / 2.0
                - (cleanedCrop.coreCenterX - contentLeft) * scale);
        int y = CANVAS_BASELINE - (int) Math.round(
                (cleanedCrop.coreBottom - contentTop) * scale);
        graphics.drawImage(
                crop,
                x, y, x + drawWidth, y + drawHeight,
                contentLeft - cleanedCrop.originX,
                contentTop - cleanedCrop.originY,
                contentRight - cleanedCrop.originX + 1,
                contentBottom - cleanedCrop.originY + 1,
                null);
        graphics.dispose();
        return frame;
    }

    private static CleanedCrop removeCropArtifacts(
            BufferedImage sheet, int left, int right, int top, int bottom) {
        int width = right - left;
        int height = bottom - top;
        int[] pixels = sheet.getRGB(left, top, width, height, null, 0, width);
        boolean[] visited = new boolean[pixels.length];
        int[] component = new int[pixels.length];
        List<int[]> components = new ArrayList<>();
        List<Boolean> componentsTouchingEdge = new ArrayList<>();
        int largestSize = 0;
        int largestComponentIndex = -1;
        int[] largestBounds = null;
        ArrayDeque<Integer> queue = new ArrayDeque<>();

        for (int start = 0; start < pixels.length; start++) {
            if (visited[start] || (pixels[start] >>> 24) == 0) continue;
            queue.clear();
            queue.add(start);
            visited[start] = true;
            int size = 0;
            boolean touchesHorizontalEdge = false;
            boolean touchesVerticalEdge = false;
            int minX = width;
            int maxX = -1;
            int minY = height;
            int maxY = -1;
            while (!queue.isEmpty()) {
                int index = queue.removeFirst();
                component[size++] = index;
                int x = index % width;
                int y = index / width;
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minY = Math.min(minY, y);
                maxY = Math.max(maxY, y);
                touchesHorizontalEdge |= x == 0 || x == width - 1;
                touchesVerticalEdge |= y == 0 || y == height - 1;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        if (dx == 0 && dy == 0) continue;
                        int nextX = x + dx;
                        int nextY = y + dy;
                        if (nextX < 0 || nextX >= width || nextY < 0 || nextY >= height) continue;
                        int next = nextY * width + nextX;
                        if (!visited[next] && (pixels[next] >>> 24) != 0) {
                            visited[next] = true;
                            queue.addLast(next);
                        }
                    }
                }
            }
            int[] indices = new int[size];
            System.arraycopy(component, 0, indices, 0, size);
            components.add(indices);
            componentsTouchingEdge.add(touchesHorizontalEdge || touchesVerticalEdge);
            if (size > largestSize) {
                largestSize = size;
                largestComponentIndex = components.size() - 1;
                largestBounds = new int[] { minX, maxX, minY, maxY };
            }
        }

        for (int i = 0; i < components.size(); i++) {
            int[] indices = components.get(i);
            boolean discard = componentsTouchingEdge.get(i) && i != largestComponentIndex;
            if (discard) {
                for (int index : indices) {
                    pixels[index] &= 0x00FFFFFF;
                }
            }
        }

        int contentLeft = width;
        int contentRight = -1;
        int contentTop = height;
        int contentBottom = -1;
        for (int index = 0; index < pixels.length; index++) {
            if ((pixels[index] >>> 24) == 0) continue;
            int x = index % width;
            int y = index / width;
            contentLeft = Math.min(contentLeft, x);
            contentRight = Math.max(contentRight, x);
            contentTop = Math.min(contentTop, y);
            contentBottom = Math.max(contentBottom, y);
        }
        if (contentRight < contentLeft || contentBottom < contentTop || largestBounds == null) {
            throw new IllegalStateException("A Barangay opponent animation frame is empty.");
        }

        int cropWidth = contentRight - contentLeft + 1;
        int cropHeight = contentBottom - contentTop + 1;
        int[] trimmedPixels = new int[cropWidth * cropHeight];
        for (int y = 0; y < cropHeight; y++) {
            System.arraycopy(pixels, (contentTop + y) * width + contentLeft,
                    trimmedPixels, y * cropWidth, cropWidth);
        }
        BufferedImage cleaned = new BufferedImage(cropWidth, cropHeight, BufferedImage.TYPE_INT_ARGB);
        cleaned.setRGB(0, 0, cropWidth, cropHeight, trimmedPixels, 0, cropWidth);
        return new CleanedCrop(
                cleaned,
                left + contentLeft,
                top + contentTop,
                left + (largestBounds[0] + largestBounds[1] + 1) / 2.0,
                top + largestBounds[3]);
    }
}
