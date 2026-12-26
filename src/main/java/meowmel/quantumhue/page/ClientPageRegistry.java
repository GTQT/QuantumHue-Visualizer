package meowmel.quantumhue.page;

import meowmel.quantumhue.api.ClientPageModel;
import net.minecraftforge.fml.common.FMLCommonHandler;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/** Local extensions only. No screen class is needed to register a provider on either physical side. */
public final class ClientPageRegistry {
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Map<String, Page> PAGES = new LinkedHashMap<>();
    private static final Map<String, Supplier<List<String>>> HUD = new LinkedHashMap<>();
    private static long hudRevision;

    private ClientPageRegistry() {}

    // A new registration must never revive a retired screen, even when the supplier is reused.
    static final class Page {
        private final String id;
        private final Supplier<ClientPageModel> provider;

        private Page(String id, Supplier<ClientPageModel> provider) {
            this.id = id;
            this.provider = provider;
        }

        boolean isRegistered() {
            return PAGES.get(id) == this;
        }

        ClientPageModel snapshot() {
            if (!isRegistered()) return null;
            ClientPageModel model = provider.get();
            return isRegistered() ? model : null;
        }
    }

    public static boolean registerPage(String id, Supplier<ClientPageModel> provider) {
        if (id == null || provider == null || !ID.matcher(id).matches() || PAGES.containsKey(id)) return false;
        PAGES.put(id, new Page(id, provider));
        return true;
    }

    public static boolean unregisterPage(String id) {
        return PAGES.remove(id) != null;
    }

    public static boolean openPage(String id) {
        FMLCommonHandler fml = FMLCommonHandler.instance();
        // An integrated server shares the client process, but must never read the page registry.
        if (fml.getSidedDelegate() == null || !fml.getSide().isClient() || !fml.getEffectiveSide().isClient()) {
            return false;
        }
        Page page = PAGES.get(id);
        if (page == null) return false;
        ExtensionPageScreen.open(page);
        return true;
    }

    public static boolean registerHud(String id, Supplier<List<String>> provider) {
        if (id == null || provider == null || !ID.matcher(id).matches() || HUD.putIfAbsent(id, provider) != null) {
            return false;
        }
        hudRevision++;
        return true;
    }

    public static boolean unregisterHud(String id) {
        if (HUD.remove(id) == null) return false;
        hudRevision++;
        return true;
    }

    public static long hudRevision() {
        return hudRevision;
    }

    /** Called at refresh time. Detach from provider-owned collections before the next draw. */
    public static List<String> snapshotHud() {
        if (HUD.isEmpty()) return Collections.emptyList();
        long revision = hudRevision;
        List<String> result = new ArrayList<>();
        for (Supplier<List<String>> provider : HUD.values()) {
            List<String> lines = provider.get();
            // A provider may retire itself. The renderer retries with the new revision next tick.
            if (revision != hudRevision) return Collections.emptyList();
            if (lines == null) continue;
            for (String line : lines) {
                if (line != null && !line.trim().isEmpty()) result.add(line);
            }
        }
        return Collections.unmodifiableList(result);
    }
}
