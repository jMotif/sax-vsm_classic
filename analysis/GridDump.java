/*
 * Grid of SAX-VSM parameter points for one UCR 2018 data set: for each point, the leave-one-out
 * CV error, the test error, and two out-of-vocabulary rates (the share of word occurrences in a
 * held-out training series that no other training series has, and the share in the test series
 * that the training set never produced). Writes <dataset>_grid.csv to the current directory.
 * The grid: three strategies; 16 windows spaced geometrically from 10 to the series length; PAA
 * 5-75 (at most the window and min(L/2, 75)); alphabet 3-18. Points run in parallel.
 *
 *   java -cp ../target/sax-vsm-<version>-jar-with-dependencies.jar ../analysis/GridDump.java <UCRArchive_2018> <dataset>
 */
import java.io.*;
import java.util.*;
import java.util.stream.*;
import net.seninp.jmotif.direct.*;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.text.*;
import net.seninp.util.UCRUtils;
public class GridDump {
  public static void main(String[] args) throws Exception {
    ((ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger("ROOT")).setLevel(ch.qos.logback.classic.Level.WARN);
    String dir = args[0], name = args[1];
    var train = UCRUtils.readUCRData(dir + "/" + name + "/" + name + "_TRAIN.tsv");
    var test = UCRUtils.readUCRData(dir + "/" + name + "/" + name + "_TEST.tsv");
    int L = train.values().iterator().next().get(0).length, pmax = Math.max(5, Math.min(L / 2, 75));
    TreeSet<Integer> ws = new TreeSet<>();
    for (int i = 0; i < 16; i++) ws.add((int) Math.round(10 * Math.pow((double) L / 10, i / 15.0)));
    int[] ps = {5, 6, 8, 10, 12, 15, 17, 20, 25, 30, 40, 50, 75}, as = {3, 4, 5, 6, 8, 10, 12, 15, 18};
    List<Object[]> grid = new ArrayList<>();
    for (var s : NumerosityReductionStrategy.values()) for (int w : ws) for (int p : ps) for (int a : as)
      if (p <= w && p <= pmax) grid.add(new Object[] {s, w, p, a});
    List<String> lines = grid.parallelStream().map(g -> {
      try {
        var s = (NumerosityReductionStrategy) g[0]; int w = (int) g[1], p = (int) g[2], a = (int) g[3];
        TextProcessor tp = new TextProcessor();
        Params pr = new Params(w, p, a, 0.01, s);
        Map<String, WordBag> cls = new HashMap<>();
        List<WordBag> trBags = new ArrayList<>();
        Map<String, Integer> total = new HashMap<>();
        for (var e : train.entrySet()) for (double[] x : e.getValue()) {
          WordBag b = tp.seriesToWordBag("s", x, pr); trBags.add(b);
          cls.computeIfAbsent(e.getKey(), k -> new WordBag(k)).mergeWith(b);
          b.getWords().forEach((k, v) -> total.merge(k, v, Integer::sum));
        }
        var tfidf = tp.computeTFIDF(cls.values());
        // held-out OOV: occurrences of a series word that no other training series has
        long looOov = 0, looAll = 0;
        for (WordBag b : trBags) for (var e : b.getWords().entrySet()) { looAll += e.getValue(); if (total.get(e.getKey()) - e.getValue() == 0) looOov += e.getValue(); }
        long tOov = 0, tAll = 0; int ok = 0, n = 0;
        for (var e : test.entrySet()) for (double[] x : e.getValue()) {
          WordBag b = tp.seriesToWordBag("t", x, pr);
          for (var we : b.getWords().entrySet()) { tAll += we.getValue(); if (!total.containsKey(we.getKey())) tOov += we.getValue(); }
          ok += tp.classify(e.getKey(), b, tfidf); n++;
        }
        double cv = new SAXVSMCVErrorFunction(train, 1, 0.01, s).valueAt(Point.at(w, p, a));
        return String.format(Locale.ROOT, "%s,%d,%d,%d,%.5f,%.5f,%.5f,%.5f,%d", s, w, p, a, cv, 1.0 - (double) ok / n,
          (double) looOov / looAll, (double) tOov / tAll, total.size());
      } catch (Exception ex) { throw new RuntimeException(ex); }
    }).collect(Collectors.toList());
    try (PrintWriter out = new PrintWriter(name + "_grid.csv")) {
      out.println("strategy,w,p,a,cv,test,loo_oov,test_oov,vocab");
      lines.forEach(out::println);
    }
    System.out.println(name + ": " + lines.size() + " points");
  }
}
