package meowmel.quantumhue.api;

import meowmel.quantumhue.api.ClientPageModel.Button;
import meowmel.quantumhue.api.ClientPageModel.Metric;
import meowmel.quantumhue.page.ClientPageRegistry;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.IFMLSidedHandler;
import net.minecraftforge.fml.common.thread.SidedThreadGroups;
import net.minecraftforge.fml.relauncher.Side;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientPageExtensionTest {
    private static final String ID = "sample:network/monitor";
    private static final String SECOND_HUD = "sample:network/details";

    @AfterEach
    void unregister() {
        QuantumHuePageApi.unregisterClientPage(ID);
        QuantumHuePageApi.unregisterHudProvider(ID);
        QuantumHuePageApi.unregisterHudProvider(SECOND_HUD);
    }

    @Test
    void pageRegistrationIsLazyAndRejectsDuplicates() {
        Supplier<ClientPageModel> provider = () -> {
            throw new AssertionError("Registration invoked the page provider");
        };
        assertTrue(QuantumHuePageApi.registerClientPage(ID, provider));
        assertFalse(QuantumHuePageApi.registerClientPage(ID, provider));
        assertTrue(QuantumHuePageApi.unregisterClientPage(ID));
        assertFalse(QuantumHuePageApi.openClientPage(ID));
        assertFalse(QuantumHuePageApi.unregisterClientPage(ID));
        assertTrue(QuantumHuePageApi.registerClientPage(ID, provider));
        assertTrue(QuantumHuePageApi.unregisterClientPage(ID));
    }

    @Test
    void malformedIdsAndMissingProvidersAreRejected() {
        for (String id : Arrays.asList(null, "", "sample", ":page", "mod:", "a:b:c", "a:Page", "a:b c")) {
            assertFalse(QuantumHuePageApi.registerClientPage(id, () -> null));
            assertFalse(QuantumHuePageApi.registerHudProvider(id, Collections::emptyList));
        }
        assertFalse(QuantumHuePageApi.registerClientPage(ID, null));
        assertFalse(QuantumHuePageApi.registerHudProvider(ID, null));
        assertThrows(IllegalArgumentException.class, () -> new Button("  ", () -> {}));
        assertThrows(NullPointerException.class, () -> new Button("Open", null));
    }

    @Test
    void snapshotOwnsItsCollectionsAndToggleState() {
        AtomicBoolean state = new AtomicBoolean();
        List<Button> buttons = new ArrayList<>();
        buttons.add(new Button("Toggle", state.get(), () -> state.set(true)));
        buttons.add(new Button("Open", () -> {}));
        List<Metric> metrics = new ArrayList<>();
        metrics.add(new Metric("Count", "3", 0xFFAABBCC));
        List<String> rows = new ArrayList<>(Collections.singletonList("detail"));
        ClientPageModel view = new ClientPageModel("Title", "Ready", 0xFF009966, buttons, metrics, rows);
        buttons.clear();
        metrics.clear();
        rows.clear();
        view.buttons.get(0).action.run();
        assertTrue(state.get());
        assertTrue(view.buttons.get(0).toggle);
        assertFalse(view.buttons.get(0).active);
        assertFalse(view.buttons.get(1).toggle);
        assertEquals(0xFFAABBCC, view.metrics.get(0).color);
        assertEquals("detail", view.rows.get(0));
        assertThrows(UnsupportedOperationException.class, view.buttons::clear);
        assertThrows(UnsupportedOperationException.class, view.metrics::clear);
        assertThrows(UnsupportedOperationException.class, view.rows::clear);
    }

    @Test
    void hudDropsEmptyRowsAndInvalidatesOnRemoval() {
        List<String> rows = new ArrayList<>();
        long before = ClientPageRegistry.hudRevision();
        assertTrue(QuantumHuePageApi.registerHudProvider(ID, () -> rows));
        assertFalse(QuantumHuePageApi.registerHudProvider(ID, Collections::emptyList));
        assertTrue(ClientPageRegistry.snapshotHud().isEmpty());
        rows.addAll(Arrays.asList(null, "  ", "", "live"));
        List<String> lines = ClientPageRegistry.snapshotHud();
        rows.clear();
        assertEquals(Collections.singletonList("live"), lines);
        assertThrows(UnsupportedOperationException.class, lines::clear);
        assertTrue(ClientPageRegistry.snapshotHud().isEmpty());
        assertTrue(QuantumHuePageApi.unregisterHudProvider(ID));
        assertFalse(QuantumHuePageApi.unregisterHudProvider(ID));
        assertEquals(before + 2, ClientPageRegistry.hudRevision());
    }

    @Test
    void retiringDuringHudRefreshDropsTheOldRevisionAndKeepsOtherProviders() {
        Supplier<List<String>> retiring = () -> {
            QuantumHuePageApi.unregisterHudProvider(ID);
            return Collections.singletonList("retired");
        };
        assertTrue(QuantumHuePageApi.registerHudProvider(ID, retiring));
        assertTrue(QuantumHuePageApi.registerHudProvider(SECOND_HUD, () -> Collections.singletonList("active")));
        assertTrue(ClientPageRegistry.snapshotHud().isEmpty());
        assertFalse(QuantumHuePageApi.unregisterHudProvider(ID));
        assertEquals(Collections.singletonList("active"), ClientPageRegistry.snapshotHud());
    }

    @Test
    void registrationAndSignaturesResolveWithoutClientClasses() throws ReflectiveOperationException, java.io.IOException {
        try (URLClassLoader loader = isolatedLoader(false)) {
            Class<?> api = Class.forName(QuantumHuePageApi.class.getName(), true, loader);
            Class.forName(ClientPageModel.class.getName(), true, loader).getDeclaredConstructors();
            Supplier<ClientPageModel> provider = () -> null;
            assertEquals(true, api.getMethod("registerClientPage", String.class, Supplier.class).invoke(null, ID, provider));
            assertEquals(false, api.getMethod("openClientPage", String.class).invoke(null, ID));
            assertEquals(true, api.getMethod("unregisterClientPage", String.class).invoke(null, ID));
        }
    }

    @Test
    void integratedServerCannotOpenARegisteredClientPage() throws Exception {
        try (URLClassLoader loader = isolatedLoader(true)) {
            // Give only this loader's Forge singleton a physical client. Keep real thread-side detection.
            Class<?> fml = Class.forName(FMLCommonHandler.class.getName(), true, loader);
            Object instance = fml.getMethod("instance").invoke(null);
            Field delegate = fml.getDeclaredField("sidedDelegate");
            delegate.setAccessible(true);
            delegate.set(instance, Proxy.newProxyInstance(loader, new Class<?>[] { IFMLSidedHandler.class },
                    (proxy, method, args) -> Side.CLIENT));
            assertEquals(Side.CLIENT, fml.getMethod("getSide").invoke(instance));
            Class<?> api = Class.forName(QuantumHuePageApi.class.getName(), true, loader);
            Supplier<ClientPageModel> provider = () -> { throw new AssertionError("Unexpected page request"); };
            assertEquals(true, api.getMethod("registerClientPage", String.class, Supplier.class).invoke(null, ID, provider));
            FutureTask<Object> open = new FutureTask<>(() -> {
                assertEquals(Side.SERVER, fml.getMethod("getEffectiveSide").invoke(instance));
                return api.getMethod("openClientPage", String.class).invoke(null, ID);
            });
            SidedThreadGroups.SERVER.newThread(open).start();
            assertEquals(false, open.get(5, TimeUnit.SECONDS));
        }
    }

    private URLClassLoader isolatedLoader(boolean isolateForge) {
        URL location = QuantumHuePageApi.class.getProtectionDomain().getCodeSource().getLocation();
        URL forge = FMLCommonHandler.class.getProtectionDomain().getCodeSource().getLocation();
        return new URLClassLoader(new URL[] { location, forge }, getClass().getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                boolean registry = name.equals(ClientPageRegistry.class.getName()) ||
                        name.startsWith(ClientPageRegistry.class.getName() + "$");
                if (name.startsWith("net.minecraft.client.") || name.startsWith("net.minecraftforge.client.") ||
                        name.startsWith("org.lwjgl.") || name.startsWith("meowmel.quantumhue.igi.") ||
                        name.startsWith("meowmel.quantumhue.page.") && !registry) {
                    throw new ClassNotFoundException(name);
                }
                if (name.startsWith("meowmel.quantumhue.api.") || registry ||
                        (isolateForge && name.startsWith(FMLCommonHandler.class.getName()))) {
                    Class<?> type = findLoadedClass(name);
                    if (type == null) type = findClass(name);
                    if (resolve) resolveClass(type);
                    return type;
                }
                return super.loadClass(name, resolve);
            }
        };
    }
}
