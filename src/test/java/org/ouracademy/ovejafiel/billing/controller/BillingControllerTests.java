package org.ouracademy.ovejafiel.billing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.billing.domain.Plan;
import org.ouracademy.ovejafiel.billing.query.get_billing.GetBillingQueryHandler;
import org.ouracademy.ovejafiel.billing.query.list_plans.ListPlansQueryHandler;
import org.ouracademy.ovejafiel.billing.query.list_plans.ListPlansResult;
import org.ouracademy.ovejafiel.iam.query.authorize.AuthorizeQueryHandler;
import org.ouracademy.ovejafiel.shared.OvejafielApplication;
import org.ouracademy.ovejafiel.shared.SecurityConfig;
import org.ouracademy.ovejafiel.shared.TestSecurityConfig;
import org.ouracademy.ovejafiel.shared.flags.InMemoryFlagsConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(BillingController.class)
@ContextConfiguration(classes = OvejafielApplication.class)
@Import({TestSecurityConfig.class, SecurityConfig.class, InMemoryFlagsConfig.class})
class BillingControllerTests {

  @Autowired MockMvcTester mvc;

  @MockitoBean GetBillingQueryHandler getBillingQueryHandler;
  @MockitoBean ListPlansQueryHandler listPlansQueryHandler;
  @MockitoBean AuthorizeQueryHandler authorizeQueryHandler;

  @Test
  void anyoneGetsThePlansWithoutAToken() {
    given(listPlansQueryHandler.handle(any()))
        .willReturn(
            new ListPlansResult(
                15,
                Plan.COMPLETE,
                List.of(
                    new ListPlansResult.PlanResult(
                        Plan.FREE,
                        "Gratis",
                        "Para probar.",
                        "PEN",
                        BigDecimal.ZERO,
                        null,
                        50,
                        1,
                        20,
                        null,
                        null,
                        false,
                        List.of()))));

    var body = assertThat(mvc.get().uri("/v1/public/plans")).hasStatusOk().bodyJson();

    body.extractingPath("$.trialDays").isEqualTo(15);
    body.extractingPath("$.plans[0].plan").isEqualTo("FREE");
  }

  @Test
  void thePlanOfAChurchNeedsAToken() {
    assertThat(mvc.get().uri("/v1/organizations/" + UUID.randomUUID() + "/billing")).hasStatus(401);

    verifyNoInteractions(getBillingQueryHandler, authorizeQueryHandler);
  }
}
