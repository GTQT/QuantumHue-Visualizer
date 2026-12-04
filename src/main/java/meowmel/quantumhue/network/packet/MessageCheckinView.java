package meowmel.quantumhue.network.packet;

import io.netty.buffer.ByteBuf;
import meowmel.quantumhue.checkin.CheckinService;
import meowmel.quantumhue.checkin.client.CheckinClientStore;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 服务端 → 客户端的签到状态。
 *
 * <p>只传年月、已签到日期位、本月累计天数、累计领取位与一条提示；奖品内容来自两侧共用的
 * {@code CheckinPresets}，因此这个包很小，也不存在客户端伪造奖励的入口。
 */
public class MessageCheckinView implements IMessage {

    private boolean enabled = true;
    private boolean success = true;
    private int year;
    private int month;
    private int dayOfMonth;
    private int weekday;
    private int checkedMask;
    private int monthlyCount;
    private int claimedMask;
    private String message = "";

    public MessageCheckinView() {}

    public static MessageCheckinView status(CheckinService.Snapshot snapshot) {
        return of(snapshot, "", true);
    }

    public static MessageCheckinView result(CheckinService.Snapshot snapshot, String message,
                                            boolean success) {
        return of(snapshot, message, success);
    }

    private static MessageCheckinView of(CheckinService.Snapshot snapshot, String message,
                                         boolean success) {
        MessageCheckinView view = new MessageCheckinView();
        if (snapshot != null) {
            view.enabled = snapshot.enabled;
            view.year = snapshot.year;
            view.month = snapshot.month;
            view.dayOfMonth = snapshot.dayOfMonth;
            view.weekday = snapshot.weekday;
            view.checkedMask = snapshot.checkedMask;
            view.monthlyCount = snapshot.monthlyCount;
            view.claimedMask = snapshot.claimedMask;
        }
        view.success = success;
        view.message = message == null ? "" : message;
        return view;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeBoolean(enabled);
        buf.writeBoolean(success);
        buf.writeInt(year);
        buf.writeInt(month);
        buf.writeInt(dayOfMonth);
        buf.writeInt(weekday);
        buf.writeInt(checkedMask);
        buf.writeInt(monthlyCount);
        buf.writeInt(claimedMask);
        ByteBufUtils.writeUTF8String(buf, message == null ? "" : message);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        enabled = buf.readBoolean();
        success = buf.readBoolean();
        year = buf.readInt();
        month = buf.readInt();
        dayOfMonth = buf.readInt();
        weekday = buf.readInt();
        checkedMask = buf.readInt();
        monthlyCount = buf.readInt();
        claimedMask = buf.readInt();
        message = ByteBufUtils.readUTF8String(buf);
        if (message == null) {
            message = "";
        }
    }

    public static class Handler implements IMessageHandler<MessageCheckinView, IMessage> {

        @Override
        public IMessage onMessage(MessageCheckinView message, MessageContext ctx) {
            Minecraft.getMinecraft().addScheduledTask(() -> handleClient(message));
            return null;
        }

        @SideOnly(Side.CLIENT)
        private static void handleClient(MessageCheckinView message) {
            CheckinClientStore.apply(message.enabled, message.success, message.year, message.month,
                    message.dayOfMonth, message.weekday, message.checkedMask, message.monthlyCount,
                    message.claimedMask, message.message);
        }
    }
}
