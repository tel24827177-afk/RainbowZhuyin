package tw.rainbow.zhuyin;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Offline reading index generated from MIT-licensed McBopomofo data. */
final class ZhuyinLexicon {
    private final Map<String,String[]> entries = new HashMap<>();
    static ZhuyinLexicon load(Context context) throws IOException {
        ZhuyinLexicon lex = new ZhuyinLexicon();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                context.getAssets().open("zhuyin.tsv"), StandardCharsets.UTF_8))) {
            for (String line; (line = r.readLine()) != null;) {
                String[] fields = line.split("\\t");
                if (fields.length > 1) lex.entries.put(fields[0], Arrays.copyOfRange(fields,1,fields.length));
            }
        }
        if (lex.entries.size() < 1000) throw new IOException("Incomplete lexicon");
        return lex;
    }
    List<String> lookup(String reading) {
        String[] a = entries.get(reading);
        if (a == null && !reading.matches(".*[ˊˇˋ˙].*")) a = entries.get("~"+reading);
        return a == null ? Collections.emptyList() : Arrays.asList(a);
    }
}
