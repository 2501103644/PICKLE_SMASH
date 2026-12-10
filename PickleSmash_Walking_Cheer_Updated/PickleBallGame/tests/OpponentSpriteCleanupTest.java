import java.awt.image.BufferedImage;

public final class OpponentSpriteCleanupTest {
    private OpponentSpriteCleanupTest() {
    }

    public static void main(String[] args) {
        BufferedImage crop = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB);
        for (int y = 2; y <= 6; y++) {
            for (int x = 3; x <= 6; x++) {
                crop.setRGB(x, y, 0xFF336699);
            }
        }
        crop.setRGB(1, 4, 0xFFFF0000);
        for (int y = 7; y < 10; y++) {
            for (int x = 8; x < 10; x++) {
                crop.setRGB(x, y, 0xFF000000);
            }
        }

        BufferedImage cleaned = PickleSmashCityMap.cleanOpponentCrop(crop);
        require((cleaned.getRGB(4, 4) >>> 24) != 0,
                "The main opponent sprite should be preserved.");
        require((cleaned.getRGB(1, 4) >>> 24) != 0,
                "Detached sprite details away from crop edges should be preserved.");
        require((cleaned.getRGB(8, 8) >>> 24) == 0,
                "Unwanted pixels connected to the crop edge should be removed.");
        System.out.println("OpponentSpriteCleanupTest passed.");
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
