package dev.hoyin1600p.vault_render_optimization.compat.flywheelshader;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.math.Matrix3f;
import com.mojang.math.Matrix4f;
import dev.hoyin1600p.vault_render_optimization.compat.flywheelshader.iris.NormalMatrixCache;
import java.nio.FloatBuffer;
import org.junit.jupiter.api.Test;

class NormalMatrixCacheTest {
    private static final float EPS = 1.0E-5f;

    private static float[] toArray(Matrix3f matrix) {
        FloatBuffer buffer = FloatBuffer.allocate(9);
        matrix.store(buffer);
        return buffer.array();
    }

    private static Matrix3f identity3f() {
        Matrix3f identity = new Matrix3f();
        identity.setIdentity();
        return identity;
    }

    @Test
    void computesExactInverseTransposeAndHandlesSmallScaleSingularAndNonFiniteInputs() {
        NormalMatrixCache cache = new NormalMatrixCache();
        Matrix4f input = Matrix4f.createScaleMatrix(2.0f, 3.0f, -4.0f);
        input.multiplyWithTranslation(1.0f, 2.0f, 3.0f);

        Matrix3f reused = cache.get(input);
        float[] diagExpected = {
                0.5f, 0.0f, 0.0f,
                0.0f, 1.0f / 3.0f, 0.0f,
                0.0f, 0.0f, -0.25f
        };
        assertArrayEquals(diagExpected, toArray(reused), EPS);
        assertSame(reused, cache.get(input));

        // Non-symmetric shear + non-uniform scale: M = [[2, 1, 0], [0, 3, 0], [0, 0, -4]]
        // (M^-1)^T = [[1/2, 0, 0], [-1/6, 1/3, 0], [0, 0, -1/4]] (column-major below)
        input.load(new Matrix4f(new float[] {
                2.0f, 1.0f, 0.0f, 5.0f,
                0.0f, 3.0f, 0.0f, -2.0f,
                0.0f, 0.0f, -4.0f, 7.0f,
                0.0f, 0.0f, 0.0f, 1.0f
        }));
        Matrix3f normal = cache.get(input);
        assertSame(reused, normal);
        float[] nCol = toArray(normal);
        assertArrayEquals(new float[] {
                0.5f, -1.0f / 6.0f, 0.0f,
                0.0f, 1.0f / 3.0f, 0.0f,
                0.0f, 0.0f, -0.25f
        }, nCol, EPS);

        // Verify normal^T * upper3x3(M) == I
        FloatBuffer mBuf = FloatBuffer.allocate(16);
        input.store(mBuf);
        float[] mCol = mBuf.array();
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                float sum = 0.0f;
                for (int k = 0; k < 3; k++) {
                    // (normal^T)[r, k] = normal[k, r] = nCol[r * 3 + k]
                    sum += nCol[r * 3 + k] * mCol[c * 4 + k];
                }
                assertEquals(r == c ? 1.0f : 0.0f, sum, EPS, "entry (" + r + "," + c + ")");
            }
        }

        // Small invertible uniform scale (det = 1e-6) must NOT be treated as singular.
        input.load(Matrix4f.createScaleMatrix(0.01f, 0.01f, 0.01f));
        assertArrayEquals(new float[] {
                100.0f, 0.0f, 0.0f,
                0.0f, 100.0f, 0.0f,
                0.0f, 0.0f, 100.0f
        }, toArray(cache.get(input)), 1.0E-3f);

        // Singular matrix (zero and duplicate nonzero rows) returns identity Matrix3f.
        Matrix3f identity = identity3f();
        input.load(new Matrix4f());
        assertEquals(identity, cache.get(input));
        input.load(new Matrix4f(new float[] {
                1.0f, 1.0f, 1.0f, 0.0f,
                0.1f, 0.2f, 0.3f, 0.0f,
                1.0f, 1.0f, 1.0f, 0.0f,
                0.0f, 0.0f, 0.0f, 1.0f
        }));
        assertEquals(identity, cache.get(input));

        // NaN and Infinity inputs return identity Matrix3f.
        input.load(Matrix4f.createScaleMatrix(Float.NaN, 1.0f, 1.0f));
        assertEquals(identity, cache.get(input));
        input.load(Matrix4f.createScaleMatrix(Float.POSITIVE_INFINITY, 1.0f, 1.0f));
        assertEquals(identity, cache.get(input));

        // Transition back from singular/non-finite to a valid matrix recomputes cleanly.
        input.load(Matrix4f.createScaleMatrix(2.0f, 4.0f, -5.0f));
        assertArrayEquals(new float[] {
                0.5f, 0.0f, 0.0f,
                0.0f, 0.25f, 0.0f,
                0.0f, 0.0f, -0.2f
        }, toArray(cache.get(input)), EPS);
    }
}
