package com.example.mens_store.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.List;

@Component
public class StudioSchema implements CommandLineRunner {
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    public StudioSchema(JdbcTemplate db, TransactionTemplate tx){this.db=db;this.tx=tx;}
    @Override public void run(String... args){
        db.execute("""
            CREATE TABLE IF NOT EXISTS ms_admin_grant(
              tai_khoan_id BIGINT PRIMARY KEY,
              FOREIGN KEY(tai_khoan_id) REFERENCES tai_khoan(tai_khoan_id) ON DELETE CASCADE)
            """);
        db.execute("""
            CREATE TABLE IF NOT EXISTS ms_contact(
              id BIGINT AUTO_INCREMENT PRIMARY KEY, sender VARCHAR(100) NOT NULL, email VARCHAR(190) NOT NULL,
              body VARCHAR(1500) NOT NULL, sent_at DATETIME NOT NULL, state VARCHAR(12) NOT NULL)
            """);
        tx.executeWithoutResult(status->{
            if(db.queryForObject("select count(*) from san_pham",Long.class)!=0 ||
               db.queryForObject("select count(*) from danh_muc",Long.class)!=0) return;
            var groups=List.of("Áo thun","Sơ mi","Áo polo","Quần nam","Áo khoác","Phụ kiện");
            for(int i=0;i<groups.size();i++)
                db.update("insert into danh_muc(danh_muc_id,ma_danh_muc,ten_danh_muc,thu_tu) values (?,?,?,?)",
                    i+1,"DM0"+(i+1),groups.get(i),i+1);
            var names=List.of("Áo thun cotton trắng","Áo thun oversize đen","Áo thun graphic","Áo thun kẻ ngang",
              "Sơ mi Oxford trắng","Sơ mi denim","Sơ mi linen be","Polo navy","Polo kem","Polo xanh rêu",
              "Chino be","Jeans ống đứng","Cargo đen","Quần short xám","Bomber đen","Hoodie xám",
              "Cardigan nâu","Thắt lưng đen","Mũ lưỡi trai","Túi tote canvas");
            int[] prices={189,219,239,229,359,399,429,289,299,319,439,499,459,279,599,469,489,199,159,169};
            for(int i=1;i<=names.size();i++){
                int group=i<=4?1:i<=7?2:i<=10?3:i<=14?4:i<=17?5:6;
                db.update("""
                    insert into san_pham(ma_san_pham,ten_san_pham,danh_muc_id,mo_ta,thong_so,hinh_anh,gia_ban,so_luong_ton,noi_bat)
                    values(?,?,?,?,?,?,?,?,?)
                    ""","SP%03d".formatted(i),names.get(i-1),group,groups.get(group-1)+" · "+names.get(i-1),
                    "Mẫu minh họa","/images/products/sp"+i+".svg",prices[i-1]*1000,0,i%3==1);
            }
        });
    }
}
