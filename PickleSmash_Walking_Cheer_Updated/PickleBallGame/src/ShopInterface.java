import java.awt.*;
import java.awt.event.*;
import javax.swing.*;

/** Character shop. Rendered proportionally to the full window bounds. */
public class ShopInterface extends JPanel {
    private static final Color INK = new Color(0x14213D), COURT = new Color(0x1F5F8B),
            GRASS = new Color(0x2E8B57), BALL = new Color(0xD9F24B),
            CHALK = new Color(0xF4F7F2), CORAL = new Color(0xE4572E), GREY = new Color(0x7D8597);

    private final PlayerData data;
    private final ShopCharacter[] chars = ShopCharacter.SHOP_CHARACTERS;
    private final Runnable onBack;
    private final Runnable sync = this::repaint;
    private final Timer timer = new Timer(16, e -> tick());

    private enum Dialog { NONE, CONFIRM, NO_COINS }
    private Dialog dialog = Dialog.NONE;
    private Point mouse = new Point(-1, -1);
    private boolean pressed;
    private int selected;
    private float fade = 1f, slide = 0f;
    private String toast = "";
    private int toastTicks;

    public ShopInterface(PlayerData data, Runnable onBack) {
        this.data = data;
        this.onBack = onBack;
        setBackground(Color.BLACK);
        setOpaque(true);
        for (int i = 0; i < chars.length; i++)
            if (chars[i].id.equals(data.getEquipped())) selected = i;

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

    /** Opens the shop in the current window and restores its previous content on Back. */
    public static void open(JFrame frame, PlayerData data, Runnable onBack) {
        Container previousContent = frame.getContentPane();
        Rectangle previousBounds = frame.getBounds();
        int previousExtendedState = frame.getExtendedState();
        boolean previousResizable = frame.isResizable();
        boolean previousUndecorated = frame.isUndecorated();
        ShopInterface shop = new ShopInterface(data, () -> {
            frame.dispose();
            frame.setUndecorated(previousUndecorated);
            frame.setResizable(previousResizable);
            frame.setBounds(previousBounds);
            frame.setExtendedState(previousExtendedState);
            frame.setContentPane(previousContent);
            frame.setVisible(true);
            frame.revalidate();
            frame.repaint();
            previousContent.requestFocusInWindow();
            onBack.run();
        });
        Rectangle screenBounds = frame.getGraphicsConfiguration().getBounds();
        frame.dispose();
        frame.setUndecorated(true);
        frame.setResizable(true);
        frame.setBounds(screenBounds);
        frame.setContentPane(shop);
        frame.setVisible(true);
        frame.revalidate();
        frame.repaint();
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
        if (toastTicks > 0) toastTicks--;
        repaint();
    }

    private int scaled(int value) {
        return Math.max(1, (int) Math.round(value * layoutScale()));
    }

    private double layoutScale() {
        return Math.min(getWidth(), getHeight()) / 720.0;
    }

    private void move(MouseEvent e) {
        mouse = e.getPoint();
        boolean hand = false;
        Rectangle[] targets;
        Rectangle back = backButton();
        Rectangle category = categoryButton();
        Rectangle prev = previousButton();
        Rectangle next = nextButton();
        Rectangle buy = buyButton();
        Rectangle equip = equipButton();
        Rectangle yes = confirmButton();
        Rectangle no = cancelButton();
        Rectangle ok = okButton();
        if (dialog == Dialog.CONFIRM) {
            targets = new Rectangle[] { yes, no };
        } else if (dialog == Dialog.NO_COINS) {
            targets = new Rectangle[] { ok };
        } else {
            targets = new Rectangle[6 + chars.length];
            targets[0] = back;
            targets[1] = category;
            targets[2] = prev;
            targets[3] = next;
            targets[4] = buy;
            targets[5] = equip;
            for (int i = 0; i < chars.length; i++) {
                targets[6 + i] = thumb(i);
            }
        }
        for (Rectangle r : targets) hand |= r.contains(mouse);
        setCursor(Cursor.getPredefinedCursor(hand ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
    }

    private Rectangle thumb(int i) {
        int columns = 6;
        int gap = scaled(16);
        int margin = scaled(32);
        int width = (getWidth() - margin * 2 - gap * (columns - 1)) / columns;
        int height = scaled(84);
        int row = i / columns;
        int column = i % columns;
        int rowCount = Math.min(columns, chars.length - row * columns);
        int rowWidth = rowCount * width + (rowCount - 1) * gap;
        int startX = (getWidth() - rowWidth) / 2;
        int bottom = getHeight() - scaled(32);
        int y = bottom - (2 - row) * (height + gap);
        return new Rectangle(startX + column * (width + gap), y, width, height);
    }

    private Rectangle backButton() {
        return new Rectangle(scaled(32), scaled(18), scaled(170), scaled(48));
    }

    private Rectangle categoryButton() {
        return new Rectangle(scaled(32), scaled(82), scaled(240), scaled(42));
    }

    private Rectangle previousButton() {
        int width = scaled(90);
        int height = scaled(72);
        return new Rectangle(scaled(56), (getHeight() - height) / 2, width, height);
    }

    private Rectangle nextButton() {
        int width = scaled(90);
        int height = scaled(72);
        return new Rectangle(getWidth() - scaled(56) - width,
                (getHeight() - height) / 2, width, height);
    }

    private Rectangle buyButton() {
        int width = scaled(190);
        int height = scaled(52);
        return new Rectangle(getWidth() / 2 - width - scaled(20),
                scaled(425), width, height);
    }

    private Rectangle equipButton() {
        int width = scaled(190);
        int height = scaled(52);
        return new Rectangle(getWidth() / 2 + scaled(20),
                scaled(425), width, height);
    }

    private Rectangle confirmButton() {
        int width = scaled(190);
        int height = scaled(52);
        return new Rectangle(getWidth() / 2 - width - scaled(20),
                getHeight() / 2 - height / 2, width, height);
    }

    private Rectangle cancelButton() {
        int width = scaled(190);
        int height = scaled(52);
        return new Rectangle(getWidth() / 2 + scaled(20),
                getHeight() / 2 - height / 2, width, height);
    }

    private Rectangle okButton() {
        int width = scaled(190);
        int height = scaled(52);
        return new Rectangle(getWidth() / 2 - width / 2,
                getHeight() / 2 - height / 2, width, height);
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
        Rectangle back = backButton();
        Rectangle category = categoryButton();
        Rectangle prev = previousButton();
        Rectangle next = nextButton();
        Rectangle buy = buyButton();
        Rectangle equip = equipButton();
        Rectangle yes = confirmButton();
        Rectangle no = cancelButton();
        Rectangle ok = okButton();
        ShopCharacter c = chars[selected];
        if (dialog == Dialog.CONFIRM) {
            if (yes.contains(p)) {
                dialog = Dialog.NONE;
                try {
                    if (data.buy(c.id, c.price)) say("You bought " + c.name + "!");
                    else say("CHARACTER COULD NOT BE PURCHASED.");
                } catch (IllegalStateException ex) {
                    say("SHOP SAVE FAILED. PLEASE TRY AGAIN.");
                }
            } else if (no.contains(p)) dialog = Dialog.NONE;
            return;
        }
        if (dialog == Dialog.NO_COINS) {
            if (ok.contains(p)) dialog = Dialog.NONE;
            return;
        }
        if (back.contains(p)) onBack.run();
        else if (category.contains(p)) select(0);
        else if (prev.contains(p)) select(selected - 1);
        else if (next.contains(p)) select(selected + 1);
        else if (buy.contains(p) && !data.owns(c.id))
            dialog = data.getCoins() >= c.price ? Dialog.CONFIRM : Dialog.NO_COINS;
        else if (equip.contains(p) && data.owns(c.id) && !c.id.equals(data.getEquipped())) {
            try {
                data.equip(c.id);
                say(c.name + " is ready to play.");
            } catch (IllegalStateException ex) {
                say("SHOP SAVE FAILED. PLEASE TRY AGAIN.");
            }
        } else {
            for (int i = 0; i < chars.length; i++)
                if (thumb(i).contains(p)) select(i);
        }
    }

    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        int width = getWidth();
        int height = getHeight();
        g.clipRect(0, 0, width, height);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

        // Court background
        g.setColor(COURT);
        g.fillRect(0, 0, width, height);
        int courtLineY = Math.round(height * 0.611f);
        g.setColor(GRASS);
        g.fillRect(0, courtLineY, width, height - courtLineY);
        g.setColor(CHALK);
        g.fillRect(0, courtLineY, width, scaled(4));
        g.setColor(INK);
        g.fillRect(0, 0, width, scaled(72));

        text(g, "CHARACTER SHOP", width / 2, scaled(47), scaled(32), BALL);
        button(g, backButton(), "< BACK", CORAL, true);
        int currencyWidth = scaled(216);
        int currencyHeight = scaled(48);
        Rectangle currency = new Rectangle(width - scaled(32) - currencyWidth,
                scaled(18), currencyWidth, currencyHeight);
        box(g, currency, CHALK);
        g.setColor(new Color(0xFFC300));
        g.fillRect(currency.x + scaled(18), currency.y + scaled(13),
                scaled(24), scaled(24));
        text(g, data.getCoins() + " coins",
                currency.x + currency.width / 2 + scaled(20),
                currency.y + scaled(31), scaled(21), INK);
        button(g, categoryButton(), "CHARACTERS", BALL, true);
        if (toastTicks > 0) {
            text(g, toast, width / 2, scaled(105), scaled(20), CHALK);
        }

        // Preview panel
        ShopCharacter c = chars[selected];
        boolean owned = data.owns(c.id), equipped = c.id.equals(data.getEquipped());
        int previewX = scaled(180);
        int previewY = scaled(130);
        int previewWidth = width - previewX * 2;
        int previewHeight = scaled(285);
        Rectangle preview = new Rectangle(previewX, previewY, previewWidth, previewHeight);
        box(g, preview, equipped ? BALL : CHALK);
        Graphics2D inner = (Graphics2D) g.create();
        inner.clipRect(preview.x + scaled(6), preview.y + scaled(6),
                preview.width - scaled(12), preview.height - scaled(12));
        inner.translate((int) (slide * layoutScale()), 0);
        inner.setColor(COURT);
        int spriteWidth = scaled(320);
        int spriteHeight = scaled(250);
        int spriteX = preview.x + scaled(30);
        int spriteY = preview.y + (preview.height - spriteHeight) / 2;
        inner.fillRect(spriteX, spriteY, spriteWidth, spriteHeight);
        c.draw(inner, spriteX, spriteY, spriteWidth, spriteHeight);
        int detailX = preview.x + (int) (preview.width * 0.65);
        text(inner, c.name, detailX, preview.y + scaled(60), scaled(34), INK);
        inner.setFont(font(scaled(16)));
        int y = preview.y + scaled(115);
        int detailWidth = preview.x + preview.width - detailX - scaled(60);
        String line = "";
        for (String word : c.description.split(" ")) {
            String test = line.isEmpty() ? word : line + " " + word;
            if (inner.getFontMetrics().stringWidth(test) > detailWidth && !line.isEmpty()) {
                text(inner, line, detailX, y, scaled(18), INK);
                y += scaled(26);
                line = word;
            } else line = test;
        }
        text(inner, line, detailX, y, scaled(18), INK);
        text(inner, c.price == 0 ? "FREE" : c.price + " coins",
                detailX, preview.y + scaled(205), scaled(28), CORAL);
        if (owned) {
            Rectangle badge = new Rectangle(detailX - scaled(100),
                    preview.y + scaled(225), scaled(200), scaled(42));
            box(inner, badge, equipped ? BALL : GRASS);
            text(inner, equipped ? "* EQUIPPED" : "OWNED",
                    detailX, badge.y + scaled(28), scaled(20), equipped ? INK : CHALK);
        }
        inner.dispose();

        button(g, previousButton(), "<", BALL, true);
        button(g, nextButton(), ">", BALL, true);
        button(g, buyButton(), owned ? "OWNED" : "BUY", CORAL, !owned);
        button(g, equipButton(), equipped ? "EQUIPPED" : "EQUIP", BALL, owned && !equipped);

        // Thumbnails: every character, with owned and equipped markers
        for (int i = 0; i < chars.length; i++) {
            Rectangle r = thumb(i);
            boolean eq = chars[i].id.equals(data.getEquipped());
            box(g, r, i == selected ? CHALK : r.contains(mouse) && dialog == Dialog.NONE ? new Color(0xBDE0FE) : GREY);
            int thumbnailImageHeight = (int) (r.height * 0.60);
            chars[i].draw(g, r.x + scaled(10), r.y + scaled(4),
                    r.width - scaled(20), thumbnailImageHeight);
            String name = chars[i].name;
            int nameSize = scaled(12);
            if (g.getFontMetrics(font(nameSize)).stringWidth(name) > r.width - scaled(8)) {
                name = name.substring(0, Math.min(name.length(), 14)) + "...";
            }
            text(g, name, r.x + r.width / 2,
                    r.y + (int) (r.height * 0.77), nameSize, INK);
            String tag = eq ? "EQUIPPED" : data.owns(chars[i].id) ? "OWNED" : chars[i].price + "c";
            if (eq) {
                g.setColor(BALL);
                g.fillRect(r.x + scaled(4), r.y + (int) (r.height * 0.81),
                        r.width - scaled(8), scaled(12));
            }
            text(g, tag, r.x + r.width / 2,
                    r.y + (int) (r.height * 0.94), scaled(11), INK);
        }

        if (dialog != Dialog.NONE) {
            g.setColor(new Color(0, 0, 0, 170));
            g.fillRect(0, 0, width, height);
            int dialogWidth = scaled(500);
            int dialogHeight = scaled(250);
            Rectangle dialogPanel = new Rectangle(
                    (width - dialogWidth) / 2, (height - dialogHeight) / 2,
                    dialogWidth, dialogHeight);
            box(g, dialogPanel, CHALK);
            int dialogCenterX = dialogPanel.x + dialogPanel.width / 2;
            int dialogTitleY = dialogPanel.y + scaled(65);
            int dialogMessageY = dialogPanel.y + scaled(115);
            if (dialog == Dialog.CONFIRM) {
                text(g, "Buy " + c.name + "?", dialogCenterX, dialogTitleY, scaled(30), INK);
                text(g, "This will spend " + c.price + " coins.",
                        dialogCenterX, dialogMessageY, scaled(22), INK);
                button(g, confirmButton(), "CONFIRM", BALL, true);
                button(g, cancelButton(), "CANCEL", CORAL, true);
            } else {
                text(g, "Not enough coins", dialogCenterX, dialogTitleY, scaled(30), CORAL);
                text(g, "You need " + (c.price - data.getCoins()) + " more for " + c.name + ".",
                        dialogCenterX, dialogMessageY, scaled(22), INK);
                button(g, okButton(), "OK", BALL, true);
            }
        }

        if (fade > 0) {
            g.setColor(new Color(0f, 0f, 0f, fade));
            g.fillRect(0, 0, width, height);
        }
        g.dispose();
    }

    private static Font font(int size) { return new Font(Font.MONOSPACED, Font.BOLD, size); }

    private void text(Graphics2D g, String s, int cx, int baseline, int size, Color color) {
        g.setFont(font(size));
        g.setColor(color);
        g.drawString(s, cx - g.getFontMetrics().stringWidth(s) / 2, baseline);
    }

    /** Pixel-style box: hard shadow, dark border, flat fill. */
    private void box(Graphics2D g, Rectangle r, Color fill) {
        int shadow = scaled(5);
        int border = scaled(4);
        g.setColor(new Color(0, 0, 0, 90));
        g.fillRect(r.x + shadow, r.y + shadow, r.width, r.height);
        g.setColor(INK);
        g.fillRect(r.x, r.y, r.width, r.height);
        g.setColor(fill);
        g.fillRect(r.x + border, r.y + border,
                r.width - border * 2, r.height - border * 2);
    }

    private void button(Graphics2D g, Rectangle r, String label, Color color, boolean enabled) {
        boolean modalButton = r.equals(confirmButton())
                || r.equals(cancelButton()) || r.equals(okButton());
        boolean hover = enabled && r.contains(mouse) && (dialog == Dialog.NONE || modalButton);
        int shift = hover ? (pressed ? scaled(3) : -scaled(2)) : 0;
        Rectangle d = new Rectangle(r.x, r.y + shift, r.width, r.height);
        box(g, d, !enabled ? GREY : hover ? color.brighter() : color);
        text(g, label, d.x + d.width / 2,
                d.y + d.height / 2 + scaled(7), scaled(20), INK);
    }

    /** Run this file alone to test the shop. */
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame f = new JFrame("Pickle Smash - Shop");
            f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            f.setContentPane(new ShopInterface(PlayerData.get(), f::dispose));
            f.pack();
            f.setLocationRelativeTo(null);
            f.setVisible(true);
        });
    }
}
