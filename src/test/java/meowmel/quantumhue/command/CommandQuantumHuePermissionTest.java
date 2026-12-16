package meowmel.quantumhue.command;

import com.mojang.authlib.GameProfile;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.world.World;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandQuantumHuePermissionTest {

    private static final UUID KNOWN_UUID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID WALLET_ONLY_UUID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID UNKNOWN_UUID = UUID.fromString("00000000-0000-0000-0000-000000000099");

    @Test
    void moneyCommandRejectedForLevelZeroSender() {
        CommandQuantumHue command = new CommandQuantumHue();
        StubSender sender = new StubSender(0);

        assertFalse(CommandQuantumHue.canUseMoneyAdmin(sender, command.getName()));
        command.execute(null, sender, new String[]{"money", "set", "Steve", "100"});
        assertMessageContains(sender.messages, "没有权限");

        List<String> completions = command.getTabCompletions(null, sender, new String[]{""}, BlockPos.ORIGIN);
        assertTrue(completions.contains("balance"));
        assertFalse(completions.contains("money"));
        assertTrue(command.getTabCompletions(null, sender, new String[]{"money", ""}, BlockPos.ORIGIN).isEmpty());
    }

    @Test
    void moneyCommandAllowedForLevelTwoAndRejectsZeroAdd() {
        CommandQuantumHue command = new CommandQuantumHue();
        StubSender sender = new StubSender(2);

        assertTrue(CommandQuantumHue.canUseMoneyAdmin(sender, command.getName()));
        command.execute(null, sender, new String[]{"money"});
        assertMessageContains(sender.messages, "/qh money");

        sender.messages.clear();
        command.execute(null, sender, new String[]{"money", "add", "Steve", "0"});
        assertMessageContains(sender.messages, "必须大于 0");

        List<String> rootCompletions = command.getTabCompletions(null, sender, new String[]{""}, BlockPos.ORIGIN);
        assertTrue(rootCompletions.contains("money"));
        assertTrue(rootCompletions.contains("balance"));
    }

    @Test
    void targetResolutionAcceptsCanonicalKnownTargetsAndRejectsUnknownOrShortUuid() {
        StubResolver resolver = new StubResolver();
        resolver.cachedProfiles.put("Steve", new GameProfile(KNOWN_UUID, "Steve"));
        resolver.walletAccounts.add(WALLET_ONLY_UUID);

        CommandQuantumHue.TargetAccount byProfileUuid = CommandQuantumHue.resolveTarget(resolver, KNOWN_UUID.toString());
        assertNotNull(byProfileUuid);
        assertEquals(KNOWN_UUID, byProfileUuid.uuid);
        assertEquals("Steve", byProfileUuid.name);

        CommandQuantumHue.TargetAccount byWalletUuid = CommandQuantumHue.resolveTarget(
                resolver, WALLET_ONLY_UUID.toString());
        assertNotNull(byWalletUuid);
        assertEquals(WALLET_ONLY_UUID, byWalletUuid.uuid);

        assertNull(CommandQuantumHue.resolveTarget(resolver, "0-0-0-0-1"));
        assertNull(CommandQuantumHue.resolveTarget(resolver, UNKNOWN_UUID.toString()));

        CommandQuantumHue.TargetAccount byCachedName = CommandQuantumHue.resolveTarget(resolver, "steve");
        assertNotNull(byCachedName);
        assertEquals(KNOWN_UUID, byCachedName.uuid);
        assertEquals(Collections.singletonList("Steve"), resolver.profileNameLookups);

        resolver.profileNameLookups.clear();
        assertNull(CommandQuantumHue.resolveTarget(resolver, "GhostPlayer"));
        assertTrue(resolver.profileNameLookups.isEmpty());
    }

    private static void assertMessageContains(List<String> messages, String expected) {
        assertFalse(messages.isEmpty());
        assertTrue(messages.get(0).contains(expected), () -> "Unexpected message: " + messages.get(0));
    }

    private static final class StubResolver implements CommandQuantumHue.TargetResolver {
        final Map<String, GameProfile> cachedProfiles = new HashMap<>();
        final Set<UUID> walletAccounts = new HashSet<>();
        final List<String> profileNameLookups = new ArrayList<>();

        @Override
        public EntityPlayerMP findOnlineByUuid(UUID uuid) {
            return null;
        }

        @Override
        public EntityPlayerMP findOnlineByName(String name) {
            return null;
        }

        @Override
        public GameProfile findCachedProfileByUuid(UUID uuid) {
            for (GameProfile profile : cachedProfiles.values()) {
                if (uuid.equals(profile.getId())) {
                    return profile;
                }
            }
            return null;
        }

        @Override
        public String[] getCachedUsernames() {
            return cachedProfiles.keySet().toArray(new String[0]);
        }

        @Override
        public GameProfile findCachedProfileByName(String exactName) {
            profileNameLookups.add(exactName);
            return cachedProfiles.get(exactName);
        }

        @Override
        public boolean hasWalletAccount(UUID uuid) {
            return walletAccounts.contains(uuid);
        }
    }

    private static final class StubSender implements ICommandSender {
        private final int level;
        final List<String> messages = new ArrayList<>();

        StubSender(int level) {
            this.level = level;
        }

        @Override
        public String getName() {
            return "Tester";
        }

        @Override
        public void sendMessage(ITextComponent component) {
            messages.add(component.getUnformattedText());
        }

        @Override
        public boolean canUseCommand(int permLevel, String commandName) {
            return level >= permLevel;
        }

        @Override
        public World getEntityWorld() {
            return null;
        }

        @Override
        public MinecraftServer getServer() {
            return null;
        }
    }
}
