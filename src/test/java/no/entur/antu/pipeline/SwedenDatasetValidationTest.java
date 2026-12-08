package no.entur.antu.pipeline;

import static no.entur.antu.validation.ValidationProfile.TIMETABLE_SWEDEN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import no.entur.antu.job.ValidationContext;
import no.entur.antu.job.ValidationStatus;
import org.entur.netex.validation.validator.ValidationReport;
import org.junit.jupiter.api.Test;

/**
 * {@code varmland.zip} is an excerpt of a real export: the line file is untouched, and the two common
 * files keep what the line refers to plus one unreferenced item of every kind (a rail station, a
 * notice, a service link without projections...). The full export took most of a minute to schema
 * validate; it is at {@code git show 0df3e796:src/test/resources/varmland.zip}.
 */
class SwedenDatasetValidationTest extends AntuPipelineTestBase {

  private static final String CODESPACE_SAM = "SAM";

  @Test
  void swedishDatasetPassesValidation() throws Exception {
    ValidationContext context = validate(
      CODESPACE_SAM,
      uploadTestDataset(CODESPACE_SAM, "varmland.zip"),
      TIMETABLE_SWEDEN.id()
    );

    ValidationReport report = publishedReport(context);
    assertEquals(
      List.of(ValidationStatus.STARTED, ValidationStatus.OK),
      statusNotifier.statuses(),
      () -> "findings: " + describe(report)
    );
    assertFalse(report.hasError(), () -> "findings: " + describe(report));
  }

  private static String describe(ValidationReport report) {
    return report
      .getValidationReportEntries()
      .stream()
      .map(entry ->
        entry.getSeverity() + " " + entry.getName() + " " + entry.getMessage()
      )
      .distinct()
      .collect(java.util.stream.Collectors.joining("; "));
  }
}
