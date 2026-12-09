import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ProgressionSystemTest {
    private ProgressionSystemTest() {
    }

    public static void main(String[] args) throws IOException {
        verifiesExperienceLevelThresholds();
        verifiesOrderedProgressAndFirstVictoryRewards();
        verifiesSaveLoadAndCorruptSaveRecovery();
        System.out.println("ProgressionSystemTest passed.");
    }

    private static void verifiesExperienceLevelThresholds() {
        long[] thresholds = { 0, 100, 250, 450, 700, 1_000, 1_400, 1_900, 2_500, 3_200 };
        PlayerProgress progress = new PlayerProgress();
        for (int i = 0; i < thresholds.length; i++) {
            progress.setTotalExperience(thresholds[i]);
            require(progress.getPlayerLevel() == i + 1,
                    "Incorrect player level at EXP threshold " + thresholds[i]);
        }
        require(progress.getExperienceUntilNextLevel() == 0,
                "Max-level players should not have a next-level requirement.");
    }

    private static void verifiesOrderedProgressAndFirstVictoryRewards() {
        PlayerProgress progress = new PlayerProgress();
        require(progress.isLevelUnlocked(GameLevel.TRAINING), "Training should start unlocked.");
        require(!progress.isLevelUnlocked(GameLevel.BARANGAY), "Barangay should start locked.");
        require(progress.isOpponentUnlocked(GameLevel.TRAINING, 1),
                "Only the first Training opponent should start unlocked.");
        require(!progress.isOpponentUnlocked(GameLevel.TRAINING, 2),
                "Training opponent two should start locked.");

        PlayerProgress.VictoryResult loss =
                progress.recordMatchResult(GameLevel.TRAINING, 2, false);
        require(!loss.won && loss.coinsEarned == 0 && loss.experienceEarned == 0,
                "Losses must not earn rewards.");
        require(!progress.isOpponentUnlocked(GameLevel.TRAINING, 2),
                "A loss must not unlock an opponent.");

        long expectedCoins = 0;
        long expectedExperience = 0;
        for (GameLevel level : GameLevel.values()) {
            for (int opponent = 1; opponent <= 3; opponent++) {
                require(progress.isOpponentUnlocked(level, opponent),
                        "Opponent should unlock in order: " + level + " " + opponent);
                PlayerProgress.VictoryResult first =
                        progress.recordMatchResult(level, opponent, true);
                require(first.firstVictory, "First win should award a reward.");
                expectedCoins += level.getCoinReward();
                expectedExperience += level.getExperienceReward();
                require(first.coinsEarned == level.getCoinReward(),
                        "Unexpected coin reward for " + level);
                require(first.experienceEarned == level.getExperienceReward(),
                        "Unexpected EXP reward for " + level);
                if (level == GameLevel.TRAINING && opponent == 1) {
                    require(first.didLevelUp(), "Training's first victory should level up the player.");
                }

                PlayerProgress.VictoryResult replay =
                        progress.recordMatchResult(level, opponent, true);
                require(!replay.firstVictory && replay.coinsEarned == 0
                                && replay.experienceEarned == 0,
                        "Replays must not duplicate first-win rewards.");
                require(progress.isOpponentDefeated(level, opponent),
                        "First victory should mark opponent completed.");
            }
            require(progress.isLevelCompleted(level), "All three victories should complete level.");
            GameLevel next = level.getNextLevel();
            if (next != null) {
                require(progress.isLevelUnlocked(next),
                        "Completing a level should unlock the next one.");
            }
        }

        require(progress.getCoins() == expectedCoins, "Unexpected total coins.");
        require(progress.getTotalExperience() == expectedExperience, "Unexpected total EXP.");
        require(progress.getPlayerLevel() == 10, "EXP thresholds should cap the player at level 10.");
        require(progress.isProvincialChampion(), "Final Provincial victory should be championship.");
    }

    private static void verifiesSaveLoadAndCorruptSaveRecovery() throws IOException {
        Path directory = Files.createTempDirectory("pickle-smash-progress-test");
        Path saveFile = directory.resolve("progress.properties");
        try {
            ProgressSaveManager saveManager = new ProgressSaveManager(saveFile);
            PlayerProgress progress = new PlayerProgress();
            progress.recordMatchResult(GameLevel.TRAINING, 1, true);
            saveManager.save(progress);

            PlayerProgress loaded = saveManager.load();
            require(loaded.getCoins() == 50 && loaded.getTotalExperience() == 100,
                    "Save/load should preserve wallet and EXP.");
            require(loaded.isOpponentDefeated(GameLevel.TRAINING, 1),
                    "Save/load should preserve opponent completion.");
            require(loaded.isOpponentUnlocked(GameLevel.TRAINING, 2),
                    "Save/load should preserve opponent unlock state.");
            PlayerProgress.VictoryResult replay =
                    loaded.recordMatchResult(GameLevel.TRAINING, 1, true);
            require(!replay.firstVictory && replay.coinsEarned == 0
                            && replay.experienceEarned == 0,
                    "Reloading a save must not re-enable first-win rewards.");

            Files.writeString(saveFile, "version=unsupported\n");
            PlayerProgress recovered = saveManager.load();
            require(recovered.getCoins() == 0 && recovered.getTotalExperience() == 0,
                    "A corrupt save should recover to a new-player profile.");
            require(recovered.isLevelUnlocked(GameLevel.TRAINING)
                            && !recovered.isLevelUnlocked(GameLevel.BARANGAY),
                    "Corrupt-save recovery should restore safe default unlocks.");
        } finally {
            Files.deleteIfExists(saveFile);
            Files.deleteIfExists(directory);
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
