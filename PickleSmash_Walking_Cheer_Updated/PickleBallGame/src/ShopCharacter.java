import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.imageio.ImageIO;

/** A purchasable character with a fitted pixel-art preview. */
public class ShopCharacter {
    private static final Logger LOGGER = Logger.getLogger(ShopCharacter.class.getName());

    public final String id, name, description;
    public final int price;
    public final Color jerseyColor;
    private final Color hair, shorts;
    private BufferedImage image;

    private ShopCharacter(String id, String name, String description, int price,
            int hair, int shirt, int shorts, String assetFile) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.price = price;
        this.hair = new Color(hair);
        this.jerseyColor = new Color(shirt);
        this.shorts = new Color(shorts);
        if (assetFile != null) {
            try {
                File asset = new File("assets/store", assetFile);
                image = asset.isFile() ? ImageIO.read(asset)
                        : readClasspathAsset("/assets/store/" + assetFile);
                if (image != null) {
                    image = removeConnectedBackground(image);
                }
            } catch (IOException ex) {
                LOGGER.log(Level.WARNING, "Could not load character artwork for " + id + ".", ex);
            }
        }
    }

    public static final ShopCharacter[] SHOP_CHARACTERS = {
        new ShopCharacter("store10", "Jxui", "Fast feet and a fearless smash.",
                0, 0x26324A, 0xD92D45, 0x18233D, "store10.png"),
        new ShopCharacter("store11", "Reianna", "A bold rival with a powerful drive.",
                0, 0x3B2A25, 0xD21F3C, 0x20283D, "store11.png"),
        new ShopCharacter("store1", "Dex", "A quick all-rounder with steady control.",
                200, 0x26324A, 0x1479D4, 0x10243E, "store1.png"),
        new ShopCharacter("store2", "Lexie", "A spirited player with a sharp counter.",
                350, 0x3B2A25, 0xE83E6F, 0x3A1F43, "store2.png"),
        new ShopCharacter("store3", "Manny", "A calm strategist with precise shots.",
                500, 0x26324A, 0x39A9E8, 0x12334A, "store3.png"),
        new ShopCharacter("store4", "Vlad", "A fearless striker with explosive power.",
                600, 0x26324A, 0xD92D45, 0x18233D, "store4.png"),
        new ShopCharacter("store5", "Julaysa", "A stylish all-rounder with sharp reflexes.",
                700, 0x26324A, 0x8B5CF6, 0x18233D, "store5.png"),
        new ShopCharacter("store6", "Jai", "A calm competitor with steady placement.",
                800, 0x3B2A25, 0x22C55E, 0x183B29, "store6.png"),
        new ShopCharacter("store7", "Steve", "A bright challenger with a confident drive.",
                900, 0x26324A, 0xF2B51D, 0x473511, "store7.png"),
        new ShopCharacter("store8", "Jamy", "A cheerful fighter with quick counters.",
                1000, 0x3B2A25, 0xF5C242, 0x4A3512, "store8.png"),
        new ShopCharacter("store9", "William", "A cool tactician with a powerful smash.",
                1100, 0x26324A, 0xD8DEE9, 0x2A2F3D, "store9.png")
    };

    public static final ShopCharacter[] ALL = SHOP_CHARACTERS;

    private static final String[] SPRITE = {
        "...HHHHHH...", "..HHHHHHHH..", "..HSSSSSSH..", "..SSESSESS..",
        "..SSSSSSSS..", "...SSMMSS...", "....SSSS....", "..JJJJJJJJ..",
        ".JJJJWWJJJJ.", ".SJJJWWJJJS.", ".S.JJJJJJ.S.", "...PPPPPP...",
        "...PPPPPP...", "...SS..SS...", "...SS..SS...", "..WWW..WWW.."
    };

    public static ShopCharacter findById(String id) {
        if (id == null) {
            return null;
        }
        for (ShopCharacter character : ALL) {
            if (character.id.equals(id)) {
                return character;
            }
        }
        return null;
    }

    private static BufferedImage readClasspathAsset(String path) throws IOException {
        URL url = ShopCharacter.class.getResource(path);
        return url == null ? null : ImageIO.read(url);
    }

    private static BufferedImage removeConnectedBackground(BufferedImage source) {
        int width = source.getWidth();
        int height = source.getHeight();
        BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                result.setRGB(x, y, source.getRGB(x, y));
            }
        }

        int[] seeds = {
                0, 0, width - 1, 0, 0, height - 1, width - 1, height - 1
        };
        boolean[] visited = new boolean[width * height];
        int[] queue = new int[width * height];
        int background = source.getRGB(seeds[0], seeds[1]);
        for (int i = 0; i < seeds.length; i += 2) {
            int index = seeds[i + 1] * width + seeds[i];
            if (!visited[index] && colorsMatch(source.getRGB(seeds[i], seeds[i + 1]), background)) {
                queue[0] = index;
                int queueEnd = 1;
                visited[index] = true;
                for (int queueStart = 0; queueStart < queueEnd; queueStart++) {
                    int current = queue[queueStart];
                    int x = current % width;
                    int y = current / width;
                    result.setRGB(x, y, 0);
                    if (x > 0) queueEnd = enqueueBackground(source, result, visited, queue,
                            queueEnd, x - 1, y, background);
                    if (x + 1 < width) queueEnd = enqueueBackground(source, result, visited, queue,
                            queueEnd, x + 1, y, background);
                    if (y > 0) queueEnd = enqueueBackground(source, result, visited, queue,
                            queueEnd, x, y - 1, background);
                    if (y + 1 < height) queueEnd = enqueueBackground(source, result, visited, queue,
                            queueEnd, x, y + 1, background);
                }
            }
        }
        return result;
    }

    private static int enqueueBackground(BufferedImage source, BufferedImage result,
            boolean[] visited, int[] queue, int queueEnd, int x, int y, int background) {
        int index = y * source.getWidth() + x;
        if (!visited[index] && colorsMatch(source.getRGB(x, y), background)) {
            visited[index] = true;
            queue[queueEnd++] = index;
        }
        return queueEnd;
    }

    private static boolean colorsMatch(int first, int second) {
        int alphaDifference = ((first >>> 24) & 0xFF) - ((second >>> 24) & 0xFF);
        int redDifference = ((first >>> 16) & 0xFF) - ((second >>> 16) & 0xFF);
        int greenDifference = ((first >>> 8) & 0xFF) - ((second >>> 8) & 0xFF);
        int blueDifference = (first & 0xFF) - (second & 0xFF);
        return Math.abs(alphaDifference) <= 4
                && Math.abs(redDifference) <= 4
                && Math.abs(greenDifference) <= 4
                && Math.abs(blueDifference) <= 4;
    }

    /** Draws the character inside a rectangle without changing its proportions. */
    public void draw(Graphics2D g, int x, int y, int width, int height) {
        if (image != null) {
            double scale = Math.min(width / (double) image.getWidth(),
                    height / (double) image.getHeight());
            int drawWidth = Math.max(1, (int) Math.round(image.getWidth() * scale));
            int drawHeight = Math.max(1, (int) Math.round(image.getHeight() * scale));
            int drawX = x + (width - drawWidth) / 2;
            int drawY = y + (height - drawHeight) / 2;
            g.drawImage(image, drawX, drawY, drawWidth, drawHeight, null);
            return;
        }
        int px = Math.max(1, Math.min(width / 12, height / 16));
        int cx = x + width / 2;
        int top = y + (height - 16 * px) / 2;
        for (int r = 0; r < SPRITE.length; r++) {
            for (int c = 0; c < 12; c++) {
                char k = SPRITE[r].charAt(c);
                if (k == '.') continue;
                g.setColor(k == 'H' ? hair : k == 'J' ? jerseyColor : k == 'P' ? shorts
                        : k == 'W' ? Color.WHITE : k == 'E' ? Color.BLACK
                        : k == 'M' ? new Color(0xB5523B) : new Color(0xF1C27D));
                g.fillRect(cx - 6 * px + c * px, top + r * px, px, px);
            }
        }
    }
}
