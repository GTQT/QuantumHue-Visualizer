package meowmel.quantumhue.lottery;

import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;

/**
 * 抽奖的服务端事件：玩家登出时清掉按 UUID 记录的抽奖冷却。
 *
 * <p>冷却只有 350ms，但 {@link LotteryService} 的表不会自己过期；不在这里清理，
 * 长开服的玩家 UUID 会一直累积。
 */
public class LotteryEvents {

    @SubscribeEvent
    public void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LotteryService.forget(event.player.getUniqueID());
    }
}
