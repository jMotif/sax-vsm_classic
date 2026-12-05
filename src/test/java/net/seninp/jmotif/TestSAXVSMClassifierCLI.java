package net.seninp.jmotif;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import java.util.List;
import org.junit.Test;

/**
 * The classifier's command line, run in a child JVM.
 */
public class TestSAXVSMClassifierCLI {

  private static final String TRAIN = "src/resources/data/Gun_Point/Gun_Point_TRAIN";
  private static final String TEST = "src/resources/data/Gun_Point/Gun_Point_TEST";

  @Test
  public void testBadParametersAreRejected() throws Exception {
    // Gun_Point series have 150 points; -w 151 used to report accuracy 0.00, -a 21 to end in a
    // stack trace
    String[][] cases = { { "-w", "151",
        "Error: SAX window size 151 must be between 2 and the series length, 150" },
        { "-a", "21", "Error: SAX alphabet size 21 must be between 2 and 20" },
        // threshold 0 used to be accepted: a flat window was divided by its zero SD
        { "--threshold", "0", "Error: SAX normalization threshold must be > 0, got 0.0" },
        { "--threshold", "-0.01", "Error: SAX normalization threshold must be > 0, got -0.01" },
        { "--threshold", "NaN", "Error: SAX normalization threshold must be > 0, got NaN" } };
    for (String[] c : cases) {
      CLIRunner.Run run = CLIRunner.run(List.of(), 60, SAXVSMClassifier.class, "-train", TRAIN,
          "-test", TEST, c[0], c[1]);
      assertNotNull(run.exitCode);
      assertNotEquals(0, run.exitCode.intValue());
      assertEquals(c[2], run.stderr.trim());
    }
  }

  @Test
  public void testSmallPositiveThresholdIsAccepted() throws Exception {
    CLIRunner.Run run = CLIRunner.run(List.of(), 60, SAXVSMClassifier.class, "-train", TRAIN,
        "-test", TEST, "--threshold", "0.01");
    assertEquals(run.stderr, Integer.valueOf(0), run.exitCode);
  }
}
