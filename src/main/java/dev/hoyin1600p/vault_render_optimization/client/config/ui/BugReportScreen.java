package dev.hoyin1600p.vault_render_optimization.client.config.ui;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.hoyin1600p.vault_render_optimization.client.bugreport.BugReportCollector;
import dev.hoyin1600p.vault_render_optimization.client.bugreport.GitHubIssue;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/**
 * Vault-styled bug report preview screen. Shows exactly what a bug report will contain — the issue
 * text and the scrubbed crash report — and does nothing until the player clicks. Nothing is
 * uploaded: the crash report only goes to the clipboard, and the issue opens in the browser for
 * the player to review and submit.
 */
public final class BugReportScreen extends Screen {
    private static final int LINE_HEIGHT = 10;
    private static final int SCROLLBAR_WIDTH = 7;
    private static final int MAX_PREVIEW_CHARS = 128 * 1024;
    private static final int MAX_PREVIEW_LINES = 4000;

    private final Screen parent;
    private final BugReportCollector.Collected collected;
    private final String bodyWithCrash;
    private final String bodyWithoutCrash;
    private final List<Line> lines = new ArrayList<>();
    private List<FormattedCharSequence> hintLines = List.of();
    private double scroll;
    private boolean draggingScrollbar;

    // Layout geometry computed in init().
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int viewX;
    private int viewY;
    private int viewW;
    private int viewH;
    private int scrollBarX;
    private int btnY;
    private int btnW;
    private int btnGap = 8;
    private int btnLeft;
    private int btnCount;
    private String btn0Label;
    private String btn1Label;
    private String btn2Label;

    private record Line(FormattedCharSequence text, boolean heading) {
    }

    public BugReportScreen(Screen parent) {
        super(new TranslatableComponent("vro.bugreport.title"));
        this.parent = parent;
        this.collected = BugReportCollector.collect();
        this.bodyWithoutCrash = GitHubIssue.fittedBody(collected.report(), null);
        this.bodyWithCrash = collected.crash()
                .map(crash -> GitHubIssue.fittedBody(
                        collected.report(), new GitHubIssue.Crash(crash.exceptionLine())))
                .orElse(bodyWithoutCrash);
    }

    @Override
    protected void init() {
        panelX = 16;
        panelY = 14;
        panelW = Math.max(320, this.width - 32);
        panelH = Math.max(220, this.height - 28);

        viewX = panelX + 12;
        viewY = panelY + 30;
        viewW = panelW - 24 - SCROLLBAR_WIDTH - 4;
        int footerSpace = 58;
        viewH = Math.max(80, panelH - 30 - footerSpace);
        scrollBarX = viewX + viewW + 4;

        int wrapWidth = Math.max(120, viewW - 14);
        lines.clear();
        hintLines = font.split(new TranslatableComponent("vro.bugreport.status.hint"), panelW - 28);
        heading(new TranslatableComponent("vro.bugreport.issue_heading"), wrapWidth);
        text(bodyWithCrash, wrapWidth);
        lines.add(new Line(FormattedCharSequence.EMPTY, false));
        if (collected.crash().isPresent()) {
            BugReportCollector.CrashFile crash = collected.crash().get();
            heading(new TranslatableComponent("vro.bugreport.crash_heading", crash.fileName()), wrapWidth);
            String preview = crash.text();
            if (preview.length() > MAX_PREVIEW_CHARS) {
                preview = preview.substring(0, MAX_PREVIEW_CHARS)
                        + "\n\n[Preview truncated at " + (MAX_PREVIEW_CHARS / 1024)
                        + " KiB; full scrubbed report is copied when you click Copy.]";
            }
            text(preview, wrapWidth);
        } else {
            heading(new TranslatableComponent("vro.bugreport.no_crash"), wrapWidth);
        }
        scroll = Mth.clamp(scroll, 0, maxScroll());

        btnY = panelY + panelH - 28;
        String copyAndOpen = new TranslatableComponent("vro.bugreport.button.copy_and_open").getString();
        String withoutCrash = new TranslatableComponent("vro.bugreport.button.open_without_crash").getString();
        String openOnly = new TranslatableComponent("vro.bugreport.button.open").getString();
        String cancel = new TranslatableComponent("gui.cancel").getString();
        if (collected.crash().isPresent()) {
            btnCount = 3;
            btn0Label = copyAndOpen;
            btn1Label = withoutCrash;
            btn2Label = cancel;
            btnW = buttonWidth(3, btnGap, copyAndOpen, withoutCrash, cancel);
        } else {
            btnCount = 2;
            btn0Label = openOnly;
            btn1Label = cancel;
            btn2Label = null;
            btnW = buttonWidth(2, btnGap, openOnly, cancel);
        }
        int totalBtnW = btnW * btnCount + btnGap * (btnCount - 1);
        btnLeft = panelX + (panelW - totalBtnW) / 2;
    }

    private int buttonWidth(int count, int gap, String... labels) {
        int widest = 0;
        for (String label : labels) {
            widest = Math.max(widest, font.width(label) + 22);
        }
        int maxPerButton = (panelW - 24 - gap * (count - 1)) / count;
        return Math.min(Math.max(100, widest), maxPerButton);
    }

    private void heading(Component text, int wrapWidth) {
        for (FormattedCharSequence line : font.split(text.copy().withStyle(ChatFormatting.BOLD), wrapWidth)) {
            lines.add(new Line(line, true));
        }
    }

    private void text(String text, int wrapWidth) {
        for (String raw : text.split("\\R", -1)) {
            if (lines.size() >= MAX_PREVIEW_LINES) {
                lines.add(new Line(new TextComponent("[Preview truncated at " + MAX_PREVIEW_LINES + " lines.]")
                        .getVisualOrderText(), true));
                return;
            }
            if (raw.isEmpty()) {
                lines.add(new Line(FormattedCharSequence.EMPTY, false));
                continue;
            }
            for (FormattedCharSequence line : font.split(new TextComponent(raw), wrapWidth)) {
                if (lines.size() >= MAX_PREVIEW_LINES) {
                    lines.add(new Line(new TextComponent("[Preview truncated at " + MAX_PREVIEW_LINES + " lines.]")
                            .getVisualOrderText(), true));
                    return;
                }
                lines.add(new Line(line, false));
            }
        }
    }

    private void copyAndOpen() {
        BugReportCollector.CrashFile crash = collected.crash().orElse(null);
        if (crash == null) {
            return;
        }
        minecraft.keyboardHandler.setClipboard(crash.text());
        open(bodyWithCrash, title(crash));
    }

    private String title(BugReportCollector.CrashFile crash) {
        String exception = crash.exceptionLine();
        int colon = exception.indexOf(':');
        String type = colon > 0 ? exception.substring(0, colon) : exception;
        String simple = type.substring(type.lastIndexOf('.') + 1).strip();
        return simple.isEmpty() || simple.contains(" ") ? collected.report().title() : "Crash: " + simple;
    }

    private void open(String body, String title) {
        Util.getPlatform().openUri(GitHubIssue.url(title, body));
        minecraft.setScreen(parent);
    }

    private int contentHeight() {
        return lines.size() * LINE_HEIGHT + 12;
    }

    private double maxScroll() {
        return Math.max(0, contentHeight() - viewH);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        scroll = Mth.clamp(scroll - delta * LINE_HEIGHT * 3, 0, maxScroll());
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (maxScroll() > 0 && VaultDialogs.hit(mouseX, mouseY, scrollBarX - 2, viewY, SCROLLBAR_WIDTH + 4, viewH)) {
                draggingScrollbar = true;
                updateScrollFromMouse(mouseY);
                return true;
            }
            for (int i = 0; i < btnCount; i++) {
                int bx = btnLeft + i * (btnW + btnGap);
                if (VaultDialogs.hit(mouseX, mouseY, bx, btnY, btnW, 20)) {
                    VaultDialogs.playClick();
                    handleButton(i);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingScrollbar && button == 0) {
            updateScrollFromMouse(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) {
            draggingScrollbar = false;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void updateScrollFromMouse(double mouseY) {
        double max = maxScroll();
        if (max <= 0) {
            scroll = 0;
            return;
        }
        double fraction = Mth.clamp((mouseY - viewY) / Math.max(1.0, viewH), 0.0, 1.0);
        scroll = fraction * max;
    }

    private void handleButton(int index) {
        if (collected.crash().isPresent()) {
            if (index == 0) {
                copyAndOpen();
            } else if (index == 1) {
                open(bodyWithoutCrash, collected.report().title());
            } else {
                onClose();
            }
        } else {
            if (index == 0) {
                open(bodyWithoutCrash, collected.report().title());
            } else {
                onClose();
            }
        }
    }

    @Override
    public void render(PoseStack pose, int mouseX, int mouseY, float partialTick) {
        VaultUiTheme.drawWithOwnColours(() -> {
            VaultUiTheme.Palette p = VaultUiTheme.currentPalette();
            fill(pose, 0, 0, width, height, 0xCC0D0D10);
            VaultUiTheme.drawBeveledPanel(pose, panelX, panelY, panelW, panelH, p);

            String titleStr = title.getString();
            if (p.light()) {
                font.draw(pose, titleStr, panelX + 14, panelY + 11, p.titleTextRgb());
            } else {
                font.drawShadow(pose, titleStr, panelX + 14, panelY + 11, p.sectionAccentRgb());
            }

            VaultUiTheme.drawInsetPanel(pose, viewX, viewY, viewW, viewH, p);

            // Clip lines cleanly inside the inset viewport.
            Window window = minecraft.getWindow();
            double scale = window.getGuiScale();
            int sx = (int) Math.floor((viewX + 2) * scale);
            int sy = (int) Math.floor(window.getHeight() - (viewY + viewH - 2) * scale);
            int sw = Math.max(0, (int) Math.ceil((viewW - 4) * scale));
            int sh = Math.max(0, (int) Math.ceil((viewH - 4) * scale));
            RenderSystem.enableScissor(sx, sy, sw, sh);
            try {
                int scrollPx = (int) Math.round(scroll);
                int topLimit = viewY - LINE_HEIGHT;
                int bottomLimit = viewY + viewH;
                int firstIndex = Math.max(0, (scrollPx - 6 - LINE_HEIGHT) / LINE_HEIGHT);
                int visibleCount = (viewH / LINE_HEIGHT) + 4;
                int lastIndex = Math.min(lines.size(), firstIndex + visibleCount);
                for (int i = firstIndex; i < lastIndex; i++) {
                    Line line = lines.get(i);
                    int y = viewY + 6 + i * LINE_HEIGHT - scrollPx;
                    if (y >= topLimit && y <= bottomLimit) {
                        int color = line.heading() ? p.sectionAccentRgb() : p.labelRgb();
                        if (p.light()) {
                            font.draw(pose, line.text(), viewX + 7, y, color);
                        } else {
                            font.drawShadow(pose, line.text(), viewX + 7, y, color);
                        }
                    }
                }
            } finally {
                RenderSystem.disableScissor();
            }

            boolean overBar = draggingScrollbar
                    || VaultDialogs.hit(mouseX, mouseY, scrollBarX - 2, viewY, SCROLLBAR_WIDTH + 4, viewH);
            VaultUiTheme.drawSlimScrollbar(
                    pose, scrollBarX, viewY, viewH, scroll, maxScroll(), viewH, contentHeight(), overBar, p);

            // Hint lines between viewport and buttons.
            int hintY = viewY + viewH + 6;
            for (int i = 0; i < Math.min(2, hintLines.size()); i++, hintY += LINE_HEIGHT) {
                FormattedCharSequence hint = hintLines.get(i);
                int hx = panelX + (panelW - font.width(hint)) / 2;
                if (p.light()) {
                    font.draw(pose, hint, hx, hintY, p.summaryRgb());
                } else {
                    font.drawShadow(pose, hint, hx, hintY, p.summaryRgb());
                }
            }

            // Action buttons.
            String[] labels = btnCount == 3
                    ? new String[] {btn0Label, btn1Label, btn2Label}
                    : new String[] {btn0Label, btn1Label};
            for (int i = 0; i < btnCount; i++) {
                int bx = btnLeft + i * (btnW + btnGap);
                boolean hovered = VaultDialogs.hit(mouseX, mouseY, bx, btnY, btnW, 20);
                VaultUiTheme.drawVaultButton(pose, font, bx, btnY, btnW, 20, labels[i], hovered, false, p);
            }
        });
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
