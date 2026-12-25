package org.ouracademy.ovejafiel.billing;

import java.util.concurrent.atomic.AtomicInteger;
import org.hibernate.resource.jdbc.spi.StatementInspector;

/** Counts the SQL statements Hibernate runs that read {@code billing_plan_template}. */
public class TemplateReads implements StatementInspector {

  private final AtomicInteger count = new AtomicInteger();

  @Override
  public String inspect(String sql) {
    if (sql.contains("billing_plan_template")) {
      count.incrementAndGet();
    }
    return sql;
  }

  public void reset() {
    count.set(0);
  }

  public int count() {
    return count.get();
  }
}
