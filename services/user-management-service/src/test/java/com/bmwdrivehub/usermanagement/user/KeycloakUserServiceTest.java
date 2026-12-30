package com.bmwdrivehub.usermanagement.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.URI;
import java.util.List;

import com.bmwdrivehub.usermanagement.config.KeycloakAdminProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class KeycloakUserServiceTest {

    @Test
    void missingSecretBlocksDirectoryBeforeAnyRequest() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        var properties = new KeycloakAdminProperties(URI.create("http://keycloak.test"),
                "car-platform", "car-platform-user-management", "");
        var service = new KeycloakUserService(builder, properties);
        org.junit.jupiter.api.Assertions.assertThrows(DirectoryNotConfiguredException.class,
                () -> service.listUsers(null, 0, 1));
        assertThat(new com.bmwdrivehub.usermanagement.HealthController(properties).health())
                .containsEntry("status", "NOT_CONFIGURED");
        server.verify();
    }

    @Test
    void obtainsServiceAccountTokenAndReturnsUserDirectoryFields() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://keycloak.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        KeycloakAdminProperties properties = new KeycloakAdminProperties(
                URI.create("http://keycloak.test"),
                "car-platform",
                "car-platform-user-management",
                "test-client-secret");
        KeycloakUserService service = new KeycloakUserService(builder, properties);

        server.expect(requestTo("http://keycloak.test/realms/car-platform/protocol/openid-connect/token"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(containsString("grant_type=client_credentials")))
                .andExpect(content().string(containsString("client_id=car-platform-user-management")))
                .andExpect(content().string(containsString("client_secret=test-client-secret")))
                .andRespond(withSuccess(
                        "{\"access_token\":\"service-account-token\",\"expires_in\":60}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo(
                        "http://keycloak.test/admin/realms/car-platform/users?first=0&max=10&search=driver"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer service-account-token"))
                .andRespond(withSuccess(
                        "[{\"id\":\"user-1\",\"username\":\"driver\",\"firstName\":\"Test\","
                                + "\"lastName\":\"Driver\",\"email\":\"driver@example.test\","
                                + "\"enabled\":true,\"emailVerified\":false,\"createdTimestamp\":1234,"
                                + "\"attributes\":{\"internal\":\"not-returned\"}}]",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo(
                        "http://keycloak.test/admin/realms/car-platform/users/user-1/role-mappings/realm"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer service-account-token"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        List<KeycloakUserResponse> users = service.listUsers("driver", 0, 10);

        assertThat(users).containsExactly(new KeycloakUserResponse(
                "user-1",
                "driver",
                "Test",
                "Driver",
                "driver@example.test",
                true,
                "CUSTOMER",
                false,
                1234L));
        server.verify();
    }
}
