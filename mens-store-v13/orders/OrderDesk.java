package com.example.mens_store.service;

import java.time.LocalDateTime;
import java.util.*;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read-only views. A cancellation takes precedence over any historical request. */
@Service
@Transactional(readOnly=true)
public class OrderDesk {
    private final NamedParameterJdbcTemplate db;
    private final ReturnItems items;
    private final MensCustomerCare care;
    public OrderDesk(NamedParameterJdbcTemplate db, ReturnItems items, MensCustomerCare care) {
        this.db=db;
        this.items=items;
        this.care=care;
    }

    public record Row(Long id, long orderId, String code, String name, String phone,
                      LocalDateTime placed, long total, String orderStatus, String method,
                      String paymentStatus, String kind, String reason, String details, String adminNote,
                      String status, LocalDateTime at, LocalDateTime processed, Long refund) {}
    public record Counts(long purchases, long cancelled, long returns) {}
    public record Page(String group, Counts counts, String keyword, String filter, String type,
                       Map<String,String> options, long matches, int number, long pages,
                       List<Row> rows, Map<Long,List<String>> lines) {}

    private static final String REQUESTS="""
        FROM don_hang d
        LEFT JOIN mens_care_requests r ON r.id=(
            SELECT MAX(x.id) FROM mens_care_requests x WHERE x.order_id=d.don_hang_id
              AND ((d.trang_thai='DA_HUY' AND x.kind='CANCEL')
                OR (d.trang_thai<>'DA_HUY' AND x.kind IN ('RETURN','EXCHANGE'))))
        """;
    private static final String REFUNDS=" LEFT JOIN ms_order_refunds f ON f.request_id=r.id ";
    private static final String COLUMNS="""
        SELECT d.don_hang_id,d.ma_don_hang,d.ten_nguoi_nhan,d.sdt_nguoi_nhan,d.thoi_gian_dat,
               d.tong_tien,d.trang_thai,d.phuong_thuc_thanh_toan,d.trang_thai_thanh_toan,
               r.id,r.kind,r.reason,r.details,r.admin_note,r.status,r.processed_at,f.amount,
               CASE WHEN d.trang_thai='DA_HUY' THEN COALESCE(r.created_at,
                    (SELECT MAX(e.happened_at) FROM mens_order_events e
                     WHERE e.order_id=d.don_hang_id AND e.event_type='DA_HUY'))
                    ELSE COALESCE(r.created_at,d.thoi_gian_dat) END AS event_at
        """;
    private static final int LIMIT=15;

    public Counts adminTotals() {return totals(" WHERE 1=1 ",Map.of());}
    private Counts totals(String scope, Map<String,Object> args) {
        return db.queryForObject("""
            SELECT COUNT(*), COUNT(CASE WHEN d.trang_thai='DA_HUY' THEN 1 END),
                   COUNT(CASE WHEN r.kind IN ('RETURN','EXCHANGE') THEN 1 END)
            """+REQUESTS+scope,args,(rs,n)->new Counts(rs.getLong(1)-rs.getLong(2)-rs.getLong(3),
                                                      rs.getLong(2),rs.getLong(3)));
    }

    public Page forCustomer(long accountId,String group,int page) {
        return find(accountId, "huy".equals(group)?"huy":"doi-tra".equals(group)?"doi-tra":"mua", "", "", "",page);
    }
    public Page forAdmin(boolean cancelled,String keyword,String filter,String type,int page) {
        return find(null,cancelled?"huy":"doi-tra",keyword,filter,type,page);
    }
    private Page find(Long owner,String group,String keyword,String filter,String type,int requested) {
        var args=new HashMap<String,Object>();
        String scope=" WHERE 1=1 ";
        if (owner!=null) {
            scope=" WHERE d.tai_khoan_id=:account ";
            args.put("account",owner);
        }
        Counts counts=totals(scope,args);
        boolean cancelled=group.equals("huy"), returns=group.equals("doi-tra");
        String where=scope+switch(group) {
            case "huy" -> " AND d.trang_thai='DA_HUY'";
            case "doi-tra" -> " AND r.kind IN ('RETURN','EXCHANGE')";
            default -> " AND d.trang_thai<>'DA_HUY' AND r.id IS NULL";
        };
        var options=new LinkedHashMap<String,String>();
        if(cancelled) {
            options.put("KHACH","Khách đã hủy");
            options.put("KHAC","Không có phiếu hủy của khách");
        } else if(returns) {
            options.put("MOI","Chờ kiểm tra");
            options.put("DANG_XU_LY","Đang xử lý");
            options.put("CHAP_NHAN","Chờ nhận hàng");
            options.put("DA_NHAN_HANG","Chờ đổi hàng");
            options.put("HOAN_THANH","Đã nhận hàng trả / Đã đổi");
            options.put("CHO_HOAN","Chờ hoàn tiền");
            options.put("DA_HOAN","Đã hoàn tiền");
            options.put("TU_CHOI","Đã từ chối");
        }
        if(!options.containsKey(filter)) filter="";
        if(!returns || !Set.of("RETURN","EXCHANGE").contains(type)) type="";
        if(!type.isEmpty()) {
            where+=" AND r.kind=:type";
            args.put("type",type);
        }
        where+=switch(filter) {
            case "" -> "";
            case "KHACH" -> " AND r.kind='CANCEL'";
            case "KHAC" -> " AND r.id IS NULL";
            case "DA_HOAN" -> " AND r.kind='RETURN' AND f.amount IS NOT NULL";
            case "CHO_HOAN" -> " AND r.kind='RETURN' AND r.status='HOAN_THANH' AND f.amount IS NULL AND d.trang_thai_thanh_toan='DA_THANH_TOAN' AND d.tong_tien>0";
            default -> {args.put("status",filter); yield " AND r.status=:status";}
        };
        keyword=keyword.strip();
        if(keyword.length()>64) keyword=keyword.substring(0,64);
        if(!keyword.isBlank()) {
            where+=" AND (LOCATE(:q,d.ma_don_hang)>0 OR LOCATE(:q,d.ten_nguoi_nhan)>0 OR LOCATE(:q,d.sdt_nguoi_nhan)>0)";
            args.put("q",keyword);
        }
        String source=REQUESTS+REFUNDS+where;
        long found=db.queryForObject("SELECT COUNT(*) "+source,args,Long.class);
        long pages=Math.max(1,(found+LIMIT-1)/LIMIT);
        int page=(int)Math.min(pages,Math.max(1,requested));
        args.put("skip",(page-1L)*LIMIT);
        args.put("size",LIMIT);
        List<Row> rows=db.query(COLUMNS+source+" ORDER BY event_at DESC,d.don_hang_id DESC LIMIT :size OFFSET :skip",
            args,(rs,n)->new Row(rs.getObject("id",Long.class),rs.getLong("don_hang_id"),rs.getString("ma_don_hang"),
                rs.getString("ten_nguoi_nhan"),rs.getString("sdt_nguoi_nhan"),rs.getObject("thoi_gian_dat",LocalDateTime.class),
                rs.getLong("tong_tien"),rs.getString("trang_thai"),rs.getString("phuong_thuc_thanh_toan"),
                rs.getString("trang_thai_thanh_toan"),rs.getString("kind"),rs.getString("reason"),
                rs.getString("details"),rs.getString("admin_note"),rs.getString("status"),
                rs.getObject("event_at",LocalDateTime.class),rs.getObject("processed_at",LocalDateTime.class),
                rs.getObject("amount",Long.class)));
        var ids=rows.stream().map(Row::orderId).toList();
        Map<Long,List<String>> lines=new HashMap<>();
        if(!ids.isEmpty()){
            if(returns) lines.putAll(items.forOrders(ids));
            else db.query("""
                SELECT don_hang_id,ten_san_pham,kich_co,so_luong FROM chi_tiet_don_hang
                WHERE don_hang_id IN (:ids) ORDER BY chi_tiet_don_hang_id
                """,Map.of("ids",ids),rs->{
                    String size=rs.getString(3);
                    lines.computeIfAbsent(rs.getLong(1),k->new ArrayList<>())
                         .add(rs.getString(2)+(size==null||size.isBlank()||"DEFAULT".equals(size)?"":" · "+size)+" × "+rs.getInt(4));
                });
        }
        return new Page(group,counts,keyword,filter,type,options,found,page,pages,rows,lines);
    }

    public String kindName(String kind) {
        if(kind==null) return "Đã hủy";
        return switch(kind){
            case "EXCHANGE" -> "Đổi hàng";
            case "RETURN" -> "Trả hàng";
            case "CANCEL" -> "Khách đã hủy";
            default -> "Yêu cầu khác";
        };
    }
    public String reasonName(String kind,String reason) {
        if(reason==null) return "Không có phiếu hủy của khách";
        var labels="CANCEL".equals(kind)?care.cancelReasons():care.returnReasons();
        return labels.getOrDefault(reason,reason);
    }
    public String statusName(String kind,String status) {
        if(status==null) return "Đã hủy";
        return switch(status){
            case "MOI" -> "Chờ kiểm tra";
            case "DANG_XU_LY" -> "Đang xử lý";
            case "CHAP_NHAN" -> "Đã duyệt · Chờ nhận hàng";
            case "DA_NHAN_HANG" -> "Đã nhận · Chờ đổi hàng";
            case "HOAN_THANH" -> "EXCHANGE".equals(kind)?"Đã đổi hàng":"Đã nhận hàng trả";
            case "TU_CHOI" -> "Đã từ chối";
            case "DA_XU_LY" -> "Đã xử lý";
            default -> "Đang cập nhật";
        };
    }
}
