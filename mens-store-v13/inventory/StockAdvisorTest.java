package com.example.mens_store.service;

import com.example.mens_store.model.Product;
import com.example.mens_store.service.MensSizeInventory.SizeRow;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StockAdvisorTest {
    private Product sample(int id,int stock){
        return new Product(id,"SP"+id,"Mẫu",1,"Áo thun","","","",120000,stock,false,id!=5);
    }
    private StockAdvisor.Entry shirt(int id,int s){
        var rows=List.of(new SizeRow("S","S",s),new SizeRow("M","M",10),new SizeRow("L","L",12),
                         new SizeRow("XL","XL",11),new SizeRow("XXL","XXL",10));
        return StockAdvisor.entry(sample(id,43+s),rows,false,Map.of("S",15L));
    }
    private StockAdvisor.Entry total(int id,int qty){
        return StockAdvisor.entry(sample(id,qty),List.of(),false,Map.of());
    }
    @Test void strictLimitAndIndividualSizes(){
        assertFalse(total(1,10).alert());
        assertTrue(total(1,9).alert());
        assertFalse(shirt(2,10).alert());
        assertEquals(1,shirt(2,9).lowCount());
        assertEquals(1,shirt(2,0).outCount());
        var low=shirt(2,9);
        assertTrue(low.alert());
        assertFalse(low.totalLow());
        assertFalse(low.mismatch());
        assertEquals(6,low.gap());
        assertEquals(1,new StockAdvisor.Variant("M","M",9,null).gap());
    }
    @Test void noInventedSizesAndNoPartialWrites(){
        var unsplit=total(3,9);
        assertFalse(unsplit.managed());
        assertEquals(0,unsplit.lowCount());
        assertEquals(5,unsplit.sizes().size());
        var partial=StockAdvisor.entry(sample(4,18),List.of(new SizeRow("S","S",4)),false,Map.of());
        assertTrue(partial.mismatch());
        assertEquals(1,partial.sizes().size());
    }
    @Test void countsAndFilteringPrecedePagination(){
        var data=List.of(total(1,0),shirt(2,9),shirt(3,10),total(4,9),shirt(5,0));
        var b=StockAdvisor.board(data,"alert","priority",0,2);
        assertEquals(4,b.alerts());
        assertEquals(2,b.lowSizes());
        assertEquals(2,b.lowTotal());
        assertEquals(1,b.empty());
        assertEquals(2,b.unallocated());
        assertEquals(2,b.result().getTotalPages());
        assertEquals(1,b.result().getContent().get(0).item().id());
        assertEquals(2,StockAdvisor.board(data,"sizes","priority",6,12).result().getTotalElements());
        assertEquals(0,StockAdvisor.board(List.of(),"sizes","priority",9,12).result().getNumber());
    }
    @Test void regressionUsesOnlySufficientHistory(){
        assertNull(StockAdvisor.forecast(new long[]{0,0,14,5}));
        assertEquals(15L,StockAdvisor.forecast(new long[]{3,6,9,12}));
        assertEquals(0L,StockAdvisor.forecast(new long[]{12,9,6,3}));
        assertEquals(8L,StockAdvisor.forecast(new long[]{8,8,8,8}));
    }
}
