package meowmel.quantumhue.network.packet;

import io.netty.buffer.ByteBuf;
import meowmel.quantumhue.market.BuyOrder;
import meowmel.quantumhue.market.EconomyBridge;
import meowmel.quantumhue.market.ShopDatabase;
import meowmel.quantumhue.market.ShopDelivery;
import meowmel.quantumhue.network.PacketHandler;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

import java.util.OptionalLong;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.LongPredicate;
import java.util.function.ObjIntConsumer;
import java.util.function.Supplier;

/** 把手里的物品卖给收购订单（含系统订单）。 */
public class MessageSellToOrder implements IMessage {

    private UUID orderId;
    private int quantity;

    public MessageSellToOrder() {}

    public MessageSellToOrder(UUID orderId, int quantity) {
        this.orderId = orderId;
        this.quantity = quantity;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        orderId = new UUID(buf.readLong(), buf.readLong());
        quantity = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeLong(orderId.getMostSignificantBits());
        buf.writeLong(orderId.getLeastSignificantBits());
        buf.writeInt(quantity);
    }

    boolean sell(ShopDatabase database, IInventory inventory, int preferredSlot, Supplier<OptionalLong> balance,
                 LongPredicate deposit, ObjIntConsumer<ItemStack> refund, Consumer<String> reply) {
        BuyOrder order = null;
        for (BuyOrder candidate : database.getAllBuyOrders()) {
            if (candidate.id.equals(orderId)) {
                order = candidate;
                break;
            }
        }
        if (order == null) {
            reply.accept("§c收购订单不存在或已完成");
            return false;
        }
        if (quantity <= 0) {
            return false;
        }
        if (order.getRemaining() < quantity) {
            reply.accept(String.format(
                    "§c收购数量不足，剩余：%1$s", order.getRemaining()));
            return false;
        }

        if (order.pricePerUnit < 0L) {
            reply.accept("§c收购价格无效");
            return false;
        }
        long earnings;
        try {
            earnings = Math.multiplyExact(order.pricePerUnit, (long) quantity);
        } catch (ArithmeticException overflow) {
            reply.accept("§c价格溢出");
            return false;
        }
        OptionalLong currentOpt = balance.get();
        if (!currentOpt.isPresent()) {
            reply.accept("§c当前没有可用的货币系统，无法出售");
            return false;
        }
        try {
            Math.addExact(currentOpt.getAsLong(), earnings);
        } catch (ArithmeticException overflow) {
            reply.accept("§c货币数量溢出，无法出售");
            return false;
        }
        int total = ShopDatabase.countMatching(inventory, order.itemStack);
        if (total < quantity || !ShopDatabase.deductMatching(
                inventory, preferredSlot, order.itemStack, quantity)) {
            reply.accept(String.format(
                    "§c物品不足，当前持有：%1$s", total));
            return false;
        }

        if (!deposit.test(earnings)) {
            refund.accept(order.itemStack, quantity);
            reply.accept("§c货币入账失败，物品已退回");
            return false;
        }
        database.updateBuyOrderProgress(orderId, quantity);

        reply.accept(String.format(
                "§a✓ 出售成功：%1$s ×%2$s，收入：%3$s 货币",
                order.itemStack.getDisplayName(), quantity, earnings));
        return true;
    }

    public static class Handler implements IMessageHandler<MessageSellToOrder, IMessage> {

        @Override
        public IMessage onMessage(MessageSellToOrder message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().player;
            player.server.addScheduledTask(() -> handle(player, message));
            return null;
        }

        private static void handle(EntityPlayerMP player, MessageSellToOrder message) {
            ShopDatabase database = ShopDatabase.get(player.world);
            if (!message.sell(database, player.inventory, player.inventory.currentItem,
                    () -> EconomyBridge.tryGet(player), amount -> EconomyBridge.deposit(player, amount),
                    (stack, count) -> ShopDelivery.give(player, stack, count),
                    text -> player.sendMessage(new TextComponentString(text)))) {
                return;
            }
            // 订单进度/移除直接回发一份收购列表视图，不再重发整个商店
            PacketHandler.sendTo(MessageShopView.buyOrders(database.getAllBuyOrders(),
                    EconomyBridge.get(player), false), player);
        }
    }
}
