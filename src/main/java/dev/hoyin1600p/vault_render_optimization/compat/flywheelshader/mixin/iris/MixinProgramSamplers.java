package dev.hoyin1600p.vault_render_optimization.compat.flywheelshader.mixin.iris;

import dev.hoyin1600p.vault_render_optimization.compat.flywheelshader.compiler.IrisProgramCompilerBase;
import net.coderbot.iris.gl.program.ProgramSamplers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import java.util.HashSet;
import java.util.Set;

@Mixin(value = ProgramSamplers.class, remap = false)
public class MixinProgramSamplers {
    @ModifyVariable(method = "builder", at = @At("LOAD"), argsOnly = true)
    private static Set<Integer> modifyReservedTextureUnits(Set<Integer> var1) {
        if (!IrisProgramCompilerBase.isCompilingFlywheelShader()) {
            return var1;
        }
        // Add the lighting volume texture from Create to the reserved textures.
        // The set from Iris is immutable, so duplicate before modifying.
        Set<Integer> reservedTextureUnits = new HashSet<>(var1);
        reservedTextureUnits.add(4);
        return reservedTextureUnits;
    }
}
