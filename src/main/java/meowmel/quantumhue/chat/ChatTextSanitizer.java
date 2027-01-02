package meowmel.quantumhue.chat;

import net.minecraft.util.ChatAllowedCharacters;
import net.minecraft.util.text.TextFormatting;
import org.apache.commons.lang3.StringUtils;

/**
 * 发往原版聊天（{@code CPacketChatMessage}）前的文本清理。
 *
 * <p>1.12.2 服务端在 {@code NetHandlerPlayServer#processChatMessage} 里逐字符检查
 * {@link ChatAllowedCharacters#isAllowedCharacter(char)}，只要出现 {@code §} 或控制字符
 * （物品展示名里的颜色/格式码、换行等）就会直接断开连接。单人游戏里这个断开发生在
 * 处理本地聊天包的过程中，客户端会卡死。所有走原版聊天发送的文本都必须先经过这里。
 */
public final class ChatTextSanitizer {

    /** 1.12.2 {@code CPacketChatMessage} 的读取上限。 */
    public static final int VANILLA_CHAT_MAX_LENGTH = 256;

    private ChatTextSanitizer() {}

    /**
     * 清理成可以安全交给 {@code EntityPlayerSP#sendChatMessage(String)} 的文本：
     * 去掉 § 格式码、折叠空白、移除服务端不接受的控制字符，并截断到 256 字符。
     */
    public static String forVanillaChat(String text) {
        return forVanillaChat(text, VANILLA_CHAT_MAX_LENGTH);
    }

    static String forVanillaChat(String text, int maxLength) {
        if (text == null || text.isEmpty() || maxLength <= 0) return "";

        // § 后跟合法码时连同码一起移除；孤立的 § 由下面的字符过滤兜底
        String plain = TextFormatting.getTextWithoutFormattingCodes(text);
        plain = StringUtils.normalizeSpace(plain);
        String allowed = ChatAllowedCharacters.filterAllowedCharacters(plain);
        allowed = allowed.trim();
        if (allowed.length() <= maxLength) return allowed;

        int end = maxLength;
        // 不要把代理对从中间截断
        if (Character.isHighSurrogate(allowed.charAt(end - 1))) end--;
        return allowed.substring(0, end).trim();
    }
}
