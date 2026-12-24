package com.example.mens_store.entity;

import jakarta.persistence.*;
import java.time.*;
import com.example.mens_store.dto.ContactInput;

@Entity @Table(name="ms_contact")
public class Inquiry {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="sender") private String sender;
    @Column(name="email") private String email;
    @Column(name="body") private String body;
    @Column(name="sent_at") private LocalDateTime sentAt;
    @Column(name="state") private String state;
    protected Inquiry(){}
    public Inquiry(ContactInput form){
        sender=form.name().strip();
        email=form.email().strip();
        body=form.message().strip();
        sentAt=LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        state="NEW";
    }
    public Long getId(){ return id; }
    public String getSender(){ return sender; }
    public String getEmail(){ return email; }
    public String getBody(){ return body; }
    public String getState(){ return state; }
    public LocalDateTime getSentAt(){ return sentAt; }
    public void handle(boolean hide){ state=hide?"HIDDEN":"DONE"; }
}
