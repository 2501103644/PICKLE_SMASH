import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Adapter between the character shop and the game's persisted player progression. */
public final class PlayerData {
    private final PlayerProgress progress;
    private final ProgressSaveManager saveManager;
    private final List<Runnable> listeners = new ArrayList<>();

    PlayerData(PlayerProgress progress, ProgressSaveManager saveManager) {
        this.progress = Objects.requireNonNull(progress, "progress");
        this.saveManager = Objects.requireNonNull(saveManager, "saveManager");
    }

    public long getCoins() { return progress.getCoins(); }
    public String getEquipped() { return progress.getEquippedCharacter(); }
    public boolean owns(String id) { return progress.ownsCharacter(id); }

    public void addCoins(int amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("Coin rewards cannot be negative.");
        }
        long previousCoins = progress.getCoins();
        progress.setCoins(Math.addExact(previousCoins, amount));
        saveAndRollback(() -> progress.setCoins(previousCoins));
    }

    public boolean buy(String id, int price) {
        if (!ShopCharacter.isKnownId(id) || owns(id) || getCoins() < price) {
            return false;
        }
        long previousCoins = progress.getCoins();
        if (!progress.purchaseCharacter(id, price)) {
            return false;
        }
        saveAndRollback(() -> {
            progress.setCoins(previousCoins);
            progress.setOwnedCharacter(id, false);
        });
        return true;
    }

    public void equip(String id) {
        if (!owns(id)) {
            throw new IllegalArgumentException("The character must be owned before it can be equipped.");
        }
        String previousEquipped = progress.getEquippedCharacter();
        if (!progress.equipCharacter(id)) {
            return;
        }
        saveAndRollback(() -> progress.setEquippedCharacter(previousEquipped));
    }

    public void addListener(Runnable r) { listeners.add(r); }
    public void removeListener(Runnable r) { listeners.remove(r); }

    private void saveAndRollback(Runnable rollback) {
        try {
            saveManager.save(progress);
        } catch (IOException ex) {
            rollback.run();
            throw new IllegalStateException("Could not save character inventory.", ex);
        }
        new ArrayList<>(listeners).forEach(Runnable::run);
    }
}
