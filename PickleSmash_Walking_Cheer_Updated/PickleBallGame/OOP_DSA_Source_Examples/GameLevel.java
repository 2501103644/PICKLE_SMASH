import java.util.List;

// OOP - Enum models the finite set of game levels as distinct values.
enum GameLevel {
    TRAINING(
            "TRAINING", "trainingcourt", 50, 100,
            List.of(
                    new Opponent(1, "BEGINNER OPPONENT", "BEGINNER"),
                    new Opponent(2, "PRACTICE CHAMPION", "INTERMEDIATE"),
                    new Opponent(3, "TRAINING MASTER", "ADVANCED"))),
    BARANGAY(
            "BARANGAY LEVEL", "barangay_court", 100, 200,
            List.of(
                    new Opponent(1, "BARANGAY ROOKIE", "EXPERT"),
                    new Opponent(2, "BARANGAY CHAMPION", "MASTER"),
                    new Opponent(3, "BARANGAY LEGEND", "GRANDMASTER"))),
    CITY(
            "CITY LEVEL", "city_level_court", 150, 300,
            List.of(
                    new Opponent(1, "CITY CHALLENGER", "MASTER"),
                    new Opponent(2, "CITY CHAMPION", "GRANDMASTER"),
                    new Opponent(3, "CITY ELITE", "ELITE"))),
    PROVINCIAL(
            "PROVINCIAL LEVEL", "provincial_level_court", 250, 500,
            List.of(
                    new Opponent(1, "PROVINCIAL CHALLENGER", "GRANDMASTER"),
                    new Opponent(2, "PROVINCIAL CHAMPION", "ELITE"),
                    new Opponent(3, "PROVINCIAL LEGEND", "LEGEND")));

    private final String displayName;
    private final String courtAsset;
    private final int coinReward;
    private final int experienceReward;
    // DSA - List stores the ordered Opponent objects belonging to this level.
    // OOP - Composition: a GameLevel is built with its own opponent data.
    private final List<Opponent> opponents;

    GameLevel(String displayName, String courtAsset, int coinReward,
            int experienceReward, List<Opponent> opponents) {
        this.displayName = displayName;
        this.courtAsset = courtAsset;
        this.coinReward = coinReward;
        this.experienceReward = experienceReward;
        this.opponents = opponents;
    }

    String getDisplayName() {
        return displayName;
    }

    String getCourtAsset() {
        return courtAsset;
    }

    int getCoinReward() {
        return coinReward;
    }

    int getExperienceReward() {
        return experienceReward;
    }

    List<Opponent> getOpponents() {
        return opponents;
    }

    Opponent getOpponent(int index) {
        if (index < 1 || index > opponents.size()) {
            throw new IllegalArgumentException("Opponent index must be between 1 and 3.");
        }
        return opponents.get(index - 1);
    }

    GameLevel getNextLevel() {
        return ordinal() + 1 < values().length ? values()[ordinal() + 1] : null;
    }
}
