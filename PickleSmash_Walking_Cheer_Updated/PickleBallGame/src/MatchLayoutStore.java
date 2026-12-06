import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

public final class MatchLayoutStore {
    public static final String FILE_NAME = "match-layout.csv";

    public static final class Layout {
        public final List<MapLayoutStore.Entry> assets = new ArrayList<>();
        public double playerX = -23.5;
        public double playerY = 4.5;
        public double opponentX = 23.5;
        public double opponentY = -4.5;
        public double playerScale = 1.0;
        public double opponentScale = 1.0;
        public boolean useCustomBackground;
        public boolean useCustomPlayerSheet;
        public boolean useCustomOpponentSheet;
    }

    private MatchLayoutStore() {
    }

    public static File getLayoutFile() {
        File assetsDirectory = AssetLoader.getAssetsDirectory();
        if (assetsDirectory != null) {
            return new File(assetsDirectory, FILE_NAME);
        }
        return new File(new File(System.getProperty("user.dir"), "assets"), FILE_NAME);
    }

    public static File getBackgroundFile() {
        return new File(getLayoutFile().getParentFile(), "match-background.png");
    }

    public static File getPlayerSheetFile() {
        return new File(getLayoutFile().getParentFile(), "match-player-sheet.png");
    }

    public static File getOpponentSheetFile() {
        return new File(getLayoutFile().getParentFile(), "match-opponent-sheet.png");
    }

    public static BufferedImage loadBackground() {
        return loadImage(getBackgroundFile());
    }

    public static BufferedImage loadPlayerSheet() {
        return loadImage(getPlayerSheetFile());
    }

    public static BufferedImage loadOpponentSheet() {
        return loadImage(getOpponentSheetFile());
    }

    private static BufferedImage loadImage(File file) {
        if (!file.isFile()) {
            return null;
        }
        try {
            return ImageIO.read(file);
        } catch (IOException ex) {
            System.err.println("[MatchLayoutStore] Could not load " + file + ": " + ex.getMessage());
            return null;
        }
    }

    public static Layout load() {
        File file = getLayoutFile();
        Layout layout = new Layout();
        if (!file.isFile()) {
            return layout;
        }

        try (BufferedReader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] values = line.trim().split(",", -1);
                if (values.length == 0 || values[0].isEmpty() || values[0].startsWith("#")) {
                    continue;
                }
                switch (values[0]) {
                    case "PLAYER":
                        if (values.length >= 4) {
                            layout.playerX = parseDouble(values[1]);
                            layout.playerY = parseDouble(values[2]);
                            layout.playerScale = parseScale(values[3]);
                        }
                        break;
                    case "OPPONENT":
                        if (values.length >= 4) {
                            layout.opponentX = parseDouble(values[1]);
                            layout.opponentY = parseDouble(values[2]);
                            layout.opponentScale = parseScale(values[3]);
                        }
                        break;
                    case "BACKGROUND":
                        if (values.length >= 2) {
                            layout.useCustomBackground = Boolean.parseBoolean(values[1]);
                        }
                        break;
                    case "PLAYER_SHEET":
                        if (values.length >= 2) {
                            layout.useCustomPlayerSheet = Boolean.parseBoolean(values[1]);
                        }
                        break;
                    case "OPPONENT_SHEET":
                        if (values.length >= 2) {
                            layout.useCustomOpponentSheet = Boolean.parseBoolean(values[1]);
                        }
                        break;
                    case "ASSET":
                        if (values.length >= 9) {
                            layout.assets.add(new MapLayoutStore.Entry(
                                    values[1],
                                    Integer.parseInt(values[2]), Integer.parseInt(values[3]),
                                    Integer.parseInt(values[4]), Integer.parseInt(values[5]),
                                    Integer.parseInt(values[6]), Boolean.parseBoolean(values[7]),
                                    Integer.parseInt(values[8])));
                        }
                        break;
                    default:
                        throw new IOException("Unknown match layout record: " + values[0]);
                }
            }
            return layout;
        } catch (IOException | RuntimeException ex) {
            System.err.println("[MatchLayoutStore] Could not load " + file + ": " + ex.getMessage());
            return new Layout();
        }
    }

    public static void save(Layout layout) throws IOException {
        File file = getLayoutFile();
        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Could not create match layout directory: " + parent);
        }
        File temporaryFile = File.createTempFile(FILE_NAME, ".tmp", parent);
        try {
            try (BufferedWriter writer = Files.newBufferedWriter(
                    temporaryFile.toPath(), StandardCharsets.UTF_8)) {
                writer.write("# Character position/scale; custom background/sheets; placed ASSET records\n");
                writer.write(String.format(java.util.Locale.ROOT, "PLAYER,%.4f,%.4f,%.4f%n",
                        layout.playerX, layout.playerY, layout.playerScale));
                writer.write(String.format(java.util.Locale.ROOT, "OPPONENT,%.4f,%.4f,%.4f%n",
                        layout.opponentX, layout.opponentY, layout.opponentScale));
                writer.write("BACKGROUND," + Boolean.toString(layout.useCustomBackground));
                writer.newLine();
                writer.write("PLAYER_SHEET," + Boolean.toString(layout.useCustomPlayerSheet));
                writer.newLine();
                writer.write("OPPONENT_SHEET," + Boolean.toString(layout.useCustomOpponentSheet));
                writer.newLine();
                for (MapLayoutStore.Entry entry : layout.assets) {
                    writer.write(String.join(",",
                            "ASSET", entry.assetKey,
                            Integer.toString(entry.x), Integer.toString(entry.y),
                            Integer.toString(entry.width), Integer.toString(entry.height),
                            Integer.toString(entry.sortY), Boolean.toString(entry.blocking),
                            Integer.toString(entry.rotationDegrees)));
                    writer.newLine();
                }
            }
            try {
                Files.move(temporaryFile.toPath(), file.toPath(),
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temporaryFile.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporaryFile.toPath());
        }
    }

    private static double parseDouble(String value) {
        double parsed = Double.parseDouble(value);
        if (!Double.isFinite(parsed)) {
            throw new IllegalArgumentException("Invalid match layout number.");
        }
        return parsed;
    }

    private static double parseScale(String value) {
        double scale = parseDouble(value);
        if (scale < 0.35 || scale > 3.0) {
            throw new IllegalArgumentException("Character scale must be between 0.35 and 3.0.");
        }
        return scale;
    }
}
