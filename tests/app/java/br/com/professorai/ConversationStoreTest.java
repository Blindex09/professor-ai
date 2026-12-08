package br.com.professorai;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ConversationStoreTest {
    private static ConversationStore.Conversation conv(String id, int grade, String text, long t) {
        List<TutorClient.Turn> turns = new ArrayList<>();
        turns.add(new TutorClient.Turn("user", text, "Você"));
        turns.add(new TutorClient.Turn("assistant", "Resposta", "Professor Carlos"));
        return new ConversationStore.Conversation(id, grade, 1, "Matemática", "Professor Carlos",
            ConversationStore.titleFrom(turns, "", "Matemática"), "", t, turns);
    }

    @Test
    public void upsertMovesToFrontRemovesAndRoundTripsJson() {
        List<ConversationStore.Conversation> list = new ArrayList<>();
        list = ConversationStore.upsert(list, conv("a", 2, "Fração", 1L));
        list = ConversationStore.upsert(list, conv("b", 2, "Equação", 2L));
        list = ConversationStore.upsert(list, conv("a", 2, "Fração de novo", 3L));
        assertEquals(2, list.size());
        assertEquals("a", list.get(0).id);

        List<ConversationStore.Conversation> back = ConversationStore.fromJson(ConversationStore.toJson(list));
        assertEquals(2, back.size());
        assertEquals("Fração de novo", back.get(0).title);
        assertEquals(2, back.get(0).turns.size());
        assertEquals("Professor Carlos", back.get(0).turns.get(1).speaker);

        assertEquals(1, ConversationStore.remove(back, "a").size());
        assertEquals(0, ConversationStore.remove(new ArrayList<ConversationStore.Conversation>(), "a").size());
    }

    @Test
    public void filtersByGradeCapsListAndDescribesCleanly() {
        List<ConversationStore.Conversation> list = new ArrayList<>();
        for (int i = 0; i < 45; i++) {
            list = ConversationStore.upsert(list, conv("id" + i, i % 2, "Pergunta " + i, i));
        }
        assertEquals(ConversationStore.MAX_CONVERSATIONS, list.size());
        for (ConversationStore.Conversation c : ConversationStore.forGrade(list, 1)) {
            assertEquals(1, c.gradeIndex);
        }
        String d = ConversationStore.describe(list.get(0));
        assertTrue(d.contains("Matemática com Professor Carlos"));
        assertTrue(d.contains("2 mensagens"));
        assertTrue(ConversationStore.fromJson("lixo").isEmpty());
    }
}
