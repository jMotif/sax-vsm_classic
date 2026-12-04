package net.seninp.jmotif.direct;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import net.seninp.jmotif.SAXVSMEvaluator;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.text.Params;
import net.seninp.jmotif.text.TextProcessor;
import net.seninp.util.UCRUtils;

public class TestSAXVSMEnsemble {

  private static final String TRAIN = "src/resources/data/Gun_Point/Gun_Point_TRAIN";
  private static final String TEST = "src/resources/data/Gun_Point/Gun_Point_TEST";
  // the vote of the three points in testVoteOfSeveralPoints; the first alone errs on 2 of 150
  private static final double VOTE_OF_THREE = 0.0;

  @Test
  public void testOneMemberEqualsSingleClassifier() throws Exception {
    Map<String, List<double[]>> train = UCRUtils.readUCRData(TRAIN);
    Map<String, List<double[]>> test = UCRUtils.readUCRData(TEST);
    Params p = new Params(33, 17, 15, 0.01, NumerosityReductionStrategy.EXACT);
    TextProcessor tp = new TextProcessor();
    var tfidf = tp.computeTFIDF(tp.labeledSeries2WordBags(train, p));
    int ok = 0;
    int n = 0;
    for (var e : test.entrySet()) {
      for (double[] s : e.getValue()) {
        ok += tp.classify(e.getKey(), s, tfidf, p);
        n++;
      }
    }
    assertEquals(1.0 - (double) ok / n, SAXVSMDirectSampler.ensembleError(train, test, List.of(p)),
        1e-12);
  }

  @Test
  public void testVoteOfSeveralPoints() throws Exception {
    Map<String, List<double[]>> train = UCRUtils.readUCRData(TRAIN);
    Map<String, List<double[]>> test = UCRUtils.readUCRData(TEST);
    Params p = new Params(33, 17, 15, 0.01, NumerosityReductionStrategy.EXACT);
    List<Params> members = List.of(p, new Params(40, 10, 8, 0.01, NumerosityReductionStrategy.EXACT),
        new Params(25, 8, 5, 0.01, NumerosityReductionStrategy.NONE));
    assertEquals(VOTE_OF_THREE, SAXVSMDirectSampler.ensembleError(train, test, members), 1e-12);
    // repeating one member scales every sum alike, so the vote does not change
    assertEquals(SAXVSMDirectSampler.ensembleError(train, test, List.of(p)),
        SAXVSMDirectSampler.ensembleError(train, test, List.of(p, p, p)), 1e-12);
  }

  @Test
  public void testEdgeCases() throws Exception {
    Map<String, List<double[]>> train = UCRUtils.readUCRData(TRAIN);
    Map<String, List<double[]>> test = UCRUtils.readUCRData(TEST);
    Params p = new Params(33, 17, 15, 0.01, NumerosityReductionStrategy.EXACT);
    // no test or no training data: no error rate is defined
    assertThrows(IllegalArgumentException.class,
        () -> SAXVSMDirectSampler.ensembleError(train, Map.of(), List.of(p)));
    assertThrows(IllegalArgumentException.class,
        () -> SAXVSMDirectSampler.ensembleError(Map.of("1", List.of()), test, List.of(p)));
    assertThrows(IllegalArgumentException.class,
        () -> SAXVSMDirectSampler.ensembleError(Map.of(), test, List.of(p)));
    // no members: every sum is zero, and a series with all sums zero counts as misclassified
    assertEquals(1.0, SAXVSMDirectSampler.ensembleError(train, test, List.of()), 0.0);
  }

  @Test
  public void testUnseenTestClassCountsAsError() throws Exception {
    Map<String, List<double[]>> train = new HashMap<String, List<double[]>>(
        UCRUtils.readUCRData("src/resources/data/cbf/CBF_TRAIN"));
    Map<String, List<double[]>> test = UCRUtils.readUCRData("src/resources/data/cbf/CBF_TEST");
    train.remove("3");
    Params p = new Params(60, 8, 6, 0.01, NumerosityReductionStrategy.EXACT);
    double unseen = test.get("3").size() / 900.0;
    double vote = SAXVSMDirectSampler.ensembleError(train, test, List.of(p));
    assertTrue("vote error " + vote + " must count the class-3 series", vote >= unseen);
    // the one-member vote agrees with the single classifier, which counts them too
    assertEquals(SAXVSMEvaluator.evaluate(train, test, p).getError(), vote, 1e-12);
  }

  @Test
  public void testNearMinimum() {
    List<int[]> points = new ArrayList<int[]>();
    List<Double> values = new ArrayList<Double>();
    double[][] sampled = { { 30, 10, 5, 0.10 }, // the minimum
        { 30, 10, 5, 0.10 }, // the same point again: dropped
        { 40, 12, 6, 0.10 + 3.0 / 20 }, // exactly at the band edge: kept
        { 50, 12, 6, 0.10 + 3.0 / 20 + 0.001 }, // just outside: dropped
        { 10, 12, 6, 0.10 }, // PAA above the window: dropped
        { 20, 5, 3, 0.15 } }; // inside: kept
    for (double[] s : sampled) {
      points.add(new int[] { (int) s[0], (int) s[1], (int) s[2] });
      values.add(s[3]);
    }
    List<Params> m = SAXVSMDirectSampler.nearMinimum(points, values, 0.10, 3, 20,
        NumerosityReductionStrategy.MINDIST);
    assertEquals(3, m.size());
    assertEquals(30, m.get(0).getWindowSize());
    assertEquals(40, m.get(1).getWindowSize());
    assertEquals(20, m.get(2).getWindowSize());
    assertEquals(NumerosityReductionStrategy.MINDIST, m.get(2).getNrStrategy());
    // K = 0 keeps only the points at the minimum
    assertEquals(1, SAXVSMDirectSampler.nearMinimum(points, values, 0.10, 0, 20,
        NumerosityReductionStrategy.EXACT).size());
  }
}
