package org.ouracademy.ovejafiel.billing.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ouracademy.ovejafiel.billing.domain.AiUsage;
import org.ouracademy.ovejafiel.billing.domain.AiUsageId;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/**
 * The counters only change with these single statements, so two instances of the agent answering at
 * the same time never go past the limit nor lose tokens.
 */
public interface AiUsageRepository extends JpaRepository<AiUsage, AiUsageId> {

  Optional<AiUsage> findByOrganizationIdAndMonth(PartyId organizationId, LocalDate month);

  /**
   * Adds one message to the month of the church only while it is under both caps (the cost cap is
   * inclusive: at the cap it is denied); answers the new count, or nothing when a cap was reached.
   * {@code id} is only used if the month has no row yet, and a first message always fits because
   * the caller has already refused a plan with no message or no dollar.
   */
  @Query(
      nativeQuery = true,
      value =
          """
          insert into billing_ai_usage
            (id, organization_id, month, messages, cost_usd, create_date, last_modified_date)
          values (:id, :organizationId, :month, 1, 0, now(), now())
          on conflict (organization_id, month) do update
            set messages = billing_ai_usage.messages + 1, last_modified_date = now()
            where billing_ai_usage.messages < :maxMessages
              and billing_ai_usage.cost_usd < :maxCostUsd
          returning messages
          """)
  List<Integer> reserveMessage(
      UUID id, UUID organizationId, LocalDate month, int maxMessages, BigDecimal maxCostUsd);

  @Modifying
  @Query(
      nativeQuery = true,
      value =
          """
          insert into billing_ai_reservation (id, organization_id, month, channel, create_date)
          values (:id, :organizationId, :month, :channel, now())
          """)
  int saveReservation(UUID id, UUID organizationId, LocalDate month, String channel);

  /**
   * Deletes the reservation and answers its church and month, one row ({@code [organization_id,
   * month]}); nothing when it was already consumed or never existed. Two calls at once: only one
   * gets the row.
   */
  @Query(
      nativeQuery = true,
      value =
          """
          delete from billing_ai_reservation where id = :id returning organization_id, month
          """)
  List<Object[]> consumeReservation(UUID id);

  /** Adds the tokens and the estimated cost of one answer, and takes {@code giveBack} messages. */
  @Modifying
  @Query(
      nativeQuery = true,
      value =
          """
          update billing_ai_usage
            set messages = greatest(messages - :giveBack, 0),
                input_tokens = input_tokens + :input,
                output_tokens = output_tokens + :output,
                cache_read_tokens = cache_read_tokens + :cacheRead,
                cache_write_tokens = cache_write_tokens + :cacheWrite,
                cost_usd = cost_usd + :cost,
                last_modified_date = now()
            where organization_id = :organizationId and month = :month
          """)
  int addUsage(
      UUID organizationId,
      LocalDate month,
      int giveBack,
      long input,
      long output,
      long cacheRead,
      long cacheWrite,
      BigDecimal cost);

  /** Turns a row of {@link #consumeReservation} into its church and month. */
  record Consumed(UUID organizationId, LocalDate month) {
    public static Consumed of(Object[] row) {
      return new Consumed((UUID) row[0], (LocalDate) row[1]);
    }
  }
}
