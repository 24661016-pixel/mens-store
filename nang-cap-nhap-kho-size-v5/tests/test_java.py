#!/usr/bin/env python3
"""Compile V5 Java 21 and simulate stale-stock guard; no real Spring/MySQL assumed."""
from pathlib import Path
from tempfile import TemporaryDirectory
import subprocess

bundle = Path(__file__).resolve().parents[1]

def write(root, rel, content):
    p = root/rel
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(content, encoding='utf-8')

with TemporaryDirectory(prefix='mens-v5-java-') as tmp:
    root=Path(tmp)
    for typ in ('Controller','Service'):
        write(root,f'org/springframework/stereotype/{typ}.java',f'package org.springframework.stereotype; public @interface {typ} {{}}')
    write(root,'org/springframework/transaction/annotation/Transactional.java','package org.springframework.transaction.annotation; public @interface Transactional {}')
    for typ in ('GetMapping','PostMapping','RequestMapping','PathVariable','RequestParam'):
        attrs = ('String value() default ""; boolean required() default true;' if typ=='RequestParam' else 'String value() default "";')
        write(root,f'org/springframework/web/bind/annotation/{typ}.java',f'package org.springframework.web.bind.annotation;public @interface {typ} {{{attrs}}}')
    write(root,'org/springframework/ui/Model.java','package org.springframework.ui;public interface Model {Model addAttribute(String key,Object value);}')
    write(root,'org/springframework/web/servlet/mvc/support/RedirectAttributes.java','package org.springframework.web.servlet.mvc.support;public interface RedirectAttributes {RedirectAttributes addFlashAttribute(String key,Object value);}')
    write(root,'org/springframework/jdbc/core/RowCallbackHandler.java','package org.springframework.jdbc.core;public interface RowCallbackHandler {void processRow(java.sql.ResultSet r) throws java.sql.SQLException;}')
    write(root,'org/springframework/jdbc/core/ResultSetExtractor.java','package org.springframework.jdbc.core;public interface ResultSetExtractor<T> {T extractData(java.sql.ResultSet r) throws java.sql.SQLException;}')
    write(root,'org/springframework/jdbc/core/JdbcTemplate.java', '''package org.springframework.jdbc.core;
import java.sql.*;
public class JdbcTemplate {
  public <T> T query(String sql,ResultSetExtractor<T> e,Object... args){return null;}
  public void query(String sql,RowCallbackHandler r,Object... args) {}
}''')
    write(root,'com/example/mens_store/service/MensSizeInventory.java', '''package com.example.mens_store.service;
import java.util.*;
public class MensSizeInventory {
 public record ProductRow(int id,String sku,String name,int categoryId,String categoryName,int total,boolean active,String image,long price,String color){}
 public record SizeRow(String code,String label,int quantity){}
 public static List<String> sizesFor(ProductRow p){return List.of("S","M","L","XL","XXL");}
 public static String label(String code){return code;}
 public ProductRow product(int id){return new ProductRow(id,"SP008","Polo",1,"Áo polo",31,true,"",289000,"Navy");}
 public List<ProductRow> products(){return List.of(product(8));}
 public Map<Integer,List<SizeRow>> sizeOverview(){return Map.of();}
 public int updated=0;
 public void update(int id,Map<String,String> req,String reason,String actor){updated++;}
}''')
    write(root,'TestStockV5.java', '''import com.example.mens_store.service.*;
import org.springframework.jdbc.core.*;
import java.lang.reflect.*;
import java.sql.*;
import java.util.*;
public class TestStockV5 {
 static class Fake extends JdbcTemplate {
  int total=31; LinkedHashMap<String,Integer> sizes=new LinkedHashMap<>();
  Fake(){sizes.put("S",0);sizes.put("M",8);sizes.put("L",12);sizes.put("XL",10);sizes.put("XXL",1);}
  ResultSet one(int n){
    final boolean[] first={true};
    return (ResultSet)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{ResultSet.class},(p,m,args)->{
      if(m.getName().equals("next")){boolean x=first[0];first[0]=false;return x;}
      if(m.getName().equals("getInt"))return n;
      throw new UnsupportedOperationException(m.getName());
    });
  }
  ResultSet size(String k,int n){
    return (ResultSet)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{ResultSet.class},(p,m,args)->{
      if(m.getName().equals("getString"))return k;
      if(m.getName().equals("getInt"))return n;
      throw new UnsupportedOperationException(m.getName());
    });
  }
  @Override public <T>T query(String sql,ResultSetExtractor<T> x,Object...args){
    try{return x.extractData(one(total));}catch(Exception ex){throw new RuntimeException(ex);}
  }
  @Override public void query(String sql,RowCallbackHandler cb,Object...args){
    try{for(var e:sizes.entrySet())cb.processRow(size(e.getKey(),e.getValue()));}
    catch(Exception ex){throw new RuntimeException(ex);}
  }
 }
 static Map<String,String> form(){
  Map<String,String> f=new HashMap<>();f.put("snapshot_total","31");f.put("snapshot_managed","true");
  f.put("snapshot_S","0");f.put("snapshot_M","8");f.put("snapshot_L","12");f.put("snapshot_XL","10");f.put("snapshot_XXL","1");
  f.put("size_S","0");f.put("size_M","8");f.put("size_L","12");f.put("size_XL","10");f.put("size_XXL","1");return f;
 }
 static void reject(Runnable r,String label){try{r.run();throw new AssertionError(label);}catch(IllegalArgumentException okay){}}
 public static void main(String[] args){
  Fake db=new Fake(); MensSizeInventory inventory=new MensSizeInventory();
  MensStockIntakeGuard svc=new MensStockIntakeGuard(db,inventory);
  svc.apply(8,form(),"kiểm kê","admin");
  if(inventory.updated!=1)throw new AssertionError("Expected exactly one delegated update");
  db.total=30;reject(()->svc.apply(8,form(),"kiểm kê","admin"),"stale total allowed");
  if(inventory.updated!=1)throw new AssertionError("Stale total unexpectedly updated");
  db.total=31;db.sizes.put("L",11);reject(()->svc.apply(8,form(),"kiểm kê","admin"),"stale size allowed");
  if(inventory.updated!=1)throw new AssertionError("Stale size unexpectedly updated");
  db.sizes.put("L",12);Map<String,String> f=form();f.put("snapshot_managed","false");
  reject(()->svc.apply(8,f,"kiểm kê","admin"),"stale managed flag allowed");
  if(inventory.updated!=1)throw new AssertionError("Stale flag unexpectedly updated");
  System.out.println("PASS: guarded update succeeds once; stale product, size or managed flag rejected");
 }
}''')
    sources=[str(p) for p in root.rglob('*.java')] + [str(p) for p in (bundle/'src/main/java').rglob('*.java')]
    result=subprocess.run(['javac','--release','21','-encoding','UTF-8','-d',str(root/'classes'),*sources],capture_output=True,text=True)
    if result.returncode:raise AssertionError(result.stdout+'\n'+result.stderr)
    subprocess.run(['java','-cp',str(root/'classes'),'TestStockV5'],check=True)
    print('PASS: Java 21 controller and service compile with simulated Spring/JDBC contracts')
