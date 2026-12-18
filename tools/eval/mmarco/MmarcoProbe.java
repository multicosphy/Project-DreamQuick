import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import com.dreamquick.core.embedding.MiniLmEngine;
import com.dreamquick.core.embedding.MiniLmTokenizer;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.LongBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/** Frozen synthetic benchmark. The query and passage are always passed in that order. */
public class MmarcoProbe {
    private static final int K = 5;
    private static final String MODEL_SHA = "1825907d6c1a9001ff78124780bbde20a614a8c3df3b63409cf3c72c6fe5c8b4";
    private static final String IDS_SHA = "e005081a49282e3a38054c2fe55d53106c115c0a1ee1ead0529b88030502590f";
    private static final Map<String, String> FIXTURE_SHA = Map.of(
            "dream_pairs.tsv", "25a8f77fdf0d6135fa3bcd356c832f92d2fc71f572f43d3ef84f8d9d55aa8628",
            "contrast_pairs.tsv", "c6f0a665968166eb06015cc323fee4c4121892dca3e1d68154dcf12207408715");

    private record Example(int line, String language, String query, String positive, String hard) {}
    private record Hit(String text, double cosine, double logit) {}

    private static void verifyHash(MessageDigest digest, String expected) {
        if (!HexFormat.of().formatHex(digest.digest()).equals(expected)) {
            throw new IllegalArgumentException("Unexpected model, tokenizer or benchmark revision");
        }
    }

    private static Map<String, List<Example>> readFixtures(MiniLmTokenizer tokenizer, Map<String, long[]> ids)
            throws Exception {
        var splits = new LinkedHashMap<String, List<Example>>();
        var digest = MessageDigest.getInstance("SHA-256");
        for (String name : List.of("dream_pairs.tsv", "contrast_pairs.tsv")) {
            String input = Files.readString(Path.of("tools/eval", name)).replace("\r\n", "\n");
            var fixture = MessageDigest.getInstance("SHA-256");
            fixture.update(input.getBytes(StandardCharsets.UTF_8));
            verifyHash(fixture, FIXTURE_SHA.get(name));
            int line = 0;
            for (String row : input.split("\n")) {
                if (++line == 1) continue;
                var fields = row.split("\t", -1);
                if (fields.length != 5 || fields[2].isBlank() || fields[4].isBlank()) {
                    throw new IOException("Invalid row " + line);
                }
                splits.computeIfAbsent(fields[0], key -> new ArrayList<>())
                        .add(new Example(line, fields[1], fields[2], fields[3], fields[4]));
                for (int i = 2; i <= 4; i++) {
                    if (fields[i].isBlank()) continue;
                    var sequence = tokenizer.encode(fields[i], false);
                    if (sequence.length > MiniLmEngine.MAX_TOKENS || ids.put(fields[i], sequence) != null) {
                        throw new IOException("Overlong or duplicate text at " + name + " line " + line);
                    }
                    digest.update((Arrays.toString(sequence) + "\n").getBytes(StandardCharsets.UTF_8));
                }
            }
        }
        // All 258 sequences were independently encoded with the pinned mMARCO tokenizer.
        verifyHash(digest, IDS_SHA);
        return splits;
    }

    private static double cosine(float[] left, float[] right) {
        double sum = 0;
        for (int i = 0; i < left.length; i++) sum += (double) left[i] * right[i];
        return sum;
    }

    private static float score(OrtSession session, long[] query, long[] doc) throws OrtException {
        // The XLM-R pair template uses <s> A </s> </s> B </s>.
        var pair = Arrays.copyOf(query, query.length + doc.length);
        pair[query.length] = 2;
        System.arraycopy(doc, 1, pair, query.length + 1, doc.length - 1);
        long[] shape = {1, pair.length};
        long[] ones = new long[pair.length];
        Arrays.fill(ones, 1);
        var env = OrtEnvironment.getEnvironment();
        try (var input = OnnxTensor.createTensor(env, LongBuffer.wrap(pair), shape);
             var mask = OnnxTensor.createTensor(env, LongBuffer.wrap(ones), shape);
             var output = session.run(Map.of("input_ids", input, "attention_mask", mask))) {
            var logits = ((OnnxTensor) output.get("logits").orElseThrow()).getFloatBuffer();
            if (logits.remaining() != 1 || !Float.isFinite(logits.get(0))) {
                throw new IllegalStateException("Expected a single finite logit");
            }
            return logits.get(0);
        }
    }

    private static class Counts {
        int paired, wins, first, top3;

        int record(List<Hit> pool, Example row, ToDoubleFunction<Hit> value) {
            paired++;
            var positive = pool.stream().filter(h -> h.text.equals(row.positive)).findFirst();
            if (positive.isEmpty()) return 0; // Missing from first-stage shortlist counts as a miss.
            double p = value.applyAsDouble(positive.get());
            double hard = pool.stream().filter(h -> h.text.equals(row.hard)).mapToDouble(value)
                    .findFirst().orElse(Double.NEGATIVE_INFINITY);
            if (p > hard) wins++;
            int rank = (int) pool.stream().filter(h -> value.applyAsDouble(h) >= p).count();
            if (rank == 1) first++;
            if (rank <= 3) top3++;
            return rank;
        }

        void print(String method) {
            System.out.printf("%s n=%d wins=%d first=%d top3=%d%n", method, paired, wins, first, top3);
        }
    }

    private static void evaluate(String split, List<Example> rows, Map<String, float[]> vectors,
                                 Map<String, long[]> ids, OrtSession session) throws OrtException {
        var pool = new ArrayList<String>();
        for (var row : rows) {
            if (!row.positive.isBlank()) pool.add(row.positive);
            pool.add(row.hard);
        }
        var base = new Counts();
        var shortlist = new Counts();
        var full = new Counts();
        int retrieved = 0;
        System.out.printf("split=%s queries=%d candidates=%d%n", split, rows.size(), pool.size());
        for (var row : rows) {
            var hits = new ArrayList<Hit>();
            for (String doc : pool) {
                hits.add(new Hit(doc, cosine(vectors.get(row.query), vectors.get(doc)),
                        score(session, ids.get(row.query), ids.get(doc))));
            }
            if (row.positive.isBlank()) continue; // No calibrated cross-encoder abstention threshold.
            hits.sort(Comparator.comparingDouble(Hit::cosine).reversed());
            if (hits.get(K - 1).cosine == hits.get(K).cosine) {
                throw new IllegalStateException("Ambiguous shortlist boundary");
            }
            int a = base.record(hits, row, Hit::cosine);
            int b = shortlist.record(hits.subList(0, K), row, Hit::logit);
            int c = full.record(hits, row, Hit::logit);
            if (b > 0) retrieved++;
            System.out.printf("line=%d group=%s cosine=%d reranked=%d all=%d%n", row.line, row.language, a, b, c);
        }
        System.out.printf("retrieved@%d=%d%n", K, retrieved);
        base.print("cosine");
        shortlist.print("reranked");
        full.print("all");
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Expected MiniLM directory and mMARCO model file");
        var modelDir = Path.of(args[0]);
        var reranker = Path.of(args[1]);
        var hash = MessageDigest.getInstance("SHA-256");
        try (var stream = new DigestInputStream(Files.newInputStream(reranker), hash)) {
            stream.transferTo(OutputStream.nullOutputStream());
        }
        verifyHash(hash, MODEL_SHA);
        var ids = new HashMap<String, long[]>();
        var splits = readFixtures(MiniLmTokenizer.Companion.load(modelDir.resolve("tokenizer.json").toFile()), ids);
        var vectors = new HashMap<String, float[]>();
        try (var encoder = new MiniLmEngine(modelDir.toFile())) {
            for (String text : ids.keySet()) vectors.put(text, encoder.embed(text));
        }
        try (var opts = new OrtSession.SessionOptions()) {
            opts.setInterOpNumThreads(1);
            opts.setIntraOpNumThreads(2);
            opts.setCPUArenaAllocator(false);
            opts.setMemoryPatternOptimization(false);
            opts.addConfigEntry("session.intra_op.allow_spinning", "0");
            try (var session = OrtEnvironment.getEnvironment().createSession(reranker.toString(), opts)) {
                for (var split : splits.entrySet()) {
                    evaluate(split.getKey(), split.getValue(), vectors, ids, session);
                }
            }
        }
    }
}
