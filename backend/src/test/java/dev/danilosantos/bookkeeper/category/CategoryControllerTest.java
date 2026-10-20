package dev.danilosantos.bookkeeper.category;

import dev.danilosantos.bookkeeper.auth.dto.LoginRequest;
import dev.danilosantos.bookkeeper.auth.dto.TokenResponse;
import dev.danilosantos.bookkeeper.category.dto.CategoryRequest;
import dev.danilosantos.bookkeeper.category.dto.CategoryResponse;
import dev.danilosantos.bookkeeper.user.dto.CreateUserRequest;
import dev.danilosantos.bookkeeper.user.dto.UserResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
class CategoryControllerTest {

    @Autowired
    private TestRestTemplate restTemplate;

    private String registerAndLogin(String email) {
        ResponseEntity<UserResponse> registered = restTemplate.postForEntity(
                "/users", new CreateUserRequest("Test User", email, "password123"), UserResponse.class);
        assertThat(registered.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        ResponseEntity<TokenResponse> response = restTemplate.postForEntity(
                "/auth/login", new LoginRequest(email, "password123"), TokenResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody().accessToken();
    }

    private HttpHeaders authHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return headers;
    }

    private ResponseEntity<String> postCategory(String token, String name) {
        return restTemplate.exchange("/categories", HttpMethod.POST,
                new HttpEntity<>(new CategoryRequest(name), authHeaders(token)), String.class);
    }

    private CategoryResponse createCategory(String token, String name) {
        ResponseEntity<CategoryResponse> response = restTemplate.exchange("/categories", HttpMethod.POST,
                new HttpEntity<>(new CategoryRequest(name), authHeaders(token)), CategoryResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getHeaders().getLocation()).hasPath("/categories/" + response.getBody().id());
        return response.getBody();
    }

    @Test
    void rejectsCategoryEndpointsWithoutToken() {
        ResponseEntity<String> response = restTemplate.getForEntity("/categories", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void createsAndFindsOwnCategory() {
        String token = registerAndLogin("category-create@example.com");
        CategoryResponse created = createCategory(token, "Mercado");

        ResponseEntity<CategoryResponse> found = restTemplate.exchange("/categories/" + created.id(),
                HttpMethod.GET, new HttpEntity<>(authHeaders(token)), CategoryResponse.class);

        assertThat(found.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(found.getBody().name()).isEqualTo("Mercado");
    }

    @Test
    void rejectsBlankName() {
        String token = registerAndLogin("category-blank@example.com");

        assertThat(postCategory(token, "  ").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void rejectsDuplicateNameButAllowsSameNameForAnotherUser() {
        String token = registerAndLogin("category-dup@example.com");
        String otherToken = registerAndLogin("category-dup-other@example.com");
        createCategory(token, "Casa");

        assertThat(postCategory(token, "Casa").getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(postCategory(otherToken, "Casa").getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    @Test
    void listsOnlyOwnCategoriesSortedByName() {
        String token = registerAndLogin("category-list@example.com");
        String otherToken = registerAndLogin("category-list-other@example.com");
        createCategory(token, "Transporte");
        createCategory(token, "Alimentação");
        createCategory(otherToken, "Alheia");

        ResponseEntity<CategoryResponse[]> response = restTemplate.exchange("/categories", HttpMethod.GET,
                new HttpEntity<>(authHeaders(token)), CategoryResponse[].class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).extracting(CategoryResponse::name).containsExactly("Alimentação", "Transporte");
    }

    @Test
    void renamesOwnCategory() {
        String token = registerAndLogin("category-rename@example.com");
        CategoryResponse created = createCategory(token, "Lazer");

        ResponseEntity<CategoryResponse> response = restTemplate.exchange("/categories/" + created.id(),
                HttpMethod.PUT, new HttpEntity<>(new CategoryRequest("Diversão"), authHeaders(token)),
                CategoryResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().name()).isEqualTo("Diversão");
    }

    @Test
    void cannotReachAnotherUsersCategory() {
        String ownerToken = registerAndLogin("category-victim@example.com");
        String intruderToken = registerAndLogin("category-intruder@example.com");
        CategoryResponse created = createCategory(ownerToken, "Privada");
        String url = "/categories/" + created.id();

        ResponseEntity<String> get = restTemplate.exchange(
                url, HttpMethod.GET, new HttpEntity<>(authHeaders(intruderToken)), String.class);
        ResponseEntity<String> put = restTemplate.exchange(
                url, HttpMethod.PUT, new HttpEntity<>(new CategoryRequest("Hack"), authHeaders(intruderToken)),
                String.class);
        ResponseEntity<String> delete = restTemplate.exchange(
                url, HttpMethod.DELETE, new HttpEntity<>(authHeaders(intruderToken)), String.class);

        assertThat(get.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(put.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(delete.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void deletedCategoryBecomesInaccessibleAndItsNameReusable() {
        String token = registerAndLogin("category-delete@example.com");
        CategoryResponse created = createCategory(token, "Viagem");
        String url = "/categories/" + created.id();

        ResponseEntity<Void> deleteResponse = restTemplate.exchange(
                url, HttpMethod.DELETE, new HttpEntity<>(authHeaders(token)), Void.class);
        assertThat(deleteResponse.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        ResponseEntity<String> getAfterDelete = restTemplate.exchange(
                url, HttpMethod.GET, new HttpEntity<>(authHeaders(token)), String.class);
        assertThat(getAfterDelete.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(postCategory(token, "Viagem").getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }
}
