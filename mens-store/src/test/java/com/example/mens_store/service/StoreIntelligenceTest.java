package com.example.mens_store.service;

import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import com.example.mens_store.service.StoreIntelligence.*;

class StoreIntelligenceTest {
    private static Item item(String sku, int qty, int sold){ return new Item(sku,sku,qty,sold); }

    @Test void noSalesStillSegmentsInventory(){
        var rows=List.of(item("A",2,0),item("B",2,0),item("C",50,0),item("D",100,0));
        var grouped=StoreIntelligence.fit(rows);
        assertEquals(3,grouped.size());
        assertEquals(2,grouped.get(0).members().size());
        assertEquals(100.0,grouped.get(2).stock());
        assertEquals(grouped,StoreIntelligence.fit(rows));
    }
    @Test void handlesEmptyOrConstantValues(){
        assertTrue(StoreIntelligence.fit(List.of()).isEmpty());
        assertEquals(1,StoreIntelligence.fit(List.of(item("A",5,1),item("B",5,1))).size());
    }
    @Test void normalizesAndUsesBothAxes(){
        var rows=List.of(item("A",10000,0),item("B",10000,10),item("C",0,10),item("D",9999,10));
        var grouped=StoreIntelligence.fit(rows);
        var group=grouped.stream().filter(c->c.members().contains(rows.get(1))).findFirst().orElseThrow();
        assertEquals(List.of(rows.get(1),rows.get(3)),group.members());
    }
    @Test void refundsCanExceedSalesOnOneDay(){
        assertEquals(-20,new Day(LocalDate.of(2026,1,1),2,1,30,50).net());
    }
}
