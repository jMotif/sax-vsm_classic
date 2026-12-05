package net.seninp.jmotif;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.text.Params;
import net.seninp.util.UCRUtils;

public class TestSAXVSMEvaluator {

  private static final String CBF_TRAIN = "src/resources/data/cbf/CBF_TRAIN";
  private static final String CBF_TEST = "src/resources/data/cbf/CBF_TEST";
  private static final Params CBF_PARAMS = new Params(60, 8, 6, 0.01,
      NumerosityReductionStrategy.EXACT);

  private static Map<String, List<double[]>> without(Map<String, List<double[]>> data,
      String label) {
    Map<String, List<double[]>> res = new HashMap<String, List<double[]>>(data);
    res.remove(label);
    return res;
  }

  @Test
  public void testTestClassMissingFromTrainingCountsAsError() throws Exception {
    Map<String, List<double[]>> train = UCRUtils.readUCRData(CBF_TRAIN);
    Map<String, List<double[]>> test = UCRUtils.readUCRData(CBF_TEST);
    int unseen = test.get("3").size();
    SAXVSMEvaluator.Result r = SAXVSMEvaluator.evaluate(without(train, "3"), test, CBF_PARAMS);
    assertEquals("every test series is counted", 900, r.getTotal());
    assertTrue("the " + unseen + " class-3 series are errors", r.getCorrect() <= 900 - unseen);
    assertTrue(r.getError() >= unseen / 900.0);
  }

  @Test
  public void testTrainingClassMissingFromTest() throws Exception {
    Map<String, List<double[]>> train = UCRUtils.readUCRData(CBF_TRAIN);
    Map<String, List<double[]>> test = without(UCRUtils.readUCRData(CBF_TEST), "3");
    // used to throw NullPointerException
    SAXVSMEvaluator.Result r = SAXVSMEvaluator.evaluate(train, test, CBF_PARAMS);
    assertEquals(test.get("1").size() + test.get("2").size(), r.getTotal());
    // with all three classes CBF is classified without error at these parameters
    assertEquals(r.getTotal(), r.getCorrect());
  }

  @Test
  public void testParametersAreValidated() throws Exception {
    Map<String, List<double[]>> train = UCRUtils.readUCRData(CBF_TRAIN);
    Map<String, List<double[]>> test = UCRUtils.readUCRData(CBF_TEST);
    Object[][] cases = { { 129, 8, 6, 0.01, "SAX window size 129" },
        { 1, 1, 6, 0.01, "SAX window size 1" }, { 60, 61, 6, 0.01, "SAX PAA size 61" },
        { 60, 0, 6, 0.01, "SAX PAA size 0" }, { 60, 8, 1, 0.01, "SAX alphabet size 1" },
        { 60, 8, 21, 0.01, "SAX alphabet size 21" },
        { 60, 8, 6, 0.0, "SAX normalization threshold must be finite and > 0, got 0.0" },
        { 60, 8, 6, -0.01, "SAX normalization threshold must be finite and > 0, got -0.01" },
        { 60, 8, 6, -0.5, "SAX normalization threshold must be finite and > 0, got -0.5" },
        { 60, 8, 6, Double.NaN, "SAX normalization threshold must be finite and > 0, got NaN" },
        // +Inf used to run: every window became zeros, one word per series
        { 60, 8, 6, Double.POSITIVE_INFINITY,
            "SAX normalization threshold must be finite and > 0, got Infinity" } };
    for (Object[] c : cases) {
      Params p = new Params((Integer) c[0], (Integer) c[1], (Integer) c[2], (Double) c[3],
          NumerosityReductionStrategy.EXACT);
      IllegalArgumentException e = assertThrows(p.toString(), IllegalArgumentException.class,
          () -> SAXVSMEvaluator.evaluate(train, test, p));
      assertTrue(e.getMessage(), e.getMessage().startsWith((String) c[4]));
    }
    // the bounds themselves are accepted: a window spanning the whole series, a PAA size equal to
    // the window, the largest alphabet
    for (Params p : new Params[] { new Params(128, 8, 6, 0.01, NumerosityReductionStrategy.EXACT),
        new Params(2, 2, 2, 0.01, NumerosityReductionStrategy.EXACT),
        new Params(60, 8, 20, 0.01, NumerosityReductionStrategy.EXACT) }) {
      assertEquals(p.toString(), 900, SAXVSMEvaluator.evaluate(train, test, p).getTotal());
    }
  }

  @Test
  public void testEmptyDataIsRejected() throws Exception {
    Map<String, List<double[]>> data = UCRUtils.readUCRData(CBF_TRAIN);
    // no accuracy is defined; the empty test set used to give accuracy 0
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> SAXVSMEvaluator.evaluate(data, Map.of(), CBF_PARAMS));
    assertEquals("the test data hold no series", e.getMessage());
    e = assertThrows(IllegalArgumentException.class,
        () -> SAXVSMEvaluator.evaluate(Map.of("1", List.of()), data, CBF_PARAMS));
    assertEquals("the training data hold no series", e.getMessage());
  }

  /**
   * Ruling 1: evaluate imputes NaN in the training and the test series, so data with NaN give
   * the result of their imputed copy.
   */
  @Test
  public void testNaNIsImputed() throws Exception {
    Map<String, List<double[]>> train = UCRUtils.readUCRData(CBF_TRAIN);
    Map<String, List<double[]>> test = UCRUtils.readUCRData(CBF_TEST);
    for (Params p : new Params[] { CBF_PARAMS,
        new Params(20, 4, 3, 0.01, NumerosityReductionStrategy.NONE) }) {
      SAXVSMEvaluator.Result filled = SAXVSMEvaluator.evaluate(NaNHoles.apply(train, true),
          NaNHoles.apply(test, true), p);
      SAXVSMEvaluator.Result punched = SAXVSMEvaluator.evaluate(NaNHoles.apply(train, false),
          NaNHoles.apply(test, false), p);
      assertEquals(p.toString(), filled.getTotal(), punched.getTotal());
      assertEquals(p.toString(), filled.getCorrect(), punched.getCorrect());
    }
  }
}
