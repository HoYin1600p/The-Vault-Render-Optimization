package dev.hoyin1600p.vault_render_optimization.compat.flywheelshader.iris;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.math.Matrix4f;
import com.mojang.math.Vector3f;
import java.nio.FloatBuffer;
import org.junit.jupiter.api.Test;

class InverseMatrix4fCacheTest {
    private static final float EPS = 1.0E-5f;

    private static Matrix4f oculusOrthoShadowMatrix(float halfPlaneLength) {
        return new Matrix4f(new float[] {
                1.0f / halfPlaneLength, 0.0f, 0.0f, 0.0f,
                0.0f, 1.0f / halfPlaneLength, 0.0f, 0.0f,
                0.0f, 0.0f, -0.007814026f, -1.0003906f,
                0.0f, 0.0f, 0.0f, 1.0f
        });
    }

    private static void assertProductIsIdentity(Matrix4f a, Matrix4f b) {
        FloatBuffer aBuf = FloatBuffer.allocate(16);
        FloatBuffer bBuf = FloatBuffer.allocate(16);
        a.store(aBuf);
        b.store(bBuf);
        float[] am = aBuf.array();
        float[] bm = bBuf.array();
        for (int r = 0; r < 4; r++) {
            for (int c = 0; c < 4; c++) {
                float sum = 0.0f;
                for (int k = 0; k < 4; k++) {
                    sum += am[k * 4 + r] * bm[c * 4 + k];
                }
                assertEquals(r == c ? 1.0f : 0.0f, sum, EPS, "entry (" + r + "," + c + ")");
            }
        }
    }

    @Test
    void computesExactInverseForAffinePerspectiveOrthoShadowAndSingularInputs() {
        InverseMatrix4fCache cache = new InverseMatrix4fCache();

        Matrix4f affine = Matrix4f.createScaleMatrix(2.0f, 3.0f, -4.0f);
        affine.multiply(Vector3f.YP.rotationDegrees(37.0f));
        affine.multiply(Vector3f.XP.rotationDegrees(-19.0f));
        affine.multiplyWithTranslation(1.5f, -2.25f, 4.75f);

        Matrix4f reused = cache.get(affine);
        assertProductIsIdentity(affine, reused);
        assertSame(reused, cache.get(affine));

        // Mutate in place to a perspective projection matrix.
        affine.load(Matrix4f.perspective(70.0, 16.0f / 9.0f, 0.05f, 256.0f));
        Matrix4f projInv = cache.get(affine);
        assertSame(reused, projInv);
        assertProductIsIdentity(affine, projInv);

        // Oculus orthographic shadow projections (determinants drop below 1e-6f at distance >= 89).
        for (float halfPlane : new float[] {96.0f, 160.0f, 256.0f}) {
            Matrix4f ortho = oculusOrthoShadowMatrix(halfPlane);
            Matrix4f orthoInv = cache.get(ortho);
            assertSame(reused, orthoInv);
            assertProductIsIdentity(ortho, orthoInv);
        }

        // Large translation and small-scale translated affine matrices must remain invertible.
        Matrix4f bigTranslate = Matrix4f.createTranslateMatrix(10_000.0f, 10_000.0f, 10_000.0f);
        assertProductIsIdentity(bigTranslate, cache.get(bigTranslate));

        Matrix4f smallTranslated = Matrix4f.createScaleMatrix(0.01f, 0.01f, 0.01f);
        smallTranslated.multiplyWithTranslation(128.0f, 128.0f, 128.0f);
        assertProductIsIdentity(smallTranslated, cache.get(smallTranslated));

        // Singular (zero and duplicate nonzero rows) and non-finite inputs fall back to identity.
        Matrix4f identity = new Matrix4f();
        identity.setIdentity();
        affine.load(new Matrix4f());
        assertEquals(identity, cache.get(affine));
        affine.load(new Matrix4f(new float[] {
                1.0f, 1.0f, 1.0f, 0.0f,
                0.1f, 0.2f, 0.3f, 0.0f,
                1.0f, 1.0f, 1.0f, 0.0f,
                0.0f, 0.0f, 0.0f, 1.0f
        }));
        assertEquals(identity, cache.get(affine));
        affine.load(Matrix4f.createScaleMatrix(Float.NaN, 1.0f, 1.0f));
        assertEquals(identity, cache.get(affine));
        affine.load(Matrix4f.createScaleMatrix(Float.POSITIVE_INFINITY, 1.0f, 1.0f));
        assertEquals(identity, cache.get(affine));

        // Transition back from singular/non-finite to a valid matrix recomputes cleanly.
        Matrix4f shadow160 = oculusOrthoShadowMatrix(160.0f);
        assertProductIsIdentity(shadow160, cache.get(shadow160));
    }
}
