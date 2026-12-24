package dev.hoyin1600p.vault_render_optimization.client.config.ui;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.hoyin1600p.vault_render_optimization.VaultRenderOptimization;
import dev.hoyin1600p.vault_render_optimization.client.benchmark.BenchmarkFrameHook;
import dev.hoyin1600p.vault_render_optimization.client.config.VroScreenScale;
import dev.hoyin1600p.vault_render_optimization.client.config.ui.VroVaultSettingsState.BenchmarkAction;
import dev.hoyin1600p.vault_render_optimization.client.config.ui.VroVaultSettingsState.SearchableText;
import dev.hoyin1600p.vault_render_optimization.client.update.UpdateNoticeService;
import dev.hoyin1600p.vault_render_optimization.config.ConfigSettingCatalog.Category;
import dev.hoyin1600p.vault_render_optimization.config.ConfigSettingCatalog.Setting;
import dev.hoyin1600p.vault_render_optimization.config.ConfigSettingCatalog.Storage;
import dev.hoyin1600p.vault_render_optimization.config.ConfigSettingStore;
import dev.hoyin1600p.vault_render_optimization.config.model.UpdateNotice;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraftforge.fml.ModList;

/**
 * Native Vault Hunters-styled VRO settings screen (zero Cloth Config).
 *
 * <p>Laid out inside {@link VroScreenScale}'s 960x540 virtual canvas and wrapped in
 * {@link VaultUiTheme#drawWithOwnColours(Runnable)} so Vault's global screen recolouring never
 * double-tints our UI.</p>
 */
public final class VroVaultSettingsScreen extends Screen {
    private static final int MAX_LISTED = 8;
    private static final int SCROLLBAR_WIDTH = 7;
    private static final int SIDEBAR_WIDTH = 156;
    private static final int TAB_HEIGHT = 24;
    private static final int MIN_TAB_HEIGHT = 18;
    private static final int TAB_GAP = 3;
    private static final int CONTROL_WIDTH = 136;
    private static final int CONTROL_HEIGHT = 18;
    private static final int RESET_WIDTH = 18;
    private static final int CARD_GAP = 5;
    private static final int CARD_PADDING = 6;
    private static final int STEP_BTN_WIDTH = 18;

    private final Screen parent;
    private final VroVaultSettingsState state;
    private final String modVersion;
    private final Map<Setting, SearchableText> textCache = new HashMap<>();

    private EditBox searchBox;
    private double scrollOffset;
    private double sidebarScrollOffset;
    private int contentHeight;
    private boolean draggingScrollbar;
    private Setting draggingSlider;
    private int draggingSliderX;
    private int draggingSliderW;
    private Setting focusedNumeric;
    private boolean numericSelectedAll;
    private int caretTicks;
    private boolean expandedBenchmarkCard;
    private boolean expandedBugReportCard;

    // Layout geometry recomputed in init().
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int searchBoxX;
    private int searchBoxY;
    private int searchBoxW;
    private int searchClearX;
    private int sidebarX;
    private int sidebarY;
    private int sidebarH;
    private int listX;
    private int listY;
    private int listW;
    private int listH;
    private int scrollBarX;
    private int footerY;

    private final List<RowLayout> rows = new ArrayList<>();
    private final List<FooterButton> footerButtons = new ArrayList<>();
    private int updateBadgeX;
    private int updateBadgeY;
    private int updateBadgeW;
    private int updateBadgeH;
    private UpdateNotice hoveredUpdateNotice;

    private enum RowKind {
        SECTION_HEADER,
        SETTING,
        ACTION_BENCHMARK,
        ACTION_BUG_REPORT,
        EMPTY_NOTICE
    }

    private record RowLayout(
            RowKind kind,
            Setting setting,
            String headingText,
            int y,
            int height,
            int controlX,
            int controlY,
            int resetX,
            int resetY,
            List<FormattedCharSequence> summaryLines,
            List<FormattedCharSequence> tooltipLines,
            String metaLine
    ) {
    }

    private record FooterButton(String id, String label, int x, int y, int w, int h, boolean disabled) {
    }

    private VroVaultSettingsScreen(Screen parent, VroVaultSettingsState state) {
        super(new TranslatableComponent("vro.config.title"));
        this.parent = parent;
        this.state = state;
        this.modVersion = ModList.get().getModContainerById(VaultRenderOptimization.MOD_ID)
                .map(container -> container.getModInfo().getVersion().toString())
                .orElse("");
    }

    public static VroVaultSettingsScreen create(Screen parent) {
        return new VroVaultSettingsScreen(parent, VroVaultSettingsState.fromLiveStore());
    }

    public static void open(Screen parent) {
        Minecraft.getInstance().setScreen(VroScreenScale.own(create(parent)));
    }

    @Override
    protected void init() {
        textCache.clear();
        panelX = Math.max(4, Math.min(12, (this.width - Math.min(this.width - 8, Math.max(460, this.width - 24))) / 2));
        panelW = Math.min(this.width - 8, Math.max(460, this.width - 24));
        panelY = Math.max(4, Math.min(10, (this.height - Math.min(this.height - 8, Math.max(260, this.height - 20))) / 2));
        panelH = Math.min(this.height - 8, Math.max(260, this.height - 20));

        searchBoxW = Math.min(220, Math.max(130, panelW / 4));
        searchClearX = panelX + panelW - 10 - 16;
        searchBoxX = searchClearX - 3 - searchBoxW;
        searchBoxY = panelY + 9;

        String existingQuery = state.searchQuery();
        boolean wasSearchFocused = searchBox != null && searchBox.isFocused();
        searchBox = new EditBox(font, searchBoxX + 4, searchBoxY + 4, searchBoxW - 8, 12,
                new TranslatableComponent("vro.config.search.placeholder"));
        searchBox.setMaxLength(80);
        searchBox.setBordered(false);
        searchBox.setValue(existingQuery);
        searchBox.setSuggestion(existingQuery.isEmpty()
                ? new TranslatableComponent("vro.config.search.placeholder").getString()
                : "");
        searchBox.setResponder(value -> {
            state.setSearchQuery(value);
            searchBox.setSuggestion(value.isEmpty()
                    ? new TranslatableComponent("vro.config.search.placeholder").getString()
                    : "");
            scrollOffset = 0;
            clearNumericFocus();
            rebuildRows();
        });
        if (wasSearchFocused) {
            searchBox.setFocus(true);
            setFocused(searchBox);
        }
        addWidget(searchBox);

        int bodyY = panelY + 34;
        int bodyH = Math.max(120, panelH - 34 - 36);
        sidebarX = panelX + 10;
        sidebarY = bodyY;
        sidebarH = bodyH;

        listX = sidebarX + SIDEBAR_WIDTH + 8;
        listY = bodyY;
        listW = Math.max(240, panelW - 20 - SIDEBAR_WIDTH - 8 - SCROLLBAR_WIDTH - 4);
        listH = bodyH;
        scrollBarX = listX + listW + 4;
        footerY = panelY + panelH - 28;
        sidebarScrollOffset = Mth.clamp(sidebarScrollOffset, 0, maxSidebarScroll());

        rebuildFooterButtons();
        rebuildRows();
    }

    private void rebuildFooterButtons() {
        footerButtons.clear();
        String defaultsLabel = new TranslatableComponent("vro.config.button.default").getString();
        String experimentalLabel = new TranslatableComponent("vro.config.button.experimental").getString();
        String benchmarkLabel = new TranslatableComponent(
                BenchmarkFrameHook.isRunning()
                        ? "vro.config.button.gpu_benchmark_cancel"
                        : "vro.config.button.gpu_benchmark").getString();
        String bugLabel = new TranslatableComponent("vro.config.button.report_bug").getString();
        String cancelLabel = new TranslatableComponent("gui.cancel").getString();
        String saveLabel = new TranslatableComponent("vro.config.button.save_close").getString();

        int gap = 6;
        int avail = panelW - 20;
        int defaultsW = Math.max(66, font.width(defaultsLabel) + 18);
        int expW = Math.max(84, font.width(experimentalLabel) + 18);
        int benchW = Math.max(96, font.width(benchmarkLabel) + 18);
        int bugW = Math.max(82, font.width(bugLabel) + 18);
        int cancelW = Math.max(68, font.width(cancelLabel) + 18);
        int saveW = Math.max(92, font.width(saveLabel) + 18);

        int total = defaultsW + expW + benchW + bugW + cancelW + saveW + gap * 5;
        if (total > avail) {
            double scale = (avail - gap * 5) / (double) Math.max(1, total - gap * 5);
            defaultsW = Math.max(48, (int) Math.floor(defaultsW * scale));
            expW = Math.max(58, (int) Math.floor(expW * scale));
            benchW = Math.max(66, (int) Math.floor(benchW * scale));
            bugW = Math.max(58, (int) Math.floor(bugW * scale));
            cancelW = Math.max(50, (int) Math.floor(cancelW * scale));
            saveW = Math.max(64, (int) Math.floor(saveW * scale));
        }

        int lx = panelX + 10;
        footerButtons.add(new FooterButton("defaults", defaultsLabel, lx, footerY, defaultsW, 20, false));
        lx += defaultsW + gap;
        footerButtons.add(new FooterButton("experimental", experimentalLabel, lx, footerY, expW, 20, false));
        lx += expW + gap;
        footerButtons.add(new FooterButton("benchmark", benchmarkLabel, lx, footerY, benchW, 20, false));
        lx += benchW + gap;
        footerButtons.add(new FooterButton("bug_report", bugLabel, lx, footerY, bugW, 20, false));

        int saveX = panelX + panelW - 10 - saveW;
        int cancelX = saveX - gap - cancelW;
        footerButtons.add(new FooterButton("cancel", cancelLabel, cancelX, footerY, cancelW, 20, false));
        footerButtons.add(new FooterButton("save", saveLabel, saveX, footerY, saveW, 20, state.hasInvalidInputs()));
    }

    private SearchableText lookupText(Setting setting) {
        return textCache.computeIfAbsent(setting, s -> new SearchableText(
                new TranslatableComponent(s.category().translationKey()).getString(),
                new TranslatableComponent(s.labelKey()).getString(),
                new TranslatableComponent(s.summaryKey()).getString(),
                new TranslatableComponent(s.tooltipKey()).getString()
        ));
    }

    private void rebuildRows() {
        rows.clear();
        int cardW = listW - 12;
        int controlRight = cardW - CARD_PADDING;
        int resetRelX = controlRight - RESET_WIDTH;
        int controlRelX = resetRelX - 4 - CONTROL_WIDTH;
        int textMaxW = Math.max(120, controlRelX - CARD_PADDING - 10);
        int expandedMaxW = Math.max(160, cardW - CARD_PADDING * 2 - 12);

        List<Setting> visible = state.visibleSettings(this::lookupText);
        int y = 6;

        if (state.isSearching()) {
            if (visible.isEmpty()) {
                String empty = new TranslatableComponent("vro.config.search.no_results", state.searchQuery()).getString();
                rows.add(new RowLayout(RowKind.EMPTY_NOTICE, null, empty, y + 20, 24, 0, 0, 0, 0,
                        List.of(), List.of(), null));
                contentHeight = y + 54;
                scrollOffset = 0;
                return;
            }
            Category currentHeader = null;
            for (Setting setting : visible) {
                if (setting.category() != currentHeader) {
                    currentHeader = setting.category();
                    String heading = new TranslatableComponent(currentHeader.translationKey()).getString();
                    rows.add(new RowLayout(RowKind.SECTION_HEADER, null, heading, y, 16, 0, 0, 0, 0,
                            List.of(), List.of(), null));
                    y += 18;
                }
                RowLayout card = buildSettingRow(setting, y, textMaxW, expandedMaxW, controlRelX, resetRelX);
                rows.add(card);
                y += card.height() + CARD_GAP;
            }
        } else {
            Category cat = state.activeCategory();
            String heading = new TranslatableComponent(cat.translationKey()).getString();
            rows.add(new RowLayout(RowKind.SECTION_HEADER, null, heading, y, 16, 0, 0, 0, 0,
                    List.of(), List.of(), null));
            y += 18;

            if (cat == Category.DIAGNOSTICS) {
                RowLayout action = buildActionRow(
                        RowKind.ACTION_BUG_REPORT,
                        "vro.config.button.report_bug",
                        expandedBugReportCard,
                        y, textMaxW, expandedMaxW, controlRight - CONTROL_WIDTH
                );
                rows.add(action);
                y += action.height() + CARD_GAP;
            }

            for (Setting setting : visible) {
                RowLayout card = buildSettingRow(setting, y, textMaxW, expandedMaxW, controlRelX, resetRelX);
                rows.add(card);
                y += card.height() + CARD_GAP;
            }

            if (cat == Category.GPU) {
                RowLayout action = buildActionRow(
                        RowKind.ACTION_BENCHMARK,
                        "vro.config.button.gpu_benchmark",
                        expandedBenchmarkCard,
                        y, textMaxW, expandedMaxW, controlRight - CONTROL_WIDTH
                );
                rows.add(action);
                y += action.height() + CARD_GAP;
            }
        }

        contentHeight = y + 6;
        scrollOffset = Mth.clamp(scrollOffset, 0, maxScroll());
    }

    private RowLayout buildSettingRow(
            Setting setting,
            int y,
            int textMaxW,
            int expandedMaxW,
            int controlRelX,
            int resetRelX
    ) {
        SearchableText text = lookupText(setting);
        List<FormattedCharSequence> summaryLines = font.split(new TextComponent(text.summary()), textMaxW);
        int shownSummary = Math.min(2, summaryLines.size());
        int baseH = Math.max(36, CARD_PADDING + 12 + shownSummary * 10 + CARD_PADDING);

        List<FormattedCharSequence> tooltipLines = List.of();
        String metaLine = null;
        int totalH = baseH;
        if (state.isExpanded(setting)) {
            tooltipLines = font.split(new TextComponent(text.tooltip()), expandedMaxW);
            metaLine = buildMetaLine(setting);
            int expandedH = 8 + tooltipLines.size() * 10 + (metaLine != null ? 13 : 0) + 6;
            totalH = baseH + expandedH + 4;
        }
        int controlY = (baseH - CONTROL_HEIGHT) / 2;
        return new RowLayout(
                RowKind.SETTING,
                setting,
                text.label(),
                y,
                totalH,
                controlRelX,
                controlY,
                resetRelX,
                controlY,
                summaryLines.subList(0, shownSummary),
                tooltipLines,
                metaLine
        );
    }

    private RowLayout buildActionRow(
            RowKind kind,
            String baseKey,
            boolean expanded,
            int y,
            int textMaxW,
            int expandedMaxW,
            int buttonRelX
    ) {
        String title = new TranslatableComponent(baseKey).getString();
        String summary = new TranslatableComponent(baseKey + ".summary").getString();
        String tooltip = new TranslatableComponent(baseKey + ".tooltip").getString();
        List<FormattedCharSequence> summaryLines = font.split(new TextComponent(summary), textMaxW);
        int shownSummary = Math.min(2, summaryLines.size());
        int baseH = Math.max(38, CARD_PADDING + 12 + shownSummary * 10 + CARD_PADDING);
        List<FormattedCharSequence> tooltipLines = List.of();
        int totalH = baseH;
        if (expanded) {
            tooltipLines = font.split(new TextComponent(tooltip), expandedMaxW);
            totalH = baseH + 8 + tooltipLines.size() * 10 + 10;
        }
        int controlY = (baseH - CONTROL_HEIGHT) / 2;
        return new RowLayout(
                kind,
                null,
                title,
                y,
                totalH,
                buttonRelX,
                controlY,
                0,
                0,
                summaryLines.subList(0, shownSummary),
                tooltipLines,
                null
        );
    }

    private String buildMetaLine(Setting setting) {
        StringBuilder meta = new StringBuilder();
        Object def = state.defaultValue(setting);
        meta.append(new TranslatableComponent("vro.config.meta.default", formatValue(def)).getString());
        int[] range = state.intRange(setting);
        if (range != null) {
            meta.append("  |  ").append(
                    new TranslatableComponent("vro.config.meta.range", range[0], range[1]).getString());
        }
        if (setting.storage() == Storage.IMMEDIATELY_FAST_JSON) {
            meta.append("  |  ").append(
                    new TranslatableComponent("vro.config.meta.immediatelyfast_json").getString());
        }
        if (setting.restartRequired()) {
            meta.append("  |  ").append(new TranslatableComponent(
                    VroVaultSettingsState.isArenaSetting(setting)
                            ? "vro.config.meta.restart_arena"
                            : "vro.config.meta.restart").getString());
        }
        return meta.toString();
    }

    private static String formatValue(Object value) {
        if (value instanceof Boolean b) {
            return new TranslatableComponent(b ? "options.on" : "options.off").getString();
        }
        return value == null ? "-" : value.toString();
    }

    private void clearNumericFocus() {
        focusedNumeric = null;
        numericSelectedAll = false;
    }

    private double maxScroll() {
        return Math.max(0, contentHeight - listH);
    }

    private int sidebarTabHeight() {
        int count = Category.values().length;
        int avail = Math.max(1, sidebarH - 12 - (count - 1) * TAB_GAP);
        return Mth.clamp(avail / count, MIN_TAB_HEIGHT, TAB_HEIGHT);
    }

    private int sidebarContentHeight() {
        int count = Category.values().length;
        return 12 + count * sidebarTabHeight() + (count - 1) * TAB_GAP;
    }

    private double maxSidebarScroll() {
        return Math.max(0, sidebarContentHeight() - sidebarH);
    }

    @Override
    public void tick() {
        super.tick();
        if (searchBox != null) {
            searchBox.tick();
        }
        caretTicks++;
    }

    @Override
    public void render(PoseStack pose, int mouseX, int mouseY, float partialTick) {
        VaultUiTheme.drawWithOwnColours(() -> {
            VaultUiTheme.Palette p = VaultUiTheme.currentPalette();
            fill(pose, 0, 0, width, height, 0xCC0D0D10);
            VaultUiTheme.drawBeveledPanel(pose, panelX, panelY, panelW, panelH, p);

            renderHeader(pose, mouseX, mouseY, partialTick, p);
            renderSidebar(pose, mouseX, mouseY, p);
            renderSettingsList(pose, mouseX, mouseY, p);
            renderFooter(pose, mouseX, mouseY, p);
            renderUpdateTooltip(pose, mouseX, mouseY, p);
        });
    }

    private void renderHeader(PoseStack pose, int mouseX, int mouseY, float partialTick, VaultUiTheme.Palette p) {
        updateBadgeW = 0;
        hoveredUpdateNotice = null;
        String titleStr = title.getString();
        int tx = panelX + 12;
        int ty = panelY + 13;
        if (p.light()) {
            font.draw(pose, titleStr, tx, ty, p.titleTextRgb());
        } else {
            font.drawShadow(pose, titleStr, tx, ty, p.sectionAccentRgb());
        }
        tx += font.width(titleStr) + 8;

        if (!modVersion.isEmpty()) {
            String ver = "v" + modVersion;
            if (p.light()) {
                font.draw(pose, ver, tx, ty, p.summaryRgb());
            } else {
                font.drawShadow(pose, ver, tx, ty, p.summaryRgb());
            }
            tx += font.width(ver) + 8;
        }

        // Right-aligned status text (invalid/unsaved) just left of the search box so it never
        // collides with the clickable Update Available badge next to the version number.
        int headerRightLimit = searchBoxX - 8;
        if (state.hasInvalidInputs()) {
            String invalidMsg = new TranslatableComponent("vro.config.status.invalid").getString();
            int statusW = font.width(invalidMsg);
            int sx = headerRightLimit - statusW;
            if (sx > tx + 4) {
                if (p.light()) {
                    font.draw(pose, invalidMsg, sx, ty, p.invalidRgb());
                } else {
                    font.drawShadow(pose, invalidMsg, sx, ty, p.invalidRgb());
                }
                headerRightLimit = sx - 8;
            }
        } else if (state.isDirty()) {
            String dirtyMsg = new TranslatableComponent("vro.config.status.unsaved", state.dirtyCount()).getString();
            int statusW = font.width(dirtyMsg);
            int sx = headerRightLimit - statusW;
            if (sx > tx + 4) {
                if (p.light()) {
                    font.draw(pose, dirtyMsg, sx, ty, p.changedAccentRgb());
                } else {
                    font.drawShadow(pose, dirtyMsg, sx, ty, p.changedAccentRgb());
                }
                headerRightLimit = sx - 8;
            }
        }

        // Clickable Update Available pill right next to the version number.
        UpdateNotice updateNotice = UpdateNoticeService.currentNotice();
        if (updateNotice != null) {
            int availW = headerRightLimit - tx;
            if (availW >= 48) {
                boolean critical = updateNotice.severity() == UpdateNotice.Severity.CRITICAL;
                int accent = VaultUiTheme.updateAccentRgb(critical, p);
                String fullLabel = formatUpdateBadgeLabel(updateNotice, I18n::get);
                String fitted = fitPillText(fullLabel, availW - 8);
                int pillW = font.width(fitted) + 8;
                int pillY = panelY + 12;
                boolean hovered = VaultDialogs.hit(mouseX, mouseY, tx, pillY, pillW, 11);
                VaultUiTheme.drawInteractivePillBadge(pose, font, tx, pillY, fitted, accent, hovered, p);
                updateBadgeX = tx;
                updateBadgeY = pillY;
                updateBadgeW = pillW;
                updateBadgeH = 11;
                if (hovered) {
                    hoveredUpdateNotice = updateNotice;
                }
            }
        }

        // Search box frame + EditBox.
        VaultUiTheme.drawInsetPanel(pose, searchBoxX, searchBoxY, searchBoxW, 18, p);
        if (searchBox != null) {
            searchBox.setTextColor(p.labelRgb());
            searchBox.render(pose, mouseX, mouseY, partialTick);
        }
        boolean hasSearch = !state.searchQuery().isEmpty();
        boolean overClear = hasSearch && VaultDialogs.hit(mouseX, mouseY, searchClearX, searchBoxY, 16, 18);
        VaultUiTheme.drawVaultButton(pose, font, searchClearX, searchBoxY, 16, 18, "x", overClear, !hasSearch, p);
    }

    private void renderSidebar(PoseStack pose, int mouseX, int mouseY, VaultUiTheme.Palette p) {
        VaultUiTheme.drawInsetPanel(pose, sidebarX, sidebarY, SIDEBAR_WIDTH, sidebarH, p);
        Map<Category, Integer> dirtyCounts = state.dirtyCountsByCategory();

        int tabH = sidebarTabHeight();
        int stride = tabH + TAB_GAP;
        sidebarScrollOffset = Mth.clamp(sidebarScrollOffset, 0, maxSidebarScroll());
        int scrollPx = (int) Math.round(sidebarScrollOffset);
        boolean mouseInSidebar = VaultDialogs.hit(mouseX, mouseY, sidebarX, sidebarY, SIDEBAR_WIDTH, sidebarH);

        Window window = minecraft.getWindow();
        double scale = window.getGuiScale();
        int sx = (int) Math.floor((sidebarX + 2) * scale);
        int sy = (int) Math.floor(window.getHeight() - (sidebarY + sidebarH - 2) * scale);
        int sw = Math.max(0, (int) Math.ceil((SIDEBAR_WIDTH - 4) * scale));
        int sh = Math.max(0, (int) Math.ceil((sidebarH - 4) * scale));

        int y = sidebarY + 6 - scrollPx;
        RenderSystem.enableScissor(sx, sy, sw, sh);
        try {
            for (Category category : Category.values()) {
                if (y + tabH >= sidebarY && y <= sidebarY + sidebarH) {
                    int tx = sidebarX + 5;
                    int tw = SIDEBAR_WIDTH - 10;
                    boolean active = !state.isSearching() && state.activeCategory() == category;
                    boolean hovered = mouseInSidebar && VaultDialogs.hit(mouseX, mouseY, tx, y, tw, tabH);
                    int bg = active ? p.panelArgb() : (hovered ? p.tabHoverArgb() : p.tabInactiveArgb());
                    fill(pose, tx, y, tx + tw, y + tabH, p.outlineArgb());
                    fill(pose, tx + 1, y + 1, tx + tw - 1, y + tabH - 1, bg);
                    if (active) {
                        fill(pose, tx + 1, y + 1, tx + 4, y + tabH - 1, VaultUiTheme.opaque(p.sectionAccentRgb()));
                    }
                    String label = new TranslatableComponent(category.translationKey()).getString();
                    int dirtyInCat = dirtyCounts.getOrDefault(category, 0);
                    int maxLabelW = tw - (dirtyInCat > 0 ? 22 : 12);
                    String trimmed = font.plainSubstrByWidth(label, maxLabelW);
                    int labelColor = active ? (p.light() ? p.titleTextRgb() : p.sectionAccentRgb()) : p.labelRgb();
                    int ly = y + (tabH - 8) / 2;
                    if (p.light()) {
                        font.draw(pose, trimmed, tx + 8, ly, labelColor);
                    } else {
                        font.drawShadow(pose, trimmed, tx + 8, ly, labelColor);
                    }
                    if (dirtyInCat > 0) {
                        String badge = "*" + dirtyInCat;
                        int bx = tx + tw - font.width(badge) - 5;
                        if (p.light()) {
                            font.draw(pose, badge, bx, ly, p.changedAccentRgb());
                        } else {
                            font.drawShadow(pose, badge, bx, ly, p.changedAccentRgb());
                        }
                    }
                }
                y += stride;
            }
        } finally {
            RenderSystem.disableScissor();
        }

        // Compact legend at the bottom of the sidebar if there is room.
        int legendY = sidebarY + sidebarH - 42;
        if (maxSidebarScroll() <= 0 && legendY > y + 8) {
            fill(pose, sidebarX + 8, legendY - 5, sidebarX + SIDEBAR_WIDTH - 8, legendY - 4, p.ruleArgb());
            String l1 = new TranslatableComponent("vro.config.legend.modified").getString();
            String l2 = new TranslatableComponent("vro.config.legend.restart").getString();
            String l3 = new TranslatableComponent("vro.config.legend.expand").getString();
            drawText(pose, l1, sidebarX + 8, legendY, p.changedAccentRgb(), p);
            drawText(pose, l2, sidebarX + 8, legendY + 11, p.restartBadgeRgb(), p);
            drawText(pose, l3, sidebarX + 8, legendY + 22, p.summaryRgb(), p);
        }
    }

    private void renderSettingsList(PoseStack pose, int mouseX, int mouseY, VaultUiTheme.Palette p) {
        VaultUiTheme.drawInsetPanel(pose, listX, listY, listW, listH, p);

        boolean mouseInList = VaultDialogs.hit(mouseX, mouseY, listX, listY, listW, listH);
        int cardX = listX + 6;
        int cardW = listW - 12;

        Window window = minecraft.getWindow();
        double scale = window.getGuiScale();
        int sx = (int) Math.floor((listX + 2) * scale);
        int sy = (int) Math.floor(window.getHeight() - (listY + listH - 2) * scale);
        int sw = Math.max(0, (int) Math.ceil((listW - 4) * scale));
        int sh = Math.max(0, (int) Math.ceil((listH - 4) * scale));

        RenderSystem.enableScissor(sx, sy, sw, sh);
        try {
            int scrollPx = (int) Math.round(scrollOffset);
            for (RowLayout row : rows) {
                int drawY = listY + row.y() - scrollPx;
                if (drawY + row.height() < listY || drawY > listY + listH) {
                    continue;
                }
                switch (row.kind()) {
                    case SECTION_HEADER -> VaultUiTheme.drawSectionHeader(
                            pose, font, cardX + 2, drawY + 4, cardW - 4, row.headingText(), p);
                    case EMPTY_NOTICE -> {
                        int nx = cardX + (cardW - font.width(row.headingText())) / 2;
                        drawText(pose, row.headingText(), nx, drawY + 4, p.summaryRgb(), p);
                    }
                    case SETTING -> renderSettingCard(pose, row, cardX, drawY, cardW, mouseX, mouseY, mouseInList, p);
                    case ACTION_BENCHMARK, ACTION_BUG_REPORT ->
                            renderActionCard(pose, row, cardX, drawY, cardW, mouseX, mouseY, mouseInList, p);
                }
            }
        } finally {
            RenderSystem.disableScissor();
        }

        boolean overBar = draggingScrollbar
                || VaultDialogs.hit(mouseX, mouseY, scrollBarX - 2, listY, SCROLLBAR_WIDTH + 4, listH);
        VaultUiTheme.drawSlimScrollbar(
                pose, scrollBarX, listY, listH, scrollOffset, maxScroll(), listH, contentHeight, overBar, p);
    }

    private void renderSettingCard(
            PoseStack pose,
            RowLayout row,
            int cardX,
            int cardY,
            int cardW,
            int mouseX,
            int mouseY,
            boolean mouseInList,
            VaultUiTheme.Palette p
    ) {
        Setting setting = row.setting();
        boolean hovered = mouseInList && VaultDialogs.hit(mouseX, mouseY, cardX, cardY, cardW, row.height());
        boolean modified = state.isModified(setting);
        boolean invalid = state.isInvalid(setting);

        int border = invalid ? VaultUiTheme.opaque(p.invalidRgb()) : p.outlineArgb();
        fill(pose, cardX, cardY, cardX + cardW, cardY + row.height(), border);
        fill(pose, cardX + 1, cardY + 1, cardX + cardW - 1, cardY + row.height() - 1, p.panelArgb());
        if (hovered) {
            fill(pose, cardX + 1, cardY + 1, cardX + cardW - 1, cardY + row.height() - 1, p.rowHoverArgb());
        }
        if (modified) {
            int stripe = invalid ? VaultUiTheme.opaque(p.invalidRgb()) : VaultUiTheme.opaque(p.changedAccentRgb());
            fill(pose, cardX + 1, cardY + 1, cardX + 3, cardY + row.height() - 1, stripe);
        }

        int textX = cardX + CARD_PADDING + 2;
        int labelY = cardY + CARD_PADDING;
        String chevron = state.isExpanded(setting) ? "v " : "> ";
        drawText(pose, chevron, textX, labelY, p.summaryRgb(), p);
        int cursorX = textX + font.width(chevron);

        if (modified) {
            drawText(pose, "* ", cursorX, labelY, invalid ? p.invalidRgb() : p.changedAccentRgb(), p);
            cursorX += font.width("* ");
        }

        int maxTitleRight = cardX + row.controlX() - 8;
        String restartBadge = setting.restartRequired()
                ? " " + new TranslatableComponent("vro.config.badge.restart").getString()
                : "";
        int badgeW = restartBadge.isEmpty() ? 0 : font.width(restartBadge);
        int availTitleW = Math.max(40, maxTitleRight - cursorX - badgeW);
        String labelTrimmed = font.plainSubstrByWidth(row.headingText(), availTitleW);
        drawText(pose, labelTrimmed, cursorX, labelY, p.labelRgb(), p);
        if (!restartBadge.isEmpty()) {
            drawText(pose, restartBadge, cursorX + font.width(labelTrimmed), labelY, p.restartBadgeRgb(), p);
        }

        int sy = labelY + 11;
        for (FormattedCharSequence line : row.summaryLines()) {
            drawCharSeq(pose, line, textX, sy, p.summaryRgb(), p);
            sy += 10;
        }

        // Control widget.
        int cx = cardX + row.controlX();
        int cy = cardY + row.controlY();
        renderControl(pose, setting, cx, cy, mouseX, mouseY, mouseInList, p);

        // Per-row Reset button.
        int rx = cardX + row.resetX();
        int ry = cardY + row.resetY();
        boolean canReset = state.isNonDefault(setting);
        boolean overReset = canReset && mouseInList && VaultDialogs.hit(mouseX, mouseY, rx, ry, RESET_WIDTH, CONTROL_HEIGHT);
        VaultUiTheme.drawVaultButton(pose, font, rx, ry, RESET_WIDTH, CONTROL_HEIGHT, "R", overReset, !canReset, p);

        // Expanded description panel.
        if (state.isExpanded(setting) && !row.tooltipLines().isEmpty()) {
            int expX = cardX + CARD_PADDING;
            int expY = sy + 3;
            int expW = cardW - CARD_PADDING * 2;
            int expH = cardY + row.height() - expY - CARD_PADDING + 1;
            if (expH > 10) {
                fill(pose, expX, expY, expX + expW, expY + expH, p.expandedBgArgb());
                fill(pose, expX, expY, expX + 2, expY + expH, VaultUiTheme.opaque(p.sectionAccentRgb()));
                int ty = expY + 4;
                for (FormattedCharSequence line : row.tooltipLines()) {
                    drawCharSeq(pose, line, expX + 7, ty, p.tooltipTextRgb(), p);
                    ty += 10;
                }
                if (row.metaLine() != null) {
                    drawText(pose, row.metaLine(), expX + 7, ty + 2, p.summaryRgb(), p);
                }
            }
        }
    }

    private void renderActionCard(
            PoseStack pose,
            RowLayout row,
            int cardX,
            int cardY,
            int cardW,
            int mouseX,
            int mouseY,
            boolean mouseInList,
            VaultUiTheme.Palette p
    ) {
        boolean expanded = row.kind() == RowKind.ACTION_BENCHMARK ? expandedBenchmarkCard : expandedBugReportCard;
        boolean hovered = mouseInList && VaultDialogs.hit(mouseX, mouseY, cardX, cardY, cardW, row.height());
        fill(pose, cardX, cardY, cardX + cardW, cardY + row.height(), p.outlineArgb());
        fill(pose, cardX + 1, cardY + 1, cardX + cardW - 1, cardY + row.height() - 1, p.panelArgb());
        fill(pose, cardX + 1, cardY + 1, cardX + 3, cardY + row.height() - 1, VaultUiTheme.opaque(p.sectionAccentRgb()));
        if (hovered) {
            fill(pose, cardX + 1, cardY + 1, cardX + cardW - 1, cardY + row.height() - 1, p.rowHoverArgb());
        }

        int textX = cardX + CARD_PADDING + 2;
        int labelY = cardY + CARD_PADDING;
        String chevron = expanded ? "v " : "> ";
        drawText(pose, chevron, textX, labelY, p.summaryRgb(), p);
        drawText(pose, row.headingText(), textX + font.width(chevron), labelY, p.sectionAccentRgb(), p);

        int sy = labelY + 11;
        for (FormattedCharSequence line : row.summaryLines()) {
            drawCharSeq(pose, line, textX, sy, p.summaryRgb(), p);
            sy += 10;
        }

        int bx = cardX + row.controlX();
        int by = cardY + row.controlY();
        boolean overBtn = mouseInList && VaultDialogs.hit(mouseX, mouseY, bx, by, CONTROL_WIDTH, CONTROL_HEIGHT);
        String btnLabel = row.kind() == RowKind.ACTION_BENCHMARK
                ? new TranslatableComponent(
                        BenchmarkFrameHook.isRunning()
                                ? "vro.config.button.gpu_benchmark_cancel"
                                : "vro.config.button.gpu_benchmark").getString()
                : new TranslatableComponent("vro.config.button.report_bug").getString();
        VaultUiTheme.drawVaultButton(pose, font, bx, by, CONTROL_WIDTH, CONTROL_HEIGHT, btnLabel, overBtn, false, p);

        if (expanded && !row.tooltipLines().isEmpty()) {
            int expX = cardX + CARD_PADDING;
            int expY = sy + 3;
            int expW = cardW - CARD_PADDING * 2;
            int expH = cardY + row.height() - expY - CARD_PADDING + 1;
            if (expH > 10) {
                fill(pose, expX, expY, expX + expW, expY + expH, p.expandedBgArgb());
                fill(pose, expX, expY, expX + 2, expY + expH, VaultUiTheme.opaque(p.sectionAccentRgb()));
                int ty = expY + 4;
                for (FormattedCharSequence line : row.tooltipLines()) {
                    drawCharSeq(pose, line, expX + 7, ty, p.tooltipTextRgb(), p);
                    ty += 10;
                }
            }
        }
    }

    private void renderControl(
            PoseStack pose,
            Setting setting,
            int x,
            int y,
            int mouseX,
            int mouseY,
            boolean mouseInList,
            VaultUiTheme.Palette p
    ) {
        Object defaultVal = state.defaultValue(setting);
        Object draftVal = state.draftValue(setting);
        boolean over = mouseInList && VaultDialogs.hit(mouseX, mouseY, x, y, CONTROL_WIDTH, CONTROL_HEIGHT);

        if (defaultVal instanceof Boolean) {
            boolean on = Boolean.TRUE.equals(draftVal);
            int pillX = x + CONTROL_WIDTH - 64;
            boolean overPill = mouseInList && VaultDialogs.hit(mouseX, mouseY, pillX, y, 64, CONTROL_HEIGHT);
            VaultUiTheme.drawPillToggle(pose, font, pillX, y, 64, CONTROL_HEIGHT, on, overPill, p);
            return;
        }

        if (defaultVal instanceof Enum<?>) {
            String text = "< " + formatValue(draftVal) + " >";
            VaultUiTheme.drawVaultButton(pose, font, x, y, CONTROL_WIDTH, CONTROL_HEIGHT, text, over, false, p);
            return;
        }

        if (defaultVal instanceof Integer) {
            int[] range = state.intRange(setting);
            if (VroVaultSettingsState.usesSlider(range)) {
                int current = draftVal instanceof Integer i ? i : (Integer) defaultVal;
                double frac = VroVaultSettingsState.sliderFraction(current, range[0], range[1]);
                boolean active = draggingSlider == setting || over;
                VaultUiTheme.drawSlider(
                        pose, font, x, y, CONTROL_WIDTH, CONTROL_HEIGHT, frac, Integer.toString(current), active, p);
                return;
            }

            // Wide integer: [-] [ validated numeric input ] [+]
            int minusX = x;
            int boxX = x + STEP_BTN_WIDTH + 2;
            int boxW = CONTROL_WIDTH - (STEP_BTN_WIDTH + 2) * 2;
            int plusX = boxX + boxW + 2;

            boolean overMinus = mouseInList && VaultDialogs.hit(mouseX, mouseY, minusX, y, STEP_BTN_WIDTH, CONTROL_HEIGHT);
            boolean overPlus = mouseInList && VaultDialogs.hit(mouseX, mouseY, plusX, y, STEP_BTN_WIDTH, CONTROL_HEIGHT);
            VaultUiTheme.drawVaultButton(pose, font, minusX, y, STEP_BTN_WIDTH, CONTROL_HEIGHT, "-", overMinus, false, p);
            VaultUiTheme.drawVaultButton(pose, font, plusX, y, STEP_BTN_WIDTH, CONTROL_HEIGHT, "+", overPlus, false, p);

            boolean isFocused = setting.equals(focusedNumeric);
            boolean invalid = state.isInvalid(setting);
            int borderColor = invalid
                    ? VaultUiTheme.opaque(p.invalidRgb())
                    : (isFocused ? VaultUiTheme.opaque(p.sectionAccentRgb()) : p.outlineArgb());
            fill(pose, boxX, y, boxX + boxW, y + CONTROL_HEIGHT, borderColor);
            fill(pose, boxX + 1, y + 1, boxX + boxW - 1, y + CONTROL_HEIGHT - 1, p.slotArgb());

            String raw = state.numericInputText(setting);
            String shown = font.plainSubstrByWidth(raw, Math.max(10, boxW - 8));
            if (isFocused && numericSelectedAll && !shown.isEmpty()) {
                fill(pose, boxX + 2, y + 2, boxX + boxW - 2, y + CONTROL_HEIGHT - 2, 0x553366AA);
            }
            boolean blink = isFocused && !numericSelectedAll && (caretTicks / 8) % 2 == 0;
            String display = blink ? shown + "_" : shown;
            int color = invalid ? p.invalidRgb() : p.labelRgb();
            int tx = boxX + (boxW - font.width(shown)) / 2;
            int ty = y + (CONTROL_HEIGHT - 8) / 2;
            drawText(pose, display, Math.max(boxX + 4, tx), ty, color, p);
        }
    }

    private void renderFooter(PoseStack pose, int mouseX, int mouseY, VaultUiTheme.Palette p) {
        fill(pose, panelX + 10, footerY - 5, panelX + panelW - 10, footerY - 4, p.ruleArgb());
        boolean invalid = state.hasInvalidInputs();
        for (FooterButton btn : footerButtons) {
            boolean disabled = btn.id().equals("save") ? invalid : btn.disabled();
            boolean hovered = !disabled && VaultDialogs.hit(mouseX, mouseY, btn.x(), btn.y(), btn.w(), btn.h());
            VaultUiTheme.drawVaultButton(
                    pose, font, btn.x(), btn.y(), btn.w(), btn.h(), btn.label(), hovered, disabled, p);
        }
    }

    private void drawText(PoseStack pose, String text, int x, int y, int color, VaultUiTheme.Palette p) {
        if (p.light()) {
            font.draw(pose, text, x, y, color);
        } else {
            font.drawShadow(pose, text, x, y, color);
        }
    }

    private void drawCharSeq(PoseStack pose, FormattedCharSequence seq, int x, int y, int color, VaultUiTheme.Palette p) {
        if (p.light()) {
            font.draw(pose, seq, x, y, color);
        } else {
            font.drawShadow(pose, seq, x, y, color);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (VaultDialogs.hit(mouseX, mouseY, sidebarX, sidebarY, SIDEBAR_WIDTH, sidebarH)
                && maxSidebarScroll() > 0) {
            clearNumericFocus();
            sidebarScrollOffset = Mth.clamp(sidebarScrollOffset - delta * 22.0, 0, maxSidebarScroll());
            return true;
        }
        if (VaultDialogs.hit(mouseX, mouseY, listX, listY, listW + SCROLLBAR_WIDTH + 6, listH)) {
            clearNumericFocus();
            scrollOffset = Mth.clamp(scrollOffset - delta * 26.0, 0, maxScroll());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    private void renderUpdateTooltip(PoseStack pose, int mouseX, int mouseY, VaultUiTheme.Palette p) {
        UpdateNotice notice = hoveredUpdateNotice;
        if (notice == null) {
            return;
        }
        boolean critical = notice.severity() == UpdateNotice.Severity.CRITICAL;
        int headerRgb = VaultUiTheme.updateAccentRgb(critical, p);
        String header = I18n.get(
                critical ? "vro.config.update.tooltip.critical" : "vro.config.update.tooltip.normal",
                notice.targetVersion()
        );
        List<FormattedCharSequence> body = notice.message().isBlank()
                ? List.of()
                : font.split(new TextComponent(notice.message()), 260);
        String hint = UpdateNoticeService.isSafeDownloadUrl(notice.downloadUrl())
                ? I18n.get("vro.config.update.tooltip.click")
                : null;
        int hintRgb = p.light() ? 0x1A6B8A : 0x55FFFF;
        VaultUiTheme.drawTooltipBox(
                pose, font, mouseX, mouseY, panelX, panelY, panelW, panelH,
                header, headerRgb, body, hint, hintRgb, p
        );
    }

    private String fitPillText(String text, int maxTextWidth) {
        if (maxTextWidth <= 0) {
            return "";
        }
        if (font.width(text) <= maxTextWidth) {
            return text;
        }
        String ellipsis = "...";
        int ellipsisW = font.width(ellipsis);
        if (maxTextWidth <= ellipsisW) {
            return font.plainSubstrByWidth(text, maxTextWidth);
        }
        return font.plainSubstrByWidth(text, maxTextWidth - ellipsisW) + ellipsis;
    }

    static String formatUpdateBadgeLabel(
            UpdateNotice notice,
            BiFunction<String, Object[], String> translator
    ) {
        String key = notice.severity() == UpdateNotice.Severity.CRITICAL
                ? "vro.config.update.badge.critical"
                : "vro.config.update.badge.normal";
        String base = translator.apply(key, new Object[] {notice.targetVersion()});
        if (notice.message() != null && !notice.message().isBlank()) {
            return base + " - " + notice.message().trim();
        }
        return base;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // Clickable title-bar update badge -> confirm & open CurseForge download page.
        if (button == 0 && updateBadgeW > 0
                && VaultDialogs.hit(mouseX, mouseY, updateBadgeX, updateBadgeY, updateBadgeW, updateBadgeH)) {
            UpdateNotice notice = UpdateNoticeService.currentNotice();
            if (notice != null && UpdateNoticeService.isSafeDownloadUrl(notice.downloadUrl())) {
                VaultDialogs.playClick();
                clearNumericFocus();
                if (searchBox != null && searchBox.isFocused()) {
                    searchBox.setFocus(false);
                    setFocused(null);
                }
                String url = notice.downloadUrl();
                minecraft.setScreen(new ConfirmLinkScreen(confirmed -> {
                    if (confirmed) {
                        Util.getPlatform().openUri(url);
                    }
                    minecraft.setScreen(this);
                }, url, true));
                return true;
            }
        }

        // Search clear button.
        if (button == 0 && !state.searchQuery().isEmpty()
                && VaultDialogs.hit(mouseX, mouseY, searchClearX, searchBoxY, 16, 18)) {
            VaultDialogs.playClick();
            searchBox.setValue("");
            searchBox.setFocus(false);
            setFocused(null);
            clearNumericFocus();
            return true;
        }

        // Search input box.
        if (VaultDialogs.hit(mouseX, mouseY, searchBoxX, searchBoxY, searchBoxW, 18)) {
            clearNumericFocus();
            searchBox.setFocus(true);
            setFocused(searchBox);
            return searchBox.mouseClicked(mouseX, mouseY, button);
        } else if (searchBox != null && searchBox.isFocused()) {
            searchBox.setFocus(false);
            setFocused(null);
        }

        // Scrollbar drag start.
        if (button == 0 && maxScroll() > 0
                && VaultDialogs.hit(mouseX, mouseY, scrollBarX - 2, listY, SCROLLBAR_WIDTH + 4, listH)) {
            clearNumericFocus();
            draggingScrollbar = true;
            updateScrollFromMouse(mouseY);
            return true;
        }

        // Sidebar category tabs.
        if (button == 0 && VaultDialogs.hit(mouseX, mouseY, sidebarX, sidebarY, SIDEBAR_WIDTH, sidebarH)) {
            clearNumericFocus();
            int tabH = sidebarTabHeight();
            int stride = tabH + TAB_GAP;
            int y = sidebarY + 6 - (int) Math.round(sidebarScrollOffset);
            for (Category category : Category.values()) {
                if (y + tabH >= sidebarY && y <= sidebarY + sidebarH
                        && VaultDialogs.hit(mouseX, mouseY, sidebarX + 5, y, SIDEBAR_WIDTH - 10, tabH)) {
                    VaultDialogs.playClick();
                    if (state.isSearching()) {
                        searchBox.setValue("");
                    }
                    state.setActiveCategory(category);
                    scrollOffset = 0;
                    rebuildRows();
                    return true;
                }
                y += stride;
            }
        }

        // Footer buttons.
        if (button == 0) {
            for (FooterButton btn : footerButtons) {
                boolean disabled = btn.id().equals("save") ? state.hasInvalidInputs() : btn.disabled();
                if (!disabled && VaultDialogs.hit(mouseX, mouseY, btn.x(), btn.y(), btn.w(), btn.h())) {
                    clearNumericFocus();
                    VaultDialogs.playClick();
                    handleFooterAction(btn.id());
                    return true;
                }
            }
        }

        // Settings cards inside viewport.
        if (VaultDialogs.hit(mouseX, mouseY, listX, listY, listW, listH)) {
            int cardX = listX + 6;
            int cardW = listW - 12;
            int scrollPx = (int) Math.round(scrollOffset);
            for (RowLayout row : rows) {
                int drawY = listY + row.y() - scrollPx;
                if (!VaultDialogs.hit(mouseX, mouseY, cardX, drawY, cardW, row.height())) {
                    continue;
                }
                if (row.kind() == RowKind.ACTION_BENCHMARK || row.kind() == RowKind.ACTION_BUG_REPORT) {
                    clearNumericFocus();
                    int bx = cardX + row.controlX();
                    int by = drawY + row.controlY();
                    if (button == 0 && VaultDialogs.hit(mouseX, mouseY, bx, by, CONTROL_WIDTH, CONTROL_HEIGHT)) {
                        VaultDialogs.playClick();
                        if (row.kind() == RowKind.ACTION_BENCHMARK) {
                            requestGpuBenchmark();
                        } else {
                            openBugReport();
                        }
                        return true;
                    }
                    if (button == 0) {
                        VaultDialogs.playClick();
                        if (row.kind() == RowKind.ACTION_BENCHMARK) {
                            expandedBenchmarkCard = !expandedBenchmarkCard;
                        } else {
                            expandedBugReportCard = !expandedBugReportCard;
                        }
                        rebuildRows();
                        return true;
                    }
                }
                if (row.kind() == RowKind.SETTING) {
                    return handleSettingRowClick(row, cardX, drawY, mouseX, mouseY, button);
                }
            }
        }

        clearNumericFocus();
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean handleSettingRowClick(
            RowLayout row,
            int cardX,
            int drawY,
            double mouseX,
            double mouseY,
            int button
    ) {
        Setting setting = row.setting();
        int rx = cardX + row.resetX();
        int ry = drawY + row.resetY();
        if (button == 0 && VaultDialogs.hit(mouseX, mouseY, rx, ry, RESET_WIDTH, CONTROL_HEIGHT)) {
            clearNumericFocus();
            if (state.isNonDefault(setting)) {
                VaultDialogs.playClick();
                state.resetToDefault(setting);
            }
            return true;
        }

        int cx = cardX + row.controlX();
        int cy = drawY + row.controlY();
        Object def = state.defaultValue(setting);
        if (def instanceof Boolean) {
            int pillX = cx + CONTROL_WIDTH - 64;
            if (button == 0 && VaultDialogs.hit(mouseX, mouseY, pillX, cy, 64, CONTROL_HEIGHT)) {
                clearNumericFocus();
                VaultDialogs.playClick();
                state.toggleBoolean(setting);
                return true;
            }
        } else if (VaultDialogs.hit(mouseX, mouseY, cx, cy, CONTROL_WIDTH, CONTROL_HEIGHT)) {
            if (def instanceof Enum<?> && (button == 0 || button == 1)) {
                clearNumericFocus();
                VaultDialogs.playClick();
                state.cycleEnum(setting, button == 1 ? -1 : 1);
                return true;
            }
            if (def instanceof Integer && button == 0) {
                int[] range = state.intRange(setting);
                if (VroVaultSettingsState.usesSlider(range)) {
                    clearNumericFocus();
                    draggingSlider = setting;
                    draggingSliderX = cx;
                    draggingSliderW = CONTROL_WIDTH;
                    updateSliderFromMouse(mouseX);
                    return true;
                }
                int minusX = cx;
                int boxX = cx + STEP_BTN_WIDTH + 2;
                int boxW = CONTROL_WIDTH - (STEP_BTN_WIDTH + 2) * 2;
                int plusX = boxX + boxW + 2;
                int step = hasShiftDown() ? 16 : 1;
                if (VaultDialogs.hit(mouseX, mouseY, minusX, cy, STEP_BTN_WIDTH, CONTROL_HEIGHT)) {
                    clearNumericFocus();
                    VaultDialogs.playClick();
                    state.stepInt(setting, -step);
                    return true;
                }
                if (VaultDialogs.hit(mouseX, mouseY, plusX, cy, STEP_BTN_WIDTH, CONTROL_HEIGHT)) {
                    clearNumericFocus();
                    VaultDialogs.playClick();
                    state.stepInt(setting, step);
                    return true;
                }
                if (VaultDialogs.hit(mouseX, mouseY, boxX, cy, boxW, CONTROL_HEIGHT)) {
                    focusedNumeric = setting;
                    numericSelectedAll = false;
                    caretTicks = 0;
                    return true;
                }
            }
        }

        // Clicking anywhere else on the card toggles its expanded description.
        if (button == 0) {
            clearNumericFocus();
            VaultDialogs.playClick();
            state.toggleExpanded(setting);
            rebuildRows();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0) {
            if (draggingScrollbar) {
                updateScrollFromMouse(mouseY);
                return true;
            }
            if (draggingSlider != null) {
                updateSliderFromMouse(mouseX);
                return true;
            }
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) {
            draggingScrollbar = false;
            draggingSlider = null;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void updateScrollFromMouse(double mouseY) {
        double max = maxScroll();
        if (max <= 0) {
            scrollOffset = 0;
            return;
        }
        double fraction = Mth.clamp((mouseY - listY) / Math.max(1.0, listH), 0.0, 1.0);
        scrollOffset = fraction * max;
    }

    private void updateSliderFromMouse(double mouseX) {
        if (draggingSlider == null) {
            return;
        }
        int[] range = state.intRange(draggingSlider);
        if (range == null) {
            return;
        }
        double fraction = (mouseX - (draggingSliderX + 1)) / Math.max(1.0, draggingSliderW - 2);
        int value = VroVaultSettingsState.sliderValueFromFraction(fraction, range[0], range[1]);
        state.setInt(draggingSlider, value);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (focusedNumeric != null) {
            String base = numericSelectedAll ? "" : state.numericInputText(focusedNumeric);
            if (Character.isDigit(codePoint) || (codePoint == '-' && base.isEmpty())) {
                if (base.length() < 9) {
                    numericSelectedAll = false;
                    state.setNumericText(focusedNumeric, base + codePoint);
                }
                return true;
            }
            return true;
        }
        if (searchBox != null && searchBox.isFocused()) {
            return searchBox.charTyped(codePoint, modifiers);
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (focusedNumeric != null) {
            if (keyCode == 256 || keyCode == 257 || keyCode == 335) { // ESC / Enter / Numpad Enter
                clearNumericFocus();
                return true;
            }
            if (Screen.isSelectAll(keyCode)) {
                numericSelectedAll = true;
                return true;
            }
            if (Screen.isPaste(keyCode)) {
                String pasted = minecraft.keyboardHandler.getClipboard();
                String base = numericSelectedAll ? "" : state.numericInputText(focusedNumeric);
                StringBuilder out = new StringBuilder(base);
                if (pasted != null) {
                    for (int i = 0; i < pasted.length() && out.length() < 9; i++) {
                        char ch = pasted.charAt(i);
                        if (Character.isDigit(ch) || (ch == '-' && out.length() == 0)) {
                            out.append(ch);
                        }
                    }
                }
                numericSelectedAll = false;
                state.setNumericText(focusedNumeric, out.toString());
                return true;
            }
            if (keyCode == 259) { // Backspace
                String current = state.numericInputText(focusedNumeric);
                if (numericSelectedAll) {
                    numericSelectedAll = false;
                    state.setNumericText(focusedNumeric, "");
                } else if (!current.isEmpty()) {
                    state.setNumericText(focusedNumeric, current.substring(0, current.length() - 1));
                }
                return true;
            }
            if (keyCode == 261) { // Delete
                numericSelectedAll = false;
                state.setNumericText(focusedNumeric, "");
                return true;
            }
            return true;
        }
        if (searchBox != null && searchBox.isFocused()) {
            if (keyCode == 256) { // ESC unfocuses search first.
                searchBox.setFocus(false);
                setFocused(null);
                return true;
            }
            if (searchBox.keyPressed(keyCode, scanCode, modifiers)) {
                return true;
            }
        }
        if (keyCode == 256) { // ESC -> dirty check.
            requestCancel();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        requestCancel();
    }

    private void handleFooterAction(String id) {
        switch (id) {
            case "defaults" -> confirmDefaults();
            case "experimental" -> confirmExperimental();
            case "benchmark" -> requestGpuBenchmark();
            case "bug_report" -> openBugReport();
            case "cancel" -> requestCancel();
            case "save" -> saveAndClose();
            default -> {
            }
        }
    }

    private void saveAndClose() {
        if (state.hasInvalidInputs()) {
            return;
        }
        if (!state.isDirty()) {
            minecraft.setScreen(parent);
            return;
        }
        ConfigSettingStore.SaveResult result = ConfigSettingStore.applyWithResult(state.changedValues());
        if (!result.success()) {
            showSaveFailed(result, this);
            return;
        }
        state.markSaved(ConfigSettingStore.currentValues());
        if (result.restartRequired().isEmpty()) {
            minecraft.setScreen(parent);
        } else {
            showRestartNotice(result.restartRequired(), parent);
        }
    }

    private void requestCancel() {
        if (!state.isDirty()) {
            minecraft.setScreen(parent);
            return;
        }
        showOwned(new VaultDialogs.ConfirmDialog(
                new TranslatableComponent("vro.config.dialog.discard.title"),
                new TranslatableComponent("vro.config.dialog.discard.message"),
                new TranslatableComponent("vro.config.dialog.discard.confirm").getString(),
                new TranslatableComponent("vro.config.dialog.discard.keep").getString(),
                confirmed -> {
                    if (confirmed) {
                        minecraft.setScreen(parent);
                    } else {
                        showOwned(this);
                    }
                }
        ));
    }

    private void confirmDefaults() {
        showOwned(new VaultDialogs.ConfirmDialog(
                new TranslatableComponent("vro.config.dialog.default.title"),
                new TranslatableComponent("vro.config.dialog.default.message"),
                confirmed -> {
                    if (!confirmed) {
                        showOwned(this);
                        return;
                    }
                    applyPreset(ConfigSettingStore.defaults());
                }
        ));
    }

    private void confirmExperimental() {
        List<Setting> changes = ConfigSettingStore.experimentalChanges(ConfigSettingStore.currentValues());
        if (changes.isEmpty()) {
            showOwned(new VaultDialogs.AlertDialog(
                    new TranslatableComponent("vro.config.dialog.experimental.title"),
                    new TranslatableComponent("vro.config.dialog.experimental.none"),
                    () -> showOwned(this)
            ));
            return;
        }
        Map<Setting, Object> values = new LinkedHashMap<>();
        changes.forEach(setting -> values.put(setting, Boolean.TRUE));
        showOwned(new VaultDialogs.ConfirmDialog(
                new TranslatableComponent("vro.config.dialog.experimental.title"),
                new TranslatableComponent("vro.config.dialog.experimental.message", list(changes)),
                confirmed -> {
                    if (!confirmed) {
                        showOwned(this);
                        return;
                    }
                    applyPreset(values);
                }
        ));
    }

    private void applyPreset(Map<Setting, Object> values) {
        ConfigSettingStore.SaveResult result = ConfigSettingStore.applyWithResult(values);
        if (!result.success()) {
            showSaveFailed(result, this);
            return;
        }
        state.markSaved(ConfigSettingStore.currentValues());
        rebuildRows();
        if (result.restartRequired().isEmpty()) {
            showOwned(this);
        } else {
            showRestartNotice(result.restartRequired(), this);
        }
    }

    private void showSaveFailed(ConfigSettingStore.SaveResult result, Screen returnTo) {
        String detail = result.error() == null || result.error().isBlank()
                ? "Could not write settings to disk."
                : result.error();
        showOwned(new VaultDialogs.AlertDialog(
                new TranslatableComponent("vro.config.dialog.save_failed.title"),
                new TranslatableComponent("vro.config.dialog.save_failed.message", detail),
                () -> showOwned(returnTo)
        ));
    }

    /**
     * Enforces both the title-screen {@code no_world} guard and the Opus review rule that unsaved
     * edits are never silently dropped before starting the GPU benchmark.
     */
    private void requestGpuBenchmark() {
        if (BenchmarkFrameHook.isRunning()) {
            String message = BenchmarkFrameHook.cancel();
            if (minecraft.player != null) {
                minecraft.player.displayClientMessage(new TextComponent("[VRO] " + message), false);
            }
            rebuildFooterButtons();
            rebuildRows();
            return;
        }
        boolean inWorld = minecraft.level != null && minecraft.player != null;
        BenchmarkAction action = state.benchmarkAction(inWorld);
        Component title = new TranslatableComponent("vro.benchmark.confirm.title");
        if (action == BenchmarkAction.NO_WORLD) {
            showOwned(new VaultDialogs.AlertDialog(
                    title,
                    new TranslatableComponent("vro.benchmark.confirm.no_world"),
                    () -> showOwned(this)
            ));
            return;
        }
        if (action == BenchmarkAction.PROMPT_UNSAVED) {
            boolean invalid = state.hasInvalidInputs();
            Component msg = new TranslatableComponent(invalid
                    ? "vro.benchmark.unsaved.message.invalid"
                    : "vro.benchmark.unsaved.message");
            showOwned(new VaultDialogs.ChoiceDialog(
                    new TranslatableComponent("vro.benchmark.unsaved.title"),
                    msg,
                    new TranslatableComponent("vro.benchmark.unsaved.save_and_run").getString(),
                    new TranslatableComponent("vro.benchmark.unsaved.discard_and_run").getString(),
                    new TranslatableComponent("gui.cancel").getString(),
                    invalid,
                    choice -> {
                        if (choice == 0 && !state.hasInvalidInputs()) {
                            ConfigSettingStore.SaveResult result =
                                    ConfigSettingStore.applyWithResult(state.changedValues());
                            if (!result.success()) {
                                showSaveFailed(result, this);
                                return;
                            }
                            state.markSaved(ConfigSettingStore.currentValues());
                            if (!result.restartRequired().isEmpty()) {
                                showRestartNoticeThen(result.restartRequired(), () -> showBenchmarkConfirm(false));
                            } else {
                                showBenchmarkConfirm(false);
                            }
                        } else if (choice == 1) {
                            // Defer discarding until the benchmark confirm dialog is actually accepted,
                            // so cancelling on the benchmark confirm brings unsaved edits back intact.
                            showBenchmarkConfirm(true);
                        } else {
                            showOwned(this);
                        }
                    }
            ));
            return;
        }
        showBenchmarkConfirm(false);
    }

    private void showBenchmarkConfirm(boolean discardOnConfirm) {
        double estSeconds = BenchmarkFrameHook.estimatedTotalSeconds();
        if (estSeconds <= 0) {
            showOwned(new VaultDialogs.AlertDialog(
                    new TranslatableComponent("vro.benchmark.confirm.title"),
                    new TextComponent("No GPU toggles are currently available to benchmark."),
                    () -> showOwned(this)
            ));
            return;
        }
        int minutes = Math.max(1, (int) Math.round(estSeconds / 60.0));
        String durationText = estSeconds < 60
                ? String.format(java.util.Locale.ROOT, "%.0f s", estSeconds)
                : String.format(java.util.Locale.ROOT, "%d min (%.0f s)", minutes, estSeconds);
        showOwned(new VaultDialogs.ConfirmDialog(
                new TranslatableComponent("vro.benchmark.confirm.title"),
                new TranslatableComponent("vro.benchmark.confirm.message", durationText),
                confirmed -> {
                    if (!confirmed) {
                        showOwned(this);
                        return;
                    }
                    if (discardOnConfirm) {
                        state.discardChanges();
                    }
                    startBenchmark(true);
                }
        ));
    }

    private void startBenchmark(boolean crowdedScene) {
        BenchmarkFrameHook.StartResult result = BenchmarkFrameHook.startWithResult(crowdedScene);
        if (result.started()) {
            minecraft.setScreen(null);
            if (minecraft.player != null) {
                minecraft.player.displayClientMessage(new TextComponent("[VRO] " + result.message()), false);
            }
            return;
        }
        if (result.actorRejected() && crowdedScene) {
            showOwned(new VaultDialogs.ConfirmDialog(
                    new TranslatableComponent("vro.benchmark.confirm.title"),
                    new TextComponent(result.message()),
                    "Run current view",
                    new TranslatableComponent("gui.cancel").getString(),
                    retry -> {
                        if (retry) {
                            startBenchmark(false);
                        } else {
                            showOwned(this);
                        }
                    }
            ));
            return;
        }
        showOwned(new VaultDialogs.AlertDialog(
                new TranslatableComponent("vro.benchmark.confirm.title"),
                new TextComponent(result.message()),
                () -> showOwned(this)
        ));
    }

    private void openBugReport() {
        showOwned(new BugReportScreen(this));
    }

    private void showRestartNotice(List<Setting> restart, Screen next) {
        showRestartNoticeThen(restart, () -> {
            if (next == this) {
                showOwned(this);
            } else {
                minecraft.setScreen(next);
            }
        });
    }

    private void showRestartNoticeThen(List<Setting> restart, Runnable afterOk) {
        boolean arena = VroVaultSettingsState.requiresArenaMessage(restart);
        showOwned(new VaultDialogs.AlertDialog(
                new TranslatableComponent("vro.config.dialog.restart.title"),
                new TranslatableComponent(arena
                        ? "vro.config.dialog.restart.message.arena"
                        : "vro.config.dialog.restart.message", list(restart)),
                afterOk
        ));
    }

    private void showOwned(Screen screen) {
        minecraft.setScreen(VroScreenScale.own(screen));
    }

    /** One setting label per line, without the restart badge; long lists end with "and N more". */
    static Component list(List<Setting> settings) {
        MutableComponent text = new TextComponent("");
        int shown = settings.size() > MAX_LISTED ? MAX_LISTED - 1 : settings.size();
        for (int i = 0; i < shown; i++) {
            if (i > 0) {
                text.append("\n");
            }
            text.append(new TextComponent("- ")).append(new TranslatableComponent(settings.get(i).labelKey()));
        }
        if (shown < settings.size()) {
            text.append("\n").append(new TranslatableComponent("vro.config.dialog.more", settings.size() - shown));
        }
        return text;
    }
}
