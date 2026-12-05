package net.seninp.jmotif.cluster;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.After;
import org.junit.Test;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;

public class TestSAXVSMClusteringCLI {

  private static final double TOL = 1e-12;

  @After
  public void resetParams() {
    SAXVSMClusteringParams.TRAIN_FILE = null;
    SAXVSMClusteringParams.K = 3;
    SAXVSMClusteringParams.METHOD = "kmeans";
    SAXVSMClusteringParams.LINKAGE = "single";
    SAXVSMClusteringParams.INIT = "furthest_first";
    SAXVSMClusteringParams.SEED = 0L;
    SAXVSMClusteringParams.NEWICK_OUT = null;
    SAXVSMClusteringParams.SAX_WINDOW_SIZE = 30;
    SAXVSMClusteringParams.SAX_PAA_SIZE = 4;
    SAXVSMClusteringParams.SAX_ALPHABET_SIZE = 3;
    SAXVSMClusteringParams.SAX_NR_STRATEGY = NumerosityReductionStrategy.EXACT;
    SAXVSMClusteringParams.SAX_NORM_THRESHOLD = 0.01;
  }

  @Test
  public void cbfKMeansGoldenSummary() throws Exception {
    SAXVSMClusteringParams.TRAIN_FILE = "src/resources/data/cbf/CBF_TRAIN";
    SAXVSMClusteringParams.K = 3;
    SAXVSMClusteringParams.METHOD = "kmeans";
    SAXVSMClusteringParams.INIT = "furthest_first";
    SAXVSMClusteringParams.SEED = 2L;
    SAXVSMClusteringParams.SAX_WINDOW_SIZE = 60;
    SAXVSMClusteringParams.SAX_PAA_SIZE = 8;
    SAXVSMClusteringParams.SAX_ALPHABET_SIZE = 6;

    SAXVSMClusteringCLI.Result result = SAXVSMClusteringCLI.execute();
    assertEquals(
        "clustering results: method kmeans, strategy EXACT, window 60, PAA 8, alphabet 6, k 3, init furthest_first, seed 2, purity 0.90",
        result.summaryLine);
    assertNull(result.newick);
    assertEquals(3, result.clusterLines.length);
  }

  @Test
  public void cbfHierarchicalGoldenSummary() throws Exception {
    SAXVSMClusteringParams.TRAIN_FILE = "src/resources/data/cbf/CBF_TRAIN";
    SAXVSMClusteringParams.K = 3;
    SAXVSMClusteringParams.METHOD = "hierarchical";
    SAXVSMClusteringParams.LINKAGE = "single";
    SAXVSMClusteringParams.SAX_WINDOW_SIZE = 60;
    SAXVSMClusteringParams.SAX_PAA_SIZE = 8;
    SAXVSMClusteringParams.SAX_ALPHABET_SIZE = 6;

    SAXVSMClusteringCLI.Result result = SAXVSMClusteringCLI.execute();
    assertEquals(
        "clustering results: method hierarchical, strategy EXACT, window 60, PAA 8, alphabet 6, k 3, linkage single, purity 1.00",
        result.summaryLine);
    assertNotNull(result.newick);
    assertEquals(3, result.clusterLines.length);
  }

  @Test
  public void usageExitWhenNoArgs() {
    assertEquals(-10, SAXVSMClusteringCLI.run(new String[0]));
  }

  @Test
  public void windowLongerThanSeriesIsRejected() {
    PrintStream err = System.err;
    ByteArrayOutputStream captured = new ByteArrayOutputStream();
    System.setErr(new PrintStream(captured, true, StandardCharsets.UTF_8));
    try {
      // CBF series have 128 points
      assertEquals(-10, SAXVSMClusteringCLI
          .run(new String[] { "-train", "src/resources/data/cbf/CBF_TRAIN", "-w", "129" }));
    }
    finally {
      System.setErr(err);
    }
    assertEquals("Error: SAX window size 129 must be between 2 and the series length, 128",
        captured.toString(StandardCharsets.UTF_8).trim());
  }

  @Test
  public void thresholdNotAboveZeroIsRejected() {
    // threshold 0 used to be accepted: a flat window was divided by its zero SD
    // +Inf used to run: every window became zeros
    String[][] cases = { { "0", "0.0" }, { "-0.01", "-0.01" }, { "NaN", "NaN" },
        { "Infinity", "Infinity" } };
    for (String[] c : cases) {
      PrintStream err = System.err;
      ByteArrayOutputStream captured = new ByteArrayOutputStream();
      System.setErr(new PrintStream(captured, true, StandardCharsets.UTF_8));
      try {
        assertEquals(c[0], -10, SAXVSMClusteringCLI.run(new String[] { "-train",
            "src/resources/data/cbf/CBF_TRAIN", "--threshold", c[0] }));
      }
      finally {
        System.setErr(err);
      }
      assertEquals("Error: SAX normalization threshold must be finite and > 0, got " + c[1],
          captured.toString(StandardCharsets.UTF_8).trim());
    }
  }

  @Test
  public void smallPositiveThresholdIsAccepted() {
    PrintStream out = System.out;
    System.setOut(new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8));
    try {
      assertEquals(0, SAXVSMClusteringCLI.run(new String[] { "-train",
          "src/resources/data/cbf/CBF_TRAIN", "--threshold", "0.01" }));
    }
    finally {
      System.setOut(out);
    }
  }

  @Test
  public void malformedDataFileReportsItsError() throws Exception {
    Path file = Files.createTempFile("sax-vsm-bad", ".txt");
    Files.writeString(file, "1 0.5 1.2.3 0.7\n");
    PrintStream err = System.err;
    ByteArrayOutputStream captured = new ByteArrayOutputStream();
    System.setErr(new PrintStream(captured, true, StandardCharsets.UTF_8));
    try {
      assertEquals(-10, SAXVSMClusteringCLI.run(new String[] { "-train", file.toString() }));
    }
    finally {
      System.setErr(err);
      Files.delete(file);
    }
    // only the parameter check reports one line; a parse error keeps its stack trace
    assertTrue(captured.toString(StandardCharsets.UTF_8).contains("NumberFormatException"));
  }
}
