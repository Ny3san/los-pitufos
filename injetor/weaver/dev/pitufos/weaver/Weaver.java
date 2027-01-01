package dev.pitufos.weaver;

import static org.objectweb.asm.Opcodes.*;

import dev.pitufos.dll.Boot;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.jar.JarFile;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.util.Textifier;
import org.objectweb.asm.util.TraceMethodVisitor;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

/**
 * Applies the mixins to the classes of a running game. Because the JVM lets a loaded class get new method bodies but no
 * new methods, fields or interfaces, everything Mixin adds moves out:
 * <ul>
 * <li>added methods become static methods of a class {@code <Target>$Pitufos} in the same package, "this" first;
 * <li>added static fields go there too, added int fields to {@code Fields};
 * <li>calls through an added interface (accessors, RawVertices, ChunkEdits) become calls to those static methods;
 * <li>private members that moved code still uses go through {@code Boot.member} (invokedynamic).
 * </ul>
 * It runs inside the game, on the classes as the other mods left them. {@link #main} runs it once on the vanilla game
 * at build time, where every mixin has to fit, and packs the payload of the DLL.
 */
public final class Weaver {
    private static final String BOOT = "dev/pitufos/dll/Boot", FIELDS = "dev/pitufos/dll/Fields";
    private static final Handle MEMBER = new Handle(H_INVOKESTATIC, BOOT, "member",
        "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/String;Ljava/lang/String;I)Ljava/lang/invoke/CallSite;", false);
    /** Defined by the native side before anything else. */
    private static final List<String> BOOTSTRAP = List.of("dev/pitufos/dll/Libraries", "dev/pitufos/dll/Libraries$1", "dev/pitufos/dll/Libraries$1$1", "dev/pitufos/dll/Bat$Fill", "dev/pitufos/dll/Bat", "dev/pitufos/dll/Loading", "dev/pitufos/dll/Game", BOOT);
    private static final List<String> MIXINS = List.of("dev/pitufos/client/mixin/", "dev/pitufos/dll/mixin/");

    /** Class files of the game by name, the changed ones as they are now. Empty for a class that only exists in memory. */
    private static Function<String, byte[]> game;
    /** Classes of the mod and its mixins, as compiled. */
    private static Map<String, byte[]> mod;
    /** Hooks that found no place, because another mod changed the same code. */
    private static final Set<String> notes = new TreeSet<>();
    private static final Map<String, ClassNode> nodes = new HashMap<>();
    /** Every class the DLL defines. */
    private static final Map<String, ClassNode> payload = new TreeMap<>();
    /** Interface added by a mixin -> the game class that got it. */
    private static final Map<String, String> added = new HashMap<>();
    /** How Mixin and MixinExtras name the methods of hooks. */
    private static final java.util.regex.Pattern HOOK = java.util.regex.Pattern.compile("^[a-zA-Z]+\\$[a-z]{3}\\d{3}\\$");
    private static final Set<String> errors = new TreeSet<>();
    /** Member -> number of uses. */
    private static final Map<String, Integer> members = new TreeMap<>();

    /** Arguments: client jar, output file, resource folder, libraries of the weaver, class folders of the mod. */
    public static void main(String[] args) throws Exception {
        Map<String, byte[]> classes = new TreeMap<>();
        for (int i = 4; i < args.length; i++) for (Path file : files(Path.of(args[i]))) {
            if (!file.toString().endsWith(".class")) continue;
            // the game may have the real Fabric API, so ours needs other names
            ClassWriter writer = new ClassWriter(0);
            new ClassReader(Files.readAllBytes(file)).accept(new ClassRemapper(writer, new Remapper(ASM9) {
                @Override public String map(String name) { return name.startsWith("net/fabricmc/") ? "dev/pitufos/dll/" + name.substring(4) : name; }
            }), 0);
            byte[] bytes = writer.toByteArray();
            classes.put(new ClassReader(bytes).getClassName(), bytes);
        }

        try (JarFile jar = new JarFile(args[0])) {
            Object[] woven = weave(classes, name -> {
                var entry = jar.getEntry(name + ".class");
                try (InputStream in = entry == null ? null : jar.getInputStream(entry)) { return in == null ? null : backwards(in.readAllBytes()); }
                catch (IOException e) { throw new UncheckedIOException(e); }
            });
            if (!notes.isEmpty()) throw new IllegalStateException("Hooks without a place: " + notes);
            System.out.printf("%d classes, %d game classes patched, %d private members opened%n",
                ((String[]) woven[0]).length, ((String[]) woven[2]).length, members.size());
        }

        Map<String, byte[]> out = new TreeMap<>();
        classes.forEach((name, bytes) -> out.put("mod/" + name, bytes));
        Path resources = Path.of(args[2]);
        for (Path file : files(resources)) {
            String name = resources.relativize(file).toString().replace(File.separatorChar, '/');
            // in a game with other mods a hook may miss its place; that must not stop the rest
            if (!name.endsWith(".mixins.json")) out.put(name, Files.readAllBytes(file));
            else out.put("lib/" + name, Files.readString(file)
                .replaceAll("(\"required\"\\s*:\\s*)true", "$1false").replaceAll("(\"defaultRequire\"\\s*:\\s*)1", "$10").getBytes(StandardCharsets.UTF_8));
        }
        out.put("lib/asm-version", ClassReader.class.getPackage().getImplementationVersion().getBytes(StandardCharsets.UTF_8));
        for (String library : args[3].split(File.pathSeparator)) library(Path.of(library), out);

        try (DataOutputStream data = new DataOutputStream(Files.newOutputStream(Path.of(args[1])))) {
            for (String name : BOOTSTRAP) {
                byte[] bytes = classes.get(name);
                data.writeInt(name.length());
                data.writeBytes(name);
                data.writeInt(bytes.length);
                data.write(bytes);
            }
            data.writeInt(0);
            ZipOutputStream zip = new ZipOutputStream(data);
            for (var entry : out.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
            }
            zip.finish();
        }
    }

    /** The running JVM gives the methods of a class in an order of its own, so the check of the build must pass in another one too. */
    private static byte[] backwards(byte[] bytes) { return methods(bytes, Collections::reverse); }

    /** Mixin takes the first method of a name: the real one has to come before the bridge that only calls it, as in the class file. */
    private static byte[] ordered(byte[] bytes) { return methods(bytes, list -> list.sort(Comparator.comparingInt(method -> method.access & ACC_BRIDGE))); }

    private static byte[] methods(byte[] bytes, Consumer<List<MethodNode>> change) {
        ClassNode node = read(bytes, 0);
        change.accept(node.methods);
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** A jar or a class folder; our own service files win over the ones in the jars, so folders come last. */
    private static void library(Path from, Map<String, byte[]> out) throws IOException {
        if (Files.isDirectory(from)) {
            for (Path file : files(from)) out.put("lib/" + from.relativize(file).toString().replace(File.separatorChar, '/'), Files.readAllBytes(file));
            return;
        }
        try (ZipFile jar = new ZipFile(from.toFile())) {
            for (var entry : Collections.list(jar.entries())) {
                String name = entry.getName();
                if (!name.endsWith(".class") || name.startsWith("META-INF/") || name.equals("module-info.class")) continue;
                try (InputStream in = jar.getInputStream(entry)) { out.put("lib/" + name, in.readAllBytes()); }
            }
        }
    }

    /** The game classes the mixins change. */
    public static List<String> targets(Map<String, byte[]> classes) {
        mod = classes;
        Set<String> out = new TreeSet<>();
        for (String mixin : mixins()) out.addAll(targetsOf(mixin));
        return List.copyOf(out);
    }

    /**
     * Returns the names and bytes of the classes to define, parents first, then those of the game classes to redefine,
     * then the hooks that found no place. Only JDK types: the caller lives in another class loader.
     */
    public static Object[] weave(Map<String, byte[]> classes, Function<String, byte[]> source) throws Exception {
        Map<String, byte[]> seen = new HashMap<>();
        game = name -> {
            if (!seen.containsKey(name)) seen.put(name, source.apply(name));
            return seen.get(name);
        };
        List<String> targets = targets(classes);
        classes.forEach((name, bytes) -> { if (!isMixin(name)) payload.put(name, read(bytes, 0)); });

        for (String target : targets) if (game.apply(target) != null) follow(target);
        IMixinTransformer mixin = MixinHost.start("pitufosdll.mixins.json", "pitufosclient.mixins.json");
        MixinEnvironment env = MixinEnvironment.getCurrentEnvironment();
        Map<String, ClassNode> changed = new TreeMap<>();
        for (String name : targets) {
            byte[] original = game.apply(name);
            if (original == null) { notes.add(name + ": not in this game"); continue; }
            String dots = name.replace('/', '.');
            byte[] ordered = ordered(original), mixed = mixin.transformClassBytes(dots, dots, ordered);
            if (mixed == ordered) continue;
            ClassNode result = split(read(original, 0), read(mixed, 0));
            if (result != null) changed.put(name, result);
        }
        payload.keySet().removeAll(added.keySet());

        Remapper interfaces = new SimpleRemapper(ASM9, added);
        payload.replaceAll((name, node) -> {
            for (MethodNode method : node.methods) redirect(node, method);
            ClassNode out = new ClassNode();
            node.accept(new ClassRemapper(out, interfaces));
            for (MethodNode method : out.methods) access(out, method);
            return out;
        });

        libraries(mixin, env, changed.values());
        if (!errors.isEmpty()) throw new IllegalStateException(errors.size() + " problems: " + String.join("; ", errors));

        List<ClassNode> order = order();
        String[] names = order.stream().map(node -> node.name).toArray(String[]::new);
        byte[][] bytes = order.stream().map(node -> {
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            return writer.toByteArray();
        }).toArray(byte[][]::new);
        byte[][] patched = changed.entrySet().stream().map(entry -> {
            ClassWriter writer = new ClassWriter(new ClassReader(game.apply(entry.getKey())), ClassWriter.COMPUTE_MAXS);
            entry.getValue().accept(writer);
            return writer.toByteArray();
        }).toArray(byte[][]::new);
        return new Object[] {names, bytes, changed.keySet().toArray(String[]::new), patched, notes.toArray(String[]::new)};
    }

    // ---- hooks into code that another mod wrapped

    /**
     * MixinExtras of another mod may have moved the code a hook looks for: the body of a wrapped method to
     * "name$mixinextras$wrapped$1", a wrapped call to a "mixinextras$bridge$" method. Points such hooks of ours there.
     */
    private static void follow(String target) {
        ClassNode node = read(game.apply(target), 0);
        if (node.methods.stream().noneMatch(m -> m.name.contains("mixinextras$"))) return;
        for (String name : mixinsOf(target)) {
            if (targetsOf(name).size() > 1) continue; // shortcut: such a mixin keeps its place in every target, split it when a hook misses
            ClassNode mixin = read(mod.get(name), 0);
            boolean changed = false;
            for (MethodNode hook : mixin.methods) for (AnnotationNode injector : annotations(hook)) {
                if (value(injector, "method") instanceof List<?> methods && methods.size() == 1 && !instructions(injector).isEmpty()) {
                    changed |= follow(node, hook, injector, (String) methods.getFirst(), instructions(injector));
                }
            }
            if (!changed) continue;
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            mixin.accept(writer);
            mod.put(name, writer.toByteArray());
        }
    }

    private static boolean follow(ClassNode node, MethodNode hook, AnnotationNode injector, String method, List<String> wanted) {
        Deque<MethodNode> open = new ArrayDeque<>(node.methods.stream().filter(m -> m.name.equals(method) || (m.name + m.desc).equals(method)).toList());
        Set<MethodNode> seen = new HashSet<>(open);
        List<String> places = new ArrayList<>();
        while (!open.isEmpty()) {
            MethodNode at = open.pop();
            boolean here = false;
            for (AbstractInsnNode insn : at.instructions) {
                here |= insn instanceof MethodInsnNode call && wanted.contains("L" + call.owner + ";" + call.name + call.desc)
                    || insn instanceof FieldInsnNode field && wanted.contains("L" + field.owner + ";" + field.name + ":" + field.desc);
                // the original call reaches the wrapping mod as a method reference
                if (insn instanceof InvokeDynamicInsnNode dynamic) for (Object arg : dynamic.bsmArgs) if (arg instanceof Handle h && h.getOwner().equals(node.name)) next(node, h.getName() + h.getDesc(), open, seen);
                if (insn instanceof MethodInsnNode call && call.owner.equals(node.name) && call.name.contains("$mixinextras$")) next(node, call.name + call.desc, open, seen);
            }
            if (!here) continue;
            if (at.name.equals(method) || (at.name + at.desc).equals(method)) return false; // still where it was
            boolean fixed = (at.access & ACC_STATIC) != 0, own = (hook.access & ACC_STATIC) != 0;
            if (fixed && !own && !withoutThis(hook)) return false;
            places.add(at.name + at.desc);
            if (first(injector)) break;
        }
        if (!places.isEmpty()) set(injector, "method", places);
        return !places.isEmpty();
    }

    private static void next(ClassNode node, String name, Deque<MethodNode> open, Set<MethodNode> seen) {
        for (MethodNode m : node.methods) if ((m.name + m.desc).equals(name) && m.name.contains("mixinextras$") && seen.add(m)) open.add(m);
    }

    /** Makes a hook static, for a place that is; false when it uses "this". */
    private static boolean withoutThis(MethodNode hook) {
        for (AbstractInsnNode insn : hook.instructions) if (insn instanceof VarInsnNode local && local.var == 0) return false;
        for (AbstractInsnNode insn : hook.instructions) {
            if (insn instanceof VarInsnNode local) local.var--;
            if (insn instanceof IincInsnNode local) local.var--;
            if (insn instanceof FrameNode frame && frame.type == F_FULL) frame.local.removeFirst(); // the other kinds only name what changed
        }
        hook.localVariables = null;
        hook.access |= ACC_STATIC;
        return true;
    }

    private static List<AnnotationNode> annotations(MethodNode method) {
        List<AnnotationNode> out = new ArrayList<>();
        if (method.visibleAnnotations != null) out.addAll(method.visibleAnnotations);
        if (method.invisibleAnnotations != null) out.addAll(method.invisibleAnnotations);
        return out;
    }

    /** Every @At of a hook. */
    private static List<AnnotationNode> points(AnnotationNode injector) {
        Object at = value(injector, "at");
        return (at instanceof List<?> list ? list : at == null ? List.of() : List.of(at)).stream().map(point -> (AnnotationNode) point).toList();
    }

    /** The calls and fields that the points of a hook name; empty when one of them names none. */
    private static List<String> instructions(AnnotationNode injector) {
        List<Object> all = points(injector).stream().map(point -> value(point, "target")).toList();
        return all.contains(null) ? List.of() : all.stream().map(String.class::cast).toList();
    }

    /** Whether a hook wants the first place only. */
    private static boolean first(AnnotationNode injector) { return points(injector).stream().anyMatch(point -> Integer.valueOf(0).equals(value(point, "ordinal"))); }

    private static Object value(AnnotationNode annotation, String key) {
        if (annotation.values != null) for (int i = 0; i < annotation.values.size(); i += 2) if (annotation.values.get(i).equals(key)) return annotation.values.get(i + 1);
        return null;
    }

    private static void set(AnnotationNode annotation, String key, Object value) { annotation.values.set(annotation.values.indexOf(key) + 1, value); }

    // ---- splitting a mixed class

    /** Returns the original class with the new method bodies; what does not fit in it goes to the payload. Null when no body changed. */
    private static ClassNode split(ClassNode original, ClassNode mixed) {
        ClassNode side = new ClassNode();
        side.visit(mixed.version, ACC_PUBLIC | ACC_FINAL | ACC_SYNTHETIC, original.name + "$Pitufos", null, "java/lang/Object", null);

        for (String name : mixed.interfaces) if (!original.interfaces.contains(name)) added.put(name, original.name);
        if (!original.interfaces.equals(mixed.interfaces.stream().filter(i -> !added.containsKey(i)).toList())) errors.add(original.name + ": interfaces changed");

        Map<String, FieldNode> newFields = new HashMap<>();
        for (FieldNode field : mixed.fields) {
            if (original.fields.stream().anyMatch(f -> f.name.equals(field.name) && f.desc.equals(field.desc))) continue;
            newFields.put(field.name, field);
            if ((field.access & ACC_STATIC) != 0) side.fields.add(new FieldNode(ACC_PUBLIC | ACC_STATIC, field.name, field.desc, null, field.value));
            else if (!field.desc.equals("I") && !field.desc.equals("Z")) // a boolean is an int in bytecode
                errors.add(original.name + "." + field.name + ": Fields only has int and boolean");
        }
        if (side.fields.stream().anyMatch(f -> f.value == null)) side.methods.add(initializer(side, original.name));

        boolean same = true;
        Set<String> moved = new HashSet<>();
        for (MethodNode method : mixed.methods) if (find(original, method) == null && !method.name.equals("<clinit>")) moved.add(method.name + method.desc);

        unused(original.name, mixed, moved);
        for (MethodNode method : mixed.methods) {
            if (method.name.equals("<clinit>")) continue; // already ran in the game; new fields start in the side class
            for (AbstractInsnNode insn : method.instructions.toArray()) move(original, side, method, insn, moved, newFields);
            MethodNode old = find(original, method);
            if (old == null) {
                side.methods.add(toStatic(original.name, method));
            } else if (!text(old).equals(text(method)) || mixed.version != original.version) { // a newer class file needs the frames of every method
                same &= text(old).equals(text(method));
                old.instructions = method.instructions;
                old.tryCatchBlocks = method.tryCatchBlocks;
                old.localVariables = method.localVariables;
                old.visibleLocalVariableAnnotations = old.invisibleLocalVariableAnnotations = null;
                old.maxLocals = method.maxLocals;
                old.maxStack = method.maxStack;
            }
        }
        if (!side.methods.isEmpty()) payload.put(side.name, side);
        original.version = mixed.version;
        return same ? null : original;
    }

    /** A hook nobody calls: its place is gone. Accessors and plain methods have no "$" before their own name. */
    private static void unused(String target, ClassNode mixed, Set<String> moved) {
        Set<String> called = new HashSet<>();
        for (MethodNode method : mixed.methods) for (AbstractInsnNode insn : method.instructions) {
            if (insn instanceof MethodInsnNode call && call.owner.equals(target)) called.add(call.name + call.desc);
            if (insn instanceof InvokeDynamicInsnNode dynamic) for (Object arg : dynamic.bsmArgs) if (arg instanceof Handle h) called.add(h.getName() + h.getDesc());
        }
        for (String name : moved) if (HOOK.matcher(name).find() && !called.contains(name)) notes.add(target + ": " + name.substring(0, name.indexOf('(')));
    }

    private static void move(ClassNode original, ClassNode side, MethodNode method, AbstractInsnNode insn, Set<String> moved, Map<String, FieldNode> newFields) {
        if (insn instanceof MethodInsnNode call && call.owner.equals(original.name) && moved.contains(call.name + call.desc)) {
            if (call.getOpcode() != INVOKESTATIC) call.desc = withThis(original.name, call.desc);
            call.setOpcode(INVOKESTATIC);
            call.owner = side.name;
            call.itf = false;
        } else if (insn instanceof InvokeDynamicInsnNode dynamic) {
            for (int i = 0; i < dynamic.bsmArgs.length; i++) {
                if (dynamic.bsmArgs[i] instanceof Handle h && h.getOwner().equals(original.name) && moved.contains(h.getName() + h.getDesc())) {
                    String desc = h.getTag() == H_INVOKESTATIC ? h.getDesc() : withThis(original.name, h.getDesc());
                    dynamic.bsmArgs[i] = new Handle(H_INVOKESTATIC, side.name, h.getName(), desc, false);
                }
            }
        } else if (insn instanceof FieldInsnNode field && field.owner.equals(original.name) && newFields.containsKey(field.name)) {
            switch (field.getOpcode()) {
                case GETSTATIC, PUTSTATIC -> field.owner = side.name;
                case GETFIELD, PUTFIELD -> {
                    boolean get = field.getOpcode() == GETFIELD;
                    method.instructions.insertBefore(field, new LdcInsnNode(original.name + "." + field.name));
                    method.instructions.set(field, new MethodInsnNode(INVOKESTATIC, FIELDS, get ? "getInt" : "putInt",
                        get ? "(Ljava/lang/Object;Ljava/lang/String;)I" : "(Ljava/lang/Object;ILjava/lang/String;)V", false));
                }
            }
        }
    }

    /** The static initializer of the mixin that added the fields, writing to the side class. */
    private static MethodNode initializer(ClassNode side, String target) {
        MethodNode out = new MethodNode(ACC_STATIC, "<clinit>", "()V", null, null);
        Set<String> open = new HashSet<>();
        for (FieldNode field : side.fields) if (field.value == null) open.add(field.name);
        for (String name : mixinsOf(target)) {
            ClassNode mixin = node(name);
            MethodNode init = find(mixin, out);
            if (init == null) continue;
            if (!out.tryCatchBlocks.isEmpty() || !init.tryCatchBlocks.isEmpty()) errors.add(name + ": try in the static initializer");
            for (AbstractInsnNode insn : init.instructions.toArray()) {
                if (insn instanceof JumpInsnNode || insn instanceof FrameNode) errors.add(name + ": branches in the static initializer");
                if (insn instanceof FieldInsnNode field && field.owner.equals(name)) {
                    field.owner = side.name;
                    open.remove(field.name);
                }
                init.instructions.remove(insn);
                if (insn.getOpcode() != RETURN) out.instructions.add(insn);
            }
        }
        out.instructions.add(new InsnNode(RETURN));
        for (String field : open) errors.add(target + "." + field + ": no initializer found");
        return out;
    }

    private static List<String> mixinsOf(String target) { return mixins().stream().filter(name -> targetsOf(name).contains(target)).toList(); }

    private static List<String> mixins() {
        List<String> names = new ArrayList<>();
        for (String folder : MIXINS) {
            try (InputStream in = Weaver.class.getClassLoader().getResourceAsStream(folder.contains("/dll/") ? "pitufosdll.mixins.json" : "pitufosclient.mixins.json")) {
                var json = new com.google.gson.JsonParser().parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
                for (var name : json.getAsJsonArray("client")) names.add(folder + name.getAsString());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return names;
    }

    private static List<String> targetsOf(String name) {
        AnnotationNode mixin = node(name).invisibleAnnotations.stream().filter(a -> a.desc.endsWith("/Mixin;")).findFirst().orElseThrow();
        List<String> out = new ArrayList<>();
        for (Object value : mixin.values) if (value instanceof List<?> list) for (Object target : list) {
            if (target instanceof Type type) out.add(type.getInternalName());
            else if (target instanceof String text) out.add(text.replace('.', '/'));
        }
        return out;
    }

    private static boolean isMixin(String name) { return MIXINS.stream().anyMatch(name::startsWith); }

    private static MethodNode toStatic(String owner, MethodNode method) {
        boolean instance = (method.access & ACC_STATIC) == 0;
        if ((method.access & (ACC_ABSTRACT | ACC_NATIVE)) != 0) errors.add(owner + "." + method.name + ": no body");
        for (AbstractInsnNode insn : method.instructions) {
            if (insn.getOpcode() == INVOKESPECIAL && !((MethodInsnNode) insn).name.equals("<init>")) {
                MethodInsnNode call = (MethodInsnNode) insn;
                if (call.owner.equals(owner)) call.setOpcode(INVOKEVIRTUAL); // a private method of the target
                else errors.add(owner + "." + method.name + ": super call");
            }
        }
        MethodNode out = new MethodNode(ACC_PUBLIC | ACC_STATIC | ACC_SYNTHETIC, method.name, instance ? withThis(owner, method.desc) : method.desc, null, null);
        out.instructions = method.instructions;
        out.tryCatchBlocks = method.tryCatchBlocks;
        out.maxLocals = method.maxLocals;
        out.maxStack = method.maxStack;
        return out;
    }

    private static String withThis(String owner, String desc) { return "(L" + owner + ";" + desc.substring(1); }

    private static MethodNode find(ClassNode in, MethodNode like) {
        for (MethodNode m : in.methods) if (m.name.equals(like.name) && m.desc.equals(like.desc)) return m;
        return null;
    }

    /** The code without frames and line numbers, which Mixin writes anew in every method. */
    private static String text(MethodNode method) {
        Textifier text = new Textifier();
        TraceMethodVisitor visitor = new TraceMethodVisitor(text);
        method.instructions.resetLabels();
        for (AbstractInsnNode insn : method.instructions) {
            if (!(insn instanceof FrameNode || insn instanceof LineNumberNode || insn instanceof LabelNode l && !used(method, l))) insn.accept(visitor);
        }
        StringBuilder out = new StringBuilder();
        text.text.forEach(out::append);
        return out.toString();
    }

    private static boolean used(MethodNode method, LabelNode label) {
        for (AbstractInsnNode insn : method.instructions) {
            if (insn instanceof JumpInsnNode j && j.label == label) return true;
            if (insn instanceof TableSwitchInsnNode t && (t.dflt == label || t.labels.contains(label))) return true;
            if (insn instanceof LookupSwitchInsnNode t && (t.dflt == label || t.labels.contains(label))) return true;
        }
        return false;
    }

    // ---- code of the DLL

    /** Calls through an interface a mixin added, and reads of the mod's own files: the game's class loader does not have them. */
    private static void redirect(ClassNode self, MethodNode method) {
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn instanceof InvokeDynamicInsnNode dynamic) {
                for (Object arg : dynamic.bsmArgs) if (arg instanceof Handle h && added.containsKey(h.getOwner())) errors.add(self.name + "." + method.name + ": method reference to " + h);
            }
            if (insn instanceof MethodInsnNode call && call.owner.equals("java/lang/Class") && call.name.equals("getResourceAsStream") && !self.name.startsWith("dev/pitufos/dll/")) {
                method.instructions.set(call, new MethodInsnNode(INVOKESTATIC, BOOT, "resource", "(Ljava/lang/Class;Ljava/lang/String;)Ljava/io/InputStream;", false));
                continue;
            }
            if (!(insn instanceof MethodInsnNode call) || !added.containsKey(call.owner)) continue;
            String target = added.get(call.owner);
            if (call.getOpcode() == INVOKESTATIC) {
                method.instructions.set(call, new FieldInsnNode(GETSTATIC, target, accessorOf(call), Type.getReturnType(call.desc).getDescriptor()));
            } else {
                method.instructions.set(call, new MethodInsnNode(INVOKESTATIC, target + "$Pitufos", call.name, withThis(target, call.desc), false));
            }
        }
    }

    private static String accessorOf(MethodInsnNode call) {
        for (MethodNode m : node(call.owner).methods) {
            if (!m.name.equals(call.name) || !m.desc.equals(call.desc)) continue;
            for (AnnotationNode a : m.visibleAnnotations) if (a.desc.endsWith("/Accessor;")) return (String) a.values.get(1);
        }
        throw new IllegalStateException("No accessor " + call.owner + "." + call.name);
    }

    /** Members of the game this class may not touch by itself. */
    private static void access(ClassNode self, MethodNode method) {
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            switch (insn) {
                case TypeInsnNode type -> visible(self, method, type.desc);
                case FieldInsnNode field -> {
                    String owner = declaring(field.owner, field.name, field.desc, false);
                    visible(self, method, field.owner);
                    if (owner == null) { if (inGame(field.owner)) errors.add(self.name + ": no field " + field.owner + "." + field.name); continue; }
                    FieldNode found = node(owner).fields.stream().filter(f -> f.name.equals(field.name) && f.desc.equals(field.desc)).findFirst().orElseThrow();
                    boolean put = field.getOpcode() == PUTFIELD || field.getOpcode() == PUTSTATIC, fixed = field.getOpcode() >= GETFIELD;
                    if (!inGame(owner) || open(self, owner, found.access) && !(put && (found.access & ACC_FINAL) != 0)) continue;
                    String at = fixed ? "L" + owner + ";" : "";
                    String desc = put ? "(" + at + field.desc + ")V" : "(" + at + ")" + field.desc;
                    int kind = fixed ? put ? Boot.PUT : Boot.GET : put ? Boot.PUT_STATIC : Boot.GET_STATIC;
                    method.instructions.set(field, new InvokeDynamicInsnNode(field.name, desc, MEMBER, owner, field.desc, kind));
                    members.merge(owner + "." + field.name, 1, Integer::sum);
                }
                case MethodInsnNode call -> {
                    visible(self, method, call.owner);
                    String owner = declaring(call.owner, call.name, call.desc, true);
                    if (owner == null) { if (inGame(call.owner)) errors.add(self.name + ": no method " + call.owner + "." + call.name + call.desc); continue; }
                    MethodNode found = node(owner).methods.stream().filter(m -> m.name.equals(call.name) && m.desc.equals(call.desc)).findFirst().orElseThrow();
                    if (open(self, owner, found.access)) continue;
                    if (call.getOpcode() == INVOKESPECIAL) { errors.add(self.name + "." + method.name + ": closed " + owner + "." + call.name + call.desc); continue; }
                    boolean fixed = call.getOpcode() != INVOKESTATIC;
                    method.instructions.set(call, new InvokeDynamicInsnNode(call.name, fixed ? withThis(owner, call.desc) : call.desc, MEMBER,
                        owner, call.desc, fixed ? Boot.CALL : Boot.CALL_STATIC));
                    members.merge(owner + "." + call.name, 1, Integer::sum);
                }
                case InvokeDynamicInsnNode dynamic -> {
                    for (Object arg : dynamic.bsmArgs) {
                        if (!(arg instanceof Handle h) || !inGame(h.getOwner())) continue;
                        boolean call = h.getTag() >= H_INVOKEVIRTUAL;
                        String owner = declaring(h.getOwner(), h.getName(), h.getDesc(), call);
                        if (owner == null) { errors.add(self.name + ": no member " + h); continue; }
                        int access = call ? node(owner).methods.stream().filter(m -> m.name.equals(h.getName()) && m.desc.equals(h.getDesc())).findFirst().orElseThrow().access
                            : node(owner).fields.stream().filter(f -> f.name.equals(h.getName())).findFirst().orElseThrow().access;
                        if (!open(self, owner, access)) errors.add(self.name + "." + method.name + ": closed method reference " + h);
                    }
                }
                default -> {}
            }
        }
    }

    private static void visible(ClassNode self, MethodNode method, String name) {
        if (name.startsWith("[")) name = Type.getType(name).getElementType().getInternalName();
        if (inGame(name) && (node(name).access & ACC_PUBLIC) == 0 && !folder(name).equals(folder(self.name))) errors.add(self.name + "." + method.name + ": closed class " + name);
    }

    private static boolean open(ClassNode self, String owner, int access) {
        if (!inGame(owner) || (access & ACC_PUBLIC) != 0) return true;
        if ((access & ACC_PRIVATE) != 0) return false;
        if (folder(owner).equals(folder(self.name))) return true;
        if ((access & ACC_PROTECTED) != 0) for (String c = self.superName; c != null; c = superOf(c)) if (c.equals(owner)) return true;
        return false;
    }

    private static String declaring(String owner, String name, String desc, boolean method) {
        if (owner == null || owner.startsWith("[")) return null;
        ClassNode node = node(owner);
        if (node == null) return null;
        if (method ? node.methods.stream().anyMatch(m -> m.name.equals(name) && m.desc.equals(desc)) : node.fields.stream().anyMatch(f -> f.name.equals(name) && f.desc.equals(desc))) return owner;
        String found = declaring(node.superName, name, desc, method);
        for (String i : node.interfaces) if (found == null) found = declaring(i, name, desc, method);
        return found;
    }

    // ---- classes the game does not have

    /** The few classes of Mixin and MixinExtras that hooks use while running. Without them in the DLL the game would miss them. */
    private static void libraries(IMixinTransformer mixin, MixinEnvironment env, Collection<ClassNode> patched) {
        Deque<ClassNode> open = new ArrayDeque<>(payload.values());
        open.addAll(patched);
        while (!open.isEmpty()) {
            ClassNode node = open.pop();
            if (node.name.startsWith("org/spongepowered/")) { // helpers of the mixin build itself
                node.methods.removeIf(m -> m.desc.contains("Lorg/objectweb/asm/"));
            }
            // what the class already used is there, also classes that other mods' mixins wrote while the game ran
            Set<String> known = new HashSet<>();
            byte[] before = patched.contains(node) ? game.apply(node.name) : null;
            if (before != null) read(before, 0).accept(new ClassRemapper(new ClassNode(), new Remapper(ASM9) {
                @Override public String map(String name) { known.add(name); return name; }
            }));
            node.accept(new ClassRemapper(new ClassNode(), new Remapper(ASM9) {
                @Override public String map(String name) {
                    if (known.contains(name) || payload.containsKey(name) || game.apply(name) != null) return name;
                    boolean library = name.startsWith("org/spongepowered/") || name.startsWith("com/llamalad7/");
                    byte[] bytes = bytes(name);
                    if (bytes == null && library) bytes = mixin.generateClass(env, name.replace('/', '.'));
                    if (bytes == null && library) bytes = generated(name);
                    if (bytes == null || MIXINS.stream().anyMatch(name::startsWith)) errors.add(node.name + ": needs missing class " + name);
                    else if (library) {
                        ClassNode found = read(bytes, 0);
                        found.visibleAnnotations = found.invisibleAnnotations = null;
                        payload.put(name, found);
                        open.push(found);
                    }
                    return name;
                }
            }));
        }
    }

    /** MixinExtras writes its local variable holders while it runs. */
    private static byte[] generated(String name) {
        for (var entry : com.llamalad7.mixinextras.utils.ClassGenUtils.getDefinitions().entrySet()) {
            if (entry.getKey().replace('.', '/').equals(name)) return entry.getValue();
        }
        return null;
    }

    /** Parents first: the JVM needs them when it defines a class. */
    private static List<ClassNode> order() {
        Set<ClassNode> out = new LinkedHashSet<>();
        for (ClassNode node : payload.values()) order(node, out);
        return List.copyOf(out);
    }

    private static void order(ClassNode node, Set<ClassNode> out) {
        if (node == null || out.contains(node)) return;
        order(payload.get(node.superName), out);
        for (String i : node.interfaces) order(payload.get(i), out);
        out.add(node);
    }

    // ---- files

    /** A class of the mod, of the game, or else of the weaver's own libraries. */
    static byte[] bytes(String name) {
        byte[] bytes = mod.get(name);
        if (bytes == null && game != null) bytes = game.apply(name);
        if (bytes != null) return bytes;
        try (InputStream in = Weaver.class.getClassLoader().getResourceAsStream(name + ".class")) {
            return in == null ? null : in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static boolean inGame(String name) {
        return (name.startsWith("net/minecraft/") || name.startsWith("com/mojang/")) && !payload.containsKey(name) && game.apply(name) != null;
    }

    private static ClassNode node(String name) {
        if (payload.containsKey(name)) return payload.get(name);
        return nodes.computeIfAbsent(name, n -> {
            byte[] bytes = bytes(n);
            return bytes == null ? null : read(bytes, ClassReader.SKIP_FRAMES);
        });
    }

    private static String superOf(String name) { ClassNode node = node(name); return node == null ? null : node.superName; }
    private static String folder(String name) { return name.substring(0, name.lastIndexOf('/') + 1); }

    private static ClassNode read(byte[] bytes, int flags) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, flags);
        return node;
    }

    private static List<Path> files(Path folder) throws IOException {
        try (Stream<Path> all = Files.walk(folder)) { return all.filter(Files::isRegularFile).sorted().toList(); }
    }

    private Weaver() {}
}
