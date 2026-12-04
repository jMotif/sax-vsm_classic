/*
 * A vote over the grid points whose CV error is within k/n of the minimum (n training series),
 * for k = 0..3: the number of points, their mean single-point test error, the majority-vote error
 * and the cosine-sum error. Reads <dataset>_grid.csv (GridDump) from the current directory. Only
 * the training data decides which points vote. The sampler's --ensemble option uses the
 * cosine-sum rule on the points DiRect sampled.
 *
 *   java -cp ../target/sax-vsm-<version>-jar-with-dependencies.jar ../analysis/Ensemble.java <UCRArchive_2018> <dataset>
 */
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.text.*;
import net.seninp.util.UCRUtils;
public class Ensemble {
  public static void main(String[] args) throws Exception {
    ((ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger("ROOT")).setLevel(ch.qos.logback.classic.Level.WARN);
    String dir = args[0], name = args[1];
    var train = UCRUtils.readUCRData(dir + "/" + name + "/" + name + "_TRAIN.tsv");
    var test = UCRUtils.readUCRData(dir + "/" + name + "/" + name + "_TEST.tsv");
    int nTrain = train.values().stream().mapToInt(List::size).sum();
    List<String[]> grid = Files.readAllLines(Path.of(name + "_grid.csv")).stream().skip(1).map(l -> l.split(",")).collect(Collectors.toList());
    double minCv = grid.stream().mapToDouble(r -> Double.parseDouble(r[4])).min().getAsDouble();
    List<String> labels = new ArrayList<>(new TreeSet<>(train.keySet()));
    List<String> truth = new ArrayList<>(); List<double[]> xs = new ArrayList<>();
    for (var e : test.entrySet()) for (double[] x : e.getValue()) { truth.add(e.getKey()); xs.add(x); }
    // per selected point: predicted label index and cosines per test series
    double maxDelta = 3.0 / nTrain + 1e-9;
    List<String[]> sel = grid.stream().filter(r -> Double.parseDouble(r[4]) <= minCv + maxDelta).collect(Collectors.toList());
    Map<String, double[][]> cos = new HashMap<>();
    sel.parallelStream().forEach(r -> {
      try {
        TextProcessor tp = new TextProcessor();
        Params pr = new Params(Integer.parseInt(r[1]), Integer.parseInt(r[2]), Integer.parseInt(r[3]), 0.01, NumerosityReductionStrategy.valueOf(r[0]));
        var tfidf = tp.computeTFIDF(tp.labeledSeries2WordBags(train, pr));
        double[][] c = new double[xs.size()][labels.size()];
        for (int i = 0; i < xs.size(); i++) {
          WordBag b = tp.seriesToWordBag("t", xs.get(i), pr);
          for (int k = 0; k < labels.size(); k++) c[i][k] = tp.cosineSimilarity(b, tfidf.get(labels.get(k)));
        }
        synchronized (cos) { cos.put(String.join(",", r), c); }
      } catch (Exception ex) { throw new RuntimeException(ex); }
    });
    System.out.printf(Locale.ROOT, "%s: min CV %.3f, %d train%n", name, minCv, nTrain);
    for (int steps = 0; steps <= 3; steps++) {
      double d = steps / (double) nTrain + 1e-9;
      List<double[][]> use = sel.stream().filter(r -> Double.parseDouble(r[4]) <= minCv + d).map(r -> cos.get(String.join(",", r))).collect(Collectors.toList());
      double single = 0; int voteWrong = 0, sumWrong = 0;
      for (double[][] c : use) { int w = 0; for (int i = 0; i < xs.size(); i++) if (!labels.get(argmax(c[i])).equals(truth.get(i)) || max(c[i]) == 0) w++; single += (double) w / xs.size(); }
      for (int i = 0; i < xs.size(); i++) {
        int[] votes = new int[labels.size()]; double[] sum = new double[labels.size()];
        for (double[][] c : use) { if (max(c[i]) > 0) votes[argmax(c[i])]++; for (int k = 0; k < labels.size(); k++) sum[k] += c[i][k]; }
        int bv = 0; for (int k = 1; k < votes.length; k++) if (votes[k] > votes[bv] || (votes[k] == votes[bv] && sum[k] > sum[bv])) bv = k;
        if (votes[bv] == 0 || !labels.get(bv).equals(truth.get(i))) voteWrong++;
        if (max(sum) == 0 || !labels.get(argmax(sum)).equals(truth.get(i))) sumWrong++;
      }
      System.out.printf(Locale.ROOT, "  CV <= min + %d/n: %4d points, mean single %.3f, vote %.3f, cosine-sum %.3f%n", steps, use.size(), single / use.size(), (double) voteWrong / xs.size(), (double) sumWrong / xs.size());
    }
  }
  static int argmax(double[] v) { int b = 0; for (int k = 1; k < v.length; k++) if (v[k] > v[b]) b = k; return b; }
  static double max(double[] v) { return Arrays.stream(v).max().getAsDouble(); }
}
