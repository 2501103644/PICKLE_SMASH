import java.awt.*;
import java.awt.event.*;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import javax.swing.*;

/** Character shop. Drawn on a 960x540 canvas that scales to fit any window size. */
public class ShopInterface extends JPanel {
    private static final int W = 960, H = 540;
    private static final Color INK = new Color(0x101A35);
    private static final Color BACKGROUND = new Color(0x11182D);
    private static final Color PANEL = new Color(0x151F42);
    private static final Color CARD = new Color(0x263A70);
    private static final Color RED = new Color(0xD9362B);
    private static final Color GOLD = new Color(0xFFC928);
    private static final Color GREEN = new Color(0x218452);
    private static final Color GREEN_BRIGHT = new Color(0x49D18A);
    private static final Color CHALK = new Color(0xF4F7F2);
    private static final Color MUTED = new Color(0xA7B4D3);
    private static final Color DARK_TAG = new Color(0x14213D);

    private static final int GRID_X = 328;
    private static final int GRID_Y = 100;
    private static final int CARD_WIDTH = 146;
    private static final int CARD_HEIGHT = 126;
    private static final int CARD_GAP = 10;
    private static final Rectangle PREVIEW_PANEL = new Rectangle(18, 88, 286, 430);

    private final PlayerData data;
    private final ShopCharacter[] chars = ShopCharacter.ALL;
    private final BufferedImage trainingCourtBackground;
    private final Runnable onBack;
    private final Runnable onEquipped;
    private final boolean femalePlayerSelected;
    private final Runnable sync = this::repaint;
    private final Timer timer = new Timer(16, e -> tick());

    private final Rectangle back = new Rectangle(18, 14, 126, 42);
    private final Rectangle action = new Rectangle(36, 456, 250, 46);
    private final Rectangle yes = new Rectangle(310, 300, 160, 44);
    private final Rectangle no = new Rectangle(490, 300, 160, 44);

    private enum Dialog { NONE, CONFIRM }
    private Dialog dialog = Dialog.NONE;
    private Point mouse = new Point(-1, -1);
    private boolean pressed;
    private int selected;
    private float fade = 1f, slide = 0f;
    private double animationTime;
    private String toast = "";
    private int toastTicks;

    public ShopInterface(PlayerData data, Runnable onBack, Runnable onEquipped) {
        this(data, onBack, onEquipped, false);
    }

    public ShopInterface(PlayerData data, Runnable onBack, Runnable onEquipped,
                         boolean femalePlayerSelected) {
        this.data = data;
        this.onBack = onBack;
        this.onEquipped = onEquipped;
        this.femalePlayerSelected = femalePlayerSelected;
        trainingCourtBackground = AssetLoader.loadImage("trainingcourt");
        if (trainingCourtBackground == null) {
            throw new IllegalStateException("Could not load assets/trainingcourt.png");
        }
        setPreferredSize(new Dimension(W, H));
        setBackground(Color.BLACK);
        synchronizeEquippedCharacter();
        selectInitialCharacter();

        MouseAdapter m = new MouseAdapter() {
            @Override public void mouseMoved(MouseEvent e) { move(e); }
            @Override public void mouseDragged(MouseEvent e) { move(e); }
            @Override public void mouseExited(MouseEvent e) { mouse = new Point(-1, -1); }
            @Override public void mousePressed(MouseEvent e) {
                move(e);
                pressed = SwingUtilities.isLeftMouseButton(e);
            }
            @Override public void mouseReleased(MouseEvent e) {
                move(e);
                if (pressed) click(mouse);
                pressed = false;
                repaint();
            }
        };
        addMouseListener(m);
        addMouseMotionListener(m);
    }

    /** Opens the shop inside the game window; Back restores the map exactly as it was. */
    public static void open(JFrame frame, PlayerData data, Runnable onBack, Runnable onEquipped) {
        open(frame, data, onBack, onEquipped, false);
    }

    public static void open(JFrame frame, PlayerData data, Runnable onBack, Runnable onEquipped,
                            boolean femalePlayerSelected) {
        Container menu = frame.getContentPane();
        ShopInterface shop = new ShopInterface(data, () -> {
            frame.setContentPane(menu);
            frame.revalidate();
            frame.repaint();
            menu.requestFocusInWindow();
            onBack.run();
        }, onEquipped, femalePlayerSelected);
        shop.setPreferredSize(menu.getSize());
        frame.setContentPane(shop);
        frame.revalidate();
        frame.repaint();
        shop.requestFocusInWindow();
    }

    private void synchronizeEquippedCharacter() {
        ShopCharacter equipped = ShopCharacter.byId(data.getEquipped());
        if (equipped.female == femalePlayerSelected) return;

        for (ShopCharacter character : chars) {
            if (character.female != femalePlayerSelected || !data.owns(character.id)) continue;
            try {
                data.equip(character.id);
            } catch (IllegalStateException ex) {
                say("Could not save the matching character.");
                return;
            }
            onEquipped.run();
            say(character.name + " equipped for your "
                    + (femalePlayerSelected ? "female" : "male") + " profile.");
            return;
        }
    }

    private void selectInitialCharacter() {
        int firstMatchingCharacter = -1;
        for (int i = 0; i < chars.length; i++) {
            ShopCharacter character = chars[i];
            if (character.id.equals(data.getEquipped())) {
                selected = i;
                return;
            }
            if (firstMatchingCharacter < 0 && character.female == femalePlayerSelected) {
                firstMatchingCharacter = i;
            }
        }
        if (firstMatchingCharacter >= 0) selected = firstMatchingCharacter;
    }

    @Override public void addNotify() {
        super.addNotify();
        data.addListener(sync);
        timer.start();
    }

    @Override public void removeNotify() {
        timer.stop();
        data.removeListener(sync);
        super.removeNotify();
    }

    private void tick() {
        fade = Math.max(0f, fade - 0.07f);
        slide *= 0.8f;
        animationTime += 0.016;
        if (toastTicks > 0) toastTicks--;
        repaint();
    }

    private double scale() { return Math.min(getWidth() / (double) W, getHeight() / (double) H); }

    private AffineTransform view() {
        double s = scale();
        AffineTransform t = AffineTransform.getTranslateInstance((getWidth() - W * s) / 2, (getHeight() - H * s) / 2);
        t.scale(s, s);
        return t;
    }

    private void move(MouseEvent e) {
        try {
            Point2D p = view().inverseTransform(e.getPoint(), null);
            mouse = new Point((int) p.getX(), (int) p.getY());
        } catch (Exception ex) {
            mouse = new Point(-1, -1);
        }
        boolean hand;
        if (dialog == Dialog.CONFIRM) {
            hand = yes.contains(mouse) || no.contains(mouse);
        } else {
            hand = back.contains(mouse) || action.contains(mouse) && canActivateAction();
            for (int i = 0; i < chars.length; i++) {
                hand |= slot(i).contains(mouse);
            }
        }
        setCursor(Cursor.getPredefinedCursor(hand ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
    }

    private Rectangle slot(int i) {
        int column = i % 4;
        int row = i / 4;
        return new Rectangle(
                GRID_X + column * (CARD_WIDTH + CARD_GAP),
                GRID_Y + row * (CARD_HEIGHT + CARD_GAP),
                CARD_WIDTH, CARD_HEIGHT);
    }

    private boolean canActivateAction() {
        ShopCharacter character = chars[selected];
        return !character.id.equals(data.getEquipped())
                && (data.owns(character.id) || data.getCoins() >= character.price);
    }

    private void select(int i) {
        int target = Math.floorMod(i, chars.length);
        if (target == selected) return;
        slide = i > selected ? 60 : -60;
        selected = target;
    }

    private void say(String text) {
        toast = text;
        toastTicks = 150;
    }

    private void click(Point p) {
        ShopCharacter c = chars[selected];
        if (dialog == Dialog.CONFIRM) {
            if (yes.contains(p)) {
                dialog = Dialog.NONE;
                try {
                    if (data.buy(c.id, c.price)) {
                        say("You bought " + c.name + "!");
                    } else {
                        say("Purchase is no longer available.");
                    }
                } catch (IllegalStateException ex) {
                    say("Could not save your purchase.");
                }
            } else if (no.contains(p)) dialog = Dialog.NONE;
            return;
        }
        if (back.contains(p)) onBack.run();
        else if (action.contains(p) && canActivateAction()) {
            if (!data.owns(c.id)) {
                dialog = Dialog.CONFIRM;
                return;
            }
            try {
                data.equip(c.id);
                onEquipped.run();
                say(c.name + " is ready to play.");
            } catch (IllegalStateException ex) {
                say("Could not save your character.");
            }
        } else {
            for (int i = 0; i < chars.length; i++)
                if (slot(i).contains(p)) select(i);
        }
    }

    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        g.transform(view());
        g.clipRect(0, 0, W, H);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

        g.setColor(BACKGROUND);
        g.fillRect(0, 0, W, H);
        g.setColor(RED);
        g.fillRect(0, 0, W, 76);
        g.setColor(GOLD);
        g.fillRect(0, 72, W, 4);

        button(g, back, "< BACK", CHALK, true);
        text(g, "CHARACTER SHOP", W / 2, 49, 30, GOLD);
        drawCoinBalance(g);
        if (toastTicks > 0) text(g, toast, GRID_X + 307, 92, 12, CHALK);

        drawPreview(g, chars[selected]);
        for (int i = 0; i < chars.length; i++) {
            drawCharacterCard(g, i);
        }
        drawCollectionCard(g);

        if (dialog != Dialog.NONE) {
            g.setColor(new Color(0, 0, 0, 170));
            g.fillRect(0, 0, W, H);
            ShopCharacter character = chars[selected];
            box(g, new Rectangle(240, 164, 480, 212), CHALK);
            text(g, "BUY " + character.name + "?", 480, 218, 26, INK);
            text(g, "This will spend " + character.price + " coins.", 480, 258, 18, INK);
            button(g, yes, "CONFIRM", GOLD, true);
            button(g, no, "CANCEL", RED, true);
        }

        if (fade > 0) {
            g.setColor(new Color(0f, 0f, 0f, fade));
            g.fillRect(0, 0, W, H);
        }
        g.dispose();
    }

    private void drawCoinBalance(Graphics2D g) {
        Rectangle balance = new Rectangle(778, 14, 164, 44);
        box(g, balance, INK);
        g.setColor(GOLD);
        g.fillOval(balance.x + 13, balance.y + 12, 20, 20);
        g.setColor(new Color(0xE99B1C));
        g.fillOval(balance.x + 18, balance.y + 17, 10, 10);
        text(g, Long.toString(data.getCoins()), balance.x + 105, balance.y + 29, 18, CHALK);
    }

    private void drawPreview(Graphics2D g, ShopCharacter character) {
        box(g, PREVIEW_PANEL, GOLD);
        g.setColor(PANEL);
        g.fillRect(PREVIEW_PANEL.x + 4, PREVIEW_PANEL.y + 4,
                PREVIEW_PANEL.width - 8, PREVIEW_PANEL.height - 8);
        Rectangle court = new Rectangle(
                PREVIEW_PANEL.x + 4, PREVIEW_PANEL.y + 4,
                PREVIEW_PANEL.width - 8, 238);
        Graphics2D background = (Graphics2D) g.create();
        background.clip(court);
        double backgroundScale = Math.max(
                court.width / (double) trainingCourtBackground.getWidth(),
                court.height / (double) trainingCourtBackground.getHeight());
        int backgroundWidth = (int) Math.round(trainingCourtBackground.getWidth() * backgroundScale);
        int backgroundHeight = (int) Math.round(trainingCourtBackground.getHeight() * backgroundScale);
        background.drawImage(trainingCourtBackground,
                court.x + (court.width - backgroundWidth) / 2,
                court.y + (court.height - backgroundHeight) / 2,
                backgroundWidth, backgroundHeight, null);
        background.dispose();

        Graphics2D preview = (Graphics2D) g.create();
        preview.clipRect(PREVIEW_PANEL.x + 4, PREVIEW_PANEL.y + 4,
                PREVIEW_PANEL.width - 8, 238);
        preview.translate(0, Math.sin(animationTime * 2.2) * 3.0);
        preview.translate((int) slide, 0);
        character.draw(preview, new Rectangle(
                PREVIEW_PANEL.x + 48, PREVIEW_PANEL.y + 12, 190, 228));
        preview.dispose();

        boolean owned = data.owns(character.id);
        boolean equipped = character.id.equals(data.getEquipped());
        if (!owned) {
            drawLockIcon(g,
                    PREVIEW_PANEL.x + PREVIEW_PANEL.width - 44,
                    PREVIEW_PANEL.y + 60, 32);
        }
        String details;
        if (equipped) {
            details = "CURRENTLY EQUIPPED";
        } else if (owned) {
            details = "OWNED - READY TO EQUIP";
        } else if (data.getCoins() >= character.price) {
            details = "BALANCE AFTER: " + (data.getCoins() - character.price) + " COINS";
        } else {
            details = "NEED " + (character.price - data.getCoins()) + " MORE COINS";
        }
        text(g, character.name.toUpperCase(), PREVIEW_PANEL.x + PREVIEW_PANEL.width / 2,
                PREVIEW_PANEL.y + 282, 25, CHALK);
        text(g, details, PREVIEW_PANEL.x + PREVIEW_PANEL.width / 2,
                PREVIEW_PANEL.y + 311, 11, GOLD);

        boolean enabled = canActivateAction();
        Color actionColor = enabled
                ? (data.owns(character.id) ? GREEN_BRIGHT : GOLD)
                : INK;
        button(g, action, getActionLabel(character), actionColor, enabled);
    }

    private String getActionLabel(ShopCharacter character) {
        if (character.id.equals(data.getEquipped())) {
            return "EQUIPPED";
        }
        if (data.owns(character.id)) {
            return "EQUIP";
        }
        if (data.getCoins() >= character.price) {
            return character.price == 0 ? "BUY - FREE" : "BUY - " + character.price;
        }
        return "LOCKED - NEED " + (character.price - data.getCoins());
    }

    private void drawCharacterCard(Graphics2D g, int index) {
        Rectangle r = slot(index);
        ShopCharacter character = chars[index];
        boolean isSelected = index == selected;
        boolean owned = data.owns(character.id);
        boolean equipped = character.id.equals(data.getEquipped());
        boolean affordable = data.getCoins() >= character.price;

        g.setColor(isSelected ? GOLD : owned ? GREEN_BRIGHT : INK);
        g.fillRect(r.x, r.y, r.width, r.height);
        g.setColor(owned ? GREEN : CARD);
        g.fillRect(r.x + 3, r.y + 3, r.width - 6, r.height - 6);
        if (!isSelected && !owned && r.contains(mouse) && dialog == Dialog.NONE) {
            g.setColor(new Color(255, 255, 255, 18));
            g.fillRect(r.x + 3, r.y + 3, r.width - 6, r.height - 6);
        }

        character.draw(g, new Rectangle(r.x + 10, r.y + 5, r.width - 20, 78));
        if (!owned) {
            drawLockIcon(g, r.x + r.width - 19, r.y + 68, 18);
        }
        text(g, character.name, r.x + r.width / 2, r.y + 94, 12, CHALK);

        Rectangle tag = new Rectangle(r.x + 8, r.y + 99, r.width - 16, 19);
        Color tagColor = owned ? GREEN_BRIGHT : affordable ? GOLD : DARK_TAG;
        g.setColor(tagColor);
        g.fillRect(tag.x, tag.y, tag.width, tag.height);
        String label = equipped ? "EQUIPPED"
                : owned ? "OWNED"
                        : character.price == 0 ? "FREE" : character.price + " COINS";
        text(g, label, r.x + r.width / 2, tag.y + 14, 9, owned ? INK : affordable ? INK : MUTED);
    }

    private void drawCollectionCard(Graphics2D g) {
        Rectangle r = slot(chars.length);
        int collected = 0;
        for (ShopCharacter character : chars) {
            if (data.owns(character.id)) {
                collected++;
            }
        }
        g.setColor(new Color(0x334574));
        for (int x = r.x; x < r.x + r.width; x += 10) {
            g.fillRect(x, r.y, 5, 3);
            g.fillRect(x, r.y + r.height - 3, 5, 3);
        }
        for (int y = r.y; y < r.y + r.height; y += 10) {
            g.fillRect(r.x, y, 3, 5);
            g.fillRect(r.x + r.width - 3, y, 3, 5);
        }
        text(g, "COLLECTED", r.x + r.width / 2, r.y + 49, 10, MUTED);
        text(g, collected + " / " + chars.length,
                r.x + r.width / 2, r.y + 83, 24, GOLD);
    }

    private void drawLockIcon(Graphics2D g, int centerX, int centerY, int size) {
        Graphics2D lock = (Graphics2D) g.create();
        lock.setComposite(AlphaComposite.SrcOver.derive(0.48f));

        int bodyWidth = size;
        int bodyHeight = Math.max(8, size * 2 / 3);
        int bodyX = centerX - bodyWidth / 2;
        int bodyY = centerY - bodyHeight / 3;
        int shackleWidth = Math.max(8, size * 3 / 5);
        int shackleHeight = Math.max(8, size * 3 / 5);
        int shackleX = centerX - shackleWidth / 2;
        int shackleY = bodyY - shackleHeight / 2;

        lock.setColor(CHALK);
        lock.setStroke(new BasicStroke(Math.max(1.5f, size / 9.0f)));
        lock.drawArc(shackleX, shackleY, shackleWidth, shackleHeight, 0, 180);
        lock.setColor(GOLD);
        lock.fillRoundRect(bodyX, bodyY, bodyWidth, bodyHeight,
                Math.max(3, size / 5), Math.max(3, size / 5));
        lock.setColor(INK);
        lock.drawRoundRect(bodyX, bodyY, bodyWidth, bodyHeight,
                Math.max(3, size / 5), Math.max(3, size / 5));
        lock.fillOval(centerX - Math.max(1, size / 12),
                bodyY + bodyHeight / 4, Math.max(2, size / 6), Math.max(2, size / 6));
        lock.fillRect(centerX - 1, bodyY + bodyHeight / 2, 2, bodyHeight / 4);
        lock.dispose();
    }

    private static Font font(int size) { return new Font(Font.MONOSPACED, Font.BOLD, size); }

    private void text(Graphics2D g, String s, int cx, int baseline, int size, Color color) {
        g.setFont(font(size));
        g.setColor(color);
        g.drawString(s, cx - g.getFontMetrics().stringWidth(s) / 2, baseline);
    }

    /** Pixel-style box: hard shadow, dark border, flat fill. */
    private void box(Graphics2D g, Rectangle r, Color fill) {
        g.setColor(new Color(0, 0, 0, 90));
        g.fillRect(r.x + 5, r.y + 5, r.width, r.height);
        g.setColor(INK);
        g.fillRect(r.x, r.y, r.width, r.height);
        g.setColor(fill);
        g.fillRect(r.x + 4, r.y + 4, r.width - 8, r.height - 8);
    }

    private void button(Graphics2D g, Rectangle r, String label, Color color, boolean enabled) {
        boolean modalButton = r == yes || r == no;
        boolean hover = enabled && r.contains(mouse) && (dialog == Dialog.NONE || modalButton);
        int shift = hover ? (pressed ? 3 : -2) : 0;
        Rectangle d = new Rectangle(r.x, r.y + shift, r.width, r.height);
        box(g, d, !enabled ? DARK_TAG : hover ? color.brighter() : color);
        int textSize = 20;
        while (textSize > 9) {
            g.setFont(font(textSize));
            if (g.getFontMetrics().stringWidth(label) <= d.width - 16) {
                break;
            }
            textSize--;
        }
        text(g, label, d.x + d.width / 2, d.y + d.height / 2 + textSize / 3,
                textSize, enabled ? INK : MUTED);
    }

    /** Run this file alone to test the shop. */
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame f = new JFrame("Pickle Smash - Shop");
            f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            PlayerData data = new PlayerData(new PlayerProgress(), new ProgressSaveManager());
            f.setContentPane(new ShopInterface(data, f::dispose, () -> { }));
            f.pack();
            f.setLocationRelativeTo(null);
            f.setVisible(true);
        });
    }
}
