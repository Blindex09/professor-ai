package br.com.professorai;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Divide a resposta do professor em frases para a voz comecar logo pela primeira
 * enquanto as demais ainda estao sendo sintetizadas (padrao dos assistentes de voz:
 * sintetizar frase a frase em vez de esperar o texto inteiro).
 */
final class SpeechChunker {
    static final int MIN_FIRST_CHARS = 28;
    static final int MAX_CHUNK_CHARS = 240;
    static final int MAX_CHUNKS = 4;

    private static final String[] ABBREVIATIONS = {
        "sr", "sra", "srta", "dr", "dra", "prof", "profa", "etc", "ex", "obs", "fig", "cap", "pag", "pág", "av", "no", "nº"
    };

    private SpeechChunker() {}

    static List<String> split(String text) {
        List<String> sentences = sentences(text);
        List<String> chunks = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String sentence : sentences) {
            if (current.length() == 0) {
                current.append(sentence);
            } else if (chunks.isEmpty() && current.length() < MIN_FIRST_CHARS) {
                current.append(' ').append(sentence);
            } else if (current.length() + 1 + sentence.length() <= MAX_CHUNK_CHARS && !chunks.isEmpty()) {
                current.append(' ').append(sentence);
            } else {
                chunks.add(current.toString());
                current.setLength(0);
                current.append(sentence);
            }
            if (chunks.isEmpty() && current.length() >= MIN_FIRST_CHARS) {
                chunks.add(current.toString());
                current.setLength(0);
            }
        }
        if (current.length() > 0) chunks.add(current.toString());
        // Limita a quantidade de pedidos: junta o excedente no ultimo trecho.
        while (chunks.size() > MAX_CHUNKS) {
            int last = chunks.size() - 1;
            chunks.set(last - 1, chunks.get(last - 1) + " " + chunks.get(last));
            chunks.remove(last);
        }
        return chunks;
    }

    static List<String> sentences(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        String clean = text.replaceAll("\\s+", " ").trim();
        int start = 0;
        for (int i = 0; i < clean.length(); i++) {
            char c = clean.charAt(i);
            if (c != '.' && c != '!' && c != '?' && c != ';' && c != '…') continue;
            if (c == '.' && isNotSentenceEnd(clean, i)) continue;
            int end = i + 1;
            while (end < clean.length() && (clean.charAt(end) == '.' || clean.charAt(end) == '!'
                    || clean.charAt(end) == '?' || clean.charAt(end) == '"' || clean.charAt(end) == ')')) {
                end++;
            }
            if (end < clean.length() && clean.charAt(end) != ' ') continue;
            String piece = clean.substring(start, end).trim();
            if (!piece.isEmpty()) out.add(piece);
            start = end;
            i = end - 1;
        }
        if (start < clean.length()) {
            String rest = clean.substring(start).trim();
            if (!rest.isEmpty()) out.add(rest);
        }
        return out;
    }

    private static boolean isNotSentenceEnd(String s, int dot) {
        // decimal: 3.5 ou 3,5 seguido de digito
        if (dot > 0 && dot + 1 < s.length()
                && Character.isDigit(s.charAt(dot - 1)) && Character.isDigit(s.charAt(dot + 1))) {
            return true;
        }
        int ws = dot - 1;
        while (ws >= 0 && Character.isLetter(s.charAt(ws))) ws--;
        String word = s.substring(ws + 1, dot).toLowerCase(Locale.ROOT);
        for (String abbr : ABBREVIATIONS) {
            if (word.equals(abbr)) return true;
        }
        // inicial isolada (ex.: "J. K.")
        return word.length() == 1 && Character.isUpperCase(s.charAt(ws + 1));
    }
}
