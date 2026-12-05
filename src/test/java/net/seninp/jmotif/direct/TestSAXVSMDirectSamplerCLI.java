package net.seninp.jmotif.direct;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import net.seninp.jmotif.CLIRunner;

/**
 * The DiRect sampler's command line, run in a child JVM.
 */
public class TestSAXVSMDirectSamplerCLI {

  private static final String GUN_TRAIN = "src/resources/data/Gun_Point/Gun_Point_TRAIN";
  private static final String GUN_TEST = "src/resources/data/Gun_Point/Gun_Point_TEST";
  private static final String CBF_TRAIN = "src/resources/data/cbf/CBF_TRAIN";
  private static final String CBF_TEST = "src/resources/data/cbf/CBF_TEST";
  private static final String CV_LOGGER = SAXVSMCVErrorFunction.class.getName();
  private static final String SAMPLER_LOGGER = SAXVSMDirectSampler.class.getName();

  private static CLIRunner.Run sampler(List<String> logLevels, String... args) throws Exception {
    return CLIRunner.run(logLevels, 120, SAXVSMDirectSampler.class, args);
  }

  private static void assertRejected(CLIRunner.Run run, String message) {
    assertNotNull("the sampler did not stop within the timeout", run.exitCode);
    assertNotEquals(0, run.exitCode.intValue());
    assertTrue(run.stderr, run.stderr.startsWith("Error: " + message));
  }

  @Test
  public void testHoldOutBelowOneIsRejected() throws Exception {
    // --hold_out 0 used to loop forever in the first CV evaluation
    assertRejected(sampler(List.of(), "-train", GUN_TRAIN, "-test", GUN_TEST, "--hold_out", "0"),
        "--hold_out 0 must be at least 1");
  }

  @Test
  public void testBadSearchBoxIsRejected() throws Exception {
    String[][] cases = { { "-wmax", "151", "-wmax 151: the window size must be at most the series "
        + "length, 150" }, { "-amax", "21", "-amax 21: the alphabet size must be at most 20" },
        { "-pmin", "0", "-pmin 0: the PAA size must be at least 1" },
        { "-wmin", "1", "-wmin 1: the window size must be at least 2" },
        { "-amin", "1", "-amin 1: the alphabet size must be at least 2" },
        // threshold 0 used to be accepted: a flat window was divided by its zero SD
        { "--threshold", "0", "--threshold: the normalization threshold must be finite and > 0, got 0.0" },
        { "--threshold", "-0.01",
            "--threshold: the normalization threshold must be finite and > 0, got -0.01" },
        { "--threshold", "NaN",
            "--threshold: the normalization threshold must be finite and > 0, got NaN" },
        // +Inf used to run: every window became zeros
        { "--threshold", "Infinity",
            "--threshold: the normalization threshold must be finite and > 0, got Infinity" } };
    for (String[] c : cases) {
      assertRejected(sampler(List.of(), "-train", GUN_TRAIN, "-test", GUN_TEST, c[0], c[1]), c[2]);
    }
    CLIRunner.Run run = sampler(List.of(), "-train", GUN_TRAIN, "-test", GUN_TEST, "-wmin", "30",
        "-wmax", "40", "-pmin", "4", "-pmax", "6", "-amin", "3", "-amax", "4", "--threshold",
        "0.01");
    assertEquals(run.stderr, Integer.valueOf(0), run.exitCode);
    // the default window range is 10-100
    String[][] pairs = { { "-wmin", "50", "-wmax", "40", "-wmin 50 must not exceed -wmax 40" },
        { "-amin", "5", "-amax", "4", "-amin 5 must not exceed -amax 4" },
        { "-pmin", "120", "-pmax", "130", "-pmin 120 must not exceed -wmax 100: the PAA size "
            + "cannot exceed the window size" } };
    for (String[] c : pairs) {
      assertRejected(
          sampler(List.of(), "-train", GUN_TRAIN, "-test", GUN_TEST, c[0], c[1], c[2], c[3]),
          c[4]);
    }
  }

  private static List<Double> errors(CLIRunner.Run run, String prefix) {
    List<Double> res = new ArrayList<Double>();
    for (String line : run.stdout) {
      if (line.startsWith(prefix)) {
        res.add(Double.valueOf(line.split(", ")[1]));
      }
    }
    return res;
  }

  @Test
  public void testTestClassMissingFromTraining() throws Exception {
    String[] box = { "-wmin", "30", "-wmax", "60", "-pmin", "4", "-pmax", "8", "-amin", "3",
        "-amax", "6", "-i", "1", "--ensemble", "3" };
    List<String> args = new ArrayList<String>(
        List.of("-train", CLIRunner.withoutClass(CBF_TRAIN, 3), "-test", CBF_TEST));
    args.addAll(List.of(box));
    CLIRunner.Run run = sampler(List.of(), args.toArray(new String[0]));
    assertEquals(run.stderr, Integer.valueOf(0), run.exitCode);
    // 302 of the 900 test series are of class 3, which the training data lack
    List<Double> single = errors(run, "#" + args.get(1));
    List<Double> vote = errors(run, "##ensemble");
    assertEquals(3, single.size());
    assertEquals(3, vote.size());
    for (double e : single) {
      assertTrue(run.stdout.toString(), e >= 302 / 900.0 - 1e-5);
    }
    for (double e : vote) {
      assertTrue(run.stdout.toString(), e >= 302 / 900.0 - 1e-5);
    }

    // a training class without test series used to end the run with NullPointerException
    args = new ArrayList<String>(
        List.of("-train", CBF_TRAIN, "-test", CLIRunner.withoutClass(CBF_TEST, 3)));
    args.addAll(List.of(box));
    run = sampler(List.of(), args.toArray(new String[0]));
    assertEquals(run.stderr, Integer.valueOf(0), run.exitCode);
    assertEquals(3, errors(run, "#" + CBF_TRAIN).size());
  }

  private static List<String> folds(CLIRunner.Run run) {
    List<String> res = new ArrayList<String>();
    for (String line : run.stdout) {
      int i = line.indexOf("cross-validation sample: ");
      if (i >= 0) {
        res.add(line.substring(i));
      }
    }
    return res;
  }

  private static List<String> seeds(CLIRunner.Run run) {
    List<String> res = new ArrayList<String>();
    for (String line : run.stdout) {
      int i = line.indexOf("CV seed: ");
      if (i >= 0) {
        res.add(line.substring(i));
      }
    }
    return res;
  }

  @Test
  public void testSeedIsDrawnWhenNotGiven() throws Exception {
    List<String> logLevels = List.of(SAMPLER_LOGGER + "=INFO");
    String[] args = { "-train", GUN_TRAIN, "-test", GUN_TEST, "-i", "1" };
    List<String> first = seeds(sampler(logLevels, args));
    List<String> second = seeds(sampler(logLevels, args));
    assertEquals(1, first.size());
    assertEquals(1, second.size());
    // a fixed default seed would make every run use the same folds
    assertNotEquals(first, second);
  }

  @Test
  public void testSameSeedSameFolds() throws Exception {
    List<String> logLevels = List.of(CV_LOGGER + "=DEBUG", SAMPLER_LOGGER + "=INFO");
    String[] args = { "-train", GUN_TRAIN, "-test", GUN_TEST, "--hold_out", "5", "-i", "1",
        "--seed", "7" };
    CLIRunner.Run first = sampler(logLevels, args);
    CLIRunner.Run second = sampler(logLevels, args);
    args[args.length - 1] = "8";
    CLIRunner.Run other = sampler(logLevels, args);
    assertEquals(first.stderr, Integer.valueOf(0), first.exitCode);
    assertTrue(first.stdout.stream().anyMatch(l -> l.contains("CV seed: 7")));
    assertFalse("no folds logged", folds(first).isEmpty());
    assertEquals(folds(first), folds(second));
    assertNotEquals(folds(first), folds(other));
    // the three strategies' CV functions get the same seed, so their first folds agree
    List<String> firstFolds = new ArrayList<String>();
    boolean newStrategy = false;
    for (String line : first.stdout) {
      if (line.contains("running sampling for ")) {
        newStrategy = true;
      }
      else if (newStrategy && line.contains("cross-validation sample: ")) {
        firstFolds.add(line.substring(line.indexOf("cross-validation sample: ")));
        newStrategy = false;
      }
    }
    assertEquals(3, firstFolds.size());
    assertEquals(firstFolds.get(0), firstFolds.get(1));
    assertEquals(firstFolds.get(0), firstFolds.get(2));
  }
}
