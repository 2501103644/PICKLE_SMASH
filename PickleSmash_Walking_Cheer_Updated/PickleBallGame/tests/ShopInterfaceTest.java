import java.awt.event.MouseEvent;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ShopInterfaceTest {
    private ShopInterfaceTest() {
    }

    public static void main(String[] args) throws IOException {
        verifiesPurchaseAndEquipFromTheShop();
        verifiesUnaffordableCharacterStaysLocked();
        verifiesEquippedCharacterMatchesSelectedGender();
        verifiesEquippingReiannaNotifiesTheMap();
        System.out.println("ShopInterfaceTest passed.");
    }

    private static void verifiesPurchaseAndEquipFromTheShop() throws IOException {
        Path directory = Files.createTempDirectory("pickle-smash-shop-test");
        Path saveFile = directory.resolve("progress.properties");
        try {
            PlayerProgress progress = new PlayerProgress();
            progress.setCoins(1_000);
            PlayerData data = new PlayerData(progress, new ProgressSaveManager(saveFile));
            ShopInterface shop = new ShopInterface(data, () -> { }, () -> { });
            shop.setSize(960, 540);

            click(shop, 650, 115);
            click(shop, 140, 470);
            click(shop, 390, 320);

            require(data.owns("larry"), "Buying the selected character should update ownership.");
            require(data.getCoins() == 650, "Buying should spend the character's configured price.");

            Graphics2D graphics = new BufferedImage(
                    960, 540, BufferedImage.TYPE_INT_ARGB).createGraphics();
            shop.paint(graphics);
            graphics.dispose();
            click(shop, 140, 470);
            require("larry".equals(data.getEquipped()),
                    "Equipping the selected owned character should update the equipped data.");
            graphics = new BufferedImage(
                    960, 540, BufferedImage.TYPE_INT_ARGB).createGraphics();
            shop.paint(graphics);
            graphics.dispose();
        } finally {
            Files.deleteIfExists(saveFile);
            Files.deleteIfExists(directory);
        }
    }

    private static void verifiesUnaffordableCharacterStaysLocked() throws IOException {
        Path directory = Files.createTempDirectory("pickle-smash-locked-shop-test");
        Path saveFile = directory.resolve("progress.properties");
        try {
            PlayerData data = new PlayerData(new PlayerProgress(), new ProgressSaveManager(saveFile));
            ShopInterface shop = new ShopInterface(data, () -> { }, () -> { });
            shop.setSize(960, 540);

            click(shop, 650, 380);
            click(shop, 140, 470);

            require(!data.owns("blaze"),
                    "Clicking the locked action must not purchase an unaffordable character.");
            require(data.getCoins() == 0,
                    "A locked character must not change the player's coin balance.");
        } finally {
            Files.deleteIfExists(saveFile);
            Files.deleteIfExists(directory);
        }
    }

    private static void verifiesEquippedCharacterMatchesSelectedGender() throws IOException {
        Path directory = Files.createTempDirectory("pickle-smash-gender-shop-test");
        Path saveFile = directory.resolve("progress.properties");
        try {
            PlayerData maleData = new PlayerData(
                    new PlayerProgress(), new ProgressSaveManager(saveFile));
            maleData.equip("sally");
            new ShopInterface(maleData, () -> { }, () -> { }, false);
            require("rookie".equals(maleData.getEquipped()),
                    "Opening the shop with a male profile should equip its owned male character.");

            PlayerData femaleData = new PlayerData(
                    new PlayerProgress(), new ProgressSaveManager(saveFile));
            new ShopInterface(femaleData, () -> { }, () -> { }, true);
            require("sally".equals(femaleData.getEquipped()),
                    "Opening the shop with a female profile should equip its owned female character.");
        } finally {
            Files.deleteIfExists(saveFile);
            Files.deleteIfExists(directory);
        }
    }

    private static void verifiesEquippingReiannaNotifiesTheMap() throws IOException {
        Path directory = Files.createTempDirectory("pickle-smash-reianna-shop-test");
        Path saveFile = directory.resolve("progress.properties");
        try {
            PlayerData data = new PlayerData(new PlayerProgress(), new ProgressSaveManager(saveFile));
            boolean[] mapUsesFemaleSprite = { false };
            ShopInterface shop = new ShopInterface(
                    data, () -> { },
                    () -> mapUsesFemaleSprite[0] = ShopCharacter.byId(data.getEquipped()).female,
                    false);
            shop.setSize(960, 540);

            click(shop, 550, 150);
            click(shop, 140, 470);

            require("sally".equals(data.getEquipped()),
                    "Equipping Reianna should persist her as the active shop character.");
            require(mapUsesFemaleSprite[0],
                    "Equipping Reianna should notify the map to use her female playable sprite.");
        } finally {
            Files.deleteIfExists(saveFile);
            Files.deleteIfExists(directory);
        }
    }

    private static void click(ShopInterface shop, int x, int y) {
        long now = System.currentTimeMillis();
        shop.dispatchEvent(new MouseEvent(shop, MouseEvent.MOUSE_PRESSED, now,
                MouseEvent.BUTTON1_DOWN_MASK, x, y, 1, false, MouseEvent.BUTTON1));
        shop.dispatchEvent(new MouseEvent(shop, MouseEvent.MOUSE_RELEASED, now + 1,
                0, x, y, 1, false, MouseEvent.BUTTON1));
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
