package no.entur.antu.validation.validator.journeypattern.stoppoint.duplicateids;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import no.entur.antu.netextestdata.NetexEntitiesTestFactory;
import no.entur.antu.validation.ValidationTest;
import org.entur.netex.validation.validator.ValidationReport;
import org.junit.jupiter.api.Test;

class DuplicateStopPointInJourneyPatternIdsValidatorTest extends ValidationTest {

  private ValidationReport runValidation(
    NetexEntitiesTestFactory netexEntitiesTestFactory
  ) {
    return runValidationOnLineFile(
      netexEntitiesTestFactory.create(),
      DuplicateStopPointInJourneyPatternIdsValidator.class
    );
  }

  @Test
  void acceptsUniqueStopPointIds() {
    NetexEntitiesTestFactory factory = new NetexEntitiesTestFactory();
    NetexEntitiesTestFactory.CreateJourneyPattern journeyPattern =
      factory.createJourneyPattern(1);
    journeyPattern.createStopPointInJourneyPattern(1);
    journeyPattern.createStopPointInJourneyPattern(2);

    assertThat(runValidation(factory).getValidationReportEntries().size(), is(0));
  }

  @Test
  void rejectsDuplicateStopPointIdsInOneJourneyPattern() {
    NetexEntitiesTestFactory factory = new NetexEntitiesTestFactory();
    NetexEntitiesTestFactory.CreateJourneyPattern journeyPattern =
      factory.createJourneyPattern(1);
    journeyPattern.createStopPointInJourneyPattern(1);
    journeyPattern.createStopPointInJourneyPattern(1);

    assertThat(runValidation(factory).getValidationReportEntries().size(), is(1));
  }
}
