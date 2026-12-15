package com.translaator.app;
import com.google.android.gms.tasks.Tasks;
import android.icu.text.Transliterator;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.nl.languageid.LanguageIdentification;
import com.google.mlkit.nl.languageid.LanguageIdentifier;
import com.google.mlkit.nl.translate.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.*;

final class Engine implements AutoCloseable {
    static final String TARGET = "zh";
    private Transliterator simplifier;
    private boolean checkedSimplifier;
    String simplify(String text){
        if(!checkedSimplifier){
            checkedSimplifier=true;
            try{simplifier=Transliterator.getInstance("Traditional-Simplified");}catch(IllegalArgumentException ignored){}
        }
        return simplifier==null?text:simplifier.transliterate(text);
    }
    private final LanguageIdentifier id = LanguageIdentification.getClient();
    private final Map<String,Translator> translators = new HashMap<>();
    private static final Pattern RUNS = Pattern.compile("[\\p{IsHan}]+|[^\\p{IsHan}]+");
    private Translator translator(String source,String target) {
        String key=source+":"+target;
        if(!translators.containsKey(key)) translators.put(key, Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(source).setTargetLanguage(target).build()));
        return translators.get(key);
    }
    void prepare() throws Exception {
        for(String source:new String[]{"en","ms"})
            Tasks.await(translator(source,TARGET).downloadModelIfNeeded(new DownloadConditions.Builder().build()),180,TimeUnit.SECONDS);
    }
    String translate(String raw) throws Exception {
        if(!raw.matches("(?s).*\\p{L}.*")) return raw;
        Matcher matcher=RUNS.matcher(raw);
        StringBuilder out=new StringBuilder();
        while(matcher.find()){
            String run=matcher.group();
            if(!run.matches("(?s).*\\p{L}.*")) {out.append(run);continue;}
            boolean han=run.codePoints().anyMatch(c->Character.UnicodeScript.of(c)==Character.UnicodeScript.HAN);
            String source=han?"zh":Tasks.await(id.identifyLanguage(run),10,TimeUnit.SECONDS);
            String text=run;
            if(!han && Slang.mixedHint(run)){
                text=Slang.normalize(run);
                if(!text.equals(run)) {
                    String normalized=Tasks.await(id.identifyLanguage(text),10,TimeUnit.SECONDS);
                    source=normalized.equals("ms")||normalized.equals("id")?"ms":"en";
                }
            }
            if(source.equals("und")) source="en";
            String supported=TranslateLanguage.fromLanguageTag(source);
            if(supported==null||supported.equals(TARGET)){out.append(text);continue;}
            Translator tr=translator(supported,TARGET);
            Tasks.await(tr.downloadModelIfNeeded(new DownloadConditions.Builder().build()),180,TimeUnit.SECONDS);
            out.append(Tasks.await(tr.translate(text),25,TimeUnit.SECONDS));
        }
        return simplify(out.toString().trim());
    }
    public void close(){id.close();for(Translator t:translators.values())t.close();translators.clear();}
}
