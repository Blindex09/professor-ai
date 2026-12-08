package br.com.professorai;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Pure-Java store of saved classroom conversations (one entry per lesson/teacher chat). */
final class ConversationStore {
    static final int MAX_CONVERSATIONS = 40;
    static final int MAX_TURNS_PER_CONVERSATION = 60;

    static final class Conversation {
        final String id;
        final int gradeIndex;
        final int subjectIndex;
        final String subjectName;
        final String teacherName;
        final String title;
        final String lessonTopic;
        final long updatedAtMs;
        final List<TutorClient.Turn> turns;

        Conversation(String id, int gradeIndex, int subjectIndex, String subjectName,
                String teacherName, String title, String lessonTopic, long updatedAtMs,
                List<TutorClient.Turn> turns) {
            this.id = id == null ? "" : id;
            this.gradeIndex = gradeIndex;
            this.subjectIndex = subjectIndex;
            this.subjectName = subjectName == null ? "" : subjectName;
            this.teacherName = teacherName == null ? "" : teacherName;
            this.title = title == null ? "" : title;
            this.lessonTopic = lessonTopic == null ? "" : lessonTopic;
            this.updatedAtMs = updatedAtMs;
            this.turns = turns == null ? new ArrayList<TutorClient.Turn>() : turns;
        }
    }

    private ConversationStore() {}

    static String newId(long nowMs) {
        return "c" + nowMs;
    }

    static String titleFrom(List<TutorClient.Turn> turns, String lessonTopic, String subjectName) {
        if (lessonTopic != null && !lessonTopic.trim().isEmpty()) {
            return shorten(lessonTopic.trim(), 70);
        }
        if (turns != null) {
            for (TutorClient.Turn turn : turns) {
                if ("user".equals(turn.role) && turn.text != null && !turn.text.trim().isEmpty()) {
                    return shorten(turn.text.trim(), 70);
                }
            }
        }
        return subjectName == null || subjectName.isEmpty() ? "Conversa" : "Conversa de " + subjectName;
    }

    static List<Conversation> upsert(List<Conversation> current, Conversation updated) {
        List<Conversation> out = new ArrayList<>();
        out.add(updated);
        if (current != null) {
            for (Conversation c : current) {
                if (!c.id.equals(updated.id)) out.add(c);
            }
        }
        while (out.size() > MAX_CONVERSATIONS) {
            out.remove(out.size() - 1);
        }
        return out;
    }

    static List<Conversation> remove(List<Conversation> current, String id) {
        List<Conversation> out = new ArrayList<>();
        if (current != null) {
            for (Conversation c : current) {
                if (!c.id.equals(id)) out.add(c);
            }
        }
        return out;
    }

    static List<Conversation> forGrade(List<Conversation> all, int gradeIndex) {
        List<Conversation> out = new ArrayList<>();
        if (all != null) {
            for (Conversation c : all) {
                if (c.gradeIndex == gradeIndex) out.add(c);
            }
        }
        return out;
    }

    static String describe(Conversation c) {
        int messages = c.turns.size();
        String who = c.teacherName.isEmpty() ? c.subjectName : c.subjectName + " com " + c.teacherName;
        return who + ", " + messages + (messages == 1 ? " mensagem" : " mensagens");
    }

    static String toJson(List<Conversation> items) {
        JSONArray array = new JSONArray();
        if (items != null) {
            for (Conversation c : items) {
                try {
                    JSONObject obj = new JSONObject();
                    obj.put("id", c.id);
                    obj.put("grade", c.gradeIndex);
                    obj.put("subject", c.subjectIndex);
                    obj.put("subjectName", c.subjectName);
                    obj.put("teacherName", c.teacherName);
                    obj.put("title", c.title);
                    obj.put("topic", c.lessonTopic);
                    obj.put("updatedAt", c.updatedAtMs);
                    JSONArray turns = new JSONArray();
                    int start = Math.max(0, c.turns.size() - MAX_TURNS_PER_CONVERSATION);
                    for (int i = start; i < c.turns.size(); i++) {
                        TutorClient.Turn t = c.turns.get(i);
                        JSONObject to = new JSONObject();
                        to.put("role", t.role);
                        to.put("text", t.text);
                        if (!t.speaker.isEmpty()) to.put("speaker", t.speaker);
                        turns.put(to);
                    }
                    obj.put("turns", turns);
                    array.put(obj);
                } catch (JSONException ignored) {}
            }
        }
        return array.toString();
    }

    static List<Conversation> fromJson(String raw) {
        List<Conversation> out = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) return out;
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj == null) continue;
                String id = obj.optString("id", "");
                if (id.isEmpty()) continue;
                List<TutorClient.Turn> turns = new ArrayList<>();
                JSONArray ta = obj.optJSONArray("turns");
                if (ta != null) {
                    for (int j = 0; j < ta.length(); j++) {
                        JSONObject to = ta.optJSONObject(j);
                        if (to == null) continue;
                        String text = to.optString("text", "");
                        if (text.trim().isEmpty()) continue;
                        turns.add(new TutorClient.Turn(
                            to.optString("role", "user"), text, to.optString("speaker", "")));
                    }
                }
                out.add(new Conversation(id, obj.optInt("grade", -1), obj.optInt("subject", -1),
                    obj.optString("subjectName", ""), obj.optString("teacherName", ""),
                    obj.optString("title", ""), obj.optString("topic", ""),
                    obj.optLong("updatedAt", 0L), turns));
            }
        } catch (JSONException ignored) {}
        while (out.size() > MAX_CONVERSATIONS) {
            out.remove(out.size() - 1);
        }
        return out;
    }

    private static String shorten(String text, int max) {
        String clean = text.replaceAll("\\s+", " ").trim();
        if (clean.length() <= max) return clean;
        int cut = clean.lastIndexOf(' ', max);
        if (cut < max / 2) cut = max;
        return clean.substring(0, cut).trim() + "...";
    }
}
