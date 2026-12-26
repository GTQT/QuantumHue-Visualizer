package meowmel.quantumhue.network.packet;

import meowmel.quantumhue.market.BuyOrder;
import meowmel.quantumhue.market.ShopDatabase;
import meowmel.quantumhue.market.WalletDatabase;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.function.LongPredicate;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class BuyOrderSettlementTest {

    private static final UUID SELLER = new UUID(10L, 20L);
    private final WalletDatabase wallet = new WalletDatabase();
    private final ShopDatabase shop = new ShopDatabase();
    private final InventoryBasic inventory = new InventoryBasic("order", false, 4);
    private BuyOrder order;

    @BeforeAll
    static void registerVanilla() {
        Bootstrap.register();
    }

    @BeforeEach
    void prepareOrder() {
        ItemStack sample = new ItemStack(Items.DIAMOND).setStackDisplayName("Cut");
        order = new BuyOrder(sample, 7L, 5, false);
        order.expireTime = Long.MAX_VALUE;
        shop.addBuyOrder(order);
        inventory.setInventorySlotContents(0, new ItemStack(Items.DIAMOND, 9));
        inventory.setInventorySlotContents(1, sample.copy());
        sample.setCount(4);
        inventory.setInventorySlotContents(2, sample);
        assertTrue(wallet.setBalance(SELLER, 10L));
    }

    @Test
    void failedCreditRefundsTheExactTaggedGoodsAndDoesNotAdvanceTheOrder() {
        NBTTagCompound before = wallet.writeToNBT(new NBTTagCompound());
        assertFalse(new MessageSellToOrder(order.id, 3).sell(shop, inventory, 1, this::balance, amount -> {
            assertEquals(21L, amount);
            assertEquals(2, matchingItems());
            return false;
        }, (prototype, count) -> {
            assertTrue(ShopDatabase.matchesExact(order.itemStack, prototype));
            assertEquals(3, count);
            assertTrue(inventory.getStackInSlot(3).isEmpty());
            ItemStack returned = prototype.copy();
            returned.setCount(count);
            inventory.setInventorySlotContents(3, returned);
        }, text -> {}));

        assertEquals(before, wallet.writeToNBT(new NBTTagCompound()));
        assertEquals(5, matchingItems());
        assertEquals(3, inventory.getStackInSlot(3).getCount());
        assertEquals(9, inventory.getStackInSlot(0).getCount());
        assertEquals(0, order.totalBought);
        assertEquals(Collections.singletonList(order), shop.getAllBuyOrders());
    }

    @Test
    void quantityAndBalanceFailuresLeaveInventoryAndProgressUntouched() {
        for (int quantity : new int[] {Integer.MIN_VALUE, 0, 6, Integer.MAX_VALUE}) {
            assertFalse(sell(quantity, this::balance, amount -> fail("unexpected credit")));
        }
        assertFalse(sell(1, OptionalLong::empty, amount -> fail("wallet unavailable")));
        assertTrue(wallet.setBalance(SELLER, Long.MAX_VALUE - 6L));
        assertFalse(sell(1, this::balance, amount -> fail("balance overflow")));
        order.pricePerUnit = Long.MAX_VALUE;
        assertFalse(sell(2, this::balance, amount -> fail("price overflow")));
        assertEquals(Long.MAX_VALUE - 6L, balance().getAsLong());
        assertEquals(1, inventory.getStackInSlot(1).getCount());
        assertEquals(4, inventory.getStackInSlot(2).getCount());
        assertEquals(0, order.totalBought);
    }

    @Test
    void exactRemainingQuantityPaysOnceAndCompletesTheOrder() {
        LongPredicate deposit = amount -> wallet.deposit(SELLER, amount);
        assertTrue(sell(3, this::balance, deposit));
        assertEquals(31L, balance().getAsLong());
        assertEquals(2, matchingItems());
        assertEquals(2, order.getRemaining());
        assertFalse(sell(3, this::balance, deposit));
        assertTrue(sell(2, this::balance, deposit));
        assertTrue(shop.getAllBuyOrders().isEmpty());
        assertFalse(sell(1, this::balance, deposit));
        assertEquals(45L, balance().getAsLong());
        assertEquals(0, matchingItems());
        assertEquals(9, inventory.getStackInSlot(0).getCount());
        assertEquals(5, order.totalBought);
    }

    private boolean sell(int quantity, Supplier<OptionalLong> balance, LongPredicate deposit) {
        return new MessageSellToOrder(order.id, quantity).sell(shop, inventory, 1, balance, deposit,
                (stack, count) -> fail("unexpected refund"), text -> {});
    }

    private int matchingItems() {
        return ShopDatabase.countMatching(inventory, order.itemStack);
    }

    private OptionalLong balance() {
        return wallet.tryGetBalance(SELLER);
    }
}
