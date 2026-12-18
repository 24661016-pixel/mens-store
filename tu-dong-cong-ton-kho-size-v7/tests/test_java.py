#!/usr/bin/env python3
"""Run Java 21 tests against V3 stock service patched by V7, with fake JDBC.
Not a substitute for live Maven/MySQL integration testing.
"""
from pathlib import Path
from tempfile import TemporaryDirectory
import subprocess, shutil, os

root=Path(__file__).resolve().parents[1]
base=Path('/mnt/data/work_stock_request/v3/src/main/java/com/example/mens_store/service/MensSizeInventory.java')
v5=Path('/mnt/data/inventory_v5_bundle/src/main/java/com/example/mens_store/service/MensStockIntakeGuard.java')
assert base.is_file() and v5.is_file()
import sys
sys.path.insert(0,str(root))
import install

with TemporaryDirectory(prefix='mens-v7-java-') as d:
    p=Path(d)
    def put(rel,content):
        f=p/rel;f.parent.mkdir(parents=True,exist_ok=True);f.write_text(content,encoding='utf-8')
    # Apply V7 update with exact original snippet without writing project files.
    data=base.read_text(encoding='utf-8')
    old='''        if (before.isEmpty() && total != previousTotal)
            throw new IllegalArgumentException("Lần đầu phân bổ phải đủ " + previousTotal +
                " sản phẩm đang có. Nếu tồn thực tế khác, hãy kiểm kê tổng tồn trước.");
        if (!before.isEmpty() && total != previousTotal && (reason == null || reason.isBlank()))
            throw new IllegalArgumentException("Nhập lý do nhập hàng/kiểm kê khi thay đổi tổng tồn kho.");
        String why = before.isEmpty() ? "Phân bổ tồn kho ban đầu" :
            ((reason == null || reason.isBlank()) ? "Điều chỉnh phân bố giữa các size" : reason.trim());'''
    new='''        // MSIV7_AUTO_AGGREGATE: a truly empty product may receive its first stock receipt.
        // Nonempty legacy aggregates MUST be reconciled before creating size rows.
        boolean firstReceipt = before.isEmpty() && previousTotal == 0 && total > 0;
        if (before.isEmpty() && total != previousTotal && !firstReceipt)
            throw new IllegalArgumentException("Lần đầu phân bổ phải đủ " + previousTotal +
                " sản phẩm đang có. Nếu tồn thực tế khác, hãy kiểm kê tổng tồn trước.");
        if ((firstReceipt || (!before.isEmpty() && total != previousTotal)) &&
                (reason == null || reason.isBlank()))
            throw new IllegalArgumentException("Nhập lý do nhập hàng/kiểm kê khi thay đổi tổng tồn kho.");
        String why = before.isEmpty() ? (firstReceipt ? reason.trim() : "Phân bổ tồn kho ban đầu") :
            ((reason == null || reason.isBlank()) ? "Điều chỉnh phân bố giữa các size" : reason.trim());'''
    data=install.once(data,old,new,'V3')
    put('com/example/mens_store/service/MensSizeInventory.java',data)
    put('com/example/mens_store/service/MensStockIntakeGuard.java',v5.read_text(encoding='utf-8'))
    stubs={
      'org/springframework/stereotype/Service.java':'package org.springframework.stereotype; public @interface Service {}',
      'org/springframework/transaction/annotation/Transactional.java':'package org.springframework.transaction.annotation; public @interface Transactional {}',
      'org/springframework/jdbc/core/RowMapper.java':'package org.springframework.jdbc.core;import java.sql.*; public interface RowMapper<T>{T mapRow(ResultSet rs,int n) throws SQLException;}',
      'org/springframework/jdbc/core/RowCallbackHandler.java':'package org.springframework.jdbc.core;import java.sql.*; public interface RowCallbackHandler{void processRow(ResultSet rs) throws SQLException;}',
      'org/springframework/jdbc/core/ResultSetExtractor.java':'package org.springframework.jdbc.core;import java.sql.*; public interface ResultSetExtractor<T>{T extractData(ResultSet rs) throws SQLException;}',
      'org/springframework/jdbc/core/JdbcTemplate.java':'''package org.springframework.jdbc.core;
import java.util.*;public class JdbcTemplate {
 public <T> List<T> query(String sql,RowMapper<T> m,Object... a){return List.of();}
 public <T> T query(String sql,ResultSetExtractor<T> ex,Object...a){return null;}
 public void query(String sql,RowCallbackHandler cb,Object...a){}
 public <T> T queryForObject(String sql,Class<T> clazz,Object...a){return null;}
 public int update(String sql,Object...a){return 1;}
}'''
    }
    for n,c in stubs.items():put(n,c)
    put('TestAuto.java',r'''import com.example.mens_store.service.*;
import org.springframework.jdbc.core.*;
import java.util.*;import java.sql.*;import java.lang.reflect.*;
public class TestAuto {
 static class Db extends JdbcTemplate {
  int aggregate; Map<String,Integer> bySize=new LinkedHashMap<>(); int writes=0;
  Db(int total){aggregate=total;}
  ResultSet cursor(Object...cols){
   final boolean[] first={true};
   return (ResultSet)Proxy.newProxyInstance(ResultSet.class.getClassLoader(),new Class[]{ResultSet.class},(p,m,a)->{
    String method=m.getName();
    if(method.equals("next")){boolean v=first[0];first[0]=false;return v;}
    int idx=a!=null&&a.length>0&&a[0] instanceof Integer ? (Integer)a[0]-1:-1;
    if(method.equals("getInt"))return ((Number)cols[idx]).intValue();
    if(method.equals("getLong"))return ((Number)cols[idx]).longValue();
    if(method.equals("getString"))return (String)cols[idx];
    if(method.equals("getBoolean"))return (Boolean)cols[idx];
    throw new UnsupportedOperationException(method);
   });
  }
  @Override public <T> List<T> query(String sql,RowMapper<T> mapper,Object...args){
   try{return List.of(mapper.mapRow(cursor(8,"SP008","Áo polo",1,"Áo polo",aggregate,true,"image",200000L,"Màu: Navy"),0));}
   catch(Exception e){throw new RuntimeException(e);}
  }
  @Override public <T>T query(String sql,ResultSetExtractor<T> x,Object...args){
    try{return x.extractData(cursor(aggregate));}catch(Exception e){throw new RuntimeException(e);}
  }
  @Override public <T>T queryForObject(String sql,Class<T> cls,Object...args){return cls.cast(Integer.valueOf(0));}
  @Override public void query(String sql,RowCallbackHandler cb,Object...args){
   try{for(var e:bySize.entrySet())cb.processRow(cursor(e.getKey(),e.getValue()));}
   catch(Exception e){throw new RuntimeException(e);}
  }
  @Override public int update(String sql,Object...args){
   writes++;
   if(sql.startsWith("INSERT INTO mens_size_stock("))bySize.put((String)args[1],(Integer)args[2]);
   else if(sql.startsWith("UPDATE san_pham SET so_luong_ton"))aggregate=((Number)args[0]).intValue();
   return 1;
  }
 }
 static Map<String,String> quantities(int s,int m,int l){Map<String,String> a=new LinkedHashMap<>();a.put("size_S",""+s);a.put("size_M",""+m);a.put("size_L",""+l);a.put("size_XL","0");a.put("size_XXL","0");return a;}
 static Map<String,String> snap(Db db,Map<String,String> next){Map<String,String> x=new LinkedHashMap<>(next);
   x.put("snapshot_total",""+db.aggregate);x.put("snapshot_managed",db.bySize.isEmpty()?"false":"true");
   for(String size:List.of("S","M","L","XL","XXL"))x.put("snapshot_"+size,""+db.bySize.getOrDefault(size,0));return x;}
 static void yes(boolean v,String m){if(!v)throw new AssertionError(m);}
 static void rejects(Runnable r,String m){try{r.run();throw new AssertionError("Should reject "+m);}catch(IllegalArgumentException expected){}}
 public static void main(String[] args){
  Db db=new Db(0);MensSizeInventory service=new MensSizeInventory(db); MensStockIntakeGuard guard=new MensStockIntakeGuard(db,service);
  rejects(()->guard.apply(8,snap(db,quantities(2,3,0)),"","admin"),"missing initial reason");
  yes(db.aggregate==0&&db.writes==0,"No writes on invalid initial entry");
  guard.apply(8,snap(db,quantities(2,3,0)),"Nhập kho đầu tiên","admin");
  yes(db.aggregate==5 && db.bySize.get("S")==2 && db.bySize.get("M")==3,"Initial addition from zero failed");
  Map<String,String> old=snap(db,quantities(2,3,0));
  guard.apply(8,snap(db,quantities(2,7,1)),"Nhập bổ sung 5 chiếc","admin");
  yes(db.aggregate==10&&db.bySize.get("M")==7&&db.bySize.get("L")==1,"Aggregate equals sum after managed increment");
  int writes=db.writes;
  rejects(()->guard.apply(8,old,"Hàng vừa bán","admin"),"stale snapshot");
  yes(writes==db.writes,"Stale snapshot modified DB");
  Db legacy=new Db(31);MensStockIntakeGuard pending=new MensStockIntakeGuard(legacy,new MensSizeInventory(legacy));
  rejects(()->pending.apply(8,snap(legacy,quantities(2,8,25)),"Lỗi","admin"),"legacy baseline 31 -> 35");
  yes(legacy.aggregate==31&&legacy.writes==0,"Legacy stock silently invented");
  System.out.println("PASS: first receipt 0->5, sum size after addition 5->10, stale snapshot rejected, legacy nonzero protected");
 }
}''')
    sources=[str(f) for f in p.rglob('*.java')]
    cmd=['javac','--release','21','-encoding','UTF-8','-d',str(p/'classes'),*sources]
    res=subprocess.run(cmd,capture_output=True,text=True)
    if res.returncode:raise AssertionError(res.stdout+'\n'+res.stderr)
    res=subprocess.run(['java','-cp',str(p/'classes'),'TestAuto'],capture_output=True,text=True)
    if res.returncode:raise AssertionError(res.stdout+'\n'+res.stderr)
    print(res.stdout.strip())
