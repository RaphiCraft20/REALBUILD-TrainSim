package de.raphi.create_trainsim.client.spawning;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

final class TrainRadialScreen extends Screen {
    TrainRadialScreen() {
        super(TrainSpawnClient.text("menu"));
    }

    private int selection(double x, double y) {
        double dx = x - width / 2.0;
        double dy = y - height / 2.0;
        double radius = Math.sqrt(dx * dx + dy * dy);
        if (radius < 30 || radius > 105) return -1;
        return sector(dx, dy);
    }

    private static int sector(double x, double y) {
        if (y < 0 && Math.abs(x) < -y * Math.sqrt(3)) return 0;
        return x >= 0 ? 1 : 2;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context);
        int selected = selection(mouseX, mouseY);
        int cx = width / 2;
        int cy = height / 2;
        for (int y = -105; y <= 105; y++) {
            int outer = (int) Math.sqrt(105 * 105 - y * y);
            int start = -outer;
            int previous = -1;
            for (int x = -outer; x <= outer + 1; x++) {
                int current = x > outer || x * x + y * y < 30 * 30 ? -1 : sector(x, y);
                if (current == previous) continue;
                if (previous != -1) {
                    int color = previous == selected ? (previous == 1 ? 0xE099443D : 0xE0448877) : 0xDD202C38;
                    context.fill(cx + start, cy + y, cx + x, cy + y + 1, color);
                }
                start = x;
                previous = current;
            }
        }
        context.drawCenteredTextWithShadow(textRenderer, TrainSpawnClient.text("new_train"), cx, cy - 65, 0xFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer, TrainSpawnClient.text("delete_train"), cx + 57, cy + 32, 0xFFB4AB);
        context.drawCenteredTextWithShadow(textRenderer, Text.translatable("gui.cancel"), cx - 57, cy + 32, 0xFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer, title, cx, Math.max(5, cy - 125), 0xFFFFFF);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        int selected = selection(mouseX, mouseY);
        if (selected == 0) client.setScreen(new TrainCatalogScreen());
        else if (selected == 1) TrainSpawnClient.requestDeletion();
        else if (selected == 2) close();
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_UP) {
            client.setScreen(new TrainCatalogScreen());
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_RIGHT) {
            TrainSpawnClient.requestDeletion();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
