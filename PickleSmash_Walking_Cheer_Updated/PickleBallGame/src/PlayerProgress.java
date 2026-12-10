import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

final class PlayerProgress {
    private static final long[] LEVEL_THRESHOLDS = {
            0, 100, 250, 450, 700, 1_000, 1_400, 1_900, 2_500, 3_200
    };

    private final Map<GameLevel, boolean[]> defeatedOpponents =
            new EnumMap<>(GameLevel.class);
    private final Set<String> ownedCharacters = new HashSet<>();
    private String equippedCharacter = "store10";
    private long coins;
    private long totalExperience;

    PlayerProgress() {
        ownedCharacters.add(equippedCharacter);
        ownedCharacters.add("store10");
        ownedCharacters.add("store11");
        for (GameLevel level : GameLevel.values()) {
            defeatedOpponents.put(level, new boolean[level.getOpponentCount()]);
        }
    }

    private PlayerProgress(PlayerProgress source) {
        coins = source.coins;
        totalExperience = source.totalExperience;
        equippedCharacter = source.equippedCharacter;
        ownedCharacters.addAll(source.ownedCharacters);
        for (GameLevel level : GameLevel.values()) {
            defeatedOpponents.put(level, source.defeatedOpponents.get(level).clone());
        }
    }

    PlayerProgress copy() {
        return new PlayerProgress(this);
    }

    void copyFrom(PlayerProgress source) {
        if (source == null) {
            throw new IllegalArgumentException("Player progress is required.");
        }
        coins = source.coins;
        totalExperience = source.totalExperience;
        equippedCharacter = source.equippedCharacter;
        ownedCharacters.clear();
        ownedCharacters.addAll(source.ownedCharacters);
        for (GameLevel level : GameLevel.values()) {
            boolean[] sourceDefeated = source.defeatedOpponents.get(level);
            System.arraycopy(sourceDefeated, 0, defeatedOpponents.get(level), 0,
                    sourceDefeated.length);
        }
    }

    long getCoins() {
        return coins;
    }

    String getEquippedCharacter() {
        return equippedCharacter;
    }

    boolean ownsCharacter(String characterId) {
        return ownedCharacters.contains(characterId);
    }

    Set<String> getOwnedCharacters() {
        return new TreeSet<>(ownedCharacters);
    }

    boolean buyCharacter(String characterId, int price) {
        validateCharacter(characterId);
        if (price < 0) {
            throw new IllegalArgumentException("Character price cannot be negative.");
        }
        if (ownsCharacter(characterId) || coins < price) {
            return false;
        }
        coins -= price;
        ownedCharacters.add(characterId);
        return true;
    }

    boolean equipCharacter(String characterId) {
        validateCharacter(characterId);
        if (!ownsCharacter(characterId)) {
            return false;
        }
        equippedCharacter = characterId;
        return true;
    }

    void setOwnedCharacters(Set<String> characterIds) {
        if (characterIds == null || !characterIds.contains("store10")) {
            throw new IllegalArgumentException("The default character must remain owned.");
        }
        for (String characterId : characterIds) {
            validateCharacter(characterId);
        }
        ownedCharacters.clear();
        ownedCharacters.addAll(characterIds);
        ownedCharacters.add("store10");
        ownedCharacters.add("store11");
    }

    void setEquippedCharacter(String characterId) {
        validateCharacter(characterId);
        if (!ownsCharacter(characterId)) {
            throw new IllegalArgumentException("The equipped character must be owned.");
        }
        equippedCharacter = characterId;
    }

    private static void validateCharacter(String characterId) {
        if (characterId == null || ShopCharacter.findById(characterId) == null) {
            throw new IllegalArgumentException("Unknown character: " + characterId);
        }
    }

    long getTotalExperience() {
        return totalExperience;
    }

    int getPlayerLevel() {
        return getExperienceProgressAt(totalExperience).playerLevel;
    }

    static ExperienceProgress getExperienceProgressAt(long totalExperience) {
        if (totalExperience < 0) {
            throw new IllegalArgumentException("Experience cannot be negative.");
        }
        int level = 1;
        for (int i = 1; i < LEVEL_THRESHOLDS.length; i++) {
            if (totalExperience < LEVEL_THRESHOLDS[i]) {
                break;
            }
            level = i + 1;
        }
        long experienceIntoLevel = totalExperience - LEVEL_THRESHOLDS[level - 1];
        long experienceRequiredForNextLevel = level == LEVEL_THRESHOLDS.length
                ? 0 : LEVEL_THRESHOLDS[level] - LEVEL_THRESHOLDS[level - 1];
        return new ExperienceProgress(level, experienceIntoLevel,
                experienceRequiredForNextLevel);
    }

    long getExperienceIntoLevel() {
        return getExperienceProgressAt(totalExperience).experienceIntoLevel;
    }

    long getExperienceRequiredForNextLevel() {
        return getExperienceProgressAt(totalExperience).experienceRequiredForNextLevel;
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
        return getCompletedOpponentCount(level) == level.getOpponentCount();
    }

    boolean isLevelUnlocked(GameLevel level) {
        if (level == GameLevel.TRAINING) {
            return true;
        }
        return isLevelCompleted(GameLevel.values()[level.ordinal() - 1]);
    }

    boolean isOpponentDefeated(GameLevel level, int opponentIndex) {
        validateOpponentIndex(level, opponentIndex);
        return defeatedOpponents.get(level)[opponentIndex - 1];
    }

    boolean isOpponentUnlocked(GameLevel level, int opponentIndex) {
        validateOpponentIndex(level, opponentIndex);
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
        validateOpponentIndex(level, opponentIndex);
        int previousPlayerLevel = getPlayerLevel();
        if (!won) {
            return new VictoryResult(false, false, 0, 0, previousPlayerLevel,
                    previousPlayerLevel, false, false, null);
        }

        if (!isOpponentUnlocked(level, opponentIndex)
                || isOpponentDefeated(level, opponentIndex)) {
            return new VictoryResult(true, false, 0, 0, previousPlayerLevel,
                    previousPlayerLevel, isLevelCompleted(level),
                    level == GameLevel.PROVINCIAL && isProvincialChampion(), null);
        }

        defeatedOpponents.get(level)[opponentIndex - 1] = true;
        coins = Math.addExact(coins, level.getCoinReward());
        totalExperience = Math.addExact(totalExperience, level.getExperienceReward());
        int currentPlayerLevel = getPlayerLevel();
        boolean levelCompleted = isLevelCompleted(level);
        String newlyUnlockedOpponentName = getNewlyUnlockedOpponentName(level, opponentIndex);
        return new VictoryResult(true, true, level.getCoinReward(),
                level.getExperienceReward(), previousPlayerLevel, currentPlayerLevel,
                levelCompleted, level == GameLevel.PROVINCIAL && levelCompleted,
                newlyUnlockedOpponentName);
    }

    private String getNewlyUnlockedOpponentName(GameLevel level, int opponentIndex) {
        int nextOpponentIndex = opponentIndex + 1;
        if (nextOpponentIndex <= level.getOpponentCount()
                && isOpponentUnlocked(level, nextOpponentIndex)
                && !isOpponentDefeated(level, nextOpponentIndex)) {
            return level.getOpponent(nextOpponentIndex).getName();
        }

        GameLevel nextLevel = level.getNextLevel();
        if (nextLevel != null && isLevelUnlocked(nextLevel)
                && isOpponentUnlocked(nextLevel, 1)
                && !isOpponentDefeated(nextLevel, 1)) {
            return nextLevel.getOpponent(1).getName();
        }
        return null;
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
        validateOpponentIndex(level, opponentIndex);
        defeatedOpponents.get(level)[opponentIndex - 1] = defeated;
    }

    private static void validateOpponentIndex(GameLevel level, int opponentIndex) {
        if (level == null) {
            throw new IllegalArgumentException("A game level is required.");
        }
        if (opponentIndex < 1 || opponentIndex > level.getOpponentCount()) {
            throw new IllegalArgumentException(
                    "Opponent index must be between 1 and " + level.getOpponentCount()
                            + " for " + level.getDisplayName() + ".");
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
        final String newlyUnlockedOpponentName;

        VictoryResult(boolean won, boolean firstVictory, int coinsEarned,
                int experienceEarned, int previousPlayerLevel, int currentPlayerLevel,
                boolean levelCompleted, boolean provincialChampion,
                String newlyUnlockedOpponentName) {
            this.won = won;
            this.firstVictory = firstVictory;
            this.coinsEarned = coinsEarned;
            this.experienceEarned = experienceEarned;
            this.previousPlayerLevel = previousPlayerLevel;
            this.currentPlayerLevel = currentPlayerLevel;
            this.levelCompleted = levelCompleted;
            this.provincialChampion = provincialChampion;
            this.newlyUnlockedOpponentName = newlyUnlockedOpponentName;
        }

        boolean didLevelUp() {
            return currentPlayerLevel > previousPlayerLevel;
        }
    }

    static final class ExperienceProgress {
        final int playerLevel;
        final long experienceIntoLevel;
        final long experienceRequiredForNextLevel;

        ExperienceProgress(int playerLevel, long experienceIntoLevel,
                long experienceRequiredForNextLevel) {
            this.playerLevel = playerLevel;
            this.experienceIntoLevel = experienceIntoLevel;
            this.experienceRequiredForNextLevel = experienceRequiredForNextLevel;
        }
    }
}
