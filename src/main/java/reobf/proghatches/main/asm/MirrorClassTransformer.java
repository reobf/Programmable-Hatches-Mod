package reobf.proghatches.main.asm;

import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.launchwrapper.IClassTransformer;
import net.minecraft.launchwrapper.Launch;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Builds mirror classes: when a mirror class loads, its placeholder bytes are swapped for a renamed copy of the class
 * it mirrors. The copy then goes through the rest of the transformer chain, mixins included, like any other class, and
 * PH can change it without touching the original. If the copy cannot be built, the placeholder stays; check
 * {@link #canMirror} before registering mixins for a mirror.
 */
public class MirrorClassTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("PHMirror");

    public static final String PATTERN_TARGET_KEY = "reobf.proghatches.gt.metatileentity.util.MirrorPatternTargetKey";

    /** Mirror class name to the name of the class it copies. */
    private static final Map<String, String> MIRRORS = Collections
        .singletonMap(PATTERN_TARGET_KEY, "gregtech.crossmod.ae2.PatternTargetKey");

    /** Built copies by mirror name; an empty array marks a mirror that could not be built. */
    private static final Map<String, byte[]> BUILT = new ConcurrentHashMap<>();

    /** Whether the copy for {@code mirror} can be built from the class it mirrors. */
    public static boolean canMirror(String mirror) {
        return build(mirror).length > 0;
    }

    private static byte[] build(String mirror) {
        return BUILT.computeIfAbsent(mirror, name -> {
            String source = MIRRORS.get(name);
            if (source == null) return new byte[0];
            try {
                byte[] original = Launch.classLoader.getClassBytes(source);
                if (original == null) {
                    LOG.warn("{} not found, {} stays a placeholder", source, name);
                    return new byte[0];
                }
                byte[] copy = ClassRenamer.rename(original, source.replace('.', '/'), name.replace('.', '/'));
                LOG.info("Built {} from {}", name, source);
                return copy;
            } catch (Throwable t) {
                LOG.error("Could not build " + name + " from " + source + ", it stays a placeholder", t);
                return new byte[0];
            }
        });
    }

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!MIRRORS.containsKey(transformedName)) return basicClass;
        byte[] copy = build(transformedName);
        return copy.length > 0 ? copy.clone() : basicClass;
    }
}
