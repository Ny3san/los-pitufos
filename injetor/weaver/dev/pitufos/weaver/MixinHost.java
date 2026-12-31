package dev.pitufos.weaver;

import com.llamalad7.mixinextras.MixinExtrasBootstrap;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.launch.platform.container.ContainerHandleVirtual;
import org.spongepowered.asm.launch.platform.container.IContainerHandle;
import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.logging.Level;
import org.spongepowered.asm.logging.LoggerAdapterConsole;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import org.spongepowered.asm.mixin.transformer.IMixinTransformerFactory;
import org.spongepowered.asm.service.*;

/** Runs the real Mixin library on class files, apart from the one a mod loader may run. */
public final class MixinHost extends MixinServiceAbstract implements IClassProvider, IClassBytecodeProvider {
    private static IMixinTransformer transformer;

    static IMixinTransformer start(String... configs) throws ReflectiveOperationException {
        // Fabric names its own service here; its Mixin has read it long ago
        String[] keys = {"mixin.bootstrapService", "mixin.service"}, old = {System.clearProperty(keys[0]), System.clearProperty(keys[1])};
        try {
            MixinBootstrap.init();
        } finally {
            for (int i = 0; i < keys.length; i++) if (old[i] != null) System.setProperty(keys[i], old[i]);
        }
        MixinEnvironment.getDefaultEnvironment().setSide(MixinEnvironment.Side.CLIENT);
        for (String config : configs) Mixins.addConfiguration(config);
        var phase = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
        phase.setAccessible(true);
        phase.invoke(null, MixinEnvironment.Phase.INIT);
        phase.invoke(null, MixinEnvironment.Phase.DEFAULT);
        MixinExtrasBootstrap.init();
        return transformer;
    }

    @Override public void offer(IMixinInternal internal) {
        if (internal instanceof IMixinTransformerFactory factory) transformer = factory.createTransformer();
        super.offer(internal);
    }

    @Override public ClassNode getClassNode(String name) throws ClassNotFoundException, IOException { return getClassNode(name, true, 0); }
    @Override public ClassNode getClassNode(String name, boolean transform) throws ClassNotFoundException, IOException { return getClassNode(name, transform, 0); }
    @Override public ClassNode getClassNode(String name, boolean transform, int flags) throws ClassNotFoundException {
        byte[] bytes = Weaver.bytes(name.replace('.', '/'));
        if (bytes == null) throw new ClassNotFoundException(name);
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, flags);
        return node;
    }

    @Override public Class<?> findClass(String name) throws ClassNotFoundException { return Class.forName(name); }
    @Override public Class<?> findClass(String name, boolean init) throws ClassNotFoundException { return Class.forName(name, init, MixinHost.class.getClassLoader()); }
    @Override public Class<?> findAgentClass(String name, boolean init) throws ClassNotFoundException { return findClass(name, init); }
    @Override @Deprecated public URL[] getClassPath() { return new URL[0]; }

    @Override public String getName() { return "PitufosWeaver"; }
    @Override public boolean isValid() { return true; }
    @Override public IClassProvider getClassProvider() { return this; }
    @Override public IClassBytecodeProvider getBytecodeProvider() { return this; }
    @Override public ITransformerProvider getTransformerProvider() { return null; }
    @Override public IClassTracker getClassTracker() { return null; }
    @Override public IMixinAuditTrail getAuditTrail() { return null; }
    @Override public IFeatureValidator getFeatureValidator() { return null; }
    @Override public IAdviceProvider getAdviceProvider() { return null; }
    @Override public Collection<String> getPlatformAgents() { return List.of("org.spongepowered.asm.launch.platform.MixinPlatformAgentDefault"); }
    @Override public IContainerHandle getPrimaryContainer() { return new ContainerHandleVirtual(getName()); }
    @Override public InputStream getResourceAsStream(String name) { return MixinHost.class.getClassLoader().getResourceAsStream(name); }
    @Override public MixinEnvironment.CompatibilityLevel getMaxCompatibilityLevel() { return MixinEnvironment.CompatibilityLevel.JAVA_25; }

    @Override protected ILogger createLogger(String name) {
        return new LoggerAdapterConsole(name).setDebugStream(null);
    }

    public static final class Start implements IMixinServiceBootstrap {
        @Override public String getName() { return "PitufosWeaver"; }
        @Override public String getServiceClassName() { return MixinHost.class.getName(); }
        @Override public void bootstrap() {}
    }

    public static final class Properties implements IGlobalPropertyService {
        private record Key(String name) implements IPropertyKey {}
        private final Map<String, Object> values = new HashMap<>();

        @Override public IPropertyKey resolveKey(String name) { return new Key(name); }
        @Override @SuppressWarnings("unchecked") public <T> T getProperty(IPropertyKey key) { return (T) values.get(((Key) key).name); }
        @Override public void setProperty(IPropertyKey key, Object value) { values.put(((Key) key).name, value); }
        @Override @SuppressWarnings("unchecked") public <T> T getProperty(IPropertyKey key, T other) { return (T) values.getOrDefault(((Key) key).name, other); }
        @Override public String getPropertyString(IPropertyKey key, String other) { Object v = values.get(((Key) key).name); return v == null ? other : v.toString(); }
    }
}
