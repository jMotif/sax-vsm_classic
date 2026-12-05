package net.seninp.jmotif.text;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Before;
import org.junit.Test;
import net.seninp.jmotif.NaNHoles;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.sax.SAXException;
import net.seninp.jmotif.sax.SAXProcessor;
import net.seninp.jmotif.sax.alphabet.NormalAlphabet;
import net.seninp.jmotif.sax.datastructure.SAXRecord;
import net.seninp.jmotif.sax.datastructure.SAXRecords;
import net.seninp.util.UCRUtils;

/**
 * Test the text utilities class.
 * 
 * @author psenin
 * 
 */
public class TestTextProcessor {

  private static final String[][] BAG1 = { { "the", "3" }, { "brown", "5" }, { "cow", "2" } };
  private static final String[][] BAG2 = { { "the", "3" }, { "green", "2" }, { "hill", "3" },
      { "cow", "2" }, { "grass", "4" } };
  private static final String[][] BAG3 = { { "the", "3" }, { "hill", "2" }, { "meadow", "4" },
      { "cow", "4" }, { "air", "2" } };
  private static final String TRAIN_FILE = "src/resources/data/cbf/CBF_TRAIN";

  private WordBag bag1;
  private WordBag bag2;
  private WordBag bag3;
  private HashMap<String, WordBag> bags;

  private TextProcessor tp;

  /**
   * Test set-up.
   */
  @Before
  public void setUp() {
    tp = new TextProcessor();
    bag1 = buildBag("bag1", BAG1);
    bag2 = buildBag("bag2", BAG2);
    bag3 = buildBag("bag3", BAG3);
    bags = new HashMap<String, WordBag>();
    bags.put(bag1.getLabel(), bag1);
    bags.put(bag2.getLabel(), bag2);
    bags.put(bag3.getLabel(), bag3);
  }

  /**
   * Test the term frequency method.
   */
  @Test
  public void testTF() {
    assertTrue(Double.valueOf(3.0D / 5D).doubleValue() == tp.normalizedTF(bag1, BAG1[0][0]));
    assertTrue(Double.valueOf(2.0D / 4D).doubleValue() == tp.normalizedTF(bag2, BAG2[1][0]));
    assertTrue(Double.valueOf(4.0D / 4D).doubleValue() == tp.normalizedTF(bag3, BAG3[3][0]));
  }

  /**
   * Test the document frequency method.
   */
  @Test
  public void testDF() {
    assertTrue(3 == tp.df(bags, "the"));
    assertTrue(1 == tp.df(bags, "meadow"));
  }

  /**
   * Test inverse document frequency method.
   */
  @Test
  public void testIDF() {
    assertTrue(Double.POSITIVE_INFINITY == tp.idf(bags, "non"));
    assertTrue(1.0D == tp.idf(bags, "the"));
    assertTrue(3.0D / 2.0D == tp.idf(bags, "hill"));
    assertTrue(3.0D / 1.0D == tp.idf(bags, "air"));
  }

  /**
   * Zero-norm vectors must stay all-zero (no NaN from 0/0).
   */
  @Test
  public void testNormalizeToUnitVectorZeroVector() {
    HashMap<String, Double> zero = new HashMap<String, Double>();
    zero.put("a", 0.0);
    zero.put("b", 0.0);
    HashMap<String, Double> result = tp.normalizeToUnitVector(zero);
    assertEquals(0.0, result.get("a").doubleValue(), 0.0);
    assertEquals(0.0, result.get("b").doubleValue(), 0.0);
  }

  /**
   * Empty training vocabulary must fail clearly, not with ArrayIndexOutOfBoundsException.
   */
  @Test
  public void testClassifyEmptyTfidf() {
    WordBag test = new WordBag("test");
    test.addWord("foo", 1);
    HashMap<String, HashMap<String, Double>> tfidf = new HashMap<String, HashMap<String, Double>>();
    try {
      tp.classify("label", test, tfidf);
      fail("expected IllegalArgumentException");
    }
    catch (IllegalArgumentException e) {
      assertTrue(e.getMessage().contains("tfidf must not be empty"));
    }
  }

  /**
   * Test tf-idf statistics.
   */
  @Test
  public void testTFIDF() {
    HashMap<String, HashMap<String, Double>> tfidf = tp.computeTFIDF(bags.values());
    assertTrue(0.0D == tfidf.get("bag1").get("the"));

    // Cross-implementation alignment: computeTFIDF uses log1p TF, ln(1 + tf),
    // and a natural-log IDF, ln(N / df), to match saxpy and jmotif-R.
    double tfHill2 = Math.log(1.0D + bag2.getWordFrequency("hill").doubleValue());
    double tfHill3 = Math.log(1.0D + bag3.getWordFrequency("hill").doubleValue());

    double idfHill = tp.idf(bags, "hill");

    double tfidfHill2 = tfHill2 * Math.log(idfHill);

    double tfidfHill3 = tfHill3 * Math.log(idfHill);

    assertTrue(tfidfHill2 == tfidf.get("bag2").get("hill"));

    assertTrue(tfidfHill3 == tfidf.get("bag3").get("hill"));
  }

  /**
   * private method for building test bag objects.
   * 
   * @param name The bag name.
   * @param data The test data.
   * @return The wordBag class.
   */
  private WordBag buildBag(String name, String[][] data) {
    WordBag res = new WordBag(name);
    for (String[] d : data) {
      res.addWord(d[0], Integer.valueOf(d[1]));
    }
    return res;
  }

  /**
   * Test time series to the bag conversion.
   * 
   * @throws SAXException if error occurs.
   */
  @Test
  public void testSeriesToBag() throws SAXException {
    Map<String, List<double[]>> trainData = null;
    try {
      trainData = UCRUtils.readUCRData(TRAIN_FILE);
    }
    catch (NumberFormatException e) {
      fail("exception shall not be thrown!");
    }
    catch (IOException e) {
      fail("exception shall not be thrown!");
    }

    double[] series = trainData.get("1").get(0);

    SAXProcessor sp = new SAXProcessor();
    NormalAlphabet na = new NormalAlphabet();

    int slidingWindowSize = 30;
    int paaSize = 6;
    int alphabetSize = 3;
    NumerosityReductionStrategy numerosityRedStrategy = NumerosityReductionStrategy.NONE;
    double normThreshold = 0.01;

    // test NONE
    //
    SAXRecords sax = sp.ts2saxViaWindow(series, slidingWindowSize, paaSize,
        na.getCuts(alphabetSize), numerosityRedStrategy, normThreshold);
    WordBag bag = tp.seriesToWordBag("series1", series,
        new Params(slidingWindowSize, paaSize, alphabetSize, normThreshold, numerosityRedStrategy));
    for (SAXRecord sr : sax) {
      String word = String.valueOf(sr.getPayload());
      int freq = sr.getIndexes().size();
      assertEquals(freq, bag.getInternalWords().get(word).get());
    }

    // test EXACT
    //
    numerosityRedStrategy = NumerosityReductionStrategy.EXACT;
    sax = sp.ts2saxViaWindow(series, slidingWindowSize, paaSize, na.getCuts(alphabetSize),
        numerosityRedStrategy, normThreshold);
    bag = tp.seriesToWordBag("series1", series,
        new Params(slidingWindowSize, paaSize, alphabetSize, normThreshold, numerosityRedStrategy));

    for (SAXRecord sr : sax) {
      String word = String.valueOf(sr.getPayload());
      int freq = sr.getIndexes().size();
      assertEquals(freq, bag.getInternalWords().get(word).get());
    }

    // test MINDIST
    //
    numerosityRedStrategy = NumerosityReductionStrategy.MINDIST;
    sax = sp.ts2saxViaWindow(series, slidingWindowSize, paaSize, na.getCuts(alphabetSize),
        numerosityRedStrategy, normThreshold);
    bag = tp.seriesToWordBag("series1", series, new Params(slidingWindowSize, paaSize, alphabetSize,
        normThreshold, numerosityRedStrategy, 0.01));

    for (SAXRecord sr : sax) {
      String word = String.valueOf(sr.getPayload());
      int freq = sr.getIndexes().size();
      assertEquals(freq, bag.getInternalWords().get(word).get());
    }

  }

  /**
   * The word-bag methods reject a normalization threshold that is not finite and above 0.
   */
  @Test
  public void testThresholdNotAboveZeroIsRejected() throws SAXException {
    double[] flat = new double[40];
    Map<String, List<double[]>> data = Map.of("1", List.of(flat));
    // +Inf used to give one word of zeros per series
    for (double t : new double[] { 0.0, -0.01, Double.NaN, Double.POSITIVE_INFINITY,
        Double.NEGATIVE_INFINITY }) {
      // at 0 the flat windows used to be divided by their zero SD and gave a bag of NaN words
      Params p = new Params(20, 4, 4, t, NumerosityReductionStrategy.NONE);
      String expected = "SAX normalization threshold must be finite and > 0, got " + t;
      assertEquals(expected, assertThrows(IllegalArgumentException.class,
          () -> tp.seriesToWordBag("flat", flat, p)).getMessage());
      assertEquals(expected, assertThrows(IllegalArgumentException.class,
          () -> tp.labeledSeries2WordBags(data, p)).getMessage());
      assertEquals(expected, assertThrows(IllegalArgumentException.class,
          () -> tp.perSeriesWordBags(data, p)).getMessage());
      assertEquals(expected, assertThrows(IllegalArgumentException.class,
          () -> tp.classify("1", flat, new HashMap<String, HashMap<String, Double>>(), p))
          .getMessage());
    }
    // a flat window below the threshold becomes zeros, which PAA 4 and alphabet 4 map to "cccc"
    for (double t : new double[] { 0.01, Double.MAX_VALUE }) {
      WordBag bag = tp.seriesToWordBag("flat", flat,
          new Params(20, 4, 4, t, NumerosityReductionStrategy.NONE));
      assertEquals(String.valueOf(t), Map.of("cccc", 21), bag.getWords());
    }
  }

  /**
   * SVM-8: seriesToWordBag checks window, PAA and alphabet against the series it converts, with
   * the messages of Params.validate. Before, it checked only the threshold: a window longer than
   * the series gave an empty bag, PAA 0 a bag of empty words, and a bad alphabet size a
   * SAXException.
   */
  @Test
  public void testSaxParametersAreCheckedAgainstTheSeries() throws SAXException {
    double[] series = new double[40];
    for (int i = 0; i < series.length; i++) {
      series[i] = Math.sin(i / 3.0);
    }
    Object[][] bad = {
        { 41, 4, 4, "SAX window size 41 must be between 2 and the series length, 40" },
        { 1, 1, 4, "SAX window size 1 must be between 2 and the series length, 40" },
        { 20, 0, 4, "SAX PAA size 0 must be between 1 and the window size, 20" },
        { 20, 21, 4, "SAX PAA size 21 must be between 1 and the window size, 20" },
        { 20, 4, 1, "SAX alphabet size 1 must be between 2 and 20" },
        { 20, 4, 21, "SAX alphabet size 21 must be between 2 and 20" } };
    Map<String, List<double[]>> data = Map.of("1", List.of(series));
    for (Object[] c : bad) {
      Params p = new Params((Integer) c[0], (Integer) c[1], (Integer) c[2], 0.01,
          NumerosityReductionStrategy.EXACT);
      assertEquals(p.toString(), c[3], assertThrows(p.toString(), IllegalArgumentException.class,
          () -> tp.seriesToWordBag("s", series, p)).getMessage());
      assertEquals(p.toString(), c[3], assertThrows(p.toString(), IllegalArgumentException.class,
          () -> tp.perSeriesWordBags(data, p)).getMessage());
    }
    // the bounds themselves are accepted
    assertEquals(1, tp.seriesToWordBag("s", series,
        new Params(40, 4, 20, 0.01, NumerosityReductionStrategy.EXACT)).getWords().size());
    // window 2 without numerosity reduction: one word per window, 39 in all
    assertEquals(39, tp.seriesToWordBag("s", series,
        new Params(2, 2, 2, 0.01, NumerosityReductionStrategy.NONE)).getWords().values().stream()
        .mapToInt(Integer::intValue).sum());
  }

  private static Map<String, Integer> words(WordBag bag) {
    return bag.getWords();
  }

  private static Map<String, Map<String, Integer>> words(List<WordBag> bags) {
    Map<String, Map<String, Integer>> res = new HashMap<String, Map<String, Integer>>();
    for (WordBag b : bags) {
      res.put(b.getLabel(), b.getWords());
    }
    return res;
  }

  /**
   * Ruling 1: NaN values are replaced by linear interpolation before the conversion, so a series
   * with NaN gives the words of its imputed copy. Before, every window holding a NaN became a
   * word of the first letter only ("aaaa" here).
   */
  @Test
  public void testNaNIsImputedBeforeConversion() throws Exception {
    Map<String, List<double[]>> data = UCRUtils.readUCRData(
        "src/resources/data/Gun_Point/Gun_Point_TRAIN");
    Map<String, List<double[]>> punched = NaNHoles.apply(data, false);
    Map<String, List<double[]>> filled = NaNHoles.apply(data, true);
    for (NumerosityReductionStrategy s : NumerosityReductionStrategy.values()) {
      Params p = new Params(30, 4, 4, 0.01, s);
      for (String label : punched.keySet()) {
        for (int i = 0; i < punched.get(label).size(); i++) {
          double[] holed = punched.get(label).get(i);
          assertEquals(s + " " + label + ":" + i,
              words(tp.seriesToWordBag("x", filled.get(label).get(i), p)),
              words(tp.seriesToWordBag("x", holed, p)));
          assertTrue("the caller's array keeps its NaN", Double.isNaN(holed[0]));
        }
      }
      assertEquals(s.toString(), words(tp.labeledSeries2WordBags(filled, p)),
          words(tp.labeledSeries2WordBags(punched, p)));
      assertEquals(s.toString(), words(tp.perSeriesWordBags(filled, p)),
          words(tp.perSeriesWordBags(punched, p)));
    }
    Params p = new Params(30, 4, 4, 0.01, NumerosityReductionStrategy.EXACT);
    HashMap<String, HashMap<String, Double>> tfidf = tp
        .normalizeToUnitVectors(tp.computeTFIDF(tp.labeledSeries2WordBags(data, p)));
    int same = 0;
    for (String label : punched.keySet()) {
      for (int i = 0; i < punched.get(label).size(); i++) {
        assertEquals(tp.classify(label, filled.get(label).get(i), tfidf, p),
            tp.classify(label, punched.get(label).get(i), tfidf, p));
        same++;
      }
    }
    assertEquals(50, same);
  }

  /** Ruling 1: a series of NaN only cannot be imputed. Before, it gave the bag {aaaa=1}. */
  @Test
  public void testAllNaNSeriesIsRejected() {
    double[] nan = new double[40];
    java.util.Arrays.fill(nan, Double.NaN);
    Params p = new Params(20, 4, 4, 0.01, NumerosityReductionStrategy.EXACT);
    String expected = "unable to impute NaN: all 40 values of the series are NaN";
    assertEquals(expected, assertThrows(IllegalArgumentException.class,
        () -> tp.seriesToWordBag("nan", nan, p)).getMessage());
    assertEquals(expected, assertThrows(IllegalArgumentException.class,
        () -> tp.perSeriesWordBags(Map.of("1", List.of(nan)), p)).getMessage());
  }
}
