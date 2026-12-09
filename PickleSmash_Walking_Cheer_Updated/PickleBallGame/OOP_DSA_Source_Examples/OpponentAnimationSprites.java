import java.awt.image.BufferedImage;

// OOP - Abstraction: common opponent animation data is defined once for subclasses.
abstract class OpponentAnimationSprites {
    final BufferedImage[] idleFrames;
    final BufferedImage[] walkFrames;
    final BufferedImage[] readyFrames;
    final BufferedImage[] smashFrames;
    final BufferedImage[] serveFrames;
    final BufferedImage[] hitFrames;

    OpponentAnimationSprites(
            BufferedImage[] idleFrames,
            BufferedImage[] walkFrames,
            BufferedImage[] readyFrames,
            BufferedImage[] smashFrames,
            BufferedImage[] serveFrames,
            BufferedImage[] hitFrames) {
        this.idleFrames = idleFrames;
        this.walkFrames = walkFrames;
        this.readyFrames = readyFrames;
        this.smashFrames = smashFrames;
        this.serveFrames = serveFrames;
        this.hitFrames = hitFrames;
    }
}
