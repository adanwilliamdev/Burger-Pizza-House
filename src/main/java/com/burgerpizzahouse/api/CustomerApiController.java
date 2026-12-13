package com.burgerpizzahouse.api;

import com.burgerpizzahouse.dto.CustomerDtos.CustomerDetailResponse;
import com.burgerpizzahouse.dto.CustomerDtos.CustomerRequest;
import com.burgerpizzahouse.dto.CustomerDtos.CustomerResponse;
import com.burgerpizzahouse.security.AppUserDetails;
import com.burgerpizzahouse.service.BusinessException;
import com.burgerpizzahouse.service.CustomerService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/customers")
@Tag(name = "customers")
@Validated
public class CustomerApiController {

    private final CustomerService customers;

    public CustomerApiController(CustomerService customers) {
        this.customers = customers;
    }

    /** Busca por nome ou telefone; o total vem no cabeçalho {@value OrderApiController#TOTAL_COUNT_HEADER}. */
    @GetMapping
    public ResponseEntity<List<CustomerResponse>> list(
            @RequestParam(name = "q", required = false) @Size(max = 100) String query,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit,
            @RequestParam(defaultValue = "0") @Min(0) int page) {
        Page<CustomerResponse> result = customers.list(query, page, limit);
        return ResponseEntity.ok()
                .header(OrderApiController.TOTAL_COUNT_HEADER, String.valueOf(result.getTotalElements()))
                .body(result.getContent());
    }

    /** Cliente pelo telefone (qualquer formatação); 404 se não houver. */
    @GetMapping("/by-phone")
    public CustomerResponse byPhone(@RequestParam @Size(max = 30) String phone) {
        return customers.findByPhone(phone).orElseThrow(() -> BusinessException.notFound("Cliente não encontrado."));
    }

    @GetMapping("/{id}")
    public CustomerDetailResponse get(@PathVariable Long id) {
        return customers.detail(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CustomerResponse create(@Valid @RequestBody CustomerRequest request,
                                   @AuthenticationPrincipal AppUserDetails user) {
        return customers.create(request, user.getId());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public CustomerResponse update(@PathVariable Long id, @Valid @RequestBody CustomerRequest request,
                                   @AuthenticationPrincipal AppUserDetails user) {
        return customers.update(id, request, user.getId());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public void delete(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails user) {
        customers.delete(id, user.getId());
    }
}
