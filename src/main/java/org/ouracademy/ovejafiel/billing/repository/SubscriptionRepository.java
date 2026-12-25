package org.ouracademy.ovejafiel.billing.repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import org.ouracademy.ovejafiel.billing.domain.Subscription;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface SubscriptionRepository extends JpaRepository<Subscription, PartyId> {

  /**
   * Starts the trial on {@code today}, with {@code now} as the audit dates of the row, linked to
   * the free plan, unless the church already has a row; answers 0 then, so nothing restarts it.
   * Runs in the transaction that creates the church.
   */
  @Modifying
  @Query(
      nativeQuery = true,
      value =
          """
          insert into billing_subscription
              (organization_id, trial_started_on, plan_template_id, create_date, last_modified_date)
          select :organizationId, :today, id, :now, :now
          from billing_plan_template
          where code = 'FREE'
          on conflict do nothing
          """)
  int startTrial(UUID organizationId, LocalDate today, LocalDateTime now);
}
