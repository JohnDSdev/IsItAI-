package dev.johnds.isitai;

import android.content.res.AssetManager;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Byte-level BPE for the two publisher-supplied Ettin tokenizers. */
final class EttinTokenizer {
    private static final int CLS = 50281, SEP = 50282;
    private static final String LOOK = "аеорсухіјѕһԁԛԝӏАВЕКМНОРСТХІЈЅҮԀԚԜΑΒΕΖΗΙΚΜΝΟΡΤΥΧονικρτυχ α".replace(" ", "");
    private static final String LAT = "aeopcyxijshdqwlABEKMHOPCTXIJSYDQWABEZHIKMNOPTYXovikptuxa";
    private static final Pattern FIX_WORD = Pattern.compile("\\p{L}+");
    private static final Pattern FORMAT = Pattern.compile("[\\p{Cf}\\uFE00-\\uFE0F]");
    private static final Pattern PIECE = Pattern.compile("'s|'t|'re|'ve|'m|'ll|'d| ?\\p{L}+| ?\\p{N}+| ?[^\\s\\p{L}\\p{N}]+|\\s+(?!\\S)|\\s+");
    private final Map<String, Integer> vocab = new HashMap<>(65536);
    private final Map<Long, Merge> merges = new HashMap<>(65536);
    private final Map<String, Integer> added = new HashMap<>();
    private final Pattern addedPattern;
    private final int[] bytes = new int[256];

    private static final class Merge {
        final int rank, token;
        Merge(int rank, int token) { this.rank = rank; this.token = token; }
    }
    private static final class Pair {
        final int i, j, a, b;
        final Merge merge;
        Pair(int i, int j, int a, int b, Merge merge) { this.i=i;this.j=j;this.a=a;this.b=b;this.merge=merge; }
    }
    private static long pair(int x, int y) { return ((long)x << 32) | (y & 0xffffffffL); }

    EttinTokenizer(AssetManager assets) throws Exception {
        JSONObject json;
        try (InputStream input = assets.open("tokenizer.json"); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[65536];
            for (int c; (c = input.read(buf)) != -1;) out.write(buf, 0, c);
            json = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
        }
        JSONObject model = json.getJSONObject("model");
        JSONObject vocabulary = model.getJSONObject("vocab");
        Iterator<String> iter = vocabulary.keys();
        while (iter.hasNext()) { String name = iter.next(); vocab.put(name, vocabulary.getInt(name)); }
        JSONArray rules = model.getJSONArray("merges");
        for (int rank = 0; rank < rules.length(); rank++) {
            JSONArray rule = rules.getJSONArray(rank);
            String a = rule.getString(0), b = rule.getString(1);
            merges.put(pair(vocab.get(a), vocab.get(b)), new Merge(rank, vocab.get(a+b)));
        }
        JSONArray extra = json.getJSONArray("added_tokens");
        List<String> patterns = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for(int i=0;i<extra.length();i++) {
            JSONObject token = extra.getJSONObject(i);
            String s = token.getString("content");
            added.put(s,token.getInt("id")); names.add(s);
        }
        names.sort(Comparator.comparingInt(String::length).reversed());
        for(String s : names)
            patterns.add((s.equals("[MASK]") ? "\\s*" : "") + Pattern.quote(s));
        addedPattern = Pattern.compile(String.join("|", patterns));
        int code = 256;
        for (int b=0;b<256;b++) {
            boolean visible = (b>=33 && b<=126) || (b>=161 && b<=172) || b>=174;
            Integer token = vocab.get(String.valueOf((char)(visible ? b : code++)));
            bytes[b] = token == null ? -1 : token;
        }
    }

    private static boolean foreign(char c) { return c >= 0x370 && c <= 0x52f; }
    static String normalize(String original) {
        String plain = FORMAT.matcher(original).replaceAll("");
        int latin = 0, unmapped = 0;
        for (int i=0;i<plain.length();i++) {
            char c = plain.charAt(i);
            if ((c>='a'&&c<='z') || (c>='A'&&c<='Z')) latin++;
            else if (foreign(c) && LOOK.indexOf(c)<0) unmapped++;
        }
        if (latin <= unmapped) return Normalizer.normalize(plain, Normalizer.Form.NFC);
        Matcher m=FIX_WORD.matcher(plain);
        StringBuilder result=new StringBuilder(plain.length());
        int end=0;
        while(m.find()){
            result.append(plain,end,m.start());
            String word=m.group();
            StringBuilder fixed=new StringBuilder(word.length());
            boolean skip=false;
            for(int i=0;i<word.length();i++){
                char c=word.charAt(i);int j=LOOK.indexOf(c);
                if(j>=0)c=LAT.charAt(j);
                if(foreign(c))skip=true;
                fixed.append(c);
            }
            result.append(skip ? word : fixed);
            end=m.end();
        }
        result.append(plain,end,plain.length());
        return Normalizer.normalize(result, Normalizer.Form.NFC);
    }

    long[] encode(String text) {
        List<Integer> ids=new ArrayList<>(512);ids.add(CLS);
        String input=normalize(text);
        Matcher special=addedPattern.matcher(input);
        int end=0;
        while(ids.size()<512 && special.find()){
            tokenize(input.substring(end,special.start()),ids);
            String key=special.group();
            if (!added.containsKey(key)) key="[MASK]";
            if(ids.size()<512)ids.add(added.get(key));end=special.end();
        }
        tokenize(input.substring(end),ids);
        ids.add(SEP);
        long[] result = new long[ids.size()];
        for(int i=0;i<ids.size();i++)result[i]=ids.get(i);
        return result;
    }

    private void tokenize(String text,List<Integer> out){
        Matcher m=PIECE.matcher(text);
        while(out.size()<512 && m.find()){
            byte[] raw=m.group().getBytes(StandardCharsets.UTF_8);
            int n=raw.length;
            if(n==0)continue;
            int[] ids=new int[n], prev=new int[n], next=new int[n];
            PriorityQueue<Pair> pending=new PriorityQueue<>(Comparator.comparingInt((Pair p)->p.merge.rank).thenComparingInt(p->p.i));
            for(int i=0;i<n;i++){ids[i]=bytes[raw[i]&255];if(ids[i]<0)throw new IllegalStateException("Unknown UTF-8 byte");prev[i]=i-1;next[i]=i+1<n?i+1:-1;}
            for(int i=0;i+1<n;i++)queue(pending,ids,i,i+1);
            while(!pending.isEmpty()){
                Pair p=pending.remove();
                if(next[p.i]!=p.j || ids[p.i]!=p.a || ids[p.j]!=p.b)continue;
                ids[p.i]=p.merge.token;ids[p.j]=-1;
                int before=prev[p.i], after=next[p.j];
                next[p.i]=after;
                if(after>=0)prev[after]=p.i;
                queue(pending,ids,before,p.i);queue(pending,ids,p.i,after);
            }
            for(int i=0;i>=0 && out.size()<512;i=next[i])out.add(ids[i]);
        }
    }
    private void queue(PriorityQueue<Pair> pending,int[] ids,int i,int j){
        if(i<0 || j<0)return;
        Merge m=merges.get(pair(ids[i],ids[j]));
        if(m!=null)pending.add(new Pair(i,j,ids[i],ids[j],m));
    }
}
