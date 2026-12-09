import java.util.prefs.Preferences;

final class AdminCommandState {
    private static final String UNLOCKED_MATCH_COUNT_KEY = "unlockedMatchCount";
    private static final Preferences PREFERENCES =
            Preferences.userNodeForPackage(AdminCommandState.class);

    private AdminCommandState() {
    }

    static boolean opponentsUnlocked;
    private static int unlockedMatchCount =
            Math.max(1, Math.min(9, PREFERENCES.getInt(UNLOCKED_MATCH_COUNT_KEY, 1)));

    static boolean isOpponentUnlocked(int levelRow, int opponentIndex) {
        if (opponentsUnlocked) {
            return true;
        }
        int progressionIndex = (2 - levelRow) * 3 + opponentIndex - 1;
        return progressionIndex >= 0 && progressionIndex < unlockedMatchCount;
    }

    static void recordOpponentWin(int levelRow, int opponentIndex) {
        int progressionIndex = (2 - levelRow) * 3 + opponentIndex - 1;
        int nextUnlockedMatchCount = Math.min(9, progressionIndex + 2);
        if (progressionIndex >= 0 && progressionIndex < 9
                && unlockedMatchCount < nextUnlockedMatchCount) {
            unlockedMatchCount = nextUnlockedMatchCount;
            PREFERENCES.putInt(UNLOCKED_MATCH_COUNT_KEY, unlockedMatchCount);
        }
    }

    static void resetProgress() {
        unlockedMatchCount = 1;
        PREFERENCES.putInt(UNLOCKED_MATCH_COUNT_KEY, unlockedMatchCount);
    }
}
