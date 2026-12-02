package no.entur.antu.config;

import java.util.Set;
import no.entur.antu.validation.NetexCodespace;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "antu.validation")
public class ValidationParametersConfig {

  private Set<NetexCodespace> additionalAllowedCodespaces;
  private Set<String> additionalAllowedOrganisations;

  /** Highest NeTEx major version to accept. The Helm chart defaults this too; duplication accepted. */
  private int latestSupportedNetexMajorVersion = 1;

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
}
