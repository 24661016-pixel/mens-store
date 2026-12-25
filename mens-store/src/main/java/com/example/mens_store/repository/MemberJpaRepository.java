package com.example.mens_store.repository;

import com.example.mens_store.entity.MemberRecord;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MemberJpaRepository extends JpaRepository<MemberRecord,Long> {}
