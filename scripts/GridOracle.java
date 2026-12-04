/*
 * Test error and leave-one-out CV error over a parameter grid, for one UCR 2018 data set.
 *
 * The test error is an oracle: the classifier never sees the test split, so the best grid
 * point bounds what parameter selection could reach. Comparing it with the test error at the
 * lowest-CV points shows whether CV finds parameters that generalize. Run from the repository
 * root after building the fat jar (mvn -Psingle -DskipTests package):
 *
 *   java -cp target/sax-vsm-<version>-jar-with-dependencies.jar scripts/GridOracle.java \
 *       <UCRArchive_2018> <dataset> <archival error>
 *
 * Grid: the three strategies; 16 windows spaced geometrically from 10 to the series length;
 * PAA 5-75 (at most the window and min(L/2, 75)); alphabet 3-18. Points run in parallel.
 */
import java.util.*;
import java.util.stream.*;
import net.seninp.jmotif.direct.*;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.text.*;
import net.seninp.util.UCRUtils;
public class GridOracle {
  record R(String s, int w, int p, int a, double test, double cv) {}
  public static void main(String[] args) throws Exception {
    ((ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger("ROOT")).setLevel(ch.qos.logback.classic.Level.WARN);
    String dir = args[0], name = args[1]; double archival = Double.parseDouble(args[2]);
    var train = UCRUtils.readUCRData(dir + "/" + name + "/" + name + "_TRAIN.tsv");
    var test = UCRUtils.readUCRData(dir + "/" + name + "/" + name + "_TEST.tsv");
    int L = train.values().iterator().next().get(0).length, pmax = Math.max(5, Math.min(L / 2, 75));
    int nTest = test.values().stream().mapToInt(List::size).sum();
    TreeSet<Integer> ws = new TreeSet<>();
    for (int i = 0; i < 16; i++) ws.add((int) Math.round(10 * Math.pow((double) L / 10, i / 15.0)));
    int[] ps = {5, 6, 8, 10, 12, 15, 17, 20, 25, 30, 40, 50, 75}, as = {3, 4, 5, 6, 8, 10, 12, 15, 18};
    List<Object[]> grid = new ArrayList<>();
    for (var s : NumerosityReductionStrategy.values()) for (int w : ws) for (int p : ps) for (int a : as)
      if (p <= w && p <= pmax) grid.add(new Object[] {s, w, p, a});
    List<R> res = grid.parallelStream().map(g -> {
      try {
        var s = (NumerosityReductionStrategy) g[0]; int w = (int) g[1], p = (int) g[2], a = (int) g[3];
        TextProcessor tp = new TextProcessor();
        Params pr = new Params(w, p, a, 0.01, s);
        var tfidf = tp.computeTFIDF(tp.labeledSeries2WordBags(train, pr));
        int ok = 0;
        for (var e : test.entrySet()) for (double[] x : e.getValue()) ok += tp.classify(e.getKey(), x, tfidf, pr);
        double cv = new SAXVSMCVErrorFunction(train, 1, 0.01, s).valueAt(Point.at(w, p, a));
        return new R(s.toString(), w, p, a, 1.0 - (double) ok / nTest, cv);
      } catch (Exception ex) { throw new RuntimeException(ex); }
    }).collect(Collectors.toList());
    R bestTest = res.stream().min(Comparator.comparingDouble(R::test)).get();
    double minCv = res.stream().mapToDouble(R::cv).min().getAsDouble();
    List<R> cvMin = res.stream().filter(r -> r.cv() == minCv).collect(Collectors.toList());
    DoubleSummaryStatistics atCvMin = cvMin.stream().mapToDouble(R::test).summaryStatistics();
    long beat = res.stream().filter(r -> r.test() <= archival + 1e-9).count();
    System.out.printf("%s: grid %d, archival %.4f | best test %.4f at %s %d %d %d (cv %.4f) | min cv %.4f at %d points, their test %.4f-%.4f (mean %.4f) | points <= archival: %d%n",
      name, res.size(), archival, bestTest.test(), bestTest.s(), bestTest.w(), bestTest.p(), bestTest.a(), bestTest.cv(), minCv, cvMin.size(), atCvMin.getMin(), atCvMin.getMax(), atCvMin.getAverage(), beat);
  }
}
