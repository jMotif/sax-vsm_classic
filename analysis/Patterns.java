/*
 * The SAX words behind SAX-VSM's decisions at one parameter point: the five heaviest words per
 * class (TF-IDF weight, occurrences in training, mean start as a fraction of the series length),
 * the test series that share no word with any class, the confusion counts, and the word that
 * contributes most to the winning class of each misclassified test series.
 *
 *   java -cp ../target/sax-vsm-<version>-jar-with-dependencies.jar ../analysis/Patterns.java <UCRArchive_2018> <dataset> <strategy> <w> <p> <a>
 */
import java.util.*;
import java.util.stream.*;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.sax.SAXProcessor;
import net.seninp.jmotif.sax.datastructure.SAXRecords;
import net.seninp.jmotif.sax.alphabet.NormalAlphabet;
import net.seninp.jmotif.text.*;
import net.seninp.util.UCRUtils;
public class Patterns {
  public static void main(String[] args) throws Exception {
    ((ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger("ROOT")).setLevel(ch.qos.logback.classic.Level.WARN);
    String dir = args[0], name = args[1];
    var s = NumerosityReductionStrategy.valueOf(args[2]); int w = Integer.parseInt(args[3]), p = Integer.parseInt(args[4]), a = Integer.parseInt(args[5]);
    var train = UCRUtils.readUCRData(dir + "/" + name + "/" + name + "_TRAIN.tsv");
    var test = UCRUtils.readUCRData(dir + "/" + name + "/" + name + "_TEST.tsv");
    int L = train.values().iterator().next().get(0).length;
    TextProcessor tp = new TextProcessor(); Params pr = new Params(w, p, a, 0.01, s);
    var tfidf = tp.computeTFIDF(tp.labeledSeries2WordBags(train, pr));
    SAXProcessor sp = new SAXProcessor(); NormalAlphabet na = new NormalAlphabet();
    // positions of each word in training series, per class (relative start, 0..1)
    Map<String, Map<String, List<Double>>> pos = new TreeMap<>();
    for (var e : train.entrySet()) for (double[] x : e.getValue()) {
      SAXRecords rec = sp.ts2saxViaWindow(x, w, p, na.getCuts(a), s, 0.01);
      for (int i : rec.getIndexes()) pos.computeIfAbsent(e.getKey(), k -> new HashMap<>()).computeIfAbsent(String.valueOf(rec.getByIndex(i).getPayload()), k -> new ArrayList<>()).add((double) i / L);
    }
    System.out.printf("%s %s w%d p%d a%d%n", name, s, w, p, a);
    for (var c : new TreeMap<>(tfidf).entrySet()) {
      var top = c.getValue().entrySet().stream().filter(x -> x.getValue() > 0).sorted((x, y) -> Double.compare(y.getValue(), x.getValue())).limit(5).collect(Collectors.toList());
      long nz = c.getValue().values().stream().filter(v -> v > 0).count();
      System.out.printf("  class %s: %d non-zero words; top:", c.getKey(), nz);
      for (var t : top) {
        List<Double> ps = pos.getOrDefault(c.getKey(), Map.of()).getOrDefault(t.getKey(), List.of());
        System.out.printf(Locale.ROOT, " %s(%.2f, n=%d, at %.2f)", t.getKey(), t.getValue(), ps.size(), ps.stream().mapToDouble(d -> d).average().orElse(Double.NaN));
      }
      System.out.println();
    }
    int n = 0, noShared = 0, wrong = 0; Map<String, Integer> blame = new HashMap<>();
    Map<String, int[]> confusion = new TreeMap<>();
    for (var e : test.entrySet()) for (double[] x : e.getValue()) {
      n++; WordBag b = tp.seriesToWordBag("t", x, pr);
      String bestC = null; double bestCos = 0; boolean any = false;
      for (var c : tfidf.entrySet()) {
        double cos = tp.cosineSimilarity(b, c.getValue());
        if (cos > 0) any = true;
        if (cos > bestCos) { bestCos = cos; bestC = c.getKey(); }
      }
      if (!any) { noShared++; wrong++; continue; }
      confusion.computeIfAbsent(e.getKey() + "->" + bestC, k -> new int[1])[0]++;
      if (!bestC.equals(e.getKey())) {
        wrong++;
        final String wc = bestC; var vec = tfidf.get(wc);
        b.getWords().entrySet().stream().filter(q -> vec.getOrDefault(q.getKey(), 0.0) > 0)
          .max(Comparator.comparingDouble(q -> q.getValue() * vec.get(q.getKey()))).ifPresent(q -> blame.merge(wc + ":" + q.getKey(), 1, Integer::sum));
      }
    }
    System.out.printf(Locale.ROOT, "  test %d: error %.3f, no shared word %d (%.1f%%)%n  confusion %s%n", n, (double) wrong / n, noShared, 100.0 * noShared / n,
      confusion.entrySet().stream().map(e -> e.getKey() + " " + e.getValue()[0]).collect(Collectors.joining(", ")));
    System.out.println("  top word behind wrong calls: " + blame.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(6).map(e -> e.getKey() + " x" + e.getValue()).collect(Collectors.joining(", ")));
  }
}
