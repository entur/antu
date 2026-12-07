package no.entur.antu.validation.validator.xpath.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import net.sf.saxon.s9api.XdmNode;
import no.entur.antu.config.ValidationParametersConfig;
import no.entur.antu.organisation.SimpleOrganisationAliasRepository;
import no.entur.antu.validation.validator.xpath.EnturTimetableDataValidationTreeFactory;
import org.entur.netex.validation.test.xpath.support.XPathTestSupport;
import org.entur.netex.validation.validator.ValidationIssue;
import org.entur.netex.validation.validator.xpath.XPathRuleValidationContext;
import org.entur.netex.validation.validator.xpath.XPathRuleValidator;
import org.entur.netex.validation.validator.xpath.rules.ValidateSupportedNetexVersion;
import org.entur.netex.validation.xml.NetexXMLParser;
import org.junit.jupiter.api.Test;

/**
 * The rule lives in netex-validator-java, which owns its cases. Antu's part is the wiring: that the
 * timetable tree carries it, with the configured latest supported major version.
 */
class ValidateSupportedNetexVersionTest {

  private static final String TEST_CODESPACE = "FLB";
  private static final int LATEST_SUPPORTED_MAJOR_VERSION =
    new ValidationParametersConfig().getLatestSupportedNetexMajorVersion();

  /** The tree is keyed by rule().code(), so only UNSUPPORTED_NETEX_VERSION appears in getRules(). */
  @Test
  void theRuleIsRegisteredOnTheTimetableValidationTree() {
    assertTrue(
      timetableValidationTree()
        .getRules()
        .contains(ValidateSupportedNetexVersion.UNSUPPORTED_VERSION_RULE)
    );
  }

  /**
   * The ceiling has to fire through the tree the timetable profiles run, carrying the configured
   * major version. The other root rules run against the fragment too, so only the version codes are
   * inspected.
   */
  @Test
  void aMajorVersionAboveTheLatestSupportedIsReportedThroughTheTimetableTree() {
    List<ValidationIssue> versionIssues = timetableValidationTree()
      .validate(documentContextFor("2.0:NO-NeTEx-networktimetable:2.0"))
      .stream()
      .filter(issue -> issue.rule().code().startsWith("UNSUPPORTED_NETEX"))
      .toList();

    assertEquals(1, versionIssues.size());
    assertEquals(
      "UNSUPPORTED_NETEX_MAJOR_VERSION",
      versionIssues.getFirst().rule().code()
    );
    assertTrue(
      versionIssues
        .getFirst()
        .message()
        .endsWith("major version is " + LATEST_SUPPORTED_MAJOR_VERSION),
      "The tree should carry the configured latest supported major version, was: " +
      versionIssues.getFirst().message()
    );
  }

  private static XPathRuleValidator timetableValidationTree() {
    return new XPathRuleValidator(
      new EnturTimetableDataValidationTreeFactory(
        new SimpleOrganisationAliasRepository(Set.of()),
        new ValidationParametersConfig()
      )
    );
  }

  /**
   * The tree is rooted at the document and selects PublicationDelivery from it, so driving it needs
   * the document node - given the element, the root subtree selects nothing. The context is
   * assembled here rather than through {@code TestValidationContextBuilder} because the tree selects
   * nodes with the parser the context carries, and Saxon rejects a node built by a different one.
   */
  private static XPathRuleValidationContext documentContextFor(
    String versionAttribute
  ) {
    NetexXMLParser netexXMLParser = new NetexXMLParser();
    XdmNode document = netexXMLParser.parseByteArrayToXdmNode(
      "<PublicationDelivery xmlns=\"http://www.netex.org.uk/netex\" version=\"%s\"></PublicationDelivery>".formatted(
          versionAttribute
        )
        .getBytes(StandardCharsets.UTF_8)
    );
    return new XPathRuleValidationContext(
      document,
      netexXMLParser,
      TEST_CODESPACE,
      XPathTestSupport.TEST_FILENAME
    );
  }
}
