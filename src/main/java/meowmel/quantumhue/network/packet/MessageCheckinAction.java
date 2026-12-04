package meowmel.quantumhue.network.packet;

import io.netty.buffer.ByteBuf;
import meowmel.quantumhue.checkin.CheckinService;
import meowmel.quantumhue.network.PacketHandler;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * 客户端请求签到状态 / 签到 / 领取累计奖励。
 *
 * <p>请求里没有日期、没有奖励内容，只有动作与累计档次；日期与发放全部由服务端决定。
 */
public class MessageCheckinAction implements IMessage {

    public enum Mode {
        /** 只读取当前状态。 */
        STATUS,
        /** 签到今天。 */
        CHECK_IN,
        /** 领取某个累计档次。 */
        CLAIM
    }

    private Mode mode = Mode.STATUS;
    private int milestoneDays;

    public MessageCheckinAction() {}

    private MessageCheckinAction(Mode mode, int milestoneDays) {
        this.mode = mode;
        this.milestoneDays = milestoneDays;
    }

    public static MessageCheckinAction status() {
        return new MessageCheckinAction(Mode.STATUS, 0);
    }

    public static MessageCheckinAction checkIn() {
        return new MessageCheckinAction(Mode.CHECK_IN, 0);
    }

    public static MessageCheckinAction claim(int milestoneDays) {
        return new MessageCheckinAction(Mode.CLAIM, milestoneDays);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        int ordinal = buf.readByte();
        Mode[] modes = Mode.values();
        mode = ordinal >= 0 && ordinal < modes.length ? modes[ordinal] : Mode.STATUS;
        milestoneDays = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(mode.ordinal());
        buf.writeInt(milestoneDays);
    }

    public static class Handler implements IMessageHandler<MessageCheckinAction, IMessage> {

        @Override
        public IMessage onMessage(MessageCheckinAction message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().player;
            player.server.addScheduledTask(() -> handle(player, message));
            return null;
        }

        private static void handle(EntityPlayerMP player, MessageCheckinAction message) {
            switch (message.mode) {
                case CHECK_IN:
                    reply(player, CheckinService.checkIn(player));
                    break;
                case CLAIM:
                    reply(player, CheckinService.claimMilestone(player, message.milestoneDays));
                    break;
                case STATUS:
                default:
                    PacketHandler.sendTo(MessageCheckinView.status(CheckinService.snapshot(player)), player);
                    break;
            }
        }

        private static void reply(EntityPlayerMP player, CheckinService.Result result) {
            CheckinService.Snapshot snapshot = CheckinService.snapshot(player);
            PacketHandler.sendTo(MessageCheckinView.result(snapshot, result.message, result.success), player);
        }
    }
}
