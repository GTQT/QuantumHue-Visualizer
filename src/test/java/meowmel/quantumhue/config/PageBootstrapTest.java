package meowmel.quantumhue.config;

import meowmel.quantumhue.api.QuantumHuePageApi;
import meowmel.quantumhue.notice.PackVersion;
import meowmel.quantumhue.notice.UpdateFeed;
import meowmel.quantumhue.notice.VersionConfig;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageBootstrapTest {

    private static final String INDEX = "https://example.invalid/version/index.json";

    @Test
    void onlyLoadCompleteStartsTheOneShotPrefetch() throws IOException {
        ClassNode mod = new ClassNode();
        try (InputStream bytes = getClass().getResourceAsStream("/meowmel/quantumhue/QuantumHue.class")) {
            assertNotNull(bytes);
            new ClassReader(bytes).accept(mod, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }

        int starts = 0;
        for (MethodNode method : mod.methods) {
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (!(insn instanceof MethodInsnNode)) continue;
                MethodInsnNode call = (MethodInsnNode) insn;
                if (!call.owner.equals("meowmel/quantumhue/config/PageBootstrap") || !call.name.equals("startAtLoad")) {
                    continue;
                }
                starts++;
                assertEquals("(Lnet/minecraftforge/fml/common/event/FMLLoadCompleteEvent;)V", method.desc);
                assertNotNull(method.visibleAnnotations);
                assertTrue(method.visibleAnnotations.stream().anyMatch(annotation ->
                        annotation.desc.equals("Lnet/minecraftforge/fml/common/Mod$EventHandler;")));
            }
        }
        assertEquals(1, starts);
    }

    @Test
    void earlyLoginsWaitForTheFirstResultOrDeadlineWithoutStartingAnotherCheck() {
        PageBootstrap.InitialVersionCheck check = new PageBootstrap.InitialVersionCheck();
        AtomicInteger notices = new AtomicInteger();
        assertTrue(check.start());
        check.whenSettled(notices::incrementAndGet);
        check.whenSettled(notices::incrementAndGet);
        assertFalse(check.start());
        assertEquals(0, notices.get());

        check.finish();
        check.finish();
        assertEquals(2, notices.get());
        check.whenSettled(notices::incrementAndGet);
        assertEquals(3, notices.get());
        assertFalse(check.start());
    }

    @Test
    void packRegistrationReplacesTheDefaultBeforeTheFirstVersionProbe() {
        VersionConfig previous = QuantumHuePageApi.getVersionConfig();
        try {
            QuantumHuePageApi.registerVersionConfig(null);
            assertEquals("1.0.0", PackVersion.current());
            QuantumHuePageApi.registerPackVersion(" 2.0.0pre ");

            UpdateFeed.VersionLog older = new UpdateFeed.VersionLog();
            older.version = "1.0.0";
            assertEquals("https://example.invalid/version/2.0.0pre.json",
                    PageBootstrap.missingVersionUrl(INDEX, PackVersion.current(), Collections.singletonList(older)));
        } finally {
            QuantumHuePageApi.registerVersionConfig(previous);
        }
    }

    @Test
    void anUnregisteredPackUsesTheDefaultButKnownAndBlankVersionsNeedNoDirectProbe() {
        VersionConfig previous = QuantumHuePageApi.getVersionConfig();
        try {
            QuantumHuePageApi.registerVersionConfig(null);
            assertEquals("https://example.invalid/version/1.0.0.json",
                    PageBootstrap.missingVersionUrl(INDEX, PackVersion.current(), Collections.emptyList()));

            UpdateFeed.VersionLog current = new UpdateFeed.VersionLog();
            current.version = "1.0.0";
            assertEquals("", PageBootstrap.missingVersionUrl(INDEX, PackVersion.current(),
                    Collections.singletonList(current)));

            QuantumHuePageApi.registerPackVersion(" ");
            assertEquals("", PageBootstrap.missingVersionUrl(INDEX, PackVersion.current(), Collections.emptyList()));
        } finally {
            QuantumHuePageApi.registerVersionConfig(previous);
        }
    }
}
