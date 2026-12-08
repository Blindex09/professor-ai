package br.com.professorai;

import org.junit.Test;

import java.util.regex.Pattern;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class TutorClientTest {
    private static final Pattern FORBIDDEN_MARKDOWN = Pattern.compile("[*_#`~|^\\\\<>\\[\\]{}$]");

    @Test
    public void normalizeUrlHandlesValidAndInvalidAddresses() {
        assertEquals("http://127.0.0.1:8787", TutorClient.normalizeUrl("  127.0.0.1:8787/  "));
        assertEquals("http://192.168.0.15:8787", TutorClient.normalizeUrl("http://192.168.0.15:8787///"));
        assertEquals("https://tutor.escola.gov.br", TutorClient.normalizeUrl("https://tutor.escola.gov.br/"));

        assertNull(TutorClient.normalizeUrl(null));
        assertNull(TutorClient.normalizeUrl(""));
        assertNull(TutorClient.normalizeUrl("   "));
        assertNull(TutorClient.normalizeUrl("ftp://192.168.0.10:8787"));
        assertNull(TutorClient.normalizeUrl("http://"));
    }

    @Test
    public void sanitizePlainTextRemovesMarkdownAndSpecialSymbols() {
        String sample = "## Título em **negrito** e __sublinhado__\n"
            + "> Citação com *itálico*, ~~riscado~~ e `código`\n"
            + "- Item 1 com [IBGE](https://ibge.gov.br) [1, 2]\n"
            + "| Coluna A | Coluna B |\n"
            + "| :--- | :---: |\n"
            + "| **Dado** | Valor |\n"
            + "---\n"
            + "```java\nint x = 1;\n```\n"
            + "Sobra **perdida {chaves} [colchetes] <tag> $ \\ | ^ ~ # _ *";

        String cleaned = TutorClient.sanitizePlainText(sample);

        assertFalse("Nao deve restar nenhum caractere especial de Markdown: " + cleaned,
            FORBIDDEN_MARKDOWN.matcher(cleaned).find());
        assertFalse(cleaned.contains("**"));
        assertFalse(cleaned.contains("https://ibge.gov.br"));
        assertTrue(cleaned.contains("Título em negrito e sublinhado"));
        assertTrue(cleaned.contains("Item 1 com IBGE"));

        String withMeta = "Ótima resposta!\n[[PROFESSOR_META:{\"phase\":\"exercicio\",\"nextAction\":\"propor_exercicio\"}]]";
        String cleanedMeta = TutorClient.sanitizePlainText(withMeta);
        assertEquals("Ótima resposta!", cleanedMeta);
    }

    @Test
    public void parseAuthStatusJsonHandlesAuthenticatedUnauthenticatedAndInvalid() {
        TutorClient.AuthStatus signedIn = TutorClient.parseAuthStatusJson(
            "{\"ok\":true,\"cliReady\":true,\"authenticated\":true,\"accountEmail\":\"aluna@gmail.com\",\"message\":\"Conta Google conectada.\"}"
        );
        assertTrue(signedIn.reachable);
        assertTrue(signedIn.cliReady);
        assertTrue(signedIn.authenticated);
        assertEquals("aluna@gmail.com", signedIn.accountEmail);
        assertEquals("Conta Google conectada.", signedIn.message);

        TutorClient.AuthStatus signedOut = TutorClient.parseAuthStatusJson(
            "{\"ok\":true,\"cliReady\":true,\"authenticated\":false,\"accountEmail\":null,\"message\":\"Entre com sua conta Google.\"}"
        );
        assertTrue(signedOut.reachable);
        assertTrue(signedOut.cliReady);
        assertFalse(signedOut.authenticated);
        assertEquals("", signedOut.accountEmail);

        TutorClient.AuthStatus invalid = TutorClient.parseAuthStatusJson("{not-json");
        assertTrue(invalid.reachable);
        assertFalse(invalid.authenticated);
    }

    @Test
    public void apostilaAndKnowledgeParsersHandleValidPayloadsAndBase64() {
        String stateJson = "{"
            + "\"ok\":true,"
            + "\"academicYear\":2026,"
            + "\"knowledgeFreshness\":{\"status\":\"fresh\",\"updatedAt\":\"2026-12-08T01:00:00Z\"},"
            + "\"studentApostilas\":[{\"id\":\"ap123\",\"title\":\"Anglo Cap 1\",\"source\":\"Escola\",\"fileName\":\"anglo.png\",\"pagesTotal\":1,\"pagesExtracted\":1,\"ocrUsed\":true,\"academicYear\":2026,\"scope\":\"student\",\"updatedAt\":\"2026-12-08T01:00:00Z\"}],"
            + "\"officialApostilas\":[]"
            + "}";
        TutorClient.KnowledgeStateResult state = TutorClient.parseKnowledgeStateJson(stateJson);
        assertTrue(state.ok);
        assertEquals("fresh", state.knowledgeStatus);
        assertEquals(2026, state.academicYear);
        assertEquals(1, state.studentApostilas.size());
        assertTrue(state.studentApostilas.get(0).ocrUsed);
        assertEquals("Anglo Cap 1", state.studentApostilas.get(0).title);

        TutorClient.UploadApostilaResult up = TutorClient.parseUploadApostilaJson(
            "{\"ok\":true,\"aiFallbackUsed\":false,\"message\":\"Apostila salva!\",\"entry\":{\"id\":\"ap123\",\"title\":\"Anglo Cap 1\",\"ocrUsed\":true}}"
        );
        assertTrue(up.ok);
        assertEquals("ap123", up.entry.id);
        assertTrue(up.entry.ocrUsed);

        TutorClient.RefreshKnowledgeResult ref = TutorClient.parseRefreshKnowledgeJson(
            "{\"ok\":true,\"refreshed\":true,\"freshness\":{\"status\":\"fresh\",\"updatedAt\":\"2026-12-08T01:10:00Z\"},\"message\":\"Atualizado!\"}"
        );
        assertTrue(ref.ok);
        assertTrue(ref.refreshed);
        assertEquals("fresh", ref.knowledgeStatus);

        assertEquals("T2zDoQ==", TutorClient.encodeBase64("Olá".getBytes(java.nio.charset.StandardCharsets.UTF_8)));

        String longSpeech = "Primeiro passo completo da explicação. Segundo passo detalhado sobre cinemática escalar. Terceiro passo final.";
        assertEquals(longSpeech, TutorClient.trimSpeechAtSentenceBoundary(longSpeech, 6000));
        assertEquals(
            "Primeiro passo completo da explicação. Segundo passo detalhado sobre cinemática escalar.",
            TutorClient.trimSpeechAtSentenceBoundary(longSpeech, 96)
        );
    }
}
