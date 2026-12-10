import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Adapts the shop to the game's persisted progression and coin balance. */
public final class PlayerData {
    private static final Logger LOGGER = Logger.getLogger(PlayerData.class.getName());
    private static final PlayerData INSTANCE = new PlayerData();

    private final ProgressSaveManager saveManager = new ProgressSaveManager();
    private final PlayerProgress progress;
    private final List<Runnable> listeners = new ArrayList<>();
    private final String loadError;

    private PlayerData() {
        PlayerProgress loadedProgress;
        String error = "";
        try {
            loadedProgress = saveManager.load();
        } catch (IOException ex) {
            LOGGER.log(Level.SEVERE, "Could not load player progression.", ex);
            loadedProgress = new PlayerProgress();
            error = "PROGRESS SAVE COULD NOT BE LOADED.";
        }
        progress = loadedProgress;
        loadError = error;
    }

    public static PlayerData get() {
        return INSTANCE;
    }

    public long getCoins() {
        return progress.getCoins();
    }

    public String getEquipped() {
        return progress.getEquippedCharacter();
    }

    public boolean owns(String id) {
        return progress.ownsCharacter(id);
    }

    public boolean buy(String id, int price) {
        PlayerProgress updatedProgress = progress.copy();
        if (!updatedProgress.buyCharacter(id, price)) {
            return false;
        }
        saveAndApply(updatedProgress);
        return true;
    }

    public void equip(String id) {
        PlayerProgress updatedProgress = progress.copy();
        if (!updatedProgress.equipCharacter(id)) {
            throw new IllegalArgumentException("The character must be owned before equipping it.");
        }
        if (!id.equals(progress.getEquippedCharacter())) {
            saveAndApply(updatedProgress);
        }
    }

    public void addCoins(int amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("Coin rewards cannot be negative.");
        }
        PlayerProgress updatedProgress = progress.copy();
        updatedProgress.setCoins(Math.addExact(updatedProgress.getCoins(), amount));
        saveAndApply(updatedProgress);
    }

    public void addListener(Runnable listener) {
        listeners.add(Objects.requireNonNull(listener, "listener"));
    }

    public void removeListener(Runnable listener) {
        listeners.remove(listener);
    }

    PlayerProgress getProgress() {
        return progress;
    }

    ProgressSaveManager getSaveManager() {
        return saveManager;
    }

    String getLoadError() {
        return loadError;
    }

    private void saveAndApply(PlayerProgress updatedProgress) {
        try {
            saveManager.save(updatedProgress);
        } catch (IOException ex) {
            LOGGER.log(Level.SEVERE, "Could not save player shop data.", ex);
            throw new IllegalStateException("Shop changes could not be saved.", ex);
        }
        progress.copyFrom(updatedProgress);
        for (Runnable listener : new ArrayList<>(listeners)) {
            listener.run();
        }
    }
}
