package net.seninp.jmotif;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Runs a command-line main class in a child JVM on the test class path, so that tests see its
 * exit code and output without System.exit ending the test JVM.
 */
public final class CLIRunner {

  /** The outcome of one run; exitCode is null when the run timed out and was killed. */
  public static final class Run {
    public final Integer exitCode;
    public final List<String> stdout;
    public final String stderr;

    Run(Integer exitCode, List<String> stdout, String stderr) {
      this.exitCode = exitCode;
      this.stdout = stdout;
      this.stderr = stderr;
    }
  }

  private CLIRunner() {
  }

  /**
   * Runs mainClass with args.
   * 
   * @param logLevels Logback levels as "logger=LEVEL" pairs; the root logs at WARN.
   * @param timeoutSeconds the run is killed after this long.
   * @param mainClass the class to run.
   * @param args its arguments.
   * @return the outcome.
   * @throws IOException if the run's files cannot be written or read.
   * @throws InterruptedException if interrupted while waiting.
   */
  public static Run run(List<String> logLevels, long timeoutSeconds, Class<?> mainClass,
      String... args) throws IOException, InterruptedException {
    Path dir = Files.createTempDirectory("sax-vsm-cli");
    StringBuilder loggers = new StringBuilder();
    for (String l : logLevels) {
      String[] kv = l.split("=");
      loggers.append("<logger name=\"").append(kv[0]).append("\" level=\"").append(kv[1])
          .append("\"/>");
    }
    Path config = dir.resolve("logback.xml");
    Files.writeString(config, "<configuration><appender name=\"OUT\" "
        + "class=\"ch.qos.logback.core.ConsoleAppender\"><encoder><pattern>%-5level %logger - %msg%n"
        + "</pattern></encoder></appender>" + loggers + "<root level=\"WARN\">"
        + "<appender-ref ref=\"OUT\"/></root></configuration>");
    List<String> cmd = new ArrayList<String>();
    cmd.add(System.getProperty("java.home") + File.separator + "bin" + File.separator + "java");
    cmd.addAll(Arrays.asList("-Xmx512m", "-Dlogback.configurationFile=" + config, "-cp",
        System.getProperty("java.class.path"), mainClass.getName()));
    cmd.addAll(Arrays.asList(args));
    File out = dir.resolve("stdout").toFile();
    File err = dir.resolve("stderr").toFile();
    ProcessBuilder pb = new ProcessBuilder(cmd).redirectOutput(out).redirectError(err);
    // the JVM prints "Picked up ..." on stderr when either is set, and tests compare stderr
    pb.environment().remove("JAVA_TOOL_OPTIONS");
    pb.environment().remove("JDK_JAVA_OPTIONS");
    Process p = pb.start();
    Integer code = null;
    if (p.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
      code = p.exitValue();
    }
    else {
      p.destroyForcibly().waitFor();
    }
    return new Run(code, Files.readAllLines(out.toPath(), StandardCharsets.UTF_8),
        Files.readString(err.toPath(), StandardCharsets.UTF_8));
  }

  /**
   * Writes the lines of a UCR file whose class label is not dropLabel to a temporary file.
   * 
   * @param file the UCR file.
   * @param dropLabel the class to leave out.
   * @return the new file's path.
   * @throws IOException if a file cannot be read or written.
   */
  public static String withoutClass(String file, double dropLabel) throws IOException {
    List<String> kept = new ArrayList<String>();
    for (String line : Files.readAllLines(Path.of(file), StandardCharsets.UTF_8)) {
      if (!line.isBlank() && Double.parseDouble(line.trim().split("\\s+")[0]) != dropLabel) {
        kept.add(line);
      }
    }
    Path res = Files.createTempFile("sax-vsm-ucr", ".txt");
    Files.write(res, kept, StandardCharsets.UTF_8);
    return res.toString();
  }
}
