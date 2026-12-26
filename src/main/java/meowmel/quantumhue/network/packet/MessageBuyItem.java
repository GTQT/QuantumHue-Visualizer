package meowmel.quantumhue.network.packet;

import io.netty.buffer.ByteBuf;
import meowmel.quantumhue.QuantumHue;
import meowmel.quantumhue.market.BuyOrder;
import meowmel.quantumhue.market.EconomyBridge;
import meowmel.quantumhue.market.OfflineEarningsDatabase;
import meowmel.quantumhue.market.ShopDatabase;
import meowmel.quantumhue.market.ShopDelivery;
import meowmel.quantumhue.market.TradeItem;
import meowmel.quantumhue.network.PacketHandler;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

import java.util.OptionalLong;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Consumer;

/** 购买玩家上架的商品（一口价）。 */
public class MessageBuyItem implements IMessage {

    private UUID listingId;
    private int quantity;

    public MessageBuyItem() {}

    public MessageBuyItem(UUID listingId, int quantity) {
        this.listingId = listingId;
        this.quantity = quantity;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        listingId = new UUID(buf.readLong(), buf.readLong());
        quantity = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeLong(listingId.getMostSignificantBits());
        buf.writeLong(listingId.getLeastSignificantBits());
        buf.writeInt(quantity);
    }

    @FunctionalInterface
    interface Delivery {
        void give(TradeItem listing, int count, long price);
    }

    boolean purchase(ShopDatabase database, UUID buyerId, BiPredicate<TradeItem, Long> charge,
                     Delivery delivery, Consumer<String> reject) {
        TradeItem listing = database.getListing(listingId);
        if (listing == null || listing.isExpired()) {
            reject.accept("§c商品不存在或已下架");
            return false;
        }
        if (quantity <= 0) {
            return false;
        }
        if (listing.quantity < quantity) {
            reject.accept("§c商品库存不足");
            return false;
        }
        boolean systemSeller = BuyOrder.SYSTEM_SELLER_UUID.equals(listing.sellerUUID);
        if (!systemSeller && (listing.sellerUUID == null || buyerId.equals(listing.sellerUUID))) {
            reject.accept("§c不能购买自己上架的商品");
            return false;
        }
        if (listing.pricePerUnit < 0L) {
            reject.accept("§c商品价格无效");
            return false;
        }

        long totalPrice;
        try {
            totalPrice = Math.multiplyExact(listing.pricePerUnit, (long) quantity);
        } catch (ArithmeticException overflow) {
            reject.accept("§c价格溢出");
            return false;
        }
        if (!charge.test(listing, totalPrice)) {
            return false;
        }
        delivery.give(listing, quantity, totalPrice);

        int remaining = listing.quantity - quantity;
        if (remaining <= 0) {
            database.removeListing(listingId);
        } else {
            database.updateQuantity(listingId, remaining);
        }
        return true;
    }

    public static class Handler implements IMessageHandler<MessageBuyItem, IMessage> {

        @Override
        public IMessage onMessage(MessageBuyItem message, MessageContext ctx) {
            EntityPlayerMP buyer = ctx.getServerHandler().player;
            buyer.server.addScheduledTask(() -> handle(buyer, message));
            return null;
        }

        private static void handle(EntityPlayerMP buyer, MessageBuyItem message) {
            ShopDatabase database = ShopDatabase.get(buyer.world);
            if (!message.purchase(database, buyer.getUniqueID(),
                    (listing, price) -> charge(buyer, listing, price),
                    (listing, count, price) -> deliver(buyer, listing, count, price),
                    reason -> buyer.sendMessage(new TextComponentString(reason)))) {
                return;
            }
            // 只把这条商品的变更推给买家，不再重发整个商店
            PacketHandler.sendTo(MessageShopView.listingUpdate(message.listingId,
                    database.getListing(message.listingId), EconomyBridge.get(buyer)), buyer);
        }

        private static boolean charge(EntityPlayerMP buyer, TradeItem listing, long totalPrice) {
            OptionalLong buyerMoneyOpt = EconomyBridge.tryGet(buyer);
            if (!buyerMoneyOpt.isPresent()) {
                buyer.sendMessage(new TextComponentString("§c当前没有可用的货币系统，无法购买"));
                return false;
            }
            long buyerMoney = buyerMoneyOpt.getAsLong();
            if (buyerMoney < totalPrice) {
                buyer.sendMessage(new TextComponentString(String.format(
                        "§c货币不足，需要：%1$s，当前：%2$s", totalPrice, buyerMoney)));
                return false;
            }

            if (!BuyOrder.SYSTEM_SELLER_UUID.equals(listing.sellerUUID)) {
                if (!EconomyBridge.transfer(buyer.world, buyer.getUniqueID(), listing.sellerUUID, totalPrice)) {
                    buyer.sendMessage(new TextComponentString("§c交易失败，卖家账户已达上限或余额不足"));
                    return false;
                }
            } else if (!EconomyBridge.withdraw(buyer, totalPrice)) {
                buyer.sendMessage(new TextComponentString("§c扣款失败，请稍后再试"));
                return false;
            }
            return true;
        }

        private static void deliver(EntityPlayerMP buyer, TradeItem listing, int quantity, long totalPrice) {
            if (!BuyOrder.SYSTEM_SELLER_UUID.equals(listing.sellerUUID)) {
                EntityPlayerMP seller = buyer.server.getPlayerList().getPlayerByUUID(listing.sellerUUID);
                if (seller != null) {
                    seller.sendMessage(new TextComponentString(String.format(
                            "§a✓ 售出商品：%1$s ×%2$s，收入：%3$s 货币",
                            listing.itemStack.getDisplayName(), quantity, totalPrice)));
                    PacketHandler.sendTo(MessageShopView.money(EconomyBridge.get(seller)), seller);
                } else {
                    addOfflineEarnings(buyer.world, listing.sellerUUID, totalPrice,
                            listing.itemStack.getDisplayName(), quantity, buyer.getName());
                }
            } else {
                QuantumHue.LOGGER.info("[Shop] 系统商店售出：{} ×{}，回收货币：{}",
                        listing.itemStack.getDisplayName(), quantity, totalPrice);
            }

            ShopDelivery.give(buyer, listing.itemStack, quantity);
            buyer.sendMessage(new TextComponentString(String.format(
                    "§a✓ 购买成功：%1$s ×%2$s，花费：%3$s 货币",
                    listing.itemStack.getDisplayName(), quantity, totalPrice)));
        }

        private static void addOfflineEarnings(World world, UUID sellerUUID, long amount,
                                               String itemName, int quantity, String buyerName) {
            OfflineEarningsDatabase database = OfflineEarningsDatabase.get(world);
            ITextComponent source = new TextComponentString(String.format(
                    "出售：%1$s x%2$s (买家：%3$s)", itemName, quantity, buyerName));
            database.addEarning(sellerUUID, amount, source);
            QuantumHue.LOGGER.info("[Shop] 记录离线收益：玩家 {} 获得 {} 货币 ({})", sellerUUID, amount, source);
        }
    }
}
