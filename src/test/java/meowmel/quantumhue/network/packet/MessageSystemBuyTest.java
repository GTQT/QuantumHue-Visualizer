package meowmel.quantumhue.network.packet;

import meowmel.quantumhue.market.ShopDatabase;
import meowmel.quantumhue.market.SystemShopCatalog;
import meowmel.quantumhue.market.WalletDatabase;
import net.minecraft.init.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.OptionalLong;
import java.util.UUID;

import static meowmel.quantumhue.market.SystemShopFixtures.catalog;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class MessageSystemBuyTest {

    private static final UUID BUYER = new UUID(0L, 1L);
    private static final String STOCK_KEY = "tools/arrow";
    private final WalletDatabase wallet = new WalletDatabase();
    private final ShopDatabase database = new ShopDatabase();
    private final List<Integer> deliveries = new ArrayList<>();
    private final List<String> replies = new ArrayList<>();

    @BeforeAll
    static void registerVanilla() {
        Bootstrap.register();
    }

    @Test
    void lastTwoBundlesChargePerBundleAndRecordSalesAfterDelivery() {
        SystemShopCatalog catalog = catalog(25L, 16, 2, database);
        assertTrue(wallet.setBalance(BUYER, 50L));

        assertTrue(request(2).purchase(catalog, database, () -> wallet.tryGetBalance(BUYER),
                amount -> wallet.withdraw(BUYER, amount), (entry, count) -> {
                    assertSame(catalog.find("tools", "arrow"), entry);
                    assertEquals(0L, balance());
                    assertEquals(0, database.getSystemSold(STOCK_KEY));
                    deliveries.add(count);
                }, replies::add));

        rejectBeforePayment(catalog(25L, 16, 2, database), 1);
        assertEquals(Collections.singletonList(32), deliveries);
        assertEquals(2, database.getSystemSold(STOCK_KEY));
        assertEquals(0, database.getSystemStock(STOCK_KEY, 2));
        assertEquals(2, replies.size());
    }

    @Test
    void missingAndInsufficientOffersNeverReachTheWallet() {
        assertTrue(wallet.setBalance(BUYER, 100L));
        database.addSystemSold(STOCK_KEY, 3);

        rejectBeforePayment(SystemShopCatalog.empty(), 1);
        rejectBeforePayment(catalog(1L, 1, 0), 1);
        rejectBeforePayment(catalog(1L, 1, 2), 3);

        assertEquals(100L, balance());
        assertEquals(3, database.getSystemSold(STOCK_KEY));
        assertEquals(3, replies.size());
        assertTrue(deliveries.isEmpty());
    }

    @Test
    void nonPositiveQuantitiesStaySilentAndDoNotWriteStock() {
        SystemShopCatalog catalog = catalog(3L, 64, -1);
        rejectBeforePayment(catalog, 0);
        rejectBeforePayment(catalog, -1);
        rejectBeforePayment(catalog, Integer.MIN_VALUE);

        assertTrue(replies.isEmpty());
        assertEquals(0, database.getSystemSold(STOCK_KEY));
        assertTrue(deliveries.isEmpty());
    }

    @Test
    void rejectsRawNegativePricesWhileAllowingFreeGoods() {
        rejectBeforePayment(catalog(-1L, 1, 1), 1);
        assertEquals(0, database.getSystemSold(STOCK_KEY));
        assertTrue(deliveries.isEmpty());

        assertTrue(buy(catalog(0L, 1, 1), 1));
        assertEquals(0L, balance());
        assertEquals(Collections.singletonList(1), deliveries);
        assertEquals(1, database.getSystemSold(STOCK_KEY));
    }

    @Test
    void unlimitedStockStillObeysThe2304ItemLimit() {
        SystemShopCatalog catalog = catalog(1L, 64, -1);
        assertTrue(wallet.setBalance(BUYER, 36L));
        rejectBeforePayment(catalog, 37);
        rejectBeforePayment(catalog, Integer.MAX_VALUE);

        assertTrue(buy(catalog, 36));
        assertEquals(Collections.singletonList(2304), deliveries);
        assertEquals(36, database.getSystemSold(STOCK_KEY));
        assertEquals(-1, database.getSystemStock(STOCK_KEY, -1));
        assertEquals(0L, balance());
    }

    @Test
    void largestConfiguredBundleCanBeBoughtOncePerRequest() {
        SystemShopCatalog catalog = catalog(7L, 4096, 2);
        assertTrue(wallet.setBalance(BUYER, 14L));
        rejectBeforePayment(catalog, 2);

        assertTrue(buy(catalog, 1));
        assertEquals(7L, balance());
        assertEquals(Collections.singletonList(4096), deliveries);
        assertEquals(1, database.getSystemSold(STOCK_KEY));
    }

    @Test
    void overflowingPriceIsRejectedButTheLargestSafePairCanBePaid() {
        long price = Long.MAX_VALUE / 2;
        assertTrue(wallet.setBalance(BUYER, Long.MAX_VALUE));
        rejectBeforePayment(catalog(price + 1, 1, 2), 2);
        assertEquals(0, database.getSystemSold(STOCK_KEY));

        assertTrue(buy(catalog(price, 1, 2), 2));
        assertEquals(1L, balance());
        assertEquals(Collections.singletonList(2), deliveries);
        assertEquals(2, database.getSystemSold(STOCK_KEY));
    }

    @Test
    void unavailableInsufficientOrDeclinedPaymentCannotDeliverOrConsumeStock() {
        assertTrue(wallet.setBalance(BUYER, 5L));
        SystemShopCatalog catalog = catalog(6L, 1, 1);
        assertFalse(request(1).purchase(catalog, database, OptionalLong::empty,
                amount -> fail("No account"), (entry, count) -> deliveries.add(count), replies::add));
        assertFalse(buy(catalog, 1));
        assertFalse(request(1).purchase(catalog, database, () -> OptionalLong.of(6L),
                amount -> false, (entry, count) -> deliveries.add(count), replies::add));

        assertEquals(5L, balance());
        assertEquals(0, database.getSystemSold(STOCK_KEY));
        assertTrue(deliveries.isEmpty());
        assertEquals(3, replies.size());
    }

    private static MessageSystemBuy request(int quantity) {
        return new MessageSystemBuy("tools", "arrow", quantity);
    }

    private boolean buy(SystemShopCatalog catalog, int quantity) {
        return request(quantity).purchase(catalog, database, () -> wallet.tryGetBalance(BUYER),
                amount -> wallet.withdraw(BUYER, amount), (entry, count) -> deliveries.add(count), replies::add);
    }

    private void rejectBeforePayment(SystemShopCatalog catalog, int quantity) {
        assertFalse(request(quantity).purchase(catalog, database, () -> fail("Unexpected wallet lookup"),
                amount -> fail("Unexpected debit"), (entry, count) -> fail("Unexpected delivery"), replies::add));
    }

    private long balance() {
        return wallet.tryGetBalance(BUYER).getAsLong();
    }
}
