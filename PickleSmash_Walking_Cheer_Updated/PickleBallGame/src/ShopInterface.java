import java.awt.*;
import java.awt.event.*;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import javax.swing.*;

/** Character shop. Drawn on a 960x540 canvas that scales to fit any window size. */
public class ShopInterface extends JPanel {
    private static final int W = 960, H = 540;
    private static final Color INK = new Color(0x14213D), COURT = new Color(0x1F5F8B),
            GRASS = new Color(0x2E8B57), BALL = new Color(0xD9F24B),
            CHALK = new Color(0xF4F7F2), CORAL = new Color(0xE4572E), GREY = new Color(0x7D8597);

    private final PlayerData data;
    private final ShopCharacter[] chars = ShopCharacter.ALL;
    private final Runnable onBack;
    private final Runnable onEquipped;
    private final Runnable sync = this::repaint;
    private final Timer timer = new Timer(16, e -> tick());

    private final Rectangle back = new Rectangle(20, 16, 130, 44);
    private final Rectangle buy = new Rectangle(40, 458, 170, 44);
    private final Rectangle equip = new Rectangle(225, 458, 170, 44);
    private final Rectangle yes = new Rectangle(310, 310, 160, 46);
    private final Rectangle no = new Rectangle(490, 310, 160, 46);
    private final Rectangle ok = new Rectangle(400, 310, 160, 46);

    private enum Dialog { NONE, CONFIRM, NO_COINS }
    private Dialog dialog = Dialog.NONE;
    private Point mouse = new Point(-1, -1);
    private boolean pressed;
    private int selected;
    private float fade = 1f, slide = 0f;
    private String toast = "";
    private int toastTicks;

    public ShopInterface(PlayerData data, Runnable onBack, Runnable onEquipped) {
        this.data = data;
        this.onBack = onBack;
        this.onEquipped = onEquipped;
        setPreferredSize(new Dimension(W, H));
        setBackground(Color.BLACK);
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

    /** Opens the shop inside the game window; Back restores the map exactly as it was. */
    public static void open(JFrame frame, PlayerData data, Runnable onBack, Runnable onEquipped) {
        Container menu = frame.getContentPane();
        ShopInterface shop = new ShopInterface(data, () -> {
            frame.setContentPane(menu);
            frame.revalidate();
            frame.repaint();
            menu.requestFocusInWindow();
            onBack.run();
        }, onEquipped);
        shop.setPreferredSize(menu.getSize());
        frame.setContentPane(shop);
        frame.revalidate();
        frame.repaint();
        shop.requestFocusInWindow();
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
        boolean hand = false;
        Rectangle[] targets = dialog == Dialog.CONFIRM ? new Rectangle[]{yes, no}
                : dialog == Dialog.NO_COINS ? new Rectangle[]{ok}
                : new Rectangle[]{back, buy, equip,
                        slot(0), slot(1), slot(2), slot(3), slot(4), slot(5),
                        slot(6), slot(7), slot(8), slot(9), slot(10)};
        for (Rectangle r : targets) hand |= r.contains(mouse);
        setCursor(Cursor.getPredefinedCursor(hand ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
    }

    private Rectangle slot(int i) {
        int column = i % 4;
        int row = i / 4;
        return new Rectangle(430 + column * 126, 90 + row * 126, 116, 116);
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
                    if (data.buy(c.id, c.price)) say("You bought " + c.name + "!");
                } catch (IllegalStateException ex) {
                    say("Could not save your purchase.");
                }
            } else if (no.contains(p)) dialog = Dialog.NONE;
            return;
        }
        if (dialog == Dialog.NO_COINS) {
            if (ok.contains(p)) dialog = Dialog.NONE;
            return;
        }
        if (back.contains(p)) onBack.run();
        else if (buy.contains(p) && !data.owns(c.id))
            dialog = data.getCoins() >= c.price ? Dialog.CONFIRM : Dialog.NO_COINS;
        else if (equip.contains(p) && data.owns(c.id) && !c.id.equals(data.getEquipped())) {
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

        g.setColor(COURT);
        g.fillRect(0, 0, W, H);
        g.setColor(GRASS);
        g.fillRect(0, 440, W, 100);
        g.setColor(CHALK);
        g.fillRect(0, 440, W, 4);
        g.setColor(INK);
        g.fillRect(0, 0, W, 72);

        text(g, "CHARACTER SHOP", W / 2, 47, 32, BALL);
        button(g, back, "< BACK", CORAL, true);
        box(g, new Rectangle(760, 16, 180, 44), CHALK);
        g.setColor(new Color(0xFFC300));
        g.fillRect(774, 28, 20, 20);
        text(g, data.getCoins() + " coins", 868, 45, 18, INK);
        if (toastTicks > 0) text(g, toast, 580, 105, 20, CHALK);

        ShopCharacter c = chars[selected];
        boolean owned = data.owns(c.id), equipped = c.id.equals(data.getEquipped());
        box(g, new Rectangle(30, 90, 380, 350), equipped ? BALL : CHALK);
        Graphics2D inner = (Graphics2D) g.create();
        inner.clipRect(36, 96, 368, 338);
        inner.translate((int) slide, 0);
        c.draw(inner, new Rectangle(50, 108, 340, 250));
        text(inner, c.name, 220, 389, 26, INK);
        text(inner, c.price == 0 ? "FREE" : c.price + " coins", 220, 421, 20, CORAL);
        inner.dispose();

        button(g, buy, owned ? "OWNED" : "BUY", CORAL, !owned);
        button(g, equip, equipped ? "EQUIPPED" : "EQUIP", BALL, owned && !equipped);

        for (int i = 0; i < chars.length; i++) {
            Rectangle r = slot(i);
            boolean eq = chars[i].id.equals(data.getEquipped());
            boolean isOwned = data.owns(chars[i].id);
            box(g, r, i == selected ? BALL : r.contains(mouse) && dialog == Dialog.NONE
                    ? new Color(0xBDE0FE) : isOwned ? GRASS : GREY);
            chars[i].draw(g, new Rectangle(r.x + 8, r.y + 8, r.width - 16, r.height - 38));
            text(g, chars[i].name, r.x + r.width / 2, r.y + r.height - 24, 11, INK);
            String tag = eq ? "EQUIPPED" : isOwned ? "OWNED" : chars[i].price + " COINS";
            if (eq) {
                g.setColor(BALL);
                g.fillRect(r.x + 4, r.y + r.height - 18, r.width - 8, 14);
            }
            text(g, tag, r.x + r.width / 2, r.y + r.height - 7, 9, INK);
        }

        if (dialog != Dialog.NONE) {
            g.setColor(new Color(0, 0, 0, 170));
            g.fillRect(0, 0, W, H);
            box(g, new Rectangle(240, 160, 480, 220), CHALK);
            if (dialog == Dialog.CONFIRM) {
                text(g, "Buy " + c.name + "?", 480, 215, 26, INK);
                text(g, "This will spend " + c.price + " coins.", 480, 260, 18, INK);
                button(g, yes, "CONFIRM", BALL, true);
                button(g, no, "CANCEL", CORAL, true);
            } else {
                text(g, "Not enough coins", 480, 215, 26, CORAL);
                text(g, "You need " + (c.price - data.getCoins()) + " more for " + c.name + ".", 480, 260, 18, INK);
                button(g, ok, "OK", BALL, true);
            }
        }

        if (fade > 0) {
            g.setColor(new Color(0f, 0f, 0f, fade));
            g.fillRect(0, 0, W, H);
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
        g.setColor(new Color(0, 0, 0, 90));
        g.fillRect(r.x + 5, r.y + 5, r.width, r.height);
        g.setColor(INK);
        g.fillRect(r.x, r.y, r.width, r.height);
        g.setColor(fill);
        g.fillRect(r.x + 4, r.y + 4, r.width - 8, r.height - 8);
    }

    private void button(Graphics2D g, Rectangle r, String label, Color color, boolean enabled) {
        boolean modalButton = r == yes || r == no || r == ok;
        boolean hover = enabled && r.contains(mouse) && (dialog == Dialog.NONE || modalButton);
        int shift = hover ? (pressed ? 3 : -2) : 0;
        Rectangle d = new Rectangle(r.x, r.y + shift, r.width, r.height);
        box(g, d, !enabled ? GREY : hover ? color.brighter() : color);
        text(g, label, d.x + d.width / 2, d.y + d.height / 2 + 7, 20, INK);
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
