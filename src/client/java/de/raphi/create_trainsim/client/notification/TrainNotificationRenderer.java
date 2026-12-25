package de.raphi.create_trainsim.client.notification;

import de.raphi.create_trainsim.notification.NotificationQueue;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Util;

public final class TrainNotificationRenderer {
    private static final NotificationQueue<TrainNotification> QUEUE = new NotificationQueue<>();
    private static final int PANEL_HEIGHT = 29;
    private static final int ROW_HEIGHT = 33;
    private static final int EDGE = 8;

    private TrainNotificationRenderer() {
    }

    public static void register() {
        HudRenderCallback.EVENT.register((context, tickDelta) -> render(context));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> QUEUE.clear());
    }

    static void show(String id, TrainNotification notification) {
        if (!TrainNotificationConfig.ENABLED.get()) return;
        QUEUE.add(id, notification, Util.getMeasuringTimeMs(), TrainNotificationConfig.DURATION_MS.get(),
            TrainNotificationConfig.ANIMATION_MS.get(), TrainNotificationConfig.MAX_VISIBLE.get(),
            TrainNotificationConfig.MERGE_REPEATED.get());
    }

    private static void render(DrawContext context) {
        if (QUEUE.isEmpty()) return;
        if (!TrainNotificationConfig.ENABLED.get()) {
            QUEUE.clear();
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        int width = client.getWindow().getScaledWidth();
        int height = client.getWindow().getScaledHeight();
        int top = Math.max(EDGE, Math.min(height - PANEL_HEIGHT - EDGE,
            height / 4 + TrainNotificationConfig.VERTICAL_OFFSET.get()));
        int available = Math.max(1, (height - EDGE - top + ROW_HEIGHT - PANEL_HEIGHT) / ROW_HEIGHT);
        int limit = Math.min(available, TrainNotificationConfig.MAX_VISIBLE.get());
        var frames = QUEUE.frames(Util.getMeasuringTimeMs(), TrainNotificationConfig.ANIMATION_MS.get(), limit);
        if (client.options.hudHidden) return;
        for (var frame : frames) {
            TrainNotification notice = frame.value();
            TextRenderer font = client.textRenderer;
            String title = notice.title().getString();
            String value = notice.value().getString();
            int panelWidth = Math.min(Math.max(100, Math.max(font.getWidth(title), font.getWidth(value)) + 18),
                Math.max(1, Math.min(230, width - EDGE * 2)));
            int x = (int) Math.round(width - (panelWidth + EDGE) * frame.visibility());
            int y = top + (int) Math.round(frame.slot() * ROW_HEIGHT);
            int accent = switch (notice.type()) {
                case INFO -> 0xFFE59B45;
                case WARNING -> 0xFFFFC45B;
                case ERROR -> 0xFFE36A4F;
            };
            context.fill(x, y, x + panelWidth, y + PANEL_HEIGHT, 0xD91B1D1D);
            context.fill(x + 1, y + 1, x + panelWidth - 1, y + PANEL_HEIGHT - 1, 0xE02B3030);
            context.fill(x + 1, y + 1, x + 3, y + PANEL_HEIGHT - 1, accent);
            context.fill(x + 4, y + 1, x + panelWidth - 1, y + 2, 0xFF59605A);
            context.fill(x + 4, y + PANEL_HEIGHT - 2, x + panelWidth - 1, y + PANEL_HEIGHT - 1, 0xFF141818);
            context.drawTextWithShadow(font, fit(font, title, panelWidth - 13), x + 8, y + 5, 0xFFBBBDB7);
            context.drawTextWithShadow(font, fit(font, value, panelWidth - 13), x + 8, y + 16, 0xFFF4F2E9);
        }
    }

    private static String fit(TextRenderer font, String text, int width) {
        if (width <= 0) return "";
        if (font.getWidth(text) <= width) return text;
        return font.trimToWidth(text, Math.max(0, width - font.getWidth("…"))) + "…";
    }
}
