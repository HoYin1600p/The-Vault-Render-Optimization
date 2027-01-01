package dev.hoyin1600p.vault_render_optimization.compat.flywheelshader.iris;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.math.Matrix3f;
import com.mojang.math.Matrix4f;
import java.nio.FloatBuffer;

/**
 * Prevents Oculus 1.6.x {@code ExtendedShader.apply()} from overflowing a 3x3 uniform buffer when
 * {@code iris_ModelViewMat} is stripped by GLSL compilation while {@code iris_NormalMat} remains.
 */
public final class UniformMat3Guard {
    private UniformMat3Guard() {
    }

    /**
     * Converts a {@link Matrix4f} write into a {@link Matrix3f} write when targeting a
     * {@link Uniform#UT_MAT3} uniform backed by a valid 3x3 buffer (limit &gt;= 9, capacity &lt; 16).
     *
     * @return {@code true} if the fallback handled the write and the original 4x4 store must be cancelled
     */
    public static boolean applyMat3Fallback(Uniform uniform, Matrix4f matrix) {
        if (uniform == null || matrix == null || uniform.getType() != Uniform.UT_MAT3) {
            return false;
        }
        FloatBuffer values = uniform.getFloatBuffer();
        if (values == null || values.limit() < 9 || values.capacity() >= 16) {
            return false;
        }
        uniform.set(new Matrix3f(matrix));
        return true;
    }
}
