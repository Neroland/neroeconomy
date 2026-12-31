package za.co.neroland.neroeconomy.company;

import java.util.List;
import java.util.Locale;

/**
 * The one filter for company names. A name is free text by a player that everybody sees, so it is short,
 * plain, checked against the server's blocked words and never written to a log, a report or a push message.
 */
public final class CompanyNames {
    public static final int MIN = 3;
    public static final int MAX = 24;

    private CompanyNames() { }

    /** The name as it is stored: trimmed, single spaces. Null when it may not be used. */
    public static String clean(String raw, List<String> blocked) {
        if (raw == null || raw.length() > MAX * 4) return null;
        String name = raw.trim().replaceAll("\\s+", " ");
        if (name.length() < MIN || name.length() > MAX) return null;
        boolean letter = false;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isLetter(c)) letter = true;
            else if (!Character.isDigit(c) && " &'.-".indexOf(c) < 0) return null;
        }
        if (!letter) return null;
        String plain = key(name).replaceAll("[^\\p{L}\\p{N}]", "");
        for (String word : blocked) {
            String bad = word == null ? "" : key(word).replaceAll("[^\\p{L}\\p{N}]", "");
            if (!bad.isEmpty() && plain.contains(bad)) return null;
        }
        return name;
    }

    /** What two names are compared by. */
    public static String key(String name) { return name.trim().toLowerCase(Locale.ROOT); }
}
