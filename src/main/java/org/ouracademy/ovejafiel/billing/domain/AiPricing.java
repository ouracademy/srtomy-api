package org.ouracademy.ovejafiel.billing.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * What an answer of the AI assistant costs, to compare the month with the dollar cap of the plan.
 * The prices are Anthropic's list prices of November 2026 in dollars per million tokens (cache
 * writes at 1.25 times the input); a model is added or changed with {@code
 * billing.ai.prices.<model>.input} and so on, and any other model is priced as {@code
 * billing.ai.default-model}.
 */
@Component
@ConfigurationProperties("billing.ai")
@Getter
@Setter
public class AiPricing {

  private static final BigDecimal MILLION = BigDecimal.valueOf(1_000_000);

  /** Dollars per million tokens. */
  public record ModelPrice(
      BigDecimal input, BigDecimal output, BigDecimal cacheRead, BigDecimal cacheWrite) {

    static ModelPrice of(String input, String output, String cacheRead, String cacheWrite) {
      return new ModelPrice(
          new BigDecimal(input),
          new BigDecimal(output),
          new BigDecimal(cacheRead),
          new BigDecimal(cacheWrite));
    }
  }

  /** Tokens of one answer, as the AI SDK reports them. */
  public record Tokens(long input, long output, long cacheRead, long cacheWrite) {}

  private String defaultModel = "claude-sonnet-5-5";

  private Map<String, ModelPrice> prices =
      new HashMap<>(
          Map.of(
              "claude-sonnet-5-5", ModelPrice.of("2.00", "10.00", "0.10", "2.50"),
              "claude-haiku-5-5", ModelPrice.of("0.10", "0.50", "0.01", "0.125"),
              "claude-opus-5-5", ModelPrice.of("4.00", "20.00", "0.20", "5.00")));

  public boolean knows(String model) {
    return model != null && prices.containsKey(model);
  }

  /**
   * The estimated cost of {@code tokens} with {@code model}; an unknown one costs as the default.
   */
  public BigDecimal cost(String model, Tokens tokens) {
    var price = knows(model) ? prices.get(model) : prices.get(defaultModel);
    if (price == null) {
      return BigDecimal.ZERO;
    }
    return price
        .input()
        .multiply(BigDecimal.valueOf(tokens.input()))
        .add(price.output().multiply(BigDecimal.valueOf(tokens.output())))
        .add(price.cacheRead().multiply(BigDecimal.valueOf(tokens.cacheRead())))
        .add(price.cacheWrite().multiply(BigDecimal.valueOf(tokens.cacheWrite())))
        .divide(MILLION, 6, RoundingMode.HALF_UP);
  }
}
