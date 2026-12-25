package com.example.mens_store.service;

import static org.junit.jupiter.api.Assertions.*;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.util.LinkedMultiValueMap;

class ReturnItemsTest {
    private final LocalDateTime received=LocalDateTime.of(2026,12,24,9,30,0);
    private final List<ReturnItems.Item> lines=List.of(
        new ReturnItems.Item(10,1,"Áo polo","M",3,175000),
        new ReturnItems.Item(11,1,"Áo polo","L",2,175000));

    @Test void deadlineIsInclusiveAndBasedOnActualDelivery(){
        assertFalse(ReturnItems.eligible(null,received));
        assertFalse(ReturnItems.eligible(received,received.minusSeconds(1)));
        assertTrue(ReturnItems.eligible(received,received));
        assertTrue(ReturnItems.eligible(received,received.plusHours(72)));
        assertFalse(ReturnItems.eligible(received,received.plusHours(72).plusSeconds(1)));
    }
    @Test void canReturnDifferentSizesAndPartialQuantities(){
        var form=new LinkedMultiValueMap<String,String>();
        form.add("return_10","1");form.add("return_11","2");form.add("reason","KHAC");
        var selected=ReturnItems.select(lines,form);
        assertEquals(List.of("Áo polo · M × 1","Áo polo · L × 2"),
            selected.stream().map(ReturnItems.Item::summary).toList());
        form.set("return_10","0");
        assertEquals(11L,ReturnItems.select(lines,form).getFirst().id());
    }
    @Test void rejectsOverQuantityUnknownDuplicateFractionAndEmpty(){
        var form=new LinkedMultiValueMap<String,String>();
        assertThrows(IllegalArgumentException.class,()->ReturnItems.select(lines,form));
        for(String raw:List.of("0","-1","4","1.2","100000000000","")){
            form.set("return_10",raw);
            assertThrows(IllegalArgumentException.class,()->ReturnItems.select(lines,form));
        }
        form.set("return_10","1");form.add("return_99","1");
        assertThrows(IllegalArgumentException.class,()->ReturnItems.select(lines,form));
        form.remove("return_99");form.add("return_10","1");
        assertThrows(IllegalArgumentException.class,()->ReturnItems.select(lines,form));
    }
}
