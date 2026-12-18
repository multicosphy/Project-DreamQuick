import com.dreamquick.core.embedding.MiniLmEngine;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Host experiment. Uses the Android encoder and fixed synthetic text only.
 * No changes to the journal, stored vectors, production ranking or model pack.
 */
public class ContrastProbe {
    private static final int K = 8;
    private static final double CUTOFF = 0.58;
    private static final double WEIGHT = 0.35;

    // Abstract poles, expressed in both languages. No domain nouns or example-specific rules.
    private record Axis(String zhA, String zhB, String enA, String enB) {}
    private static final List<Axis> AXES = List.of(
        new Axis("我想做的事办成了。", "我努力了很久也没办成。", "I managed to do it.", "I tried but couldn't do it."),
        new Axis("我能决定接下来发生什么。", "一切都失去了控制。", "I was in control.", "It was beyond my control."),
        new Axis("我恰好来得及。", "我错过了机会。", "I made it just in time.", "I was too late."),
        new Axis("我明白是怎么回事。", "我完全弄不明白。", "It made sense to me.", "I couldn't make sense of it."),
        new Axis("我找到了想找的东西。", "我弄丢了很重要的东西。", "I found what I was looking for.", "I lost something important."),
        new Axis("我们终于又见面了。", "我们就这样分开了。", "We met again.", "We parted ways."),
        new Axis("有人向我伸出了援手。", "没有人愿意帮我。", "Someone came to my aid.", "Nobody would help me."),
        new Axis("我感到很安全。", "我觉得有危险。", "I felt safe.", "I felt threatened."),
        new Axis("我很高兴能经历这些。", "这一切令我难过。", "I felt happy about what happened.", "It made me sad."),
        new Axis("一切都和往常一样。", "事情变得很奇怪。", "Everything was as usual.", "Something strange happened."),
        new Axis("事情到这里就结束了。", "这件事一次又一次地发生。", "It was over.", "It kept happening again and again."),
        new Axis("我能够自由行动。", "我被困住了。", "I was free to move.", "I was trapped.")
    );

    private record Example(int line, String group, String query, String positive, String negative) {}
    private record Hit(String text, double score) {}

    private static double dot(float[] a, float[] b) {
        double sum = 0;
        for (int i = 0; i < a.length; i++) sum += (double) a[i] * b[i];
        return sum;
    }

    private static float[] unit(float[] v) {
        double norm = Math.sqrt(dot(v, v));
        if (norm > 0) for (int i = 0; i < v.length; i++) v[i] /= norm;
        return v;
    }

    private static float[] encode(MiniLmEngine engine, String text) {
        if (engine.tokenCount(text) > MiniLmEngine.MAX_TOKENS) throw new IllegalArgumentException("Truncated input");
        return engine.embed(text);
    }

    private static List<float[]> directions(MiniLmEngine engine) {
        return AXES.stream().map(axis -> {
            var a = encode(engine, axis.zhA);
            var b = encode(engine, axis.zhB);
            var c = encode(engine, axis.enA);
            var d = encode(engine, axis.enB);
            for (int i = 0; i < a.length; i++) a[i] = (a[i] - b[i]) + (c[i] - d[i]);
            return unit(a);
        }).toList();
    }

    private static float[] project(float[] x, List<float[]> axes) {
        var p = new float[axes.size()];
        for (int i = 0; i < p.length; i++) p[i] = (float) dot(x, axes.get(i));
        return unit(p);
    }

    // Exactly K original candidates, in both arms. No access to labels during ranking.
    private static List<Hit> rerank(List<Hit> hits, String query, Map<String,float[]> vectors,
                                    List<float[]> axes) {
        var q = project(vectors.get(query), axes);
        return hits.stream().map(hit -> {
            var p = project(vectors.get(hit.text), axes);
            double score = (1 - WEIGHT) * hit.score + WEIGHT * dot(q, p);
            return new Hit(hit.text, score);
        }).sorted(Comparator.comparingDouble(Hit::score).reversed()).toList();
    }

    private static List<Example> read(String split) throws IOException {
        String path = switch (split) {
            case "dev", "test" -> "tools/eval/dream_pairs.tsv";
            case "fresh" -> "tools/eval/contrast_pairs.tsv";
            case "explore" -> "core/embedding/fixtures/explore.tsv";
            default -> throw new IllegalArgumentException("Expected dev, test, fresh or explore");
        };
        List<Example> rows = new ArrayList<>();
        Set<String> unique = new HashSet<>();
        int line = 0;
        for (String raw : Files.readAllLines(Path.of(path))) {
            line++;
            String[] cells = raw.split("\t", -1);
            if (!cells[0].equals(split)) continue;
            if (cells.length != 5 || cells[2].isBlank() || cells[4].isBlank()) throw new IOException("Invalid row " + line);
            for (int i = 2; i <= 4; ++i) {
                if (!cells[i].isBlank() && !unique.add(cells[i])) throw new IOException("Duplicate text in row " + line);
            }
            rows.add(new Example(line, cells[1], cells[2], cells[3], cells[4]));
        }
        if (rows.isEmpty()) throw new IOException("No examples for " + split);
        return rows;
    }

    private static double score(List<Hit> list, String text) {
        for (var hit : list) if (hit.text.equals(text)) return hit.score;
        return Double.NEGATIVE_INFINITY;
    }

    private static int rank(List<Hit> list, double score) {
        // Count ties pessimistically, as in MiniLmRetrievalProbe.
        return (int) list.stream().filter(hit -> hit.score >= score).count();
    }

    private static final class Counts {
        int paired, wins, retrieved, top1, top3, shown, unmatched, falseShown, anyShown, wrongTop;
        boolean record(Example row, List<Hit> hits) {
            double hard = score(hits, row.negative);
            if (row.positive.isBlank()) {
                unmatched++;
                if (hits.get(0).score >= CUTOFF) anyShown++;
                if (hard >= CUTOFF && rank(hits, hard) <= 3) falseShown++;
                return false;
            }
            paired++;
            if (hard >= CUTOFF && rank(hits, hard) == 1) wrongTop++;
            double positive = score(hits, row.positive);
            if (!Double.isFinite(positive)) return false;
            retrieved++;
            if (positive > hard) wins++;
            int position = rank(hits, positive);
            if (position == 1) top1++;
            if (position <= 3) {
                top3++;
                if (positive >= CUTOFF) shown++;
            }
            return position == 1;
        }

        void print(String label) {
            System.out.printf("%s n=%d inK=%d wins=%d top1=%d top3=%d shown=%d hardTop1Shown=%d "
                            + "hardShownWhenUnmatched=%d/%d anyShownWhenUnmatched=%d/%d%n",
                label, paired, retrieved, wins, top1, top3, shown, wrongTop, falseShown, unmatched, anyShown, unmatched);
        }
    }

    private static void evaluate(MiniLmEngine engine, List<float[]> axes, String split) throws IOException {
        var rows = read(split);
        var pool = new ArrayList<String>();
        Map<String,float[]> vectors = new HashMap<>();
        for (var row : rows) {
            if (!row.positive.isBlank()) pool.add(row.positive);
            pool.add(row.negative);
            vectors.put(row.query, encode(engine, row.query));
        }
        pool.forEach(text -> vectors.put(text, encode(engine, text)));

        Counts baseline = new Counts(), contrast = new Counts();
        Map<String, Counts> byGroup = new TreeMap<>();
        List<Integer> improved = new ArrayList<>(), regressed = new ArrayList<>();
        for (var row : rows) {
            var query = vectors.get(row.query);
            var hits = pool.stream().map(text -> new Hit(text, dot(query, vectors.get(text))))
                .sorted(Comparator.comparingDouble(Hit::score).reversed()).limit(K).toList();
            boolean before = baseline.record(row, hits);
            var sorted = rerank(hits, row.query, vectors, axes);
            boolean after = contrast.record(row, sorted);
            byGroup.computeIfAbsent(row.group + " MiniLM", key -> new Counts()).record(row, hits);
            byGroup.computeIfAbsent(row.group + " Contrast", key -> new Counts()).record(row, sorted);
            if (before != after) (after ? improved : regressed).add(row.line);
        }
        System.out.printf("split=%s pool=%d newTop1=%s lostTop1=%s%n", split, pool.size(), improved, regressed);
        baseline.print("MiniLM");
        contrast.print("Contrast");
        byGroup.forEach((name, counts) -> counts.print(name));
    }

    public static void main(String[] args) throws IOException {
        if (args.length < 2) throw new IllegalArgumentException("Provide the model directory and one or more splits.");
        try (var engine = new MiniLmEngine(new File(args[0]))) {
            var axes = directions(engine);
            System.out.printf(Locale.ROOT, "K=%d weight=%.2f cutoff=%.2f axes=%d floatBytes=%d%n",
                    K, WEIGHT, CUTOFF, axes.size(), axes.size() * MiniLmEngine.DIMENSIONS * Float.BYTES);
            for (int i = 1; i < args.length; ++i) evaluate(engine, axes, args[i]);
        }
    }
}
