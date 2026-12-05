package net.seninp.jmotif.direct;

import java.util.ArrayList;
import java.util.List;
import net.seninp.jmotif.UnknownArgumentValidator;
import net.seninp.jmotif.sax.alphabet.NormalAlphabet;
import com.beust.jcommander.Parameter;

/**
 * This implements a classifier.
 * 
 * The direct code was taken from JCOOL (Java COntinuous Optimization Library), and altered for
 * SAX-VSM needs.
 * 
 * @see <a href="https://github.com/dhonza/JCOOL/wiki">https://github.com/dhonza/JCOOL/wiki</a>
 * 
 */
public class SAXVSMDirectSamplerParams {

  //
  // -train src/resources/data/cbf/CBF_TRAIN -test src/resources/data/cbf/CBF_TEST -wmin 10 -wmax
  // 120 -pmin 3 -pmax 10 -amin 2 -amax 10 --hold_out 1 -i 3
  //

  // general setup
  //
  @Parameter(validateWith = UnknownArgumentValidator.class)
  public List<String> parameters = new ArrayList<String>();

  @Parameter(names = { "--help", "-h" }, help = true, description = "Print this usage text")
  public boolean help;

  // datasets
  //
  @Parameter(names = { "--train_data", "-train" }, required = true,
      description = "The input file name")
  public static String TRAIN_FILE;

  @Parameter(names = { "--test_data", "-test" }, required = true,
      description = "The input file name")
  public static String TEST_FILE;

  // discretization parameter ranges
  //
  @Parameter(names = { "--window_size_min", "-wmin" }, description = "min SAX sliding window size")
  public static int SAX_WINDOW_SIZE_MIN = 10;

  @Parameter(names = { "--window_size_max", "-wmax" }, description = "max SAX sliding window size")
  public static int SAX_WINDOW_SIZE_MAX = 100;

  @Parameter(names = { "--word_size_min", "-pmin" }, description = "min SAX PAA word size")
  public static int SAX_PAA_SIZE_MIN = 3;

  @Parameter(names = { "--word_size_max", "-pmax" }, description = "max SAX PAA word size")
  public static int SAX_PAA_SIZE_MAX = 10;

  @Parameter(names = { "--alphabet_size_min", "-amin" }, description = "min SAX alphabet size")
  public static int SAX_ALPHABET_SIZE_MIN = 3;

  @Parameter(names = { "--alphabet_size_max", "-amax" }, description = "max SAX alphabet size")
  public static int SAX_ALPHABET_SIZE_MAX = 5;

  @Parameter(names = "--threshold", description = "SAX normalization threshold, finite and above 0")
  public static double SAX_NORM_THRESHOLD = 0.01;

  @Parameter(names = "--hold_out", description = "CV hold out number")
  public static int HOLD_OUT_NUM = 1;

  @Parameter(names = "--seed", description = "seed of the random order that splits the training "
      + "series into hold-out folds; drawn at random and printed when not given")
  public static Long SEED;

  @Parameter(names = { "--iter", "-i" }, description = "max allowed iterations")
  public static int ITERATIONS_NUM = 1;

  @Parameter(names = { "--break", "-b" }, description = "iteration halt threshold: stop when "
      + "the CV error improves by less than this for three iterations in a row")
  public static double ITERATIONS_BREAK_THRESHOLD = 0.001;

  @Parameter(names = "--ensemble", description = "also classify the test data by a vote of every "
      + "sampled parameter point whose CV error is within K/n of the minimum (n training series), "
      + "summing their class cosines; off when negative")
  public static int ENSEMBLE_STEPS = -1;

  /**
   * Checks the search box and the hold-out size. A PAA range that reaches above the window range
   * is allowed: the CV error function gives such points the error 1.0.
   * 
   * @param seriesLength the length of the shortest series.
   * @throws IllegalArgumentException naming the first bad option.
   */
  static void validate(int seriesLength) {
    range("window size", "-wmin", SAX_WINDOW_SIZE_MIN, "-wmax", SAX_WINDOW_SIZE_MAX, 2,
        seriesLength, "the series length, " + seriesLength);
    range("PAA size", "-pmin", SAX_PAA_SIZE_MIN, "-pmax", SAX_PAA_SIZE_MAX, 1,
        Integer.MAX_VALUE, "");
    if (SAX_PAA_SIZE_MIN > SAX_WINDOW_SIZE_MAX) {
      throw new IllegalArgumentException("-pmin " + SAX_PAA_SIZE_MIN + " must not exceed -wmax "
          + SAX_WINDOW_SIZE_MAX + ": the PAA size cannot exceed the window size");
    }
    int maxAlphabet = new NormalAlphabet().getMaxSize();
    range("alphabet size", "-amin", SAX_ALPHABET_SIZE_MIN, "-amax", SAX_ALPHABET_SIZE_MAX, 2,
        maxAlphabet, String.valueOf(maxAlphabet));
    // !(t > 0) rather than t <= 0, so that NaN is rejected too
    if (!(SAX_NORM_THRESHOLD > 0) || Double.isInfinite(SAX_NORM_THRESHOLD)) {
      throw new IllegalArgumentException("--threshold: the normalization threshold must be "
          + "finite and > 0, got " + SAX_NORM_THRESHOLD);
    }
    if (HOLD_OUT_NUM < 1) {
      throw new IllegalArgumentException("--hold_out " + HOLD_OUT_NUM + " must be at least 1");
    }
  }

  private static void range(String what, String minName, int min, String maxName, int max,
      int lowest, int highest, String highestText) {
    if (min < lowest) {
      throw new IllegalArgumentException(
          minName + " " + min + ": the " + what + " must be at least " + lowest);
    }
    if (max > highest) {
      throw new IllegalArgumentException(
          maxName + " " + max + ": the " + what + " must be at most " + highestText);
    }
    if (min > max) {
      throw new IllegalArgumentException(
          minName + " " + min + " must not exceed " + maxName + " " + max);
    }
  }

}
