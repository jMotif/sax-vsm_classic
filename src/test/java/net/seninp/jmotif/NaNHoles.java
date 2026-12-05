package net.seninp.jmotif;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.TreeMap;

/**
 * Test data for NaN imputation: a data set with NaN at fixed places in every series ("punched")
 * and the same data set with those NaN filled by linear interpolation, written out here so the
 * tests do not depend on the code they check.
 */
public final class NaNHoles {

  private NaNHoles() {
  }

  /**
   * A copy of the series with NaN at 0-2 (leading), 40-43 (a run), 77 (one value) and the last
   * two places (trailing).
   *
   * @param series a series of at least 80 values.
   * @return the punched copy.
   */
  public static double[] punch(double[] series) {
    double[] res = series.clone();
    int n = res.length;
    for (int k : new int[] { 0, 1, 2, 40, 41, 42, 43, 77, n - 2, n - 1 }) {
      res[k] = Double.NaN;
    }
    return res;
  }

  /**
   * The punched series with its NaN filled: leading and trailing NaN take the nearest value, a
   * run between i0 and i1 takes x[i0] + (x[i1] - x[i0]) * (k - i0) / (i1 - i0).
   *
   * @param series the original series.
   * @return the punched series, imputed.
   */
  public static double[] filled(double[] series) {
    double[] res = punch(series);
    int n = res.length;
    res[0] = res[3];
    res[1] = res[3];
    res[2] = res[3];
    for (int k = 40; k <= 43; k++) {
      res[k] = res[39] + (res[44] - res[39]) * (double) (k - 39) / (double) (44 - 39);
    }
    res[77] = res[76] + (res[78] - res[76]) * (double) (77 - 76) / (double) (78 - 76);
    res[n - 2] = res[n - 3];
    res[n - 1] = res[n - 3];
    return res;
  }

  /**
   * Applies punch or filled to every series of a data set.
   *
   * @param data the series by class label.
   * @param fill false for punch, true for filled.
   * @return a new data set, classes in label order.
   */
  public static Map<String, List<double[]>> apply(Map<String, List<double[]>> data,
      boolean fill) {
    Map<String, List<double[]>> res = new LinkedHashMap<String, List<double[]>>();
    for (Entry<String, List<double[]>> e : new TreeMap<String, List<double[]>>(data).entrySet()) {
      List<double[]> series = new ArrayList<double[]>();
      for (double[] s : e.getValue()) {
        series.add(fill ? filled(s) : punch(s));
      }
      res.put(e.getKey(), series);
    }
    return res;
  }

  /**
   * Writes a data set as a UCR file: the label, then the values, one series per line.
   *
   * @param data the series by class label.
   * @return the file's path.
   * @throws IOException if the file cannot be written.
   */
  public static String write(Map<String, List<double[]>> data) throws IOException {
    List<String> lines = new ArrayList<String>();
    for (Entry<String, List<double[]>> e : data.entrySet()) {
      for (double[] s : e.getValue()) {
        StringBuilder sb = new StringBuilder(e.getKey());
        for (double v : s) {
          sb.append(' ').append(v);
        }
        lines.add(sb.toString());
      }
    }
    Path res = Files.createTempFile("sax-vsm-nan", ".txt");
    Files.write(res, lines, StandardCharsets.UTF_8);
    return res.toString();
  }
}
