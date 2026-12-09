import java.util.EnumMap;
import java.util.Map;

final class PlayerProgress {
    // DSA - Array: EXP thresholds are stored by player-level index.
    private static final long[] LEVEL_THRESHOLDS = {
            0, 100, 250, 450, 700, 1_000, 1_400, 1_900, 2_500, 3_200
    };

    // DSA - EnumMap maps each level to a fixed boolean array for its three opponents.
    // OOP - Encapsulation: progression state stays private and changes through methods.
    private final Map<GameLevel, boolean[]> defeatedOpponents =
            new EnumMap<>(GameLevel.class);
    private long coins;
    private long totalExperience;

    PlayerProgress() {
        for (GameLevel level : GameLevel.values()) {
            defeatedOpponents.put(level, new boolean[3]);
        }
    }

    long getCoins() {
        return coins;
    }

    long getTotalExperience() {
        return totalExperience;
    }

    int getPlayerLevel() {
        int level = 1;
        for (int i = 1; i < LEVEL_THRESHOLDS.length; i++) {
            if (totalExperience < LEVEL_THRESHOLDS[i]) {
                break;
            }
            level = i + 1;
        }
        return level;
    }

    long getExperienceIntoLevel() {
        return totalExperience - LEVEL_THRESHOLDS[getPlayerLevel() - 1];
    }

    long getExperienceRequiredForNextLevel() {
        int playerLevel = getPlayerLevel();
        return playerLevel == LEVEL_THRESHOLDS.length
                ? 0 : LEVEL_THRESHOLDS[playerLevel] - LEVEL_THRESHOLDS[playerLevel - 1];
    }

    long getExperienceUntilNextLevel() {
        int playerLevel = getPlayerLevel();
        return playerLevel == LEVEL_THRESHOLDS.length
                ? 0 : LEVEL_THRESHOLDS[playerLevel] - totalExperience;
    }

    int getCompletedOpponentCount(GameLevel level) {
        int completed = 0;
        for (boolean defeated : defeatedOpponents.get(level)) {
            if (defeated) {
                completed++;
            }
        }
        return completed;
    }

    boolean isLevelCompleted(GameLevel level) {
        return getCompletedOpponentCount(level) == 3;
    }

    boolean isLevelUnlocked(GameLevel level) {
        if (level == GameLevel.TRAINING) {
            return true;
        }
        return isLevelCompleted(GameLevel.values()[level.ordinal() - 1]);
    }

    boolean isOpponentDefeated(GameLevel level, int opponentIndex) {
        validateOpponentIndex(opponentIndex);
        return defeatedOpponents.get(level)[opponentIndex - 1];
    }

    boolean isOpponentUnlocked(GameLevel level, int opponentIndex) {
        validateOpponentIndex(opponentIndex);
        if (!isLevelUnlocked(level)) {
            return false;
        }
        if (isOpponentDefeated(level, opponentIndex)) {
            return true;
        }
        return opponentIndex == getNextOpponentIndex(level);
    }

    int getNextOpponentIndex(GameLevel level) {
        boolean[] defeated = defeatedOpponents.get(level);
        // DSA - Linear scan finds the first undefeated opponent in progression order.
        for (int i = 0; i < defeated.length; i++) {
            if (!defeated[i]) {
                return i + 1;
            }
        }
        return defeated.length;
    }

    boolean isProvincialChampion() {
        return isLevelCompleted(GameLevel.PROVINCIAL);
    }

    VictoryResult recordMatchResult(GameLevel level, int opponentIndex, boolean won) {
        validateOpponentIndex(opponentIndex);
        int previousPlayerLevel = getPlayerLevel();
        if (!won) {
            return new VictoryResult(false, false, 0, 0, previousPlayerLevel,
                    previousPlayerLevel, false, false);
        }

        if (!isOpponentUnlocked(level, opponentIndex)
                || isOpponentDefeated(level, opponentIndex)) {
            return new VictoryResult(true, false, 0, 0, previousPlayerLevel,
                    previousPlayerLevel, isLevelCompleted(level),
                    level == GameLevel.PROVINCIAL && isProvincialChampion());
        }

        defeatedOpponents.get(level)[opponentIndex - 1] = true;
        coins = Math.addExact(coins, level.getCoinReward());
        totalExperience = Math.addExact(totalExperience, level.getExperienceReward());
        int currentPlayerLevel = getPlayerLevel();
        boolean levelCompleted = isLevelCompleted(level);
        return new VictoryResult(true, true, level.getCoinReward(),
                level.getExperienceReward(), previousPlayerLevel, currentPlayerLevel,
                levelCompleted, level == GameLevel.PROVINCIAL && levelCompleted);
    }

    void setCoins(long coins) {
        if (coins < 0) {
            throw new IllegalArgumentException("Coins cannot be negative.");
        }
        this.coins = coins;
    }

    void setTotalExperience(long totalExperience) {
        if (totalExperience < 0) {
            throw new IllegalArgumentException("Experience cannot be negative.");
        }
        this.totalExperience = totalExperience;
    }

    void setOpponentDefeated(GameLevel level, int opponentIndex, boolean defeated) {
        validateOpponentIndex(opponentIndex);
        defeatedOpponents.get(level)[opponentIndex - 1] = defeated;
    }

    private static void validateOpponentIndex(int opponentIndex) {
        if (opponentIndex < 1 || opponentIndex > 3) {
            throw new IllegalArgumentException("Opponent index must be between 1 and 3.");
        }
    }

    static final class VictoryResult {
        final boolean won;
        final boolean firstVictory;
        final int coinsEarned;
        final int experienceEarned;
        final int previousPlayerLevel;
        final int currentPlayerLevel;
        final boolean levelCompleted;
        final boolean provincialChampion;

        VictoryResult(boolean won, boolean firstVictory, int coinsEarned,
                int experienceEarned, int previousPlayerLevel, int currentPlayerLevel,
                boolean levelCompleted, boolean provincialChampion) {
            this.won = won;
            this.firstVictory = firstVictory;
            this.coinsEarned = coinsEarned;
            this.experienceEarned = experienceEarned;
            this.previousPlayerLevel = previousPlayerLevel;
            this.currentPlayerLevel = currentPlayerLevel;
            this.levelCompleted = levelCompleted;
            this.provincialChampion = provincialChampion;
        }

        boolean didLevelUp() {
            return currentPlayerLevel > previousPlayerLevel;
        }
    }
}
