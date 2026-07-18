package com.example.upi_offline.repository;

import com.example.upi_offline.model.Account;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountRepository extends JpaRepository<Account, String> {

}
