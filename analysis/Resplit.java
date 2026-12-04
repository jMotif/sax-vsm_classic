/*
 * Is the official train/test split unusual? Pools train and test, draws stratified splits with the
 * official per-class training counts (seeds 1000, 1001, ...), and reports for the official split
 * and each redraw the test error at the minimum-CV points of a coarse grid (mean over ties) and
 * the best test error on that grid.
 *
 *   java -cp ../target/sax-vsm-<version>-jar-with-dependencies.jar ../analysis/Resplit.java <UCRArchive_2018> <dataset> <redraws>
 */
import java.util.*;
import java.util.stream.*;
import net.seninp.jmotif.direct.*;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.text.*;
import net.seninp.util.UCRUtils;
public class Resplit {
  public static void main(String[] args) throws Exception {
    ((ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger("ROOT")).setLevel(ch.qos.logback.classic.Level.WARN);
    String dir = args[0], name = args[1]; int splits = Integer.parseInt(args[2]);
    var train = UCRUtils.readUCRData(dir + "/" + name + "/" + name + "_TRAIN.tsv");
    var test = UCRUtils.readUCRData(dir + "/" + name + "/" + name + "_TEST.tsv");
    Map<String, List<double[]>> pool = new TreeMap<>();
    Map<String, Integer> nTrain = new TreeMap<>();
    for (var e : train.entrySet()) { pool.computeIfAbsent(e.getKey(), k -> new ArrayList<>()).addAll(e.getValue()); nTrain.put(e.getKey(), e.getValue().size()); }
    for (var e : test.entrySet()) pool.computeIfAbsent(e.getKey(), k -> new ArrayList<>()).addAll(e.getValue());
    int L = train.values().iterator().next().get(0).length, pmax = Math.max(5, Math.min(L / 2, 75));
    TreeSet<Integer> ws = new TreeSet<>();
    for (int i = 0; i < 9; i++) ws.add((int) Math.round(10 * Math.pow((double) L / 10, i / 8.0)));
    int[] ps = {5, 6, 8, 12, 17, 25, 40}, as = {3, 4, 5, 6, 8, 12, 18};
    List<Object[]> grid = new ArrayList<>();
    for (var s : NumerosityReductionStrategy.values()) for (int w : ws) for (int p : ps) for (int a : as)
      if (p <= w && p <= pmax) grid.add(new Object[] {s, w, p, a});
    for (int sp = -1; sp < splits; sp++) {
      Map<String, List<double[]>> tr = new HashMap<>(), te = new HashMap<>();
      if (sp < 0) { tr.putAll(train); te.putAll(test); }
      else {
        Random rnd = new Random(1000 + sp);
        for (var e : pool.entrySet()) {
          List<double[]> l = new ArrayList<>(e.getValue()); Collections.shuffle(l, rnd);
          int k = nTrain.getOrDefault(e.getKey(), 0);
          if (k > 0) tr.put(e.getKey(), new ArrayList<>(l.subList(0, k)));
          if (l.size() > k) te.put(e.getKey(), new ArrayList<>(l.subList(k, l.size())));
        }
      }
      int nTe = te.values().stream().mapToInt(List::size).sum();
      List<double[]> res = grid.parallelStream().map(g -> {
        try {
          var s = (NumerosityReductionStrategy) g[0]; int w = (int) g[1], p = (int) g[2], a = (int) g[3];
          TextProcessor tp = new TextProcessor(); Params pr = new Params(w, p, a, 0.01, s);
          var tfidf = tp.computeTFIDF(tp.labeledSeries2WordBags(tr, pr));
          int ok = 0;
          for (var e : te.entrySet()) for (double[] x : e.getValue()) ok += tp.classify(e.getKey(), x, tfidf, pr);
          double cv = new SAXVSMCVErrorFunction(tr, 1, 0.01, s).valueAt(Point.at(w, p, a));
          return new double[] {cv, 1.0 - (double) ok / nTe};
        } catch (Exception ex) { throw new RuntimeException(ex); }
      }).collect(Collectors.toList());
      double minCv = res.stream().mapToDouble(r -> r[0]).min().getAsDouble();
      double atMin = res.stream().filter(r -> r[0] == minCv).mapToDouble(r -> r[1]).average().getAsDouble();
      double best = res.stream().mapToDouble(r -> r[1]).min().getAsDouble();
      System.out.printf(Locale.ROOT, "%s %s: min CV %.3f, test at min CV %.3f, best test %.3f%n", name, sp < 0 ? "official" : "split" + sp, minCv, atMin, best);
    }
  }
}
