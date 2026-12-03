package com.translaator.app;
import java.util.regex.Pattern;
import java.util.Locale;

final class Slang {
    private static final String[][] PHRASES = {
        {"makan where", "where to eat"}, {"belum sampai", "not arrived yet"},
        {"tak boleh", "cannot"}, {"tak payah", "no need"}, {"dah sampai", "have arrived"},
        {"jap lagi", "in a moment"}, {"can or not", "is it possible"},
        {"bo jio", "did not invite me"}, {"bojio", "did not invite me"},
        {"tapau", "pack takeaway food"}, {"dabao", "pack takeaway food"}, {"bungkus", "pack takeaway food"},
        {"makan", "eat"}, {"minum", "drink"}, {"cincai", "carelessly"}, {"sien", "boring"},
        {"paiseh", "sorry"}, {"alamak", "oh no"}, {"jap", "a moment"},
        {"syok", "enjoyable"}, {"shiok", "enjoyable"}, {"walao", "oh my goodness"},
        {"pls", "please"}, {"thx", "thanks"}, {"tq", "thank you"}, {"tdy", "today"},
        {"tmr", "tomorrow"}, {"u", "you"}, {"r", "are"}
    };
    private static String word(String s) { return "(?iu)(?<![\\p{L}\\p{N}])"+Pattern.quote(s)+"(?![\\p{L}\\p{N}])"; }
    static String normalize(String input) {
        String s = input;
        for (String[] pair : PHRASES) s = s.replaceAll(word(pair[0]), java.util.regex.Matcher.quoteReplacement(pair[1]));
        return s.replaceAll("(?iu)\\s+(lah|lor|leh|meh|ah)(?=\\s*[.!?,;:]?\\s*$)", "").trim();
    }
    static boolean mixedHint(String s) {
        return Pattern.compile("(?iu)\\b(later|bro|can|please|don't|for|where|you|i|very|that|then|help|want|lah|lor|leh|meh|tapau|cincai|sien|bojio|paiseh|shiok)\\b").matcher(s).find();
    }
}
