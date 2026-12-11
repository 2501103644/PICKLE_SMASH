import java.awt.image.BufferedImage;

public final class GameplayServeSpritesTest {
    private GameplayServeSpritesTest() {
    }

    public static void main(String[] args) {
        verifiesFemaleMapSpritesRemainTransparent();
        BufferedImage[] frames = GameplayServeSprites.load("femaleserving");
        require(frames.length == 5, "The female serving sequence should contain five frames.");
        require(GameplayServeSprites.load("player_serve").length == 5,
                "The male serving sequence should remain available.");
        BufferedImage[] swingFrames = GameplayServeSprites.loadFemaleSwingFrames();
        require(swingFrames.length == 8,
                "The female swing and smash sheet should contain eight frames.");

        int visibleFrames = 0;
        int minFrameWidth = Integer.MAX_VALUE;
        int maxFrameWidth = 0;
        for (BufferedImage frame : frames) {
            require((frame.getRGB(0, 0) >>> 24) == 0,
                    "The black sheet background should be transparent.");
            minFrameWidth = Math.min(minFrameWidth, frame.getWidth());
            maxFrameWidth = Math.max(maxFrameWidth, frame.getWidth());
            boolean hasVisiblePixels = false;
            for (int y = 0; y < frame.getHeight() && !hasVisiblePixels; y++) {
                for (int x = 0; x < frame.getWidth(); x++) {
                    if ((frame.getRGB(x, y) >>> 24) > 20) {
                        hasVisiblePixels = true;
                        break;
                    }
                }
            }
            if (hasVisiblePixels) {
                visibleFrames++;
            }
        }
        require(visibleFrames == frames.length,
                "Every female serving frame should retain visible character art.");
        require(maxFrameWidth - minFrameWidth <= 1,
                "Female serving frames should retain the sheet's even horizontal spacing.");
        int minSwingFrameWidth = Integer.MAX_VALUE;
        int maxSwingFrameWidth = 0;
        for (BufferedImage frame : swingFrames) {
            require((frame.getRGB(0, 0) >>> 24) == 0,
                    "The female swing sheet background should be transparent.");
            minSwingFrameWidth = Math.min(minSwingFrameWidth, frame.getWidth());
            maxSwingFrameWidth = Math.max(maxSwingFrameWidth, frame.getWidth());
            boolean hasVisiblePixels = false;
            for (int y = 0; y < frame.getHeight() && !hasVisiblePixels; y++) {
                for (int x = 0; x < frame.getWidth(); x++) {
                    if ((frame.getRGB(x, y) >>> 24) > 20) {
                        hasVisiblePixels = true;
                        break;
                    }
                }
            }
            require(hasVisiblePixels, "Every separated swing frame should retain its artwork.");
        }
        require(maxSwingFrameWidth - minSwingFrameWidth >= 40,
                "Swing frames should be separated at the artwork gaps, not uniform cell cuts.");
        BufferedImage smashFollowThrough = swingFrames[5];
        int neighborCropWidth = (int) Math.ceil(smashFollowThrough.getWidth() * 0.20);
        int neighborCropHeight = (int) Math.ceil(smashFollowThrough.getHeight() * 0.60);
        for (int y = 0; y < neighborCropHeight; y++) {
            for (int x = 0; x < neighborCropWidth; x++) {
                require((smashFollowThrough.getRGB(x, y) >>> 24) == 0,
                        "The adjacent sprite fragment should be removed from the smash frame.");
            }
        }
        System.out.println("GameplayServeSpritesTest passed.");
    }

    private static void verifiesFemaleMapSpritesRemainTransparent() {
        BufferedImage[][][] sprites = PickleSmashCityMap.extractFemaleAnimationSprites(
                AssetLoader.loadImage("female_animation2"));
        require(sprites.length == 2, "The female map sheet should provide idle and walk animations.");
        for (BufferedImage[][] animation : sprites) {
            require(animation.length == 4, "Each female map animation should include four directions.");
            for (BufferedImage[] direction : animation) {
                require(direction.length == 4, "Each female map direction should include four frames.");
                for (BufferedImage frame : direction) {
                    require((frame.getRGB(0, 0) >>> 24) == 0,
                            "Female map sprite backgrounds should be transparent.");
                    boolean hasVisiblePixels = false;
                    for (int y = 0; y < frame.getHeight() && !hasVisiblePixels; y++) {
                        for (int x = 0; x < frame.getWidth(); x++) {
                            if ((frame.getRGB(x, y) >>> 24) > 20) {
                                hasVisiblePixels = true;
                                break;
                            }
                        }
                    }
                    require(hasVisiblePixels, "Every female map frame should retain its character art.");
                }
            }
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

}
