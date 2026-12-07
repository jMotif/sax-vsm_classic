package net.seninp.jmotif.direct;

import java.io.IOException;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.sax.TSProcessor;
import net.seninp.jmotif.sax.alphabet.Alphabet;
import net.seninp.jmotif.sax.alphabet.NormalAlphabet;
import net.seninp.jmotif.text.Params;
import net.seninp.jmotif.text.TextProcessor;
import net.seninp.jmotif.text.WordBag;
import net.seninp.util.UCRUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Hunts for best scoring patterns for the class and prints them out.
 * 
 * The direct code was taken from JCOOL (Java COntinuous Optimization Library), and altered for
 * SAX-VSM needs.
 * 
 * @see <a href="https://github.com/dhonza/JCOOL/wiki">https://github.com/dhonza/JCOOL/wiki</a>
 * 
 */
public class SAXVSMPatternExplorer {

  // defines the amount of words from each class's vector to print
  //
  private static final int MAX_WORDS_2_PRINT = 5;

  // how many patterns and how many series to output
  //
  private static final int MAX_SERIES_2PRINT = 5;
  private static final int MAX_PATTERNS_2PRINT = 5;

  private static String TRAINING_DATA;
  private static String TEST_DATA;

  private static Integer WINDOW_SIZE;
  private static Integer PAA_SIZE;
  private static Integer ALPHABET_SIZE;
  private static Map<String, List<double[]>> trainData;
  private static Map<String, List<double[]>> testData;
  private static NumerosityReductionStrategy STRATEGY = NumerosityReductionStrategy.EXACT;

  private static final DecimalFormatSymbols otherSymbols = new DecimalFormatSymbols(Locale.US);
  private static DecimalFormat df = new DecimalFormat("0.00###", otherSymbols);

  // private static final String COMMA = ", ";
  private static final String CR = "\n";

  private static final TSProcessor tsp = new TSProcessor();
  private static final TextProcessor tp = new TextProcessor();

  // static block - we instantiate the logger
  //
  private static final Logger consoleLogger = LoggerFactory.getLogger(SAXVSMPatternExplorer.class);

  /**
   * The main runnable.
   * 
   * @param args the args list.
   * @throws Exception if error occurs.
   */
  public static void main(String[] args) throws Exception {

    // parsing the parameters
    //
    // args: <train dataset>, <test dataset>, Wsize , Psize, Asize, Startegy
    consoleLogger.info("processing parameters: " + Arrays.toString(args));
    try {
      // the numbers and the strategy are checked before any data are read
      if (args.length < 6) {
        throw new IllegalArgumentException("expected 6 arguments: train file, test file, "
            + "window size, PAA size, alphabet size, strategy; got " + args.length);
      }
      TRAINING_DATA = args[0];
      TEST_DATA = args[1];
      WINDOW_SIZE = integerArgument(args[2], "window size");
      PAA_SIZE = integerArgument(args[3], "PAA size");
      ALPHABET_SIZE = integerArgument(args[4], "alphabet size");
      try {
        STRATEGY = NumerosityReductionStrategy.valueOf(args[5].toUpperCase());
      }
      catch (IllegalArgumentException e) {
        throw new IllegalArgumentException("unknown numerosity reduction strategy " + args[5]
            + ", expected one of " + Arrays.toString(NumerosityReductionStrategy.values()), e);
      }

      trainData = readData(TRAINING_DATA, "training");
      consoleLogger.info("trainData classes: " + trainData.size() + ", series length: "
          + trainData.entrySet().iterator().next().getValue().get(0).length);
      for (Entry<String, List<double[]>> e : trainData.entrySet()) {
        consoleLogger.info(" training class: " + e.getKey() + " series: " + e.getValue().size());
      }

      testData = readData(TEST_DATA, "test");
      consoleLogger.info("testData classes: " + testData.size() + ", series length: "
          + testData.entrySet().iterator().next().getValue().get(0).length);
      for (Entry<String, List<double[]>> e : testData.entrySet()) {
        consoleLogger.info(" test class: " + e.getKey() + " series: " + e.getValue().size());
      }
    }
    catch (IllegalArgumentException e) {
      // one line that names the bad argument; the exit status stays -10
      System.err.println("Error: " + e.getMessage());
      System.exit(-10);
    }

    Params params = new Params(WINDOW_SIZE, PAA_SIZE, ALPHABET_SIZE, 0.01, STRATEGY);
    try {
      params.validate(
          Math.min(Params.shortestSeries(trainData), Params.shortestSeries(testData)));
    }
    catch (IllegalArgumentException e) {
      System.err.println("Error: " + e.getMessage());
      System.exit(-10);
    }

    List<WordBag> bags = tp.labeledSeries2WordBags(trainData, params);

    // get tfidf statistics
    HashMap<String, HashMap<String, Double>> tfidf = tp.computeTFIDF(bags);

    // normalize all vectors to a unit - so it will be fair comparison
    tfidf = tp.normalizeToUnitVectors(tfidf);

    // sort words by their weight and print top 10 of these for each class
    for (Entry<String, HashMap<String, Double>> e : tfidf.entrySet()) {
      String className = e.getKey();
      ArrayList<Entry<String, Double>> values = new ArrayList<Entry<String, Double>>();
      values.addAll(e.getValue().entrySet());

      Collections.sort(values, new TfIdfEntryComparator());

      System.out.print("Class key: " + className + CR);
      for (int i = 0; i < MAX_WORDS_2_PRINT; i++) {
        String pattern = values.get(i).getKey();
        Double weight = values.get(i).getValue();
        System.out.println("\"" + pattern + "\", " + weight);
      }

    }

    // get best patterns for each class
    //
    // iterating over each of classes
    //
    for (Entry<String, HashMap<String, Double>> e : tfidf.entrySet()) {

      // class name and weights vector
      String className = e.getKey();
      ArrayList<Entry<String, Double>> values = new ArrayList<Entry<String, Double>>();
      values.addAll(e.getValue().entrySet());

      // form the output
      Collections.sort(values, new TfIdfEntryComparator());
      System.out.print("Class key: " + className + CR);

      for (int i = 0; i < MAX_PATTERNS_2PRINT; i++) {

        String pattern = values.get(i).getKey();
        Double weight = values.get(i).getValue();
        System.out.println("pattern=\"" + pattern + "\"; weight=" + df.format(weight));

        StringBuffer seriesBuff = new StringBuffer("series = c(");
        StringBuffer offsetBuff = new StringBuffer("offsets = c(");
        Map<Integer, Integer[]> hits = getPatternLocationsForTheClass(className, trainData, pattern,
            params);

        int k = 0;
        int printedK = 0;
        do {
          if (hits.get(k).length > 0) {
            System.out.print(k + ": " + Arrays.toString(hits.get(k)) + ", ");
            System.out.println(Arrays.toString(trainData.get(className).get(k)));
            System.out.println(Arrays.toString(
                seriesValuesAsHeat(trainData.get(className).get(k), className, tfidf, params)));
            for (int offset : hits.get(k)) {
              seriesBuff.append(String.valueOf(k + 1) + ",");
              offsetBuff.append(String.valueOf(offset + 1) + ",");
            }
            printedK++;
          }
          k++;
        }
        while (k < hits.size() && printedK < MAX_SERIES_2PRINT);

        System.out.print(
            seriesBuff.delete(seriesBuff.length() - 1, seriesBuff.length()).toString() + ")" + CR);
        System.out.print(offsetBuff.delete(offsetBuff.length() - 1, offsetBuff.length()).toString()
            + ")" + CR + "#" + CR);

      }

      System.out.print("Missclassified for Class key: " + className + CR);
      // a training class may have no test series
      List<double[]> testD = testData.getOrDefault(className, List.of());
      int seriesIdx = 0;
      for (double[] series : testD) {
        int classificationResult = tp.classify(className, series, tfidf, params);
        if (0 == classificationResult) {
          System.out.println(seriesIdx + 1);
        }
        seriesIdx++;
      }
      System.out.println(" ============== ");
    }

  }

  /**
   * Parses a numeric argument.
   * 
   * @param value the argument.
   * @param name what it sets, for the message.
   * @return the number.
   * @throws IllegalArgumentException naming the argument if it is not an integer.
   */
  private static Integer integerArgument(String value, String name) {
    try {
      return Integer.valueOf(value);
    }
    catch (NumberFormatException e) {
      throw new IllegalArgumentException(name + " must be an integer, got " + value, e);
    }
  }

  /**
   * Reads a UCR data file and replaces NaN values with TSProcessor.interpolateNaN.
   *
   * @param file the file.
   * @param role "training" or "test", for the message.
   * @return the series by class label.
   * @throws IllegalArgumentException with the cause if the file cannot be read, holds no series,
   *         or holds a series of NaN only or an infinite value.
   */
  private static Map<String, List<double[]>> readData(String file, String role) {
    Map<String, List<double[]>> res;
    try {
      res = UCRUtils.readUCRData(file);
    }
    catch (IOException e) {
      // FileNotFoundException's message already names the file
      throw new IllegalArgumentException("cannot read the " + role + " data: " + e.getMessage(),
          e);
    }
    catch (RuntimeException e) {
      throw new IllegalArgumentException("cannot read the " + role + " data " + file + ": " + e,
          e);
    }
    if (res.isEmpty()) {
      throw new IllegalArgumentException("the " + role + " data " + file + " hold no series");
    }
    // the heat and pattern-location helpers z-normalize the series themselves
    for (List<double[]> series : res.values()) {
      for (int i = 0; i < series.size(); i++) {
        try {
          series.set(i, TSProcessor.interpolateNaN(series.get(i)));
        }
        catch (IllegalArgumentException e) {
          throw new IllegalArgumentException(
              "the " + role + " data " + file + ": " + e.getMessage(), e);
        }
      }
    }
    return res;
  }

  // Reached only from main, whose params (threshold 0.01) are validated there and whose series
  // readData imputed.
  private static double[] seriesValuesAsHeat(double[] series, String className,
      HashMap<String, HashMap<String, Double>> tfidf, Params params) throws Exception {

    Alphabet a = new NormalAlphabet();

    double[] weights = new double[series.length];
    HashMap<String, Integer> words = new HashMap<String, Integer>();

    for (int i = 0; i <= series.length - params.getWindowSize(); i++) {
      double[] subseries = tsp.subseriesByCopy(series, i, i + params.getWindowSize());
      double[] paa = tsp.paa(tsp.znorm(subseries, params.getnThreshold()), params.getPaaSize());
      char[] sax = tsp.ts2String(paa, a.getCuts(params.getAlphabetSize()));
      words.put(String.valueOf(sax), i);
    }

    for (Entry<String, HashMap<String, Double>> e : tfidf.entrySet()) {
      for (Entry<String, Double> e1 : e.getValue().entrySet()) {
        if (words.containsKey(e1.getKey())) {
          int idx = words.get(e1.getKey());
          double increment = 0.0;
          if (className.equalsIgnoreCase(e.getKey())) {
            increment = e1.getValue();
          }
          else {
            // increment = -e1.getValue();
          }

          for (int i = 0; i < params.getWindowSize(); i++) {
            weights[idx + i] = weights[idx + i] + increment;
          }
        }
      }
    }

    return weights;

  }

  // Reached only from main, whose params (threshold 0.01) are validated there and whose series
  // readData imputed.
  private static Map<Integer, Integer[]> getPatternLocationsForTheClass(String className,
      Map<String, List<double[]>> trainData, String pattern, Params params)
      throws IndexOutOfBoundsException, Exception {

    Alphabet a = new NormalAlphabet();

    Map<Integer, Integer[]> res = new HashMap<Integer, Integer[]>();

    int seriesCounter = 0;
    for (double[] series : trainData.get(className)) {

      List<Integer> arr = new ArrayList<Integer>();

      for (int i = 0; i <= series.length - params.getWindowSize(); i++) {
        double[] paa = tsp.paa(tsp.znorm(tsp.subseriesByCopy(series, i, i + params.getWindowSize()),
            params.getnThreshold()), params.getPaaSize());
        char[] sax = tsp.ts2String(paa, a.getCuts(params.getAlphabetSize()));
        if (pattern.equalsIgnoreCase(String.valueOf(sax))) {
          arr.add(i);
        }
      }

      res.put(seriesCounter, arr.toArray(new Integer[0]));
      seriesCounter++;
    }

    return res;
  }
}
