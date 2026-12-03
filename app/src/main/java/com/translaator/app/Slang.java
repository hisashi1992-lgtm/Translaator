package com.translaator.app;
import java.util.regex.Pattern;
import java.util.Locale;

final class Slang {
    private static final String[][] PHRASES = {
        {"bukan my side punya problem", "not a problem on my side"},
        {"tak settle payment lagi", "has not settled the payment yet"},
        {"barang sampai but belum unload", "the goods have arrived but have not been unloaded"},
        {"boss suruh standby dulu", "the boss told us to stand by for now"},
        {"crane rosak, cannot jalan", "the crane is broken and cannot operate"},
        {"tadi lorry masuk wrong site", "just now the truck entered the wrong construction site"},
        {"tak cukup manpower", "not enough staff"},
        {"already inform dia tapi no reply", "already informed them but got no reply"},
        {"supplier janji today sampai", "the supplier promised delivery today"},
        {"mc katanya", "they said they are on sick leave"},
        {"tak datang", "did not come"}, {"jangan simply", "do not arbitrarily"},
        {"dia keep delay", "they keep delaying"}, {"dia marah", "they scolded"},
        {"kena crane", "involved in an incident with a crane"},
        {"tak cukup", "not enough"}, {"belum unload", "not unloaded yet"},
        {"tak settle", "has not settled"}, {"wrong site", "wrong construction site"},
        {"suruh", "told"}, {"standby dulu", "stand by for now"}, {"rosak", "broken"},
        {"cannot jalan", "cannot operate"}, {"tadi", "just now"}, {"lorry", "truck"},
        {"masuk", "entered"}, {"barang", "goods"},
        {"tapi", "but"},
        {"dia", "they"}, {"jangan", "do not"}, {"janji", "promised"},
        {"bukan", "not"}, {"punya", "of"}, {"manpower", "staff"},
        {"makan where", "where to eat"}, {"belum sampai", "not arrived yet"},
        {"tak boleh", "cannot"}, {"tak payah", "no need"}, {"dah sampai", "have arrived"},
        {"jap lagi", "in a moment"}, {"can or not", "is it possible"},
        {"bo jio", "did not invite me"}, {"bojio", "did not invite me"},
        {"tapau", "pack takeaway food"}, {"dabao", "pack takeaway food"}, {"bungkus", "pack takeaway food"},
        {"makan", "eat"}, {"minum", "drink"}, {"cincai", "carelessly"}, {"sien", "boring"},
        {"paiseh", "sorry"}, {"alamak", "oh no"}, {"jap", "a moment"},
        {"syok", "enjoyable"}, {"shiok", "enjoyable"}, {"walao", "oh my goodness"},
        {"sampai", "arrive"}, {"dah", "already"}, {"belum", "not yet"}, {"tak", "not"}, {"pls", "please"}, {"thx", "thanks"}, {"tq", "thank you"}, {"tdy", "today"},
        {"tmr", "tomorrow"}, {"u", "you"}, {"r", "are"}
    };
    private static String word(String s) { return "(?iu)(?<![\\p{L}\\p{N}])"+Pattern.quote(s)+"(?![\\p{L}\\p{N}])"; }
    static String normalize(String input) {
        String s = input;
        for (String[] pair : PHRASES) s = s.replaceAll(word(pair[0]), java.util.regex.Matcher.quoteReplacement(pair[1]));
        return s.replaceAll("(?iu)\\s+(lah|lor|leh|meh|ah)(?=\\s*[.!?,;:]?\\s*$)", "").trim();
    }
    static boolean mixedHint(String s) {
        return Pattern.compile("(?iu)\\b(later|bro|can|cannot|please|don't|for|where|you|i|my|very|that|then|help|want|lah|lor|leh|meh|tapau|cincai|sien|bojio|paiseh|shiok|crane|lorry|truck|site|payment|supplier|worker|manpower|delivery|standby|boss|unload|driver|today|already|problem|salary|inform|delay|reply)\\b").matcher(s).find();
    }
}
