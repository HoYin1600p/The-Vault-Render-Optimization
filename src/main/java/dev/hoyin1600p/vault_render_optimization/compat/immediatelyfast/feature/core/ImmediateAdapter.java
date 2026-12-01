/*
 * This file is part of ImmediatelyFast Reforged - https://github.com/CCr4ft3r/ImmediatelyFastReforged
 * Copyright (C) 2023 RK_01/RaphiMC and contributors
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 *
 * Modified by HoYin1600p for The Vault Render Optimization (VRO), 2026: relocated from
 * net.raphimc.immediatelyfast, configuration and Oculus lookup moved to VRO-owned classes,
 * and disabled when the standalone ImmediatelyFast mod is installed. Source: ImmediatelyFast
 * Reforged 1.18.2 branch, commit 53d41ab043eacf4664be70d54b18b23b690e537e (version 1.1.10).
 */
package dev.hoyin1600p.vault_render_optimization.compat.immediatelyfast.feature.core;

import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.objects.Reference2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectMap;
import it.unimi.dsi.fastutil.objects.ReferenceLinkedOpenHashSet;
import it.unimi.dsi.fastutil.objects.ReferenceSet;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import dev.hoyin1600p.vault_render_optimization.compat.immediatelyfast.compat.IrisCompat;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static dev.hoyin1600p.vault_render_optimization.compat.immediatelyfast.util.ImmediateUtil.*;

public abstract class ImmediateAdapter extends MultiBufferSource.BufferSource implements AutoCloseable {

    /**
     * A fallback buffer has to be defined because Iris tries to release that buffer, so it can't be null. It should be fine
     * to reuse/release the buffer multiple times, as it won't ever be written into by minecraft or Iris.
     */
    private final static BufferBuilder FALLBACK_BUFFER = new BufferBuilder(0);

    protected final Reference2ObjectMap<RenderType, ReferenceSet<BufferBuilder>> fallbackBuffers = new Reference2ObjectLinkedOpenHashMap<>(2);
    protected final ReferenceSet<RenderType> activeLayers = new ReferenceLinkedOpenHashSet<>(2);
    private List<RenderType> pendingNormalLayers;
    private List<RenderType> pendingSortedLayers;

    private boolean drawFallbackLayersFirst = false;

    public ImmediateAdapter() {
        this(ImmutableMap.of());
    }

    public ImmediateAdapter(final Map<RenderType, BufferBuilder> fixedBuffers) {
        super(FALLBACK_BUFFER, fixedBuffers);
    }

    @Override
    public @NotNull VertexConsumer getBuffer(final @NotNull RenderType layer) {
        final BufferBuilder bufferBuilder = this.getOrCreateBufferBuilder(layer);
        if (bufferBuilder.building() && sharedVerticesComparator(layer.mode().primitiveStride)) {
            throw new IllegalStateException("Tried to write shared vertices into the same buffer");
        }

        if (!this.drawFallbackLayersFirst) {
            final Optional<RenderType> newLayer = layer.asOptional();
            if (!this.lastState.equals(newLayer)) {
                if (this.lastState.isPresent() && !this.fixedBuffers.containsKey(this.lastState.get())) {
                    this.drawFallbackLayersFirst = true;
                }
            }
            this.lastState = newLayer;
        }

        if (!bufferBuilder.building()) {
            if (IrisCompat.IRIS_LOADED && !IrisCompat.isRenderingLevel.getAsBoolean()) {
                IrisCompat.iris$beginWithoutExtending.accept(bufferBuilder, layer.mode(), layer.format());
            } else {
                bufferBuilder.begin(layer.mode(), layer.format());
            }
            this.activeLayers.add(layer);
        }
        // VRO: tell the GPU entity path whether this layer sorts on upload, and record layer for static VBOs.
        dev.hoyin1600p.vault_render_optimization.client.entitygpu.GpuEntityModels.hintSorting(bufferBuilder, layer.sortOnUpload);
        dev.hoyin1600p.vault_render_optimization.client.staticvbo.StaticVboRenderTypeHolder.record(bufferBuilder, layer);
        return bufferBuilder;
    }

    @Override
    public void endLastBatch() {
        this.lastState = Optional.empty();
        this.drawFallbackLayersFirst = false;

        int activeCount = this.activeLayers.size();
        if (activeCount == 0) {
            return;
        }
        if (activeCount == 1) {
            RenderType only = this.activeLayers.iterator().next();
            if (!this.fixedBuffers.containsKey(only)) {
                this.endBatch(only);
            }
            return;
        }
        if (this.pendingNormalLayers == null) {
            this.pendingNormalLayers = new ArrayList<>(activeCount);
            this.pendingSortedLayers = new ArrayList<>(2);
        }
        int normalStart = this.pendingNormalLayers.size();
        int sortedStart = this.pendingSortedLayers.size();
        for (RenderType layer : this.activeLayers) {
            if (!this.fixedBuffers.containsKey(layer)) {
                if (layer.sortOnUpload) {
                    this.pendingSortedLayers.add(layer);
                } else {
                    this.pendingNormalLayers.add(layer);
                }
            }
        }
        try {
            for (int i = normalStart; i < this.pendingNormalLayers.size(); i++) {
                this.endBatch(this.pendingNormalLayers.get(i));
            }
            for (int i = sortedStart; i < this.pendingSortedLayers.size(); i++) {
                this.endBatch(this.pendingSortedLayers.get(i));
            }
        } finally {
            while (this.pendingNormalLayers.size() > normalStart) {
                this.pendingNormalLayers.remove(this.pendingNormalLayers.size() - 1);
            }
            while (this.pendingSortedLayers.size() > sortedStart) {
                this.pendingSortedLayers.remove(this.pendingSortedLayers.size() - 1);
            }
        }
    }

    @Override
    public void endBatch() {
        if (this.activeLayers.isEmpty()) {
            this.close();
            return;
        }

        this.endLastBatch();
        for (RenderType layer : this.fixedBuffers.keySet()) {
            this.endBatch(layer);
        }
    }

    @Override
    public void endBatch(final @NotNull RenderType layer) {
        if (this.drawFallbackLayersFirst) {
            this.endLastBatch();
        }

        final boolean restoreExtendedFormat = IrisCompat.IRIS_LOADED && !IrisCompat.isRenderingLevel.getAsBoolean();
        if (restoreExtendedFormat) {
            IrisCompat.renderWithExtendedVertexFormat.accept(false);
        }

        try {
            this.activeLayers.remove(layer);
            this._draw(layer);
        } finally {
            this.fallbackBuffers.remove(layer);
            if (restoreExtendedFormat) {
                IrisCompat.renderWithExtendedVertexFormat.accept(true);
            }
        }
    }

    @Override
    public void close() {
        this.lastState = Optional.empty();
        this.drawFallbackLayersFirst = false;

        for (RenderType layer : this.activeLayers) {
            ReferenceSet<BufferBuilder> fallbacks = this.fallbackBuffers.get(layer);
            if (fallbacks != null) {
                for (BufferBuilder bufferBuilder : fallbacks) {
                    bufferBuilder.end();
                    bufferBuilder.clear();
                }
            } else {
                BufferBuilder fixed = this.fixedBuffers.get(layer);
                if (fixed != null) {
                    fixed.end();
                    fixed.clear();
                }
            }
        }

        this.activeLayers.clear();
        this.fallbackBuffers.clear();
    }

    public boolean hasActiveLayers() {
        return !this.activeLayers.isEmpty();
    }

    protected abstract void _draw(RenderType layer);

    protected BufferBuilder getOrCreateBufferBuilder(final RenderType layer) {
        if (sharedVerticesComparator(layer.mode().primitiveStride)) {
            return this.addNewFallbackBuffer(layer);
        } else if (this.fixedBuffers.containsKey(layer)) {
            return this.fixedBuffers.get(layer);
        } else if (this.fallbackBuffers.containsKey(layer)) {
            return this.fallbackBuffers.get(layer).iterator().next();
        } else {
            return this.addNewFallbackBuffer(layer);
        }
    }

    protected Set<BufferBuilder> getBufferBuilder(final RenderType layer) {
        if (this.fallbackBuffers.containsKey(layer)) {
            return this.fallbackBuffers.get(layer);
        } else if (this.fixedBuffers.containsKey(layer)) {
            return Collections.singleton(this.fixedBuffers.get(layer));
        } else {
            return Collections.emptySet();
        }
    }

    protected BufferBuilder addNewFallbackBuffer(final RenderType layer) {
        final BufferBuilder bufferBuilder = BufferBuilderPool.get();
        this.fallbackBuffers.computeIfAbsent(layer, k -> new ReferenceLinkedOpenHashSet<>()).add(bufferBuilder);
        return bufferBuilder;
    }
}