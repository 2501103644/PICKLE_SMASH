import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/** A purchasable character displayed with its original store artwork. */
public class ShopCharacter {
    public final String id, name, description;
    public final int price;
    private final Color shirt;
    private final BufferedImage image;

    private ShopCharacter(String id, String name, String description, int price, int shirt,
                          String assetName) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.price = price;
        this.shirt = new Color(shirt);
        image = AssetLoader.loadImage("store/" + assetName);
        if (image == null) {
            throw new IllegalStateException("Missing shop character artwork: " + assetName);
        }
    }

    public static final ShopCharacter[] ALL = {
        new ShopCharacter("rookie", "Jxui", "Fresh on the court and eager to rally.", 0, 0x3A86FF, "store1"),
        new ShopCharacter("sally", "Reianna", "Never met a high ball she didn't hammer.", 200, 0xFF5D8F, "store2"),
        new ShopCharacter("larry", "Dex", "Sends it sky high and waits with a grin.", 350, 0x2E8B57, "store3"),
        new ShopCharacter("ninja", "Lexie", "Quiet feet, wicked spin.", 600, 0x2B2D42, "store4"),
        new ShopCharacter("king", "Manny", "Rules the kitchen line like a throne.", 1000, 0x7B2CBF, "store5"),
        new ShopCharacter("ace", "Vlad", "A fearless all-court competitor.", 1250, 0xE4572E, "store6"),
        new ShopCharacter("dash", "Julaysa", "Fast feet and a lightning-fast return.", 1500, 0xFFD60A, "store7"),
        new ShopCharacter("nova", "Jai", "Bright energy with a powerful smash.", 1750, 0xE63946, "store8"),
        new ShopCharacter("rally", "Steve", "A patient player with perfect timing.", 2000, 0x2A9D8F, "store9"),
        new ShopCharacter("blaze", "Jamy", "Turns every rally into a highlight.", 2250, 0xF4A261, "store10"),
        new ShopCharacter("champion", "William", "The ultimate contender for the court.", 2500, 0xC9184A, "store11")
    };

    public static Set<String> ids() {
        return Arrays.stream(ALL)
                .map(character -> character.id)
                .collect(Collectors.toUnmodifiableSet());
    }

    public static boolean isKnownId(String id) {
        return Arrays.stream(ALL).anyMatch(character -> character.id.equals(id));
    }

    public static ShopCharacter byId(String id) {
        return Arrays.stream(ALL)
                .filter(character -> character.id.equals(id))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown character: " + id));
    }

    public Color getJerseyColor() {
        return shirt;
    }

    /** Draws the complete sprite inside a box without cropping or changing its proportions. */
    public void draw(Graphics2D g, Rectangle bounds) {
        double scale = Math.min(
                bounds.getWidth() / image.getWidth(),
                bounds.getHeight() / image.getHeight());
        int width = Math.max(1, (int) Math.round(image.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(image.getHeight() * scale));
        int x = bounds.x + (bounds.width - width) / 2;
        int y = bounds.y + (bounds.height - height) / 2;
        g.drawImage(image, x, y, width, height, null);
    }
}
