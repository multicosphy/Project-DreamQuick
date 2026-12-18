import com.dreamquick.core.embedding.MiniLmEngine;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Single-passage paired ablation. Read only fixed synthetic inputs. Scores on stdout, counts on stderr. */
public class FocusProbe {
    private record Example(int line, String group, String full, String shortQuery, String positive, String hard) {}
    private record Hit(String id, double score) {}
    private static final Path ROOT = Path.of("tools/eval");

    private static List<Example> load() throws IOException {
        var originals = Files.readAllLines(ROOT.resolve("dream_pairs.tsv"));
        var queries = Files.readAllLines(ROOT.resolve("focus/queries.tsv"));
        var examples = new ArrayList<Example>();
        for (int i = 1; i < originals.size(); i++) {
            String[] row = originals.get(i).split("\t", -1);
            if (!row[0].equals("test")) continue;
            String[] cue = queries.get(examples.size() + 1).split("\t", -1);
            if (row.length != 5 || cue.length != 2 || Integer.parseInt(cue[0]) != i + 1 || cue[1].isBlank())
                throw new IOException("Invalid pairing at line " + (i + 1));
            examples.add(new Example(i + 1, row[1], row[2], cue[1], row[3], row[4]));
        }
        if (examples.size() != 30 || queries.size() != 31) throw new IOException("Expected 30 matched input lines");
        return examples;
    }

    private static float[] encode(MiniLmEngine engine, String text) {
        if (engine.tokenCount(text) > MiniLmEngine.MAX_TOKENS) throw new IllegalArgumentException("Truncated input");
        return engine.embed(text);
    }

    private static double dot(float[] a, float[] b) {
        double sum = 0;
        for (int i = 0; i < a.length; i++) sum += (double) a[i] * b[i];
        return sum;
    }

    private static int rank(List<Hit> hits, double score) {
        return (int) hits.stream().filter(hit -> hit.score >= score).count();
    }

    private static void evaluate(List<Example> examples, Map<String,float[]> vectors, Map<String,float[]> pool,
                                 boolean shortQuery, double cutoff) {
        String mode = shortQuery ? "cue" : "full";
        int wins = 0, top1 = 0, top3 = 0, shown = 0, paired = 0, noMatch = 0, hardShown = 0, anyShown = 0;
        for (var row : examples) {
            var q = vectors.get(shortQuery ? row.shortQuery : row.full);
            var hits = pool.entrySet().stream().map(e -> new Hit(e.getKey(), dot(q, e.getValue())))
                    .sorted(Comparator.comparingDouble(Hit::score).reversed()).toList();
            long eligible = hits.stream().filter(hit -> hit.score >= cutoff).count();
            double hard = dot(q, pool.get(row.line + "H"));
            int hardRank = rank(hits, hard);
            String positiveScore = "", positiveRank = "";
            if (row.positive.isEmpty()) {
                noMatch++;
                if (eligible > 0) anyShown++;
                if (hard >= cutoff && hardRank <= 3) hardShown++;
            } else {
                paired++;
                double positive = dot(q, pool.get(row.line + "P"));
                int position = rank(hits, positive);
                if (positive > hard) wins++;
                if (position == 1) top1++;
                if (position <= 3) top3++;
                if (position <= 3 && positive >= cutoff) shown++;
                positiveScore = String.format(Locale.ROOT, "%.6f", positive);
                positiveRank = Integer.toString(position);
            }
            System.out.printf(Locale.ROOT, "%d\t%s\t%s\t%.2f\t%s\t%s\t%.6f\t%d\t%d\t%s%n",
                    row.line, row.group, mode, cutoff, positiveScore, positiveRank, hard, hardRank, eligible, hits.get(0).id);
        }
        System.err.printf(Locale.ROOT, "%s %.2f paired=%d wins=%d top1=%d top3=%d shown=%d unmatched=%d hardShown=%d anyShown=%d%n",
                mode, cutoff, paired, wins, top1, top3, shown, noMatch, hardShown, anyShown);
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 1) throw new IllegalArgumentException("Provide the MiniLM model directory");
        var examples = load();
        Map<String,float[]> vectors = new HashMap<>(), pool = new LinkedHashMap<>();
        try (var engine = new MiniLmEngine(new File(args[0]))) {
            for (var row : examples) {
                vectors.put(row.full, encode(engine, row.full));
                vectors.put(row.shortQuery, encode(engine, row.shortQuery));
                if (!row.positive.isEmpty()) pool.put(row.line + "P", encode(engine, row.positive));
                pool.put(row.line + "H", encode(engine, row.hard));
            }
        }
        if (pool.size() != 48) throw new IllegalArgumentException("Expected 48 candidates");
        System.out.println("line\tgroup\tinput\tcutoff\tpositive\tpositiveRank\thard\thardRank\teligible\tfirst");
        evaluate(examples, vectors, pool, false, 0.58);
        evaluate(examples, vectors, pool, false, 0.32);
        evaluate(examples, vectors, pool, true, 0.32);
    }
}
