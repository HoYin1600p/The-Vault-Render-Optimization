package dev.hoyin1600p.vault_render_optimization.compat.flywheelshader.vertex;

import com.jozufozu.flywheel.api.vertex.ShadedVertexList;
import com.jozufozu.flywheel.core.vertex.BlockVertexListUnsafe;
import com.jozufozu.flywheel.util.RenderMath;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import net.coderbot.iris.vertices.IrisVertexFormats;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

/**
 * Replacement for {@link BlockVertexListUnsafe} that implements {@link IrisBlockVertexReader}
 * directly over the single native copy owned by {@code AbstractVertexList}.
 */
public class IrisBlockVertexListUnsafe extends BlockVertexListUnsafe implements IrisBlockVertexReader {
    private final TerrainLayout layout;

    public IrisBlockVertexListUnsafe(ByteBuffer copyFrom, int vertexCount) {
        super(copyFrom, vertexCount);
        this.layout = TerrainLayout.current();
    }

    private long ptr(long index) {
        return base + index * layout.vertexSize;
    }

    @Override
    public float getX(int index) {
        return MemoryUtil.memGetFloat(ptr(index) + layout.posOffset);
    }

    @Override
    public float getY(int index) {
        return MemoryUtil.memGetFloat(ptr(index) + layout.posOffset + 4);
    }

    @Override
    public float getZ(int index) {
        return MemoryUtil.memGetFloat(ptr(index) + layout.posOffset + 8);
    }

    @Override
    public byte getR(int index) {
        return MemoryUtil.memGetByte(ptr(index) + layout.colorOffset);
    }

    @Override
    public byte getG(int index) {
        return MemoryUtil.memGetByte(ptr(index) + layout.colorOffset + 1);
    }

    @Override
    public byte getB(int index) {
        return MemoryUtil.memGetByte(ptr(index) + layout.colorOffset + 2);
    }

    @Override
    public byte getA(int index) {
        return MemoryUtil.memGetByte(ptr(index) + layout.colorOffset + 3);
    }

    @Override
    public float getU(int index) {
        return MemoryUtil.memGetFloat(ptr(index) + layout.uvOffset);
    }

    @Override
    public float getV(int index) {
        return MemoryUtil.memGetFloat(ptr(index) + layout.uvOffset + 4);
    }

    @Override
    public int getLight(int index) {
        return MemoryUtil.memGetInt(ptr(index) + layout.lightOffset);
    }

    @Override
    public float getNX(int index) {
        return RenderMath.f(MemoryUtil.memGetByte(ptr(index) + layout.normalOffset));
    }

    @Override
    public float getNY(int index) {
        return RenderMath.f(MemoryUtil.memGetByte(ptr(index) + layout.normalOffset + 1));
    }

    @Override
    public float getNZ(int index) {
        return RenderMath.f(MemoryUtil.memGetByte(ptr(index) + layout.normalOffset + 2));
    }

    @Override
    public short getEntityX(int index) {
        return MemoryUtil.memGetShort(ptr(index) + layout.entityOffset);
    }

    @Override
    public short getEntityY(int index) {
        return MemoryUtil.memGetShort(ptr(index) + layout.entityOffset + 2);
    }

    @Override
    public float getMidTexU(int index) {
        return MemoryUtil.memGetFloat(ptr(index) + layout.midTexOffset);
    }

    @Override
    public float getMidTexV(int index) {
        return MemoryUtil.memGetFloat(ptr(index) + layout.midTexOffset + 4);
    }

    @Override
    public int getTangent(int index) {
        return MemoryUtil.memGetInt(ptr(index) + layout.tangentOffset);
    }

    @Override
    public int getMidBlock(int index) {
        return MemoryUtil.memGetInt(ptr(index) + layout.midBlockOffset);
    }

    @Override
    public int copyTo(long dst, int index) {
        MemoryUtil.memCopy(ptr(index), dst, layout.vertexSize);
        return layout.vertexSize;
    }

    private static final class TerrainLayout {
        final int vertexSize;
        final int posOffset;
        final int colorOffset;
        final int uvOffset;
        final int lightOffset;
        final int normalOffset;
        final int entityOffset;
        final int midTexOffset;
        final int tangentOffset;
        final int midBlockOffset;

        private static volatile TerrainLayout cached;

        private TerrainLayout(VertexFormat format) {
            IntList offsets = new IntArrayList();
            int offset = 0;
            for (VertexFormatElement element : format.getElements()) {
                if (element != DefaultVertexFormat.ELEMENT_PADDING) {
                    offsets.add(offset);
                }
                offset += element.getByteSize();
            }
            this.vertexSize = format.getVertexSize();
            this.posOffset = offsets.getInt(0);
            this.colorOffset = offsets.getInt(1);
            this.uvOffset = offsets.getInt(2);
            this.lightOffset = offsets.getInt(3);
            this.normalOffset = offsets.getInt(4);
            this.entityOffset = offsets.getInt(5);
            this.midTexOffset = offsets.getInt(6);
            this.tangentOffset = offsets.getInt(7);
            this.midBlockOffset = offsets.getInt(8);
        }

        static TerrainLayout current() {
            TerrainLayout layout = cached;
            VertexFormat format = IrisVertexFormats.TERRAIN;
            if (layout == null || layout.vertexSize != format.getVertexSize()) {
                layout = new TerrainLayout(format);
                cached = layout;
            }
            return layout;
        }
    }

    public static class Shaded extends BlockVertexListUnsafe.Shaded implements ShadedVertexList, IrisBlockVertexReader {
        private final TerrainLayout layout;

        public Shaded(ByteBuffer buffer, int vertexCount, int unshadedStartVertex) {
            super(buffer, vertexCount, unshadedStartVertex);
            this.layout = TerrainLayout.current();
        }

        private long ptr(long index) {
            return base + index * layout.vertexSize;
        }

        @Override
        public float getX(int index) {
            return MemoryUtil.memGetFloat(ptr(index) + layout.posOffset);
        }

        @Override
        public float getY(int index) {
            return MemoryUtil.memGetFloat(ptr(index) + layout.posOffset + 4);
        }

        @Override
        public float getZ(int index) {
            return MemoryUtil.memGetFloat(ptr(index) + layout.posOffset + 8);
        }

        @Override
        public byte getR(int index) {
            return MemoryUtil.memGetByte(ptr(index) + layout.colorOffset);
        }

        @Override
        public byte getG(int index) {
            return MemoryUtil.memGetByte(ptr(index) + layout.colorOffset + 1);
        }

        @Override
        public byte getB(int index) {
            return MemoryUtil.memGetByte(ptr(index) + layout.colorOffset + 2);
        }

        @Override
        public byte getA(int index) {
            return MemoryUtil.memGetByte(ptr(index) + layout.colorOffset + 3);
        }

        @Override
        public float getU(int index) {
            return MemoryUtil.memGetFloat(ptr(index) + layout.uvOffset);
        }

        @Override
        public float getV(int index) {
            return MemoryUtil.memGetFloat(ptr(index) + layout.uvOffset + 4);
        }

        @Override
        public int getLight(int index) {
            return MemoryUtil.memGetInt(ptr(index) + layout.lightOffset);
        }

        @Override
        public float getNX(int index) {
            return RenderMath.f(MemoryUtil.memGetByte(ptr(index) + layout.normalOffset));
        }

        @Override
        public float getNY(int index) {
            return RenderMath.f(MemoryUtil.memGetByte(ptr(index) + layout.normalOffset + 1));
        }

        @Override
        public float getNZ(int index) {
            return RenderMath.f(MemoryUtil.memGetByte(ptr(index) + layout.normalOffset + 2));
        }

        @Override
        public short getEntityX(int index) {
            return MemoryUtil.memGetShort(ptr(index) + layout.entityOffset);
        }

        @Override
        public short getEntityY(int index) {
            return MemoryUtil.memGetShort(ptr(index) + layout.entityOffset + 2);
        }

        @Override
        public float getMidTexU(int index) {
            return MemoryUtil.memGetFloat(ptr(index) + layout.midTexOffset);
        }

        @Override
        public float getMidTexV(int index) {
            return MemoryUtil.memGetFloat(ptr(index) + layout.midTexOffset + 4);
        }

        @Override
        public int getTangent(int index) {
            return MemoryUtil.memGetInt(ptr(index) + layout.tangentOffset);
        }

        @Override
        public int getMidBlock(int index) {
            return MemoryUtil.memGetInt(ptr(index) + layout.midBlockOffset);
        }

        @Override
        public int copyTo(long dst, int index) {
            MemoryUtil.memCopy(ptr(index), dst, layout.vertexSize);
            return layout.vertexSize;
        }
    }
}
