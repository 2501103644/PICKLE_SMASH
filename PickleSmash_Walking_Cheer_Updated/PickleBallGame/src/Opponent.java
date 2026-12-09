final class Opponent {
    private final int index;
    private final String name;
    private final String difficulty;

    Opponent(int index, String name, String difficulty) {
        if (index < 1 || index > 3) {
            throw new IllegalArgumentException("Opponent index must be between 1 and 3.");
        }
        if (name == null || name.isBlank() || difficulty == null || difficulty.isBlank()) {
            throw new IllegalArgumentException("Opponent name and difficulty are required.");
        }
        this.index = index;
        this.name = name;
        this.difficulty = difficulty;
    }

    int getIndex() {
        return index;
    }

    String getName() {
        return name;
    }

    String getDifficulty() {
        return difficulty;
    }
}
