package com.example.mens_store.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.*;
import com.example.mens_store.entity.Inquiry;

public interface InquiryRepository extends JpaRepository<Inquiry,Long>{
    Page<Inquiry> findByStateNotOrderByIdDesc(String excluded, Pageable pageable);
    long countByState(String state);
}
