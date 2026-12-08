package no.entur.antu.config;

import java.util.Set;
import no.entur.antu.validation.NetexCodespace;
import org.rutebanken.netex.validation.NeTExValidator;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "antu.validation")
public class ValidationParametersConfig {

  private Set<NetexCodespace> additionalAllowedCodespaces;
  private Set<String> additionalAllowedOrganisations;

  /** Highest NeTEx major version to accept. The Helm chart defaults this too; duplication accepted. */
  private int latestSupportedNetexMajorVersion = 1;

  /**
   * Oldest NeTEx version to accept without an OUTDATED_NETEX_VERSION warning. Bound by enum constant
   * name, such as {@code v1_15} or {@code v1_16}; a bare {@code 1.16} does not bind. No schema
   * version is below {@code V1_0_4beta}, so that value silences the rule for every version there
   * is a schema for. The Helm chart defaults this too; duplication accepted.
   */
  private NeTExValidator.NetexVersion minimumNetexVersion =
    NeTExValidator.NetexVersion.v1_16;

  public Set<NetexCodespace> getAdditionalAllowedCodespaces() {
    return additionalAllowedCodespaces;
  }

  public void setAdditionalAllowedCodespaces(
    Set<NetexCodespace> additionalAllowedCodespaces
  ) {
    this.additionalAllowedCodespaces = additionalAllowedCodespaces;
  }

  public Set<String> getAdditionalAllowedOrganisations() {
    return additionalAllowedOrganisations;
  }

  public void setAdditionalAllowedOrganisations(
    Set<String> additionalAllowedOrganisations
  ) {
    this.additionalAllowedOrganisations = additionalAllowedOrganisations;
  }

  public int getLatestSupportedNetexMajorVersion() {
    return latestSupportedNetexMajorVersion;
  }

  public void setLatestSupportedNetexMajorVersion(
    int latestSupportedNetexMajorVersion
  ) {
    this.latestSupportedNetexMajorVersion = latestSupportedNetexMajorVersion;
  }

  public NeTExValidator.NetexVersion getMinimumNetexVersion() {
    return minimumNetexVersion;
  }

  public void setMinimumNetexVersion(
    NeTExValidator.NetexVersion minimumNetexVersion
  ) {
    this.minimumNetexVersion = minimumNetexVersion;
  }
}
