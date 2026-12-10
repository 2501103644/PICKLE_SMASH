public final class OpponentBounceRuleTest {
    private OpponentBounceRuleTest() {
    }

    public static void main(String[] args) {
        require(!PickleSmash.hasBallBouncedOnCurrentSide(0),
                "The opponent must wait before the ball bounces on its side.");
        require(PickleSmash.hasBallBouncedOnCurrentSide(1),
                "The opponent may play the ball after its first bounce.");
        require(PickleSmash.hasBallBouncedOnCurrentSide(2),
                "Bounce counts above one must remain recognized.");
        System.out.println("OpponentBounceRuleTest passed.");
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
