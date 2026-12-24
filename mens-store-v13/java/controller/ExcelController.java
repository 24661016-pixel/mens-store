package com.example.mens_store.controller;

import com.example.mens_store.dto.SalesWindow;
import com.example.mens_store.service.StoreExcel;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.io.IOException;
import java.time.LocalDate;
import java.util.Map;

@RestController
@RequestMapping("/quan-tri")
public class ExcelController {
    private final StoreExcel excel;
    public ExcelController(StoreExcel excel){this.excel=excel;}
    @GetMapping("/bao-cao.xlsx")
    public ResponseEntity<byte[]> download(@RequestParam Map<String,String> q)throws IOException{
        try{
            var window=SalesWindow.parse(q,LocalDate.now(SalesWindow.ZONE));
            String name="mens-store-"+window.from()+"_"+window.to()+".xlsx";
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename(name).build().toString())
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(excel.export(window));
        }catch(IllegalArgumentException error){
            return ResponseEntity.badRequest().contentType(new MediaType("text","plain",java.nio.charset.StandardCharsets.UTF_8))
                .body(error.getMessage().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }
}
