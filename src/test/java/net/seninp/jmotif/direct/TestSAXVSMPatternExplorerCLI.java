package net.seninp.jmotif.direct;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import net.seninp.jmotif.CLIRunner;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;

/**
 * The pattern explorer's command line, run in a child JVM.
 */
public class TestSAXVSMPatternExplorerCLI {

  private static final String TRAIN = "src/resources/data/Gun_Point/Gun_Point_TRAIN";
  private static final String TEST = "src/resources/data/Gun_Point/Gun_Point_TEST";

  @Test
  public void testBadParametersAreRejected() throws Exception {
    // Gun_Point series have 150 points; window 151 used to end in IndexOutOfBoundsException
    CLIRunner.Run run = CLIRunner.run(List.of(), 60, SAXVSMPatternExplorer.class, TRAIN, TEST,
        "151", "4", "3", "EXACT");
    assertNotNull(run.exitCode);
    assertNotEquals(0, run.exitCode.intValue());
    assertEquals("Error: SAX window size 151 must be between 2 and the series length, 150",
        run.stderr.trim());
  }

  @Test
  public void testTrainingClassWithoutTestSeries() throws Exception {
    // used to end in NullPointerException after printing the patterns
    CLIRunner.Run run = CLIRunner.run(List.of(), 60, SAXVSMPatternExplorer.class, TRAIN,
        CLIRunner.withoutClass(TEST, 2), "33", "17", "15", "EXACT");
    assertEquals(run.stderr, Integer.valueOf(0), run.exitCode);
    assertTrue(run.stdout.contains("Missclassified for Class key: 2"));
  }

  /**
   * SVM-13: a parameter error names its cause in one Error: line and exits -10. Before, every
   * such error printed "There was parameters error...." and nothing else.
   */
  @Test
  public void testParameterErrorsNameTheirCause() throws Exception {
    String strategies = Arrays.toString(NumerosityReductionStrategy.values());
    String[][] args = { {}, { TRAIN, TEST, "33", "17" }, { TRAIN, TEST, "33", "17", "15" },
        { TRAIN, TEST, "x", "17", "15", "EXACT" }, { TRAIN, TEST, "33", "17.5", "15", "EXACT" },
        { TRAIN, TEST, "33", "17", "fifteen", "EXACT" }, { TRAIN, TEST, "33", "17", "15", "FOO" },
        // the numbers are checked before the data are read
        { "no-such-file", TEST, "x", "17", "15", "EXACT" } };
    String[] message = {
        "Error: expected 6 arguments: train file, test file, window size, PAA size, alphabet size,"
            + " strategy; got 0",
        "Error: expected 6 arguments: train file, test file, window size, PAA size, alphabet size,"
            + " strategy; got 4",
        "Error: expected 6 arguments: train file, test file, window size, PAA size, alphabet size,"
            + " strategy; got 5",
        "Error: window size must be an integer, got x",
        "Error: PAA size must be an integer, got 17.5",
        "Error: alphabet size must be an integer, got fifteen",
        "Error: unknown numerosity reduction strategy FOO, expected one of " + strategies,
        "Error: window size must be an integer, got x" };
    for (int i = 0; i < args.length; i++) {
      String what = String.join(" ", args[i]);
      CLIRunner.Run run = CLIRunner.run(List.of(), 60, SAXVSMPatternExplorer.class, args[i]);
      assertNotNull(what, run.exitCode);
      // exit -10: 246 on Linux and macOS, -10 on Windows
      assertEquals(what, 246, run.exitCode.intValue() & 0xFF);
      assertEquals(what, message[i], run.stderr.strip());
      assertTrue(what, run.stdout.isEmpty());
    }
  }

  @Test
  public void testUnreadableDataNamesTheFile() throws Exception {
    Path dir = Files.createTempDirectory("sax-vsm-explorer");
    String missing = dir.resolve("no-such-file").toString();
    String empty = Files.createFile(dir.resolve("empty")).toString();
    String malformed = Files.writeString(dir.resolve("malformed"), "1 0.5 abc 0.7\n").toString();
    String[][] args = { { missing, TEST, "33", "17", "15", "EXACT" },
        { TRAIN, missing, "33", "17", "15", "EXACT" }, { empty, TEST, "33", "17", "15", "EXACT" },
        { TRAIN, malformed, "33", "17", "15", "EXACT" } };
    String[] prefix = { "Error: cannot read the training data: " + missing,
        "Error: cannot read the test data: " + missing,
        "Error: the training data " + empty + " hold no series",
        "Error: cannot read the test data " + malformed + ": java.lang.NumberFormatException" };
    for (int i = 0; i < args.length; i++) {
      String what = String.join(" ", args[i]);
      CLIRunner.Run run = CLIRunner.run(List.of(), 60, SAXVSMPatternExplorer.class, args[i]);
      assertNotNull(what, run.exitCode);
      assertEquals(what, 246, run.exitCode.intValue() & 0xFF);
      assertTrue(what + ": " + run.stderr, run.stderr.startsWith(prefix[i]));
      assertEquals(what + ": " + run.stderr, 1, run.stderr.strip().lines().count());
    }
  }
}
