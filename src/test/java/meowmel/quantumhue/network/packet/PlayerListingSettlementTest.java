package meowmel.quantumhue.network.packet;

import meowmel.quantumhue.market.ShopDatabase;
import meowmel.quantumhue.market.TradeItem;
import meowmel.quantumhue.market.WalletDatabase;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class PlayerListingSettlementTest {

    private static final UUID BUYER = new UUID(1L, 1L);
    private static final UUID SELLER = new UUID(2L, 2L);
    private final WalletDatabase wallet = new WalletDatabase();
    private final ShopDatabase shop = new ShopDatabase();
    private TradeItem listing;
    private int delivered;
    private int attempts;

    @BeforeAll
    static void registerVanilla() {
        Bootstrap.register();
    }

    @BeforeEach
    void listDiamonds() {
        ItemStack diamond = new ItemStack(Items.DIAMOND).setStackDisplayName("Lot");
        listing = new TradeItem(diamond, 10L, 5, SELLER, "Seller");
        listing.expireTime = Long.MAX_VALUE;
        shop.addListing(listing);
        assertTrue(wallet.setBalance(BUYER, 50L));
    }

    @Test
    void sellerBalanceOverflowRejectsPaymentWithoutReleasingGoods() {
        assertTrue(wallet.setBalance(SELLER, Long.MAX_VALUE - 19L));
        assertFalse(buy(2));

        assertEquals(1, attempts);
        assertEquals(50L, balance(BUYER));
        assertEquals(Long.MAX_VALUE - 19L, balance(SELLER));
        assertSame(listing, shop.getListing(listing.id));
        assertEquals(Collections.singletonList(listing), shop.getListingsBySeller(SELLER));
        assertEquals(5, listing.quantity);
        assertEquals(0, delivered);
    }

    @Test
    void failedPurchaseCanBeRetriedAndOnlyPaidUnitsLeaveTheListing() {
        assertTrue(wallet.setBalance(BUYER, 19L));
        assertFalse(buy(2));
        assertEquals(19L, balance(BUYER));
        assertEquals(0L, balance(SELLER));
        assertEquals(5, listing.quantity);
        assertEquals(0, delivered);

        assertTrue(wallet.deposit(BUYER, 31L));
        assertTrue(buy(2));
        assertEquals(30L, balance(BUYER));
        assertEquals(20L, balance(SELLER));
        assertEquals(3, shop.getListing(listing.id).quantity);
        assertEquals(2, delivered);
        assertTrue(buy(3));
        assertFalse(buy(1));
        assertEquals(0L, balance(BUYER));
        assertEquals(50L, balance(SELLER));
        assertNull(shop.getListing(listing.id));
        assertTrue(shop.getListingsBySeller(SELLER).isEmpty());
        assertEquals(5, delivered);
    }

    @Test
    void invalidQuantityPriceAndSelfPurchaseNeverReachPayment() {
        for (int count : new int[] {Integer.MIN_VALUE, -1, 0, 6, Integer.MAX_VALUE}) {
            assertFalse(buy(count));
        }
        assertFalse(new MessageBuyItem(listing.id, 1).purchase(shop, SELLER,
                (item, amount) -> fail("self-purchase charged"), (item, n, amount) -> fail("delivered"), text -> {}));
        listing.pricePerUnit = -1L;
        assertFalse(buy(1));
        listing.pricePerUnit = Long.MAX_VALUE / 2L + 1L;
        assertFalse(buy(2));
        assertEquals(0, attempts);
        assertEquals(0, delivered);
        assertEquals(5, listing.quantity);
    }

    @Test
    void expiredListingCannotBePurchasedFromAStaleView() {
        listing.expireTime = System.currentTimeMillis() - 1_000L;
        assertTrue(shop.getAllListings().isEmpty());
        assertFalse(buy(2));
        assertEquals(0, attempts);
        assertEquals(0, delivered);
        assertEquals(50L, balance(BUYER));
        assertEquals(0L, balance(SELLER));
        assertSame(listing, shop.getListing(listing.id));
        assertEquals(5, listing.quantity);
    }

    @Test
    void restartKeepsExpiredGoodsRetrievableOnlyWithinSevenDays() {
        long now = System.currentTimeMillis();
        listing.expireTime = now - TimeUnit.DAYS.toMillis(6);
        TradeItem abandoned = new TradeItem(new ItemStack(Items.GOLD_INGOT), 4L, 1, SELLER, "Seller");
        abandoned.expireTime = now - TimeUnit.DAYS.toMillis(8);
        shop.addListing(abandoned);

        ShopDatabase restored = new ShopDatabase();
        restored.readFromNBT(shop.writeToNBT(new NBTTagCompound()));
        assertTrue(restored.getAllListings().isEmpty());
        assertNull(restored.getListing(abandoned.id));
        TradeItem retrievable = restored.getListing(listing.id);
        assertEquals(Collections.singletonList(retrievable), restored.getListingsBySeller(SELLER));
        assertEquals(5, retrievable.quantity);
        assertTrue(ShopDatabase.matchesExact(listing.itemStack, retrievable.itemStack));
        assertEquals(0, restored.cleanupExpiredListings());
        restored.removeListing(listing.id);
        assertTrue(restored.getListingsBySeller(SELLER).isEmpty());
    }

    private boolean buy(int units) {
        return new MessageBuyItem(listing.id, units).purchase(shop, BUYER, (item, price) -> {
            attempts++;
            return wallet.transfer(BUYER, item.sellerUUID, price);
        }, (item, count, price) -> {
            assertSame(listing, item);
            assertEquals(units, count);
            assertEquals(10L * units, price);
            delivered += count;
        }, text -> {});
    }

    private long balance(UUID account) {
        return wallet.tryGetBalance(account).getAsLong();
    }
}
