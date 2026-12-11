package dev.hoyin1600p.vault_render_optimization.client.config.ui;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;

/**
 * Vault-styled modal dialogs (Confirm, Alert, and 3-way Choice) wrapped in
 * {@link VaultUiTheme#drawWithOwnColours(Runnable)} so Vault's global font/fill tinting never
 * double-recolours them.
 */
final class VaultDialogs {
    private VaultDialogs() {
    }

    static void playClick() {
        Minecraft.getInstance().getSoundManager().play(
                SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    static final class ConfirmDialog extends Screen {
        private final Component message;
        private final String confirmLabel;
        private final String cancelLabel;
        private final Consumer<Boolean> callback;
        private int boxX;
        private int boxY;
        private int boxW;
        private int boxH;
        private int btnY;
        private int btnW;
        private int confirmX;
        private int cancelX;

        ConfirmDialog(Component title, Component message, Consumer<Boolean> callback) {
            this(
                    title,
                    message,
                    new TranslatableComponent("vro.config.dialog.confirm").getString(),
                    new TranslatableComponent("gui.cancel").getString(),
                    callback
            );
        }

        ConfirmDialog(
                Component title,
                Component message,
                String confirmLabel,
                String cancelLabel,
                Consumer<Boolean> callback
        ) {
            super(title);
            this.message = message;
            this.confirmLabel = confirmLabel;
            this.cancelLabel = cancelLabel;
            this.callback = callback;
        }

        @Override
        protected void init() {
            boxW = Math.min(460, Math.max(280, width - 48));
            List<FormattedCharSequence> lines = font.split(message, boxW - 34);
            int textH = Math.min(280, lines.size() * 11 + 12);
            boxH = Math.min(height - 32, 34 + textH + 38);
            boxX = (width - boxW) / 2;
            boxY = (height - boxH) / 2;
            btnW = Math.min(150, Math.max(110,
                    Math.max(font.width(confirmLabel), font.width(cancelLabel)) + 24));
            btnY = boxY + boxH - 28;
            confirmX = boxX + boxW / 2 - btnW - 8;
            cancelX = boxX + boxW / 2 + 8;
        }

        @Override
        public void render(PoseStack pose, int mouseX, int mouseY, float partialTick) {
            VaultUiTheme.drawWithOwnColours(() -> {
                VaultUiTheme.Palette p = VaultUiTheme.currentPalette();
                fill(pose, 0, 0, width, height, 0xCC0D0D10);
                VaultUiTheme.drawBeveledPanel(pose, boxX, boxY, boxW, boxH, p);
                String titleStr = title.getString();
                if (p.light()) {
                    font.draw(pose, titleStr, boxX + 12, boxY + 10, p.titleTextRgb());
                } else {
                    font.drawShadow(pose, titleStr, boxX + 12, boxY + 10, p.sectionAccentRgb());
                }
                int innerX = boxX + 10;
                int innerY = boxY + 26;
                int innerW = boxW - 20;
                int innerH = boxH - 62;
                VaultUiTheme.drawInsetPanel(pose, innerX, innerY, innerW, innerH, p);

                List<FormattedCharSequence> lines = font.split(message, innerW - 14);
                int y = innerY + 8;
                int maxY = innerY + innerH - 10;
                for (FormattedCharSequence line : lines) {
                    if (y > maxY) {
                        break;
                    }
                    if (p.light()) {
                        font.draw(pose, line, innerX + 8, y, p.labelRgb());
                    } else {
                        font.drawShadow(pose, line, innerX + 8, y, p.labelRgb());
                    }
                    y += 11;
                }

                boolean overConfirm = hit(mouseX, mouseY, confirmX, btnY, btnW, 20);
                boolean overCancel = hit(mouseX, mouseY, cancelX, btnY, btnW, 20);
                VaultUiTheme.drawVaultButton(pose, font, confirmX, btnY, btnW, 20, confirmLabel, overConfirm, false, p);
                VaultUiTheme.drawVaultButton(pose, font, cancelX, btnY, btnW, 20, cancelLabel, overCancel, false, p);
            });
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button == 0) {
                if (hit(mouseX, mouseY, confirmX, btnY, btnW, 20)) {
                    playClick();
                    callback.accept(true);
                    return true;
                }
                if (hit(mouseX, mouseY, cancelX, btnY, btnW, 20)) {
                    playClick();
                    callback.accept(false);
                    return true;
                }
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            if (keyCode == 256) { // ESC
                callback.accept(false);
                return true;
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
    }

    /**
     * Three-choice modal dialog (e.g. "Save & Run" / "Discard & Run" / "Cancel" when launching
     * the GPU Benchmark with unsaved settings edits).
     */
    static final class ChoiceDialog extends Screen {
        private final Component message;
        private final String firstLabel;
        private final String secondLabel;
        private final String cancelLabel;
        private final boolean firstDisabled;
        private final IntConsumer callback;
        private int boxX;
        private int boxY;
        private int boxW;
        private int boxH;
        private int btnY;
        private int btnW;
        private int firstX;
        private int secondX;
        private int cancelX;

        ChoiceDialog(
                Component title,
                Component message,
                String firstLabel,
                String secondLabel,
                String cancelLabel,
                boolean firstDisabled,
                IntConsumer callback
        ) {
            super(title);
            this.message = message;
            this.firstLabel = firstLabel;
            this.secondLabel = secondLabel;
            this.cancelLabel = cancelLabel;
            this.firstDisabled = firstDisabled;
            this.callback = callback;
        }

        @Override
        protected void init() {
            boxW = Math.min(480, Math.max(340, width - 48));
            List<FormattedCharSequence> lines = font.split(message, boxW - 34);
            int textH = Math.min(260, lines.size() * 11 + 12);
            boxH = Math.min(height - 32, 34 + textH + 38);
            boxX = (width - boxW) / 2;
            boxY = (height - boxH) / 2;
            int gap = 8;
            int maxBtnW = (boxW - 24 - gap * 2) / 3;
            int needed = Math.max(font.width(firstLabel),
                    Math.max(font.width(secondLabel), font.width(cancelLabel))) + 18;
            btnW = Math.min(maxBtnW, Math.max(96, needed));
            int totalW = btnW * 3 + gap * 2;
            firstX = boxX + (boxW - totalW) / 2;
            secondX = firstX + btnW + gap;
            cancelX = secondX + btnW + gap;
            btnY = boxY + boxH - 28;
        }

        @Override
        public void render(PoseStack pose, int mouseX, int mouseY, float partialTick) {
            VaultUiTheme.drawWithOwnColours(() -> {
                VaultUiTheme.Palette p = VaultUiTheme.currentPalette();
                fill(pose, 0, 0, width, height, 0xCC0D0D10);
                VaultUiTheme.drawBeveledPanel(pose, boxX, boxY, boxW, boxH, p);
                String titleStr = title.getString();
                if (p.light()) {
                    font.draw(pose, titleStr, boxX + 12, boxY + 10, p.titleTextRgb());
                } else {
                    font.drawShadow(pose, titleStr, boxX + 12, boxY + 10, p.sectionAccentRgb());
                }
                int innerX = boxX + 10;
                int innerY = boxY + 26;
                int innerW = boxW - 20;
                int innerH = boxH - 62;
                VaultUiTheme.drawInsetPanel(pose, innerX, innerY, innerW, innerH, p);

                List<FormattedCharSequence> lines = font.split(message, innerW - 14);
                int y = innerY + 8;
                int maxY = innerY + innerH - 10;
                for (FormattedCharSequence line : lines) {
                    if (y > maxY) {
                        break;
                    }
                    if (p.light()) {
                        font.draw(pose, line, innerX + 8, y, p.labelRgb());
                    } else {
                        font.drawShadow(pose, line, innerX + 8, y, p.labelRgb());
                    }
                    y += 11;
                }

                boolean overFirst = !firstDisabled && hit(mouseX, mouseY, firstX, btnY, btnW, 20);
                boolean overSecond = hit(mouseX, mouseY, secondX, btnY, btnW, 20);
                boolean overCancel = hit(mouseX, mouseY, cancelX, btnY, btnW, 20);
                VaultUiTheme.drawVaultButton(pose, font, firstX, btnY, btnW, 20, firstLabel, overFirst, firstDisabled, p);
                VaultUiTheme.drawVaultButton(pose, font, secondX, btnY, btnW, 20, secondLabel, overSecond, false, p);
                VaultUiTheme.drawVaultButton(pose, font, cancelX, btnY, btnW, 20, cancelLabel, overCancel, false, p);
            });
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button == 0) {
                if (!firstDisabled && hit(mouseX, mouseY, firstX, btnY, btnW, 20)) {
                    playClick();
                    callback.accept(0);
                    return true;
                }
                if (hit(mouseX, mouseY, secondX, btnY, btnW, 20)) {
                    playClick();
                    callback.accept(1);
                    return true;
                }
                if (hit(mouseX, mouseY, cancelX, btnY, btnW, 20)) {
                    playClick();
                    callback.accept(2);
                    return true;
                }
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            if (keyCode == 256) { // ESC
                callback.accept(2);
                return true;
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
    }

    static final class AlertDialog extends Screen {
        private final Component message;
        private final Runnable onClose;
        private final boolean pause;
        private int boxX;
        private int boxY;
        private int boxW;
        private int boxH;
        private int btnX;
        private int btnY;
        private int btnW;

        AlertDialog(Component title, Component message, Runnable onClose) {
            this(title, message, onClose, true);
        }

        AlertDialog(Component title, Component message, Runnable onClose, boolean pause) {
            super(title);
            this.message = message;
            this.onClose = onClose;
            this.pause = pause;
        }

        @Override
        public boolean isPauseScreen() {
            return pause;
        }

        @Override
        protected void init() {
            boxW = Math.min(460, Math.max(280, width - 48));
            List<FormattedCharSequence> lines = font.split(message, boxW - 34);
            int textH = Math.min(280, lines.size() * 11 + 12);
            boxH = Math.min(height - 32, 34 + textH + 38);
            boxX = (width - boxW) / 2;
            boxY = (height - boxH) / 2;
            btnW = 120;
            btnX = boxX + (boxW - btnW) / 2;
            btnY = boxY + boxH - 28;
        }

        @Override
        public void render(PoseStack pose, int mouseX, int mouseY, float partialTick) {
            VaultUiTheme.drawWithOwnColours(() -> {
                VaultUiTheme.Palette p = VaultUiTheme.currentPalette();
                fill(pose, 0, 0, width, height, 0xCC0D0D10);
                VaultUiTheme.drawBeveledPanel(pose, boxX, boxY, boxW, boxH, p);
                String titleStr = title.getString();
                if (p.light()) {
                    font.draw(pose, titleStr, boxX + 12, boxY + 10, p.titleTextRgb());
                } else {
                    font.drawShadow(pose, titleStr, boxX + 12, boxY + 10, p.sectionAccentRgb());
                }
                int innerX = boxX + 10;
                int innerY = boxY + 26;
                int innerW = boxW - 20;
                int innerH = boxH - 62;
                VaultUiTheme.drawInsetPanel(pose, innerX, innerY, innerW, innerH, p);

                List<FormattedCharSequence> lines = font.split(message, innerW - 14);
                int y = innerY + 8;
                int maxY = innerY + innerH - 10;
                for (FormattedCharSequence line : lines) {
                    if (y > maxY) {
                        break;
                    }
                    if (p.light()) {
                        font.draw(pose, line, innerX + 8, y, p.labelRgb());
                    } else {
                        font.drawShadow(pose, line, innerX + 8, y, p.labelRgb());
                    }
                    y += 11;
                }

                boolean overOk = hit(mouseX, mouseY, btnX, btnY, btnW, 20);
                String okLabel = new TranslatableComponent("gui.ok").getString();
                VaultUiTheme.drawVaultButton(pose, font, btnX, btnY, btnW, 20, okLabel, overOk, false, p);
            });
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button == 0 && hit(mouseX, mouseY, btnX, btnY, btnW, 20)) {
                playClick();
                onClose.run();
                return true;
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            if (keyCode == 256 || keyCode == 257) {
                onClose.run();
                return true;
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
    }

    static boolean hit(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
