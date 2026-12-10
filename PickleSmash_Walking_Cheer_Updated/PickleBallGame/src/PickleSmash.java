import javax.sound.sampled.*;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;

/**
 * PICKLE SMASH - Barangay Court Edition (Java / Swing port)
 *
 * Compile:  javac PickleSmash.java
 * Run:      java PickleSmash
 *
 * Controls: WASD / Arrows = move, SHIFT = sprint, SPACE / J / Left-Click = hit/serve,
 *           E / K / ENTER / Right-Click = smash, ESC = pause.
 */
public class PickleSmash extends JPanel implements KeyListener, MouseListener {

    private static final ButtonSound VICTORY_SOUND = new ButtonSound("audio/victory_sound.wav");
    private static final ButtonSound LOSS_SOUND = new ButtonSound("audio/game_over.wav");
    private static final ButtonSound PADDLE_CONTACT_SOUND = new ButtonSound("audio/realistic_dink.wav");

    // ======================================================================
    // 0. CONSTANTS
    // ======================================================================
    static final int VW = 1280, VH = 720;

    static final double HALF_LEN = 22, HALF_WID = 10, KITCHEN = 7, NET_H = 3.0;
    private static final double OPPONENT_SERVE_BOUNCE_DELAY = 0.3;

    static final double P_CENTER_X = 640, P_TOP_Y = 486, P_BOT_Y = 646,
            P_TOP_HALF_W = 455, P_BOT_HALF_W = 590, P_HEIGHT_SCALE = 16;

    enum Mode { MENU, PLAYING, PAUSED, GAMEOVER }
    enum Phase { SERVE_WAIT, SERVE_IN_FLIGHT, RALLY, POINT_PAUSE }

    static final String[][] RULE_CARDS = {
            {"1. RALLY SCORING (TO 11)", "The winner of every rally scores 1 point and serves next. Games go to 11 and must be won by 2 points."},
            {"2. CROSS-COURT SERVE", "Serve from behind the baseline. EVEN score (0,2,4..) = serve from the RIGHT; ODD (1,3,5..) = LEFT. The serve must land diagonally beyond the opponent's Kitchen line."},
            {"3. THE TWO-BOUNCE RULE", "The receiver MUST let the serve bounce once. Then the server MUST let the return bounce once. After that, volleys or bounce shots are both allowed."},
            {"4. NON-VOLLEY ZONE (KITCHEN)", "The 7-ft zone by the net is the KITCHEN. You CANNOT volley while standing in it or touching its line. Stepping in to hit a ball that already bounced is legal."},
            {"5. FAULTS & LINE CALLS", "Faults: ball hits the net, lands out, bounces twice on one side, a serve lands in the Kitchen, or a Two-Bounce / Kitchen volley violation. Lines are IN!"},
            {"6. PRO TIPS & CONTROLS", "Hold UP/DOWN (W/S) while swinging to aim cross-court or down the line. LEFT/RIGHT (A/D) = soft dink / deep drive. Use SMASH when the ball is high above the net."}
    };

    enum Difficulty {
        CASUAL("CASUAL", 7.2, 0.55, 2.8, 0.05, 2.0, 0.15),
        BARANGAY("BARANGAY CHAMP", 13.0, 0.20, 1.1, 0.55, 2.9, 0.04),
        PRO("PRO DINKER", 16.0, 0.11, 0.45, 0.85, 3.2, 0.01);
        final String label;
        final double speed, reaction, errorMargin, smashChance, hitReach, missChance;
        Difficulty(String l, double s, double r, double e, double sc, double hr, double mc) {
            label = l; speed = s; reaction = r; errorMargin = e;
            smashChance = sc; hitReach = hr; missChance = mc;
        }
    }

    // ======================================================================
    // 1. AUDIO (gameplay sound effects and synthesized retro sounds)
    // ======================================================================
    static class Audio {
        volatile boolean enabled = true;
        private volatile int volume = 100;
        final ExecutorService pool = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r); t.setDaemon(true); return t;
        });
        final ScheduledExecutorService sched = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r); t.setDaemon(true); return t;
        });
        static final float SR = 22050f;

        void tone(double freq, String type, double dur, double vol, double slideTo) {
            int currentVolume = volume;
            if (!enabled || currentVolume == 0) return;
            double adjustedVolume = vol * currentVolume / 100.0;
            pool.submit(() -> {
                try {
                    int n = (int) (SR * dur);
                    byte[] data = new byte[n * 2];
                    double phase = 0;
                    for (int i = 0; i < n; i++) {
                        double t = i / (double) n;
                        double f = slideTo > 0 ? freq * Math.pow(slideTo / freq, t) : freq;
                        phase += 2 * Math.PI * f / SR;
                        double p = phase % (2 * Math.PI);
                        double s;
                        switch (type) {
                            case "square":   s = p < Math.PI ? 1 : -1; break;
                            case "sawtooth": s = p / Math.PI - 1; break;
                            case "triangle": s = 2 * Math.abs(p / Math.PI - 1) - 1; break;
                            default:         s = Math.sin(p);
                        }
                        double env = adjustedVolume * Math.pow(0.001 / adjustedVolume, t);
                        short v = (short) (s * env * 32767 * 0.6);
                        data[2 * i] = (byte) (v & 0xff);
                        data[2 * i + 1] = (byte) ((v >> 8) & 0xff);
                    }
                    AudioFormat fmt = new AudioFormat(SR, 16, 1, true, false);
                    Clip clip = AudioSystem.getClip();
                    clip.open(fmt, data, 0, data.length);
                    clip.addLineListener(e -> { if (e.getType() == LineEvent.Type.STOP) clip.close(); });
                    clip.start();
                } catch (Exception ignored) { /* no audio device: stay silent */ }
            });
        }
        void setVolume(int volume) {
            this.volume = Math.max(0, Math.min(100, volume));
            PADDLE_CONTACT_SOUND.setVolume(this.volume);
        }
        void tone(double f, String type, double dur, double vol) { tone(f, type, dur, vol, -1); }
        void later(int ms, Runnable r) { sched.schedule(r, ms, TimeUnit.MILLISECONDS); }

        void paddleContact() {
            if (!enabled || volume == 0) return;
            PADDLE_CONTACT_SOUND.play();
        }
        void bounce() { tone(260, "sine", 0.07, 0.16, 130); }
        void netHit() { tone(130, "sawtooth", 0.16, 0.2, 65); }
        void fault() { tone(190, "sawtooth", 0.22, 0.22, 110); later(160, () -> tone(145, "sawtooth", 0.28, 0.22, 95)); }
        void pointWon() {
            tone(523.25, "square", 0.11, 0.15);
            later(100, () -> tone(659.25, "square", 0.11, 0.15));
            later(200, () -> tone(783.99, "square", 0.22, 0.16));
        }
        void winMatch() {
            VICTORY_SOUND.play();
        }
        void loseMatch() {
            LOSS_SOUND.play();
        }
    }
    final Audio sfx = new Audio();

    void setSoundEffectsVolume(int volume) {
        sfx.setVolume(volume);
        VICTORY_SOUND.setVolume(volume);
        LOSS_SOUND.setVolume(volume);
    }

    // ======================================================================
    // 2. GAME OBJECTS
    // ======================================================================
    static class Actor {
        String side;
        double x, y, walkCycle, swingTimer;
        boolean smashSwing, inKitchen;
        double aiTargetX, aiTargetY, aiServeTimer;
        double baseSpeed = 15.5, sprintMult = 1.42;
    }

    static class TrailPt { double x, y, z; boolean smash; TrailPt(double x, double y, double z, boolean s) { this.x = x; this.y = y; this.z = z; smash = s; } }

    static class Ball {
        double x = -22.5, y = 4.5, z = 2.2, vx, vy, vz;
        boolean active, isSmash;
        final LinkedList<TrailPt> trail = new LinkedList<>();
    }

    static class Callout {
        String text; double x, y, z, life = 1.5; Color color;
        Callout(String t, double x, double y, double z, Color c) { text = t; this.x = x; this.y = y; this.z = z; color = c; }
    }

    static class VictoryConfetti {
        double x, y, speed, sway, phase;
        int size;
        Color color;

        VictoryConfetti(double x, double y, double speed, double sway, double phase, int size, Color color) {
            this.x = x; this.y = y; this.speed = speed; this.sway = sway;
            this.phase = phase; this.size = size; this.color = color;
        }
    }

    static class P { double sx, sy, syGround, scale; }

    static class ServeResult {
        boolean valid; String callout, reason;
        ServeResult(boolean v, String c, String r) { valid = v; callout = c; reason = r; }
    }

    final Actor player = new Actor();
    final Actor opponent = new Actor();
    final Ball ball = new Ball();
    final List<Callout> callouts = new ArrayList<>();
    final List<VictoryConfetti> victoryConfetti = new ArrayList<>();

    Mode mode = Mode.MENU;
    Difficulty difficulty = Difficulty.CASUAL;
    int scoreYou = 0, scoreOpp = 0;
    String server = "YOU";
    private String playerDisplayName = "YOU";
    Phase phase = Phase.SERVE_WAIT;
    double phaseTimer = 0;
    int shotCount = 0, bouncesOnSide = 0;
    double opponentServeBounceDelay;
    String lastHitBy = null;
    boolean opponentMissesCurrentShot, opponentMissAnnounced;
    String expectedServeSide = "RIGHT";
    String bannerText = "WAITING FOR SERVE", statusText = "WAITING FOR SERVE",
            ruleHintText = "STAND BEHIND BASELINE & SERVE CROSS-COURT";
    double crowdCheerTimer = 0, animTime = 0;

    boolean modalVisible = true, showRules = false, showPauseRules = false, youWon = false;
    double gameOverTimer = 0;
    double victoryCelebrationTimer = 0;
    private double playerShotAnimationTime;
    private double playerShotAnimationDuration;
    private boolean playerShotAnimationSmash;
    private boolean playerShotAnimationFitsDuration;
    private double playerServeAnimationTime;
    private boolean playerServeAnimationActive;

    final Set<Integer> keys = new HashSet<>();
    final Random rng = new Random();
    private final Map<BufferedImage, Rectangle> spriteContentBounds = new IdentityHashMap<>();
    private final Runnable exitAction;
    private BufferedImage[][][] playerAnimationSprites;
    private BufferedImage[][][] basePlayerAnimationSprites;
    private BufferedImage[][][] customPlayerAnimationSprites;
    private BufferedImage[] playerHitAnimationFrames;
    private BufferedImage[] playerSmashAnimationFrames;
    private BufferedImage[] playerServeAnimationFrames;
    private OpponentAnimationSprites opponentAnimationSprites;
    private OpponentAnimationSprites baseOpponentAnimationSprites;
    private GameplayOpponentSprites customOpponentAnimationSprites;
    private final Runnable continueAction;
    private Runnable matchFinishedAction;
    private GameLevel gameLevel;
    private final MatchLayoutStore.Layout matchLayout;
    private final BufferedImage trainingCourtBackground;
    private int opponentIndex;
    private int difficultyTier;
    private MapAssetRegistry matchAssetRegistry;
    private BufferedImage customMatchBackground;
    private BufferedImage pendingMatchBackgroundImage;
    private BufferedImage pendingPlayerSheetImage;
    private BufferedImage pendingOpponentSheetImage;
    private boolean matchEditorActive;
    private boolean matchEditorResizeMode;
    private boolean matchEditorResizing;
    private String matchEditorSelection;
    private int selectedMatchAsset = -1;
    private boolean matchEditorDragging;
    private double matchEditorDragOffsetX;
    private double matchEditorDragOffsetY;
    private String matchEditorMessage = "";
    private double playerVisualScale = 1.0;
    private double opponentVisualScale = 1.0;

    // ======================================================================
    // 3. SETUP
    // ======================================================================
    PickleSmash() {
        this(false, null);
    }

    PickleSmash(boolean embedded, Runnable exitAction) {
        this(embedded, exitAction, 0, false, false, null, null);
    }

    PickleSmash(boolean embedded, Runnable exitAction, boolean barangayOpponentOne) {
        this(embedded, exitAction, barangayOpponentOne ? 1 : 0);
    }

    PickleSmash(boolean embedded, Runnable exitAction, int barangayOpponentIndex) {
        this(embedded, exitAction, barangayOpponentIndex, false);
    }

    PickleSmash(
            boolean embedded, Runnable exitAction, int opponentIndex, boolean cityLevel) {
        this(embedded, exitAction, opponentIndex, cityLevel, false);
    }

    PickleSmash(
            boolean embedded, Runnable exitAction, int opponentIndex,
            boolean cityLevel, boolean provincialLevel) {
        this(embedded, exitAction, opponentIndex, cityLevel, provincialLevel, null, null);
    }

    PickleSmash(
            boolean embedded, Runnable exitAction, int opponentIndex,
            boolean cityLevel, boolean provincialLevel,
            Runnable continueAction, Runnable matchFinishedAction) {
        this(embedded, exitAction, opponentIndex,
                provincialLevel ? GameLevel.PROVINCIAL
                        : cityLevel ? GameLevel.CITY
                                : opponentIndex > 0 ? GameLevel.BARANGAY : GameLevel.TRAINING,
                continueAction, matchFinishedAction);
    }

    PickleSmash(
            boolean embedded, Runnable exitAction, int opponentIndex, GameLevel gameLevel,
            Runnable continueAction, Runnable matchFinishedAction) {
        this.exitAction = exitAction;
        this.continueAction = continueAction;
        this.matchFinishedAction = matchFinishedAction;
        this.gameLevel = java.util.Objects.requireNonNull(gameLevel, "gameLevel");
        this.opponentIndex = opponentIndex;
        playerServeAnimationFrames = GameplayServeSprites.load("player_serve");
        if (embedded) {
            String backgroundAsset = gameLevel.getCourtAsset();
            trainingCourtBackground = AssetLoader.loadImage(backgroundAsset);
            if (trainingCourtBackground == null) {
                throw new IllegalStateException("Could not load assets/" + backgroundAsset + ".png");
            }
        } else {
            trainingCourtBackground = null;
        }
        matchLayout = MatchLayoutStore.load();
        if (matchLayout.useCustomOpponentSheet) {
            BufferedImage sheet = MatchLayoutStore.loadOpponentSheet();
            if (sheet == null) {
                System.err.println("[PickleSmash] The saved opponent sprite sheet is missing or unreadable.");
                matchLayout.useCustomOpponentSheet = false;
            } else {
                try {
                    customOpponentAnimationSprites = GameplayOpponentSprites.fromImage(sheet);
                } catch (IllegalArgumentException | IllegalStateException ex) {
                    System.err.println("[PickleSmash] Could not load the saved opponent sprite sheet: "
                            + ex.getMessage());
                    matchLayout.useCustomOpponentSheet = false;
                }
            }
        }
        if (matchLayout.useCustomPlayerSheet) {
            BufferedImage sheet = MatchLayoutStore.loadPlayerSheet();
            if (sheet == null) {
                System.err.println("[PickleSmash] The saved player sprite sheet is missing or unreadable.");
                matchLayout.useCustomPlayerSheet = false;
            } else {
                try {
                    customPlayerAnimationSprites =
                            PickleSmashCityMap.extractPlayerAnimationSprites(sheet);
                } catch (IllegalArgumentException | IllegalStateException ex) {
                    System.err.println("[PickleSmash] Could not load the saved player sprite sheet: "
                            + ex.getMessage());
                    matchLayout.useCustomPlayerSheet = false;
                }
            }
        }
        this.opponentAnimationSprites = loadOpponentSprites(gameLevel, opponentIndex);
        baseOpponentAnimationSprites = opponentAnimationSprites;
        if (customOpponentAnimationSprites != null) {
            opponentAnimationSprites = customOpponentAnimationSprites;
        }
        setPreferredSize(new Dimension(1280, 720));
        setBackground(c("#09101d"));
        setFocusable(true);
        addKeyListener(this);
        addMouseListener(this);

        if (matchLayout.useCustomBackground) {
            customMatchBackground = MatchLayoutStore.loadBackground();
            if (customMatchBackground == null) {
                System.err.println("[PickleSmash] The saved match background is missing or unreadable.");
                matchLayout.useCustomBackground = false;
            }
        }
        player.side = "YOU"; player.x = -23.5; player.y = 4.5;
        opponent.side = "OPP"; opponent.x = 23.5; opponent.y = -4.5;
        player.x = -Math.abs(matchLayout.playerX);
        opponent.x = Math.abs(matchLayout.opponentX);
        playerVisualScale = matchLayout.playerScale;
        opponentVisualScale = matchLayout.opponentScale;
        if (!matchLayout.assets.isEmpty()) {
            matchAssetRegistry = new MapAssetRegistry();
        }
        opponent.aiTargetX = 20;
        updateOpponentDifficulty();

        resetMatch();
        if (embedded) closeModal();
        else openModal(Mode.MENU);

        if (!embedded) {
            final long[] last = {System.nanoTime()};
            new javax.swing.Timer(16, e -> {
                long now = System.nanoTime();
                double dt = Math.min(0.05, (now - last[0]) / 1e9);
                last[0] = now;
                update(dt);
                repaint();
            }).start();
        }
    }

    void setOpponentIndex(int opponentIndex, boolean cityLevel) {
        setOpponentIndex(opponentIndex, cityLevel, false);
    }

    void setOpponentIndex(int opponentIndex, boolean cityLevel, boolean provincialLevel) {
        GameLevel level = provincialLevel ? GameLevel.PROVINCIAL
                : cityLevel ? GameLevel.CITY : GameLevel.BARANGAY;
        setOpponentIndex(opponentIndex, level);
    }

    void setOpponentIndex(int opponentIndex, GameLevel level) {
        if (opponentIndex < 1 || opponentIndex > 3) {
            throw new IllegalArgumentException("The opponent index must be between 1 and 3.");
        }
        this.gameLevel = java.util.Objects.requireNonNull(level, "level");
        OpponentAnimationSprites baseSprites = loadOpponentSprites(level, opponentIndex);
        baseOpponentAnimationSprites = baseSprites;
        opponentAnimationSprites = customOpponentAnimationSprites == null
                ? baseSprites : customOpponentAnimationSprites;
        this.opponentIndex = opponentIndex;
        updateOpponentDifficulty();
        repaint();
    }

    void setPlayerDisplayName(String playerDisplayName) {
        if (playerDisplayName == null || playerDisplayName.trim().isEmpty()) {
            throw new IllegalArgumentException("The player display name cannot be empty.");
        }
        this.playerDisplayName = playerDisplayName.trim();
    }

    private String getDisplayNameForSide(String side) {
        if ("YOU".equals(side)) {
            return playerDisplayName;
        }
        int displayedOpponentIndex = Math.max(1, Math.min(
                opponentIndex, gameLevel.getOpponentCount()));
        return gameLevel.getOpponent(displayedOpponentIndex).getName();
    }

    private String getScoreText(String prefix) {
        return prefix + getDisplayNameForSide("YOU") + " " + scoreYou
                + " - " + scoreOpp + " " + getDisplayNameForSide("OPP");
    }

    private void updateOpponentDifficulty() {
        difficultyTier = gameLevel.ordinal() * 3 + Math.max(0, opponentIndex - 1);
        difficulty = switch (gameLevel) {
            case TRAINING -> opponentIndex <= 1 ? Difficulty.CASUAL
                    : opponentIndex == 2 ? Difficulty.BARANGAY : Difficulty.PRO;
            case BARANGAY, CITY, PROVINCIAL -> Difficulty.PRO;
        };
    }

    void setPlayerAnimationSprites(BufferedImage[][][] sprites) {
        if (sprites == null) {
            throw new IllegalArgumentException("Player animation sprites cannot be null.");
        }
        basePlayerAnimationSprites = sprites;
        playerAnimationSprites = customPlayerAnimationSprites == null
                ? sprites : customPlayerAnimationSprites;
    }

    void setPlayerServeAnimationFrames(BufferedImage[] frames) {
        if (frames == null || frames.length == 0) {
            throw new IllegalArgumentException("Player serve animation frames are required.");
        }
        playerServeAnimationFrames = frames;
    }

    void setPlayerShotAnimationFrames(BufferedImage[] hitFrames, BufferedImage[] smashFrames) {
        setPlayerShotAnimationFrames(hitFrames, smashFrames, false);
    }

    void setPlayerShotAnimationFrames(
            BufferedImage[] hitFrames, BufferedImage[] smashFrames, boolean fitDuration) {
        if (hitFrames == null || hitFrames.length == 0
                || smashFrames == null || smashFrames.length == 0) {
            throw new IllegalArgumentException("Player hit and smash animation frames are required.");
        }
        playerHitAnimationFrames = hitFrames;
        playerSmashAnimationFrames = smashFrames;
        playerShotAnimationFitsDuration = fitDuration;
    }

    private static OpponentAnimationSprites loadBarangayOpponent(int opponentIndex) {
        if (opponentIndex == 0) {
            return GameplayOpponentSprites.load();
        } else if (opponentIndex == 1) {
            return BarangayOpponentSprites
                    .loadBlueChibi(BlueChibiOpponentSprites.load());
        } else if (opponentIndex == 2) {
            return BarangayOpponentSprites
                    .load("levels/barangay/pink_pickleball_character");
        } else if (opponentIndex == 3) {
            return BarangayOpponentSprites
                    .load("levels/barangay/chibi_paddle_game_animation");
        }
        return null;
    }

    private static OpponentAnimationSprites loadOpponentSprites(GameLevel level, int opponentIndex) {
        return switch (level) {
            case TRAINING -> switch (opponentIndex) {
                case 0 -> GameplayOpponentSprites.load();
                case 1 -> GameplayOpponentSprites.load();
                case 2 -> BarangayOpponentSprites.load("levels/barangay/pink_pickleball_character");
                case 3 -> BarangayOpponentSprites
                        .load("levels/barangay/chibi_paddle_game_animation");
                default -> throw new IllegalArgumentException("Invalid training opponent index.");
            };
            case BARANGAY -> loadBarangayOpponent(opponentIndex);
            case CITY -> CityOpponentSprites.load(opponentIndex);
            case PROVINCIAL -> BarangayOpponentSprites.loadProvincial(opponentIndex);
        };
    }

    void setMatchScore(int you, int opponent) {
        scoreYou = Math.max(0, you);
        scoreOpp = Math.max(0, opponent);
        repaint();
    }

    boolean didPlayerWin() {
        return youWon;
    }

    int getPlayerScore() {
        return scoreYou;
    }

    int getOpponentScore() {
        return scoreOpp;
    }

    void clearPressedKeys() {
        keys.clear();
    }

    void forcePlayerWin() {
        if (mode == Mode.GAMEOVER) return;

        scoreYou = Math.max(11, scoreOpp + 2);
        mode = Mode.GAMEOVER;
        modalVisible = false;
        gameOverTimer = 0.9;
        ball.active = false;
        youWon = true;
        sfx.winMatch();
        startVictoryCelebration();
        if (matchFinishedAction != null) matchFinishedAction.run();
        bannerText = "CHAMPION! YOU WIN!";
        statusText = "ADMIN COMMAND: MATCH WON";
        ruleHintText = "YOU WON THE MATCH.";
        repaint();
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame f = new JFrame("PICKLE SMASH - Barangay Court Edition");
            f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            PickleSmash game = new PickleSmash();
            f.setContentPane(game);
            f.pack();
            f.setLocationRelativeTo(null);
            f.setVisible(true);
            game.requestFocusInWindow();
        });
    }

    // ======================================================================
    // 4. COURT PROJECTION
    // ======================================================================
    P courtToScreen(double x, double y, double z) {
        double t = (y + HALF_WID) / (2 * HALF_WID);
        P p = new P();
        p.syGround = P_TOP_Y + t * (P_BOT_Y - P_TOP_Y);
        double halfW = P_TOP_HALF_W + t * (P_BOT_HALF_W - P_TOP_HALF_W);
        p.sx = P_CENTER_X + (x / HALF_LEN) * halfW;
        p.scale = 0.78 + t * 0.28;
        p.sy = p.syGround - z * P_HEIGHT_SCALE * p.scale;
        return p;
    }
    P courtToScreen(double x, double y) { return courtToScreen(x, y, 0); }

    // ======================================================================
    // 5. RULES HELPERS
    // ======================================================================
    String getServiceCourtSide(String who) {
        int score = who.equals("YOU") ? scoreYou : scoreOpp;
        return score % 2 == 0 ? "RIGHT" : "LEFT";
    }

    boolean checkKitchenViolation(Actor p) {
        return p.side.equals("YOU") ? p.x >= -KITCHEN - 0.15 : p.x <= KITCHEN + 0.15;
    }

    void addCallout(String text, double x, double y, double z, String color) {
        callouts.add(new Callout(text, x, y, z, c(color)));
    }

    void prepareServe() {
        phase = Phase.SERVE_WAIT;
        playerServeAnimationActive = false;
        playerServeAnimationTime = 0;
        shotCount = 0; bouncesOnSide = 0; lastHitBy = null;
        opponentServeBounceDelay = 0;
        opponentMissesCurrentShot = false;
        opponentMissAnnounced = false;
        ball.active = false; ball.trail.clear(); ball.isSmash = false;

        String side = getServiceCourtSide(server);
        expectedServeSide = side;

        if (server.equals("YOU")) {
            player.x = -Math.abs(matchLayout.playerX);
            player.y = side.equals("RIGHT")
                    ? Math.abs(matchLayout.playerY) : -Math.abs(matchLayout.playerY);
            opponent.x = Math.abs(matchLayout.opponentX);
            opponent.y = side.equals("RIGHT")
                    ? -Math.abs(matchLayout.opponentY) : Math.abs(matchLayout.opponentY);
            opponent.aiTargetX = opponent.x; opponent.aiTargetY = opponent.y;
            ball.x = player.x + 0.8; ball.y = player.y; ball.z = 2.1;
            bannerText = "WAITING FOR SERVE";
            statusText = "WAITING FOR SERVE";
            ruleHintText = "YOUR SERVE (" + side + " / " + (scoreYou % 2 == 0 ? "EVEN" : "ODD") + "): HIT CROSS-COURT";
        } else {
            opponent.x = Math.abs(matchLayout.opponentX);
            opponent.y = side.equals("RIGHT")
                    ? -Math.abs(matchLayout.opponentY) : Math.abs(matchLayout.opponentY);
            opponent.aiTargetX = opponent.x; opponent.aiTargetY = opponent.y;
            opponent.aiServeTimer = 1.15;
            player.x = -Math.abs(matchLayout.playerX);
            player.y = side.equals("RIGHT")
                    ? Math.abs(matchLayout.playerY) : -Math.abs(matchLayout.playerY);
            ball.x = opponent.x - 0.8; ball.y = opponent.y; ball.z = 2.1;
            bannerText = "OPPONENT SERVING";
            statusText = "PREPARE TO RETURN (LET IT BOUNCE!)";
            ruleHintText = "TWO-BOUNCE RULE: LET SERVE BOUNCE BEFORE RETURNING!";
        }
    }

    void endRally(String rallyWinner, String reason) {
        if (phase == Phase.POINT_PAUSE) return;
        phase = Phase.POINT_PAUSE;
        phaseTimer = 1.9;
        ball.active = false;

        if ("YOU".equals(rallyWinner)) {
            scoreYou++;
            crowdCheerTimer = 1.8;
            bannerText = "POINT YOU! (" + reason + ")";
        } else {
            scoreOpp++;
            bannerText = "POINT OPP! (" + reason + ")";
        }
        server = rallyWinner;
        sfx.pointWon();
        statusText = "POINT TO " + rallyWinner + ". " + reason;
        ruleHintText = rallyWinner + " SCORES 1 POINT AND SERVES NEXT.";

        if ((scoreYou >= 11 || scoreOpp >= 11) && Math.abs(scoreYou - scoreOpp) >= 2) {
            mode = Mode.GAMEOVER;
            modalVisible = false;
            gameOverTimer = 0.9;
            youWon = scoreYou > scoreOpp;
            if (youWon) {
                sfx.winMatch();
                startVictoryCelebration();
            } else {
                sfx.loseMatch();
            }
            if (matchFinishedAction != null) matchFinishedAction.run();
            bannerText = youWon ? "CHAMPION! YOU WIN!" : "MATCH OVER - OPP WINS";
        }
    }

    void startVictoryCelebration() {
        victoryConfetti.clear();
        victoryCelebrationTimer = 8.0;
        Color[] colors = {
                c("#facc15"), c("#38bdf8"), c("#4ade80"), c("#fb7185"), c("#f8fafc")
        };
        for (int i = 0; i < 48; i++) {
            victoryConfetti.add(new VictoryConfetti(
                    rng.nextDouble() * VW,
                    rng.nextDouble() * VH,
                    70 + rng.nextDouble() * 150,
                    18 + rng.nextDouble() * 48,
                    rng.nextDouble() * Math.PI * 2,
                    4 + rng.nextInt(5),
                    colors[rng.nextInt(colors.length)]));
        }
    }

    // ======================================================================
    // 6. SERVING & SWINGING
    // ======================================================================
    boolean isBallInPlayerHitZone() {
        if (!ball.active || ball.x > 2.2) return false;
        double dx = Math.abs(ball.x - player.x), dy = Math.abs(ball.y - player.y);
        return dx <= 5.4 && dy <= 4.2 && ball.z <= 7.2;
    }

    static boolean hasBallBouncedOnCurrentSide(int bouncesOnSide) {
        return bouncesOnSide > 0;
    }

    boolean kUp() { return keys.contains(KeyEvent.VK_UP) || keys.contains(KeyEvent.VK_W); }
    boolean kDown() { return keys.contains(KeyEvent.VK_DOWN) || keys.contains(KeyEvent.VK_S); }
    boolean kLeft() { return keys.contains(KeyEvent.VK_LEFT) || keys.contains(KeyEvent.VK_A); }
    boolean kRight() { return keys.contains(KeyEvent.VK_RIGHT) || keys.contains(KeyEvent.VK_D); }

    void triggerPlayerSwing(boolean smash) {
        if (phase == Phase.POINT_PAUSE || mode != Mode.PLAYING || playerServeAnimationActive) return;

        player.swingTimer = 0.30;
        player.smashSwing = smash;
        if (phase != Phase.SERVE_WAIT || !server.equals("YOU")) {
            playerShotAnimationTime = 0;
            playerShotAnimationDuration = smash ? 0.9 : 0.42;
            playerShotAnimationSmash = smash;
        }

        // A) Player serving
        if (phase == Phase.SERVE_WAIT && server.equals("YOU")) {
            String side = getServiceCourtSide("YOU");
            if (player.x > -21.4) player.x = -22.8;
            if (side.equals("RIGHT") && player.y < 0.2) player.y = 4.6;
            else if (side.equals("LEFT") && player.y > -0.2) player.y = -4.6;
            playerServeAnimationTime = 0;
            playerServeAnimationActive = true;
            return;
        }

        // B) Rally / return
        if (phase == Phase.SERVE_IN_FLIGHT || phase == Phase.RALLY) {
            if (ball.x > 2.2) return;
            double dx = ball.x - player.x, dy = ball.y - player.y;
            double dist = Math.hypot(dx, dy);

            if (isBallInPlayerHitZone() || dist <= 5.6) {
                // Two-Bounce rule
                if (shotCount <= 2 && bouncesOnSide == 0) {
                    addCallout("FAULT! TWO-BOUNCE RULE!", player.x, player.y, 4.0, "#f87171");
                    sfx.fault();
                    endRally("OPP", "TWO-BOUNCE VIOLATION");
                    return;
                }

                double lunge = 0.42;
                double targetX = player.x + dx * lunge, targetY = player.y + dy * lunge;
                boolean startedOutside = !checkKitchenViolation(player);
                if (bouncesOnSide == 0 && startedOutside && targetX >= -KITCHEN - 0.15) {
                    player.x = -KITCHEN - 0.35;
                } else {
                    player.x = Math.max(-25.0, Math.min(-0.9, targetX));
                }
                player.y = Math.max(-11.0, Math.min(11.0, targetY));
                player.inKitchen = checkKitchenViolation(player);

                // Kitchen volley rule
                if (bouncesOnSide == 0 && checkKitchenViolation(player)) {
                    addCallout("KITCHEN VOLLEY FAULT!", player.x, player.y, 4.0, "#f87171");
                    sfx.fault();
                    endRally("OPP", "KITCHEN VOLLEY FAULT");
                    return;
                }
                hitBallFromPlayer(smash);
            }
        }
    }

    void executeServe(String who) {
        phase = Phase.SERVE_IN_FLIGHT;
        shotCount = 1; bouncesOnSide = 0; lastHitBy = who;
        opponentServeBounceDelay = 0;
        if ("YOU".equals(who)) {
            prepareOpponentReturn();
        } else {
            opponentMissesCurrentShot = false;
            opponentMissAnnounced = false;
        }
        ball.active = true; ball.isSmash = false; ball.trail.clear();

        String side = getServiceCourtSide(who);
        sfx.paddleContact();

        if (who.equals("YOU")) {
            ball.x = player.x + 0.9; ball.y = player.y; ball.z = 2.1;
            double aimAdjustY = (kUp() ? -1.4 : 0) + (kDown() ? 1.4 : 0);
            double targetX = 14.8 + (kRight() ? 2.8 : 0);
            double rawY = (side.equals("RIGHT") ? -5.2 : 5.2) + aimAdjustY;
            double targetY = side.equals("RIGHT")
                    ? Math.max(-8.2, Math.min(-1.8, rawY))
                    : Math.max(1.8, Math.min(8.2, rawY));
            launchBallToTarget(targetX, targetY, 21.5, false);
            bannerText = "SERVE IN PLAY";
            statusText = "BOUNCES: 0 - MUST BOUNCE ON OPP SIDE";
            ruleHintText = "TWO-BOUNCE RULE: RECEIVER MUST LET SERVE BOUNCE";
        } else {
            ball.x = opponent.x - 0.9; ball.y = opponent.y; ball.z = 2.1;
            double serveVariance = Math.max(0.35, 2.2 - difficultyTier * 0.12);
            double targetY = (side.equals("RIGHT") ? 5.0 : -5.0)
                    + (rng.nextDouble() - 0.5) * serveVariance;
            launchBallToTarget(-15.5, targetY, 21.5, false);
            bannerText = "SERVE IN PLAY";
            statusText = "LET SERVE BOUNCE BEFORE HITTING!";
            ruleHintText = "TWO-BOUNCE RULE: DO NOT VOLLEY THE SERVE!";
        }
    }

    void hitBallFromPlayer(boolean requestedSmash) {
        shotCount++;
        phase = Phase.RALLY;
        bouncesOnSide = 0;
        lastHitBy = "YOU";
        prepareOpponentReturn();

        boolean canSmash = requestedSmash && ball.z >= 2.1;
        ball.isSmash = canSmash;
        sfx.paddleContact();

        double aimY = 0;
        if (kUp()) aimY -= 6.2;
        if (kDown()) aimY += 6.2;
        if (aimY == 0) aimY = (opponent.y > 0 ? -4.8 : 4.8) + (rng.nextDouble() - 0.5) * 2.0;
        aimY = Math.max(-8.2, Math.min(8.2, aimY));

        double targetX = 16.0;
        if (kRight()) targetX = 19.4;
        else if (kLeft()) targetX = 9.4;

        if (canSmash) {
            targetX = 14.5 + rng.nextDouble() * 3.8;
            if (ball.z < 3.4) ball.z = 3.4;
            launchBallToTarget(targetX, aimY, 29.5, true);
            addCallout("PICKLE SMASH!", ball.x, ball.y, ball.z + 1.2, "#facc15");
        } else if (targetX <= 10.5) {
            launchBallToTarget(targetX, aimY, 16.5, false);
            addCallout("DINK!", ball.x, ball.y, ball.z + 1.0, "#38bdf8");
        } else {
            launchBallToTarget(targetX, aimY, 22.0, false);
        }
        updateRallyBanner();
    }

    void hitBallFromOpponent(boolean smash) {
        shotCount++;
        phase = Phase.RALLY;
        bouncesOnSide = 0;
        lastHitBy = "OPP";
        opponent.swingTimer = 0.24;
        opponent.smashSwing = smash;

        boolean canSmash = smash && ball.z >= 3.2;
        ball.isSmash = canSmash;
        sfx.paddleContact();

        double targetY;
        double errorMargin = difficulty.errorMargin / (1.0 + difficultyTier * 0.12);
        if (gameLevel == GameLevel.TRAINING && opponentIndex == 1) {
            targetY = player.y + (rng.nextDouble() - 0.5) * errorMargin;
        } else {
            targetY = (player.y > 0 ? -5.8 : 5.8)
                    + (rng.nextDouble() - 0.5) * errorMargin;
        }
        double clampedY = Math.max(-8.6, Math.min(8.6, targetY));

        if (canSmash) {
            launchBallToTarget(-14.5, clampedY, 29.5, true);
            addCallout("OPP SMASH!", ball.x, ball.y, ball.z + 1.2, "#f87171");
        } else if (opponent.x <= 10.5 && rng.nextDouble() < 0.45) {
            launchBallToTarget(-9.5, clampedY, 16.5, false);
        } else {
            launchBallToTarget(-17.5, clampedY, 22.0, false);
        }
        updateRallyBanner();
    }

    void prepareOpponentReturn() {
        double missChance = Math.max(0.0, difficulty.missChance - difficultyTier * 0.012);
        opponentMissesCurrentShot = rng.nextDouble() < missChance;
        opponentMissAnnounced = false;
    }

    void updateRallyBanner() {
        if (shotCount == 2) {
            bannerText = "RETURN IN PLAY";
            ruleHintText = "TWO-BOUNCE RULE: SERVER MUST LET RETURN BOUNCE!";
        } else {
            bannerText = "RALLY IN PROGRESS";
            ruleHintText = "OPEN PLAY: VOLLEYS ALLOWED OUTSIDE THE KITCHEN!";
        }
    }

    /** Ballistic launch so the ball clears the net and lands at (tx, ty). */
    void launchBallToTarget(double tx, double ty, double horizSpeed, boolean smashShot) {
        double safeTx = Math.max(-20.2, Math.min(20.2, tx));
        double safeTy = Math.max(-8.5, Math.min(8.5, ty));
        double dx = safeTx - ball.x, dy = safeTy - ball.y;
        double dist = Math.hypot(dx, dy);
        double flightTime = Math.max(0.55, dist / horizSpeed);

        ball.vx = dx / flightTime;
        ball.vy = dy / flightTime;

        double g = 22.0;
        double vz = (0.5 * g * flightTime * flightTime - ball.z) / flightTime;

        if ((ball.x < 0 && safeTx > 0) || (ball.x > 0 && safeTx < 0)) {
            double tNet = Math.abs(ball.x / ball.vx);
            double zAtNet = ball.z + vz * tNet - 0.5 * g * tNet * tNet;
            double minClear = smashShot ? 3.22 : 3.55;
            if (zAtNet < minClear) {
                vz += (minClear - zAtNet) / tNet;
                double newFlight = (vz + Math.sqrt(vz * vz + 2 * g * Math.max(0, ball.z))) / g;
                if (newFlight > 0.45) {
                    ball.vx = dx / newFlight;
                    ball.vy = dy / newFlight;
                }
            }
        }
        ball.vz = vz;
    }

    // ======================================================================
    // 7. UPDATE LOOP
    // ======================================================================
    void update(double dt) {
        if (matchEditorActive) return;
        animTime += dt;
        if (playerShotAnimationTime < playerShotAnimationDuration) {
            playerShotAnimationTime = Math.min(
                    playerShotAnimationDuration, playerShotAnimationTime + dt);
        }
        if (victoryCelebrationTimer > 0) {
            victoryCelebrationTimer = Math.max(0, victoryCelebrationTimer - dt);
            for (VictoryConfetti piece : victoryConfetti) {
                piece.y += piece.speed * dt;
                piece.x += Math.sin(animTime * 2.5 + piece.phase) * piece.sway * dt;
                if (piece.y > VH + 12) {
                    piece.y = -12;
                    piece.x = rng.nextDouble() * VW;
                }
            }
            if (victoryCelebrationTimer == 0) victoryConfetti.clear();
        }
        if (crowdCheerTimer > 0) crowdCheerTimer -= dt;

        for (Iterator<Callout> it = callouts.iterator(); it.hasNext(); ) {
            Callout co = it.next();
            co.z += 1.4 * dt;
            co.life -= dt;
            if (co.life <= 0) it.remove();
        }

        if (mode == Mode.GAMEOVER && !modalVisible) {
            gameOverTimer -= dt;
            if (gameOverTimer <= 0) openModal(Mode.GAMEOVER);
        }
        if (mode != Mode.PLAYING) return;

        if (phase == Phase.POINT_PAUSE) {
            phaseTimer -= dt;
            if (phaseTimer <= 0) prepareServe();
            return;
        }

        if (playerServeAnimationActive) {
            playerServeAnimationTime += dt;
            if (playerServeAnimationTime >= getPlayerServeAnimationDuration()) {
                playerServeAnimationTime = getPlayerServeAnimationDuration();
                playerServeAnimationActive = false;
                executeServe("YOU");
            }
        }

        updatePlayer(dt);
        updateOpponentAI(dt);
        updateBallPhysics(dt);
    }

    void updatePlayer(double dt) {
        if (player.swingTimer > 0) player.swingTimer -= dt;

        double mx = 0, my = 0;
        if (!playerServeAnimationActive) {
            if (kUp()) my -= 1;
            if (kDown()) my += 1;
            if (kLeft()) mx -= 1;
            if (kRight()) mx += 1;
        }
        if (mx != 0 && my != 0) { mx *= 0.7071; my *= 0.7071; }

        boolean sprint = keys.contains(KeyEvent.VK_SHIFT);
        double spd = player.baseSpeed * (sprint ? player.sprintMult : 1.0);
        player.x += mx * spd * dt;
        player.y += my * spd * dt;
        player.x = Math.max(-25.2, Math.min(-0.8, player.x));
        player.y = Math.max(-11.4, Math.min(11.4, player.y));

        if (Math.abs(mx) > 0.01 || Math.abs(my) > 0.01) player.walkCycle += dt * (sprint ? 16 : 11);
        else player.walkCycle = 0;

        player.inKitchen = checkKitchenViolation(player);

        if (phase == Phase.SERVE_WAIT && server.equals("YOU")) {
            ball.x = player.x + 0.85;
            ball.y = player.y;
            ball.z = 2.1 + Math.sin(animTime * 5) * 0.08;
        }
    }

    void updateOpponentAI(double dt) {
        if (opponent.swingTimer > 0) opponent.swingTimer -= dt;
        opponentServeBounceDelay = Math.max(0, opponentServeBounceDelay - dt);
        Difficulty diff = difficulty;

        if (phase == Phase.SERVE_WAIT && server.equals("OPP")) {
            ball.x = opponent.x - 0.85;
            ball.y = opponent.y;
            ball.z = 2.1 + Math.sin(animTime * 5) * 0.08;
            opponent.aiServeTimer -= dt;
            if (opponent.aiServeTimer <= 0) executeServe("OPP");
            return;
        }

        if (ball.active && ball.vx > 0) {
            double targetX = Math.max(7.6, Math.min(22.5, ball.x + ball.vx * 0.22));
            double targetY = ball.y + ball.vy * 0.22;
            if (shotCount == 1 && bouncesOnSide == 0) opponent.aiTargetX = Math.max(16.5, targetX);
            else opponent.aiTargetX = Math.max(7.6, targetX);
            opponent.aiTargetY = Math.max(-9.5, Math.min(9.5, targetY));
        } else {
            opponent.aiTargetX = shotCount <= 2 ? 19.5 : 10.5;
            opponent.aiTargetY = player.y * 0.35;
        }

        double dx = opponent.aiTargetX - opponent.x, dy = opponent.aiTargetY - opponent.y;
        double dist = Math.hypot(dx, dy);
        if (dist > 0.25) {
            double challenge = 1.0 + difficultyTier * 0.07;
            double moveSpd = Math.min(
                    diff.speed * challenge, dist / Math.max(0.05, diff.reaction / challenge));
            opponent.x += (dx / dist) * moveSpd * dt;
            opponent.y += (dy / dist) * moveSpd * dt;
            opponent.walkCycle += dt * 12;
        } else {
            opponent.walkCycle = 0;
        }

        opponent.x = Math.max(0.8, Math.min(25.2, opponent.x));
        opponent.y = Math.max(-11.4, Math.min(11.4, opponent.y));
        opponent.inKitchen = checkKitchenViolation(opponent);

        if (ball.active && ball.x > 0.5 && "YOU".equals(lastHitBy)) {
            double bDist = Math.hypot(ball.x - opponent.x, ball.y - opponent.y);
            boolean mustBounceFirst = !hasBallBouncedOnCurrentSide(bouncesOnSide);
            boolean kitchenBlocked = bouncesOnSide == 0 && opponent.inKitchen;
            boolean canAttemptShot = !mustBounceFirst && !kitchenBlocked
                    && opponentServeBounceDelay <= 0
                    && ball.z <= 5.2 && ball.z >= 0.4;
            if (canAttemptShot && opponentMissesCurrentShot && !opponentMissAnnounced
                    && bDist <= diff.hitReach + 1.0) {
                addCallout("OPP MISSED!", opponent.x, opponent.y, 3.2, "#facc15");
                opponentMissAnnounced = true;
            } else if (canAttemptShot && !opponentMissesCurrentShot
                    && bDist <= diff.hitReach * (1.0 + difficultyTier * 0.035)) {
                double smashChance = Math.min(0.92, diff.smashChance + difficultyTier * 0.025);
                boolean trySmash = ball.z >= 3.4 && rng.nextDouble() < smashChance;
                hitBallFromOpponent(trySmash);
            }
        }
    }

    void updateBallPhysics(double dt) {
        if (!ball.active) return;

        double prevX = ball.x;
        double g = 22.0;
        double drag = Math.max(0, 1 - 0.16 * dt);
        ball.vx *= drag;
        ball.vy *= drag;

        ball.x += ball.vx * dt;
        ball.y += ball.vy * dt;
        ball.z += ball.vz * dt;
        ball.vz -= g * dt;

        ball.trail.add(new TrailPt(ball.x, ball.y, ball.z, ball.isSmash));
        if (ball.trail.size() > 10) ball.trail.removeFirst();

        // Net
        if ((prevX < 0 && ball.x >= 0) || (prevX > 0 && ball.x <= 0)) {
            if (ball.z < NET_H - 0.15) {
                sfx.netHit();
                addCallout("NET FAULT!", 0, ball.y, ball.z + 1.0, "#f87171");
                endRally("YOU".equals(lastHitBy) ? "OPP" : "YOU", "HIT INTO THE NET");
                return;
            }
        }

        // Ground bounce
        if (ball.z <= 0) {
            ball.z = 0;
            sfx.bounce();

            boolean bouncedOnLeft = ball.x < 0;
            boolean inX = Math.abs(ball.x) <= HALF_LEN + 0.25;
            boolean inY = Math.abs(ball.y) <= HALF_WID + 0.25;

            if (bouncesOnSide == 0) {
                if (!inX || !inY) {
                    addCallout("OUT!", ball.x, ball.y, 1.5, "#f87171");
                    endRally("YOU".equals(lastHitBy) ? "OPP" : "YOU", "BALL LANDED OUT");
                    return;
                }
                if (shotCount == 1) {
                    ServeResult r = validateServeBounce(ball.x, ball.y);
                    if (!r.valid) {
                        addCallout(r.callout, ball.x, ball.y, 1.8, "#f87171");
                        sfx.fault();
                        endRally(server.equals("YOU") ? "OPP" : "YOU", r.reason);
                        return;
                    } else {
                        addCallout("GOOD SERVE!", ball.x, ball.y, 1.5, "#4ade80");
                    }
                }
            }

            bouncesOnSide++;

            if (bouncesOnSide >= 2) {
                addCallout("DOUBLE BOUNCE!", ball.x, ball.y, 1.6, "#fde047");
                String rallyWinner = bouncedOnLeft ? "OPP" : "YOU";
                String reason = bouncedOnLeft ? "PLAYER MISSED SHOT" : "OPPONENT MISSED SHOT";
                endRally(rallyWinner, reason);
                return;
            }

            if (shotCount == 1 && "YOU".equals(lastHitBy)) {
                opponentServeBounceDelay = OPPONENT_SERVE_BOUNCE_DELAY;
            }
            ball.vz = Math.abs(ball.vz) * (ball.isSmash ? 0.66 : 0.72);
            ball.vx *= 0.80;
            ball.vy *= 0.80;
            ball.isSmash = false;
        }
    }

    ServeResult validateServeBounce(double bx, double by) {
        String side = getServiceCourtSide(server);
        if (server.equals("YOU")) {
            if (bx <= 0) return new ServeResult(false, "SHORT SERVE!", "SERVE DID NOT CROSS NET");
            if (bx <= KITCHEN + 0.15) return new ServeResult(false, "KITCHEN FAULT!", "SERVE LANDED IN KITCHEN");
            boolean ok = side.equals("RIGHT") ? by <= 0.25 : by >= -0.25;
            if (!ok) return new ServeResult(false, "WRONG BOX!", "SERVE MISSED CROSS-COURT BOX");
            return new ServeResult(true, null, null);
        } else {
            if (bx >= 0) return new ServeResult(false, "SHORT SERVE!", "SERVE DID NOT CROSS NET");
            if (bx >= -KITCHEN - 0.15) return new ServeResult(false, "KITCHEN FAULT!", "SERVE LANDED IN KITCHEN");
            boolean ok = side.equals("RIGHT") ? by >= -0.25 : by <= 0.25;
            if (!ok) return new ServeResult(false, "WRONG BOX!", "SERVE MISSED CROSS-COURT BOX");
            return new ServeResult(true, null, null);
        }
    }

    // ======================================================================
    // 8. MODAL / MATCH CONTROL
    // ======================================================================
    void openModal(Mode type) {
        mode = type;
        modalVisible = true;
        if (type == Mode.MENU) showRules = false;
        if (type == Mode.PAUSED) showPauseRules = false;
    }

    void closeModal() {
        modalVisible = false;
        mode = Mode.PLAYING;
        showPauseRules = false;
    }

    void resetMatch() {
        scoreYou = 0; scoreOpp = 0; server = "YOU";
        victoryCelebrationTimer = 0;
        playerShotAnimationTime = 0;
        playerShotAnimationDuration = 0;
        playerShotAnimationSmash = false;
        victoryConfetti.clear();
        prepareServe();
    }

    void startEmbeddedMatch() {
        resetMatch();
        mode = Mode.PLAYING;
        modalVisible = false;
    }

    void renderEmbedded(Graphics2D graphics, int width, int height) {
        setSize(Math.max(1, width), Math.max(1, height));
        paintComponent(graphics);
    }

    void startPressed() {
        if (mode == Mode.GAMEOVER && youWon && continueAction != null) {
            continueAction.run();
            return;
        }
        if (mode == Mode.MENU || mode == Mode.GAMEOVER) resetMatch();
        closeModal();
    }

    private void toggleMatchEditor() {
        if (matchEditorActive) {
            matchEditorActive = false;
            matchEditorDragging = false;
            keys.clear();
            repaint();
            return;
        }
        if (mode != Mode.PLAYING) return;
        ensureMatchAssetRegistry();
        matchEditorActive = true;
        matchEditorMessage = "F2 or Done to return to the match.";
        keys.clear();
        repaint();
    }

    private void handleMatchEditorKey(KeyEvent event) {
        int code = event.getKeyCode();
        if (event.isControlDown() && code == KeyEvent.VK_S) {
            saveMatchLayout();
        } else if (code == KeyEvent.VK_ESCAPE || code == KeyEvent.VK_F2) {
            toggleMatchEditor();
        } else if (code == KeyEvent.VK_A) {
            addMatchAsset();
        } else if (code == KeyEvent.VK_T) {
            matchEditorResizeMode = !matchEditorResizeMode;
            matchEditorMessage = matchEditorResizeMode
                    ? "Drag the selected asset's lower-right handle to resize."
                    : "Resize mode off.";
        } else if (code == KeyEvent.VK_R) {
            rotateSelectedMatchAsset();
        } else if (code == KeyEvent.VK_DELETE || code == KeyEvent.VK_BACK_SPACE) {
            removeSelectedMatchAsset();
        } else if (("PLAYER".equals(matchEditorSelection) || "OPPONENT".equals(matchEditorSelection))
                && (code == KeyEvent.VK_PLUS || code == KeyEvent.VK_ADD || code == KeyEvent.VK_EQUALS)) {
            changeSelectedCharacterScale(0.1);
        } else if (("PLAYER".equals(matchEditorSelection) || "OPPONENT".equals(matchEditorSelection))
                && (code == KeyEvent.VK_MINUS || code == KeyEvent.VK_SUBTRACT)) {
            changeSelectedCharacterScale(-0.1);
        }
        repaint();
    }

    private void changeSelectedCharacterScale(double amount) {
        if ("PLAYER".equals(matchEditorSelection)) {
            playerVisualScale = clampEditorValue(playerVisualScale + amount, 0.35, 3.0);
        } else if ("OPPONENT".equals(matchEditorSelection)) {
            opponentVisualScale = clampEditorValue(opponentVisualScale + amount, 0.35, 3.0);
        }
        matchEditorMessage = "Character size: "
                + String.format(java.util.Locale.ROOT, "%.1f", "PLAYER".equals(matchEditorSelection)
                        ? playerVisualScale : opponentVisualScale);
    }

    private void addMatchAsset() {
        ensureMatchAssetRegistry();
        Object selected = JOptionPane.showInputDialog(
                this,
                "Choose a court asset to place:",
                "Add Match Asset",
                JOptionPane.PLAIN_MESSAGE,
                null,
                matchAssetRegistry.getAssetPaths().keySet().toArray(),
                null);
        if (!(selected instanceof String)) return;
        String key = (String) selected;
        BufferedImage image = matchAssetRegistry.get(key);
        int height = image.getHeight() > 0 ? Math.min(180, Math.max(32, image.getHeight())) : 80;
        int width = Math.max(1, (int) Math.round(height * image.getWidth() / (double) image.getHeight()));
        int x = (int) Math.round(VW / 2.0 - width / 2.0);
        int y = (int) Math.round(VH / 2.0 - height / 2.0);
        matchLayout.assets.add(new MapLayoutStore.Entry(
                key, x, y, width, height, y + height, MapLayoutStore.isBlockingAsset(key)));
        selectedMatchAsset = matchLayout.assets.size() - 1;
        matchEditorSelection = key;
        matchEditorMessage = "Asset added. Drag it into place, then save.";
    }

    private void chooseMatchBackground() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Choose a full-match background image");
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(
                "Image files (PNG, JPG, GIF)", "png", "jpg", "jpeg", "gif"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;

        try {
            BufferedImage selectedImage = javax.imageio.ImageIO.read(chooser.getSelectedFile());
            if (selectedImage == null) {
                throw new java.io.IOException("The selected file is not a supported image.");
            }
            customMatchBackground = selectedImage;
            pendingMatchBackgroundImage = selectedImage;
            matchLayout.useCustomBackground = true;
            matchEditorMessage = "Background preview loaded. Save to apply it to future matches.";
        } catch (java.io.IOException ex) {
            matchEditorMessage = "Could not import background: " + ex.getMessage();
            System.err.println("[PickleSmash] " + matchEditorMessage);
        }
    }

    private void chooseMatchSpriteSheet(boolean playerSheet) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(playerSheet
                ? "Choose a player animation sheet"
                : "Choose an opponent animation sheet");
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(
                "Image files (PNG, JPG, GIF)", "png", "jpg", "jpeg", "gif"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;

        try {
            BufferedImage selectedImage = javax.imageio.ImageIO.read(chooser.getSelectedFile());
            if (selectedImage == null) {
                throw new java.io.IOException("The selected file is not a supported image.");
            }
            if (playerSheet) {
                BufferedImage[][][] frames =
                        PickleSmashCityMap.extractPlayerAnimationSprites(selectedImage);
                customPlayerAnimationSprites = frames;
                playerAnimationSprites = frames;
                pendingPlayerSheetImage = selectedImage;
                matchLayout.useCustomPlayerSheet = true;
                matchEditorMessage = "Player animation preview loaded. Save to keep it for future matches.";
            } else {
                GameplayOpponentSprites sprites = GameplayOpponentSprites.fromImage(selectedImage);
                customOpponentAnimationSprites = sprites;
                opponentAnimationSprites = sprites;
                pendingOpponentSheetImage = selectedImage;
                matchLayout.useCustomOpponentSheet = true;
                matchEditorMessage = "Opponent animation preview loaded. Save to keep it for future matches.";
            }
        } catch (java.io.IOException | IllegalArgumentException | IllegalStateException ex) {
            matchEditorMessage = "Could not load animation sheet: " + ex.getMessage();
            System.err.println("[PickleSmash] " + matchEditorMessage);
        }
    }

    private void writeMatchSpriteSheet(BufferedImage image, java.io.File file) throws java.io.IOException {
        java.io.File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new java.io.IOException("Could not create " + parent);
        }
        java.io.File temporary = java.io.File.createTempFile(file.getName(), ".tmp", parent);
        try {
            if (!javax.imageio.ImageIO.write(image, "png", temporary)) {
                throw new java.io.IOException("Could not save the selected image as PNG.");
            }
            try {
                java.nio.file.Files.move(temporary.toPath(), file.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException ex) {
                java.nio.file.Files.move(temporary.toPath(), file.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            java.nio.file.Files.deleteIfExists(temporary.toPath());
        }
    }

    private void saveMatchLayout() {
        matchLayout.playerX = -Math.abs(player.x);
        matchLayout.playerY = Math.abs(player.y);
        matchLayout.opponentX = Math.abs(opponent.x);
        matchLayout.opponentY = Math.abs(opponent.y);
        matchLayout.playerScale = playerVisualScale;
        matchLayout.opponentScale = opponentVisualScale;
        matchLayout.useCustomBackground = customMatchBackground != null;
        matchLayout.useCustomPlayerSheet = customPlayerAnimationSprites != null;
        matchLayout.useCustomOpponentSheet = customOpponentAnimationSprites != null;
        try {
            if (pendingMatchBackgroundImage != null) {
                writeMatchSpriteSheet(pendingMatchBackgroundImage, MatchLayoutStore.getBackgroundFile());
            }
            if (pendingPlayerSheetImage != null) {
                writeMatchSpriteSheet(pendingPlayerSheetImage, MatchLayoutStore.getPlayerSheetFile());
            }
            if (pendingOpponentSheetImage != null) {
                writeMatchSpriteSheet(pendingOpponentSheetImage, MatchLayoutStore.getOpponentSheetFile());
            }
            MatchLayoutStore.save(matchLayout);
            pendingMatchBackgroundImage = null;
            pendingPlayerSheetImage = null;
            pendingOpponentSheetImage = null;
            matchEditorMessage = "Saved match layout to " + MatchLayoutStore.getLayoutFile().getName();
        } catch (java.io.IOException ex) {
            matchEditorMessage = "Could not save match layout: " + ex.getMessage();
            System.err.println("[PickleSmash] " + matchEditorMessage);
        }
    }

    private void rotateSelectedMatchAsset() {
        if (selectedMatchAsset < 0 || selectedMatchAsset >= matchLayout.assets.size()) return;
        MapLayoutStore.Entry entry = matchLayout.assets.get(selectedMatchAsset);
        entry.rotationDegrees = (entry.rotationDegrees + 90) % 360;
        matchEditorMessage = "Rotated " + entry.assetKey + ".";
    }

    private void removeSelectedMatchAsset() {
        if (selectedMatchAsset < 0 || selectedMatchAsset >= matchLayout.assets.size()) return;
        MapLayoutStore.Entry removed = matchLayout.assets.remove(selectedMatchAsset);
        selectedMatchAsset = -1;
        matchEditorSelection = null;
        matchEditorMessage = "Removed " + removed.assetKey + ". Save to keep the change.";
    }

    private void handleMatchEditorMousePressed(Point2D point) {
        matchEditorDragging = false;
        matchEditorResizing = false;
        if (new Rectangle2D.Double(32, 54, 90, 34).contains(point)) {
            addMatchAsset();
            repaint();
            return;
        }
        if (new Rectangle2D.Double(128, 54, 90, 34).contains(point)) {
            matchEditorResizeMode = !matchEditorResizeMode;
            matchEditorMessage = matchEditorResizeMode
                    ? "Drag the selected asset's lower-right handle to resize."
                    : "Resize mode off.";
            repaint();
            return;
        }
        if (new Rectangle2D.Double(224, 54, 90, 34).contains(point)) {
            saveMatchLayout();
            repaint();
            return;
        }
        if (new Rectangle2D.Double(320, 54, 90, 34).contains(point)) {
            int choice = JOptionPane.showConfirmDialog(
                    this, "Reset the court assets, background, and character sizes?",
                    "Reset match layout", JOptionPane.YES_NO_OPTION);
            if (choice == JOptionPane.YES_OPTION) {
                matchLayout.assets.clear();
                matchLayout.playerX = -23.5;
                matchLayout.playerY = 4.5;
                matchLayout.opponentX = 23.5;
                matchLayout.opponentY = -4.5;
                matchLayout.playerScale = playerVisualScale = 1.0;
                matchLayout.opponentScale = opponentVisualScale = 1.0;
                matchLayout.useCustomBackground = false;
                matchLayout.useCustomPlayerSheet = false;
                matchLayout.useCustomOpponentSheet = false;
                customMatchBackground = null;
                pendingMatchBackgroundImage = null;
                customPlayerAnimationSprites = null;
                pendingPlayerSheetImage = null;
                playerAnimationSprites = basePlayerAnimationSprites;
                customOpponentAnimationSprites = null;
                pendingOpponentSheetImage = null;
                opponentAnimationSprites = baseOpponentAnimationSprites;
                selectedMatchAsset = -1;
                matchEditorSelection = null;
                prepareServe();
                matchEditorMessage = "Reset complete. Save to apply it to future matches.";
            }
            repaint();
            return;
        }
        if (new Rectangle2D.Double(416, 54, 90, 34).contains(point)) {
            chooseMatchBackground();
            repaint();
            return;
        }
        if (new Rectangle2D.Double(512, 54, 90, 34).contains(point)) {
            chooseMatchSpriteSheet(true);
            repaint();
            return;
        }
        if (new Rectangle2D.Double(608, 54, 90, 34).contains(point)) {
            chooseMatchSpriteSheet(false);
            repaint();
            return;
        }
        if (new Rectangle2D.Double(704, 54, 90, 34).contains(point)) {
            toggleMatchEditor();
            return;
        }

        selectedMatchAsset = -1;
        matchEditorSelection = null;
        if (getCharacterEditorBounds(player, true).contains(point)) {
            matchEditorSelection = "PLAYER";
            P position = courtToScreen(player.x, player.y, 0);
            matchEditorDragOffsetX = point.getX() - position.sx;
            matchEditorDragOffsetY = point.getY() - position.syGround;
            matchEditorDragging = true;
            repaint();
            return;
        }
        if (getCharacterEditorBounds(opponent, false).contains(point)) {
            matchEditorSelection = "OPPONENT";
            P position = courtToScreen(opponent.x, opponent.y, 0);
            matchEditorDragOffsetX = point.getX() - position.sx;
            matchEditorDragOffsetY = point.getY() - position.syGround;
            matchEditorDragging = true;
            repaint();
            return;
        }

        for (int i = matchLayout.assets.size() - 1; i >= 0; i--) {
            MapLayoutStore.Entry entry = matchLayout.assets.get(i);
            if (!new Rectangle2D.Double(entry.x, entry.y, entry.width, entry.height).contains(point)) {
                continue;
            }
            selectedMatchAsset = i;
            matchEditorSelection = entry.assetKey;
            boolean resizeHandle = new Rectangle2D.Double(
                    entry.x + entry.width - 12, entry.y + entry.height - 12, 24, 24).contains(point);
            if (matchEditorResizeMode && resizeHandle) {
                matchEditorDragging = true;
                matchEditorResizing = true;
            } else {
                matchEditorDragging = true;
                matchEditorDragOffsetX = point.getX() - entry.x;
                matchEditorDragOffsetY = point.getY() - entry.y;
            }
            repaint();
            return;
        }
        repaint();
    }

    void handleMouseDragged(int x, int y, int width, int height) {
        if (!matchEditorActive || !matchEditorDragging) return;
        setSize(Math.max(1, width), Math.max(1, height));
        Point2D point = toVirtual(new Point(x, y));
        if ("PLAYER".equals(matchEditorSelection) || "OPPONENT".equals(matchEditorSelection)) {
            Actor character = "PLAYER".equals(matchEditorSelection) ? player : opponent;
            double screenX = point.getX() - matchEditorDragOffsetX;
            double screenY = point.getY() - matchEditorDragOffsetY;
            double courtY = clampEditorValue(
                    (screenY - P_TOP_Y) / (P_BOT_Y - P_TOP_Y) * (2 * HALF_WID) - HALF_WID,
                    -HALF_WID, HALF_WID);
            double t = (courtY + HALF_WID) / (2 * HALF_WID);
            double halfWidth = P_TOP_HALF_W + t * (P_BOT_HALF_W - P_TOP_HALF_W);
            double courtX = clampEditorValue(
                    (screenX - P_CENTER_X) * HALF_LEN / halfWidth,
                    "PLAYER".equals(matchEditorSelection) ? -25.2 : 0.8,
                    "PLAYER".equals(matchEditorSelection) ? -0.8 : 25.2);
            character.x = courtX;
            character.y = courtY;
            if (!"PLAYER".equals(matchEditorSelection)) {
                character.aiTargetX = courtX;
                character.aiTargetY = courtY;
            }
        } else if (selectedMatchAsset >= 0 && selectedMatchAsset < matchLayout.assets.size()) {
            MapLayoutStore.Entry entry = matchLayout.assets.get(selectedMatchAsset);
            if (matchEditorResizing) {
                int nextWidth = Math.max(8, Math.min(600,
                        (int) Math.round(point.getX() - entry.x)));
                BufferedImage image = matchAssetRegistry.get(entry.assetKey);
                double ratio = image.getHeight() / (double) Math.max(1, image.getWidth());
                entry.width = nextWidth;
                entry.height = Math.max(8, (int) Math.round(nextWidth * ratio));
                entry.sortY = entry.y + entry.height;
            } else {
                entry.x = (int) Math.round(point.getX() - matchEditorDragOffsetX);
                entry.y = (int) Math.round(point.getY() - matchEditorDragOffsetY);
                entry.sortY = entry.y + entry.height;
            }
        }
        repaint();
    }

    private static double clampEditorValue(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    void handleMouseReleased() {
        matchEditorDragging = false;
        matchEditorResizing = false;
    }

    // ======================================================================
    // 9. INPUT
    // ======================================================================
    @Override public void keyPressed(KeyEvent e) {
        int k = e.getKeyCode();
        keys.add(k);

        if (k == KeyEvent.VK_F2) {
            toggleMatchEditor();
            return;
        }
        if (matchEditorActive) {
            handleMatchEditorKey(e);
            return;
        }
        if (k == KeyEvent.VK_ESCAPE) {
            if (mode == Mode.PLAYING) openModal(Mode.PAUSED);
            else if (mode == Mode.PAUSED && showPauseRules) showPauseRules = false;
            else if (mode == Mode.PAUSED) closeModal();
            return;
        }
        if (mode == Mode.PLAYING) {
            if (k == KeyEvent.VK_SPACE || k == KeyEvent.VK_J) triggerPlayerSwing(false);
            else if (k == KeyEvent.VK_E || k == KeyEvent.VK_K || k == KeyEvent.VK_ENTER) triggerPlayerSwing(true);
        } else if (modalVisible) {
            if (k == KeyEvent.VK_ENTER || k == KeyEvent.VK_SPACE) { sfx.tone(440, "square", 0.05, 0.1); startPressed(); }
            else if (k == KeyEvent.VK_1) difficulty = Difficulty.CASUAL;
            else if (k == KeyEvent.VK_2) difficulty = Difficulty.BARANGAY;
            else if (k == KeyEvent.VK_3) difficulty = Difficulty.PRO;
            else if (k == KeyEvent.VK_R) {
                if (mode == Mode.PAUSED) showPauseRules = !showPauseRules;
                else showRules = !showRules;
            }
            else if (k == KeyEvent.VK_M) sfx.enabled = !sfx.enabled;
        }
    }
    @Override public void keyReleased(KeyEvent e) { keys.remove(e.getKeyCode()); }
    @Override public void keyTyped(KeyEvent e) { }

    // Letterbox transform helpers
    double viewScale() { return Math.min(getWidth() / (double) VW, getHeight() / (double) VH); }
    Point2D toVirtual(Point p) {
        double s = viewScale();
        double ox = (getWidth() - VW * s) / 2, oy = (getHeight() - VH * s) / 2;
        return new Point2D.Double((p.x - ox) / s, (p.y - oy) / s);
    }

    // Menu layout rectangles (filled by layoutMenu)
    final Rectangle2D.Double[] diffBtns = {new Rectangle2D.Double(), new Rectangle2D.Double(), new Rectangle2D.Double()};
    final Rectangle2D.Double btnPlay = new Rectangle2D.Double(), btnHome = new Rectangle2D.Double(),
            btnRestart = new Rectangle2D.Double(),
            btnRules = new Rectangle2D.Double(), btnSound = new Rectangle2D.Double(), panel = new Rectangle2D.Double();
    final Rectangle2D.Double hudMenu = new Rectangle2D.Double(1158, 12, 108, 52),
            hudHit = new Rectangle2D.Double(210 + 430, 720 - 10 - 52, 215, 52),
            hudSmash = new Rectangle2D.Double(210 + 645, 720 - 10 - 52, 215, 52);
    final Rectangle2D.Double pausePanel = new Rectangle2D.Double(),
            pauseResume = new Rectangle2D.Double(),
            pauseRestart = new Rectangle2D.Double(),
            pauseRules = new Rectangle2D.Double(),
            pauseSound = new Rectangle2D.Double(),
            pauseExit = new Rectangle2D.Double(),
            pauseRulesBack = new Rectangle2D.Double();

    void layoutMenu() {
        if (mode == Mode.GAMEOVER) {
            double width = 640, height = 250;
            double x = (VW - width) / 2, y = (VH - height) / 2;
            panel.setRect(x, y, width, height);
            for (Rectangle2D.Double button : diffBtns) button.setRect(0, 0, 0, 0);
            double buttonWidth = 190, gap = 20, buttonsWidth = buttonWidth * 2 + gap;
            double buttonsX = x + (width - buttonsWidth) / 2;
            btnHome.setRect(buttonsX, y + 164, buttonWidth, 44);
            btnPlay.setRect(buttonsX + buttonWidth + gap, y + 164, buttonWidth, 44);
            btnRestart.setRect(0, 0, 0, 0);
            btnRules.setRect(0, 0, 0, 0);
            btnSound.setRect(0, 0, 0, 0);
            return;
        }

        btnHome.setRect(0, 0, 0, 0);
        double pw = 820, ph = showRules ? 650 : 270;
        double px = (VW - pw) / 2, py = showRules ? 35 : (VH - ph) / 2;
        panel.setRect(px, py, pw, ph);

        double dw = 210, gap = 14, total = 3 * dw + 2 * gap, dx = px + (pw - total) / 2, dy = py + 135;
        for (int i = 0; i < 3; i++) diffBtns[i].setRect(dx + i * (dw + gap), dy, dw, 40);

        boolean paused = mode == Mode.PAUSED;
        double[] w = {170, paused ? 190 : 0, 270, 150};
        double sum = 0; int cnt = 0;
        for (double v : w) if (v > 0) { sum += v; cnt++; }
        sum += (cnt - 1) * 12;
        double x = px + (pw - sum) / 2, y = py + 190;
        btnPlay.setRect(x, y, w[0], 40); x += w[0] + 12;
        if (paused) { btnRestart.setRect(x, y, w[1], 40); x += w[1] + 12; } else btnRestart.setRect(0, 0, 0, 0);
        btnRules.setRect(x, y, w[2], 40); x += w[2] + 12;
        btnSound.setRect(x, y, w[3], 40);
    }

    void layoutPauseMenu() {
        if (showPauseRules) {
            pausePanel.setRect(240, 60, 800, 600);
            pauseRulesBack.setRect(490, 570, 300, 48);
            return;
        }

        pausePanel.setRect(340, 125, 600, 470);
        double x = 420, width = 440, height = 48;
        pauseResume.setRect(x, 255, width, height);
        pauseRestart.setRect(x, 313, width, height);
        pauseRules.setRect(x, 371, width, height);
        pauseSound.setRect(x, 429, width, height);
        pauseExit.setRect(x, 487, width, height);
    }

    @Override public void mousePressed(MouseEvent e) {
        handleMousePressed(e.getX(), e.getY(), e.getButton(), getWidth(), getHeight());
    }

    void handleMousePressed(int x, int y, int button, int width, int height) {
        setSize(Math.max(1, width), Math.max(1, height));
        requestFocusInWindow();
        Point2D v = toVirtual(new Point(x, y));
        if (matchEditorActive) {
            handleMatchEditorMousePressed(v);
            return;
        }
        if (mode == Mode.PLAYING) {
            if (hudMenu.contains(v)) { openModal(Mode.PAUSED); return; }
            if (hudHit.contains(v)) { triggerPlayerSwing(false); return; }
            if (hudSmash.contains(v)) { triggerPlayerSwing(true); return; }
            if (button == MouseEvent.BUTTON1) triggerPlayerSwing(false);
            else if (button == MouseEvent.BUTTON3) triggerPlayerSwing(true);
        } else if (modalVisible) {
            if (mode == Mode.PAUSED) {
                layoutPauseMenu();
                if (showPauseRules) {
                    if (pauseRulesBack.contains(v)) showPauseRules = false;
                    return;
                }
                if (pauseResume.contains(v)) closeModal();
                else if (pauseRestart.contains(v)) { resetMatch(); closeModal(); }
                else if (pauseRules.contains(v)) showPauseRules = true;
                else if (pauseSound.contains(v)) sfx.enabled = !sfx.enabled;
                else if (pauseExit.contains(v)) {
                    if (exitAction != null) exitAction.run();
                    else openModal(Mode.MENU);
                }
                return;
            }
            if (mode == Mode.GAMEOVER) {
                layoutMenu();
                if (btnHome.contains(v)) {
                    if (exitAction != null) exitAction.run();
                    else openModal(Mode.MENU);
                } else if (btnPlay.contains(v)) {
                    startPressed();
                }
                return;
            }
            layoutMenu();
            for (int i = 0; i < 3; i++) if (diffBtns[i].contains(v)) difficulty = Difficulty.values()[i];
            if (btnPlay.contains(v)) startPressed();
            else if (btnRules.contains(v)) showRules = !showRules;
            else if (btnSound.contains(v)) sfx.enabled = !sfx.enabled;
        }
    }

    int handleMouseMoved(int x, int y) {
        return buttonAt(x, y);
    }

    int buttonAt(int x, int y) {
        Point2D point = toVirtual(new Point(x, y));
        if (matchEditorActive) {
            return -1;
        }
        if (mode == Mode.PLAYING) {
            if (hudMenu.contains(point)) return 0;
            if (hudHit.contains(point)) return 1;
            if (hudSmash.contains(point)) return 2;
            return -1;
        }
        if (modalVisible && mode == Mode.PAUSED) {
            layoutPauseMenu();
            if (showPauseRules) return pauseRulesBack.contains(point) ? 10 : -1;
            if (pauseResume.contains(point)) return 11;
            if (pauseRestart.contains(point)) return 12;
            if (pauseRules.contains(point)) return 13;
            if (pauseSound.contains(point)) return 14;
            if (pauseExit.contains(point)) return 15;
            return -1;
        }
        if (modalVisible) {
            layoutMenu();
            if (mode == Mode.GAMEOVER) {
                if (btnHome.contains(point)) return 20;
                if (btnPlay.contains(point)) return 21;
                return -1;
            }
            for (int i = 0; i < diffBtns.length; i++) {
                if (diffBtns[i].contains(point)) return 30 + i;
            }
            if (btnPlay.contains(point)) return 33;
            if (btnRestart.contains(point)) return 34;
            if (btnRules.contains(point)) return 35;
            if (btnSound.contains(point)) return 36;
        }
        return -1;
    }
    @Override public void mouseReleased(MouseEvent e) { handleMouseReleased(); }
    @Override public void mouseClicked(MouseEvent e) { }
    @Override public void mouseEntered(MouseEvent e) { }
    @Override public void mouseExited(MouseEvent e) { }

    // ======================================================================
    // 10. RENDERING HELPERS
    // ======================================================================
    static final Map<String, Color> CC = new HashMap<>();
    static Color c(String hex) { return CC.computeIfAbsent(hex, Color::decode); }
    static Color ca(String hex, double a) {
        Color b = c(hex);
        return new Color(b.getRed(), b.getGreen(), b.getBlue(), (int) Math.round(Math.max(0, Math.min(1, a)) * 255));
    }

    Graphics2D g;

    void fr(Color col, double x, double y, double w, double h) { g.setColor(col); g.fill(new Rectangle2D.Double(x, y, w, h)); }
    void fr(String col, double x, double y, double w, double h) { fr(c(col), x, y, w, h); }
    void fc(Color col, double cx, double cy, double r) { g.setColor(col); g.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r)); }
    void fc(String col, double cx, double cy, double r) { fc(c(col), cx, cy, r); }
    void fe(Color col, double cx, double cy, double rx, double ry) { g.setColor(col); g.fill(new Ellipse2D.Double(cx - rx, cy - ry, 2 * rx, 2 * ry)); }

    Path2D path(double... pts) {
        Path2D.Double p = new Path2D.Double();
        p.moveTo(pts[0], pts[1]);
        for (int i = 2; i < pts.length; i += 2) p.lineTo(pts[i], pts[i + 1]);
        p.closePath();
        return p;
    }
    void poly(Color col, double... pts) { g.setColor(col); g.fill(path(pts)); }
    void poly(String col, double... pts) { poly(c(col), pts); }

    Font font(float size) { return new Font(Font.MONOSPACED, Font.BOLD, Math.round(size)); }

    /** align: 0 left, 1 center, 2 right */
    void text(String s, float size, Color col, double x, double y, int align) {
        g.setFont(font(size));
        FontMetrics fm = g.getFontMetrics();
        double w = fm.stringWidth(s);
        double dx = align == 1 ? x - w / 2 : align == 2 ? x - w : x;
        g.setColor(col);
        g.drawString(s, (float) dx, (float) y);
    }
    void textShadow(String s, float size, Color col, double x, double y, int align) {
        text(s, size, Color.BLACK, x + 2, y + 2, align);
        text(s, size, col, x, y, align);
    }
    double textW(String s, float size) { g.setFont(font(size)); return g.getFontMetrics().stringWidth(s); }

    void pixelBox(double x, double y, double w, double h) {
        fr("#000000", x, y + 6, w, h);                       // drop shadow
        fr(ca("#0d1526", 0.94), x, y, w, h);
        g.setColor(c("#eab308")); g.setStroke(new BasicStroke(3));
        g.draw(new Rectangle2D.Double(x + 1.5, y + 1.5, w - 3, h - 3));
        g.setColor(c("#1e293b")); g.setStroke(new BasicStroke(2));
        g.draw(new Rectangle2D.Double(x + 4, y + 4, w - 8, h - 8));
    }

    void wrap(String body, float size, Color col, double x, double y, double maxW, double lh) {
        g.setFont(font(size));
        FontMetrics fm = g.getFontMetrics();
        StringBuilder line = new StringBuilder();
        for (String word : body.split(" ")) {
            String test = line.length() == 0 ? word : line + " " + word;
            if (fm.stringWidth(test) > maxW && line.length() > 0) {
                text(line.toString(), size, col, x, y, 0);
                y += lh;
                line = new StringBuilder(word);
            } else line = new StringBuilder(test);
        }
        if (line.length() > 0) text(line.toString(), size, col, x, y, 0);
    }

    // ======================================================================
    // 11. MAIN RENDER
    // ======================================================================
    @Override protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        double s = viewScale();
        g.translate((getWidth() - VW * s) / 2, (getHeight() - VH * s) / 2);
        g.scale(s, s);
        g.setClip(0, 0, VW, VH);

        if (trainingCourtBackground != null) {
            g.drawImage(trainingCourtBackground, 0, 0, VW, VH, null);
        } else if (customMatchBackground == null) {
            drawSkyAndClouds();
            drawCitySkyline();
            drawBackgroundTrees();
            drawBarangayHall();
            drawFenceAndStreetlamps();
            drawCourtSurface();
            drawBleachers();
        } else {
            g.drawImage(customMatchBackground, 0, 0, VW, VH, null);
        }
        drawMatchAssets();
        drawEntitiesSorted();
        drawCalloutPopups();

        drawHUD();
        if (modalVisible) drawModal();
        if (matchEditorActive) drawMatchEditorOverlay();

        g.dispose();
    }

    void drawSkyAndClouds() {
        g.setPaint(new LinearGradientPaint(0, 0, 0, 320, new float[]{0f, 0.6f, 1f},
                new Color[]{c("#0284c7"), c("#38bdf8"), c("#7dd3fc")}));
        g.fill(new Rectangle2D.Double(0, 0, VW, 340));
        double drift = (animTime * 6) % VW;
        drawCloud((430 + drift * 0.4) % VW, 68, 1.15);
        drawCloud((1120 + drift * 0.3) % VW, 95, 1.25);
        drawCloud((295 + drift * 0.2) % VW, 155, 0.85);
        drawCloud((980 + drift * 0.25) % VW, 160, 0.8);
    }

    void drawCloud(double cx, double cy, double s) {
        fr("#bae6fd", cx - 56 * s, cy + 8 * s, 112 * s, 12 * s);
        fr("#ffffff", cx - 52 * s, cy, 104 * s, 14 * s);
        fr("#ffffff", cx - 36 * s, cy - 12 * s, 72 * s, 14 * s);
        fr("#ffffff", cx - 18 * s, cy - 22 * s, 36 * s, 12 * s);
    }

    void drawCitySkyline() {
        int[][] b = {{180, 185, 65, 95}, {260, 200, 55, 80}, {330, 175, 60, 105},
                {905, 180, 62, 100}, {980, 198, 52, 82}, {1050, 172, 68, 108}};
        for (int[] bb : b) {
            fr("#1d63b8", bb[0], bb[1], bb[2], bb[3]);
            for (int wy = bb[1] + 10; wy < bb[1] + bb[3] - 12; wy += 16)
                for (int wx = bb[0] + 10; wx < bb[0] + bb[2] - 12; wx += 16)
                    fr("#38bdf8", wx, wy, 8, 8);
        }
    }

    void drawBackgroundTrees() {
        double[][] trees = {{45, 230, 78}, {120, 270, 58}, {225, 275, 55}, {325, 315, 42}, {425, 318, 46},
                {860, 318, 46}, {960, 315, 42}, {1055, 275, 56}, {1165, 265, 62}, {1245, 225, 80}};
        for (double[] t : trees) {
            fc("#14532d", t[0], t[1] + 8, t[2]);
            fc("#16a34a", t[0], t[1], t[2] * 0.92);
            fc("#4ade80", t[0] - t[2] * 0.22, t[1] - t[2] * 0.25, t[2] * 0.52);
        }
    }

    void drawBarangayHall() {
        double cx = 640;
        fr("#0f172a", cx - 224, 208, 448, 152);
        fr("#f5ebd6", cx - 220, 212, 440, 144);

        double[] winX = {cx - 202, cx - 144, cx + 104, cx + 162};
        for (double wx : winX) for (double wy : new double[]{224, 282}) {
            fr("#1e293b", wx - 2, wy - 2, 42, 46);
            fr("#0284c7", wx, wy, 38, 42);
            fr("#7dd3fc", wx + 3, wy + 3, 14, 16);
            fr("#7dd3fc", wx + 21, wy + 3, 14, 16);
            fr("#1e3a8a", wx + 17, wy, 4, 42);
            fr("#1e3a8a", wx, wy + 20, 38, 4);
        }

        poly("#0f172a", cx - 262, 218, cx - 205, 118, cx + 205, 118, cx + 262, 218);
        poly("#dc2626", cx - 255, 213, cx - 200, 123, cx + 200, 123, cx + 255, 213);
        for (int rx = -210; rx <= 210; rx += 28) fr("#991b1b", cx + rx, 126, 4, 84);

        poly("#0f172a", cx - 142, 206, cx, 84, cx + 142, 206);
        poly("#ef4444", cx - 134, 201, cx, 91, cx + 134, 201);
        poly("#fef3c7", cx - 114, 201, cx, 108, cx + 114, 201);

        poly("#0f172a", cx - 19, 146, cx + 19, 146, cx + 19, 172, cx, 187, cx - 19, 172);
        poly("#facc15", cx - 15, 149, cx + 15, 149, cx + 15, 170, cx, 182, cx - 15, 170);

        fr("#0f172a", cx - 116, 198, 232, 46);
        fr("#fffbeb", cx - 112, 202, 224, 38);
        text("BARANGAY", 28, c("#0f172a"), cx, 230, 1);

        fr("#dc2626", cx - 116, 244, 232, 12);
        fr("#0f172a", cx - 116, 256, 232, 4);
        for (double px : new double[]{cx - 98, cx + 74}) {
            fr("#0f172a", px - 2, 260, 28, 76);
            fr("#e7e5e4", px, 260, 24, 76);
            fr("#d6d3d1", px + 14, 260, 10, 76);
        }
        fr("#0f172a", cx - 32, 268, 64, 68);
        fr("#78350f", cx - 28, 272, 26, 64);
        fr("#78350f", cx + 2, 272, 26, 64);
        fr("#facc15", cx - 8, 304, 4, 4);
        fr("#facc15", cx + 4, 304, 4, 4);
        fr("#cbd5e1", cx - 112, 336, 224, 10);
        fr("#94a3b8", cx - 122, 346, 244, 10);

        drawPhilippineFlag(cx + 190, 44);
    }

    void drawPhilippineFlag(double px, double topY) {
        fr("#0f172a", px - 6, topY + 12, 12, 310);
        fr("#cbd5e1", px - 4, topY + 14, 8, 306);
        fc("#facc15", px, topY + 8, 8);

        double wave = Math.sin(animTime * 4) * 3;
        double fx = px + 6, fy = topY + 20, fw = 92, fh = 54;
        fr("#0f172a", fx - 2, fy - 2, fw + 4, fh + 4);
        fr("#0038a8", fx, fy, fw, fh / 2);
        fr("#ce1126", fx, fy + fh / 2, fw, fh / 2);
        poly("#ffffff", fx, fy, fx + 40, fy + fh / 2, fx, fy + fh);
        fc("#fcd116", fx + 14, fy + fh / 2 + wave * 0.2, 6);
        fr("#fcd116", fx + 4, fy + 6, 4, 4);
        fr("#fcd116", fx + 4, fy + fh - 10, 4, 4);
        fr("#fcd116", fx + 30, fy + fh / 2 - 2, 4, 4);
    }

    void drawFenceAndStreetlamps() {
        double top = 368, bot = 442;
        fr("#15803d", 150, top + 14, 980, 62);
        for (int hx = 160; hx < 1120; hx += 36) fc("#22c55e", hx, top + 26, 18);

        g.setColor(ca("#0f172a", 0.45)); g.setStroke(new BasicStroke(2));
        Path2D.Double mesh = new Path2D.Double();
        for (int x = 160; x <= 1120; x += 14) {
            mesh.moveTo(x, top); mesh.lineTo(x + 28, bot);
            mesh.moveTo(x + 28, top); mesh.lineTo(x, bot);
        }
        g.draw(mesh);

        fr("#0f172a", 156, top - 3, 968, 9);
        fr("#94a3b8", 158, top - 1, 964, 5);
        for (int px = 160; px <= 1120; px += 120) {
            fr("#0f172a", px - 6, top - 8, 12, 86);
            fr("#64748b", px - 4, top - 6, 8, 82);
        }
        drawStreetlamp(162, 165);
        drawStreetlamp(1118, 165);
    }

    void drawStreetlamp(double lx, double topY) {
        fr("#0f172a", lx - 5, topY + 46, 10, 210);
        fr("#1e3a8a", lx - 3, topY + 48, 6, 206);
        poly("#0f172a", lx - 22, topY + 20, lx, topY, lx + 22, topY + 20, lx + 15, topY + 48, lx - 15, topY + 48);
        fr("#fde047", lx - 11, topY + 22, 22, 22);
        fr("#fef9c3", lx - 6, topY + 25, 12, 16);
    }

    void drawCourtSurface() {
        fr("#c24136", 0, 442, VW, VH - 442);
        fr("#a83228", 0, 442, VW, 18);

        P fl = courtToScreen(-HALF_LEN, -HALF_WID), fr_ = courtToScreen(HALF_LEN, -HALF_WID),
                br = courtToScreen(HALF_LEN, HALF_WID), bl = courtToScreen(-HALF_LEN, HALF_WID);

        poly("#0b63ce", fl.sx, fl.sy, fr_.sx, fr_.sy, br.sx, br.sy, bl.sx, bl.sy);

        P klFar = courtToScreen(-KITCHEN, -HALF_WID), krFar = courtToScreen(KITCHEN, -HALF_WID),
                krNear = courtToScreen(KITCHEN, HALF_WID), klNear = courtToScreen(-KITCHEN, HALF_WID);

        poly(player.inKitchen ? ca("#ef4444", 0.28) : new Color(14, 116, 225, 140),
                klFar.sx, klFar.sy, P_CENTER_X, fl.sy, P_CENTER_X, bl.sy, klNear.sx, klNear.sy);
        poly(opponent.inKitchen ? ca("#ef4444", 0.25) : new Color(14, 116, 225, 140),
                P_CENTER_X, fl.sy, krFar.sx, krFar.sy, krNear.sx, krNear.sy, P_CENTER_X, bl.sy);

        // Highlight target service box
        if (phase == Phase.SERVE_WAIT) {
            String side = getServiceCourtSide(server);
            double x1, x2, y1, y2;
            if (server.equals("YOU")) {
                x1 = KITCHEN; x2 = HALF_LEN;
                y1 = side.equals("RIGHT") ? -HALF_WID : 0;
                y2 = side.equals("RIGHT") ? 0 : HALF_WID;
            } else {
                x1 = -HALF_LEN; x2 = -KITCHEN;
                y1 = side.equals("RIGHT") ? 0 : -HALF_WID;
                y2 = side.equals("RIGHT") ? HALF_WID : 0;
            }
            P p1 = courtToScreen(x1, y1), p2 = courtToScreen(x2, y1), p3 = courtToScreen(x2, y2), p4 = courtToScreen(x1, y2);
            double pulse = 0.16 + Math.sin(animTime * 6) * 0.08;
            poly(ca("#facc15", pulse), p1.sx, p1.sy, p2.sx, p2.sy, p3.sx, p3.sy, p4.sx, p4.sy);
        }

        // Lines
        g.setColor(Color.WHITE); g.setStroke(new BasicStroke(4.5f));
        g.draw(path(fl.sx, fl.sy, fr_.sx, fr_.sy, br.sx, br.sy, bl.sx, bl.sy));
        g.draw(new Line2D.Double(klFar.sx, klFar.sy, klNear.sx, klNear.sy));
        g.draw(new Line2D.Double(krFar.sx, krFar.sy, krNear.sx, krNear.sy));

        P a = courtToScreen(-HALF_LEN, 0), b = courtToScreen(-KITCHEN, 0),
                cc = courtToScreen(KITCHEN, 0), d = courtToScreen(HALF_LEN, 0);
        g.draw(new Line2D.Double(a.sx, a.sy, b.sx, b.sy));
        g.draw(new Line2D.Double(cc.sx, cc.sy, d.sx, d.sy));

    }

    void drawBleachers() { drawSideBleacher(true); drawSideBleacher(false); }

    void drawSideBleacher(boolean isLeft) {
        double baseX = isLeft ? 10 : VW - 10;
        for (int tier = 0; tier < 3; tier++) {
            double yTop = 415 + tier * 24, w = 155 - tier * 16, x0 = isLeft ? baseX : baseX - w;
            fr("#0f172a", x0 - 2, yTop - 2, w + 4, 22);
            fr("#cbd5e1", x0, yTop, w, 12);
            fr("#64748b", x0, yTop + 12, w, 8);
        }
        String[] colors = isLeft ? new String[]{"#ef4444", "#ec4899", "#38bdf8", "#facc15"}
                : new String[]{"#22c55e", "#f97316", "#60a5fa", "#a855f7"};
        double[][] seats = isLeft
                ? new double[][]{{28, 392}, {65, 382}, {102, 372}, {38, 444}}
                : new double[][]{{VW - 38, 444}, {VW - 102, 372}, {VW - 65, 382}, {VW - 28, 392}};
        for (int idx = 0; idx < seats.length; idx++) {
            double sx = seats[idx][0], sy = seats[idx][1];
            double cheer = crowdCheerTimer > 0 ? Math.abs(Math.sin(animTime * 16 + idx)) * -7 : Math.sin(animTime * 3 + idx) * -1.5;
            double y = sy + cheer;
            fr("#0f172a", sx - 12, y + 12, 24, 20);
            fr(colors[idx % colors.length], sx - 10, y + 14, 20, 16);
            fr("#fed7aa", sx - 16, y + 4, 6, 12);
            fr("#fed7aa", sx + 10, y + 4, 6, 12);
            fr("#0f172a", sx - 11, y - 8, 22, 22);
            fr("#fed7aa", sx - 9, y - 4, 18, 16);
            fr("#1e1b18", sx - 10, y - 8, 20, 8);
        }
    }

    private void drawMatchAssets() {
        if (matchLayout.assets.isEmpty()) return;
        ensureMatchAssetRegistry();
        List<MapLayoutStore.Entry> ordered = new ArrayList<>(matchLayout.assets);
        ordered.sort(Comparator.comparingInt(entry -> entry.sortY));
        for (MapLayoutStore.Entry entry : ordered) {
            BufferedImage image = matchAssetRegistry.getFrame(entry.assetKey, System.currentTimeMillis());
            Graphics2D assetGraphics = (Graphics2D) g.create();
            assetGraphics.rotate(Math.toRadians(entry.rotationDegrees),
                    entry.x + entry.width / 2.0, entry.y + entry.height / 2.0);
            assetGraphics.drawImage(image, entry.x, entry.y, entry.width, entry.height, null);
            assetGraphics.dispose();
        }
    }

    private void ensureMatchAssetRegistry() {
        if (matchAssetRegistry == null) {
            matchAssetRegistry = new MapAssetRegistry();
        }
    }

    private void drawMatchEditorOverlay() {
        fr(ca("#07111f", 0.96), 18, 18, 800, 112);
        g.setColor(c("#facc15"));
        g.setStroke(new BasicStroke(2));
        g.draw(new Rectangle2D.Double(18, 18, 800, 112));
        text("MATCH EDITOR  [F2: CLOSE]", 18, Color.WHITE, 32, 43, 0);

        drawMatchEditorButton(32, 54, 90, "ADD ASSET");
        drawMatchEditorButton(128, 54, 90, matchEditorResizeMode ? "RESIZE ON" : "RESIZE");
        drawMatchEditorButton(224, 54, 90, "SAVE");
        drawMatchEditorButton(320, 54, 90, "RESET");
        drawMatchEditorButton(416, 54, 90, "BG");
        drawMatchEditorButton(512, 54, 90, "PLAYER");
        drawMatchEditorButton(608, 54, 90, "OPPONENT");
        drawMatchEditorButton(704, 54, 90, "DONE");

        String selection = matchEditorSelection == null ? "None selected" : "Selected: " + matchEditorSelection;
        text(selection, 11, c("#cbd5e1"), 32, 112, 0);
        text("Drag to move; T resize; R rotate; +/- size; Delete remove; Ctrl+S save",
                11, c("#cbd5e1"), 32, 126, 0);
        if (!matchEditorMessage.isEmpty()) {
            text(matchEditorMessage, 11, c("#fde68a"), 32, 145, 0);
        }

        if (selectedMatchAsset >= 0 && selectedMatchAsset < matchLayout.assets.size()) {
            MapLayoutStore.Entry entry = matchLayout.assets.get(selectedMatchAsset);
            drawEditorSelection(entry.x, entry.y, entry.width, entry.height);
        } else if ("PLAYER".equals(matchEditorSelection)) {
            drawCharacterEditorSelection(player, true);
        } else if ("OPPONENT".equals(matchEditorSelection)) {
            drawCharacterEditorSelection(opponent, false);
        }
    }

    private void drawMatchEditorButton(int x, int y, int width, String label) {
        fr(c("#1e3a5f"), x, y, width, 34);
        g.setColor(c("#60a5fa"));
        g.setStroke(new BasicStroke(1.5f));
        g.draw(new Rectangle2D.Double(x, y, width, 34));
        text(label, 12, Color.WHITE, x + width / 2.0, y + 22, 1);
    }

    private void drawEditorSelection(int x, int y, int width, int height) {
        g.setColor(c("#facc15"));
        g.setStroke(new BasicStroke(3));
        g.draw(new Rectangle2D.Double(x, y, width, height));
        g.fill(new Rectangle2D.Double(x + width - 8, y + height - 8, 16, 16));
    }

    private void drawCharacterEditorSelection(Actor character, boolean isPlayer) {
        Rectangle2D.Double bounds = getCharacterEditorBounds(character, isPlayer);
        g.setColor(c("#facc15"));
        g.setStroke(new BasicStroke(3));
        g.draw(bounds);
    }

    private Rectangle2D.Double getCharacterEditorBounds(Actor character, boolean isPlayer) {
        P position = courtToScreen(character.x, character.y, 0);
        double scale = position.scale * (isPlayer ? playerVisualScale : opponentVisualScale);
        double width = 72 * scale;
        double height = 104 * scale;
        return new Rectangle2D.Double(position.sx - width / 2, position.sy - height, width, height);
    }

    void drawEntitiesSorted() {
        if (trainingCourtBackground == null) {
            drawNet();
        }
        List<Object[]> list = new ArrayList<>();
        list.add(new Object[]{"P", player.y});
        list.add(new Object[]{"O", opponent.y});
        list.add(new Object[]{"B", ball.y});
        list.sort(Comparator.comparingDouble(o -> (Double) o[1]));
        for (Object[] o : list) {
            switch ((String) o[0]) {
                case "P": drawCharacter(player, true); break;
                case "O": drawCharacter(opponent, false); break;
                default: drawBall();
            }
        }
    }

    void drawNet() {
        double visualNetHeight = NET_H * 1.7;
        P farGround = courtToScreen(0, -HALF_WID, 0);
        P nearGround = courtToScreen(0, HALF_WID, 0);
        P farTop = courtToScreen(0, -HALF_WID, visualNetHeight);
        P nearTop = courtToScreen(0, HALF_WID, visualNetHeight);
        double farX = farGround.sx, nearX = nearGround.sx;
        double farWidth = 18, nearWidth = 18;
        double[] farTopLeft = {farX - farWidth, farTop.sy};
        double[] nearTopRight = {nearX - nearWidth, nearTop.sy};
        double[] nearBottomRight = {nearX + nearWidth, nearGround.sy};
        double[] farBottomLeft = {farX + farWidth, farGround.sy};
        poly(ca("#0f172a", 0.78),
                farTopLeft[0], farTopLeft[1], nearTopRight[0], nearTopRight[1],
                nearBottomRight[0], nearBottomRight[1], farBottomLeft[0], farBottomLeft[1]);

        g.setColor(new Color(226, 232, 240, 190));
        g.setStroke(new BasicStroke(1.5f));
        for (int i = 1; i < 8; i++) {
            double t = i / 8.0;
            double[] top = interpolate(farTopLeft, nearTopRight, t);
            double[] bottom = interpolate(farBottomLeft, nearBottomRight, t);
            g.draw(new Line2D.Double(top[0], top[1], bottom[0], bottom[1]));
        }
        for (int i = 1; i < 7; i++) {
            double t = i / 7.0;
            double[] far = interpolate(farTopLeft, farBottomLeft, t);
            double[] near = interpolate(nearTopRight, nearBottomRight, t);
            g.draw(new Line2D.Double(far[0], far[1], near[0], near[1]));
        }
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(4.5f));
        g.draw(new Line2D.Double(farTopLeft[0], farTopLeft[1], nearTopRight[0], nearTopRight[1]));
        g.setStroke(new BasicStroke(3));
        g.draw(new Line2D.Double(farBottomLeft[0], farBottomLeft[1],
                nearBottomRight[0], nearBottomRight[1]));
        double farPostHalfWidth = 16 * 0.85 / 2;
        double nearPostHalfWidth = 16 * 1.15 / 2;
        g.draw(new Line2D.Double(farTopLeft[0], farTopLeft[1],
                farX - farPostHalfWidth, farTop.sy));
        g.draw(new Line2D.Double(farX + farPostHalfWidth, farGround.sy,
                farBottomLeft[0], farBottomLeft[1]));
        g.draw(new Line2D.Double(nearX - nearPostHalfWidth, nearTop.sy,
                nearTopRight[0], nearTopRight[1]));
        g.draw(new Line2D.Double(nearX + nearPostHalfWidth, nearGround.sy,
                nearBottomRight[0], nearBottomRight[1]));

        drawNetPost(farX, farGround.sy, farTop.sy, 0.85);
        drawNetPost(nearX, nearGround.sy, nearTop.sy, 1.15);
    }

    double[] interpolate(double[] from, double[] to, double t) {
        return new double[] {
                from[0] + (to[0] - from[0]) * t,
                from[1] + (to[1] - from[1]) * t
        };
    }

    void drawNetPost(double x, double yBot, double yTop, double s) {
        double w = 16 * s;
        fr("#0f172a", x - w / 2 - 2, yTop - 4, w + 4, yBot - yTop + 8);
        fr("#1d4ed8", x - w / 2, yTop - 2, w, yBot - yTop + 4);
        fr("#60a5fa", x - w / 2 + 2, yTop - 2, 4 * s, yBot - yTop + 4);
    }

    void drawCharacter(Actor ch, boolean isPlayer) {
        P pos = courtToScreen(ch.x, ch.y, 0);
        double s = 1.18 * (isPlayer ? playerVisualScale : opponentVisualScale);
        double bob = Math.abs(Math.sin(ch.walkCycle)) * 4 * s;
        double cx = pos.sx, cy = pos.sy - bob;
        BufferedImage playerShotSprite = isPlayer && playerAnimationSprites != null
                ? getPlayerShotAnimationFrame()
                : null;

        fe(new Color(0, 0, 0, 107), pos.sx, pos.sy, 22 * s, 8 * s);

        if (ch.swingTimer > 0 && (isPlayer || opponentAnimationSprites == null)
                && playerShotSprite == null) {
            double dir = isPlayer ? 1 : -1;
            g.setColor(ch.smashSwing ? c("#facc15") : c("#38bdf8"));
            g.setStroke(new BasicStroke((float) (4 * s)));
            double r = 26 * s;
            g.draw(new Arc2D.Double(cx + dir * 18 * s - r, cy - 34 * s - r, 2 * r, 2 * r,
                    Math.toDegrees(0.9), -Math.toDegrees(1.8), Arc2D.OPEN));
        }

        if (!isPlayer && opponentAnimationSprites != null) {
            BufferedImage sprite = getBarangayOpponentFrame(ch);
            double spriteHeight = 88 * s;
            double spriteY = cy - spriteHeight;
            if (playerAnimationSprites != null) {
                BufferedImage referenceSprite = playerAnimationSprites[0][3][0];
                Rectangle referenceBounds = getSpriteContentBounds(referenceSprite);
                Rectangle spriteBounds = getSpriteContentBounds(sprite);
                double playerBaseline = cy - spriteHeight
                        + spriteHeight * (referenceBounds.y + referenceBounds.height)
                                / referenceSprite.getHeight();
                double visibleHeight = spriteHeight * referenceBounds.height
                        / referenceSprite.getHeight();
                spriteHeight = visibleHeight * sprite.getHeight() / spriteBounds.height;
                spriteY = playerBaseline - spriteHeight
                        * (spriteBounds.y + spriteBounds.height) / sprite.getHeight();
            }
            double spriteWidth = spriteHeight * sprite.getWidth() / (double) sprite.getHeight();
            g.drawImage(sprite,
                    (int) Math.round(cx - spriteWidth / 2),
                    (int) Math.round(spriteY),
                    (int) Math.round(spriteWidth),
                    (int) Math.round(spriteHeight),
                    null);
            return;
        }

        if (isPlayer && playerServeAnimationActive) {
            int frame = Math.min(
                    playerServeAnimationFrames.length - 1,
                    (int) (playerServeAnimationTime
                            * playerServeAnimationFrames.length
                            / getPlayerServeAnimationDuration()));
            BufferedImage sprite = playerServeAnimationFrames[frame];
            double spriteHeight = 88 * s;
            double spriteWidth = spriteHeight * sprite.getWidth() / (double) sprite.getHeight();
            g.drawImage(sprite,
                    (int) Math.round(cx - spriteWidth / 2),
                    (int) Math.round(cy - spriteHeight),
                    (int) Math.round(spriteWidth),
                    (int) Math.round(spriteHeight),
                    null);
            return;
        }

        if (isPlayer && playerAnimationSprites != null) {
            if (playerShotSprite != null) {
                drawPlayerShotAnimation(playerShotSprite, cx, cy, s);
                return;
            }
            boolean walking = ch.walkCycle > 0 && (kRight() || kLeft() || kUp() || kDown());
            BufferedImage[] frames = playerAnimationSprites[walking ? 1 : 0][3];
            int frame = walking
                    ? (int) (ch.walkCycle / (Math.PI / 2)) % frames.length
                    : 0;
            BufferedImage sprite = frames[frame];
            double spriteHeight = 88 * s;
            double spriteWidth = spriteHeight * sprite.getWidth() / (double) sprite.getHeight();
            g.drawImage(sprite,
                    (int) Math.round(cx - spriteWidth / 2),
                    (int) Math.round(cy - spriteHeight),
                    (int) Math.round(spriteWidth),
                    (int) Math.round(spriteHeight),
                    null);
            return;
        }

        double leg = Math.sin(ch.walkCycle) * 5 * s;
        AffineTransform saved = g.getTransform();

        if (isPlayer) {
            fr("#0f172a", cx - 11 * s + leg, cy - 16 * s, 8 * s, 14 * s);
            fr("#0f172a", cx + 3 * s - leg, cy - 16 * s, 8 * s, 14 * s);
            fr("#dc2626", cx - 12 * s + leg, cy - 6 * s, 11 * s, 6 * s);
            fr("#dc2626", cx + 2 * s - leg, cy - 6 * s, 11 * s, 6 * s);

            fr("#1e293b", cx - 13 * s, cy - 28 * s, 26 * s, 14 * s);
            fr("#dc2626", cx - 14 * s, cy - 48 * s, 28 * s, 22 * s);
            fr("#0f172a", cx - 6 * s, cy - 48 * s, 14 * s, 22 * s);

            drawPaddle(cx + 12 * s, cy - 34 * s, ch.swingTimer > 0 ? -0.9 : 0.25, s, "#ef4444", "#0f172a");

            fr("#fed7aa", cx - 13 * s, cy - 72 * s, 26 * s, 24 * s);
            fr("#0f172a", cx + 5 * s, cy - 63 * s, 4 * s, 6 * s);
            fr("#1c1917", cx - 16 * s, cy - 82 * s, 32 * s, 14 * s);
            fr("#1c1917", cx - 18 * s, cy - 72 * s, 8 * s, 16 * s);
        } else {
            fr("#0f172a", cx - 11 * s + leg, cy - 16 * s, 8 * s, 14 * s);
            fr("#0f172a", cx + 3 * s - leg, cy - 16 * s, 8 * s, 14 * s);
            fr("#2563eb", cx - 13 * s + leg, cy - 6 * s, 11 * s, 6 * s);
            fr("#2563eb", cx + 1 * s - leg, cy - 6 * s, 11 * s, 6 * s);

            fr("#0f172a", cx - 13 * s, cy - 28 * s, 26 * s, 14 * s);
            fr("#1d4ed8", cx - 14 * s, cy - 48 * s, 28 * s, 22 * s);
            fr("#ffffff", cx - 5 * s, cy - 48 * s, 10 * s, 22 * s);

            drawPaddle(cx - 14 * s, cy - 34 * s, ch.swingTimer > 0 ? 0.9 : -0.35, s, "#1e40af", "#93c5fd");

            fr("#fed7aa", cx - 13 * s, cy - 72 * s, 26 * s, 24 * s);
            fr("#0f172a", cx - 9 * s, cy - 63 * s, 4 * s, 6 * s);
            fr("#1e293b", cx - 16 * s, cy - 84 * s, 32 * s, 16 * s);
            fr("#ffffff", cx - 14 * s, cy - 72 * s, 28 * s, 5 * s);
            fr("#ffffff", cx + 13 * s, cy - 70 * s, 8 * s, 4 * s);
            fr("#ffffff", cx + 15 * s, cy - 65 * s, 7 * s, 4 * s);
        }
        g.setTransform(saved);
    }

    private BufferedImage getPlayerShotAnimationFrame() {
        if (playerShotAnimationDuration <= 0
                || playerShotAnimationTime >= playerShotAnimationDuration) {
            return null;
        }
        BufferedImage[] frames = playerShotAnimationSmash
                ? playerSmashAnimationFrames
                : playerHitAnimationFrames;
        if (frames == null || frames.length == 0) {
            return null;
        }
        int frame = playerShotAnimationFitsDuration
                ? (int) (playerShotAnimationTime / playerShotAnimationDuration * frames.length)
                : (int) (playerShotAnimationTime / 0.09);
        frame = Math.min(frames.length - 1, frame);
        return frames[frame];
    }

    private double getPlayerServeAnimationDuration() {
        return playerServeAnimationFrames.length / 8.0;
    }

    private void drawPlayerShotAnimation(
            BufferedImage sprite, double centerX, double centerY, double scale) {
        BufferedImage referenceSprite = playerAnimationSprites[0][3][0];
        Rectangle referenceBounds = getSpriteContentBounds(referenceSprite);
        Rectangle shotBounds = getSpriteContentBounds(sprite);
        Rectangle standingShotBounds = getSpriteContentBounds(playerSmashAnimationFrames[0]);

        double referenceHeight = 88 * scale;
        double visiblePlayerHeight = referenceHeight
                * referenceBounds.height / (double) referenceSprite.getHeight();
        double spriteScale = visiblePlayerHeight / standingShotBounds.height;
        double spriteHeight = sprite.getHeight() * spriteScale;
        double spriteWidth = sprite.getWidth() * spriteScale;
        double playerBaseline = centerY - referenceHeight
                + referenceHeight * (referenceBounds.y + referenceBounds.height)
                        / referenceSprite.getHeight();
        double spriteY = playerBaseline
                - spriteScale * (shotBounds.y + shotBounds.height);

        g.drawImage(sprite,
                (int) Math.round(centerX - spriteWidth / 2),
                (int) Math.round(spriteY),
                (int) Math.round(spriteWidth),
                (int) Math.round(spriteHeight),
                null);
    }

    private Rectangle getSpriteContentBounds(BufferedImage sprite) {
        Rectangle bounds = spriteContentBounds.get(sprite);
        if (bounds != null) return bounds;

        int left = sprite.getWidth();
        int top = sprite.getHeight();
        int right = -1;
        int bottom = -1;
        for (int y = 0; y < sprite.getHeight(); y++) {
            for (int x = 0; x < sprite.getWidth(); x++) {
                if ((sprite.getRGB(x, y) >>> 24) == 0) continue;
                left = Math.min(left, x);
                top = Math.min(top, y);
                right = Math.max(right, x);
                bottom = Math.max(bottom, y);
            }
        }
        if (right < left || bottom < top) {
            throw new IllegalStateException("A character animation frame is fully transparent.");
        }
        bounds = new Rectangle(left, top, right - left + 1, bottom - top + 1);
        spriteContentBounds.put(sprite, bounds);
        return bounds;
    }

    private BufferedImage getBarangayOpponentFrame(Actor ch) {
        if (ch.swingTimer > 0) {
            BufferedImage[] frames = ch.smashSwing
                    ? opponentAnimationSprites.smashFrames
                    : opponentAnimationSprites.hitFrames;
            int frame = Math.min(frames.length - 1,
                    (int) ((0.24 - Math.max(0, ch.swingTimer)) / 0.24 * frames.length));
            return frames[Math.max(0, frame)];
        }
        if (phase == Phase.SERVE_WAIT && "OPP".equals(server)) {
            int frame = (int) (animTime * 8) % opponentAnimationSprites.serveFrames.length;
            return opponentAnimationSprites.serveFrames[frame];
        }
        if (ch.walkCycle > 0) {
            BufferedImage[] walkFrames = opponentAnimationSprites.walkFrames;
            if (opponentAnimationSprites instanceof GameplayOpponentSprites) {
                walkFrames = ((GameplayOpponentSprites) opponentAnimationSprites)
                        .walkFrames(ch.aiTargetX > ch.x);
            }
            int frame = (int) (ch.walkCycle / (Math.PI / 2)) % walkFrames.length;
            return walkFrames[frame];
        }
        if (ball.active && "YOU".equals(lastHitBy)) {
            int frame = (int) (animTime * 3) % opponentAnimationSprites.readyFrames.length;
            return opponentAnimationSprites.readyFrames[frame];
        }
        int frame = (int) (animTime * 2.4) % opponentAnimationSprites.idleFrames.length;
        return opponentAnimationSprites.idleFrames[frame];
    }

    void drawPaddle(double px, double py, double angle, double s, String face, String edge) {
        AffineTransform saved = g.getTransform();
        g.translate(px, py);
        g.rotate(angle);
        fr("#0f172a", -3 * s, -2 * s, 6 * s, 12 * s);
        g.setColor(c(face));
        RoundRectangle2D.Double rr = new RoundRectangle2D.Double(-10 * s, -22 * s, 20 * s, 22 * s, 10 * s, 10 * s);
        g.fill(rr);
        g.setColor(c(edge)); g.setStroke(new BasicStroke(2));
        g.draw(rr);
        g.setTransform(saved);
    }

    void drawBall() {
        P pos = courtToScreen(ball.x, ball.y, ball.z);
        double r = 8.5 * pos.scale;

        boolean canHitNow = mode == Mode.PLAYING
                && (phase == Phase.SERVE_IN_FLIGHT || phase == Phase.RALLY)
                && !"YOU".equals(lastHitBy)
                && isBallInPlayerHitZone()
                && !(shotCount <= 2 && bouncesOnSide == 0);

        if (canHitNow) {
            boolean smashReady = ball.z >= 2.1;
            double pulse = 1 + Math.sin(animTime * 14) * 0.14;
            g.setColor(smashReady ? c("#facc15") : c("#4ade80"));
            g.setStroke(new BasicStroke((float) (3 * pos.scale)));
            double rx = 20 * pos.scale * pulse, ry = 9 * pos.scale * pulse;
            g.draw(new Ellipse2D.Double(pos.sx - rx, pos.syGround - ry, 2 * rx, 2 * ry));
            double hr = (r + 7) * pulse;
            g.draw(new Ellipse2D.Double(pos.sx - hr, pos.sy - hr, 2 * hr, 2 * hr));
        }

        double shadowScale = Math.max(0.35, 1 - ball.z * 0.08);
        fe(new Color(0, 0, 0, 115), pos.sx, pos.syGround, r * 1.15 * shadowScale, r * 0.55 * shadowScale);

        int n = ball.trail.size(), i = 0;
        for (TrailPt t : ball.trail) {
            P tp = courtToScreen(t.x, t.y, t.z);
            double alpha = ((i + 1) / (double) n) * 0.38;
            fc(t.smash ? ca("#ef4444", alpha) : ca("#fde047", alpha), tp.sx, tp.sy, r * ((i + 1) / (double) n));
            i++;
        }

        fc("#0f172a", pos.sx, pos.sy, r + 2);
        fc(ball.isSmash ? "#fb923c" : "#fde047", pos.sx, pos.sy, r);
        double u = pos.scale;
        fr("#854d0e", pos.sx - 3 * u, pos.sy - 3 * u, 2.5 * u, 2.5 * u);
        fr("#854d0e", pos.sx + 2 * u, pos.sy - 2 * u, 2.5 * u, 2.5 * u);
        fr("#854d0e", pos.sx - 1 * u, pos.sy + 2 * u, 2.5 * u, 2.5 * u);
    }

    void drawCalloutPopups() {
        for (Callout co : callouts) {
            P p = courtToScreen(co.x, co.y, co.z);
            text(co.text, 20, c("#0f172a"), p.sx + 2, p.sy + 2, 1);
            text(co.text, 20, co.color, p.sx, p.sy, 1);
        }
    }

    // ======================================================================
    // 12. HUD
    // ======================================================================
    void drawHUD() {
        int panelWidth = 620;
        int panelHeight = 200;
        int panelX = (VW - panelWidth) / 2;
        int panelY = 12;
        drawScoreboardFrame(panelX, panelY, panelWidth, panelHeight);

        drawHudText("PICKLE SMASH", 2, c("#facc15"), panelX + 20, panelY + 31, 0, true);
        String rulesLabel = "SINGLES / TO 11 / WIN BY 2";
        int rulesWidth = PickleBallHomeScreen.PixelFont.getWidth(rulesLabel, 1, 1) + 18;
        int rulesX = panelX + panelWidth - rulesWidth - 16;
        fr("#17233d", rulesX, panelY + 12, rulesWidth, 21);
        drawHudText(rulesLabel, 1, c("#bfdbfe"), rulesX + rulesWidth / 2,
                panelY + 26, 1, false);

        int cardY = panelY + 38;
        int cardWidth = 260;
        int cardHeight = 104;
        int playerCardX = panelX + 14;
        int opponentCardX = panelX + panelWidth - cardWidth - 16;
        String playerStatus = "YOU".equals(server)
                ? getServiceCourtSide("YOU") + " / " + (scoreYou % 2 == 0 ? "EVEN" : "ODD")
                : "RECEIVING";
        String opponentStatus = "OPP".equals(server)
                ? getServiceCourtSide("OPP") + " / " + (scoreOpp % 2 == 0 ? "EVEN" : "ODD")
                : "RECEIVING";
        drawScoreCard(playerCardX, cardY, cardWidth, cardHeight,
                playerDisplayName, scoreYou, c("#60a5fa"), playerStatus,
                "YOU".equals(server));
        drawScoreCard(opponentCardX, cardY, cardWidth, cardHeight,
                getDisplayNameForSide("OPP"), scoreOpp, c("#fb7185"), opponentStatus,
                "OPP".equals(server));

        drawHudText("VS", 2, c("#94a3b8"), panelX + panelWidth / 2,
                cardY + 50, 1, true);

        int statusY = panelY + panelHeight - 32;
        fr("#3b2e14", panelX + 8, statusY, panelWidth - 16, 24);
        fr("#a16207", panelX + 8, statusY, panelWidth - 16, 2);
        drawHudText("BOUNCES: " + bouncesOnSide, 1, c("#cbd5e1"),
                panelX + 16, statusY + 17, 0, false);
        int statusScale = PickleBallHomeScreen.PixelFont.getWidth(statusText, 2, 1)
                <= panelWidth - 180 ? 2 : 1;
        drawHudText(statusText, statusScale, c("#facc15"),
                panelX + panelWidth / 2, statusY + 17, 1, true);

        // Top-right menu button
        pixelBox(hudMenu.x, hudMenu.y, hudMenu.width, hudMenu.height);
        drawHudText("MENU", 2, c("#facc15"), (int) hudMenu.getCenterX(), (int) hudMenu.y + 24, 1, false);
        drawHudText("ESC / PAUSE", 1, c("#94a3b8"), (int) hudMenu.getCenterX(), (int) hudMenu.y + 42, 1, false);

        // Bottom control bar
        double bx = 210, by = VH - 10 - 52, cw = 215;
        pixelBox(bx, by, 860, 52);
        String[][] cells = {{"MOVE", "WASD / ARROWS"}, {"SPRINT", "SHIFT"}, {"HIT / SERVE", "L-CLICK / SPACE"}, {"SMASH", "R-CLICK / E / K"}};
        for (int i = 0; i < 4; i++) {
            double x = bx + i * cw;
            if (i > 0) fr("#334155", x - 1, by + 6, 2, 40);
            drawHudText(cells[i][0], 1, c("#94a3b8"), (int) (x + cw / 2), (int) by + 20, 1, false);
            double kw = PickleBallHomeScreen.PixelFont.getWidth(cells[i][1], 2, 1) + 20;
            fr("#0f172a", x + cw / 2 - kw / 2, by + 25, kw, 22);
            g.setColor(c("#eab308")); g.setStroke(new BasicStroke(2));
            g.draw(new Rectangle2D.Double(x + cw / 2 - kw / 2, by + 25, kw, 22));
            drawHudText(cells[i][1], 2, c("#fde047"), (int) (x + cw / 2), (int) by + 41, 1, false);
        }
    }

    private void drawScoreboardFrame(int x, int y, int width, int height) {
        g.setColor(Color.BLACK);
        g.fill(path(x + 12, y + 7, x + width - 12, y + 7,
                x + width, y + 19, x + width, y + height - 7,
                x + width - 12, y + height + 5, x + 12, y + height + 5,
                x, y + height - 7, x, y + 19));
        g.setColor(c("#eab308"));
        g.fill(path(x + 12, y, x + width - 12, y,
                x + width, y + 12, x + width, y + height - 12,
                x + width - 12, y + height, x + 12, y + height,
                x, y + height - 12, x, y + 12));
        g.setColor(c("#0d1526"));
        g.fill(path(x + 12, y + 6, x + width - 12, y + 6,
                x + width - 6, y + 12, x + width - 6, y + height - 12,
                x + width - 12, y + height - 6, x + 12, y + height - 6,
                x + 6, y + height - 12, x + 6, y + 12));
    }

    private void drawScoreCard(
            int x, int y, int width, int height, String name, int score,
            Color accent, String sideStatus, boolean serving) {
        fr("#111c32", x, y, width, height);
        g.setColor(accent);
        g.setStroke(new BasicStroke(2f));
        g.drawRect(x + 1, y + 1, width - 2, height - 2);

        String visibleName = fitScoreName(name, width - 54, 2);
        drawHudText(visibleName, 2, accent, x + 14, y + 26, 0, false);
        if (serving) {
            fr("#a3e635", x + width - 30, y + 10, 14, 14);
            fr("#172554", x + width - 26, y + 14, 6, 6);
        }

        drawHudText(Integer.toString(score), 4, Color.WHITE, x + 16, y + 70, 0, true);
        int badgeWidth = PickleBallHomeScreen.PixelFont.getWidth(sideStatus, 1, 1) + 14;
        fr("#1e293b", x + 12, y + height - 26, badgeWidth, 18);
        drawHudText(sideStatus, 1, c("#bfdbfe"), x + 19, y + height - 13, 0, false);
    }

    private String fitScoreName(String name, int maxWidth, int scale) {
        if (PickleBallHomeScreen.PixelFont.getWidth(name, scale, 1) <= maxWidth) {
            return name;
        }
        String shortened = name;
        while (!shortened.isEmpty()
                && PickleBallHomeScreen.PixelFont.getWidth(shortened + "...", scale, 1) > maxWidth) {
            shortened = shortened.substring(0, shortened.length() - 1);
        }
        return shortened + "...";
    }

    void drawHudText(String value, int scale, Color color, int x, int baselineY, int align, boolean shadow) {
        int width = PickleBallHomeScreen.PixelFont.getWidth(value, scale, 1);
        int drawX = align == 1 ? x - width / 2 : align == 2 ? x - width : x;
        int drawY = baselineY - 7 * scale;
        if (shadow) {
            PickleBallHomeScreen.PixelFont.draw(g, value, drawX + 1, drawY + 1, scale, 1, Color.BLACK);
        }
        PickleBallHomeScreen.PixelFont.draw(g, value, drawX, drawY, scale, 1, color);
    }

    // ======================================================================
    // 13. MODAL (menu / pause / game over)
    // ======================================================================
    void drawModal() {
        if (mode == Mode.PAUSED) {
            drawPauseMenu();
            return;
        }
        if (mode == Mode.GAMEOVER) {
            drawGameOverModal();
            return;
        }
        fr(ca("#060b16", 0.82), 0, 0, VW, VH);
        layoutMenu();
        pixelBox(panel.x, panel.y, panel.width, panel.height);

        String heading, sub;
        if (mode == Mode.MENU) { heading = "PICKLE SMASH"; sub = "BARANGAY COURT SINGLES CHAMPIONSHIP"; }
        else if (mode == Mode.PAUSED) { heading = "MATCH PAUSED"; sub = getScoreText("SCORE: "); }
        else { heading = youWon ? "MATCH COMPLETE" : "DEFEAT"; sub = getScoreText("FINAL SCORE: "); }

        double cx = panel.x + panel.width / 2;
        textShadow(heading, 28, c("#facc15"), cx, panel.y + 52, 1);
        text(sub, 18, c("#93c5fd"), cx, panel.y + 84, 1);
        boolean gameOver = mode == Mode.GAMEOVER;
        if (!gameOver) {
            text("SELECT AI OPPONENT LEVEL (1 / 2 / 3):", 16, c("#cbd5e1"), cx, panel.y + 122, 1);

            Difficulty[] ds = Difficulty.values();
            for (int i = 0; i < 3; i++) {
                retroBtn(diffBtns[i], ds[i].label, difficulty == ds[i] ? "#b45309" : "#1e3a8a",
                        difficulty == ds[i] ? "#fef08a" : "#eab308",
                        difficulty == ds[i] ? c("#fef08a") : Color.WHITE);
            }
        }

        String startLabel = mode == Mode.GAMEOVER && youWon
                ? "CONTINUE"
                : mode == Mode.MENU ? "PLAY MATCH" : mode == Mode.PAUSED ? "RESUME MATCH" : "PLAY AGAIN";
        retroBtn(btnPlay, startLabel, "#15803d", "#fde047", Color.WHITE);
        if (gameOver) retroBtn(btnHome, "HOME", "#1e3a8a", "#eab308", Color.WHITE);
        if (!gameOver) {
            if (mode == Mode.PAUSED) retroBtn(btnRestart, "RESTART MATCH", "#1e3a8a", "#eab308", Color.WHITE);
            retroBtn(btnRules, showRules ? "HIDE RULES" : "OFFICIAL PICKLEBALL RULES",
                    "#1e3a8a", "#eab308", Color.WHITE);
            retroBtn(btnSound, "SOUND FX: " + (sfx.enabled ? "ON" : "OFF"), "#1e3a8a", "#eab308", Color.WHITE);
        }

        if (showRules && !gameOver) drawRulesGrid();
    }

    void drawGameOverModal() {
        fr(ca("#060b16", 0.82), 0, 0, VW, VH);
        if (youWon && victoryCelebrationTimer > 0) drawVictoryConfetti();
        layoutMenu();
        pixelBox(panel.x, panel.y, panel.width, panel.height);

        double centerX = panel.getCenterX();
        if (youWon) {
            drawTrophyIcon((int) centerX, (int) panel.y + 13);
            PickleBallHomeScreen.PixelFont.drawCentered(
                    g, "MATCH COMPLETE", (int) centerX, (int) panel.y + 48, 4, 1, c("#facc15"));
            PickleBallHomeScreen.PixelFont.drawCentered(
                    g, getScoreText("FINAL SCORE: "),
                    (int) centerX, (int) panel.y + 91, 2, 1, c("#38bdf8"));
            PickleBallHomeScreen.PixelFont.drawCentered(
                    g, "CHAMPION!", (int) centerX, (int) panel.y + 119, 2, 1, c("#4ade80"));
            drawResultButton(btnHome, "HOME", "#1e3a8a", "#eab308");
            drawResultButton(btnPlay, "CONTINUE", "#15803d", "#fde047");
        } else {
            PickleBallHomeScreen.PixelFont.drawCentered(
                    g, "DEFEAT", (int) centerX, (int) panel.y + 56, 5, 1, c("#fb7185"));
            PickleBallHomeScreen.PixelFont.drawCentered(
                    g, getScoreText("FINAL SCORE: "),
                    (int) centerX, (int) panel.y + 108, 2, 1, c("#38bdf8"));
            PickleBallHomeScreen.PixelFont.drawCentered(
                    g, "KEEP TRAINING!", (int) centerX, (int) panel.y + 137, 2, 1, c("#cbd5e1"));
            drawResultButton(btnHome, "HOME", "#1e3a8a", "#eab308");
            drawResultButton(btnPlay, "PLAY AGAIN", "#1e3a8a", "#eab308");
        }
    }

    void drawVictoryConfetti() {
        for (VictoryConfetti piece : victoryConfetti) {
            double x = piece.x + Math.sin(animTime * 2.5 + piece.phase) * piece.sway;
            fr(piece.color, x, piece.y, piece.size, piece.size);
            fr(c("#0f172a"), x + piece.size, piece.y + piece.size / 2.0, 2, 2);
        }
    }

    void drawTrophyIcon(int centerX, int y) {
        fr("#facc15", centerX - 9, y, 18, 3);
        fr("#facc15", centerX - 12, y + 3, 24, 4);
        fr("#eab308", centerX - 10, y + 7, 20, 4);
        fr("#eab308", centerX - 7, y + 11, 14, 3);
        fr("#facc15", centerX - 3, y + 14, 6, 5);
        fr("#eab308", centerX - 8, y + 19, 16, 3);
        fr("#facc15", centerX - 11, y + 22, 22, 3);
        fr("#facc15", centerX - 18, y + 3, 6, 3);
        fr("#facc15", centerX - 21, y + 6, 6, 4);
        fr("#facc15", centerX + 12, y + 3, 6, 3);
        fr("#facc15", centerX + 15, y + 6, 6, 4);
    }

    void drawResultButton(Rectangle2D.Double bounds, String label, String background, String border) {
        fr("#000000", bounds.x, bounds.y + 4, bounds.width, bounds.height);
        fr(background, bounds.x, bounds.y, bounds.width, bounds.height);
        g.setColor(c(border));
        g.setStroke(new BasicStroke(3));
        g.draw(new Rectangle2D.Double(bounds.x + 1.5, bounds.y + 1.5, bounds.width - 3, bounds.height - 3));
        PickleBallHomeScreen.PixelFont.drawCentered(
                g, label, (int) bounds.getCenterX(), (int) bounds.y + 11, 3, 1, c("#f8fafc"));
    }

    void drawPauseMenu() {
        fr(ca("#060b16", 0.82), 0, 0, VW, VH);
        layoutPauseMenu();
        pixelBox(pausePanel.x, pausePanel.y, pausePanel.width, pausePanel.height);
        if (showPauseRules) {
            drawPauseRules();
            return;
        }
        double centerX = pausePanel.getCenterX();
        PickleBallHomeScreen.PixelFont.drawCentered(
                g, "MATCH MENU", (int) centerX, (int) pausePanel.y + 24, 5, 2,
                PickleBallHomeScreen.Palette.BALL_YELLOW);
        PickleBallHomeScreen.PixelFont.drawCentered(
                g, "MATCH PAUSED", (int) centerX, (int) pausePanel.y + 74, 3, 1,
                PickleBallHomeScreen.Palette.TEXT_MUTED);
        fr("#eab308", pausePanel.x + 36, pausePanel.y + 112, pausePanel.width - 72, 3);

        drawPauseButton(pauseResume, "RESUME");
        drawPauseButton(pauseRestart, "RESTART");
        drawPauseButton(pauseRules, "RULES");
        drawPauseButton(pauseSound, "SOUND FX: " + (sfx.enabled ? "ON" : "OFF"));
        drawPauseButton(pauseExit, "EXIT MATCH");
        PickleBallHomeScreen.PixelFont.drawCentered(
                g, "ESC: RESUME", (int) centerX, (int) (pausePanel.y + pausePanel.height - 28), 2, 1,
                PickleBallHomeScreen.Palette.TEXT_MUTED);
    }

    void drawPauseRules() {
        double centerX = pausePanel.getCenterX();
        PickleBallHomeScreen.PixelFont.drawCentered(
                g, "OFFICIAL PICKLEBALL RULES", (int) centerX, (int) pausePanel.y + 20, 5, 1,
                PickleBallHomeScreen.Palette.BALL_YELLOW);
        PickleBallHomeScreen.PixelFont.drawCentered(
                g, "SINGLES / FIRST TO 11 / WIN BY 2", (int) centerX, (int) pausePanel.y + 66, 2, 1,
                PickleBallHomeScreen.Palette.TEXT_MUTED);
        fr("#eab308", pausePanel.x + 32, pausePanel.y + 100, pausePanel.width - 64, 3);

        double x = pausePanel.x + 22;
        double cardWidth = (pausePanel.width - 56) / 2;
        drawRuleCards(x, pausePanel.y + 118, cardWidth, 112, 12, 10, 13, 15);
        drawPauseButton(pauseRulesBack, "BACK TO PAUSE");
        PickleBallHomeScreen.PixelFont.drawCentered(
                g, "ESC: BACK TO PAUSE MENU", (int) centerX,
                (int) (pausePanel.y + pausePanel.height - 26), 2, 1,
                PickleBallHomeScreen.Palette.TEXT_MUTED);
    }

    void drawPauseButton(Rectangle2D.Double bounds, String label) {
        fr("#000000", bounds.x + 6, bounds.y + 6, bounds.width, bounds.height);
        fr("#17243b", bounds.x, bounds.y, bounds.width, bounds.height);
        g.setColor(c("#eab308")); g.setStroke(new BasicStroke(3));
        g.draw(new Rectangle2D.Double(bounds.x + 1.5, bounds.y + 1.5, bounds.width - 3, bounds.height - 3));
        g.setColor(c("#334155")); g.setStroke(new BasicStroke(3));
        g.draw(new Rectangle2D.Double(bounds.x + 6, bounds.y + 6, bounds.width - 12, bounds.height - 12));
        int textScale = bounds.height < 52 ? 3 : 4;
        PickleBallHomeScreen.PixelFont.drawCentered(
                g, label, (int) bounds.getCenterX(),
                (int) bounds.getCenterY() - (7 * textScale) / 2, textScale, 1,
                PickleBallHomeScreen.Palette.TEXT_WHITE);
    }

    void retroBtn(Rectangle2D.Double r, String label, String bg, String border, Color fg) {
        fr("#000000", r.x, r.y + 4, r.width, r.height);
        fr(bg, r.x, r.y, r.width, r.height);
        g.setColor(c(border)); g.setStroke(new BasicStroke(3));
        g.draw(new Rectangle2D.Double(r.x + 1.5, r.y + 1.5, r.width - 3, r.height - 3));
        text(label, 13, fg, r.x + r.width / 2, r.y + r.height / 2 + 5, 1);
    }

    void drawRulesGrid() {
        double x0 = panel.x + 24, y0 = panel.y + 250, cw = (panel.width - 48 - 12) / 2, ch = 124, gap = 12;
        drawRuleCards(x0, y0, cw, ch, gap, 10, 13, 17);
    }

    void drawRuleCards(double x0, double y0, double cardWidth, double cardHeight,
            double columnGap, double rowGap, float textSize, double lineHeight) {
        for (int i = 0; i < RULE_CARDS.length; i++) {
            double x = x0 + (i % 2) * (cardWidth + columnGap);
            double y = y0 + (i / 2) * (cardHeight + rowGap);
            fr(ca("#0f172a", 0.95), x, y, cardWidth, cardHeight);
            g.setColor(c("#334155")); g.setStroke(new BasicStroke(2));
            g.draw(new Rectangle2D.Double(x + 1, y + 1, cardWidth - 2, cardHeight - 2));
            text(RULE_CARDS[i][0], textSize, c("#38bdf8"), x + 12, y + 22, 0);
            wrap(RULE_CARDS[i][1], textSize, c("#e2e8f0"), x + 12, y + 44, cardWidth - 24, lineHeight);
        }
    }
}
