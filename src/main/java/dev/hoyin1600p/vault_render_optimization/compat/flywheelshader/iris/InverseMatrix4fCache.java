package dev.hoyin1600p.vault_render_optimization.compat.flywheelshader.iris;

import com.mojang.math.Matrix4f;
import java.nio.FloatBuffer;

/**
 * Per-wrapper exact-value cache computing the mathematical 4x4 inverse of a matrix in double
 * precision, working around Minecraft 1.18.2's {@code Matrix4f.invert()} bug (which multiplies the
 * adjugate by {@code det} instead of {@code 1 / det}). Computes row-product scale from the linear
 * 3x3 block for affine matrices (so large translations cannot trip the singularity check) and uses
 * a double-precision relative tolerance so valid orthographic shadow projections pass while
 * linearly dependent singular matrices fall back to identity. Never shared across shader programs
 * or passes.
 */
public final class InverseMatrix4fCache {
    private static final double RELATIVE_SINGULAR_EPSILON = 1.0E-12;

    private final Matrix4f previous = new Matrix4f();
    private final Matrix4f inverse = new Matrix4f();
    private final FloatBuffer values = FloatBuffer.allocate(16);
    private boolean valid;

    public Matrix4f get(Matrix4f matrix) {
        if (!valid || !previous.equals(matrix)) {
            previous.load(matrix);
            values.clear();
            matrix.store(values);

            double[] m = new double[16];
            boolean finiteInput = true;
            for (int i = 0; i < 16; i++) {
                double entry = values.get(i);
                if (!Double.isFinite(entry)) {
                    finiteInput = false;
                    break;
                }
                m[i] = entry;
            }

            if (!finiteInput) {
                inverse.setIdentity();
            } else {
                // Column-major index: element (row, col) is at col * 4 + row.
                boolean affine = m[3] == 0.0 && m[7] == 0.0 && m[11] == 0.0 && m[15] == 1.0;
                double rowScale = computeRowScale(m, affine ? 3 : 4);
                double[] cof = new double[16];
                double det = computeCofactorsAndDet(m, cof);
                double invDet = 1.0 / det;
                if (!Double.isFinite(rowScale)
                        || rowScale == 0.0
                        || !Double.isFinite(det)
                        || !Double.isFinite(invDet)
                        || Math.abs(det) <= rowScale * RELATIVE_SINGULAR_EPSILON) {
                    inverse.setIdentity();
                } else {
                    float[] out = new float[16];
                    boolean finiteResult = true;
                    // Inverse is adjugate / det = cofactor^T / det; store row-major for Matrix4f(float[]).
                    for (int row = 0; row < 4; row++) {
                        for (int col = 0; col < 4; col++) {
                            // adjugate(row, col) = cofactor(col, row)
                            float val = (float) (cof[row * 4 + col] * invDet);
                            if (!Float.isFinite(val)) {
                                finiteResult = false;
                                break;
                            }
                            out[row * 4 + col] = val;
                        }
                        if (!finiteResult) {
                            break;
                        }
                    }
                    if (finiteResult) {
                        inverse.load(new Matrix4f(out));
                    } else {
                        inverse.setIdentity();
                    }
                }
            }
            valid = true;
        }
        return inverse;
    }

    private static double computeRowScale(double[] m, int dim) {
        double scale = 1.0;
        for (int row = 0; row < dim; row++) {
            double rowMax = 0.0;
            for (int col = 0; col < dim; col++) {
                double abs = Math.abs(m[col * 4 + row]);
                if (abs > rowMax) {
                    rowMax = abs;
                }
            }
            scale *= rowMax;
        }
        return scale;
    }

    private static double computeCofactorsAndDet(double[] m, double[] cof) {
        double a00 = m[0], a10 = m[1], a20 = m[2], a30 = m[3];
        double a01 = m[4], a11 = m[5], a21 = m[6], a31 = m[7];
        double a02 = m[8], a12 = m[9], a22 = m[10], a32 = m[11];
        double a03 = m[12], a13 = m[13], a23 = m[14], a33 = m[15];

        double b00 = a00 * a11 - a01 * a10;
        double b01 = a00 * a12 - a02 * a10;
        double b02 = a00 * a13 - a03 * a10;
        double b03 = a01 * a12 - a02 * a11;
        double b04 = a01 * a13 - a03 * a11;
        double b05 = a02 * a13 - a03 * a12;
        double b06 = a20 * a31 - a21 * a30;
        double b07 = a20 * a32 - a22 * a30;
        double b08 = a20 * a33 - a23 * a30;
        double b09 = a21 * a32 - a22 * a31;
        double b10 = a21 * a33 - a23 * a31;
        double b11 = a22 * a33 - a23 * a32;

        // Column-major cofactors: cof[col * 4 + row] = cofactor(row, col)
        cof[0] = a11 * b11 - a12 * b10 + a13 * b09;
        cof[1] = -(a01 * b11 - a02 * b10 + a03 * b09);
        cof[2] = a31 * b05 - a32 * b04 + a33 * b03;
        cof[3] = -(a21 * b05 - a22 * b04 + a23 * b03);

        cof[4] = -(a10 * b11 - a12 * b08 + a13 * b07);
        cof[5] = a00 * b11 - a02 * b08 + a03 * b07;
        cof[6] = -(a30 * b05 - a32 * b02 + a33 * b01);
        cof[7] = a20 * b05 - a22 * b02 + a23 * b01;

        cof[8] = a10 * b10 - a11 * b08 + a13 * b06;
        cof[9] = -(a00 * b10 - a01 * b08 + a03 * b06);
        cof[10] = a30 * b04 - a31 * b02 + a33 * b00;
        cof[11] = -(a20 * b04 - a21 * b02 + a23 * b00);

        cof[12] = -(a10 * b09 - a11 * b07 + a12 * b06);
        cof[13] = a00 * b09 - a01 * b07 + a02 * b06;
        cof[14] = -(a30 * b03 - a31 * b01 + a32 * b00);
        cof[15] = a20 * b03 - a21 * b01 + a22 * b00;

        return b00 * b11 - b01 * b10 + b02 * b09 + b03 * b08 - b04 * b07 + b05 * b06;
    }
}
