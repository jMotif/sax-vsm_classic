package net.seninp.jmotif.text;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * TextProcessor.interpolateNaN, now a deprecated delegate to jmotif-sax 2.1.0's
 * TSProcessor.interpolateNaN. The expected values are those of jmotif-sax, jmotif-R and saxpy,
 * compared bit for bit.
 */
public class TestInterpolateNaN {

  private static final double NAN = Double.NaN;

  private static void assertBits(double[] expected, double[] actual) {
    assertEquals(expected.length, actual.length);
    for (int i = 0; i < expected.length; i++) {
      assertEquals("at " + i, Double.doubleToRawLongBits(expected[i]),
          Double.doubleToRawLongBits(actual[i]));
    }
  }

  @Test
  public void testInteriorRunsMatchTheSharedFormula() {
    assertBits(new double[] { 1.36, 0.3480000000000001, -0.6639999999999999, -1.6760000000000004,
        -2.6879999999999997, -3.7 },
        TextProcessor.interpolateNaN(new double[] { 1.36, NAN, NAN, NAN, NAN, -3.7 }));
    assertBits(new double[] { 16.64, 10.746666666666666, 4.8533333333333335, -1.04 },
        TextProcessor.interpolateNaN(new double[] { 16.64, NAN, NAN, -1.04 }));
  }

  @Test
  public void testLeadingAndTrailingTakeTheNearestValue() {
    assertBits(new double[] { 2.5, 2.5, 2.5, 3.0, 3.0 },
        TextProcessor.interpolateNaN(new double[] { NAN, NAN, 2.5, 3.0, NAN }));
    assertBits(new double[] { 7.0, 7.0, 7.0 },
        TextProcessor.interpolateNaN(new double[] { NAN, 7.0, NAN }));
  }

  @Test
  public void testInputIsNotModifiedAndInfinityIsRejected() {
    double[] series = { 1.0, NAN, Double.POSITIVE_INFINITY, NAN, Double.NEGATIVE_INFINITY };
    double[] copy = series.clone();
    // ruling 32, as jmotif-sax 2.1.0, jmotif-R 1.4.0 and saxpy 2.2.0; the local copy kept +Inf
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> TextProcessor.interpolateNaN(series));
    assertEquals("series must be finite, got Inf at index 2", e.getMessage());
    assertBits(copy, series);
    double[] clean = { 0.5, -1.0, 2.0 };
    double[] cleanRes = TextProcessor.interpolateNaN(clean);
    assertArrayEquals(clean, cleanRes, 0);
    assertTrue("a new array", clean != cleanRes);
  }


  @Test
  public void testAllNaNIsAnError() {
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> TextProcessor.interpolateNaN(new double[] { NAN, NAN, NAN }));
    assertEquals("unable to impute NaN: all 3 values of the series are NaN", e.getMessage());
    assertEquals(0, TextProcessor.interpolateNaN(new double[0]).length);
  }
}
