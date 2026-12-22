package org.ouracademy.ovejafiel.billing.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class AiPricingTests {

  AiPricing pricing = new AiPricing();

  @Test
  void tokensArePricedPerModelAndAnUnknownModelCostsAsTheDefault() {
    var tokens = new AiPricing.Tokens(2_000, 800, 20_000, 0);

    // 2,000 × 2 + 800 × 10 + 20,000 × 0.10 dollars per million.
    assertThat(pricing.cost("claude-sonnet-5-5", tokens)).isEqualByComparingTo("0.014");
    assertThat(pricing.cost("claude-haiku-5-5", tokens)).isEqualByComparingTo("0.0008");
    assertThat(pricing.cost("some-new-model", tokens)).isEqualByComparingTo("0.014");
    assertThat(pricing.cost(null, tokens)).isEqualByComparingTo("0.014");
    assertThat(pricing.knows("some-new-model")).isFalse();
    assertThat(pricing.knows("claude-opus-5-5")).isTrue();
  }

  @Test
  void aConfiguredPriceAddsOrChangesAModelWithoutLosingTheOthers() {
    var configured =
        new Binder(
                new MapConfigurationPropertySource(
                    Map.of(
                        "billing.ai.prices.claude-haiku-5-5.input", "1",
                        "billing.ai.prices.claude-haiku-5-5.output", "5",
                        "billing.ai.prices.claude-haiku-5-5.cache-read", "0",
                        "billing.ai.prices.claude-haiku-5-5.cache-write", "0",
                        "billing.ai.default-model", "claude-haiku-5-5")))
            .bind("billing.ai", Bindable.ofInstance(new AiPricing()))
            .get();
    var tokens = new AiPricing.Tokens(1_000_000, 1_000_000, 0, 0);

    assertThat(configured.cost("claude-haiku-5-5", tokens)).isEqualByComparingTo("6");
    assertThat(configured.cost("claude-sonnet-5-5", tokens)).isEqualByComparingTo("12");
    assertThat(configured.cost("some-new-model", tokens)).isEqualByComparingTo("6");
  }

  @Test
  void withoutAPriceForTheDefaultModelNothingIsCharged() {
    pricing.setPrices(Map.of());

    assertThat(pricing.cost("claude-sonnet-5-5", new AiPricing.Tokens(1, 1, 1, 1))).isZero();
  }
}
