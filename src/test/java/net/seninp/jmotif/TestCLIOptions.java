package net.seninp.jmotif;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import net.seninp.jmotif.cluster.SAXVSMClusteringCLI;
import net.seninp.jmotif.direct.SAXVSMDirectSampler;

/**
 * The classifier, sampler and clustering command lines, run in a child JVM: an argument they do
 * not know prints one Error: line and exits -10; --help prints the usage and exits 0. Before,
 * JCommander put unknown arguments into an unused list and the tools ran on their defaults.
 */
public class TestCLIOptions {

  private static final String GUN_TRAIN = "src/resources/data/Gun_Point/Gun_Point_TRAIN";
  private static final String GUN_TEST = "src/resources/data/Gun_Point/Gun_Point_TEST";
  private static final String CBF_TRAIN = "src/resources/data/cbf/CBF_TRAIN";

  /** A valid command line for each tool; each runs in a few seconds and exits 0. */
  private static final Object[][] TOOLS = {
      { SAXVSMClassifier.class,
          new String[] { "-train", GUN_TRAIN, "-test", GUN_TEST, "-w", "33", "-p", "17", "-a",
              "15" } },
      { SAXVSMDirectSampler.class,
          new String[] { "-train", GUN_TRAIN, "-test", GUN_TEST, "-wmin", "30", "-wmax", "40",
              "-pmin", "4", "-pmax", "6", "-amin", "3", "-amax", "4", "-i", "1", "--seed",
              "7" } },
      { SAXVSMClusteringCLI.class, new String[] { "-train", CBF_TRAIN, "-k", "3" } } };

  private static CLIRunner.Run run(Class<?> main, String[] valid, String... extra)
      throws Exception {
    List<String> args = new ArrayList<String>(Arrays.asList(valid));
    args.addAll(Arrays.asList(extra));
    return CLIRunner.run(List.of(), 120, main, args.toArray(new String[args.size()]));
  }

  @Test
  public void testUnknownArgumentIsAnErrorLine() throws Exception {
    // -x: a single-dash unknown option is an option too, not a stray word
    String[][] bad = { { "--bogus", "5" }, { "-x" }, { "stray" }, { "--threshold=0.5" },
        { "--seed=7" } };
    String[] message = { "Error: unknown option: --bogus", "Error: unknown option: -x",
        "Error: unexpected argument: stray", "Error: unknown option: --threshold=0.5",
        "Error: unknown option: --seed=7" };
    for (Object[] tool : TOOLS) {
      Class<?> main = (Class<?>) tool[0];
      for (int i = 0; i < bad.length; i++) {
        CLIRunner.Run run = run(main, (String[]) tool[1], bad[i]);
        String what = main.getSimpleName() + " " + String.join(" ", bad[i]);
        assertNotNull(what + " did not stop within the timeout", run.exitCode);
        assertEquals(what, message[i], run.stderr.trim());
        // exit -10: 246 on Linux and macOS, -10 on Windows
        assertEquals(what + " exit code", 246, run.exitCode.intValue() & 0xFF);
      }
    }
  }

  /**
   * SVM-13: the classifier and the sampler need -train and -test. Without either they read a
   * null file name and ended in a NullPointerException stack trace. The tools log at INFO here,
   * so a check moved after the parameter banner or the data loading shows up on stdout.
   */
  @Test
  public void testMissingDataOptionIsAnErrorLine() throws Exception {
    Class<?>[] tools = { SAXVSMClassifier.class, SAXVSMDirectSampler.class };
    String[][] args = { { "-test", GUN_TEST }, { "-train", GUN_TRAIN },
        { "--threshold", "0.5" } };
    // without either, JCommander names both, in the order of its own hash map
    String[][] message = { { "Error: The following option is required: [--train_data | -train]" },
        { "Error: The following option is required: [--test_data | -test]" },
        { "Error: The following options are required: [--train_data | -train], "
            + "[--test_data | -test]",
            "Error: The following options are required: [--test_data | -test], "
                + "[--train_data | -train]" } };
    for (Class<?> main : tools) {
      for (int i = 0; i < args.length; i++) {
        CLIRunner.Run run = CLIRunner.run(List.of("net.seninp.jmotif=INFO"), 60, main, args[i]);
        String what = main.getSimpleName() + " " + String.join(" ", args[i]);
        assertNotNull(what + " did not stop within the timeout", run.exitCode);
        assertTrue(what + ": " + run.stderr, List.of(message[i]).contains(run.stderr.trim()));
        assertEquals(what + " exit code", 246, run.exitCode.intValue() & 0xFF);
        assertEquals(what + " printed before the error", List.of(), run.stdout);
      }
    }
  }

  @Test
  public void testValidCommandLinesRun() throws Exception {
    for (Object[] tool : TOOLS) {
      CLIRunner.Run run = run((Class<?>) tool[0], (String[]) tool[1]);
      assertEquals(((Class<?>) tool[0]).getSimpleName() + ": " + run.stderr, Integer.valueOf(0),
          run.exitCode);
    }
  }

  @Test
  public void testHelpPrintsTheUsage() throws Exception {
    for (Object[] tool : TOOLS) {
      Class<?> main = (Class<?>) tool[0];
      for (String help : new String[] { "--help", "-h" }) {
        CLIRunner.Run run = CLIRunner.run(List.of(), 60, main, help);
        String what = main.getSimpleName() + " " + help;
        assertEquals(what + ": " + run.stderr, Integer.valueOf(0), run.exitCode);
        assertTrue(what + ": " + run.stdout, run.stdout.get(0).startsWith("Usage: "));
        assertTrue(what + ": " + run.stdout, run.stdout.contains("    --help, -h"));
        assertEquals(what, "", run.stderr);
      }
    }
  }

  /**
   * Ruling 8: -train and -test are JCommander required options, so the usage text marks them
   * with "*", as it already marked the clustering tool's -train.
   */
  @Test
  public void testUsageMarksRequiredOptions() throws Exception {
    Object[][] tools = { { SAXVSMClassifier.class, true }, { SAXVSMDirectSampler.class, true },
        { SAXVSMClusteringCLI.class, false } };
    for (Object[] tool : tools) {
      Class<?> main = (Class<?>) tool[0];
      CLIRunner.Run run = CLIRunner.run(List.of(), 60, main, "--help");
      String what = main.getSimpleName() + ": " + run.stdout;
      assertEquals(what, Integer.valueOf(0), run.exitCode);
      assertTrue(what, run.stdout.contains("  * --train_data, -train"));
      assertEquals(what, (Boolean) tool[1], run.stdout.contains("  * --test_data, -test"));
    }
  }

  /**
   * Ruling 11: an argument that starts with @ is taken literally. JCommander used to read it as
   * a file of arguments, so @file holding "--help" printed the usage and exited 0.
   */
  @Test
  public void testAtSignArgumentIsLiteral() throws Exception {
    Path file = Files.createTempFile("sax-vsm-args", ".txt");
    Files.writeString(file, "--help\n");
    String arg = "@" + file;
    for (Object[] tool : TOOLS) {
      Class<?> main = (Class<?>) tool[0];
      CLIRunner.Run run = run(main, (String[]) tool[1], arg);
      String what = main.getSimpleName() + " " + arg;
      assertNotNull(what + " did not stop within the timeout", run.exitCode);
      assertEquals(what + ": " + run.stdout, "Error: unexpected argument: " + arg,
          run.stderr.trim());
      assertEquals(what + " exit code", 246, run.exitCode.intValue() & 0xFF);
    }
  }

  /** A copy of a UCR file with one more series, of NaN only, in the first line's class. */
  private static String withNaNSeries(String file) throws Exception {
    List<String> lines = new ArrayList<String>(Files.readAllLines(Path.of(file)));
    String[] first = lines.get(0).trim().split("\\s+");
    StringBuilder sb = new StringBuilder(first[0]);
    for (int i = 1; i < first.length; i++) {
      sb.append(" NaN");
    }
    lines.add(sb.toString());
    Path res = Files.createTempFile("sax-vsm-nan", ".txt");
    Files.write(res, lines);
    return res.toString();
  }

  /**
   * Ruling 1, with the coordinator's choice recorded for the maintainer: a series of NaN only,
   * which cannot be imputed, gives one Error: line naming the file and exit -10. Before, the
   * classifier and the sampler ended with a stack trace and exit 1, and the clustering tool with
   * "There was an error...." and a stack trace.
   */
  @Test
  public void testAllNaNSeriesIsAnErrorLine() throws Exception {
    for (Object[] tool : TOOLS) {
      Class<?> main = (Class<?>) tool[0];
      String[] valid = (String[]) tool[1];
      for (int i = 0; i < valid.length; i++) {
        if (!"-train".equals(valid[i]) && !"-test".equals(valid[i])) {
          continue;
        }
        String[] args = valid.clone();
        args[i + 1] = withNaNSeries(valid[i + 1]);
        int length = Files.readAllLines(Path.of(valid[i + 1])).get(0).trim().split("\\s+").length
            - 1;
        String role = "-train".equals(valid[i]) ? "training" : "test";
        CLIRunner.Run run = CLIRunner.run(List.of(), 120, main, args);
        String what = main.getSimpleName() + " " + valid[i] + " with a series of NaN only";
        assertNotNull(what + " did not stop within the timeout", run.exitCode);
        assertEquals(what, "Error: the " + role + " data " + args[i + 1]
            + ": unable to impute NaN: all " + length + " values of the series are NaN",
            run.stderr.trim());
        assertEquals(what + " exit code", 246, run.exitCode.intValue() & 0xFF);
      }
    }
  }

}
