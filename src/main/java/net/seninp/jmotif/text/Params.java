package net.seninp.jmotif.text;

import java.util.List;
import java.util.Map;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.sax.alphabet.NormalAlphabet;

/**
 * Parameters for sax-vsm transform.
 * 
 * @author psenin
 * 
 */
public class Params {

  protected int windowSize;
  protected int paaSize;
  protected int alphabetSize;
  protected double nThreshold;
  protected NumerosityReductionStrategy nrStartegy;
  protected double cvError;

  public Params(int windowSize, int paaSize, int alphabetSize, double nThreshold,
      NumerosityReductionStrategy nrStartegy, double cvError) {
    super();
    this.windowSize = windowSize;
    this.paaSize = paaSize;
    this.alphabetSize = alphabetSize;
    this.nThreshold = nThreshold;
    this.nrStartegy = nrStartegy;
    this.cvError = cvError;
  }

  public Params(int windowSize, int paaSize, int alphabetSize, double nThreshold,
      NumerosityReductionStrategy nrStartegy) {
    super();
    this.windowSize = windowSize;
    this.paaSize = paaSize;
    this.alphabetSize = alphabetSize;
    this.nThreshold = nThreshold;
    this.nrStartegy = nrStartegy;
    this.cvError = Double.NaN;
  }

  public int getWindowSize() {
    return windowSize;
  }

  public void setWindowSize(int windowSize) {
    this.windowSize = windowSize;
  }

  public int getPaaSize() {
    return paaSize;
  }

  public void setPaaSize(int paaSize) {
    this.paaSize = paaSize;
  }

  public int getAlphabetSize() {
    return alphabetSize;
  }

  public void setAlphabetSize(int alphabetSize) {
    this.alphabetSize = alphabetSize;
  }

  public double getnThreshold() {
    return nThreshold;
  }

  public void setnThreshold(double nThreshold) {
    this.nThreshold = nThreshold;
  }

  public NumerosityReductionStrategy getNrStartegy() {
    return nrStartegy;
  }

  public void setNrStartegy(NumerosityReductionStrategy nrStartegy) {
    this.nrStartegy = nrStartegy;
  }

  /** Preferred spelling; {@link #getNrStartegy()} is retained for compatibility. */
  public NumerosityReductionStrategy getNrStrategy() {
    return nrStartegy;
  }

  public void setNrStrategy(NumerosityReductionStrategy nrStrategy) {
    this.nrStartegy = nrStrategy;
  }

  /**
   * Checks the SAX parameters against the series they will discretize, so that every entry point
   * rejects the same bad input with the same message.
   * 
   * @param seriesLength the length of the shortest series.
   * @throws IllegalArgumentException naming the first bad value.
   */
  public void validate(int seriesLength) {
    if (windowSize < 2 || windowSize > seriesLength) {
      throw new IllegalArgumentException("SAX window size " + windowSize
          + " must be between 2 and the series length, " + seriesLength);
    }
    if (paaSize < 1 || paaSize > windowSize) {
      throw new IllegalArgumentException(
          "SAX PAA size " + paaSize + " must be between 1 and the window size, " + windowSize);
    }
    int maxAlphabet = new NormalAlphabet().getMaxSize();
    if (alphabetSize < 2 || alphabetSize > maxAlphabet) {
      throw new IllegalArgumentException(
          "SAX alphabet size " + alphabetSize + " must be between 2 and " + maxAlphabet);
    }
    checkThreshold(nThreshold);
  }

  /**
   * Checks a z-normalization threshold: it must be finite and above 0. A window whose standard
   * deviation is below the threshold becomes zeros; at 0 or below, a flat window passes that test
   * and is divided by its zero standard deviation, and at +Inf every window becomes zeros. Every
   * rejected value gets the same message.
   *
   * @param threshold the threshold.
   * @throws IllegalArgumentException if threshold is 0, negative, NaN or infinite.
   */
  public static void checkThreshold(double threshold) {
    // !(t > 0) rather than t <= 0, so that NaN is rejected too
    if (!(threshold > 0) || Double.isInfinite(threshold)) {
      throw new IllegalArgumentException(
          "SAX normalization threshold must be finite and > 0, got " + threshold);
    }
  }

  /**
   * The length of the shortest series in a labeled data set.
   * 
   * @param data the series by class label.
   * @return the shortest length, or Integer.MAX_VALUE for no series.
   */
  public static int shortestSeries(Map<String, List<double[]>> data) {
    int res = Integer.MAX_VALUE;
    for (List<double[]> series : data.values()) {
      for (double[] s : series) {
        res = Math.min(res, s.length);
      }
    }
    return res;
  }

  public double getCvError() {
    return cvError;
  }

  public void setCvError(double cvError) {
    this.cvError = cvError;
  }

  @Override
  public int hashCode() {
    final int prime = 31;
    int result = 1;
    result = prime * result + alphabetSize;
    long temp;
    temp = Double.doubleToLongBits(cvError);
    result = prime * result + (int) (temp ^ (temp >>> 32));
    temp = Double.doubleToLongBits(nThreshold);
    result = prime * result + (int) (temp ^ (temp >>> 32));
    result = prime * result + ((nrStartegy == null) ? 0 : nrStartegy.hashCode());
    result = prime * result + paaSize;
    result = prime * result + windowSize;
    return result;
  }

  @Override
  public boolean equals(Object obj) {
    if (this == obj)
      return true;
    if (obj == null)
      return false;
    if (getClass() != obj.getClass())
      return false;
    Params other = (Params) obj;
    if (alphabetSize != other.alphabetSize)
      return false;
    if (Double.doubleToLongBits(cvError) != Double.doubleToLongBits(other.cvError))
      return false;
    if (Double.doubleToLongBits(nThreshold) != Double.doubleToLongBits(other.nThreshold))
      return false;
    if (nrStartegy != other.nrStartegy)
      return false;
    if (paaSize != other.paaSize)
      return false;
    if (windowSize != other.windowSize)
      return false;
    return true;
  }

  @Override
  public String toString() {
    return "Params [windowSize=" + windowSize + ", paaSize=" + paaSize + ", alphabetSize="
        + alphabetSize + ", nThreshold=" + nThreshold + ", nrStrategy=" + nrStartegy + ", cvError="
        + cvError + "]";
  }

}
