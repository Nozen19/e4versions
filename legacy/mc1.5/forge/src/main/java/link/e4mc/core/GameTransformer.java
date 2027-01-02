package link.e4mc.core;

import cpw.mods.fml.relauncher.IClassTransformer;
import org.spongepowered.asm.lib.ClassReader;
import org.spongepowered.asm.lib.ClassVisitor;
import org.spongepowered.asm.lib.ClassWriter;
import org.spongepowered.asm.lib.MethodVisitor;
import org.spongepowered.asm.lib.Opcodes;

@SuppressWarnings("unused")
public class GameTransformer implements IClassTransformer {

    private static final String MINECRAFT_SERVER = "net.minecraft.server.MinecraftServer";
    private static final String INTEGRATED_SERVER = "bjg";
    private static final String INTEGRATED_SERVER_DEOBF = "net.minecraft.server.integrated.IntegratedServer";
    private static final String SHARE_TO_LAN_OBF_DESC = "(Laaj;Z)Ljava/lang/String;";
    private static final String NATIVE_LIBRARY_LOADER = "dev.xhyrom.e4mc.shadow.io.netty.util.internal.NativeLibraryLoader";

    private static final String HOOKS = "link/e4mc/core/GameHooks";

    @Override
    public byte[] transform(String name, String transformedName, byte[] bytes) {
        if (name == null || bytes == null) {
            return bytes;
        }
        if (MINECRAFT_SERVER.equals(name) || MINECRAFT_SERVER.equals(transformedName)) {
            return transformMinecraftServer(bytes);
        }
        if (INTEGRATED_SERVER.equals(name) || INTEGRATED_SERVER.equals(transformedName)
                || INTEGRATED_SERVER_DEOBF.equals(name) || INTEGRATED_SERVER_DEOBF.equals(transformedName)) {
            return transformIntegratedServer(bytes);
        }
        if (NATIVE_LIBRARY_LOADER.equals(name) || NATIVE_LIBRARY_LOADER.equals(transformedName)) {
            return transformNativeLibraryLoader(bytes);
        }
        return bytes;
    }

    private static byte[] transformMinecraftServer(byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        reader.accept(new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);

                if (("k".equals(name) || "n".equals(name) || "stopServer".equals(name) || "initiateShutdown".equals(name))
                        && "()V".equals(desc)) {
                    return new CallAtStartVisitor(mv, "onIntegratedServerStop");
                }

                return mv;
            }
        }, 0);
        return writer.toByteArray();
    }

    private static byte[] transformIntegratedServer(byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        reader.accept(new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);

                if (("a".equals(name) && SHARE_TO_LAN_OBF_DESC.equals(desc))
                        || ("shareToLAN".equals(name) && desc.endsWith(";Z)Ljava/lang/String;"))) {
                    return new ShareToLanVisitor(mv);
                }

                return mv;
            }
        }, 0);
        return writer.toByteArray();
    }

    private static byte[] transformNativeLibraryLoader(byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        reader.accept(new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);

                if ("getResource".equals(name) && "(Ljava/lang/String;Ljava/lang/ClassLoader;)Ljava/net/URL;".equals(desc)) {
                    return new NativeResourceVisitor(mv);
                }

                return mv;
            }
        }, 0);
        return writer.toByteArray();
    }

    private static class ShareToLanVisitor extends MethodVisitor {
        public ShareToLanVisitor(MethodVisitor mv) {
            super(Opcodes.ASM5, mv);
        }

        @Override
        public void visitInsn(int opcode) {
            if (opcode == Opcodes.ARETURN) {
                super.visitInsn(Opcodes.DUP);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, "onShareToLAN", "(Ljava/lang/String;)V", false);
            }
            super.visitInsn(opcode);
        }
    }

    private static class CallAtStartVisitor extends MethodVisitor {
        private final String methodName;

        public CallAtStartVisitor(MethodVisitor mv, String methodName) {
            super(Opcodes.ASM5, mv);
            this.methodName = methodName;
        }

        @Override
        public void visitCode() {
            super.visitCode();
            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, methodName, "()V", false);
        }
    }

    private static class NativeResourceVisitor extends MethodVisitor {
        public NativeResourceVisitor(MethodVisitor mv) {
            super(Opcodes.ASM5, mv);
        }

        @Override
        public void visitInsn(int opcode) {
            if (opcode == Opcodes.ARETURN) {
                super.visitVarInsn(Opcodes.ALOAD, 0);
                super.visitVarInsn(Opcodes.ALOAD, 1);
                super.visitMethodInsn(
                        Opcodes.INVOKESTATIC,
                        HOOKS,
                        "fixNativeLibraryResource",
                        "(Ljava/net/URL;Ljava/lang/String;Ljava/lang/ClassLoader;)Ljava/net/URL;",
                        false
                );
            }
            super.visitInsn(opcode);
        }
    }
}
