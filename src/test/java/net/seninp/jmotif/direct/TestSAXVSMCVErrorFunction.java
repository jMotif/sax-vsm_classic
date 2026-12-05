package net.seninp.jmotif.direct;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.Test;
import net.seninp.jmotif.NaNHoles;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.util.UCRUtils;

/**
 * The incremental CV error equals the reference computation, which rebuilds the TF-IDF vectors for
 * every fold.
 */
public class TestSAXVSMCVErrorFunction {

  private static final String[] DATA = { "src/resources/data/cbf/CBF_TRAIN",
      "src/resources/data/Gun_Point/Gun_Point_TRAIN" };

  @Test
  public void testIncrementalEqualsReference() throws Exception {
    Random points = new Random(20261204L);
    int compared = 0;
    for (String file : DATA) {
      Map<String, List<double[]>> data = UCRUtils.readUCRData(file);
      int length = data.values().iterator().next().get(0).length;
      for (NumerosityReductionStrategy strategy : NumerosityReductionStrategy.values()) {
        for (int holdOut : new int[] { 1, 3 }) {
          for (int i = 0; i < 12; i++) {
            int w = 10 + points.nextInt(length - 10);
            int p = 2 + points.nextInt(Math.min(w, 20) - 1);
            int a = 2 + points.nextInt(17);
            Point point = Point.at(w, p, a);
            long seed = points.nextLong();
            SAXVSMCVErrorFunction incremental = new SAXVSMCVErrorFunction(data, holdOut, 0.01,
                strategy, new Random(seed));
            SAXVSMCVErrorFunction reference = new SAXVSMCVErrorFunction(data, holdOut, 0.01,
                strategy, new Random(seed));
            double expected = reference.valueAt(point, true);
            double actual = incremental.valueAt(point, false);
            assertEquals(file + " " + strategy + " hold out " + holdOut + " at " + point,
                Double.doubleToLongBits(expected), Double.doubleToLongBits(actual));
            compared++;
          }
        }
      }
    }
    assertEquals(2 * 3 * 2 * 12, compared);
  }

  @Test
  public void testConformancePoints() throws Exception {
    // the README operating points: CBF w60 p8 a6, Gun_Point w33 p17 a15
    Object[][] cases = { { DATA[0], 60, 8, 6 }, { DATA[1], 33, 17, 15 } };
    for (Object[] c : cases) {
      Map<String, List<double[]>> data = UCRUtils.readUCRData((String) c[0]);
      for (NumerosityReductionStrategy strategy : NumerosityReductionStrategy.values()) {
        Point point = Point.at((Integer) c[1], (Integer) c[2], (Integer) c[3]);
        SAXVSMCVErrorFunction f = new SAXVSMCVErrorFunction(data, 1, 0.01, strategy);
        double actual = f.valueAt(point);
        double expected = new SAXVSMCVErrorFunction(data, 1, 0.01, strategy).valueAt(point, true);
        assertEquals(c[0] + " " + strategy, Double.doubleToLongBits(expected),
            Double.doubleToLongBits(actual));
        assertTrue("near ties should be rare", f.fullFolds <= data.values().stream()
            .mapToInt(List::size).sum() / 10);
      }
    }
  }

  @Test
  public void testHoldOutBelowOneIsRejected() throws Exception {
    Map<String, List<double[]>> data = UCRUtils.readUCRData(DATA[1]);
    for (int holdOut : new int[] { 0, -1 }) {
      // valueAt used to loop forever: no series left the stack
      IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
          () -> new SAXVSMCVErrorFunction(data, holdOut, 0.01, NumerosityReductionStrategy.EXACT,
              new Random(1)));
      assertTrue(e.getMessage(), e.getMessage().contains("hold-out sample size " + holdOut));
    }
  }

  @Test
  public void testThresholdNotAboveZeroIsRejected() throws Exception {
    Map<String, List<double[]>> data = UCRUtils.readUCRData(DATA[1]);
    // threshold 0 used to be accepted: a flat window was divided by its zero SD
    // +Inf used to run: every window became zeros
    for (double t : new double[] { 0.0, -0.01, Double.NaN, Double.POSITIVE_INFINITY }) {
      IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
          () -> new SAXVSMCVErrorFunction(data, 1, t, NumerosityReductionStrategy.EXACT));
      assertEquals("SAX normalization threshold must be finite and > 0, got " + t, e.getMessage());
    }
    for (double t : new double[] { 0.01, Double.MAX_VALUE }) {
      double err = new SAXVSMCVErrorFunction(data, 1, t, NumerosityReductionStrategy.EXACT)
          .valueAt(Point.at(30, 4, 3));
      assertTrue(t + ": " + err, err >= 0 && err <= 1);
    }
  }

  @Test
  public void testInvalidPointIsRejected() throws Exception {
    // Gun_Point series have 150 points
    Map<String, List<double[]>> data = UCRUtils.readUCRData(DATA[1]);
    SAXVSMCVErrorFunction f = new SAXVSMCVErrorFunction(data, 1, 0.01,
        NumerosityReductionStrategy.EXACT);
    // the alphabet case used to return Double.MAX_VALUE, the window case an error of 1.0
    for (Point p : new Point[] { Point.at(30, 4, 21), Point.at(30, 4, 1), Point.at(151, 4, 3),
        Point.at(30, 0, 3) }) {
      assertThrows(p.toString(), IllegalArgumentException.class, () -> f.valueAt(p));
    }
  }

  @Test
  public void testPaaAboveWindow() {
    SAXVSMCVErrorFunction f = new SAXVSMCVErrorFunction(
        Map.of("1", List.of(new double[] { 1, 2, 3, 4 })), 1, 0.01,
        NumerosityReductionStrategy.EXACT);
    assertEquals(1.0, f.valueAt(Point.at(3, 4, 3)), 0.0);
  }

  /** Ruling 1: the CV error of data with NaN is that of their imputed copy. */
  @Test
  public void testNaNIsImputed() throws Exception {
    Map<String, List<double[]>> data = UCRUtils.readUCRData(DATA[0]);
    Map<String, List<double[]>> punched = NaNHoles.apply(data, false);
    Map<String, List<double[]>> filled = NaNHoles.apply(data, true);
    for (Point point : new Point[] { Point.at(30, 4, 3), Point.at(60, 8, 6), Point.at(15, 5, 4) }) {
      double expected = new SAXVSMCVErrorFunction(filled, 1, 0.01,
          NumerosityReductionStrategy.NONE, new Random(1)).valueAt(point);
      double actual = new SAXVSMCVErrorFunction(punched, 1, 0.01,
          NumerosityReductionStrategy.NONE, new Random(1)).valueAt(point);
      assertEquals(point.toString(), Double.doubleToLongBits(expected),
          Double.doubleToLongBits(actual));
    }
  }
}
