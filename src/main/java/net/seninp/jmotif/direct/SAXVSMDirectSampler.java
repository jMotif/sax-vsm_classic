package net.seninp.jmotif.direct;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.Random;
import net.seninp.jmotif.SAXVSMEvaluator;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.sax.SAXProcessor;
import net.seninp.jmotif.text.Params;
import net.seninp.jmotif.text.TextProcessor;
import net.seninp.jmotif.text.WordBag;
import net.seninp.util.StackTrace;
import net.seninp.util.UCRUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.beust.jcommander.JCommander;
import com.beust.jcommander.ParameterException;

/**
 * Implements a cross-validation DIRECT-based procedure for SAX-VSM parameters optimization.
 * 
 * The direct code was taken from JCOOL (Java COntinuous Optimization Library), and altered for
 * SAX-VSM needs.
 * 
 * @see <a href="https://github.com/dhonza/JCOOL/wiki">https://github.com/dhonza/JCOOL/wiki</a>
 * 
 */
public class SAXVSMDirectSampler {

  // the number formatter
  private static final DecimalFormatSymbols otherSymbols = new DecimalFormatSymbols(Locale.US);
  private static DecimalFormat fmt = new DecimalFormat("0.00###", otherSymbols);

  // array with all rectangle centerpoints
  private static ArrayList<Double[]> centerPoints;

  // array with all rectangle side lengths in each dimension
  private static ArrayList<Double[]> lengthsSide;

  // array with distances from center points to the vertices
  private static ArrayList<Double> diagonalLength;

  // array vector of all different distances, sorted
  private static ArrayList<Double> differentDiagonalLength;

  // array vector of minimum function value for each distance
  private static double[] diagonalsMinFunc;

  // array with function values
  private static ArrayList<Double> functionValues;

  // array used to track sampled points and function values
  private static ArrayList<ValuePointColored> coordinates;
  private static HashMap<String, Double> functionHash;

  private static final double precision = 1E-16;
  private static int b = 0;
  private static double[] resultMinimum;

  private static int sampledPoints;
  private static int rectangleCounter;
  private static int indexPotentialBestRec;
  private static double minFunctionValue;

  // init bounds
  //
  private static int dimensions = 3;

  private static SAXVSMCVErrorFunction function;

  // static block - we instantiate the logger
  //
  private static final Logger consoleLogger = LoggerFactory.getLogger(SAXVSMDirectSampler.class);

  private static final String COMMA = ", ";
  private static final String CR = "\n";
  private static final int ITERATION_DELTA_THRESHOLD = 3;

  // the global minimum point
  private static ValuePointColored minimum = ValuePointColored.at(Point.at(0),
      Double.POSITIVE_INFINITY, false);

  private static int[] upperBounds;
  private static int[] lowerBounds;

  private static Map<String, List<double[]>> trainData;
  private static Map<String, List<double[]>> testData;

  private static TextProcessor tp = new TextProcessor();

  // the vote members of the last sample() call, when --ensemble is on
  private static List<Params> ensembleMembers = new ArrayList<Params>();

  // seeds the hold-out order of every strategy's CV function
  private static long cvSeed;

  public static void main(String[] args) throws Exception {

    try {

      SAXVSMDirectSamplerParams params = new SAXVSMDirectSamplerParams();
      JCommander jct = new JCommander(params);
      // an argument that starts with @ is taken literally, not read as a file of arguments
      jct.setExpandAtSign(false);

      if (0 == args.length) {
        jct.usage();
        System.exit(-10);
      }
      
      jct.parse(args);
      if (params.help) {
        jct.usage();
        return;
      }
      cvSeed = null == SAXVSMDirectSamplerParams.SEED ? new Random().nextLong()
          : SAXVSMDirectSamplerParams.SEED;

      StringBuffer sb = new StringBuffer(1024);
      sb.append("SAX-VSM DiRect Sampler").append(CR);
      sb.append("parameters:").append(CR);

      sb.append("  train data: ").append(SAXVSMDirectSamplerParams.TRAIN_FILE).append(CR);
      sb.append("  test data: ").append(SAXVSMDirectSamplerParams.TEST_FILE).append(CR);
      sb.append("  SAX sliding window sizes: ").append("[")
          .append(SAXVSMDirectSamplerParams.SAX_WINDOW_SIZE_MIN).append(" - ")
          .append(SAXVSMDirectSamplerParams.SAX_WINDOW_SIZE_MAX).append("]").append(CR);
      sb.append("  SAX PAA sizes: ").append("[").append(SAXVSMDirectSamplerParams.SAX_PAA_SIZE_MIN)
          .append(" - ").append(SAXVSMDirectSamplerParams.SAX_PAA_SIZE_MAX).append("]").append(CR);
      sb.append("  SAX alphabet sizes: ").append("[")
          .append(SAXVSMDirectSamplerParams.SAX_ALPHABET_SIZE_MIN).append(" - ")
          .append(SAXVSMDirectSamplerParams.SAX_ALPHABET_SIZE_MAX).append("]").append(CR);

      sb.append("  SAX normalization threshold: ")
          .append(SAXVSMDirectSamplerParams.SAX_NORM_THRESHOLD).append(CR);

      sb.append("  CV hold out: ").append(SAXVSMDirectSamplerParams.HOLD_OUT_NUM).append(CR);
      sb.append("  CV seed: ").append(cvSeed).append(CR);
      sb.append("  max Iterations: ").append(SAXVSMDirectSamplerParams.ITERATIONS_NUM).append(CR);

      sb.append("  Iteration halt threshold: ")
          .append(SAXVSMDirectSamplerParams.ITERATIONS_BREAK_THRESHOLD).append(CR);
      if (SAXVSMDirectSamplerParams.ENSEMBLE_STEPS >= 0) {
        sb.append("  Ensemble: points within ").append(SAXVSMDirectSamplerParams.ENSEMBLE_STEPS)
            .append("/n of the minimal CV error").append(CR);
      }
      consoleLogger.info(sb.toString());

      trainData = UCRUtils.readUCRData(SAXVSMDirectSamplerParams.TRAIN_FILE);
      consoleLogger.info("trainData classes: " + trainData.size() + ", series length: "
          + trainData.entrySet().iterator().next().getValue().get(0).length);
      for (Entry<String, List<double[]>> e : trainData.entrySet()) {
        consoleLogger.info(" training class: " + e.getKey() + " series: " + e.getValue().size());
      }

      testData = UCRUtils.readUCRData(SAXVSMDirectSamplerParams.TEST_FILE);
      consoleLogger.info("testData classes: " + testData.size() + ", series length: "
          + testData.entrySet().iterator().next().getValue().get(0).length);
      for (Entry<String, List<double[]>> e : testData.entrySet()) {
        consoleLogger.info(" test class: " + e.getKey() + " series: " + e.getValue().size());
      }

    }
    catch (ParameterException e) {
      // an unknown option or an option value that does not parse: one line, no stack trace
      System.err.println("Error: " + e.getMessage());
      System.exit(-10);
    }
    catch (Exception e) {
      System.err.println("There was an error...." + StackTrace.toString(e));
      System.exit(-10);
    }
    try {
      // a series of NaN only cannot be imputed: one Error: line, as for a bad parameter
      SAXVSMEvaluator.requireImputable(trainData, "training",
          SAXVSMDirectSamplerParams.TRAIN_FILE);
      SAXVSMEvaluator.requireImputable(testData, "test", SAXVSMDirectSamplerParams.TEST_FILE);
      SAXVSMDirectSamplerParams.validate(
          Math.min(Params.shortestSeries(trainData), Params.shortestSeries(testData)));
    }
    catch (IllegalArgumentException e) {
      System.err.println("Error: " + e.getMessage());
      System.exit(-10);
    }

    long start = System.currentTimeMillis();

    lowerBounds = new int[] { SAXVSMDirectSamplerParams.SAX_WINDOW_SIZE_MIN,
        SAXVSMDirectSamplerParams.SAX_PAA_SIZE_MIN,
        SAXVSMDirectSamplerParams.SAX_ALPHABET_SIZE_MIN };

    upperBounds = new int[] { SAXVSMDirectSamplerParams.SAX_WINDOW_SIZE_MAX,
        SAXVSMDirectSamplerParams.SAX_PAA_SIZE_MAX,
        SAXVSMDirectSamplerParams.SAX_ALPHABET_SIZE_MAX };

    consoleLogger.info(
        "running sampling for " + NumerosityReductionStrategy.MINDIST.toString() + " strategy...");
    Params classicParams = sample(NumerosityReductionStrategy.MINDIST);
    List<Params> classicMembers = ensembleMembers;

    consoleLogger.info(
        "running sampling for " + NumerosityReductionStrategy.EXACT.toString() + " strategy...");
    Params exactParams = sample(NumerosityReductionStrategy.EXACT);
    List<Params> exactMembers = ensembleMembers;

    consoleLogger.info(
        "running sampling for " + NumerosityReductionStrategy.NONE.toString() + " strategy...");
    Params noredParams = sample(NumerosityReductionStrategy.NONE);
    List<Params> noredMembers = ensembleMembers;
    long finish = System.currentTimeMillis();

    classify(classicParams);
    classify(exactParams);
    classify(noredParams);

    if (SAXVSMDirectSamplerParams.ENSEMBLE_STEPS >= 0) {
      classifyEnsemble(classicParams, classicMembers);
      classifyEnsemble(exactParams, exactMembers);
      classifyEnsemble(noredParams, noredMembers);
    }

    consoleLogger
        .info("all done in # " + Long.valueOf(finish - start).toString()
            + " ms; that is " + SAXProcessor.timeToString(start, finish));
  }

  private static void classify(Params params) throws Exception {
    SAXVSMEvaluator.Result result = SAXVSMEvaluator.evaluate(trainData, testData, params);
    double accuracy = result.getAccuracy();
    double error = result.getError();

    // report results
    consoleLogger.info("classification results: " + toLogStr(params, accuracy, error));
    System.out.println(toParserString(params, accuracy, error));

  }

  /**
   * The vote members: every distinct (window, PAA, alphabet) point with PAA at most the window
   * whose CV error is within steps/n of the minimum, in the order they were sampled.
   * 
   * @param points the sampled points as {window, PAA, alphabet}.
   * @param values their CV errors, in the same order.
   * @param minimum the minimal CV error.
   * @param steps K, the width of the band in units of 1/n.
   * @param n the number of training series.
   * @param strategy the numerosity reduction strategy of the members.
   * @return the members.
   */
  static List<Params> nearMinimum(List<int[]> points, List<Double> values, double minimum,
      int steps, int n, NumerosityReductionStrategy strategy) {
    List<Params> members = new ArrayList<Params>();
    double limit = minimum + steps / (double) n + 1e-9;
    HashSet<String> seen = new HashSet<String>();
    for (int i = 0; i < values.size(); i++) {
      int[] p = points.get(i);
      if (values.get(i) <= limit && p[1] <= p[0] && seen.add(Arrays.toString(p))) {
        members.add(new Params(p[0], p[1], p[2], SAXVSMDirectSamplerParams.SAX_NORM_THRESHOLD,
            strategy, values.get(i)));
      }
    }
    return members;
  }

  /**
   * Classifies the test data by a vote of the given parameter points and prints the result in the
   * parser format, prefixed with "##ensemble" and followed by the number of members.
   */
  private static void classifyEnsemble(Params best, List<Params> members) throws Exception {
    double error = ensembleError(trainData, testData, members);
    consoleLogger.info("ensemble of " + members.size() + " points: "
        + toLogStr(best, 1.0d - error, error));
    System.out.println("##ensemble " + toParserString(best, 1.0d - error, error).substring(1)
        + COMMA + members.size());
  }

  /**
   * The test error of a vote: each test series goes to the class with the largest sum of cosine
   * similarities over all members. A series whose sums are all zero counts as misclassified. A
   * tie between non-zero sums goes to the first tied label in sorted order; TextProcessor.classify
   * instead counts a series as misclassified when all its cosines are equal, so a one-member vote
   * can differ from the single classifier on ties. A test series whose label does not occur in
   * the training data counts as misclassified: the vote can only pick a training label.
   * 
   * @param train the training data.
   * @param test the test data.
   * @param members the parameter points that vote.
   * @return the test error.
   * @throws IllegalArgumentException if either data set holds no series.
   * @throws Exception if SAX fails.
   */
  static double ensembleError(Map<String, List<double[]>> train,
      Map<String, List<double[]>> test, List<Params> members) throws Exception {
    SAXVSMEvaluator.requireSeries(train, "training");
    SAXVSMEvaluator.requireSeries(test, "test");
    List<String> labels = new ArrayList<String>(train.keySet());
    Collections.sort(labels);
    List<String> testLabels = new ArrayList<String>(test.keySet());
    Collections.sort(testLabels);
    List<String> truth = new ArrayList<String>();
    List<double[]> series = new ArrayList<double[]>();
    for (String label : testLabels) {
      for (double[] s : test.get(label)) {
        truth.add(label);
        series.add(s);
      }
    }
    double[][] sums = new double[series.size()][labels.size()];
    for (Params member : members) {
      HashMap<String, HashMap<String, Double>> tfidf = tp
          .computeTFIDF(tp.labeledSeries2WordBags(train, member));
      for (int i = 0; i < series.size(); i++) {
        WordBag bag = tp.seriesToWordBag("test", series.get(i), member);
        for (int k = 0; k < labels.size(); k++) {
          sums[i][k] += tp.cosineSimilarity(bag, tfidf.get(labels.get(k)));
        }
      }
    }
    int wrong = 0;
    for (int i = 0; i < series.size(); i++) {
      int best = 0;
      for (int k = 1; k < labels.size(); k++) {
        if (sums[i][k] > sums[i][best]) {
          best = k;
        }
      }
      if (!(sums[i][best] > 0) || !labels.get(best).equals(truth.get(i))) {
        wrong++;
      }
    }
    return (double) wrong / series.size();
  }

  private static Params sample(NumerosityReductionStrategy strategy) {

    // instantiate the target function
    //
    function = new SAXVSMCVErrorFunction(trainData, SAXVSMDirectSamplerParams.HOLD_OUT_NUM,
        SAXVSMDirectSamplerParams.SAX_NORM_THRESHOLD, strategy, new Random(cvSeed));

    // the whole bunch of inits
    //
    centerPoints = new ArrayList<Double[]>();
    lengthsSide = new ArrayList<Double[]>();
    diagonalLength = new ArrayList<Double>();
    differentDiagonalLength = new ArrayList<Double>();
    diagonalsMinFunc = new double[1];
    functionValues = new ArrayList<Double>();

    coordinates = new ArrayList<ValuePointColored>();
    functionHash = new HashMap<String, Double>();

    sampledPoints = 0;
    rectangleCounter = 1;
    indexPotentialBestRec = 0;
    minFunctionValue = 0;

    // init the unit hypercube for sampling
    //
    Double[] scaledCenter = new Double[dimensions];
    double[] realCenter = new double[dimensions];
    Double[] lTmp = new Double[dimensions];
    Double dTmp = 0.0;
    Double[] cooTmp = new Double[dimensions];

    // transform the domain into the unit hyper-cube
    //
    for (int i = 0; i < dimensions; i++) {
      scaledCenter[i] = 0.5;
      lTmp[i] = 0.5;
      dTmp = dTmp + scaledCenter[i] * scaledCenter[i];
      realCenter[i] = lowerBounds[i] + scaledCenter[i] * (upperBounds[i] - lowerBounds[i]);
    }
    centerPoints.add(scaledCenter);
    lengthsSide.add(lTmp);
    dTmp = Math.sqrt(dTmp);
    diagonalLength.add(dTmp);
    Point startingPoint = Point.at(realCenter);

    // sampling center point
    //
    minFunctionValue = function.valueAt(startingPoint);
    sampledPoints = sampledPoints + 1;
    for (int i1 = 0; i1 < dimensions; i1++) {
      cooTmp[i1] = realCenter[i1];
    }
    minimum = ValuePointColored.at(startingPoint, minFunctionValue, true);
    coordinates.add(minimum);
    diagonalsMinFunc[0] = minFunctionValue;
    functionValues.add(minFunctionValue);
    differentDiagonalLength = diagonalLength;

    ArrayList<Integer> potentiallyOptimalRectangles = null;

    ArrayList<Double> minCVvalues = new ArrayList<Double>();

    // optimization loop
    //
    int iterationCounter = 0;
    while (iterationCounter < SAXVSMDirectSamplerParams.ITERATIONS_NUM) {

      // get the minimal value off the last iteration and log the results
      //
      resultMinimum = minimum(functionValues);
      double[] params = coordinates.get((int) resultMinimum[1]).getPoint().toArray();
      consoleLogger.info("iteration: " + iterationCounter + ", minimal value " + resultMinimum[0]
          + " at " + (int) Math.round(params[0]) + ", " + (int) Math.round(params[1]) + ", "
          + (int) Math.round(params[2]));

      // check for the breaking condition based on threshold
      //
      minCVvalues.add(resultMinimum[0]);
      if (hasToBreak(minCVvalues, SAXVSMDirectSamplerParams.ITERATIONS_BREAK_THRESHOLD)) {
        consoleLogger.info("breaking iteration: " + iterationCounter
            + " CV error delta is less than " + SAXVSMDirectSamplerParams.ITERATIONS_BREAK_THRESHOLD
            + " three consequitive times.");
        break;
      }

      // continue with sampling
      //
      potentiallyOptimalRectangles = identifyPotentiallyRec();
      // For each potentially optimal rectangle
      for (int jj = 0; jj < potentiallyOptimalRectangles.size(); jj++) {
        int j = potentiallyOptimalRectangles.get(jj);
        samplePotentialRec(j);
      }
      update();

      // update the iteration counter
      //
      iterationCounter++;
    }

    if (iterationCounter == SAXVSMDirectSamplerParams.ITERATIONS_NUM) {
      resultMinimum = minimum(functionValues);
      double[] params = coordinates.get((int) resultMinimum[1]).getPoint().toArray();
      consoleLogger.info("iteration: " + iterationCounter + ", minimal value " + resultMinimum[0]
          + " at " + (int) Math.round(params[0]) + ", " + (int) Math.round(params[1]) + ", "
          + (int) Math.round(params[2]));
      consoleLogger.info("MAX allowed iterations num reached");
    }

    // make result
    resultMinimum = minimum(functionValues);
    // generally, we want a shorter window
    //
    StringBuffer sb = new StringBuffer();
    HashSet<String> minimalValueParameters = new HashSet<String>();
    double minimalValue = resultMinimum[0];

    sb.append("min CV error ").append(fmt.format(minimalValue)).append(" reached at ");

    int[] params = null;

    for (int i = 0; i < functionValues.size(); i++) {
      if (minimalValue == functionValues.get(i)) {
        int[] new_params = coordinates.get(i).getPoint().toIntArray();
        if (null == params) {
          int[] asArray = Arrays.copyOf(new_params, new_params.length);
          params = asArray;
          minimalValueParameters.add(Arrays.toString(asArray));
          sb.append(Arrays.toString(asArray)).append(COMMA);
        }
        else if (new_params[0] < params[0]) {
          params = Arrays.copyOf(new_params, new_params.length);
          sb.append(Arrays.toString(params)).append(COMMA);
        }
      }
    }

    Params res = new Params(params[0], params[1], params[2],
        SAXVSMDirectSamplerParams.SAX_NORM_THRESHOLD, strategy, minimalValue);

    // the vote: every distinct sampled point within ENSEMBLE_STEPS/n of the minimum
    ensembleMembers = new ArrayList<Params>();
    if (SAXVSMDirectSamplerParams.ENSEMBLE_STEPS >= 0) {
      int n = 0;
      for (List<double[]> l : trainData.values()) {
        n += l.size();
      }
      List<int[]> points = new ArrayList<int[]>();
      for (ValuePointColored c : coordinates) {
        points.add(c.getPoint().toIntArray());
      }
      ensembleMembers = nearMinimum(points, functionValues, minimalValue,
          SAXVSMDirectSamplerParams.ENSEMBLE_STEPS, n, strategy);
      consoleLogger.info("ensemble: " + ensembleMembers.size() + " points within "
          + SAXVSMDirectSamplerParams.ENSEMBLE_STEPS + "/" + n + " of " + fmt.format(minimalValue));
    }

    consoleLogger.info(sb.append("will use ").append(res.toString()).toString());
    return res;
  }

  /**
   * Check if last three iterations CV error is below the threshold.
   * 
   * @param minCVvalues
   * @param iTERATIONS_BREAK_THRESHOLD
   * @return
   */
  private static boolean hasToBreak(ArrayList<Double> minCVvalues, double threshold) {
    int size = minCVvalues.size();
    if (size > ITERATION_DELTA_THRESHOLD
        && threshold >= (minCVvalues.get(size - 4) - minCVvalues.get(size - 3))
        && threshold >= (minCVvalues.get(size - 3) - minCVvalues.get(size - 2))
        && threshold >= (minCVvalues.get(size - 2) - minCVvalues.get(size - 1))) {
      return true;
    }
    return false;
  }

  private static void update() {
    resultMinimum = minimum(functionValues);
    // getting minimum and giving it at last points
    minFunctionValue = resultMinimum[0];
    minimum.setBest(false);
    minimum = ValuePointColored.at(Point.at(0), Double.POSITIVE_INFINITY, false);
    int i = 0;
    for (ValuePointColored valuePoint : coordinates) {
      if (valuePoint.getValue() < minimum.getValue()) {
        b = i;
        minimum = valuePoint;
      }
      i++;
    }
    minimum.setBest(true);
    // TODO: a bug?
    // coordinates.remove(b);
    // coordinates.add(minimum);
    coordinates.set(b, minimum);
    double epsilon = 1E-4;
    double e = Math.max(epsilon * Math.abs(minFunctionValue), 1E-8);
    double[] temporaryArray = new double[functionValues.size()];
    for (int i2 = 0; i2 < functionValues.size(); i2++) {
      temporaryArray[i2] = (functionValues.get(i2) - minFunctionValue + e) / diagonalLength.get(i2);
    }
    indexPotentialBestRec = (int) minimum(temporaryArray)[1];

    differentDiagonalLength = diagonalLength;
    int i1 = 0;
    while (true) {
      double diagonalTmp = differentDiagonalLength.get(i1);
      Integer[] indx = findNonMatches(differentDiagonalLength, diagonalTmp);
      ArrayList<Double> diagonalCopy = differentDiagonalLength;
      differentDiagonalLength = new ArrayList<Double>();
      differentDiagonalLength.add(diagonalTmp);

      for (int i2 = 1; i2 < indx.length + 1; i2++) {
        differentDiagonalLength.add(diagonalCopy.get(indx[i2 - 1]));
      }
      if (i1 + 1 == differentDiagonalLength.size()) {
        break;
      }
      else {
        i1++;
      }
    }
    Collections.sort(differentDiagonalLength);
    diagonalsMinFunc = new double[differentDiagonalLength.size()];
    for (i1 = 0; i1 < differentDiagonalLength.size(); i1++) {
      Integer[] indx1 = findMatches(diagonalLength, differentDiagonalLength.get(i1));
      ArrayList<Double> fTmp = new ArrayList<Double>();
      for (int i2 = 0; i2 < indx1.length; i2++) {
        fTmp.add(functionValues.get(indx1[i2]));
      }
      diagonalsMinFunc[i1] = minimum(fTmp)[0];
    }
  }

  /**
   * Determine where to sample within rectangle j and how to divide the rectangle into
   * subrectangles. Update minFunctionValue and set m=m+delta_m, where delta_m is the number of new
   * points sampled.
   * 
   * @param j
   */
  private static void samplePotentialRec(int j) {

    double max_L = lengthsSide.get(j)[0], delta;
    Integer[] maxSideLengths;

    // get the longest side
    //
    for (int i1 = 0; i1 < lengthsSide.get(j).length; i1++) {
      max_L = Math.max(max_L, lengthsSide.get(j)[i1]);
    }

    // Identify the array maxSideLengths of dimensions with the maximum side length.
    //
    maxSideLengths = findMatches(lengthsSide.get(j), max_L);
    delta = 2 * max_L / 3;
    double[] w = new double[0];
    double i1;
    double[] e_i;

    // Sample the function at the points c +- delta*e_i for all ii in maxSideLengths.
    for (int ii = 0; ii < maxSideLengths.length; ii++) {
      Double[] c_m1 = new Double[dimensions];
      double[] x_m1 = new double[dimensions];
      Double[] c_m2 = new Double[dimensions];
      double[] x_m2 = new double[dimensions];
      i1 = maxSideLengths[ii];
      e_i = new double[dimensions];
      e_i[(int) i1] = 1;

      // Center point for a new rectangle
      //
      for (int i2 = 0; i2 < centerPoints.get(j).length; i2++) {
        c_m1[i2] = centerPoints.get(j)[i2] + delta * e_i[i2];
      }
      // Transform c_m1 to original search space
      for (int i2 = 0; i2 < c_m1.length; i2++) {
        x_m1[i2] = lowerBounds[i2] + c_m1[i2] * (upperBounds[i2] - lowerBounds[i2]);
      }
      // Function value at x_m1
      Point pointToSample1 = Point.at(x_m1);
      // TODO: here needs to be a check
      Double f_m1 = checkCache(pointToSample1, functionHash);
      if (null == f_m1) {
        f_m1 = function.valueAt(pointToSample1);
        consoleLogger.info("@" + f_m1 + "\t" + pointToSample1.toLogString());
        saveCache(pointToSample1, f_m1, functionHash);
      }
      else {
        consoleLogger
            .debug("** saved the computation at " + Arrays.toString(pointToSample1.toArray()));
      }
      // add to all points
      coordinates.add(ValuePointColored.at(pointToSample1, f_m1, false));
      sampledPoints = sampledPoints + 1;

      // Center point for a new rectangle
      //
      for (int i2 = 0; i2 < centerPoints.get(j).length; i2++) {
        c_m2[i2] = centerPoints.get(j)[i2] - delta * e_i[i2];
      }
      // Transform c_m2 to original search space
      for (int i2 = 0; i2 < c_m2.length; i2++) {
        x_m2[i2] = lowerBounds[i2] + c_m2[i2] * (upperBounds[i2] - lowerBounds[i2]);
      }
      // Function value at x_m2
      Point pointToSample2 = Point.at(x_m2);
      // TODO: here needs to be a check
      Double f_m2 = checkCache(pointToSample2, functionHash);
      if (null == f_m2) {
        f_m2 = function.valueAt(pointToSample2);
        consoleLogger.info("@" + f_m2 + "\t" + pointToSample2.toLogString());
        saveCache(pointToSample2, f_m2, functionHash);
      }
      else {
        consoleLogger
            .debug("** saved the computation at " + Arrays.toString(pointToSample2.toArray()));
      }

      // add to all points
      coordinates.add(ValuePointColored.at(pointToSample2, f_m2, false));
      sampledPoints = sampledPoints + 1;

      double[] w_pom;
      w_pom = w;
      w = new double[ii + 1];
      System.arraycopy(w_pom, 0, w, 0, w_pom.length);
      w[ii] = Math.min(f_m2, f_m1);

      centerPoints.add(c_m1);
      centerPoints.add(c_m2);
      functionValues.add(f_m1);
      functionValues.add(f_m2);

      // System.out.println(Arrays.toString(x_m1) + ", " + f_m1);
      // System.out.println(Arrays.toString(x_m2) + ", " + f_m2);
    }

    devideRec(w, maxSideLengths, delta, j);

  }

  private static void saveCache(Point point, Double value, HashMap<String, Double> cache) {
    // formatting the string
    StringBuffer sb = new StringBuffer();
    for (double d : point.toArray()) {
      sb.append(String.format("%d", Math.round(d))).append(" ");
    }
    // save the value
    cache.put(sb.toString(), value);
    // consoleLogger.info(sb.toString() + ", " + value);
  }

  private static Double checkCache(Point point, HashMap<String, Double> cache) {
    // formatting the string
    StringBuffer sb = new StringBuffer();
    for (double d : point.toArray()) {
      sb.append(String.format("%d", Math.round(d))).append(" ");
    }
    return cache.get(sb.toString());
  }

  /**
   * Divide the rectangle containing centerPoints.get(j) into thirds along the dimension in
   * maxSideLengths, starting with the dimension with the lowest value of w[ii]
   * 
   * @param w
   * @param maxSideLengths
   * @param delta
   * @param j
   */

  private static void devideRec(double[] w, Integer[] maxSideLengths, double delta, int j) {

    double[][] ab = sort(w);

    for (int ii = 0; ii < maxSideLengths.length; ii++) {
      int i1 = maxSideLengths[(int) ab[1][ii]];
      int index1 = rectangleCounter + 2 * (int) ab[1][ii]; // Index for new rectangle
      int index2 = rectangleCounter + 2 * (int) ab[1][ii] + 1; // Index for new rectangle
      lengthsSide.get(j)[i1] = delta / 2;
      int index = 0;
      if (index2 + 1 > index1 + 1) {
        index = index2 + 1;
      }
      else {
        index = index1 + 1;
      }

      Double[] lTmp = new Double[dimensions];
      Double[] lTmp2 = new Double[dimensions];
      for (int i2 = 0; i2 < lengthsSide.get(0).length; i2++) {
        lTmp[i2] = lengthsSide.get(j)[i2];
        lTmp2[i2] = lengthsSide.get(j)[i2];
      }
      if (index == lengthsSide.size() + 2) {
        lengthsSide.add(lTmp);
        lengthsSide.add(lTmp2);
      }
      else {
        Double[] lTmp3;
        int lengthsSize = lengthsSide.size();
        for (int i2 = 0; i2 < index - lengthsSize; i2++) {
          lTmp3 = new Double[dimensions];
          lengthsSide.add(lTmp3);
        }
        lengthsSide.set(index1, lTmp);
        lengthsSide.set(index2, lTmp2);
      }

      diagonalLength.set(j, 0.0);
      Double dTmp;
      for (int i2 = 0; i2 < lengthsSide.get(j).length; i2++) {
        dTmp = diagonalLength.get(j) + lengthsSide.get(j)[i2] * lengthsSide.get(j)[i2];
        diagonalLength.set(j, dTmp);
      }
      diagonalLength.set(j, Math.sqrt(diagonalLength.get(j)));
      dTmp = diagonalLength.get(j);
      Double d_kop2 = diagonalLength.get(j);
      if (index == diagonalLength.size() + 2) {
        diagonalLength.add(dTmp);
        diagonalLength.add(d_kop2);
      }
      else {
        Double dTmp3;
        int size = diagonalLength.size();
        for (int i2 = 0; i2 < index - size; i2++) {
          dTmp3 = 0.0;
          diagonalLength.add(dTmp3);
        }
        diagonalLength.set(index1, diagonalLength.get(j));
        diagonalLength.set(index2, diagonalLength.get(j));
      }
    }
    rectangleCounter = rectangleCounter + 2 * maxSideLengths.length;
  }

  /**
   * Identify the set of all potentially optimal rectangles.
   */
  private static ArrayList<Integer> identifyPotentiallyRec() {

    double localPrecision = 1E-12;

    // find rectangles with the same diagonal
    //
    Integer[] sameDiagonalIdxs = findMatches(differentDiagonalLength,
        diagonalLength.get(indexPotentialBestRec));

    ArrayList<Integer> s_1 = new ArrayList<Integer>();
    for (int i = sameDiagonalIdxs[0]; i < differentDiagonalLength.size(); i++) {
      Integer[] indx3 = findMatches(functionValues, diagonalsMinFunc[i]);
      Integer[] indx4 = findMatches(diagonalLength, differentDiagonalLength.get(i));
      Integer[] idx2 = findArrayIntersection(indx3, indx4);
      s_1.addAll(Arrays.asList(idx2));
    }

    // s_1 now includes all rectangles i, with diagonals[i] >= diagonals(indexPotentialBestRec)
    //
    ArrayList<Integer> s_2 = new ArrayList<Integer>();
    ArrayList<Integer> s_3 = new ArrayList<Integer>();
    if (differentDiagonalLength.size() - sameDiagonalIdxs[0] > 2) {

      double a1 = diagonalLength.get(indexPotentialBestRec),
          a2 = differentDiagonalLength.get(differentDiagonalLength.size() - 1),
          b1 = functionValues.get(indexPotentialBestRec),
          b2 = diagonalsMinFunc[differentDiagonalLength.size() - 1];

      // The line is defined by: y = slope*x + const
      double slope = (b2 - b1) / (a2 - a1);
      double consta = b1 - slope * a1;

      for (int i1 = 0; i1 < s_1.size(); i1++) {
        int j = s_1.get(i1).intValue();
        if (functionValues.get(j) <= slope * diagonalLength.get(j) + consta + localPrecision) {
          s_2.add(j);
        }
      }

      if (0 == s_2.size()) {
        return s_1;
      }

      // s_2 now contains all points in S_1 which lie on or below the line
      // Find the points on the convex hull defined by the points in s_2
      double[] xx = new double[s_2.size()];
      double[] yy = new double[s_2.size()];
      for (int i1 = 0; i1 < xx.length; i1++) {
        xx[i1] = diagonalLength.get(s_2.get(i1).intValue());
        yy[i1] = functionValues.get(s_2.get(i1).intValue());
      }
      double[] h = conhull(xx, yy);
      for (int i1 = 0; i1 < h.length; i1++) {
        s_3.add(s_2.get((int) h[i1]));
      }
    }
    else {
      s_3 = s_1;
    }
    return s_3;
  }

  /**
   * Finds all points on the convex hull, even redundant ones.
   */
  private static double[] conhull(double[] x, double[] y) {
    // System.out.println(Arrays.toString(x) + " : " + Arrays.toString(y));
    int m = x.length;
    double[] h;
    int start = 0, flag = 0, v, w, a, b, c, leftturn, j, k;
    double determinant;
    if (x.length != y.length) {
      System.out.println("Input dimension must agree");
      return null;
    }
    if (m == 2) {
      h = new double[2];
      h[0] = 0;
      h[1] = 1;
      return h;
    }
    if (m == 1) {
      h = new double[1];
      h[0] = 0;
      return h;
    }
    v = start;
    w = x.length - 1;
    h = new double[x.length];
    for (int i = 0; i < x.length; i++) {
      h[i] = i + 1;
    }
    while ((next(v, m) != 0) || (flag == 0)) {
      if (next(v, m) == w) {
        flag = 1;
      }
      // getting three points
      a = v;
      b = next(v, m);
      c = next(next(v, m), m);
      determinant = (x[a] * y[b] * 1) + (x[b] * y[c] * 1) + (x[c] * y[a] * 1) - (1 * y[b] * x[c])
          - (1 * y[c] * x[a]) - (1 * y[a] * x[b]);

      if (determinant >= 0) {
        leftturn = 1;
      }
      else {
        leftturn = 0;
      }
      if (leftturn == 1) {
        v = next(v, m);
      }
      else {
        j = next(v, m);
        k = 0;
        double[] x1 = new double[x.length - 1];
        for (int i = 0; i < x1.length; i++) {
          if (j == i) {

            k++;
          }
          x1[i] = x[k];
          k++;
        }
        x = x1;
        k = 0;
        x1 = new double[y.length - 1];
        for (int i = 0; i < x1.length; i++) {
          if (j == i) {

            k++;
          }
          x1[i] = y[k];
          k++;
        }
        y = x1;
        k = 0;
        x1 = new double[h.length - 1];
        for (int i = 0; i < x1.length; i++) {
          if (j == i) {

            k++;
          }
          x1[i] = h[k];
          k++;
        }
        h = x1;
        m = m - 1;
        w = w - 1;
        v = pred(v, m);
      }
    }
    for (int i = 0; i < h.length; i++) {
      h[i] = h[i] - 1;
    }
    return h;
  }

  /**
   * returns next point if the last then the first
   * 
   * @param v
   * @param m
   * @return
   */
  private static int next(int v, int m) {
    if ((v + 1) == m) {
      return 0;
    }
    else {
      if ((v + 1) < m) {
        return (v + 1);
      }
      else {
        return -1;
      }
    }
  }

  /**
   * M is the size, v is the index, returns the previous index value.
   */
  private static int pred(int idx, int size) {
    if ((idx + 1) == 1) {
      return size - 1;
    }
    else {
      if ((idx + 1) > 1) {
        return (idx - 1);
      }
      else {
        return -1;
      }
    }
  }

  /**
   * returns sorted array and the original indicies
   * 
   * @param array
   * @return
   */
  private static double[][] sort(double[] array) {
    double[][] arr1 = new double[3][array.length];
    double[][] arr2 = new double[2][array.length];
    System.arraycopy(array, 0, arr1[0], 0, array.length);
    Arrays.sort(array);
    for (int i = 0; i < array.length; i++) {
      for (int i1 = 0; i1 < array.length; i1++) {
        if (array[i] == arr1[0][i1] && arr1[2][i1] != 1) {
          arr1[2][i1] = 1;
          arr1[1][i] = i1;
          break;
        }
      }
    }
    arr2[0] = array;
    arr2[1] = arr1[1];
    return arr2;
  }

  /**
   * Finds an index and a minimal value of an array.
   */
  private static double[] minimum(double[] array) {
    Double min = array[0];
    double[] res = { min, 0.0 };
    for (int i = 0; i < array.length; i++) {
      if (min > array[i]) {
        min = array[i];
        res[0] = min;
        res[1] = i;
      }
    }
    return res;
  }

  /**
   * Finds an index and a minimal value of an array.
   */
  private static double[] minimum(ArrayList<Double> array) {
    Double min = array.get(0);
    double[] res = { min, 0.0 };
    for (int i = 0; i < array.size(); i++) {
      if (min > array.get(i)) {
        min = array.get(i);
        res[0] = min;
        res[1] = i;
      }
    }
    return res;
  }

  /**
   * Finds matches.
   */
  private static Integer[] findMatches(Double[] array, double value) {
    ArrayList<Integer> res = new ArrayList<Integer>();
    for (int i = 0; i < array.length; i++) {
      if (Math.abs(array[i] - value) <= precision) {
        res.add(i);
      }
    }
    return res.toArray(new Integer[res.size()]);
  }

  /**
   * Finds matches.
   */
  private static Integer[] findMatches(ArrayList<Double> array, double value) {
    ArrayList<Integer> res = new ArrayList<Integer>();
    for (int i = 0; i < array.size(); i++) {
      if (Math.abs(array.get(i) - value) <= precision) {
        res.add(i);
      }
    }
    return res.toArray(new Integer[res.size()]);
  }

  /**
   * Finds array elements that are not equal to the value up to threshold.
   */
  private static Integer[] findNonMatches(ArrayList<Double> array, double value) {
    ArrayList<Integer> res = new ArrayList<Integer>();
    for (int i = 0; i < array.size(); i++) {
      if (Math.abs(array.get(i) - value) > precision) {
        res.add(i);
      }
    }
    return res.toArray(new Integer[res.size()]);
  }

  /**
   * Returns arrays intersection.
   */
  private static Integer[] findArrayIntersection(Integer[] arr1, Integer[] arr2) {
    ArrayList<Integer> res = new ArrayList<Integer>();
    for (int i1 = 0; i1 < arr1.length; i1++) {
      for (int i2 = 0; i2 < arr2.length; i2++) {
        if (Objects.equals(arr1[i1], arr2[i2])) {
          res.add(arr2[i2]);
        }
      }
    }
    return res.toArray(new Integer[res.size()]);
  }

  protected static String toLogStr(Params params, double accuracy, double error) {
    StringBuffer sb = new StringBuffer();
    sb.append("error ").append(fmt.format(error)).append(COMMA);
    sb.append("params: strategy ").append(params.getNrStartegy().toString()).append(COMMA);
    sb.append("window ").append(params.getWindowSize()).append(COMMA);
    sb.append("PAA ").append(params.getPaaSize()).append(COMMA);
    sb.append("alphabet ").append(params.getAlphabetSize()).append(COMMA);
    sb.append("( CV error ").append(fmt.format(params.getCvError())).append(")");
    return sb.toString();
  }

  protected static String toParserString(Params params, double accuracy, double error) {
    StringBuffer sb = new StringBuffer("#");
    sb.append(SAXVSMDirectSamplerParams.TRAIN_FILE).append(COMMA);
    sb.append(fmt.format(error)).append(COMMA);
    sb.append(params.getNrStartegy().toString()).append(COMMA);
    sb.append(params.getWindowSize()).append(COMMA);
    sb.append(params.getPaaSize()).append(COMMA);
    sb.append(params.getAlphabetSize()).append(COMMA);
    sb.append(fmt.format(params.getCvError()));
    return sb.toString();
  }

}
