package meowmel.quantumhue.network;

import io.netty.buffer.ByteBuf;
import meowmel.quantumhue.igi.BloodMagicDataCache;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

public class BloodMagicDataResponse implements IMessage {

    private byte status;
    private int lp;
    private int orbTier;

    public BloodMagicDataResponse() {}

    public BloodMagicDataResponse(byte status, int lp, int orbTier) {
        this.status = status;
        this.lp = lp;
        this.orbTier = orbTier;
    }

    public byte getStatus() {
        return status;
    }

    public int getLp() {
        return lp;
    }

    public int getOrbTier() {
        return orbTier;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        status = buf.readByte();
        lp = buf.readInt();
        orbTier = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(status);
        buf.writeInt(lp);
        buf.writeInt(orbTier);
    }

    public static class Handler implements IMessageHandler<BloodMagicDataResponse, IMessage> {

        @Override
        public IMessage onMessage(BloodMagicDataResponse message, MessageContext ctx) {
            if (ctx.side == Side.CLIENT && FMLCommonHandler.instance().getEffectiveSide().isClient()) {
                handleClient(message, ctx, System.nanoTime());
            }
            return null;
        }

        @SideOnly(Side.CLIENT)
        private static void handleClient(BloodMagicDataResponse message, MessageContext ctx, long receivedNanos) {
            BloodMagicDataCache.scheduleUpdate(ctx.netHandler, message.status, message.lp, message.orbTier,
                    receivedNanos);
        }
    }
}
