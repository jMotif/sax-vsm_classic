package net.seninp.jmotif.direct;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import java.util.List;
import org.junit.Test;
import net.seninp.jmotif.CLIRunner;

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
}
