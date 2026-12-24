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
    @Query("select count(o.id) as orders, coalesce(sum(case when o.status='HOAN_TAT' then o.total else 0 end),0) as income from PurchaseRecord o")
    Totals totals();

    @Query("""
        select year(o.placed) as yr, month(o.placed) as mo, sum(o.total) as income, count(o) as orders
        from PurchaseRecord o where o.status='HOAN_TAT' and o.placed>=:since and o.placed<:until
        group by year(o.placed),month(o.placed)
        """)
    List<MonthRow> monthly(LocalDateTime since, LocalDateTime until);
}
