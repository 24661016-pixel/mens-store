package com.example.mens_store.repository;

import com.example.mens_store.entity.StaffGrant;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StaffRepository extends JpaRepository<StaffGrant,Long> {}
