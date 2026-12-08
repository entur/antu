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
import org.entur.netex.validation.validator.xpath.rules.ValidateMinimumNetexVersion;
import org.entur.netex.validation.xml.NetexXMLParser;
import org.junit.jupiter.api.Test;
import org.rutebanken.netex.validation.NeTExValidator.NetexVersion;

/**
 * The rule lives in netex-validator-java, which owns its cases. Antu's part is the wiring: that the
 * timetable tree carries it, with the minimum version from antu.validation.minimum-netex-version.
 */
class ValidateMinimumNetexVersionTest {

  private static final String TEST_CODESPACE = "FLB";

  @Test
  void aVersionBelowTheDefaultMinimumIsReportedThroughTheTimetableTree() {
    List<ValidationIssue> issues = outdatedVersionIssues(
      new ValidationParametersConfig(),
      "1.15:NO-NeTEx-networktimetable:1.5"
    );

    assertEquals(1, issues.size());
    assertTrue(
      issues.getFirst().message().endsWith("minimum version 1.16"),
      "The default minimum should be 1.16, was: " + issues.getFirst().message()
    );
  }

  /** A minimum other than the default: a minimum hard-coded in the tree would pass the case above. */
  @Test
  void theTreeCarriesTheConfiguredMinimumVersion() {
    ValidationParametersConfig config = new ValidationParametersConfig();
    config.setMinimumNetexVersion(NetexVersion.v1_15);

    List<ValidationIssue> issues = outdatedVersionIssues(
      config,
      "1.13:NO-NeTEx-networktimetable:1.3"
    );

    assertEquals(1, issues.size());
    assertTrue(
      issues.getFirst().message().endsWith("minimum version 1.15"),
      "The tree should carry the configured minimum version, was: " +
      issues.getFirst().message()
    );
  }

  /**
   * The other root rules run against the fragment too, so only the outdated version code is
   * inspected.
   */
  private static List<ValidationIssue> outdatedVersionIssues(
    ValidationParametersConfig config,
    String versionAttribute
  ) {
    return timetableValidationTree(config)
      .validate(documentContextFor(versionAttribute))
      .stream()
      .filter(issue ->
        issue
          .rule()
          .code()
          .equals(ValidateMinimumNetexVersion.OUTDATED_VERSION_RULE.code())
      )
      .toList();
  }

  private static XPathRuleValidator timetableValidationTree(
    ValidationParametersConfig config
  ) {
    return new XPathRuleValidator(
      new EnturTimetableDataValidationTreeFactory(
        new SimpleOrganisationAliasRepository(Set.of()),
        config
      )
    );
  }

  /**
   * The tree is rooted at the document, and selects nodes with the parser the context carries; see
   * {@code ValidateSupportedNetexVersionTest}.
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
