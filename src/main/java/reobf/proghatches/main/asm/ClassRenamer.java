package reobf.proghatches.main.asm;

import org.spongepowered.asm.lib.AnnotationVisitor;
import org.spongepowered.asm.lib.ClassReader;
import org.spongepowered.asm.lib.ClassVisitor;
import org.spongepowered.asm.lib.ClassWriter;
import org.spongepowered.asm.lib.Opcodes;
import org.spongepowered.asm.lib.commons.ClassRemapper;
import org.spongepowered.asm.lib.commons.SimpleRemapper;

/**
 * Copies a class under another name. It uses Mixin's ASM, which also reads the Java 17+ classes that multi-release jars
 * such as GT's serve on modern Java. Only the class itself is renamed: its nested classes stay the originals, and the
 * copy no longer claims them as members.
 */
final class ClassRenamer {

    /** JvmDowngrader's stand-in for the NestMembers attribute in Java 8 builds. */
    private static final String JVMDG_NEST_MEMBERS = "Lxyz/wagyourtail/jvmdg/j11/NestMembers;";

    private ClassRenamer() {}

    /** Returns the class in {@code bytes} renamed from internal name {@code from} to {@code to}. */
    static byte[] rename(byte[] bytes, String from, String to) {
        String nested = from + "$";
        ClassWriter writer = new ClassWriter(0);
        ClassVisitor dropNested = new ClassVisitor(Opcodes.ASM9, writer) {

            @Override
            public void visitNestMember(String nestMember) {
                if (!nestMember.startsWith(nested)) super.visitNestMember(nestMember);
            }

            @Override
            public void visitInnerClass(String name, String outerName, String innerName, int access) {
                if (!name.startsWith(nested)) super.visitInnerClass(name, outerName, innerName, access);
            }

            @Override
            public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                return JVMDG_NEST_MEMBERS.equals(descriptor) ? null : super.visitAnnotation(descriptor, visible);
            }
        };
        new ClassReader(bytes).accept(new ClassRemapper(dropNested, new SimpleRemapper(from, to)), 0);
        return writer.toByteArray();
    }
}
