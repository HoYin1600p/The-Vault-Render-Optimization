package dev.hoyin1600p.vault_render_optimization.compat.flywheelshader.iris;

import com.mojang.math.Matrix3f;
import com.mojang.math.Matrix4f;
import java.nio.FloatBuffer;

/**
 * Per-wrapper exact-value cache computing the mathematical inverse-transpose of the upper-left 3x3
 * block of a model-view matrix in double precision, avoiding Minecraft 1.18.2's
 * {@code Matrix4f.invert()} bug (which multiplies the adjugate by {@code det} instead of
 * {@code 1 / det}). Uses a double-precision row-scale-relative singularity check so linearly
 * dependent nonzero rows are rejected reliably, and falls back to identity for singular or
 * non-finite inputs. Never shared across shader programs or passes.
 */
public final class NormalMatrixCache {
    private static final double RELATIVE_SINGULAR_EPSILON = 1.0E-12;

    private final Matrix4f previous = new Matrix4f();
    private final Matrix3f normal = new Matrix3f();
    private final FloatBuffer values = FloatBuffer.allocate(16);
    private boolean valid;

    public Matrix3f get(Matrix4f modelView) {
        if (!valid || !previous.equals(modelView)) {
            previous.load(modelView);
            values.clear();
            modelView.store(values);

            // Matrix4f.store writes column-major order: element (row, col) is at index col * 4 + row.
            double m00 = values.get(0);
            double m10 = values.get(1);
            double m20 = values.get(2);
            double m01 = values.get(4);
            double m11 = values.get(5);
            double m21 = values.get(6);
            double m02 = values.get(8);
            double m12 = values.get(9);
            double m22 = values.get(10);

            double r0 = maxAbs3(m00, m01, m02);
            double r1 = maxAbs3(m10, m11, m12);
            double r2 = maxAbs3(m20, m21, m22);
            double rowScale = r0 * r1 * r2;

            if (!Double.isFinite(rowScale) || rowScale == 0.0) {
                normal.setIdentity();
            } else {
                double c00 = m11 * m22 - m12 * m21;
                double c01 = -(m10 * m22 - m12 * m20);
                double c02 = m10 * m21 - m11 * m20;
                double c10 = -(m01 * m22 - m02 * m21);
                double c11 = m00 * m22 - m02 * m20;
                double c12 = -(m00 * m21 - m01 * m20);
                double c20 = m01 * m12 - m02 * m11;
                double c21 = -(m00 * m12 - m02 * m10);
                double c22 = m00 * m11 - m01 * m10;

                double det = m00 * c00 + m01 * c01 + m02 * c02;
                double invDet = 1.0 / det;
                if (!Double.isFinite(det)
                        || !Double.isFinite(invDet)
                        || Math.abs(det) <= rowScale * RELATIVE_SINGULAR_EPSILON) {
                    normal.setIdentity();
                } else {
                    // (A^-1)^T = C / det, where C is the cofactor matrix.
                    float n00 = (float) (c00 * invDet);
                    float n01 = (float) (c01 * invDet);
                    float n02 = (float) (c02 * invDet);
                    float n10 = (float) (c10 * invDet);
                    float n11 = (float) (c11 * invDet);
                    float n12 = (float) (c12 * invDet);
                    float n20 = (float) (c20 * invDet);
                    float n21 = (float) (c21 * invDet);
                    float n22 = (float) (c22 * invDet);
                    if (allFinite9(n00, n01, n02, n10, n11, n12, n20, n21, n22)) {
                        normal.set(0, 0, n00);
                        normal.set(0, 1, n01);
                        normal.set(0, 2, n02);
                        normal.set(1, 0, n10);
                        normal.set(1, 1, n11);
                        normal.set(1, 2, n12);
                        normal.set(2, 0, n20);
                        normal.set(2, 1, n21);
                        normal.set(2, 2, n22);
                    } else {
                        normal.setIdentity();
                    }
                }
            }
            valid = true;
        }
        return normal;
    }

    private static double maxAbs3(double a, double b, double c) {
        return Math.max(Math.abs(a), Math.max(Math.abs(b), Math.abs(c)));
    }

    private static boolean allFinite9(
            float a, float b, float c, float d, float e, float f, float g, float h, float i) {
        return Float.isFinite(a) && Float.isFinite(b) && Float.isFinite(c)
                && Float.isFinite(d) && Float.isFinite(e) && Float.isFinite(f)
                && Float.isFinite(g) && Float.isFinite(h) && Float.isFinite(i);
    }
}
