package org.ouracademy.ovejafiel.billing.repository;

import java.time.LocalDate;
import java.util.UUID;
import org.ouracademy.ovejafiel.billing.domain.Subscription;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface SubscriptionRepository extends JpaRepository<Subscription, PartyId> {

  /**
   * Starts the trial on {@code today} unless the church already has a row; answers 0 then, so
   * nothing restarts it. Runs in the transaction that creates the church.
   */
  @Modifying
  @Query(
      nativeQuery = true,
      value =
          """
          insert into billing_subscription
              (organization_id, trial_started_on, create_date, last_modified_date)
          values (:organizationId, :today, now(), now())
          on conflict do nothing
          """)
  int startTrial(UUID organizationId, LocalDate today);
}
