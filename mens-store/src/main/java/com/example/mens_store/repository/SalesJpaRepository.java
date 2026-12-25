package com.example.mens_store.repository;

import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Query;
import com.example.mens_store.entity.PurchaseRecord;
import java.time.LocalDateTime;
import java.util.List;

public interface SalesJpaRepository extends Repository<PurchaseRecord,Long> {
    interface MonthRow {
        Integer getYr();
        Integer getMo();
        Long getIncome();
        Long getOrders();
    }
    interface Totals {
        Long getOrders();
        Long getIncome();
    }
    @Query("select count(o.id) as orders, coalesce(sum(case when o.status='HOAN_TAT' and o.paymentState='DA_THANH_TOAN' then o.total else 0 end),0) as income from PurchaseRecord o")
    Totals totals();

    @Query(value="SELECT COALESCE(SUM(amount),0) FROM ms_order_refunds",nativeQuery=true)
    long totalRefunds();

    interface ReturnMonth {
        Integer getYr();
        Integer getMo();
        Long getRefunded();
    }
    @Query(value="""
        SELECT YEAR(refunded_at) as yr, MONTH(refunded_at) as mo, SUM(amount) as refunded
        FROM ms_order_refunds WHERE refunded_at>=:since AND refunded_at<:until
        GROUP BY YEAR(refunded_at), MONTH(refunded_at)
        """,nativeQuery=true)
    List<ReturnMonth> monthlyRefunds(LocalDateTime since,LocalDateTime until);

    @Query("""
        select year(o.placed) as yr, month(o.placed) as mo, sum(case when o.paymentState='DA_THANH_TOAN' then o.total else 0 end) as income, count(o) as orders
        from PurchaseRecord o where o.status='HOAN_TAT' and o.placed>=:since and o.placed<:until
        group by year(o.placed),month(o.placed)
        """)
    List<MonthRow> monthly(LocalDateTime since, LocalDateTime until);
}
