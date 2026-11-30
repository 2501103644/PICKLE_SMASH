import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class MapAssetRegistry {
    private static final Map<String, String> ASSET_PATHS;
    private static final Map<String, Integer> CHARACTER_ROWS;

    static {
        Map<String, String> paths = new LinkedHashMap<>();
        paths.put("training_building", "Sprites/Atlas_01/A01_Sprite_004.png");
        paths.put("barangay_hall", "Sprites/Atlas_01/A01_Sprite_001.png");
        paths.put("city_level_complex", "Sprites/Atlas_01/A01_Sprite_003.png");
        paths.put("provincial_pavilion", "provincial_government_hall.png");
        paths.put("sari_sari_shop", "Sprites/Atlas_01/A01_Sprite_007.png");
        paths.put("fountain", "Sprites/Atlas_01/A01_Sprite_008.png");
        paths.put("church", "Sprites/Atlas_03/A03_Sprite_005.png");
        paths.put("house_red_roof", "Sprites/Atlas_03/A03_Sprite_006.png");
        paths.put("house_blue_roof", "Sprites/Atlas_01/A01_Sprite_016.png");
        paths.put("wooden_house", "Sprites/Atlas_03/A03_Sprite_012.png");
        paths.put("office_tower", "Sprites/Atlas_01/A01_Sprite_015.png");
        paths.put("tree_large", "Sprites/Atlas_03/A03_Sprite_060.png");
        paths.put("palm_tree", "Sprites/Atlas_03/A03_Sprite_062.png");
        paths.put("street_lamp", "Sprites/Atlas_01/A01_Sprite_077.png");
        paths.put("bench", "Sprites/Atlas_01/A01_Sprite_105.png");
        paths.put("road_straight", "Sprites/Atlas_02/A02_Sprite_015.png");
        paths.put("road_vertical", "Sprites/Atlas_02/A02_Sprite_017.png");
        paths.put("road_corner", "Sprites/Atlas_02/A02_Sprite_018.png");
        paths.put("road_intersection", "Sprites/Atlas_02/A02_Sprite_024.png");
        paths.put("grass_tile", "Sprites/Atlas_02/A02_Sprite_001.png");
        paths.put("grass_tile_alt", "Sprites/Atlas_02/A02_Sprite_009.png");
        paths.put("sidewalk_tile", "Sprites/Atlas_02/A02_Sprite_004.png");
        paths.put("dirt_tile", "Sprites/Atlas_02/A02_Sprite_003.png");
        paths.put("water_tile", "Sprites/Atlas_03/A03_Sprite_121.png");
        paths.put("bridge", "Sprites/Atlas_03/A03_Sprite_121.png");
        paths.put("waterfall", "Sprites/Atlas_03/A03_Sprite_121.png");
        paths.put("crop_rows", "Sprites/Atlas_03/A03_Sprite_033.png");
        paths.put("street_sign", "Sprites/Atlas_01/A01_Sprite_090.png");
        paths.put("fence", "Sprites/Atlas_01/A01_Sprite_094.png");
        paths.put("fence_short", "Sprites/Atlas_01/A01_Sprite_094.png");
        paths.put("fence_shorter", "Sprites/Atlas_01/A01_Sprite_094.png");
        paths.put("fence_birds_eye", "Sprites/Atlas_03/A03_Sprite_117.png");
        paths.put("flower_patch", "Sprites/Atlas_03/A03_Sprite_079.png");
        paths.put("flower_bush", "Sprites/Atlas_03/A03_Sprite_073.png");
        paths.put("flower_planter", "Sprites/Atlas_01/A01_Sprite_147.png");
        paths.put("flower_planter_round", "Sprites/Atlas_01/A01_Sprite_159.png");
        paths.put("bush_hedge", "Sprites/Atlas_03/A03_Sprite_068.png");
        paths.put("bush_round", "Sprites/Atlas_03/A03_Sprite_069.png");
        paths.put("bush_flowering", "Sprites/Atlas_03/A03_Sprite_070.png");
        paths.put("bush_small", "Sprites/Atlas_03/A03_Sprite_071.png");
        paths.put("bush_wide", "Sprites/Atlas_03/A03_Sprite_072.png");
        paths.put("bush_long", "Sprites/Atlas_03/A03_Sprite_074.png");
        paths.put("bush_low", "Sprites/Atlas_03/A03_Sprite_076.png");
        paths.put("bush_long_flowering", "Sprites/Atlas_03/A03_Sprite_077.png");
        paths.put("npc_blue_headband", "characters/npc_idle_sheet.png");
        paths.put("npc_pink_athlete", "characters/npc_idle_sheet.png");
        paths.put("npc_glasses_backpack", "characters/npc_idle_sheet.png");
        paths.put("npc_purple_cap", "characters/npc_idle_sheet.png");
        paths.put(MapLayoutStore.PLAYER_CHARACTER_ASSET_KEY, "character/player_walk_sheet.png");
        ASSET_PATHS = Collections.unmodifiableMap(paths);

        Map<String, Integer> rows = new LinkedHashMap<>();
        rows.put("npc_blue_headband", 0);
        rows.put("npc_pink_athlete", 1);
        rows.put("npc_glasses_backpack", 2);
        rows.put("npc_purple_cap", 3);
        CHARACTER_ROWS = Collections.unmodifiableMap(rows);
    }

    private final Map<String, BufferedImage> images = new LinkedHashMap<>();
    private final Map<String, BufferedImage[]> animations = new LinkedHashMap<>();

    public MapAssetRegistry() {
        Map<String, BufferedImage> loadedByPath = new LinkedHashMap<>();
        Set<String> missingPaths = new HashSet<>();
        for (Map.Entry<String, String> entry : ASSET_PATHS.entrySet()) {
            String resource = "provincial_pavilion".equals(entry.getKey())
                ? "provincial_government_hall"
                : "map/" + entry.getValue();
            BufferedImage image = loadedByPath.get(resource);
            boolean missing = missingPaths.contains(resource);
            if (image == null) {
                image = AssetLoader.loadImage(resource);
                if (image == null) {
                    missing = true;
                    missingPaths.add(resource);
                    System.err.println("[MapAssetRegistry] Missing assets/" + resource
                        + "; using a visible placeholder for '" + entry.getKey() + "'.");
                    image = createMissingAssetPlaceholder(entry.getKey());
                }
                loadedByPath.put(resource, image);
            }
            if ("fence_short".equals(entry.getKey()) || "fence_shorter".equals(entry.getKey())) {
                int targetWidth = "fence_short".equals(entry.getKey()) ? 50 : 32;
                int width = Math.min(targetWidth, image.getWidth());
                int x = Math.min(30, image.getWidth() - width);
                image = image.getSubimage(x, 0, width, image.getHeight());
            }
            Integer characterRow = CHARACTER_ROWS.get(entry.getKey());
            if (characterRow != null && !missing) {
                BufferedImage[] frames = extractCharacterFrames(image, characterRow);
                animations.put(entry.getKey(), frames);
                image = frames[0];
            } else if (MapLayoutStore.PLAYER_CHARACTER_ASSET_KEY.equals(entry.getKey()) && !missing) {
                BufferedImage[] frames = PickleSmashCityMap.extractPlayerIdleFrames(image);
                for (int i = 0; i < frames.length; i++) {
                    frames[i] = AssetLoader.tintRedJersey(frames[i], new Color(220, 38, 38));
                }
                animations.put(entry.getKey(), frames);
                image = frames[0];
            }
            images.put(entry.getKey(), image);
        }
    }

    public BufferedImage get(String key) {
        BufferedImage image = images.get(key);
        if (image == null) {
            throw new IllegalArgumentException("Unknown map asset key: " + key);
        }
        return image;
    }

    public BufferedImage getFrame(String key, long timeMillis) {
        BufferedImage[] frames = animations.get(key);
        if (frames == null) {
            return get(key);
        }
        int frameIndex = (int) Math.floorMod(timeMillis / 180L, frames.length);
        return frames[frameIndex];
    }

    public boolean isAnimated(String key) {
        return animations.containsKey(key);
    }

    public boolean isNpcCharacter(String key) {
        return CHARACTER_ROWS.containsKey(key);
    }

    public String getNpcDisplayName(String key) {
        switch (key) {
            case "npc_blue_headband":
                return "Coach Rey";
            case "npc_pink_athlete":
                return "Coach Crizy";
            case "npc_glasses_backpack":
                return "Coach Jay";
            case "npc_purple_cap":
                return "Coach Z";
            default:
                return "";
        }
    }

    public List<String> getCharacterAssetKeys() {
        return new ArrayList<>(CHARACTER_ROWS.keySet());
    }

    public Map<String, String> getAssetPaths() {
        return ASSET_PATHS;
    }

    private static BufferedImage[] extractCharacterFrames(BufferedImage sheet, int row) {
        int[] rowBoundaries = {0, 205, 407, 600, sheet.getHeight()};
        int cellY = rowBoundaries[row];
        int nextCellY = rowBoundaries[row + 1];
        BufferedImage[] frames = new BufferedImage[8];
        boolean removeCheckerboard = isOpaque(sheet);
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxX = -1;
        int maxY = -1;

        for (int column = 0; column < frames.length; column++) {
            int cellX = column * sheet.getWidth() / frames.length;
            int nextCellX = (column + 1) * sheet.getWidth() / frames.length;
            BufferedImage frame = new BufferedImage(
                nextCellX - cellX, nextCellY - cellY, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = frame.createGraphics();
            g.drawImage(sheet, 0, 0, frame.getWidth(), frame.getHeight(),
                    cellX, cellY, nextCellX, nextCellY, null);
            g.dispose();
            if (removeCheckerboard) {
                removeConnectedCheckerboard(frame);
            }
            frames[column] = frame;

            for (int y = 0; y < frame.getHeight(); y++) {
                for (int x = 0; x < frame.getWidth(); x++) {
                    if ((frame.getRGB(x, y) >>> 24) != 0) {
                        minX = Math.min(minX, x);
                        minY = Math.min(minY, y);
                        maxX = Math.max(maxX, x);
                        maxY = Math.max(maxY, y);
                    }
                }
            }
        }

        if (maxX < minX || maxY < minY) {
            throw new IllegalArgumentException("No character pixels found in NPC sprite sheet row " + row + ".");
        }

        BufferedImage[] croppedFrames = new BufferedImage[frames.length];
        for (int i = 0; i < frames.length; i++) {
            croppedFrames[i] = frames[i].getSubimage(minX, minY, maxX - minX + 1, maxY - minY + 1);
        }
        return croppedFrames;
    }

    private static boolean isOpaque(BufferedImage image) {
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if ((image.getRGB(x, y) >>> 24) != 255) {
                    return false;
                }
            }
        }
        return true;
    }

    private static void removeConnectedCheckerboard(BufferedImage image) {
        int width = image.getWidth();
        int height = image.getHeight();
        boolean[] visited = new boolean[width * height];
        int[] queue = new int[width * height];
        int head = 0;
        int tail = 0;

        for (int x = 0; x < width; x++) {
            tail = enqueueBackground(image, x, 0, visited, queue, tail);
            tail = enqueueBackground(image, x, height - 1, visited, queue, tail);
        }
        for (int y = 1; y < height - 1; y++) {
            tail = enqueueBackground(image, 0, y, visited, queue, tail);
            tail = enqueueBackground(image, width - 1, y, visited, queue, tail);
        }

        while (head < tail) {
            int index = queue[head++];
            int x = index % width;
            int y = index / width;
            image.setRGB(x, y, 0);
            if (x > 0) tail = enqueueBackground(image, x - 1, y, visited, queue, tail);
            if (x + 1 < width) tail = enqueueBackground(image, x + 1, y, visited, queue, tail);
            if (y > 0) tail = enqueueBackground(image, x, y - 1, visited, queue, tail);
            if (y + 1 < height) tail = enqueueBackground(image, x, y + 1, visited, queue, tail);
        }
    }

    private static int enqueueBackground(
            BufferedImage image, int x, int y, boolean[] visited, int[] queue, int tail) {
        int width = image.getWidth();
        int index = y * width + x;
        if (visited[index]) {
            return tail;
        }
        visited[index] = true;
        if (isCheckerboardPixel(image.getRGB(x, y))) {
            queue[tail++] = index;
        }
        return tail;
    }

    private static boolean isCheckerboardPixel(int argb) {
        int red = (argb >>> 16) & 0xFF;
        int green = (argb >>> 8) & 0xFF;
        int blue = argb & 0xFF;
        return Math.min(red, Math.min(green, blue)) >= 180
                && Math.max(red, Math.max(green, blue))
                    - Math.min(red, Math.min(green, blue)) <= 16;
    }

    private static BufferedImage createMissingAssetPlaceholder(String key) {
        BufferedImage image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setColor(new Color(190, 30, 65));
        g.fillRect(0, 0, 64, 64);
        g.setColor(Color.BLACK);
        g.drawRect(0, 0, 63, 63);
        g.setColor(Color.WHITE);
        g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 9));
        g.drawString("MISSING", 4, 29);
        g.drawString(key.length() > 10 ? key.substring(0, 10) : key, 4, 43);
        g.dispose();
        return image;
    }
}
