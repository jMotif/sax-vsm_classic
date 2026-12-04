/*
 * For given SAX words at one parameter point: the share of series in each class, train and test,
 * that contain the word. Shows whether the training set covers a pattern the test set has.
 *
 *   java -cp ../target/sax-vsm-<version>-jar-with-dependencies.jar ../analysis/WordFreq.java <UCRArchive_2018> <dataset> <strategy> <w> <p> <a> <word>...
 */
import java.util.*;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.text.*;
import net.seninp.util.UCRUtils;
public class WordFreq {
  public static void main(String[] args) throws Exception {
    ((ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger("ROOT")).setLevel(ch.qos.logback.classic.Level.WARN);
    String dir = args[0], name = args[1];
    Params pr = new Params(Integer.parseInt(args[3]), Integer.parseInt(args[4]), Integer.parseInt(args[5]), 0.01, NumerosityReductionStrategy.valueOf(args[2]));
    TextProcessor tp = new TextProcessor();
    for (String split : new String[] {"TRAIN", "TEST"}) {
      var data = UCRUtils.readUCRData(dir + "/" + name + "/" + name + "_" + split + ".tsv");
      for (var e : new TreeMap<>(data).entrySet()) {
        StringBuilder sb = new StringBuilder(String.format("  %-5s class %s (n=%d):", split, e.getKey(), e.getValue().size()));
        for (int k = 6; k < args.length; k++) {
          int c = 0; for (double[] x : e.getValue()) if (tp.seriesToWordBag("s", x, pr).contains(args[k])) c++;
          sb.append(String.format(Locale.ROOT, " %s %.0f%%", args[k], 100.0 * c / e.getValue().size()));
        }
        System.out.println(sb);
      }
    }
  }
}
