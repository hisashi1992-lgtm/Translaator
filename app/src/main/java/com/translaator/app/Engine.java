package com.translaator.app;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.nl.languageid.LanguageIdentification;
import com.google.mlkit.nl.languageid.LanguageIdentifier;
import com.google.mlkit.nl.translate.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.*;

final class Engine implements AutoCloseable {
    private final LanguageIdentifier id = LanguageIdentification.getClient();
    private final Map<String,Translator> translators = new HashMap<>();
    private static final Pattern RUNS = Pattern.compile("[\\p{IsHan}]+|[^\\p{IsHan}]+");
    private Translator translator(String source,String target) {
        String key=source+":"+target;
        if(!translators.containsKey(key)) translators.put(key, Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(source).setTargetLanguage(target).build()));
        return translators.get(key);
    }
    void prepare() throws Exception {
        for(String[] p:new String[][]{{"en","zh"},{"ms","zh"},{"zh","en"},{"ms","en"}})
            Tasks.await(translator(p[0],p[1]).downloadModelIfNeeded(new DownloadConditions.Builder().build()),180,TimeUnit.SECONDS);
    }
    String translate(String raw,String target) throws Exception {
        if(!raw.matches("(?s).*\\p{L}.*")) return raw;
        Matcher matcher=RUNS.matcher(raw);
        StringBuilder out=new StringBuilder();
        while(matcher.find()){
            String run=matcher.group();
            if(!run.matches("(?s).*\\p{L}.*")) {out.append(run);continue;}
            boolean han=run.codePoints().anyMatch(c->Character.UnicodeScript.of(c)==Character.UnicodeScript.HAN);
            String source=han?"zh":Tasks.await(id.identifyLanguage(run),10,TimeUnit.SECONDS);
            String text=run;
            if(!han && (source.equals("en")||source.equals("ms")||source.equals("und")||source.equals("id")) && Slang.mixedHint(run)){
                text=Slang.normalize(run);
                if(!text.equals(run)) {
                    String normalized=Tasks.await(id.identifyLanguage(text),10,TimeUnit.SECONDS);
                    source=normalized.equals("und")?"en":normalized;
                }
            }
            if(source.equals("und")) source="en";
            String supported=TranslateLanguage.fromLanguageTag(source);
            if(supported==null||supported.equals(target)){out.append(text);continue;}
            Translator tr=translator(supported,target);
            Tasks.await(tr.downloadModelIfNeeded(new DownloadConditions.Builder().build()),180,TimeUnit.SECONDS);
            out.append(Tasks.await(tr.translate(text),25,TimeUnit.SECONDS));
        }
        return out.toString().trim();
    }
    public void close(){id.close();for(Translator t:translators.values())t.close();translators.clear();}
}
