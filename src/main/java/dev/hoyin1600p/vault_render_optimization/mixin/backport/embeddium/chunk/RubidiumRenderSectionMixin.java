/*
 * SPDX-License-Identifier: LGPL-3.0-or-later
 * Rubidium 0.5.6 layout adaptation of Embeddium-fork behavior from a8cebc3a.
 */
package dev.hoyin1600p.vault_render_optimization.mixin.backport.embeddium.chunk;

import dev.hoyin1600p.vault_render_optimization.renderertransfer.ChunkRebuildDeduplicationPolicy;
import dev.hoyin1600p.vault_render_optimization.renderertransfer.RenderSectionTransferAccess;
import java.lang.reflect.Field;
import java.util.concurrent.CompletableFuture;
import me.jellysquid.mods.sodium.client.render.chunk.ChunkUpdateType;
import me.jellysquid.mods.sodium.client.render.chunk.RenderSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(value = RenderSection.class, remap = false)
public abstract class RubidiumRenderSectionMixin implements RenderSectionTransferAccess {
    @Unique private static volatile Field vro$rebuildTaskField;
    @Unique private static volatile boolean vro$rebuildTaskResolved;

    @Shadow private ChunkUpdateType pendingUpdate;

    @Override
    public boolean vro$hasEquivalentPendingRebuild(boolean important) {
        return ChunkRebuildDeduplicationPolicy.hasEquivalentPending(
                important,
                this.pendingUpdate == ChunkUpdateType.REBUILD,
                this.pendingUpdate == ChunkUpdateType.IMPORTANT_REBUILD
        );
    }

    @Override
    public boolean vro$hasActiveBuildTask() {
        CompletableFuture<?> task = vro$getRebuildTask();
        return ChunkRebuildDeduplicationPolicy.hasActiveTask(
                task != null,
                task != null && task.isCancelled(),
                task != null && task.isDone()
        );
    }

    @Unique
    private CompletableFuture<?> vro$getRebuildTask() {
        Field field = vro$rebuildTaskField;
        if (!vro$rebuildTaskResolved) {
            try {
                field = RenderSection.class.getDeclaredField("rebuildTask");
                field.setAccessible(true);
                vro$rebuildTaskField = field;
            } catch (ReflectiveOperationException ignored) {
                field = null;
            }
            vro$rebuildTaskResolved = true;
        }
        if (field == null) {
            return null;
        }
        try {
            Object value = field.get(this);
            return value instanceof CompletableFuture<?> future ? future : null;
        } catch (IllegalAccessException ignored) {
            return null;
        }
    }
}
