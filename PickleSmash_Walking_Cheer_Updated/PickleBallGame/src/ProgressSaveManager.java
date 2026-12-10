import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.logging.Level;
import java.util.logging.Logger;

final class ProgressSaveManager {
    private static final Logger LOGGER = Logger.getLogger(ProgressSaveManager.class.getName());
    private final Path saveFile;

    ProgressSaveManager() {
        this(Path.of(System.getProperty("user.home"), ".pickle-smash", "player-progress.properties"));
    }

    ProgressSaveManager(Path saveFile) {
        if (saveFile == null) {
            throw new IllegalArgumentException("A save path is required.");
        }
        this.saveFile = saveFile;
    }

    PlayerProgress load() throws IOException {
        if (!Files.exists(saveFile)) {
            PlayerProgress progress = new PlayerProgress();
            save(progress);
            return progress;
        }

        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(saveFile)) {
            properties.load(input);
            return fromProperties(properties);
        } catch (IllegalArgumentException ex) {
            LOGGER.log(Level.WARNING,
                    "Player progress save is corrupted; starting with default progression.", ex);
            PlayerProgress defaults = new PlayerProgress();
            save(defaults);
            return defaults;
        }
    }

    void save(PlayerProgress progress) throws IOException {
        if (progress == null) {
            throw new IllegalArgumentException("Player progress is required.");
        }

        Properties properties = new Properties();
        properties.setProperty("version", "1");
        properties.setProperty("coins", Long.toString(progress.getCoins()));
        properties.setProperty("experience", Long.toString(progress.getTotalExperience()));
        properties.setProperty("characters.owned",
                String.join(",", progress.getOwnedCharacters()));
        properties.setProperty("characters.equipped", progress.getEquippedCharacter());
        for (GameLevel level : GameLevel.values()) {
            for (int opponent = 1; opponent <= level.getOpponentCount(); opponent++) {
                properties.setProperty(
                        opponentKey(level, opponent),
                        Boolean.toString(progress.isOpponentDefeated(level, opponent)));
            }
        }

        Path parent = saveFile.toAbsolutePath().getParent();
        Files.createDirectories(parent);
        Path temporaryFile = saveFile.resolveSibling(saveFile.getFileName() + ".tmp");
        try {
            try (OutputStream output = Files.newOutputStream(temporaryFile)) {
                properties.store(output, "Pickle Smash player progression");
            }
            try {
                Files.move(temporaryFile, saveFile,
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temporaryFile, saveFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporaryFile);
        }
    }

    Path getSaveFile() {
        return saveFile;
    }

    private static PlayerProgress fromProperties(Properties properties) {
        if (!"1".equals(properties.getProperty("version"))) {
            throw new IllegalArgumentException("Unsupported player progress save version.");
        }
        PlayerProgress progress = new PlayerProgress();
        progress.setCoins(parseNonNegativeLong(properties, "coins"));
        progress.setTotalExperience(parseNonNegativeLong(properties, "experience"));
        String ownedCharacters = properties.getProperty("characters.owned");
        if (ownedCharacters != null) {
            Set<String> owned = new TreeSet<>();
            for (String id : ownedCharacters.split(",")) {
                if (id.isEmpty() || !owned.add(id)) {
                    throw new IllegalArgumentException("Invalid owned character list.");
                }
            }
            if (containsLegacyCharacter(owned)) {
                owned.removeIf(ProgressSaveManager::isLegacyCharacter);
                owned.add("store10");
                owned.add("store11");
            }
            progress.setOwnedCharacters(owned);
            String equipped = properties.getProperty("characters.equipped");
            if (equipped == null) {
                throw new IllegalArgumentException("Missing equipped character.");
            }
            progress.setEquippedCharacter(
                    isLegacyCharacter(equipped) ? "store10" : equipped);
        }
        for (GameLevel level : GameLevel.values()) {
            for (int opponent = 1; opponent <= level.getOpponentCount(); opponent++) {
                String key = opponentKey(level, opponent);
                String stored = properties.getProperty(key);
                if (!"true".equals(stored) && !"false".equals(stored)) {
                    throw new IllegalArgumentException("Invalid opponent status: " + key);
                }
                progress.setOpponentDefeated(level, opponent, Boolean.parseBoolean(stored));
            }
        }
        for (GameLevel level : GameLevel.values()) {
            boolean foundIncompleteOpponent = false;
            for (int opponent = 1; opponent <= level.getOpponentCount(); opponent++) {
                boolean defeated = progress.isOpponentDefeated(level, opponent);
                if (foundIncompleteOpponent && defeated) {
                    throw new IllegalArgumentException("Opponent completions are out of order.");
                }
                foundIncompleteOpponent |= !defeated;
            }
            if (level != GameLevel.TRAINING
                    && !progress.isLevelCompleted(GameLevel.values()[level.ordinal() - 1])
                    && progress.getCompletedOpponentCount(level) > 0) {
                throw new IllegalArgumentException("A locked level contains completed opponents.");
            }
        }
        return progress;
    }

    private static long parseNonNegativeLong(Properties properties, String key) {
        String value = properties.getProperty(key);
        try {
            long parsed = Long.parseLong(value);
            if (parsed < 0) {
                throw new NumberFormatException("value is negative");
            }
            return parsed;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid player progress value: " + key, ex);
        }
    }

    private static String opponentKey(GameLevel level, int opponent) {
        return "defeated." + level.name().toLowerCase() + "." + opponent;
    }

    private static boolean containsLegacyCharacter(Set<String> characterIds) {
        for (String characterId : characterIds) {
            if (isLegacyCharacter(characterId)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isLegacyCharacter(String characterId) {
        return switch (characterId) {
            case "paddle_pro", "spin_master", "smash_king", "rookie", "sally",
                    "larry", "ninja", "king" -> true;
            default -> false;
        };
    }
}
