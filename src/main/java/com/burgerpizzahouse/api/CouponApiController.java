package com.burgerpizzahouse.api;

import com.burgerpizzahouse.dto.CouponDtos.CouponPreview;
import com.burgerpizzahouse.dto.CouponDtos.CouponRequest;
import com.burgerpizzahouse.dto.CouponDtos.CouponResponse;
import com.burgerpizzahouse.security.AppUserDetails;
import com.burgerpizzahouse.service.CouponService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
@RequestMapping("/api/coupons")
@Tag(name = "coupons")
public class CouponApiController {

    private final CouponService coupons;

    public CouponApiController(CouponService coupons) {
        this.coupons = coupons;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public List<CouponResponse> list() {
        return coupons.list();
    }

    /** Confere um cupom contra o subtotal dos itens, sem consumir o uso (qualquer perfil, para o balcão). */
    @GetMapping("/validate")
    public CouponPreview validate(@RequestParam String code, @RequestParam BigDecimal subtotal,
                                  @RequestParam(defaultValue = "0") BigDecimal discount) {
        return coupons.preview(code, subtotal, discount);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public CouponResponse create(@Valid @RequestBody CouponRequest request,
                                 @AuthenticationPrincipal AppUserDetails user) {
        return coupons.create(request, user.getId());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public CouponResponse update(@PathVariable Long id, @Valid @RequestBody CouponRequest request,
                                 @AuthenticationPrincipal AppUserDetails user) {
        return coupons.update(id, request, user.getId());
    }
}
