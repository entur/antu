package no.entur.antu.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import javax.net.ssl.TrustManagerFactory;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.Codec;
import org.redisson.codec.Kryo5Codec;
import org.redisson.config.Config;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.data.redis.autoconfigure.DataRedisProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
public class RedisClientConfig {

  private static final Logger LOGGER = LoggerFactory.getLogger(
    RedisClientConfig.class
  );

  @Bean
  public Config redissonConfig(
    DataRedisProperties redisProperties,
    @Value("${antu.redis.server.ca.file:}") String caFile,
    @Value("${antu.redis.authentication.string:}") String authenticationString
  ) throws IOException, GeneralSecurityException {
    Config redissonConfig = new Config();

    Codec codec = new Kryo5Codec(this.getClass().getClassLoader());
    redissonConfig.setCodec(codec);

    if (caFile.isEmpty()) {
      LOGGER.info("Configuring non-encrypted Redis connection");
      String address = String.format(
        "redis://%s:%s",
        redisProperties.getHost(),
        redisProperties.getPort()
      );
      redissonConfig.useSingleServer().setAddress(address);
      return redissonConfig;
    } else {
      LOGGER.info("Configuring encrypted Redis connection");
      String address = String.format(
        "rediss://%s:%s",
        redisProperties.getHost(),
        redisProperties.getPort()
      );
      redissonConfig.useSingleServer().setAddress(address);
      // Keep the default sslVerificationMode (STRICT). With NONE, Redisson replaces this factory with
      // one that trusts every certificate, because no sslTruststore is set.
      redissonConfig.setSslTrustManagerFactory(trustManagerFactory(caFile));
      redissonConfig.setPassword(authenticationString);
      return redissonConfig;
    }
  }

  /** Trusts every certificate in the PEM file. */
  static TrustManagerFactory trustManagerFactory(String pemFile)
    throws IOException, GeneralSecurityException {
    KeyStore trustStore = KeyStore.getInstance(KeyStore.getDefaultType());
    trustStore.load(null, null);
    try (InputStream in = Files.newInputStream(Path.of(pemFile))) {
      int i = 0;
      try {
        for (Certificate certificate : CertificateFactory
          .getInstance("X.509")
          .generateCertificates(in)) {
          trustStore.setCertificateEntry("redis-server-ca-" + i++, certificate);
        }
      } catch (CertificateException e) {
        throw new CertificateException("Cannot read " + pemFile, e);
      }
      if (i == 0) {
        throw new GeneralSecurityException("No certificate in " + pemFile);
      }
    }
    TrustManagerFactory factory = TrustManagerFactory.getInstance(
      TrustManagerFactory.getDefaultAlgorithm()
    );
    factory.init(trustStore);
    return factory;
  }

  @Bean(destroyMethod = "shutdown")
  @Profile("!test")
  public RedissonClient redissonClient(Config redissonConfig) {
    return Redisson.create(redissonConfig);
  }
}
