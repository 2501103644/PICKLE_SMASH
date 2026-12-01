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
    private static final Map<String, int[]> TOWN_ANIMATION_COMPONENTS;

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
        addTownAsset(paths, 1, "town_tree_large_1");
        addTownAsset(paths, 2, "town_tree_large_2");
        addTownAsset(paths, 3, "town_tree_large_3");
        addTownAsset(paths, 4, "town_tree_small_1");
        addTownAsset(paths, 5, "town_grass_tall");
        addTownAsset(paths, 6, "town_leaf_1");
        addTownAsset(paths, 7, "town_bush_yellow_flowers");
        addTownAsset(paths, 8, "town_bush_round");
        addTownAsset(paths, 9, "town_tree_small_2");
        addTownAsset(paths, 10, "town_bush_pink_flowers");
        addTownAsset(paths, 11, "town_leaf_2");
        addTownAsset(paths, 12, "town_leaf_3");
        addTownAsset(paths, 13, "town_leaf_4");
        addTownAsset(paths, 14, "town_planter_white_flowers");
        addTownAsset(paths, 15, "town_planter_pink_flowers");
        addTownAsset(paths, 16, "town_planter_pink_wood");
        addTownAsset(paths, 17, "town_planter_yellow_flowers");
        addTownAsset(paths, 18, "town_sapling");
        addTownAsset(paths, 19, "town_flower_patch_pink");
        addTownAsset(paths, 20, "town_flower_patch_white");
        addTownAsset(paths, 21, "town_flower_patch_yellow");
        addTownAsset(paths, 22, "town_flower_plant_pink");
        addTownAsset(paths, 23, "town_hedge");
        addTownAsset(paths, 24, "town_tulips_pink");
        addTownAsset(paths, 25, "town_tulips_yellow");
        addTownAsset(paths, 26, "town_tulips_mixed");
        addTownAsset(paths, 29, "town_bird_blue");
        addTownAsset(paths, 31, "town_butterfly_orange");
        addTownAsset(paths, 35, "town_leaf_5");
        addTownAsset(paths, 36, "town_petal_pink");
        addTownAsset(paths, 37, "town_butterfly_blue");
        addTownAsset(paths, 41, "town_butterfly_yellow");
        addTownAsset(paths, 43, "town_leaf_6");
        addTownAsset(paths, 45, "town_chicken");
        addTownAsset(paths, 49, "town_dog");
        addTownAsset(paths, 48, "town_dog_sitting");
        addTownAsset(paths, 49, "town_dog_walking_1");
        addTownAsset(paths, 50, "town_cat");
        addTownAsset(paths, 50, "town_cat_walking");
        addTownAsset(paths, 51, "town_cat_sitting");
        addTownAsset(paths, 53, "town_dog_walking_2");
        addTownAsset(paths, 54, "town_cat_lying_1");
        addTownAsset(paths, 55, "town_dog_lying_2");
        addTownAsset(paths, 56, "town_chick_1");
        addTownAsset(paths, 57, "town_cat_lying");
        addTownAsset(paths, 58, "town_chick_2");
        addTownAsset(paths, 59, "town_fountain");
        addTownAsset(paths, 65, "town_koi_fish");
        addTownAsset(paths, 66, "town_water_ring");
        addTownAsset(paths, 67, "town_water_splash");
        addTownAsset(paths, 71, "town_windmill");
        addTownAsset(paths, 72, "town_street_lamp_1");
        addTownAsset(paths, 73, "town_street_lamp_2");
        addTownAsset(paths, 74, "town_philippine_flag_1");
        addTownAsset(paths, 75, "town_philippine_flag_2");
        addTownAsset(paths, 76, "town_street_lamp_3");
        addTownAsset(paths, 77, "town_street_lamp_4");
        addTownAsset(paths, 78, "town_philippine_flag_3");
        addTownAsset(paths, 79, "town_fence_picket");
        addTownAsset(paths, 80, "town_sign_arrow_1");
        addTownAsset(paths, 81, "town_sign_arrow_2");
        addTownAsset(paths, 82, "town_bench_1");
        addTownAsset(paths, 83, "town_bench_2");
        addTownAsset(paths, 84, "town_market_stall_produce_1");
        addTownAsset(paths, 85, "town_market_stall_water");
        addTownAsset(paths, 86, "town_market_stall_produce_2");
        addTownAsset(paths, 87, "town_notice_board");
        addTownAsset(paths, 88, "town_barrel");
        addTownAsset(paths, 89, "town_flower_planter_stone");
        addTownAsset(paths, 90, "town_crate_stack");
        addTownAsset(paths, 91, "town_planter_stone_hedge");
        addTownAsset(paths, 92, "town_mailbox");
        addTownAsset(paths, 93, "town_fire_hydrant");
        addTownAsset(paths, 94, "town_trash_bin");
        addTownAsset(paths, 95, "town_traffic_cone");
        addTownAsset(paths, 96, "town_wooden_wall");
        ASSET_PATHS = Collections.unmodifiableMap(paths);

        Map<String, Integer> rows = new LinkedHashMap<>();
        rows.put("npc_blue_headband", 0);
        rows.put("npc_pink_athlete", 1);
        rows.put("npc_glasses_backpack", 2);
        rows.put("npc_purple_cap", 3);
        CHARACTER_ROWS = Collections.unmodifiableMap(rows);

        Map<String, int[]> townAnimations = new LinkedHashMap<>();
        townAnimations.put("town_bird_blue", new int[]{29, 30, 27, 32});
        townAnimations.put("town_butterfly_orange", new int[]{31, 28, 33, 34});
        townAnimations.put("town_petal_pink", new int[]{38, 39, 40, 36, 42, 44});
        townAnimations.put("town_chicken", new int[]{45, 46, 47, 52});
        townAnimations.put("town_fountain", new int[]{59, 60, 61, 62});
        townAnimations.put("town_koi_fish", new int[]{65, 63, 64});
        townAnimations.put("town_water_splash", new int[]{67, 70, 68, 69});
        townAnimations.put("town_cat", new int[]{50, 51, 54, 57});
        townAnimations.put("town_dog", new int[]{48, 49, 53, 55});
        TOWN_ANIMATION_COMPONENTS = Collections.unmodifiableMap(townAnimations);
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
        for (Map.Entry<String, int[]> animation : TOWN_ANIMATION_COMPONENTS.entrySet()) {
            int[] components = animation.getValue();
            BufferedImage[] frames = new BufferedImage[components.length];
            for (int i = 0; i < components.length; i++) {
                frames[i] = loadTownFrame(animation.getKey(), components[i], loadedByPath);
            }
            if ("town_cat".equals(animation.getKey()) || "town_dog".equals(animation.getKey())) {
                frames = alignFramesToBaseline(frames);
                images.put(animation.getKey(), frames[0]);
            }
            animations.put(animation.getKey(), frames);
        }
    }

    private static BufferedImage[] alignFramesToBaseline(BufferedImage[] frames) {
        int width = 0;
        int height = 0;
        for (BufferedImage frame : frames) {
            width = Math.max(width, frame.getWidth());
            height = Math.max(height, frame.getHeight());
        }

        BufferedImage[] aligned = new BufferedImage[frames.length];
        for (int i = 0; i < frames.length; i++) {
            BufferedImage frame = frames[i];
            BufferedImage canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = canvas.createGraphics();
            graphics.drawImage(frame, (width - frame.getWidth()) / 2, height - frame.getHeight(), null);
            graphics.dispose();
            aligned[i] = canvas;
        }
        return aligned;
    }

    private static void addTownAsset(Map<String, String> paths, int component, String key) {
        paths.put(key, townAssetPath(component));
    }

    private static String townAssetPath(int component) {
        return "Sprites/Town_Assets/town_" + String.format("%03d", component) + ".png";
    }

    private BufferedImage loadTownFrame(
            String key, int component, Map<String, BufferedImage> loadedByPath) {
        String resource = "map/" + townAssetPath(component);
        BufferedImage image = loadedByPath.get(resource);
        if (image != null) {
            return image;
        }
        image = AssetLoader.loadImage(resource);
        if (image == null) {
            System.err.println("[MapAssetRegistry] Missing assets/" + resource
                + "; using a visible placeholder for animation '" + key + "'.");
            image = createMissingAssetPlaceholder(key);
        }
        loadedByPath.put(resource, image);
        return image;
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
