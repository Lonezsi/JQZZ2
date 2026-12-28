package com.lonezsi.jqzz.util;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** The one check for a person's name: trimmed, not blank, at most {@link #MAX} characters. */
public final class Names {

    public static final int MAX = 40;

    private Names() {}

    public static String cleanName(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A name can't be empty");
        }
        String name = raw.trim();
        if (name.length() > MAX) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A name can be at most " + MAX + " characters");
        }
        return name;
    }

    /** The longest quiz name its column holds. */
    public static final int QUIZ_MAX = 255;

    /** A quiz name must fit its column; a missing or blank one is left as it was. */
    public static void checkQuizName(String name) {
        if (name != null && name.length() > QUIZ_MAX) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A quiz name is up to " + QUIZ_MAX + " letters");
        }
    }

    /** Question and answer fields and step notes must fit their columns (Question.java, Answer.java, Action.java); a missing one is fine. */
    public static void checkQuizContent(com.lonezsi.jqzz.model.Quiz quiz) {
        if (quiz == null || quiz.getActions() == null) return;
        // questions arrive inline as actions[].question (Quiz.questions is not read from JSON)
        int qn = 0;
        for (com.lonezsi.jqzz.model.Action action : quiz.getActions()) {
            qn++;
            if (action != null) fits(action.getPreview(), 2000, "Step " + qn + "'s text");
            com.lonezsi.jqzz.model.Question q = action == null ? null : action.getQuestion();
            if (q == null) continue;
            String where = "Step " + qn + "'s question ";
            fits(q.getText(), 2000, where + "text");
            fits(q.getElaborationText(), 4000, where + "explanation");
            fits(q.getOptions(), 500, where + "options");
            fits(q.getMode(), 40, where + "mode");
            fits(q.getImageUrl(), 255, where + "picture link");
            fits(q.getElaborationImageUrl(), 255, where + "explanation picture link");
            if (q.getAnswers() == null) continue;
            int an = 0;
            for (com.lonezsi.jqzz.model.Answer a : q.getAnswers()) {
                an++;
                if (a == null) continue;
                String aw = "Step " + qn + ", answer " + an + ": ";
                fits(a.getText(), 1000, aw + "text");
                fits(a.getMatch(), 1000, aw + "pair");
                fits(a.getImageUrl(), 255, aw + "picture link");
            }
        }
    }

    private static void fits(String value, int max, String what) {
        if (value != null && value.length() > max) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, what + " is up to " + max + " letters");
        }
    }
}
