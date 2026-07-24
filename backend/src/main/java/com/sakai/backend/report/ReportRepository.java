package com.sakai.backend.report;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Read-only native aggregations for the admin sales report. An order counts as
 * revenue once it has been paid ({@code PAID} and every post-payment state);
 * refunds are subtracted on the day the return was refunded. All money is MYR.
 */
public interface ReportRepository extends Repository<com.sakai.backend.order.Order, java.util.UUID> {

    String PAID_STATES = "('PAID','PROCESSING','SHIPPED','DELIVERED','REFUNDED')";

    // Buckets are cut on UTC day boundaries so they align exactly with the
    // Instant range the service passes, regardless of the DB session timezone.

    /** [date, gross_revenue, order_count] per day for paid orders. */
    @Query(value = "select date(o.placed_at at time zone 'UTC') d, sum(o.grand_total) revenue, count(*) orders "
            + "from orders o "
            + "where o.status in " + PAID_STATES + " and o.placed_at >= :from and o.placed_at < :to "
            + "group by date(o.placed_at at time zone 'UTC') order by date(o.placed_at at time zone 'UTC')",
            nativeQuery = true)
    List<Object[]> dailyGross(@Param("from") Instant from, @Param("to") Instant to);

    /** [date, units_sold] per day for paid orders. */
    @Query(value = "select date(o.placed_at at time zone 'UTC') d, coalesce(sum(oi.quantity), 0) units "
            + "from orders o join order_items oi on oi.order_id = o.id "
            + "where o.status in " + PAID_STATES + " and o.placed_at >= :from and o.placed_at < :to "
            + "group by date(o.placed_at at time zone 'UTC') order by date(o.placed_at at time zone 'UTC')",
            nativeQuery = true)
    List<Object[]> dailyUnits(@Param("from") Instant from, @Param("to") Instant to);

    /** [date, refunded_amount] per day for partial RMA refunds, keyed by when the return was refunded. */
    @Query(value = "select date(r.updated_at at time zone 'UTC') d, sum(r.refund_amount) refunds "
            + "from return_requests r "
            + "where r.status = 'REFUNDED' and r.updated_at >= :from and r.updated_at < :to "
            + "group by date(r.updated_at at time zone 'UTC') order by date(r.updated_at at time zone 'UTC')",
            nativeQuery = true)
    List<Object[]> dailyReturnRefunds(@Param("from") Instant from, @Param("to") Instant to);

    /**
     * [date, refunded_amount] per day for whole-order (Phase 8) refunds. These are
     * attributed to the order's placement day so they cancel that day's gross —
     * a fully refunded order nets to zero. Amount is the captured payment amount.
     */
    @Query(value = "select date(o.placed_at at time zone 'UTC') d, sum(p.amount) refunds "
            + "from payments p join orders o on o.id = p.order_id "
            + "where p.status = 'REFUNDED' and o.placed_at >= :from and o.placed_at < :to "
            + "group by date(o.placed_at at time zone 'UTC') order by date(o.placed_at at time zone 'UTC')",
            nativeQuery = true)
    List<Object[]> dailyOrderRefunds(@Param("from") Instant from, @Param("to") Instant to);

    /** [product_name, sku, units, revenue] for the best sellers in the window. */
    @Query(value = "select oi.product_name_snapshot name, oi.sku_snapshot sku, "
            + "sum(oi.quantity) units, sum(oi.line_total) revenue "
            + "from order_items oi join orders o on o.id = oi.order_id "
            + "where o.status in " + PAID_STATES + " and o.placed_at >= :from and o.placed_at < :to "
            + "group by oi.product_name_snapshot, oi.sku_snapshot "
            + "order by units desc, revenue desc limit :limit", nativeQuery = true)
    List<Object[]> topProducts(@Param("from") Instant from, @Param("to") Instant to, @Param("limit") int limit);

    /** [category_name, units, revenue] by category (goods line totals). */
    @Query(value = "select coalesce(c.name, 'Uncategorised') category, "
            + "sum(oi.quantity) units, sum(oi.line_total) revenue "
            + "from order_items oi "
            + "join orders o on o.id = oi.order_id "
            + "join product_variants pv on pv.id = oi.variant_id "
            + "join products p on p.id = pv.product_id "
            + "left join categories c on c.id = p.category_id "
            + "where o.status in " + PAID_STATES + " and o.placed_at >= :from and o.placed_at < :to "
            + "group by c.name order by revenue desc", nativeQuery = true)
    List<Object[]> revenueByCategory(@Param("from") Instant from, @Param("to") Instant to);
}
