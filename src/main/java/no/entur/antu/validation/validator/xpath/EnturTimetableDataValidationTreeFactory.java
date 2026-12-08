package no.entur.antu.validation.validator.xpath;

import no.entur.antu.config.ValidationParametersConfig;
import no.entur.antu.validation.validator.journeypattern.stoppoint.NoAlightingAtFirstStopPoint;
import no.entur.antu.validation.validator.journeypattern.stoppoint.NoBoardingAtLastStopPoint;
import no.entur.antu.validation.validator.line.MissingOperatorRefOnLine;
import no.entur.antu.validation.validator.organisation.OrganisationAliasRepository;
import no.entur.antu.validation.validator.xpath.rules.ValidateAllowedCodespaces;
import no.entur.antu.validation.validator.xpath.rules.ValidateAuthorityRef;
import no.entur.antu.validation.validator.xpath.rules.ValidateNSRCodespace;
import org.entur.netex.validation.validator.Severity;
import org.entur.netex.validation.validator.xpath.rules.ValidateMinimumNetexVersion;
import org.entur.netex.validation.validator.xpath.rules.ValidateNotExist;
import org.entur.netex.validation.validator.xpath.rules.ValidateSupportedNetexVersion;
import org.entur.netex.validation.validator.xpath.tree.DefaultTimetableFrameValidationTreeFactory;
import org.entur.netex.validation.validator.xpath.tree.PublicationDeliveryValidationTreeFactory;
import org.entur.netex.validation.validator.xpath.tree.ValidationTreeBuilder;

/**
 * Build the tree of XPath validation rules with Entur-specific rules.
 */
public class EnturTimetableDataValidationTreeFactory
  extends PublicationDeliveryValidationTreeFactory {

  private final OrganisationAliasRepository organisationAliasRepository;
  private final ValidationParametersConfig validationParametersConfig;

  public EnturTimetableDataValidationTreeFactory(
    OrganisationAliasRepository organisationAliasRepository,
    ValidationParametersConfig validationParametersConfig
  ) {
    this.organisationAliasRepository = organisationAliasRepository;
    this.validationParametersConfig = validationParametersConfig;
  }

  @Override
  public ValidationTreeBuilder builder() {
    // Validation against the Norwegian organisation register
    serviceFrameValidationTreeBuilder()
      .withRule(
        new ValidateAuthorityRef(
          organisationAliasRepository,
          validationParametersConfig.getAdditionalAllowedOrganisations()
        )
      );
    // Validation against Norwegian codespaces
    compositeFrameValidationTreeBuilder().withRule(new ValidateNSRCodespace());

    ValidateAllowedCodespaces validateAllowedCodespaces =
      new ValidateAllowedCodespaces(
        validationParametersConfig.getAdditionalAllowedCodespaces()
      );
    rootValidationTreeBuilder().withRule(validateAllowedCodespaces);

    rootValidationTreeBuilder()
      .withRule(
        new ValidateSupportedNetexVersion(
          validationParametersConfig.getLatestSupportedNetexMajorVersion()
        )
      );

    // Warn about a NeTEx version older than the configured minimum. The file is still validated.
    rootValidationTreeBuilder()
      .withRule(
        new ValidateMinimumNetexVersion(
          validationParametersConfig.getMinimumNetexVersion()
        )
      );

    // Disabling check of duplicate ServiceJourney with different versions (slow test)
    timetableFrameValidationTreeBuilder()
      .removeRuleForLineFile(
        DefaultTimetableFrameValidationTreeFactory.CODE_SERVICE_JOURNEY_16
      );

    // Disabling check of duplicate DatedServiceJourney with different versions (slow test)
    timetableFrameValidationTreeBuilder()
      .removeRuleForLineFile(
        DefaultTimetableFrameValidationTreeFactory.CODE_DATED_SERVICE_JOURNEY_4
      );

    // Reject old DatedServiceJourneyRef format (pre NeTEx 1.16)
    timetableFrameValidationTreeBuilder()
      .withRuleForLineFile(
        new ValidateNotExist(
          "vehicleJourneys/DatedServiceJourney/DatedServiceJourneyRef",
          "DEPRECATED_DATED_SERVICE_JOURNEY_REF",
          "DatedServiceJourney uses deprecated DatedServiceJourneyRef",
          "DatedServiceJourney uses deprecated DatedServiceJourneyRef element. Use replacedJourneys/DatedVehicleJourneyRef instead",
          Severity.ERROR
        )
      );

    // No boarding at last stop point in journey pattern
    serviceFrameValidationTreeBuilder()
      .withRuleForLineFile(new NoBoardingAtLastStopPoint());
    // No alighting at first stop point in journey pattern
    serviceFrameValidationTreeBuilder()
      .withRuleForLineFile(new NoAlightingAtFirstStopPoint());
    // OperatorRef is required on Line
    serviceFrameValidationTreeBuilder()
      .withRuleForLineFile(new MissingOperatorRefOnLine());
    return super.builder();
  }
}
