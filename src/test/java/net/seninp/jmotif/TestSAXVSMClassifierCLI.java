package net.seninp.jmotif;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import net.seninp.util.UCRUtils;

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
        { "--threshold", "0", "Error: SAX normalization threshold must be finite and > 0, got 0.0" },
        { "--threshold", "-0.01", "Error: SAX normalization threshold must be finite and > 0, got -0.01" },
        { "--threshold", "NaN", "Error: SAX normalization threshold must be finite and > 0, got NaN" },
        // +Inf used to run: every window became zeros
        { "--threshold", "Infinity",
            "Error: SAX normalization threshold must be finite and > 0, got Infinity" } };
    for (String[] c : cases) {
      CLIRunner.Run run = CLIRunner.run(List.of(), 60, SAXVSMClassifier.class, "-train", TRAIN,
          "-test", TEST, c[0], c[1]);
      assertNotNull(run.exitCode);
      assertNotEquals(0, run.exitCode.intValue());
      // exit -10: 246 on Linux and macOS, -10 on Windows
      assertEquals(c[0] + " " + c[1] + " exit code", 246, run.exitCode.intValue() & 0xFF);
      assertEquals(c[2], run.stderr.trim());
    }
  }

  @Test
  public void testSmallPositiveThresholdIsAccepted() throws Exception {
    CLIRunner.Run run = CLIRunner.run(List.of(), 60, SAXVSMClassifier.class, "-train", TRAIN,
        "-test", TEST, "--threshold", "0.01");
    assertEquals(run.stderr, Integer.valueOf(0), run.exitCode);
  }

  /** Ruling 1: data files with NaN give the output of their imputed copies. */
  @Test
  public void testNaNIsImputed() throws Exception {
    Map<String, List<double[]>> train = UCRUtils.readUCRData(TRAIN);
    Map<String, List<double[]>> test = UCRUtils.readUCRData(TEST);
    String[] params = { "-w", "33", "-p", "17", "-a", "15", "--strategy", "NONE" };
    CLIRunner.Run filled = CLIRunner.run(List.of(), 60, SAXVSMClassifier.class,
        args(NaNHoles.write(NaNHoles.apply(train, true)),
            NaNHoles.write(NaNHoles.apply(test, true)), params));
    CLIRunner.Run punched = CLIRunner.run(List.of(), 60, SAXVSMClassifier.class,
        args(NaNHoles.write(NaNHoles.apply(train, false)),
            NaNHoles.write(NaNHoles.apply(test, false)), params));
    assertEquals(filled.stderr, Integer.valueOf(0), filled.exitCode);
    assertEquals(punched.stderr, Integer.valueOf(0), punched.exitCode);
    assertEquals(1, filled.stdout.size());
    assertEquals(filled.stdout, punched.stdout);
  }

  private static String[] args(String train, String test, String[] params) {
    List<String> res = new ArrayList<String>(List.of("-train", train, "-test", test));
    res.addAll(Arrays.asList(params));
    return res.toArray(new String[0]);
  }
}
