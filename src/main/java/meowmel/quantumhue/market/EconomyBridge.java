package meowmel.quantumhue.market;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

import java.util.OptionalLong;
import java.util.UUID;

public final class EconomyBridge {

    private EconomyBridge() {}

    public static boolean available() {
        WalletDatabase wallet = WalletDatabase.resolveCurrentServer();
        return wallet != null && wallet.isHealthy();
    }

    public static boolean available(World world) {
        WalletDatabase wallet = WalletDatabase.resolve(world);
        return wallet != null && wallet.isHealthy();
    }

    public static boolean available(EntityPlayer player) {
        return player != null && available(player.world);
    }

    public static boolean hasAccount(World world, UUID account) {
        WalletDatabase wallet = WalletDatabase.resolve(world);
        return wallet != null && wallet.hasAccount(account);
    }

    public static long get(EntityPlayer player) {
        return tryGet(player).orElse(0L);
    }

    public static OptionalLong tryGet(EntityPlayer player) {
        if (player == null) {
            return OptionalLong.empty();
        }
        return tryGet(player.world, player.getUniqueID());
    }

    public static OptionalLong tryGet(World world, UUID account) {
        WalletDatabase wallet = WalletDatabase.resolve(world);
        return wallet == null ? OptionalLong.empty() : wallet.tryGetBalance(account);
    }

    public static boolean set(EntityPlayer player, long amount) {
        if (player == null) {
            return false;
        }
        return set(player.world, player.getUniqueID(), amount);
    }

    public static boolean set(World world, UUID account, long amount) {
        WalletDatabase wallet = WalletDatabase.resolve(world);
        return wallet != null && wallet.setBalance(account, amount);
    }

    public static boolean deposit(EntityPlayer player, long delta) {
        if (player == null) {
            return false;
        }
        return deposit(player.world, player.getUniqueID(), delta);
    }

    public static boolean deposit(World world, UUID account, long delta) {
        WalletDatabase wallet = WalletDatabase.resolve(world);
        return wallet != null && wallet.deposit(account, delta);
    }

    public static boolean withdraw(EntityPlayer player, long delta) {
        if (player == null) {
            return false;
        }
        return withdraw(player.world, player.getUniqueID(), delta);
    }

    public static boolean withdraw(World world, UUID account, long delta) {
        WalletDatabase wallet = WalletDatabase.resolve(world);
        return wallet != null && wallet.withdraw(account, delta);
    }

    public static boolean transfer(World world, UUID from, UUID to, long amount) {
        WalletDatabase wallet = WalletDatabase.resolve(world);
        return wallet != null && wallet.transfer(from, to, amount);
    }

    public static WalletDatabase.SettlementOutcome applySettlement(World world, UUID settlementId,
                                                                   UUID account, long delta,
                                                                   boolean clampDebitToZero) {
        WalletDatabase wallet = WalletDatabase.resolve(world);
        return wallet == null
                ? WalletDatabase.SettlementOutcome.REJECTED
                : wallet.applySettlement(settlementId, account, delta, clampDebitToZero);
    }
}
