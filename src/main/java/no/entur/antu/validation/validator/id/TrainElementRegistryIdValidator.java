package no.entur.antu.validation.validator.id;

import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.entur.netex.validation.validator.id.ExternalReferenceValidator;
import org.entur.netex.validation.validator.id.IdVersion;

/**
 * Accept references to the train elements of the PEN codespace (Entur-plass): TrainElement, and
 * the two NeTEx 2 train element types, TractiveElementType and TrailingElementType, which a
 * dataset refers to with a TractiveElementTypeRef or a TrailingElementTypeRef.
 */
public class TrainElementRegistryIdValidator
  implements ExternalReferenceValidator {

  static final String TRAIN_ELEMENT_CODESPACE = "PEN";

  static final String TRAIN_ELEMENT_TYPE = "TrainElement";

  static final String TRACTIVE_ELEMENT_TYPE = "TractiveElementType";

  static final String TRAILING_ELEMENT_TYPE = "TrailingElementType";

  private static final Set<String> TRAIN_ELEMENT_TYPES = Set.of(
    TRAIN_ELEMENT_TYPE,
    TRACTIVE_ELEMENT_TYPE,
    TRAILING_ELEMENT_TYPE
  );

  @Override
  public Set<IdVersion> validateReferenceIds(Set<IdVersion> externalIds) {
    Objects.requireNonNull(externalIds);
    return externalIds
      .stream()
      .filter(TrainElementRegistryIdValidator::isValidTrainElementId)
      .collect(Collectors.toSet());
  }

  private static boolean isValidTrainElementId(IdVersion idVersion) {
    String[] idParts = idVersion.getId().split(":");
    return (
      idParts.length == 3 &&
      TRAIN_ELEMENT_CODESPACE.equals(idParts[0]) &&
      TRAIN_ELEMENT_TYPES.contains(idParts[1])
    );
  }
}
