package net.seninp.jmotif;

import com.beust.jcommander.ParameterException;

/**
 * Checks an option a command-line tool cannot run without, after JCommander has parsed the
 * arguments and --help has been handled. The message is JCommander's for {@code required = true};
 * that attribute is not used because it would also change the --help text.
 */
public final class RequiredOption {

  private RequiredOption() {
  }

  /**
   * Throws if the option was not given.
   *
   * @param value the option's value, null when it was not given.
   * @param names the option's names as JCommander lists them, e.g. "--train_data | -train".
   * @throws ParameterException if value is null.
   */
  public static void check(Object value, String names) {
    if (null == value) {
      throw new ParameterException("The following option is required: [" + names + "]");
    }
  }

}
