package meowmel.quantumhue.createworld.api.tab;

import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.SimpleReloadableResourceManager;
import net.minecraft.client.resources.data.IMetadataSection;
import net.minecraft.client.resources.data.MetadataSerializer;
import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TabStateTest {

    private static final class SrgFieldHolder {
        @SuppressWarnings("unused")
        private final String field_110548_a = "srg-ok";
    }

    private static final class StubResourcePack implements IResourcePack {
        private final String name;
        private final Set<String> domains;

        private StubResourcePack(String name, String... domains) {
            this.name = name;
            this.domains = new LinkedHashSet<>(Arrays.asList(domains));
        }

        @Override
        public InputStream getInputStream(ResourceLocation location) {
            return null;
        }

        @Override
        public boolean resourceExists(ResourceLocation location) {
            return false;
        }

        @Override
        public Set<String> getResourceDomains() {
            return domains;
        }

        @Override
        public <T extends IMetadataSection> T getPackMetadata(MetadataSerializer metadataSerializer, String metadataSectionName) {
            return null;
        }

        @Override
        public BufferedImage getPackImage() {
            return null;
        }

        @Override
        public String getPackName() {
            return name;
        }
    }

    private static final class NonReloadableResourceManager implements IResourceManager {
        @Override
        public Set<String> getResourceDomains() {
            return Collections.emptySet();
        }

        @Override
        public IResource getResource(ResourceLocation location) {
            return null;
        }

        @Override
        public List<IResource> getAllResources(ResourceLocation location) {
            return Collections.emptyList();
        }
    }

    @Test
    void resolveFieldFindsSrgFieldFirstForProductionObfuscation() throws IllegalAccessException {
        Field field = TabState.resolveField(SrgFieldHolder.class, "field_110548_a", "domainResourceManagers");
        assertNotNull(field);
        assertEquals("field_110548_a", field.getName());
        assertEquals("srg-ok", field.get(new SrgFieldHolder()));
    }

    @Test
    void getResourcePackListReadsAndDeduplicatesAcrossDomains() {
        SimpleReloadableResourceManager manager = new SimpleReloadableResourceManager(new MetadataSerializer());
        IResourcePack sharedPack = new StubResourcePack("Modernity-1.12", "minecraft", "quantumhue");
        IResourcePack vanillaPack = new StubResourcePack("Default", "minecraft");
        manager.reloadResourcePack(vanillaPack);
        manager.reloadResourcePack(sharedPack);

        List<IResourcePack> packs = TabState.getResourcePackList(manager);

        assertEquals(2, packs.size());
        assertTrue(packs.contains(vanillaPack));
        assertTrue(packs.contains(sharedPack));
        assertTrue(TabState.hasModernTexturePack(packs));
    }

    @Test
    void getResourcePackListHandlesNullAndCustomResourceManager() {
        assertTrue(TabState.getResourcePackList(null).isEmpty());
        assertTrue(TabState.getResourcePackList(new NonReloadableResourceManager()).isEmpty());
    }

    @Test
    void hasModernTexturePackMatchesConfiguredNamesOnly() {
        assertTrue(TabState.hasModernTexturePack(Collections.singletonList(new StubResourcePack("MC-New-Textures.zip"))));
        assertFalse(TabState.hasModernTexturePack(Arrays.asList(null, new StubResourcePack(null), new StubResourcePack("Default"))));
        assertEquals(0xFFFFFF, TabState.NORMAL.getTextColor());
        assertEquals(0xFFFFFF, TabState.SELECTED.getTextColor());
    }
}
