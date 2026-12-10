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
        verifiesLegacyTrainingSaveLoadsUnderSingleOpponentRule();
        verifiesCharacterPurchasesAndEquipmentPersistence();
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
        PlayerProgress.ExperienceProgress afterTraining =
                PlayerProgress.getExperienceProgressAt(100);
        require(afterTraining.playerLevel == 2
                        && afterTraining.experienceIntoLevel == 0
                        && afterTraining.experienceRequiredForNextLevel == 150,
                "The EXP bar should reset at a level threshold.");
        PlayerProgress.ExperienceProgress withinLevel =
                PlayerProgress.getExperienceProgressAt(125);
        require(withinLevel.playerLevel == 2
                        && withinLevel.experienceIntoLevel == 25
                        && withinLevel.experienceRequiredForNextLevel == 150,
                "The EXP bar should show progress within the current level.");
        PlayerProgress.ExperienceProgress maxLevel =
                PlayerProgress.getExperienceProgressAt(3_200);
        require(maxLevel.playerLevel == 10
                        && maxLevel.experienceRequiredForNextLevel == 0,
                "The EXP bar should represent the existing max level.");
        require(progress.getExperienceUntilNextLevel() == 0,
                "Max-level players should not have a next-level requirement.");
    }

    private static void verifiesOrderedProgressAndFirstVictoryRewards() {
        PlayerProgress progress = new PlayerProgress();
        require(progress.isLevelUnlocked(GameLevel.TRAINING), "Training should start unlocked.");
        require(!progress.isLevelUnlocked(GameLevel.BARANGAY), "Barangay should start locked.");
        require(!progress.isLevelUnlocked(GameLevel.CITY),
                "City should remain locked until Barangay is complete.");
        require(!progress.isOpponentUnlocked(GameLevel.CITY, 1),
                "The first City opponent should start locked.");
        require(!progress.isOpponentUnlocked(GameLevel.PROVINCIAL, 1),
                "The first Provincial opponent should start locked.");
        require(GameLevel.TRAINING.getOpponentCount() == 1,
                "Training should contain only one opponent.");
        require(progress.isOpponentUnlocked(GameLevel.TRAINING, 1),
                "The single Training opponent should start unlocked.");

        PlayerProgress.VictoryResult loss =
                progress.recordMatchResult(GameLevel.TRAINING, 1, false);
        require(!loss.won && loss.coinsEarned == 0 && loss.experienceEarned == 0,
                "Losses must not earn rewards.");
        require(loss.newlyUnlockedOpponentName == null,
                "A loss must not report an opponent unlock.");
        require(!progress.isLevelUnlocked(GameLevel.BARANGAY),
                "Losing the Training match must not unlock Barangay.");

        long expectedCoins = 0;
        long expectedExperience = 0;
        for (GameLevel level : GameLevel.values()) {
            for (int opponent = 1; opponent <= level.getOpponentCount(); opponent++) {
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
                String expectedUnlockedOpponent = opponent < level.getOpponentCount()
                        ? level.getOpponent(opponent + 1).getName()
                        : level.getNextLevel() == null
                                ? null : level.getNextLevel().getOpponent(1).getName();
                require(java.util.Objects.equals(
                                first.newlyUnlockedOpponentName, expectedUnlockedOpponent),
                        "A first win should report only the opponent it actually unlocked.");
                if (level == GameLevel.TRAINING && opponent == 1) {
                    require(first.didLevelUp(), "Training's first victory should level up the player.");
                }
                if (level == GameLevel.CITY && opponent == 2) {
                    require(!first.didLevelUp(),
                            "A normal victory should not report a level-up without crossing a threshold.");
                }

                PlayerProgress.VictoryResult replay =
                        progress.recordMatchResult(level, opponent, true);
                require(!replay.firstVictory && replay.coinsEarned == 0
                                && replay.experienceEarned == 0,
                        "Replays must not duplicate first-win rewards.");
                require(replay.newlyUnlockedOpponentName == null,
                        "Replays must not report a newly unlocked opponent.");
                require(progress.isOpponentDefeated(level, opponent),
                        "First victory should mark opponent completed.");
            }
            require(progress.isLevelCompleted(level),
                    "All opponents should complete the level: " + level);
            GameLevel next = level.getNextLevel();
            if (next != null) {
                require(progress.isLevelUnlocked(next),
                        "Completing a level should unlock the next one.");
            }
            if (level == GameLevel.TRAINING) {
                require(progress.isOpponentUnlocked(GameLevel.BARANGAY, 1),
                        "Winning the single Training opponent should unlock Barangay opponent one.");
                require(!progress.isOpponentUnlocked(GameLevel.BARANGAY, 2),
                        "Barangay opponent two should remain locked until opponent one is defeated.");
                require(!progress.isOpponentUnlocked(GameLevel.CITY, 1),
                        "City opponent one should remain locked until Barangay is complete.");
            }
            if (level == GameLevel.BARANGAY) {
                require(progress.isOpponentUnlocked(GameLevel.CITY, 1),
                        "Completing Barangay should unlock City opponent one.");
                require(!progress.isOpponentUnlocked(GameLevel.PROVINCIAL, 1),
                        "Provincial opponent one should remain locked until City is complete.");
            }
        }

        require(progress.getCoins() == expectedCoins, "Unexpected total coins.");
        require(progress.getTotalExperience() == expectedExperience, "Unexpected total EXP.");
        require(expectedExperience == 3_100,
                "The configured rewards should total 3,100 EXP with one Training opponent.");
        require(progress.getPlayerLevel() == 9,
                "Configured rewards with one Training opponent should reach player level 9.");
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
            require(loaded.isLevelUnlocked(GameLevel.BARANGAY)
                            && loaded.isOpponentUnlocked(GameLevel.BARANGAY, 1),
                    "Save/load should preserve the Barangay unlock after Training victory.");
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

    private static void verifiesLegacyTrainingSaveLoadsUnderSingleOpponentRule()
            throws IOException {
        Path directory = Files.createTempDirectory("pickle-smash-legacy-progress-test");
        Path saveFile = directory.resolve("progress.properties");
        try {
            StringBuilder legacySave = new StringBuilder(
                    "version=1\ncoins=50\nexperience=100\n");
            for (GameLevel level : GameLevel.values()) {
                for (int opponent = 1; opponent <= 3; opponent++) {
                    boolean defeated = level == GameLevel.TRAINING && opponent == 1;
                    legacySave.append("defeated.")
                            .append(level.name().toLowerCase())
                            .append('.').append(opponent)
                            .append('=').append(defeated).append('\n');
                }
            }
            Files.writeString(saveFile, legacySave.toString());

            PlayerProgress loaded = new ProgressSaveManager(saveFile).load();
            require(loaded.isLevelCompleted(GameLevel.TRAINING),
                    "The former Training win should complete one-opponent Training.");
            require(loaded.isOpponentUnlocked(GameLevel.BARANGAY, 1),
                    "Legacy saves should unlock the first Barangay opponent after Training.");
            require(loaded.ownsCharacter("store10")
                            && loaded.ownsCharacter("store11")
                            && loaded.getEquippedCharacter().equals("store10"),
                    "Legacy saves should migrate to the supplied free characters.");
        } finally {
            Files.deleteIfExists(saveFile);
            Files.deleteIfExists(directory);
        }
    }

    private static void verifiesCharacterPurchasesAndEquipmentPersistence() throws IOException {
        Path directory = Files.createTempDirectory("pickle-smash-character-test");
        Path saveFile = directory.resolve("progress.properties");
        try {
            PlayerProgress progress = new PlayerProgress();
            require(progress.ownsCharacter("store10") && progress.ownsCharacter("store11"),
                    "The supplied store characters should be free and owned.");
            require(progress.equipCharacter("store10")
                            && progress.getEquippedCharacter().equals("store10"),
                    "The supplied store characters should be immediately equippable.");
            progress.equipCharacter("store11");
            require(ShopCharacter.findById("store4") != null
                            && ShopCharacter.findById("store9") != null,
                    "All newly supplied store characters should be in the catalog.");
            require(ShopCharacter.findById("store4").price == 600
                            && ShopCharacter.findById("store9").price == 1100,
                    "The new store characters should expose their configured prices.");
            require(ShopCharacter.SHOP_CHARACTERS.length == 11
                            && ShopCharacter.SHOP_CHARACTERS[0].id.equals("store10")
                            && ShopCharacter.SHOP_CHARACTERS[10].id.equals("store9"),
                    "The store should contain only the eleven supplied character images.");
            progress.setCoins(349);
            require(!progress.buyCharacter("store2", 350),
                    "A purchase must fail when the player is short one coin.");
            require(progress.getCoins() == 349 && !progress.ownsCharacter("store2"),
                    "A failed purchase must not change coins or ownership.");

            progress.setCoins(350);
            require(progress.buyCharacter("store2", 350),
                    "A character should be purchasable when the balance covers its price.");
            require(progress.getCoins() == 0 && progress.ownsCharacter("store2"),
                    "A purchase should deduct coins and grant ownership together.");
            require(!progress.equipCharacter("store3"),
                    "A character must be owned before it can be equipped.");
            require(progress.equipCharacter("store2")
                            && progress.getEquippedCharacter().equals("store2"),
                    "An owned character should be equippable.");

            ProgressSaveManager saveManager = new ProgressSaveManager(saveFile);
            saveManager.save(progress);
            PlayerProgress loaded = saveManager.load();
            require(loaded.getCoins() == 0 && loaded.ownsCharacter("store2")
                            && loaded.getEquippedCharacter().equals("store2"),
                    "Character purchases, equipment, and coins must survive reload.");
            require(!loaded.buyCharacter("store2", 350),
                    "Reloading must not make an owned character purchasable again.");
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
