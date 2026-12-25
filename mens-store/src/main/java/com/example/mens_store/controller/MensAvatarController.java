package com.example.mens_store.controller;

import com.example.mens_store.service.MensCustomerCare;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class MensAvatarController {
    private static final int MAX_BYTES=1024*1024;
    private final JdbcTemplate jdbc;
    public MensAvatarController(JdbcTemplate jdbc){this.jdbc=jdbc;}
    private static long account(Authentication auth){
        Long id=MensCustomerCare.account(auth);
        if(id==null)throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return id;
    }
    @GetMapping("/tai-khoan/anh-dai-dien")
    public String edit(Authentication auth,Model model){
        long id=account(auth);
        model.addAttribute("avatarExists",!jdbc.query("SELECT account_id FROM mens_customer_avatars WHERE account_id=?",
            (rs,n)->rs.getLong(1),id).isEmpty());
        return "mens/avatar";
    }
    @GetMapping(value="/tai-khoan/anh-dai-dien.png",produces=MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> image(Authentication auth){
        long id=account(auth);
        var bytes=jdbc.query("SELECT png_bytes FROM mens_customer_avatars WHERE account_id=?",
            (rs,n)->rs.getBytes(1),id);
        if(bytes.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG)
            .cacheControl(CacheControl.noStore()).header("X-Content-Type-Options","nosniff")
            .body(bytes.get(0));
    }
    @PostMapping("/tai-khoan/anh-dai-dien")
    public String upload(Authentication auth,@RequestParam("image") MultipartFile file,RedirectAttributes flash){
        long id=account(auth);
        try {
            byte[] png=normalized(file);
            jdbc.update("INSERT INTO mens_customer_avatars(account_id,png_bytes,updated_at) VALUES(?,?,?) "
                +"ON DUPLICATE KEY UPDATE png_bytes=VALUES(png_bytes),updated_at=VALUES(updated_at)",
                id,png,LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")));
            flash.addFlashAttribute("message","Đã cập nhật ảnh đại diện");
        } catch (IllegalArgumentException | IOException ex) {
            flash.addFlashAttribute("error",ex.getMessage());
        }
        return "redirect:/tai-khoan/anh-dai-dien";
    }
    private static byte[] normalized(MultipartFile file) throws IOException {
        if (file==null || file.isEmpty() || file.getSize()>MAX_BYTES)
            throw new IllegalArgumentException("Ảnh JPEG/PNG tối đa 1 MB");
        byte[] raw=file.getBytes();
        if(raw.length>MAX_BYTES || raw.length<12)throw new IllegalArgumentException("Kích thước ảnh không hợp lệ");
        boolean jpeg=(raw[0]&255)==0xff && (raw[1]&255)==0xd8 && (raw[2]&255)==0xff;
        boolean png=(raw[0]&255)==137 && raw[1]==80 && raw[2]==78 && raw[3]==71;
        if(!jpeg&&!png)throw new IllegalArgumentException("Chỉ chấp nhận ảnh JPEG hoặc PNG");
        try(ImageInputStream input=ImageIO.createImageInputStream(new ByteArrayInputStream(raw))){
            Iterator<ImageReader> readers=ImageIO.getImageReaders(input);
            if(!readers.hasNext())throw new IllegalArgumentException("Tệp ảnh không hợp lệ");
            ImageReader reader=readers.next();
            try{
                reader.setInput(input,true,true);
                int w=reader.getWidth(0),h=reader.getHeight(0);
                if(w<32||h<32||w>2400||h>2400)
                    throw new IllegalArgumentException("Ảnh cần từ 32 đến 2400 pixel mỗi chiều");
                BufferedImage image=reader.read(0);
                BufferedImage thumb=new BufferedImage(320,320,BufferedImage.TYPE_INT_RGB);
                Graphics2D g=thumb.createGraphics();
                try{
                    g.setColor(Color.WHITE);g.fillRect(0,0,320,320);
                    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                    int fit=Math.min(320*image.getWidth()/image.getHeight(),320);
                    int outW=image.getWidth()>=image.getHeight()?320:fit;
                    int outH=image.getHeight()>=image.getWidth()?320:Math.min(320,320*image.getHeight()/image.getWidth());
                    g.drawImage(image.getScaledInstance(outW,outH,Image.SCALE_SMOOTH),
                        (320-outW)/2,(320-outH)/2,outW,outH,null);
                }finally{g.dispose();}
                ByteArrayOutputStream encoded=new ByteArrayOutputStream();
                if(!ImageIO.write(thumb,"png",encoded)) throw new IOException("Không thể mã hóa ảnh");
                return encoded.toByteArray();
            }finally{reader.dispose();}
        }
    }
}
