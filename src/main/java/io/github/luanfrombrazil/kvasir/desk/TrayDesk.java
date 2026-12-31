package io.github.luanfrombrazil.kvasir.desk;

import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.application.Platform;

import java.awt.AWTException;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.Graphics2D;
import java.awt.MenuItem;
import java.awt.PopupMenu;
import java.awt.RenderingHints;
import java.awt.SystemTray;
import java.awt.Toolkit;
import java.awt.TrayIcon;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;

/** The app's icon in the system tray, where it stays with the window closed and shows its notifications. */
public final class TrayDesk implements Desk, AutoCloseable {

    private final TrayIcon icon;
    private volatile Runnable onNotice;

    private TrayDesk(TrayIcon icon) {
        this.icon = icon;
    }

    /** Null when the system has no tray. */
    public static TrayDesk install(Runnable open, Runnable quit) {
        if (!SystemTray.isSupported()) {
            return null;
        }
        SystemTray tray = SystemTray.getSystemTray();
        TrayIcon icon = new TrayIcon(image(tray.getTrayIconSize()), "Kvasir");
        TrayDesk desk = new TrayDesk(icon);
        icon.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getButton() == MouseEvent.BUTTON1) {
                    Platform.runLater(open);
                }
            }
        });
        // The click on a notification comes as the icon's action.
        icon.addActionListener(e -> {
            Runnable action = desk.onNotice;
            desk.onNotice = null;
            if (action != null) {
                Platform.runLater(action);
            }
        });
        MenuItem show = new MenuItem("Abrir");
        show.addActionListener(e -> Platform.runLater(open));
        MenuItem exit = new MenuItem("Sair");
        exit.addActionListener(e -> Platform.runLater(quit));
        PopupMenu menu = new PopupMenu();
        menu.add(show);
        menu.add(exit);
        icon.setPopupMenu(menu);
        try {
            tray.add(icon);
        } catch (AWTException e) {
            return null;
        }
        return desk;
    }

    private static BufferedImage image(Dimension size) {
        BufferedImage image = new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(Color.decode(Palette.hex(Palette.ACCENT)));
        int arc = size.width / 3;
        g.fillRoundRect(1, 1, size.width - 2, size.height - 2, arc, arc);
        g.dispose();
        return image;
    }

    @Override
    public void notice(String title, String text, Runnable open) {
        onNotice = open;
        EventQueue.invokeLater(() -> icon.displayMessage(title, text, TrayIcon.MessageType.NONE));
    }

    @Override
    public void sound() {
        Toolkit.getDefaultToolkit().beep();
    }

    @Override
    public void close() {
        SystemTray.getSystemTray().remove(icon);
    }
}
