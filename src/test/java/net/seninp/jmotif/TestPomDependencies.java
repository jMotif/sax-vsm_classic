package net.seninp.jmotif;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;
import java.io.File;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Projects that depend on sax-vsm must not inherit its SLF4J provider.
 */
public class TestPomDependencies {

  private static String child(Element e, String name) {
    NodeList l = e.getElementsByTagName(name);
    return l.getLength() == 0 ? null : l.item(0).getTextContent().trim();
  }

  @Test
  public void testLogbackIsNotTransitive() throws Exception {
    NodeList deps = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .parse(new File("pom.xml")).getElementsByTagName("dependency");
    for (int i = 0; i < deps.getLength(); i++) {
      Element d = (Element) deps.item(i);
      if ("logback-classic".equals(child(d, "artifactId"))) {
        // runtime scope alone is transitive; optional keeps it out of consumers' class paths
        assertEquals("runtime", child(d, "scope"));
        assertEquals("true", child(d, "optional"));
        return;
      }
    }
    fail("no logback-classic dependency in pom.xml");
  }
}
