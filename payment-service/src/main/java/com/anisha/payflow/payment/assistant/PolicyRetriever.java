package com.anisha.payflow.payment.assistant;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Retrieval step of the RAG pipeline: splits payment policy documents into
 * paragraph chunks and ranks them against a question with TF-IDF cosine
 * similarity. Pure Java, no external services, so it is fully testable.
 */
public class PolicyRetriever {

    public record PolicyDoc(String title, String text) { }

    public record Chunk(String source, String text) { }

    public record ScoredChunk(Chunk chunk, double score) { }

    private static final Set<String> STOP_WORDS = Set.of(
            "a", "an", "the", "is", "are", "was", "be", "to", "of", "and", "or", "in", "on", "for",
            "with", "can", "i", "my", "we", "it", "do", "does", "how", "what", "when", "if", "by",
            "at", "as", "this", "that", "will", "not", "from", "our", "your", "you", "any", "after");

    /**
     * Domain query expansion: merchants ask "how long" or "maximum" while the
     * policies say "days" or "exceed". Keys and values are stemmed tokens.
     * Added after testing showed paraphrased questions retrieving the wrong chunk.
     */
    private static final Map<String, List<String>> EXPANSIONS = Map.ofEntries(
            Map.entry("long", List.of("day")),
            Map.entry("take", List.of("day")),
            Map.entry("soon", List.of("day")),
            Map.entry("receive", List.of("credit")),
            Map.entry("reach", List.of("credit")),
            Map.entry("get", List.of("credit")),
            Map.entry("maximum", List.of("exceed", "limit")),
            Map.entry("max", List.of("exceed", "limit")),
            Map.entry("cap", List.of("exceed", "limit")),
            Map.entry("chargeback", List.of("dispute")),
            Map.entry("disput", List.of("dispute")),
            Map.entry("retry", List.of("idempotency")),
            Map.entry("duplicate", List.of("idempotency", "twice")),
            Map.entry("payout", List.of("settl")),
            Map.entry("paid", List.of("settl")));

    private final List<Chunk> chunks = new ArrayList<>();
    private final List<Map<String, Double>> vectors = new ArrayList<>();
    private final Map<String, Double> idf = new HashMap<>();

    public PolicyRetriever(List<PolicyDoc> docs) {
        for (PolicyDoc doc : docs) {
            for (String para : doc.text().split("\\n\\s*\\n")) {
                String clean = para.strip();
                if (!clean.isEmpty() && !clean.startsWith("#")) {
                    chunks.add(new Chunk(doc.title(), clean));
                }
            }
        }
        Map<String, Integer> docFreq = new HashMap<>();
        List<List<String>> tokenized = new ArrayList<>();
        for (Chunk c : chunks) {
            // the document title is indexed with every chunk so "limits" questions find the limits policy
            List<String> tokens = tokenize(c.source().replace('-', ' ') + " " + c.text());
            tokenized.add(tokens);
            for (String t : new HashSet<>(tokens)) {
                docFreq.merge(t, 1, Integer::sum);
            }
        }
        int n = chunks.size();
        docFreq.forEach((term, df) -> idf.put(term, Math.log((1.0 + n) / (1.0 + df)) + 1.0));
        for (List<String> tokens : tokenized) {
            vectors.add(vectorize(tokens));
        }
    }

    public int size() {
        return chunks.size();
    }

    public List<ScoredChunk> topK(String question, int k) {
        List<String> queryTokens = new ArrayList<>(tokenize(question));
        for (String t : List.copyOf(queryTokens)) {
            queryTokens.addAll(EXPANSIONS.getOrDefault(t, List.of()));
        }
        Map<String, Double> q = vectorize(queryTokens);
        List<ScoredChunk> scored = new ArrayList<>();
        for (int i = 0; i < chunks.size(); i++) {
            double s = cosine(q, vectors.get(i));
            if (s > 0) {
                scored.add(new ScoredChunk(chunks.get(i), s));
            }
        }
        scored.sort(Comparator.comparingDouble(ScoredChunk::score).reversed());
        return scored.subList(0, Math.min(k, scored.size()));
    }

    static List<String> tokenize(String text) {
        List<String> out = new ArrayList<>();
        for (String raw : text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (raw.length() < 2 || STOP_WORDS.contains(raw)) {
                continue;
            }
            out.add(stem(raw));
        }
        return out;
    }

    /** Very small suffix stemmer so "refunds", "refunded" and "refund" match. */
    static String stem(String w) {
        if (w.startsWith("settl")) return "settl";
        if (w.length() > 5 && w.endsWith("ing")) return w.substring(0, w.length() - 3);
        if (w.length() > 4 && w.endsWith("ed")) return w.substring(0, w.length() - 2);
        if (w.length() > 3 && w.endsWith("s") && !w.endsWith("ss")) return w.substring(0, w.length() - 1);
        return w;
    }

    private Map<String, Double> vectorize(List<String> tokens) {
        Map<String, Double> tf = new HashMap<>();
        for (String t : tokens) {
            tf.merge(t, 1.0, Double::sum);
        }
        Map<String, Double> v = new HashMap<>();
        tf.forEach((term, count) -> {
            Double w = idf.get(term);
            if (w != null) {
                v.put(term, (1.0 + Math.log(count)) * w);
            }
        });
        return v;
    }

    private static double cosine(Map<String, Double> a, Map<String, Double> b) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        double dot = 0;
        for (Map.Entry<String, Double> e : a.entrySet()) {
            Double other = b.get(e.getKey());
            if (other != null) dot += e.getValue() * other;
        }
        return dot / (norm(a) * norm(b));
    }

    private static double norm(Map<String, Double> v) {
        double s = 0;
        for (double x : v.values()) s += x * x;
        return Math.sqrt(s);
    }
}
