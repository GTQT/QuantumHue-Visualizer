package meowmel.quantumhue.mail;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MailModelTest {
    private static final UUID ALICE = new UUID(1L, 2L);
    private static final UUID BOB = new UUID(3L, 4L);

    private static String text(int length) {
        char[] chars = new char[length];
        Arrays.fill(chars, 'a');
        return new String(chars);
    }

    private static MailReward reward(String item) {
        MailReward reward = new MailReward();
        reward.item = item;
        return reward;
    }

    @Test
    void activeWindowIncludesBothEndpointsAndZeroMeansUnbounded() {
        Mail mail = new Mail();
        assertTrue(mail.isActive(0));
        assertTrue(mail.isActive(Long.MAX_VALUE));
        mail.startsAt = 100;
        mail.expiresAt = 200;
        assertFalse(mail.isStarted(99));
        assertTrue(mail.isActive(100));
        assertTrue(mail.isActive(200));
        assertFalse(mail.isExpired(200));
        assertTrue(mail.isExpired(201));
        assertFalse(mail.isActive(201));
        mail.startsAt = 200;
        assertTrue(mail.isActive(200));
    }

    @Test
    void invalidTimesAndMoneyAreNormalizedWithoutExtendingExpiry() {
        Mail mail = new Mail();
        mail.id = "gift";
        mail.startsAt = -1;
        mail.expiresAt = -1;
        mail.money = Long.MIN_VALUE;
        assertTrue(mail.normalize());
        assertEquals(0L, mail.startsAt);
        assertEquals(0L, mail.expiresAt);
        assertEquals(0L, mail.money);
        mail.startsAt = 201;
        mail.expiresAt = 200;
        mail.money = Long.MAX_VALUE;
        assertTrue(mail.normalize());
        assertEquals(0L, mail.startsAt);
        assertEquals(200L, mail.expiresAt);
        assertEquals(1_000_000_000_000L, mail.money);
    }

    @Test
    void identityIsRequiredAndDisplayFieldsHaveDefaultsAndLengthLimits() {
        Mail mail = new Mail();
        mail.id = null;
        assertFalse(mail.normalize());
        mail.id = "   ";
        assertFalse(mail.normalize());
        mail.id = "  " + text(65);
        mail.title = " ";
        mail.sender = null;
        mail.body = null;
        mail.rewards = null;
        assertTrue(mail.normalize());
        assertEquals(text(64), mail.id);
        assertEquals(mail.id, mail.title);
        assertEquals("系统", mail.sender);
        assertTrue(mail.body.isEmpty());
        assertTrue(mail.rewards.isEmpty());
        mail.title = text(97);
        mail.sender = text(49);
        mail.date = text(25);
        assertTrue(mail.normalize());
        assertEquals(text(96), mail.title);
        assertEquals(text(48), mail.sender);
        assertEquals(text(24), mail.date);
    }

    @Test
    void bodyLimitsApplyAfterNullFilteringAndParsingSkipsComments() {
        Mail mail = new Mail();
        mail.id = "news";
        mail.body.add(null);
        mail.body.add(text(513));
        mail.body.addAll(Collections.nCopies(100, "line"));
        assertTrue(mail.normalize());
        assertEquals(100, mail.body.size());
        assertEquals(text(512), mail.body.get(0));
        mail.body = Arrays.asList("  # hidden", " ", "  &aHello &bWorld  ");
        assertEquals(Collections.singletonList("§aHello §bWorld"), mail.parsedBody());
        mail.body = Arrays.asList("", "# hidden");
        assertEquals(Collections.singletonList("§7[无正文]"), mail.parsedBody());
    }

    @Test
    void rewardValidatesTrimmedNameAndClampsQuantityAndNegativeMetadata() {
        assertFalse(reward(null).normalize());
        assertFalse(reward("  ").normalize());
        assertFalse(reward(text(129)).normalize());
        MailReward reward = reward(" " + text(128) + " ");
        reward.meta = -1;
        reward.count = 0;
        assertTrue(reward.normalize());
        assertEquals(text(128), reward.item);
        assertEquals(0, reward.meta);
        assertEquals(1, reward.count);
        reward.meta = 17;
        reward.count = 4097;
        assertTrue(reward.normalize());
        assertEquals(17, reward.meta);
        assertEquals(4096, reward.count);
    }

    @Test
    void onlyTheFirst36ValidRewardsSurviveInOrder() {
        Mail mail = new Mail();
        mail.id = "bundle";
        mail.rewards.add(null);
        mail.rewards.add(reward(" "));
        for (int i = 0; i < 37; i++) {
            mail.rewards.add(reward(" test:item_" + i + " "));
        }
        assertTrue(mail.normalize());
        assertEquals(36, mail.rewards.size());
        for (int i = 0; i < 36; i++) {
            assertEquals("test:item_" + i, mail.rewards.get(i).item);
        }
    }

    @Test
    void claimsAreUniquePerPlayerAndNbtReplacesStaleState() {
        MailDatabase db = new MailDatabase() {
            @Override
            public void markDirty() {
                setDirty(true);
            }
        };
        db.markClaimed(ALICE, "gift");
        db.markClaimed(ALICE, "gift");
        db.markClaimed(BOB, "news");
        assertTrue(db.isDirty());
        assertTrue(db.isClaimed(ALICE, "gift"));
        assertFalse(db.isClaimed(BOB, "gift"));
        NBTTagCompound saved = new NBTTagCompound();
        assertSame(saved, db.writeToNBT(saved));
        NBTTagList claims = saved.getTagList("claimed", 10);
        assertEquals(2, claims.tagCount());
        claims.appendTag(claims.getCompoundTagAt(0).copy());
        db.markClaimed(ALICE, "stale");
        String previous = System.getProperty("java.net.useSystemProxies");
        try {
            db.readFromNBT(saved);
        } finally {
            if (previous == null) System.clearProperty("java.net.useSystemProxies");
            else System.setProperty("java.net.useSystemProxies", previous);
        }
        assertEquals(Collections.singleton("gift"), db.claimedOf(ALICE));
        assertEquals(Collections.singleton("news"), db.claimedOf(BOB));
    }

    @Test
    void statusPrioritizesClaimedThenExpiredWhileActivityOnlyUsesTime() {
        MailSummary summary = new MailSummary();
        assertTrue(summary.active());
        assertEquals("§b未领取", summary.statusText());
        summary.started = false;
        assertFalse(summary.active());
        assertEquals("§e未开始", summary.statusText());
        summary.expired = true;
        assertEquals("§c已过期", summary.statusText());
        summary.claimed = true;
        assertEquals("§7已领取", summary.statusText());
        summary.started = true;
        assertFalse(summary.active());
        summary.expired = false;
        assertTrue(summary.active());
    }
}
