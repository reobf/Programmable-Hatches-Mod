package reobf.proghatches.main.asm;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.launchwrapper.IClassTransformer;
import net.minecraft.launchwrapper.Launch;

import cpw.mods.fml.common.FMLCommonHandler;

/**
 * Builds mirror classes: when a mirror class loads, its placeholder bytes are swapped for a renamed copy of the class it
 * mirrors. The copy is made from that class's final bytes, after every transformer and mixin, which
 * {@link MirrorCaptureTransformer} keeps when the original loads; it then goes through the rest of the chain, mixins
 * included, like any other class. Without those bytes there is no faithful copy, so the game stops.
 * <p>
 * This runs while classes load, so it writes straight to the process's stdout and stderr. {@code System.out} and
 * {@code System.err} would not do: FML routes them through log4j, which may load classes while it logs.
 */
public class MirrorClassTransformer implements IClassTransformer {

    public static final String PATTERN_TARGET_KEY = "reobf.proghatches.gt.metatileentity.util.MirrorPatternTargetKey";

    /** Mirror class name to the name of the class it copies. */
    private static final Map<String, String> MIRRORS = Collections
        .singletonMap(PATTERN_TARGET_KEY, "gregtech.crossmod.ae2.PatternTargetKey");

    private static final PrintStream OUT = new PrintStream(new FileOutputStream(FileDescriptor.out), true);
    private static final PrintStream ERR = new PrintStream(new FileOutputStream(FileDescriptor.err), true);

    private static final String MIXIN_PROXY = "org.spongepowered.asm.mixin.transformer.Proxy";

    /** Final bytes of the mirrored classes, by class name. */
    private static final Map<String, byte[]> CAPTURED = new ConcurrentHashMap<>();
    /** Built copies, by mirror name. */
    private static final Map<String, byte[]> BUILT = new ConcurrentHashMap<>();

    private static volatile boolean captureRegistered;
    private static volatile List<String> chainAtRegistration = Collections.emptyList();

    /**
     * Adds {@link MirrorCaptureTransformer} at the end of the transformer chain. Call it once Mixin has taken its final
     * place in the chain and before any mirrored class loads, i.e. when late mixins are collected.
     */
    public static void registerCapture() {
        if (captureRegistered) return;
        Launch.classLoader.registerTransformer(MirrorCaptureTransformer.class.getName());
        captureRegistered = true;
        chainAtRegistration = chain();
        OUT.println("[PHMirror] capture transformer registered; transformer chain: " + chainAtRegistration);
    }

    /** Whether classes loaded from now on are captured. */
    public static boolean isCaptureRegistered() {
        return captureRegistered;
    }

    static void capture(String transformedName, byte[] bytes) {
        if (!MIRRORS.containsValue(transformedName)) return;
        if (bytes == null) fail("the final bytes of " + transformedName + " were null", transformedName);
        // Mixin applies its changes in the last proxy it registered; anything before that is not final.
        List<String> chain = chain();
        if (chain.lastIndexOf(MIXIN_PROXY) > chain.lastIndexOf(MirrorCaptureTransformer.class.getName())) {
            fail("a Mixin proxy runs after the capture transformer, so these bytes are not final", transformedName);
        }
        CAPTURED.put(transformedName, bytes.clone());
        OUT.println("[PHMirror] captured the final bytes of " + transformedName + " (" + bytes.length + " bytes)");
    }

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        String source = MIRRORS.get(transformedName);
        if (source == null) return basicClass;
        byte[] copy = BUILT.computeIfAbsent(transformedName, mirror -> {
            byte[] original = CAPTURED.get(source);
            if (original == null) {
                fail(
                    captureRegistered ? source + " loaded before the capture transformer was registered, or not at all"
                        : "the capture transformer was never registered",
                    source);
            }
            try {
                byte[] built = ClassRenamer.rename(original, source.replace('.', '/'), mirror.replace('.', '/'));
                OUT.println("[PHMirror] built " + mirror + " from the final bytes of " + source);
                return built;
            } catch (Throwable t) {
                fail("renaming " + source + " failed: " + t, source, t);
                throw new AssertionError(t);
            }
        });
        return copy.clone();
    }

    private static void fail(String reason, String source) {
        fail(reason, source, null);
    }

    /** Prints what went wrong and stops the game: a mirror without a faithful copy would check patterns wrongly. */
    private static void fail(String reason, String source, Throwable cause) {
        PrintStream err = ERR;
        err.println("[PHMirror] ==================================================================");
        err.println("[PHMirror] Cannot build a mirror of " + source + ": " + reason);
        err.println("[PHMirror] capture registered: " + captureRegistered);
        err.println("[PHMirror] captured classes: " + CAPTURED.keySet());
        err.println("[PHMirror] transformer chain at registration: " + chainAtRegistration);
        err.println("[PHMirror] transformer chain now: " + chain());
        err.println("[PHMirror] thread: " + Thread.currentThread()
            .getName());
        if (cause != null) cause.printStackTrace(err);
        new Throwable("[PHMirror] stack at failure").printStackTrace(err);
        err.println("[PHMirror] ==================================================================");
        err.flush();
        OUT.flush();
        FMLCommonHandler.instance()
            .exitJava(1, true);
    }

    private static List<String> chain() {
        List<String> names = new ArrayList<>();
        for (IClassTransformer t : Launch.classLoader.getTransformers()) names.add(
            t.getClass()
                .getName());
        return names;
    }
}
