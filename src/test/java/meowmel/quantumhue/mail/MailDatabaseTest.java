package meowmel.quantumhue.mail;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MailDatabaseTest {
    private static final UUID ALICE = new UUID(10L, 20L);
    private static final UUID BOB = new UUID(30L, 40L);

    private static NBTTagCompound claim(String player, String mail) {
        NBTTagCompound entry = new NBTTagCompound();
        entry.setString("player", player);
        entry.setString("mail", mail);
        return entry;
    }

    private static NBTTagCompound records(NBTTagCompound... claims) {
        NBTTagList list = new NBTTagList();
        for (NBTTagCompound entry : claims) {
            list.appendTag(entry);
        }
        NBTTagCompound data = new NBTTagCompound();
        data.setTag("claimed", list);
        return data;
    }

    private static void load(MailDatabase database, NBTTagCompound data) {
        String previous = System.getProperty("java.net.useSystemProxies");
        try {
            database.readFromNBT(data);
        } finally {
            if (previous == null) {
                System.clearProperty("java.net.useSystemProxies");
            } else {
                System.setProperty("java.net.useSystemProxies", previous);
            }
        }
    }

    @Test
    void malformedPlayersAndEmptyIdsDoNotDiscardValidNeighbors() {
        NBTTagCompound missingId = new NBTTagCompound();
        missingId.setString("player", BOB.toString());
        NBTTagCompound data = records(
                claim(ALICE.toString(), "first"),
                claim("not-a-uuid", "invalid"),
                claim(ALICE.toString(), ""),
                missingId,
                claim(BOB.toString(), "first"),
                claim(ALICE.toString(), "second"));
        MailDatabase database = new MailDatabase();
        load(database, data);
        assertEquals(new HashSet<>(Arrays.asList("first", "second")), database.claimedOf(ALICE));
        assertEquals(Collections.singleton("first"), database.claimedOf(BOB));
        assertFalse(database.isClaimed(ALICE, ""));
        NBTTagCompound saved = database.writeToNBT(new NBTTagCompound());
        assertEquals(3, saved.getTagList("claimed", 10).tagCount());
    }

    @Test
    void missingAndWronglyTypedClaimListsReplaceEarlierState() {
        NBTTagCompound scalar = new NBTTagCompound();
        scalar.setInteger("claimed", 7);
        NBTTagList strings = new NBTTagList();
        strings.appendTag(new NBTTagString("gift"));
        NBTTagCompound wrongElements = new NBTTagCompound();
        wrongElements.setTag("claimed", strings);
        MailDatabase database = new MailDatabase();
        for (NBTTagCompound input : Arrays.asList(new NBTTagCompound(), scalar, wrongElements, records())) {
            load(database, records(claim(ALICE.toString(), "gift")));
            assertTrue(database.isClaimed(ALICE, "gift"));
            load(database, input);
            assertTrue(database.claimedOf(ALICE).isEmpty());
            assertEquals(0, database.writeToNBT(new NBTTagCompound()).getTagList("claimed", 10).tagCount());
        }
    }

    @Test
    void wrongFieldTypesAreSkippedAndCleanedRecordsCanBeReloaded() {
        NBTTagCompound badPlayer = claim(ALICE.toString(), "bad");
        badPlayer.setLong("player", 42L);
        NBTTagCompound badMail = claim(BOB.toString(), "bad");
        badMail.setInteger("mail", 123);
        MailDatabase database = new MailDatabase();
        load(database, records(badPlayer, claim(BOB.toString(), "ok"), badMail));
        NBTTagCompound saved = database.writeToNBT(new NBTTagCompound());
        assertEquals(1, saved.getTagList("claimed", 10).tagCount());
        MailDatabase restored = new MailDatabase();
        load(restored, saved);
        assertTrue(restored.claimedOf(ALICE).isEmpty());
        assertEquals(Collections.singleton("ok"), restored.claimedOf(BOB));
    }
}
