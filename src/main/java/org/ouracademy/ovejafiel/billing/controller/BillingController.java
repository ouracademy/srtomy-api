package org.ouracademy.ovejafiel.billing.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import java.util.NoSuchElementException;
import java.util.UUID;
import lombok.AllArgsConstructor;
import org.ouracademy.ovejafiel.billing.controller.dto.BillingResponse;
import org.ouracademy.ovejafiel.billing.controller.dto.PlansResponse;
import org.ouracademy.ovejafiel.billing.query.get_billing.GetBillingQuery;
import org.ouracademy.ovejafiel.billing.query.get_billing.GetBillingQueryHandler;
import org.ouracademy.ovejafiel.billing.query.list_plans.ListPlansQuery;
import org.ouracademy.ovejafiel.billing.query.list_plans.ListPlansQueryHandler;
import org.ouracademy.ovejafiel.iam.domain.Permission;
import org.ouracademy.ovejafiel.iam.query.authorize.AuthorizeQuery;
import org.ouracademy.ovejafiel.iam.query.authorize.AuthorizeQueryHandler;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlags;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * The plans. Anyone can compare the plan templates; anyone who can see a node ({@code org.read})
 * can see the plan of its church, because the web app needs it to tell what is locked.
 */
@RestController
@AllArgsConstructor
@Tag(name = "billing")
public class BillingController {

  /** How long a browser or a CDN may keep the catalog: a price changes with a migration. */
  private static final Duration CATALOG_MAX_AGE = Duration.ofMinutes(5);

  GetBillingQueryHandler getBillingQueryHandler;
  ListPlansQueryHandler listPlansQueryHandler;
  AuthorizeQueryHandler authorizeQueryHandler;
  FeatureFlags featureFlags;

  /**
   * Shows the plan of the church: the plan it is on (FREE, BASIC or COMPLETE) and its status, how
   * many people and locations it uses against the maximum of the plan, the AI assistant messages
   * and WhatsApp reminders used this month against theirs (the reminders used may exceed their
   * maximum if the plan dropped during the month), and every plan with what it includes and what it
   * costs a month and a year, and which paid features (Excel export, group emails and the like, own
   * WhatsApp number) the church may use today. During the first 15 days of a church the plan is
   * COMPLETE with status TRIAL, and the answer says when the trial ends and how many days are left.
   * Answers 404 while plans are not available. Needs {@code org.read}.
   *
   * @param id Id of the node: a church, location, group or ministry. The plan is the church's.
   */
  @GetMapping("organizations/{id}/billing")
  public BillingResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    if (!featureFlags.isEnabled(FeatureFlagRegistry.PLANS_AND_PAYMENTS)) {
      throw new NoSuchElementException("Plans are not available");
    }
    var node = new PartyId(id);
    authorizeQueryHandler.handle(new AuthorizeQuery(jwt.getSubject(), node, Permission.ORG_READ));
    return BillingResponse.from(getBillingQueryHandler.handle(new GetBillingQuery(node)));
  }

  /**
   * Lists the plans anyone can choose (FREE, BASIC and COMPLETE), from the cheapest, as their
   * templates write them: name, who each is for, monthly and yearly price with taxes, limits of
   * people, locations, AI assistant messages and WhatsApp reminders, the price of the church's own
   * WhatsApp number on top, which plan to recommend and what else each includes; also how many days
   * of trial a new church gets and of which plan. Needs no session, and answers whatever the flag
   * of plans says: these prices are public and the landing always shows them.
   */
  @GetMapping("public/plans")
  public ResponseEntity<PlansResponse> listPlans() {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.maxAge(CATALOG_MAX_AGE).cachePublic())
        .body(PlansResponse.from(listPlansQueryHandler.handle(new ListPlansQuery())));
  }
}
