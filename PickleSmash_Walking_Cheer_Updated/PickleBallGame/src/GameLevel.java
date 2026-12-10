import java.util.List;

enum GameLevel {
    TRAINING(
            "TRAINING", "trainingcourt", 50, 100,
            List.of(new Opponent(1, "BEGINNER OPPONENT", "BEGINNER"))),
    BARANGAY(
            "BARANGAY LEVEL", "barangay_court", 100, 200,
            List.of(
                    new Opponent(1, "DEX", "BEGINNER"),
                    new Opponent(2, "LEXIE", "EASY"),
                    new Opponent(3, "MANNY", "FRIENDLY"))),
    CITY(
            "CITY LEVEL", "city_level_court", 150, 300,
            List.of(
                    new Opponent(1, "VLAD", "MEDIUM"),
                    new Opponent(2, "JULYSA", "HARD"),
                    new Opponent(3, "JAI", "MASTER"))),
    PROVINCIAL(
            "PROVINCIAL LEVEL", "provincial_level_court", 250, 500,
            List.of(
                    new Opponent(1, "STEVE", "GRANDMASTER"),
                    new Opponent(2, "JAMY", "ELITE"),
                    new Opponent(3, "WILLIAM", "LEGEND")));

    private final String displayName;
    private final String courtAsset;
    private final int coinReward;
    private final int experienceReward;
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

    int getOpponentCount() {
        return opponents.size();
    }

    Opponent getOpponent(int index) {
        if (index < 1 || index > opponents.size()) {
            throw new IllegalArgumentException(
                    "Opponent index must be between 1 and " + opponents.size() + ".");
        }
        return opponents.get(index - 1);
    }

    GameLevel getNextLevel() {
        return ordinal() + 1 < values().length ? values()[ordinal() + 1] : null;
    }
}
