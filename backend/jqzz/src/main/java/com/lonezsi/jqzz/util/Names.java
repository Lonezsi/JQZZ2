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
}
