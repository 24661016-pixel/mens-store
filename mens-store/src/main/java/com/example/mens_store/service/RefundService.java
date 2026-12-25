package com.example.mens_store.service;

import com.example.mens_store.dto.SalesWindow;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class RefundService {
    private final JdbcTemplate db;
    public RefundService(JdbcTemplate db){this.db=db;}
    private static final DateTimeFormatter DISPLAY=DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final String ELIGIBLE="""
        FROM mens_care_requests r
        JOIN don_hang d ON d.don_hang_id=r.order_id
        LEFT JOIN ms_order_refunds f ON f.order_id=d.don_hang_id
        WHERE r.kind='RETURN' AND r.status='HOAN_THANH' AND d.trang_thai='HOAN_TAT'
          AND d.trang_thai_thanh_toan='DA_THANH_TOAN' AND d.tong_tien>0
        """;
    private static final String FIELDS="""
        SELECT r.id, d.don_hang_id, d.ma_don_hang, d.tong_tien,
          GREATEST(r.created_at, COALESCE(d.thoi_gian_thanh_toan,d.thoi_gian_dat)),
          f.amount, f.method, f.refunded_at
        """;
    public record Entry(long request,long order,String code,long limit,LocalDateTime earliest,
                        Long amount,String method,LocalDateTime at){
        public String minTime(){return earliest.truncatedTo(ChronoUnit.MINUTES).toString();}
        public String confirmation(){
            return at==null?"":("CASH".equals(method)?"Tiền mặt":"Chuyển khoản")+" · "+DISPLAY.format(at);
        }
    }
    private final org.springframework.jdbc.core.RowMapper<Entry> mapper=(rs,n)->new Entry(
        rs.getLong(1),rs.getLong(2),rs.getString(3),rs.getLong(4),rs.getObject(5,LocalDateTime.class),
        rs.getObject(6,Long.class),rs.getString(7),rs.getObject(8,LocalDateTime.class));
    public Map<Long,Entry> completed(){
        var result=new HashMap<Long,Entry>();
        db.query(FIELDS+ELIGIBLE,mapper).forEach(e->result.put(e.request(),e));
        return result;
    }
    public static LocalDateTime now(){
        return LocalDateTime.now(SalesWindow.ZONE).truncatedTo(ChronoUnit.MINUTES);
    }
    static void validate(Entry e,long amount,String method,LocalDateTime at,LocalDateTime now,boolean acknowledged){
        if(e.amount()!=null)throw new IllegalArgumentException("Đơn này đã ghi nhận hoàn tiền.");
        if(!acknowledged)throw new IllegalArgumentException("Hãy xác nhận bạn đã hoàn tiền cho khách.");
        if(amount<=0 || amount>e.limit())throw new IllegalArgumentException("Số tiền hoàn phải lớn hơn 0 và không vượt tiền đã thu của đơn.");
        if(!"CASH".equals(method) && !"BANK".equals(method))throw new IllegalArgumentException("Chọn hình thức hoàn tiền.");
        if(at==null || at.isBefore(e.earliest().truncatedTo(ChronoUnit.MINUTES)) || at.isAfter(now))
            throw new IllegalArgumentException("Ngày hoàn phải từ lúc có yêu cầu trả hàng và đã thu tiền đến hiện tại.");
    }
    // Manual reconciliation only. A single return request exists per order.
    @Transactional
    public void record(long request,long amount,String method,LocalDateTime at,String actor,boolean acknowledged){
        var row=db.query(FIELDS+ELIGIBLE+" AND r.id=? FOR UPDATE",mapper,request)
            .stream().findFirst().orElseThrow(()->new IllegalArgumentException("Cần đơn đã thu tiền, giao xong và xử lý trả hàng hoàn tất."));
        var now=now();
        validate(row,amount,method,at,now,acknowledged);
        try {
            db.update("""
                INSERT INTO ms_order_refunds(request_id,order_id,amount,method,refunded_at,recorded_at,recorded_by)
                VALUES(?,?,?,?,?,?,?)
                """,request,row.order(),amount,method,at,now,actor);
        }catch(DuplicateKeyException ex){
            throw new IllegalArgumentException("Đơn này đã ghi nhận hoàn tiền.");
        }
    }
}
