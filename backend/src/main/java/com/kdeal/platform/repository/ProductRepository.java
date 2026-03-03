package com.kdeal.platform.repository;

import com.kdeal.platform.domain.Product;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

    /**
     * URL로 이미 존재하는 상품인지 확인
     * - 존재하면 Optional<Product> 반환
     * - 없으면 Optional.empty() 반환
     */
    Optional<Product> findByUrl(String url);
}
