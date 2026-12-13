package com.burgerpizzahouse.repository;

import com.burgerpizzahouse.domain.Customer;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerRepository extends JpaRepository<Customer, Long> {

    Optional<Customer> findByPhoneDigits(String phoneDigits);

    /** {@code pattern} e {@code digits} são padrões LIKE já montados e escapados pelo serviço (nunca nulos). */
    @Query("select c from Customer c where lower(c.name) like :pattern escape '\\' or c.phoneDigits like :digits")
    Page<Customer> search(@Param("pattern") String pattern, @Param("digits") String digits, Pageable pageable);

    /**
     * Cadastra o cliente se o telefone ainda não existir. O ON CONFLICT evita que dois pedidos simultâneos do mesmo
     * telefone derrubem a transação por violação do índice único.
     */
    @Modifying
    @Query(value = "insert into customers (name, phone, phone_digits, address, active, created_at, updated_at) "
            + "values (:name, :phone, :digits, :address, true, now(), now()) on conflict (phone_digits) do nothing",
            nativeQuery = true)
    int insertIfAbsent(@Param("name") String name, @Param("phone") String phone,
                       @Param("digits") String digits, @Param("address") String address);
}
