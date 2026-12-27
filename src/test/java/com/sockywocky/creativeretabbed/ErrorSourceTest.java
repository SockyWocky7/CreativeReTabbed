package com.sockywocky.creativeretabbed;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import net.neoforged.fml.ModLoadingException;
import net.neoforged.fml.ModLoadingIssue;
import net.neoforged.neoforgespi.language.IModInfo;

class ErrorSourceTest {
    private static final Set<String> MODS = Set.of("minecraft", "neoforge", "creativeretabbed", "createfoo", "badmixin",
            "create");
    private static final StackTraceElement JAVA = frame("java.base", "java.util.Objects", "requireNonNull");
    private static final StackTraceElement BUILD = frame("minecraft", "net.minecraft.world.item.CreativeModeTab",
            "buildContents$mixinextras$wrapped$12");
    private static final StackTraceElement REBUILD = frame("creativeretabbed",
            "com.sockywocky.creativeretabbed.ReTabbed", "rebuildTabs");

    private static StackTraceElement frame(String module, String cls, String method) {
        return new StackTraceElement(null, module, null, cls, method, "Source.java", 12);
    }

    private static Throwable error(StackTraceElement... frames) {
        Throwable t = new NullPointerException("item is null");
        t.setStackTrace(frames);
        return t;
    }

    private static ModLoadingException listenerFailure(String modId, Throwable cause) {
        IModInfo mod = (IModInfo) Proxy.newProxyInstance(IModInfo.class.getClassLoader(),
                new Class<?>[] {IModInfo.class}, (p, m, a) -> m.getName().equals("getModId") ? modId : null);
        return new ModLoadingException(new ModLoadingIssue(ModLoadingIssue.Severity.ERROR,
                "fml.modloadingissue.errorduringevent", List.of("event"), cause, null, null, mod));
    }

    @Test
    void theFirstModInTheTraceIsBlamed() {
        StackTraceElement foo = frame("createfoo", "com.foo.Tabs", "lambda$create$0");
        ErrorSource source = ErrorSource.find(error(JAVA, foo, BUILD, REBUILD), MODS::contains);
        assertEquals("createfoo", source.modId());
        assertEquals(foo, source.frame());
    }

    @Test
    void theRebuildThatStartedTheTabIsNotBlamed() {
        ErrorSource source = ErrorSource.find(error(JAVA, BUILD, REBUILD), MODS::contains);
        assertNull(source.modId());
        assertNull(source.frame());
    }

    @Test
    void ourOwnFailuresAreBlamedOnUs() {
        StackTraceElement ours = frame("creativeretabbed", "com.sockywocky.creativeretabbed.LayoutApplier", "apply");
        assertEquals("creativeretabbed", ErrorSource.find(error(ours, BUILD, REBUILD), MODS::contains).modId());
    }

    @Test
    void aMixinInsideMinecraftIsBlamedOnItsMod() {
        StackTraceElement mixin = frame("minecraft", "net.minecraft.world.item.ItemStack",
                "handler$zza000$badmixin$onInit");
        assertEquals("badmixin", ErrorSource.find(error(mixin, BUILD, REBUILD), MODS::contains).modId());
    }

    @Test
    void aFailingListenerIsUnwrapped() {
        Throwable real = error(JAVA, frame("create", "com.simibubi.Lib", "get"));
        ModLoadingException wrapped = listenerFailure("createfoo", new RuntimeException(real));
        assertSame(real, ErrorSource.rootOf(wrapped));
        ErrorSource source = ErrorSource.find(wrapped, MODS::contains);
        assertEquals("createfoo", source.modId());
        assertEquals("com.simibubi.Lib", source.frame().getClassName());
    }

    @Test
    void ourOwnDispatchWrapperIsNotThePlace() {
        StackTraceElement library = frame("registrate", "com.tterrag.registrate.AbstractRegistrate", "onBuild");
        StackTraceElement wrapper = frame("neoforge", "net.neoforged.neoforge.event.EventHooks",
                "wrapOperation$gin000$creativeretabbed$resilientPostEvent");
        Throwable real = error(JAVA, library, wrapper, BUILD, REBUILD);
        ErrorSource source = ErrorSource.find(listenerFailure("createfoo", real), MODS::contains);
        assertEquals("createfoo", source.modId());
        assertEquals(library, source.frame());
        assertNull(ErrorSource.find(real, MODS::contains).modId());
    }

    @Test
    void twoBrokenListenersAreDifferentErrors() {
        Throwable one = listenerFailure("createfoo", error(frame("createfoo", "com.foo.A", "a")));
        Throwable two = listenerFailure("badmixin", error(frame("badmixin", "com.bad.B", "b")));
        assertNotEquals(GuardLog.signatureOf(one), GuardLog.signatureOf(two));
    }

    @Test
    void theWarningNamesTheTabModErrorAndPlace() {
        Throwable t = error(JAVA, frame("createfoo", "com.foo.Tabs", "fill"), BUILD);
        String text = GuardLog.tabMessage("\"Create Foo\" (createfoo:main)", "Create Foo (createfoo 1.2.3)",
                ErrorSource.find(t, MODS::contains), t);
        assertTrue(text.contains("\"Create Foo\" (createfoo:main) failed to load"), text);
        assertTrue(text.contains("Likely cause: Create Foo (createfoo 1.2.3)"), text);
        assertTrue(text.contains("Error: NullPointerException: item is null"), text);
        assertTrue(text.contains("Where: com.foo.Tabs.fill(Source.java:12)"), text);
    }
}
