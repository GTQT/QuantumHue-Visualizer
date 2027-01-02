package meowmel.quantumhue.chat;

import net.minecraft.util.ChatAllowedCharacters;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatTextSanitizerTest {

    @Test
    void stripsFormattingCodesFromItemDisplayNames() {
        String shared = "MeowmelMuku 分享了物品 §6量子合金锭 §lMK-II";
        String safe = ChatTextSanitizer.forVanillaChat(shared);

        assertEquals("MeowmelMuku 分享了物品 量子合金锭 MK-II", safe);
        assertFalse(safe.contains("§"));
    }

    @Test
    void removesControlCharactersAndNormalizesWhitespace() {
        String safe = ChatTextSanitizer.forVanillaChat("  分享\t物品\n名称\r\n ");

        assertEquals("分享 物品 名称", safe);
        for (int i = 0; i < safe.length(); i++) {
            assertTrue(ChatAllowedCharacters.isAllowedCharacter(safe.charAt(i)),
                    "character at " + i + " should be allowed by the server: " + (int) safe.charAt(i));
        }
    }

    @Test
    void dropsLoneSectionSignAndNul() {
        String safe = ChatTextSanitizer.forVanillaChat("物品§名称\u0000测试§");

        assertEquals("物品名称测试", safe);
    }

    @Test
    void preservesChineseAndEmojiThatTheServerAccepts() {
        String safe = ChatTextSanitizer.forVanillaChat("分享了物品 铁锭 😀");

        assertEquals("分享了物品 铁锭 😀", safe);
    }

    @Test
    void truncatesToVanillaLimit() {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < 400; i++) builder.append('a');

        String safe = ChatTextSanitizer.forVanillaChat(builder.toString());

        assertEquals(ChatTextSanitizer.VANILLA_CHAT_MAX_LENGTH, safe.length());
    }

    @Test
    void neverSplitsASurrogatePairWhenTruncating() {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < 255; i++) builder.append('a');
        builder.append("😀");

        String safe = ChatTextSanitizer.forVanillaChat(builder.toString(), 256);

        assertEquals(255, safe.length());
        assertFalse(Character.isHighSurrogate(safe.charAt(safe.length() - 1)));
        assertTrue(allCharactersAllowed(safe));
    }

    @Test
    void truncatesLongEmojiRunsOnPairBoundary() {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < 200; i++) builder.append("😀");

        String safe = ChatTextSanitizer.forVanillaChat(builder.toString());

        assertEquals(256, safe.length());
        assertFalse(Character.isHighSurrogate(safe.charAt(safe.length() - 1)));
        assertTrue(allCharactersAllowed(safe));
    }

    @Test
    void handlesNullAndEmpty() {
        assertEquals("", ChatTextSanitizer.forVanillaChat(null));
        assertEquals("", ChatTextSanitizer.forVanillaChat(""));
    }

    private static boolean allCharactersAllowed(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (!ChatAllowedCharacters.isAllowedCharacter(text.charAt(i))) return false;
        }
        return true;
    }
}
