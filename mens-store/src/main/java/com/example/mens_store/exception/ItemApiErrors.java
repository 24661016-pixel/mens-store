package com.example.mens_store.exception;

import com.example.mens_store.controller.ItemApiController;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;

@org.springframework.core.annotation.Order(0)
@RestControllerAdvice(assignableTypes=ItemApiController.class)
public class ItemApiErrors {
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<?> status(ResponseStatusException ex){
        return ResponseEntity.status(ex.getStatusCode()).body(Map.of("error",Objects.toString(ex.getReason(),"Yêu cầu không hợp lệ.")));
    }
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<?> invalid(MethodArgumentNotValidException ex){
        Map<String,String> fields=new LinkedHashMap<>();
        ex.getFieldErrors().forEach(err->fields.put(err.getField(),err.getDefaultMessage()));
        return ResponseEntity.badRequest().body(Map.of("fields",fields));
    }
    @ExceptionHandler({HttpMessageNotReadableException.class,MethodArgumentTypeMismatchException.class})
    public ResponseEntity<?> badInput(){
        return ResponseEntity.badRequest().body(Map.of("error","Kiểm tra dữ liệu và định dạng JSON."));
    }
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<?> conflict(){
        return ResponseEntity.status(409).body(Map.of("error","Kiểm tra mã sản phẩm trùng hoặc dữ liệu liên kết."));
    }
}
