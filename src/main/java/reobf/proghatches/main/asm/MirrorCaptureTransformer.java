package reobf.proghatches.main.asm;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Registered at the end of the transformer chain, after Mixin, by {@link MirrorClassTransformer#registerCapture}: keeps
 * the final bytes of every class a mirror copies, as the JVM will define them, and passes them on unchanged.
 */
public class MirrorCaptureTransformer implements IClassTransformer {

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        MirrorClassTransformer.capture(transformedName, basicClass);
        return basicClass;
    }
}
