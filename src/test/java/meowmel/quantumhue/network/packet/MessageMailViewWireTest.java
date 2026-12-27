package meowmel.quantumhue.network.packet;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import meowmel.quantumhue.mail.MailDetail;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MessageMailViewWireTest {
    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    private static MailDetail detail(int... counts) {
        MailDetail mail = new MailDetail();
        mail.id = "gift";
        mail.title = "Dyes";
        mail.sender = "Shop";
        mail.date = "2026-12-27";
        mail.body.add("Delivery");
        mail.money = 4_000_000_001L;
        mail.claimed = true;
        mail.started = false;
        mail.expired = true;
        for (int count : counts) {
            mail.rewards.add(new ItemStack(Items.DYE, count, 5).setStackDisplayName("Named"));
        }
        return mail;
    }

    private static byte[] encode(Consumer<ByteBuf> writer) {
        ByteBuf buf = Unpooled.buffer();
        try {
            writer.accept(buf);
            byte[] bytes = new byte[buf.readableBytes()];
            buf.readBytes(bytes);
            return bytes;
        } finally {
            buf.release();
        }
    }

    private static MailDetail decode(byte[] bytes) throws ReflectiveOperationException {
        ByteBuf buf = Unpooled.wrappedBuffer(bytes);
        try {
            MessageMailView message = new MessageMailView();
            message.fromBytes(buf);
            assertEquals(0, buf.readableBytes());
            Field field = MessageMailView.class.getDeclaredField("detail");
            field.setAccessible(true);
            return (MailDetail) field.get(message);
        } finally {
            buf.release();
        }
    }

    private static byte[] legacy(MailDetail mail) {
        return encode(buf -> {
            buf.writeByte(1).writeBoolean(false).writeBoolean(true);
            ByteBufUtils.writeUTF8String(buf, mail.id);
            ByteBufUtils.writeUTF8String(buf, "");
            buf.writeInt(0).writeBoolean(true);
            ByteBufUtils.writeUTF8String(buf, mail.id);
            ByteBufUtils.writeUTF8String(buf, mail.title);
            ByteBufUtils.writeUTF8String(buf, mail.sender);
            ByteBufUtils.writeUTF8String(buf, mail.date);
            buf.writeInt(mail.body.size());
            for (String line : mail.body) ByteBufUtils.writeUTF8String(buf, line);
            buf.writeInt(mail.rewards.size());
            for (ItemStack stack : mail.rewards) ByteBufUtils.writeItemStack(buf, stack);
            buf.writeLong(mail.money).writeBoolean(mail.claimed).writeBoolean(mail.started).writeBoolean(mail.expired);
        });
    }

    private static byte[] withCounts(byte[] prefix, int... pairs) {
        int entries = pairs.length / 2;
        ByteBuffer packet = ByteBuffer.allocate(prefix.length + 5 + entries * 3);
        packet.put(prefix).putInt(0x51484301).put((byte) entries);
        for (int i = 0; i < pairs.length; i += 2) {
            packet.put((byte) pairs[i]).putShort((short) pairs[i + 1]);
        }
        return packet.array();
    }

    @Test
    void mixedCountsSurviveWithoutChangingSourceStacksOrTrailingFields() throws ReflectiveOperationException {
        int[] counts = {1, 128, 127, 256, 2304, 4096};
        MailDetail source = detail(counts);
        byte[] bytes = encode(MessageMailView.detail(source)::toBytes);
        byte[] prefix = legacy(detail(1, 1, 127, 1, 1, 1));
        assertArrayEquals(withCounts(prefix, 1, 128, 3, 256, 4, 2304, 5, 4096), bytes);
        MailDetail decoded = decode(bytes);
        assertNotNull(decoded);
        assertEquals(source.body, decoded.body);
        assertEquals(source.money, decoded.money);
        assertTrue(decoded.claimed);
        assertFalse(decoded.started);
        assertTrue(decoded.expired);
        assertEquals(counts.length, decoded.rewards.size());
        for (int i = 0; i < counts.length; i++) {
            ItemStack stack = decoded.rewards.get(i);
            assertEquals(counts[i], source.rewards.get(i).getCount());
            assertEquals(counts[i], stack.getCount());
            assertSame(Items.DYE, stack.getItem());
            assertEquals(5, stack.getMetadata());
            assertEquals("Named", stack.getDisplayName());
        }
    }

    @Test
    void ordinaryDetailsRemainByteIdenticalAndLegacyDetailsNeedNoTail() throws ReflectiveOperationException {
        MailDetail source = detail(1, 64, 127);
        byte[] oldBytes = legacy(source);
        assertArrayEquals(oldBytes, encode(MessageMailView.detail(source)::toBytes));
        MailDetail decoded = decode(oldBytes);
        assertEquals("gift", decoded.id);
        assertEquals(1, decoded.rewards.get(0).getCount());
        assertEquals(64, decoded.rewards.get(1).getCount());
        assertEquals(127, decoded.rewards.get(2).getCount());
        assertEquals(source.money, decoded.money);
        assertTrue(decode(legacy(detail())).rewards.isEmpty());
    }

    @Test
    void rejectsIncompleteUnknownOrOverlongTablesWithoutPublishingDetail() throws ReflectiveOperationException {
        byte[] prefix = legacy(detail(1, 1));
        byte[] full = withCounts(prefix, 0, 128, 1, 4096);
        for (int length = prefix.length + 1; length < full.length; length++) {
            assertNull(decode(Arrays.copyOf(full, length)));
        }
        assertNull(decode(Arrays.copyOf(full, full.length + 1)));
        assertNull(decode(withCounts(prefix)));
        assertNull(decode(withCounts(prefix, 0, 128, 1, 256, 2, 512)));
        full[prefix.length] ^= 1;
        assertNull(decode(full));
    }

    @Test
    void rejectsInvalidCountsIndicesAndNonPlaceholderSlots() throws ReflectiveOperationException {
        byte[] prefix = legacy(detail(1, 1, 64));
        for (int count : new int[]{0, 1, 127, 4097, 65535}) {
            assertNull(decode(withCounts(prefix, 0, 128, 1, count)));
        }
        assertNull(decode(withCounts(prefix, 0, 256, 0, 128)));
        assertNull(decode(withCounts(prefix, 1, 256, 0, 128)));
        assertNull(decode(withCounts(prefix, 3, 256)));
        assertNull(decode(withCounts(prefix, 2, 256)));
        MailDetail empty = detail();
        empty.rewards.add(ItemStack.EMPTY);
        assertNull(decode(withCounts(legacy(empty), 0, 256)));
    }

    @Test
    void boundsRewardListAndQuantityBeforeNarrowing() throws ReflectiveOperationException {
        int[] counts = new int[64];
        Arrays.fill(counts, 4096);
        MailDetail full = detail(counts);
        MailDetail decoded = decode(encode(MessageMailView.detail(full)::toBytes));
        assertNotNull(decoded);
        assertEquals(64, decoded.rewards.size());
        assertEquals(4096, decoded.rewards.get(63).getCount());
        full.rewards.add(new ItemStack(Items.DYE));
        assertThrows(IllegalArgumentException.class, () -> encode(MessageMailView.detail(full)::toBytes));
        assertThrows(IllegalArgumentException.class, () -> encode(MessageMailView.detail(detail(4097))::toBytes));
    }
}
