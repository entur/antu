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
import org.entur.netex.validation.test.xpath.support.TestValidationContextBuilder;
import org.entur.netex.validation.test.xpath.support.XPathTestSupport;
import org.entur.netex.validation.validator.Severity;
import org.entur.netex.validation.validator.ValidationIssue;
import org.entur.netex.validation.validator.xpath.XPathRuleValidationContext;
import org.entur.netex.validation.validator.xpath.XPathRuleValidator;
import org.entur.netex.validation.xml.NetexXMLParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ValidateSupportedNetexVersionTest {

  private static final String TEST_CODESPACE = "FLB";
  private static final int LATEST_SUPPORTED_MAJOR_VERSION =
    new ValidationParametersConfig().getLatestSupportedNetexMajorVersion();

  private final ValidateSupportedNetexVersion validateSupportedNetexVersion =
    new ValidateSupportedNetexVersion(LATEST_SUPPORTED_MAJOR_VERSION);

  /**
   * Versions netex2-java-model ships a schema for, in the three-segment form the Nordic profile
   * declares them in, under the default major version ceiling. {@code 1.04} is worth naming: it is
   * what a file declares for the schema the enum calls {@code 1.04beta}, which is why only the
   * numeric part of the enum name is compared. The point is that the rule reports on the schemas
   * that exist, not on a list maintained here. The 2.0 schema is covered by
   * {@link #theLatestSupportedMajorVersionIsConfigurable()}, since the default ceiling refuses it.
   */
  @ParameterizedTest
  @ValueSource(strings = { "1.04", "1.08", "1.13", "1.15", "1.16" })
  void aVersionThereIsASchemaForIsAccepted(String schemaVersion) {
    assertEquals(
      List.of(),
      validate(schemaVersion + ":NO-NeTEx-networktimetable:1.5")
    );
  }

  /** Supported major versions with no schema. Above the latest supported, the other code applies. */
  @ParameterizedTest
  @ValueSource(strings = { "1.17", "1.5" })
  void aVersionThereIsNoSchemaForIsReported(String schemaVersion) {
    List<ValidationIssue> issues = validate(
      schemaVersion + ":NO-NeTEx-networktimetable:1.5"
    );

    assertEquals(1, issues.size());
    ValidationIssue issue = issues.getFirst();
    assertEquals("UNSUPPORTED_NETEX_VERSION", issue.rule().code());
    assertEquals(Severity.CRITICAL, issue.rule().severity());
    assertTrue(
      issue.message().contains(schemaVersion),
      "The message should name the version that is not supported, was: " +
      issue.message()
    );
  }

  /**
   * Three segments, but no readable major version in the first one, so only the schema check
   * applies. {@code "."} and {@code ".."} split to an empty array, which must not reach an index.
   */
  @ParameterizedTest
  @ValueSource(strings = { ".", "..", "any", "" })
  void aSchemaVersionWithNoReadableMajorVersionIsReported(
    String schemaVersion
  ) {
    List<ValidationIssue> issues = validate(
      schemaVersion + ":NO-NeTEx-networktimetable:1.5"
    );

    assertEquals(1, issues.size());
    assertEquals("UNSUPPORTED_NETEX_VERSION", issues.getFirst().rule().code());
  }

  /** A declared schema version whose major version is above the latest supported one. */
  @ParameterizedTest
  @ValueSource(strings = { "2", "2.0", "3.1", "205" })
  void aMajorVersionAboveTheLatestSupportedIsReported(String schemaVersion) {
    List<ValidationIssue> issues = validate(
      schemaVersion + ":NO-NeTEx-networktimetable:1.5"
    );

    assertEquals(
      1,
      issues.size(),
      "Expected exactly one issue for: " + schemaVersion
    );
    ValidationIssue issue = issues.getFirst();
    assertEquals("UNSUPPORTED_NETEX_MAJOR_VERSION", issue.rule().code());
    assertEquals(Severity.CRITICAL, issue.rule().severity());
    assertTrue(
      issue.message().startsWith("NeTEx version " + schemaVersion + " is"),
      "The message should name the schema version, not the whole attribute, was: " +
      issue.message()
    );
    assertTrue(
      issue
        .message()
        .endsWith("major version is " + LATEST_SUPPORTED_MAJOR_VERSION),
      "The message should name the latest supported major version, was: " +
      issue.message()
    );
  }

  /** A refused major version stays refused when a schema for it is available. */
  @Test
  void aRefusedVersionIsStillReportedWhenASchemaForItExists() {
    ValidateSupportedNetexVersion withSchemaForNetexTwo =
      new ValidateSupportedNetexVersion(
        LATEST_SUPPORTED_MAJOR_VERSION,
        Set.of("1.16", "2.0")
      );

    List<ValidationIssue> issues = withSchemaForNetexTwo.validate(
      contextFor("2.0:NO-NeTEx-networktimetable:2.0")
    );

    assertEquals(1, issues.size());
    assertEquals(
      "UNSUPPORTED_NETEX_MAJOR_VERSION",
      issues.getFirst().rule().code()
    );
  }

  /**
   * Not three colon-separated segments, so there is no schema version to read and neither check
   * applies. Same reach as the schema selection, which cannot resolve a schema for these either.
   * "205" is what stopdata.zip declares; "2.0" and "2.0:NO-NeTEx-stops" are major version 2 written
   * outside the three-segment form, and are deliberately not reported.
   */
  @ParameterizedTest
  @ValueSource(
    strings = {
      "1.15",
      "1.15:NO-NeTEx-stops",
      "any",
      "NO-NeTEx-stops:1.5",
      "205",
      "2.0",
      "2",
      "2.0:NO-NeTEx-stops",
      ":",
      "",
    }
  )
  void aVersionThatCannotBeReadIsNotReported(String versionAttribute) {
    assertEquals(List.of(), validate(versionAttribute));
  }

  @Test
  void aPublicationDeliveryWithNoVersionAttributeIsNotReported() {
    assertEquals(
      List.of(),
      validateSupportedNetexVersion.validate(
        contextForFragment(
          "<PublicationDelivery xmlns=\"http://www.netex.org.uk/netex\"></PublicationDelivery>"
        )
      )
    );
  }

  /**
   * The latest supported major version is configuration, not a constant. Raising it to 2 stops the
   * ceiling firing for a NeTEx 2 file: 2.0 then passes, since netex2-java-model ships a 2.0 schema,
   * and 2.1 is reported by the allowlist, since it does not ship one for that.
   */
  @Test
  void theLatestSupportedMajorVersionIsConfigurable() {
    String netexTwoZero = "2.0:NO-NeTEx-networktimetable:2.0";

    assertEquals(
      "UNSUPPORTED_NETEX_MAJOR_VERSION",
      new ValidateSupportedNetexVersion(1)
        .validate(contextFor(netexTwoZero))
        .getFirst()
        .rule()
        .code()
    );
    assertEquals(
      List.of(),
      new ValidateSupportedNetexVersion(2).validate(contextFor(netexTwoZero))
    );
    assertEquals(
      "UNSUPPORTED_NETEX_VERSION",
      new ValidateSupportedNetexVersion(2)
        .validate(contextFor("2.1:NO-NeTEx-networktimetable:2.0"))
        .getFirst()
        .rule()
        .code()
    );
  }

  /**
   * One registration carries both checks. The tree is keyed by rule().code(), so only
   * UNSUPPORTED_NETEX_VERSION appears in getRules().
   */
  @Test
  void theRuleIsRegisteredOnTheTimetableValidationTree() {
    assertTrue(
      timetableValidationTree()
        .getRules()
        .contains(ValidateSupportedNetexVersion.UNSUPPORTED_VERSION_RULE)
    );
  }

  /**
   * The ceiling has to fire through the tree the timetable profiles run, not only when the rule is
   * called directly, and that is the only place the registration can be seen to not matter: the
   * tree knows the rule as UNSUPPORTED_NETEX_VERSION, and an issue carrying the other code still
   * has to come out. The other root rules run against the fragment too, so only the two version
   * codes are inspected.
   */
  @Test
  void aMajorVersionAboveTheLatestSupportedIsReportedThroughTheTimetableTree() {
    List<String> versionIssueCodes = timetableValidationTree()
      .validate(documentContextFor("2.0:NO-NeTEx-networktimetable:2.0"))
      .stream()
      .map(issue -> issue.rule().code())
      .filter(code -> code.startsWith("UNSUPPORTED_NETEX"))
      .toList();

    assertEquals(List.of("UNSUPPORTED_NETEX_MAJOR_VERSION"), versionIssueCodes);
  }

  private static XPathRuleValidator timetableValidationTree() {
    return new XPathRuleValidator(
      new EnturTimetableDataValidationTreeFactory(
        new SimpleOrganisationAliasRepository(Set.of()),
        new ValidationParametersConfig()
      )
    );
  }

  private List<ValidationIssue> validate(String versionAttribute) {
    return validateSupportedNetexVersion.validate(contextFor(versionAttribute));
  }

  private static XPathRuleValidationContext contextFor(
    String versionAttribute
  ) {
    return contextForFragment(publicationDeliveryWithVersion(versionAttribute));
  }

  /**
   * A rule called directly is handed the PublicationDelivery element, which is what
   * {@code ofNetexFragment} builds. The tree is rooted at the document and selects
   * PublicationDelivery from it, so driving the tree needs the document node instead - given the
   * element, the root subtree selects nothing and no rule runs at all. The context is assembled
   * here rather than through {@code TestValidationContextBuilder} because the tree selects nodes
   * with the parser the context carries, and Saxon rejects a node built by a different one.
   */
  private static XPathRuleValidationContext documentContextFor(
    String versionAttribute
  ) {
    NetexXMLParser netexXMLParser = new NetexXMLParser();
    XdmNode document = netexXMLParser.parseByteArrayToXdmNode(
      publicationDeliveryWithVersion(versionAttribute)
        .getBytes(StandardCharsets.UTF_8)
    );
    return new XPathRuleValidationContext(
      document,
      netexXMLParser,
      TEST_CODESPACE,
      XPathTestSupport.TEST_FILENAME
    );
  }

  private static String publicationDeliveryWithVersion(
    String versionAttribute
  ) {
    return "<PublicationDelivery xmlns=\"http://www.netex.org.uk/netex\" version=\"%s\"></PublicationDelivery>".formatted(
        versionAttribute
      );
  }

  private static XPathRuleValidationContext contextForFragment(
    String netexFragment
  ) {
    return TestValidationContextBuilder
      .ofNetexFragment(netexFragment)
      .withCodespace(TEST_CODESPACE)
      .build();
  }
}
