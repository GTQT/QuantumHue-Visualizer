package meowmel.quantumhue.command;

import com.mojang.authlib.GameProfile;
import meowmel.quantumhue.QuantumHue;
import meowmel.quantumhue.config.PageConfigs;
import meowmel.quantumhue.mail.MailService;
import meowmel.quantumhue.market.EconomyBridge;
import meowmel.quantumhue.network.PacketHandler;
import meowmel.quantumhue.network.packet.MessageShopView;
import meowmel.quantumhue.network.packet.OpenPagePacket;
import meowmel.quantumhue.network.packet.RefreshPagesPacket;
import meowmel.quantumhue.notice.VersionState;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.PlayerList;
import net.minecraft.server.management.PlayerProfileCache;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.OptionalLong;
import java.util.UUID;

public class CommandQuantumHue extends CommandBase {

    static final int MONEY_ADMIN_PERMISSION_LEVEL = 2;

    @Override
    public String getName() {
        return "quantumhue";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/quantumhue <reload|refresh|shop|news|balance|money>";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public List<String> getAliases() {
        List<String> aliases = new ArrayList<>();
        aliases.add("qh");
        return aliases;
    }

    static boolean canUseMoneyAdmin(ICommandSender sender, String commandName) {
        return sender != null && sender.canUseCommand(MONEY_ADMIN_PERMISSION_LEVEL, commandName);
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) {
        if (args.length < 1) {
            sender.sendMessage(new TextComponentString("§c用法：" + getUsage(sender)));
            return;
        }
        String action = args[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "reload":
                PageConfigs.reload();
                VersionState.loadCached();
                sender.sendMessage(new TextComponentString("§a[QuantumHue] 配置已重新加载"));
                return;
            case "refresh":
                PageConfigs.reload();
                VersionState.loadCached();
                MailService.refreshNow(server.getWorld(0));
                if (sender instanceof EntityPlayerMP) {
                    PacketHandler.sendTo(new RefreshPagesPacket(), (EntityPlayerMP) sender);
                }
                sender.sendMessage(new TextComponentString(
                        "§a[QuantumHue] 正在后台刷新更新日志、公告、社群服务与邮件"));
                return;
            case "shop":
                open(sender, true);
                return;
            case "news":
                open(sender, false);
                return;
            case "balance":
                handleBalance(sender);
                return;
            case "money":
                handleMoney(server, sender, args);
                return;
            default:
                sender.sendMessage(new TextComponentString("§c用法：" + getUsage(sender)));
        }
    }

    private void handleBalance(ICommandSender sender) {
        if (!(sender instanceof EntityPlayerMP)) {
            sender.sendMessage(new TextComponentString("§c该命令仅限玩家使用"));
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) sender;
        OptionalLong balance = EconomyBridge.tryGet(player);
        if (!balance.isPresent()) {
            sender.sendMessage(new TextComponentString("§c当前货币系统不可用"));
            return;
        }
        sender.sendMessage(new TextComponentString(String.format(
                "§a[QuantumHue] 当前余额：§e%1$s §a货币", balance.getAsLong())));
    }

    private void handleMoney(MinecraftServer server, ICommandSender sender, String[] args) {
        if (!canUseMoneyAdmin(sender, getName())) {
            sender.sendMessage(new TextComponentString("§c你没有权限执行此命令"));
            return;
        }
        if (args.length < 3) {
            sender.sendMessage(new TextComponentString("§c用法：/qh money <get|set|add> <player> [amount]"));
            return;
        }
        String op = args[1].toLowerCase(Locale.ROOT);
        long parsedAmount = 0L;
        switch (op) {
            case "get":
                if (args.length != 3) {
                    sender.sendMessage(new TextComponentString("§c用法：/qh money get <player>"));
                    return;
                }
                break;
            case "set":
                if (args.length != 4) {
                    sender.sendMessage(new TextComponentString("§c用法：/qh money set <player> <amount>"));
                    return;
                }
                try {
                    parsedAmount = Long.parseLong(args[3]);
                } catch (NumberFormatException invalid) {
                    sender.sendMessage(new TextComponentString("§c金额必须是有效整数"));
                    return;
                }
                if (parsedAmount < 0L) {
                    sender.sendMessage(new TextComponentString("§c金额不能为负数"));
                    return;
                }
                break;
            case "add":
                if (args.length != 4) {
                    sender.sendMessage(new TextComponentString("§c用法：/qh money add <player> <amount>"));
                    return;
                }
                try {
                    parsedAmount = Long.parseLong(args[3]);
                } catch (NumberFormatException invalid) {
                    sender.sendMessage(new TextComponentString("§c金额必须是有效整数"));
                    return;
                }
                if (parsedAmount <= 0L) {
                    sender.sendMessage(new TextComponentString("§c增加金额必须大于 0"));
                    return;
                }
                break;
            default:
                sender.sendMessage(new TextComponentString("§c用法：/qh money <get|set|add> <player> [amount]"));
                return;
        }

        if (server == null) {
            sender.sendMessage(new TextComponentString("§c服务端尚未就绪"));
            return;
        }
        World world = server.getWorld(0);
        TargetAccount target = resolveTarget(server, world, args[2]);
        if (target == null) {
            sender.sendMessage(new TextComponentString("§c找不到玩家：" + args[2]));
            return;
        }

        OptionalLong oldBalanceOpt = EconomyBridge.tryGet(world, target.uuid);
        if (!oldBalanceOpt.isPresent()) {
            sender.sendMessage(new TextComponentString("§c当前货币系统不可用"));
            return;
        }
        long oldBalance = oldBalanceOpt.getAsLong();

        if ("get".equals(op)) {
            sender.sendMessage(new TextComponentString(String.format(
                    "§a[QuantumHue] %1$s 的余额：§e%2$s §a货币", target.name, oldBalance)));
            return;
        }
        if ("set".equals(op)) {
            if (!EconomyBridge.set(world, target.uuid, parsedAmount)) {
                sender.sendMessage(new TextComponentString("§c设置余额失败，货币系统不可用"));
                return;
            }
            syncOnlineBalance(target.online, parsedAmount);
            BigInteger delta = BigInteger.valueOf(parsedAmount).subtract(BigInteger.valueOf(oldBalance));
            QuantumHue.LOGGER.info("[WalletAudit] actor={} op=set target={}({}) old={} delta={} new={}",
                    sender.getName(), target.name, target.uuid, oldBalance, delta, parsedAmount);
            sender.sendMessage(new TextComponentString(String.format(
                    "§a[QuantumHue] 已将 %1$s 的余额设为 §e%2$s §a货币", target.name, parsedAmount)));
            return;
        }
        if (!EconomyBridge.deposit(world, target.uuid, parsedAmount)) {
            sender.sendMessage(new TextComponentString("§c增加余额失败，余额溢出或货币系统不可用"));
            return;
        }
        OptionalLong updatedOpt = EconomyBridge.tryGet(world, target.uuid);
        if (!updatedOpt.isPresent()) {
            sender.sendMessage(new TextComponentString("§c读取更新后余额失败"));
            return;
        }
        long updated = updatedOpt.getAsLong();
        syncOnlineBalance(target.online, updated);
        QuantumHue.LOGGER.info("[WalletAudit] actor={} op=add target={}({}) old={} delta={} new={}",
                sender.getName(), target.name, target.uuid, oldBalance, parsedAmount, updated);
        sender.sendMessage(new TextComponentString(String.format(
                "§a[QuantumHue] 已为 %1$s 增加 §e%2$s §a货币，当前余额：§e%3$s",
                target.name, parsedAmount, updated)));
    }

    static TargetAccount resolveTarget(MinecraftServer server, World world, String input) {
        if (server == null) {
            return null;
        }
        PlayerList playerList = server.getPlayerList();
        PlayerProfileCache cache = server.getPlayerProfileCache();
        return resolveTarget(new TargetResolver() {
            @Override
            public EntityPlayerMP findOnlineByUuid(UUID uuid) {
                return playerList == null ? null : playerList.getPlayerByUUID(uuid);
            }

            @Override
            public EntityPlayerMP findOnlineByName(String name) {
                return playerList == null ? null : playerList.getPlayerByUsername(name);
            }

            @Override
            public GameProfile findCachedProfileByUuid(UUID uuid) {
                return cache == null ? null : cache.getProfileByUUID(uuid);
            }

            @Override
            public String[] getCachedUsernames() {
                return cache == null ? null : cache.getUsernames();
            }

            @Override
            public GameProfile findCachedProfileByName(String exactName) {
                return cache == null ? null : cache.getGameProfileForUsername(exactName);
            }

            @Override
            public boolean hasWalletAccount(UUID uuid) {
                return EconomyBridge.hasAccount(world, uuid);
            }
        }, input);
    }

    static TargetAccount resolveTarget(TargetResolver resolver, String input) {
        if (resolver == null || input == null || input.isEmpty()) {
            return null;
        }
        UUID canonicalUuid = parseCanonicalUuid(input);
        if (canonicalUuid != null) {
            EntityPlayerMP online = resolver.findOnlineByUuid(canonicalUuid);
            if (online != null) {
                return new TargetAccount(online.getUniqueID(), online.getName(), online);
            }
            GameProfile profile = resolver.findCachedProfileByUuid(canonicalUuid);
            if (profile != null && profile.getId() != null) {
                String name = profile.getName() != null ? profile.getName() : canonicalUuid.toString();
                return new TargetAccount(canonicalUuid, name, null);
            }
            if (resolver.hasWalletAccount(canonicalUuid)) {
                return new TargetAccount(canonicalUuid, canonicalUuid.toString(), null);
            }
            return null;
        }

        EntityPlayerMP online = resolver.findOnlineByName(input);
        if (online != null) {
            return new TargetAccount(online.getUniqueID(), online.getName(), online);
        }
        String[] cachedUsernames = resolver.getCachedUsernames();
        if (cachedUsernames != null) {
            for (String cachedName : cachedUsernames) {
                if (cachedName != null && cachedName.equalsIgnoreCase(input)) {
                    GameProfile profile = resolver.findCachedProfileByName(cachedName);
                    if (profile != null && profile.getId() != null) {
                        EntityPlayerMP matched = resolver.findOnlineByUuid(profile.getId());
                        String name = profile.getName() != null ? profile.getName() : cachedName;
                        return new TargetAccount(profile.getId(), name, matched);
                    }
                    break;
                }
            }
        }
        return null;
    }

    static UUID parseCanonicalUuid(String input) {
        if (input == null || input.length() != 36) {
            return null;
        }
        try {
            UUID parsed = UUID.fromString(input);
            return parsed.toString().equalsIgnoreCase(input) ? parsed : null;
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static void syncOnlineBalance(EntityPlayerMP online, long balance) {
        if (online != null) {
            PacketHandler.sendTo(MessageShopView.money(balance), online);
        }
    }

    private void open(ICommandSender sender, boolean shop) {
        if (!(sender instanceof EntityPlayerMP)) {
            sender.sendMessage(new TextComponentString("§c该命令仅限玩家使用"));
            return;
        }
        PacketHandler.sendTo(shop ? OpenPagePacket.shop() : OpenPagePacket.news(), (EntityPlayerMP) sender);
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender,
                                          String[] args, BlockPos pos) {
        if (args.length == 1) {
            if (canUseMoneyAdmin(sender, getName())) {
                return getListOfStringsMatchingLastWord(args, "reload", "refresh", "shop", "news", "balance", "money");
            }
            return getListOfStringsMatchingLastWord(args, "reload", "refresh", "shop", "news", "balance");
        }
        if (args.length == 2 && "money".equalsIgnoreCase(args[0]) && canUseMoneyAdmin(sender, getName())) {
            return getListOfStringsMatchingLastWord(args, "get", "set", "add");
        }
        if (args.length == 3 && "money".equalsIgnoreCase(args[0])
                && canUseMoneyAdmin(sender, getName()) && server != null) {
            return getListOfStringsMatchingLastWord(args, server.getOnlinePlayerNames());
        }
        return new ArrayList<>();
    }

    interface TargetResolver {
        EntityPlayerMP findOnlineByUuid(UUID uuid);

        EntityPlayerMP findOnlineByName(String name);

        GameProfile findCachedProfileByUuid(UUID uuid);

        String[] getCachedUsernames();

        GameProfile findCachedProfileByName(String exactName);

        boolean hasWalletAccount(UUID uuid);
    }

    static final class TargetAccount {
        final UUID uuid;
        final String name;
        final EntityPlayerMP online;

        TargetAccount(UUID uuid, String name, EntityPlayerMP online) {
            this.uuid = uuid;
            this.name = name;
            this.online = online;
        }
    }
}
