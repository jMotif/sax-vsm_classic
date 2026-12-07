package net.seninp.jmotif;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import net.seninp.jmotif.sax.SAXException;
import net.seninp.jmotif.sax.TSProcessor;
import net.seninp.jmotif.text.Params;
import net.seninp.jmotif.text.TextProcessor;
import net.seninp.jmotif.text.WordBag;

/**
 * Shared SAX-VSM train/test evaluation used by the CLI and golden tests.
 */
public final class SAXVSMEvaluator {

  private SAXVSMEvaluator() {
  }

  public static final class Result {
    private final double accuracy;
    private final double error;
    private final int correct;
    private final int total;

    public Result(double accuracy, double error, int correct, int total) {
      this.accuracy = accuracy;
      this.error = error;
      this.correct = correct;
      this.total = total;
    }

    public double getAccuracy() {
      return accuracy;
    }

    public double getError() {
      return error;
    }

    public int getCorrect() {
      return correct;
    }

    public int getTotal() {
      return total;
    }
  }

  /**
   * Trains on one data set and classifies every series of the other. A test series whose class
   * does not occur in the training data counts as misclassified.
   * 
   * @param trainData the training series by class label.
   * @param testData the test series by class label.
   * @param params the SAX parameters.
   * @return the accuracy over all test series.
   * @throws SAXException if SAX fails.
   * @throws IllegalArgumentException if either data set holds no series, or the parameters do not
   *         fit the series.
   */
  public static Result evaluate(Map<String, List<double[]>> trainData,
      Map<String, List<double[]>> testData, Params params) throws SAXException {
    requireSeries(trainData, "training");
    requireSeries(testData, "test");
    params.validate(
        Math.min(Params.shortestSeries(trainData), Params.shortestSeries(testData)));
    TextProcessor tp = new TextProcessor();
    List<WordBag> bags = tp.labeledSeries2WordBags(trainData, params);
    HashMap<String, HashMap<String, Double>> tfidf = tp.computeTFIDF(bags);

    int total = 0;
    int correct = 0;
    // classify() never answers a label absent from training, so such a series counts as a miss
    for (Entry<String, List<double[]>> e : testData.entrySet()) {
      for (double[] series : e.getValue()) {
        correct += tp.classify(e.getKey(), series, tfidf, params);
        total++;
      }
    }

    double accuracy = (double) correct / (double) total;
    return new Result(accuracy, 1.0d - accuracy, correct, total);
  }

  /**
   * Rejects a data set without series, on which no accuracy is defined.
   * 
   * @param data the series by class label.
   * @param name the data set's name for the message, such as "training".
   * @throws IllegalArgumentException if data holds no series.
   */
  public static void requireSeries(Map<String, List<double[]>> data, String name) {
    for (List<double[]> series : data.values()) {
      if (!series.isEmpty()) {
        return;
      }
    }
    throw new IllegalArgumentException("the " + name + " data hold no series");
  }

  /**
   * Rejects a data set with a series of NaN only, or with an infinite value, which
   * TSProcessor.interpolateNaN cannot impute. The command lines call it after loading, so that such a series gives one Error: line
   * instead of a stack trace from the word-bag code. The data are not modified.
   *
   * @param data the series by class label.
   * @param name the data set's name for the message, such as "training".
   * @param file the file the data came from, for the message.
   * @throws IllegalArgumentException naming the data set and the file if a series is all NaN or
   *         holds an infinite value.
   */
  public static void requireImputable(Map<String, List<double[]>> data, String name,
      String file) {
    for (List<double[]> series : data.values()) {
      for (double[] s : series) {
        try {
          TSProcessor.interpolateNaN(s);
        }
        catch (IllegalArgumentException e) {
          throw new IllegalArgumentException(
              "the " + name + " data " + file + ": " + e.getMessage(), e);
        }
      }
    }
  }
}
