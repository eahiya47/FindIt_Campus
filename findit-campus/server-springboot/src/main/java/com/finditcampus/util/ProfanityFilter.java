package com.finditcampus.util;

import java.util.regex.Pattern;

public final class ProfanityFilter {

    private static final Pattern PATTERN = Pattern.compile(
        "\\b(fuck|shit|bitch|asshole|bastard|cunt|dumbass|motherfucker)\\b",
        Pattern.CASE_INSENSITIVE
    );

    private ProfanityFilter() {}

    public static boolean containsProfanity(String text) {
        return text != null && PATTERN.matcher(text).find();
    }
}
