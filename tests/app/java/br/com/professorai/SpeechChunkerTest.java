package br.com.professorai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

public class SpeechChunkerTest {
    @Test
    public void firstChunkIsFirstSentenceWhenLongEnough() {
        List<String> c = SpeechChunker.split(
            "Oi, aqui é o professor Eduardo! A velocidade média é a variação da posição dividida pelo tempo. Quer tentar um exemplo?");
        assertEquals("Oi, aqui é o professor Eduardo!", c.get(0));
        assertTrue(c.size() >= 2);
    }

    @Test
    public void shortFirstSentenceIsMergedWithNext() {
        List<String> c = SpeechChunker.split("Certo. A velocidade média é a distância dividida pelo tempo gasto. Entendeu?");
        assertTrue(c.get(0).startsWith("Certo. A velocidade"));
    }

    @Test
    public void decimalsAndAbbreviationsDoNotSplit() {
        List<String> s = SpeechChunker.sentences("O valor é 3.5 metros. O prof. Eduardo explicou.");
        assertEquals(2, s.size());
        assertEquals("O valor é 3.5 metros.", s.get(0));
    }

    @Test
    public void singleSentenceStaysOneChunkAndNeverExceedsLimit() {
        assertEquals(1, SpeechChunker.split("Velocidade média é deslocamento dividido pelo tempo").size());
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 12; i++) sb.append("Esta é a frase número ").append(i).append(" da explicação longa. ");
        assertTrue(SpeechChunker.split(sb.toString()).size() <= SpeechChunker.MAX_CHUNKS);
    }

    @Test
    public void emptyTextGivesNoChunks() {
        assertEquals(0, SpeechChunker.split("   ").size());
    }
}
