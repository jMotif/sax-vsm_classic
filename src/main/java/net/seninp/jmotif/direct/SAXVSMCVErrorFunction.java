package net.seninp.jmotif.direct;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Random;
import java.util.Stack;
import java.util.concurrent.atomic.AtomicInteger;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.text.Params;
import net.seninp.jmotif.text.TextProcessor;
import net.seninp.jmotif.text.WordBag;
import net.seninp.util.StackTrace;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * This computes the cross-validation classification error given the set of parameters.
 * 
 * The direct code was taken from JCOOL (Java COntinuous Optimization Library), and altered for
 * SAX-VSM needs.
 * 
 * @see <a href="https://github.com/dhonza/JCOOL/wiki">https://github.com/dhonza/JCOOL/wiki</a>
 */
public class SAXVSMCVErrorFunction implements AbstractErrorFunction {

  public static final Character DELIMITER = '~';

  // the default numerosity strategy
  private NumerosityReductionStrategy numerosityReductionStrategy;

  // the normalization threshold
  private double nThreshold;

  // the data
  private Map<String, double[]> tsData;

  // the hold out sample size
  private int holdOutSampleSize;

  // the length of the shortest training series
  private final int seriesLength;

  private TextProcessor tp;

  // drives the hold-out order; only the fold composition depends on it
  private final Random rnd;

  /**
   * Two class cosines closer than this (relative) count as a near tie. The incremental class
   * vector norms can differ from a full recomputation in the last bits, so a fold with a near tie
   * is classified again with the full computation. Both norm sums carry rounding error, up to
   * about 1e-10 relative for a million-word class vector; the margin is a hundred times that.
   */
  static final double NEAR_TIE = 1e-8;

  // folds classified with the full computation by the last valueAt call (for tests)
  int fullFolds;

  // static block - we instantiate the logger
  //
  private static final Logger consoleLogger = LoggerFactory.getLogger(SAXVSMCVErrorFunction.class);

  /**
   * Constructor.
   * 
   * @param data data to use.
   * @param holdOutSampleSize the holdout sample size.
   * @param nThreshold the normalization threshold, finite and above 0.
   * @param strategy the nr strategy.
   */
  public SAXVSMCVErrorFunction(Map<String, List<double[]>> data, int holdOutSampleSize,
      double nThreshold, NumerosityReductionStrategy strategy) {
    this(data, holdOutSampleSize, nThreshold, strategy, new Random());
  }

  /**
   * Constructor with a given random source for the hold-out order.
   * 
   * @param data data to use.
   * @param holdOutSampleSize the holdout sample size, at least 1.
   * @param nThreshold the normalization threshold, finite and above 0.
   * @param strategy the nr strategy.
   * @param rnd the random source that shuffles the series before they are split into folds.
   * @throws IllegalArgumentException if holdOutSampleSize is below 1 or nThreshold is not finite
   *         and above 0.
   */
  public SAXVSMCVErrorFunction(Map<String, List<double[]>> data, int holdOutSampleSize,
      double nThreshold, NumerosityReductionStrategy strategy, Random rnd) {

    // with no series held out per fold, valueAt would never empty its stack
    if (holdOutSampleSize < 1) {
      throw new IllegalArgumentException(
          "hold-out sample size " + holdOutSampleSize + " must be at least 1");
    }
    Params.checkThreshold(nThreshold);
    this.tp = new TextProcessor();
    this.tsData = new HashMap<String, double[]>();

    for (Entry<String, List<double[]>> e : data.entrySet()) {
      String classLabel = e.getKey();
      int classCounter = 0;
      for (double[] series : e.getValue()) {
        this.tsData.put(classLabel + DELIMITER + classCounter, series);
        classCounter++;
      }
    }

    this.seriesLength = Params.shortestSeries(data);
    this.holdOutSampleSize = holdOutSampleSize;
    this.nThreshold = nThreshold;
    this.numerosityReductionStrategy = strategy;
    this.rnd = rnd;
  }

  /**
   * Computes the value at point.
   * 
   * @param point the point to compute at.
   * @return computed CV value; 1.0 for a PAA size above the window size.
   * @throws IllegalArgumentException if another of the point's SAX parameters does not fit the
   *         training series (see Params.validate).
   */
  public double valueAt(Point point) {
    return valueAt(point, false);
  }

  /**
   * Computes the cross-validation error at a point.
   * 
   * For each fold the class TF-IDF vectors change only at the words of the held-out series, so
   * the fold's cosines are computed from the full-training-set counts by updating those words.
   * The dot products are the same sums, in the same order, as TextProcessor.classify computes;
   * the class norms are updated from the full-set norms. A fold whose top two cosines are within
   * NEAR_TIE is classified again with the full computation, so the result equals that of
   * rebuilding the TF-IDF vectors for every fold.
   * 
   * @param point the point (window, PAA, alphabet).
   * @param full if true, rebuild the TF-IDF vectors for every fold (the reference computation).
   * @return the CV error.
   */
  double valueAt(Point point, boolean full) {

    // point is in fact a a set of parameters - window, paa, and the alphabet
    //
    double[] coords = point.toArray();
    int windowSize = Long.valueOf(Math.round(coords[0])).intValue();
    int paaSize = Long.valueOf(Math.round(coords[1])).intValue();
    int alphabetSize = Long.valueOf(Math.round(coords[2])).intValue();

    // if we stepped above window length with PAA size - for some reason - return the max possible
    // error value; the DiRect box may hold such points when the PAA range overlaps the window range
    if (paaSize > windowSize) {
      return 1.0d;
    }

    Params params = new Params(windowSize, paaSize, alphabetSize, this.nThreshold,
        this.numerosityReductionStrategy);
    params.validate(this.seriesLength);

    // the whole thing begins here
    //
    try {

      consoleLogger.debug(params.toString());

      // cache for word bags
      HashMap<String, WordBag> seriesBags = new HashMap<String, WordBag>();

      // the class series bags
      HashMap<String, WordBag> bags = new HashMap<String, WordBag>();

      // push into stack all the samples we are going to validate for
      Stack<String> samples2go = new Stack<String>();
      for (Entry<String, double[]> e : this.tsData.entrySet()) {

        String seriesKey = e.getKey();
        String classLabel = seriesKey.substring(0, seriesKey.indexOf(DELIMITER));
        double[] series = e.getValue();

        WordBag seriesBag = tp.seriesToWordBag(seriesKey, series, params);

        samples2go.push(seriesKey);

        seriesBags.put(seriesKey, seriesBag);

        WordBag classBag = bags.get(classLabel);
        if (null == classBag) {
          classBag = new WordBag(classLabel);
          bags.put(classLabel, classBag);
        }
        classBag.mergeWith(seriesBag);

      }
      Collections.shuffle(samples2go, this.rnd);
      consoleLogger.debug("series: " + seriesBags.keySet().toString());
      consoleLogger.debug("samples2go: " + samples2go.toString());

      Counts counts = full ? null : new Counts(bags);
      this.fullFolds = 0;

      // total counter
      int totalSamples = samples2go.size();

      // missclassified counter
      int missclassifiedSamples = 0;

      // while something is in the stack
      while (!samples2go.isEmpty()) {

        consoleLogger
            .debug("cross-validation iteration, in stack " + samples2go.size() + " series");

        // extracting validation samples batch and building to remove collection
        //
        HashMap<String, WordBag> wordsToRemove = new HashMap<String, WordBag>();
        List<String> currentValidationSample = new ArrayList<String>();
        for (int i = 0; i < this.holdOutSampleSize && !samples2go.isEmpty(); i++) {

          String seriesKey = samples2go.pop();
          String classLabel = seriesKey.substring(0, seriesKey.indexOf(DELIMITER));
          currentValidationSample.add(seriesKey);

          WordBag classBag = wordsToRemove.get(classLabel);
          if (null == classBag) {
            classBag = new WordBag(classLabel);
            wordsToRemove.put(classLabel, classBag);
          }
          classBag.mergeWith(seriesBags.get(seriesKey));

        }

        consoleLogger.debug("cross-validation sample: " + currentValidationSample.toString());

        // classify incrementally where the decision is clear; null asks for the full computation
        List<String> undecided = new ArrayList<String>();
        if (full) {
          undecided.addAll(currentValidationSample);
        }
        else {
          Fold fold = counts.fold(wordsToRemove);
          for (String e : currentValidationSample) {
            String trueClassLabel = e.substring(0, e.indexOf(DELIMITER));
            Boolean correct = fold.classify(trueClassLabel, seriesBags.get(e));
            if (null == correct) {
              undecided.add(e);
            }
            else if (!correct) {
              missclassifiedSamples = missclassifiedSamples + 1;
            }
          }
        }

        if (!undecided.isEmpty()) {
          if (!full) {
            this.fullFolds++;
          }

          // adjust word bags
          //
          HashMap<String, WordBag> basisBags = adjustWordBags(bags, wordsToRemove);

          // validation phase
          //
          // all stuff from the cache will build a classifier vectors
          //
          // compute TFIDF statistics for training set
          HashMap<String, HashMap<String, Double>> tfidf = tp.computeTFIDF(basisBags.values());

          // Classifying...
          // is this sample correctly classified?
          for (String e : undecided) {
            String trueClassLabel = e.substring(0, e.indexOf(DELIMITER));
            int res = tp.classify(trueClassLabel, seriesBags.get(e), tfidf);
            if (0 == res) {
              missclassifiedSamples = missclassifiedSamples + 1;
            }
          }
        }

      }

      double error = Integer.valueOf(missclassifiedSamples).doubleValue()
          / Integer.valueOf(totalSamples).doubleValue();

      // consoleLogger.debug("## " + Arrays.toString(params[0]) + ", " + error);
      return error;

    }
    catch (Exception e) {
      System.err.println("Exception caught: " + StackTrace.toString(e));
      return Double.MAX_VALUE;
    }

  }

  /**
   * The TF-IDF weight TextProcessor.computeTFIDF gives a word with count tf in a class, when df of
   * the numClasses class bags contain the word.
   */
  static double weight(int tf, int df, int numClasses) {
    if (tf <= 0 || df == numClasses) {
      return 0;
    }
    double tfValue = Math.log(1.0D + Integer.valueOf(tf).doubleValue());
    double idfLOGValue = Math
        .log(Integer.valueOf(numClasses).doubleValue() / Integer.valueOf(df).doubleValue());
    return tfValue * idfLOGValue;
  }

  /**
   * Word counts of the class bags over the whole training set, word by word, with the squared
   * norm of each class TF-IDF vector.
   */
  static final class Counts {

    // class labels in the iteration order of the class bag map, as computeTFIDF and classify see
    // them
    final String[] labels;
    final HashMap<String, Integer> classIndex = new HashMap<String, Integer>();

    // for every word: the classes whose bag holds it, and its count there
    final HashMap<String, int[]> wordClasses = new HashMap<String, int[]>();
    final HashMap<String, int[]> wordCounts = new HashMap<String, int[]>();

    final double[] norm2;

    Counts(HashMap<String, WordBag> bags) {
      int numClasses = bags.size();
      this.labels = new String[numClasses];
      int c = 0;
      HashMap<String, List<int[]>> pairs = new HashMap<String, List<int[]>>();
      for (Entry<String, WordBag> e : bags.entrySet()) {
        this.labels[c] = e.getKey();
        this.classIndex.put(e.getKey(), c);
        for (Entry<String, AtomicInteger> w : e.getValue().getInternalWords().entrySet()) {
          List<int[]> list = pairs.get(w.getKey());
          if (null == list) {
            list = new ArrayList<int[]>(2);
            pairs.put(w.getKey(), list);
          }
          list.add(new int[] { c, w.getValue().intValue() });
        }
        c++;
      }
      this.norm2 = new double[numClasses];
      double[] compensation = new double[numClasses];
      for (Entry<String, List<int[]>> e : pairs.entrySet()) {
        List<int[]> list = e.getValue();
        int[] classes = new int[list.size()];
        int[] cnt = new int[list.size()];
        for (int i = 0; i < classes.length; i++) {
          classes[i] = list.get(i)[0];
          cnt[i] = list.get(i)[1];
          double w = weight(cnt[i], classes.length, numClasses);
          // compensated (Kahan) summation: the vocabulary can hold millions of words
          double y = w * w - compensation[classes[i]];
          double t = this.norm2[classes[i]] + y;
          compensation[classes[i]] = (t - this.norm2[classes[i]]) - y;
          this.norm2[classes[i]] = t;
        }
        this.wordClasses.put(e.getKey(), classes);
        this.wordCounts.put(e.getKey(), cnt);
      }
    }

    /** The class vectors with the given words removed from their class bags. */
    Fold fold(HashMap<String, WordBag> wordsToRemove) {
      int numClasses = this.labels.length;
      Fold fold = new Fold(this);
      double[] delta = new double[numClasses];
      // words whose count changes, with their counts and df after the removal
      for (Entry<String, WordBag> e : wordsToRemove.entrySet()) {
        int k = this.classIndex.get(e.getKey());
        for (Entry<String, AtomicInteger> w : e.getValue().getInternalWords().entrySet()) {
          int[] after = fold.changed.get(w.getKey());
          int[] classes = this.wordClasses.get(w.getKey());
          if (null == after) {
            after = this.wordCounts.get(w.getKey()).clone();
            fold.changed.put(w.getKey(), after);
          }
          for (int i = 0; i < classes.length; i++) {
            if (classes[i] == k) {
              after[i] -= w.getValue().intValue();
            }
          }
        }
      }
      for (Entry<String, int[]> e : fold.changed.entrySet()) {
        int[] classes = this.wordClasses.get(e.getKey());
        int[] before = this.wordCounts.get(e.getKey());
        int[] after = e.getValue();
        int dfAfter = 0;
        for (int a : after) {
          if (a > 0) {
            dfAfter++;
          }
        }
        fold.changedDf.put(e.getKey(), dfAfter);
        for (int i = 0; i < classes.length; i++) {
          double wb = weight(before[i], classes.length, numClasses);
          double wa = weight(after[i], dfAfter, numClasses);
          delta[classes[i]] += wa * wa - wb * wb;
        }
      }
      for (int c = 0; c < numClasses; c++) {
        double n2 = this.norm2[c] + delta[c];
        if (n2 < 0.01 * this.norm2[c]) {
          // most of the class was removed: recompute rather than rely on the cancellation
          n2 = fold.recomputeNorm2(c);
        }
        fold.norm[c] = Math.sqrt(Math.max(0, n2));
      }
      return fold;
    }
  }

  /** The class vectors of one fold: the full-set counts with the held-out words removed. */
  static final class Fold {

    final Counts counts;
    final HashMap<String, int[]> changed = new HashMap<String, int[]>();
    final HashMap<String, Integer> changedDf = new HashMap<String, Integer>();
    final double[] norm;

    Fold(Counts counts) {
      this.counts = counts;
      this.norm = new double[counts.labels.length];
    }

    double recomputeNorm2(int c) {
      int numClasses = this.counts.labels.length;
      double n2 = 0;
      for (Entry<String, int[]> e : this.counts.wordClasses.entrySet()) {
        int[] classes = e.getValue();
        int[] cnt = this.changed.get(e.getKey());
        int df = classes.length;
        if (null == cnt) {
          cnt = this.counts.wordCounts.get(e.getKey());
        }
        else {
          df = this.changedDf.get(e.getKey());
        }
        for (int i = 0; i < classes.length; i++) {
          if (classes[i] == c) {
            double w = weight(cnt[i], df, numClasses);
            n2 += w * w;
          }
        }
      }
      return n2;
    }

    /**
     * Classifies a held-out series as TextProcessor.classify would against this fold's TF-IDF
     * vectors.
     * 
     * @return whether the series is classified correctly, or null when two classes are within
     * NEAR_TIE and the full computation must decide.
     */
    Boolean classify(String trueClassLabel, WordBag test) {
      int numClasses = this.counts.labels.length;
      if (numClasses < 2) {
        return null;
      }
      double[] dot = new double[numClasses];
      for (Entry<String, Integer> entry : test.getWords().entrySet()) {
        int[] classes = this.counts.wordClasses.get(entry.getKey());
        if (null == classes) {
          continue;
        }
        int[] cnt = this.changed.get(entry.getKey());
        int df = classes.length;
        if (null == cnt) {
          cnt = this.counts.wordCounts.get(entry.getKey());
        }
        else {
          df = this.changedDf.get(entry.getKey());
        }
        double value = entry.getValue().doubleValue();
        for (int i = 0; i < classes.length; i++) {
          double w = weight(cnt[i], df, numClasses);
          dot[classes[i]] = dot[classes[i]] + value * w;
        }
      }
      double m1 = 0.0D;
      for (Double v : test.getWordsAsDoubles().values()) {
        m1 = m1 + v * v;
      }
      m1 = Math.sqrt(m1);

      int best = -1;
      double top = Double.MIN_VALUE;
      double[] cosines = new double[numClasses];
      for (int c = 0; c < numClasses; c++) {
        double denominator = m1 * this.norm[c];
        cosines[c] = 0.0 == denominator ? 0.0 : dot[c] / denominator;
        if (cosines[c] > top) {
          top = cosines[c];
          best = c;
        }
      }
      if (best < 0) {
        // every cosine is 0 (no dot product is positive): classify reports a miss
        return Boolean.FALSE;
      }
      for (int c = 0; c < numClasses; c++) {
        if (c != best && cosines[c] >= top * (1 - NEAR_TIE)) {
          return null;
        }
      }
      return this.counts.labels[best].equalsIgnoreCase(trueClassLabel);
    }
  }

  private HashMap<String, WordBag> adjustWordBags(HashMap<String, WordBag> bags,
      HashMap<String, WordBag> wordsToRemove) {

    HashMap<String, WordBag> res = new HashMap<String, WordBag>();
    for (Entry<String, WordBag> e : bags.entrySet()) {
      res.put(e.getKey(), e.getValue().clone());
    }

    for (Entry<String, WordBag> e : wordsToRemove.entrySet()) {
      String classKey = e.getKey();
      for (Entry<String, AtomicInteger> eBag : e.getValue().getInternalWords().entrySet()) {
        res.get(classKey).addWord(eBag.getKey(), -eBag.getValue().intValue());
      }
    }

    return res;
  }

}
