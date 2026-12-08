package no.entur.antu.validation.validator.journeypattern.stoppoint.duplicateids;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import no.entur.antu.validation.validator.support.NetexUtils;
import org.entur.netex.validation.validator.Severity;
import org.entur.netex.validation.validator.ValidationIssue;
import org.entur.netex.validation.validator.ValidationRule;
import org.entur.netex.validation.validator.jaxb.JAXBValidationContext;
import org.entur.netex.validation.validator.jaxb.JAXBValidator;
import org.rutebanken.netex.model.JourneyPattern;

/** Validates that a JourneyPattern does not contain duplicate point IDs. */
public class DuplicateStopPointInJourneyPatternIdsValidator
  implements JAXBValidator {

  static final ValidationRule RULE = new ValidationRule(
    "DUPLICATE_STOP_POINT_IN_JOURNEY_PATTERN_IDS",
    "Duplicate StopPointInJourneyPattern ids",
    "JourneyPattern has duplicate StopPointInJourneyPattern ids: [%s]",
    Severity.ERROR
  );

  @Override
  public List<ValidationIssue> validate(
    JAXBValidationContext validationContext
  ) {
    return validationContext
      .journeyPatterns()
      .stream()
      .map(journeyPattern -> validateJourneyPattern(journeyPattern, validationContext))
      .filter(Objects::nonNull)
      .toList();
  }

  private static ValidationIssue validateJourneyPattern(
    JourneyPattern journeyPattern,
    JAXBValidationContext validationContext
  ) {
    Map<String, Long> idCounts = NetexUtils
      .stopPointsInJourneyPattern(journeyPattern)
      .stream()
      .map(point -> point.getId())
      .filter(Objects::nonNull)
      .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));

    List<String> duplicateIds = idCounts
      .entrySet()
      .stream()
      .filter(entry -> entry.getValue() > 1)
      .map(Map.Entry::getKey)
      .sorted()
      .toList();

    if (duplicateIds.isEmpty()) {
      return null;
    }

    return new ValidationIssue(
      RULE,
      validationContext.dataLocation(journeyPattern.getId()),
      String.join(", ", duplicateIds)
    );
  }

  @Override
  public Set<ValidationRule> getRules() {
    return Set.of(RULE);
  }
}
