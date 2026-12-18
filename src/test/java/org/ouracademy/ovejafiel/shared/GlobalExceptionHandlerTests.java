package org.ouracademy.ovejafiel.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.util.NoSuchElementException;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.shared.domain.DomainValidationException;
import org.ouracademy.ovejafiel.shared.domain.PlanLimitException;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.context.request.WebRequest;

/**
 * Plain unit test for the handler methods themselves (status + body shape). The content negotiation
 * that actually produces an "application/problem+json" response only happens during real MVC
 * dispatch, not when calling the method directly — that part is covered end-to-end by
 * EventControllerTest#deletingAMissingEventReturnsA404Problem.
 */
class GlobalExceptionHandlerTests {

  private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
  private final WebRequest request = mock(WebRequest.class);

  @Test
  void noSuchElementExceptionBecomesA404Problem() {
    var response = handler.handleNotFound(new NoSuchElementException("nope"), request);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    var body = (ProblemDetail) response.getBody();
    assertThat(body.getStatus()).isEqualTo(404);
  }

  @Test
  void aPlanLimitBecomesA402ProblemWithItsCodeAndMessage() {
    var response =
        handler.handlePlanLimit(
            new PlanLimitException("limit.people", "El plan Gratis incluye hasta 50 personas."),
            request);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.PAYMENT_REQUIRED);
    var body = (ProblemDetail) response.getBody();
    assertThat(body.getStatus()).isEqualTo(402);
    assertThat(body.getDetail()).isEqualTo("El plan Gratis incluye hasta 50 personas.");
    assertThat(body.getProperties()).containsEntry("code", "limit.people");
  }

  @Test
  void unexpectedExceptionBecomesA500ProblemWithoutLeakingTheExceptionMessage() {
    var response = handler.handleUnexpected(new IllegalStateException("boom"), request);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    var body = (ProblemDetail) response.getBody();
    assertThat(body.getStatus()).isEqualTo(500);
    assertThat(body.getDetail()).isNull();
  }

  @Test
  void accessDeniedBecomesA403ProblemWithItsMessage() {
    var response = handler.handleForbidden(new AccessDeniedException("sin permiso"), request);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    var body = (ProblemDetail) response.getBody();
    assertThat(body.getStatus()).isEqualTo(403);
    assertThat(body.getDetail()).isEqualTo("sin permiso");
  }

  @Test
  void invalidBodyBecomesA400ProblemNamingEachFieldWithoutItsValue() throws Exception {
    var errors = new BeanPropertyBindingResult(new Object(), "request");
    errors.addError(new FieldError("request", "name", "secreto", false, null, null, "falta"));
    var method = Object.class.getMethod("equals", Object.class);
    var exception = new MethodArgumentNotValidException(new MethodParameter(method, 0), errors);

    var response =
        handler.handleMethodArgumentNotValid(
            exception, new HttpHeaders(), HttpStatus.BAD_REQUEST, request);

    var body = (ProblemDetail) response.getBody();
    assertThat(body.getDetail()).isEqualTo("name: falta");
  }

  @Test
  void domainValidationBecomesA400ProblemWithItsMessage() {
    var response =
        handler.handleDomainValidation(new DomainValidationException("regla rota"), request);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    var body = (ProblemDetail) response.getBody();
    assertThat(body.getDetail()).isEqualTo("regla rota");
  }
}
