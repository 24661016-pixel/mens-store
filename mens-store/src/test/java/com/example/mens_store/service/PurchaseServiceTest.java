package com.example.mens_store.service;
import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import com.example.mens_store.service.PurchaseService.Input;

class PurchaseServiceTest {
    private PurchaseService.Amount amount(int units,long base,String tax,long sale){
        return PurchaseService.calculate(new Input(1,"M",units,base,new BigDecimal(tax),sale));
    }
    @Test void landedCostAndMargin(){
        var a=amount(12,100000,"8.00",179000);
        assertEquals(8000,a.tax());assertEquals(108000,a.cost());assertEquals(71000,a.profit());
        assertEquals(96000,a.taxTotal());assertEquals(1296000,a.costTotal());
        assertEquals(2148000,a.saleTotal());assertEquals(852000,a.profitTotal());
    }
    @Test void unitRoundingAndLoss(){
        var a=amount(5,105,"10",110);
        assertEquals(11,a.tax());assertEquals(55,a.taxTotal());assertEquals(-30,a.profitTotal());
        assertEquals(0,amount(1,15,"0",15).profit());
        assertEquals(125,amount(1,1000,"12.50",1200).tax());
    }
    @Test void rejectMalformedPurchases(){
        assertThrows(IllegalArgumentException.class,()->amount(0,100,"10",150));
        assertThrows(IllegalArgumentException.class,()->amount(1,-100,"8",50));
        assertThrows(IllegalArgumentException.class,()->amount(1,100,"8.555",50));
        assertThrows(IllegalArgumentException.class,()->amount(1,100,"101",50));
        assertThrows(IllegalArgumentException.class,()->amount(1,100,"10",0));
    }
}
