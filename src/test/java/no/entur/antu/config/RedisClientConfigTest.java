/*
 * Licensed under the EUPL, Version 1.2 or – as soon they will be approved by
 * the European Commission - subsequent versions of the EUPL (the "Licence");
 * You may not use this work except in compliance with the Licence.
 * You may obtain a copy of the Licence at:
 *
 *   https://joinup.ec.europa.eu/software/page/eupl
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the Licence is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the Licence for the specific language governing permissions and
 * limitations under the Licence.
 *
 */

package no.entur.antu.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.List;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.redisson.config.Config;
import org.springframework.boot.data.redis.autoconfigure.DataRedisProperties;

class RedisClientConfigTest {

  @Test
  void encryptedRedisConnection() throws Exception {
    Config redissonConfig = new RedisClientConfig()
      .redissonConfig(
        redisProperties(),
        resource("test-redis-server-ca.pem"),
        "authenticationString"
      );

    assertEquals(
      "rediss://redis.example.org:6379",
      redissonConfig.useSingleServer().getAddress()
    );
    assertEquals("authenticationString", redissonConfig.getPassword());
    assertEquals(
      List.of("CN=antu-test-redis-ca"),
      acceptedIssuers(redissonConfig.getSslTrustManagerFactory())
    );
  }

  @Test
  void everyCertificateInTheFileIsTrusted() throws Exception {
    TrustManagerFactory factory = RedisClientConfig.trustManagerFactory(
      resource("test-redis-server-ca-bundle.pem")
    );

    assertEquals(
      List.of("CN=antu-test-redis-ca", "CN=antu-test-redis-ca-2"),
      acceptedIssuers(factory)
    );
  }

  @Test
  void plainRedisConnection() throws Exception {
    Config redissonConfig = new RedisClientConfig()
      .redissonConfig(redisProperties(), "", "");

    assertEquals(
      "redis://redis.example.org:6379",
      redissonConfig.useSingleServer().getAddress()
    );
    assertNull(redissonConfig.getSslTrustManagerFactory());
  }

  @Test
  void pemFileWithoutCertificate(@TempDir Path tempDir) throws Exception {
    Path empty = Files.createFile(tempDir.resolve("empty.pem"));

    assertThrows(
      GeneralSecurityException.class,
      () -> RedisClientConfig.trustManagerFactory(empty.toString())
    );
  }

  private static List<String> acceptedIssuers(TrustManagerFactory factory) {
    X509TrustManager trustManager = (X509TrustManager) Arrays
      .stream(factory.getTrustManagers())
      .filter(X509TrustManager.class::isInstance)
      .findFirst()
      .orElseThrow();
    return Arrays
      .stream(trustManager.getAcceptedIssuers())
      .map(issuer -> issuer.getSubjectX500Principal().getName())
      .sorted()
      .toList();
  }

  private static String resource(String name) throws URISyntaxException {
    return Path
      .of(RedisClientConfigTest.class.getResource("/redis/" + name).toURI())
      .toString();
  }

  private static DataRedisProperties redisProperties() {
    DataRedisProperties redisProperties = new DataRedisProperties();
    redisProperties.setHost("redis.example.org");
    redisProperties.setPort(6379);
    return redisProperties;
  }
}
