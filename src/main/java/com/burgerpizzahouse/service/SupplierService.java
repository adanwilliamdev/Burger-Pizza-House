package com.burgerpizzahouse.service;

import com.burgerpizzahouse.domain.AuditLog;
import com.burgerpizzahouse.domain.Supplier;
import com.burgerpizzahouse.dto.PurchasingDtos.SupplierRequest;
import com.burgerpizzahouse.dto.PurchasingDtos.SupplierResponse;
import com.burgerpizzahouse.repository.AuditLogRepository;
import com.burgerpizzahouse.repository.PurchaseRepository;
import com.burgerpizzahouse.repository.SupplierRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SupplierService {

    private final SupplierRepository suppliers;
    private final PurchaseRepository purchases;
    private final AuditLogRepository audits;

    public SupplierService(SupplierRepository suppliers, PurchaseRepository purchases, AuditLogRepository audits) {
        this.suppliers = suppliers;
        this.purchases = purchases;
        this.audits = audits;
    }

    @Transactional(readOnly = true)
    public List<SupplierResponse> list(boolean activeOnly) {
        List<Supplier> found = activeOnly ? suppliers.findByActiveTrueOrderByNameAsc()
                : suppliers.findAllByOrderByNameAsc();
        return found.stream().map(SupplierService::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public SupplierResponse get(Long id) {
        return toResponse(find(id));
    }

    @Transactional
    public SupplierResponse create(SupplierRequest request, Long userId) {
        String name = request.name().strip();
        if (suppliers.existsByNameIgnoreCase(name)) {
            throw BusinessException.conflict("Já existe um fornecedor com este nome.");
        }
        Supplier supplier = new Supplier(name);
        apply(supplier, request);
        suppliers.save(supplier);
        audits.save(new AuditLog(userId, "CREATE_SUPPLIER", "Supplier", String.valueOf(supplier.getId()),
                "Fornecedor \"" + name + "\" cadastrado"));
        return toResponse(supplier);
    }

    @Transactional
    public SupplierResponse update(Long id, SupplierRequest request, Long userId) {
        Supplier supplier = find(id);
        String name = request.name().strip();
        if (suppliers.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw BusinessException.conflict("Já existe um fornecedor com este nome.");
        }
        supplier.setName(name);
        apply(supplier, request);
        suppliers.saveAndFlush(supplier);
        audits.save(new AuditLog(userId, "UPDATE_SUPPLIER", "Supplier", String.valueOf(id),
                "Fornecedor \"" + name + "\" atualizado"));
        return toResponse(supplier);
    }

    @Transactional
    public SupplierResponse setActive(Long id, boolean active, Long userId) {
        Supplier supplier = find(id);
        supplier.setActive(active);
        suppliers.saveAndFlush(supplier);
        audits.save(new AuditLog(userId, active ? "ACTIVATE_SUPPLIER" : "DEACTIVATE_SUPPLIER", "Supplier",
                String.valueOf(id), "Fornecedor \"" + supplier.getName() + "\" " + (active ? "reativado" : "desativado")));
        return toResponse(supplier);
    }

    @Transactional
    public void delete(Long id, Long userId) {
        Supplier supplier = find(id);
        long used = purchases.countForSupplier(id);
        if (used > 0) {
            throw BusinessException.conflict("Este fornecedor tem " + used
                    + " compra(s) registrada(s) e não pode ser excluído. Desative-o, se não quiser mais usá-lo.");
        }
        suppliers.delete(supplier);
        audits.save(new AuditLog(userId, "DELETE_SUPPLIER", "Supplier", String.valueOf(id),
                "Fornecedor \"" + supplier.getName() + "\" excluído"));
    }

    private Supplier find(Long id) {
        return suppliers.findById(id).orElseThrow(() -> BusinessException.notFound("Fornecedor não encontrado."));
    }

    private static void apply(Supplier supplier, SupplierRequest request) {
        supplier.setPhone(blankToNull(request.phone()));
        supplier.setEmail(blankToNull(request.email()));
        supplier.setNotes(blankToNull(request.notes()));
    }

    private static SupplierResponse toResponse(Supplier s) {
        return new SupplierResponse(s.getId(), s.getName(), s.getPhone(), s.getEmail(), s.getNotes(), s.isActive());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
