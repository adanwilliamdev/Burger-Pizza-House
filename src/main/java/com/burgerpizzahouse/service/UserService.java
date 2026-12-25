package com.burgerpizzahouse.service;

import org.springframework.http.HttpStatus;
import java.nio.charset.StandardCharsets;
import com.burgerpizzahouse.repository.AuditLogRepository;
import com.burgerpizzahouse.domain.AuditLog;
import com.burgerpizzahouse.domain.Role;
import com.burgerpizzahouse.domain.User;
import com.burgerpizzahouse.dto.UserDtos.UserCreateRequest;
import com.burgerpizzahouse.dto.UserDtos.UserResponse;
import com.burgerpizzahouse.repository.UserRepository;
import java.util.List;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AuditLogRepository audits;
    private final LoginThrottleService throttle;

    public UserService(UserRepository users, PasswordEncoder encoder, AuditLogRepository audits,
                       LoginThrottleService throttle) {
        this.users = users;
        this.encoder = encoder;
        this.audits = audits;
        this.throttle = throttle;
    }

    @Transactional(readOnly = true)
    public List<UserResponse> list() {
        return users.findAllByOrderByNameAsc().stream().map(Mappers::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public UserResponse get(Long id) {
        return users.findById(id).map(Mappers::toResponse)
                .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado."));
    }

    /** Criação de usuários — restrita a administradores (verificado na camada web). */
    @Transactional
    public UserResponse create(UserCreateRequest request) {
        String email = request.email().strip().toLowerCase();
        String name = request.name().strip();
        if (name.length() < 2) {
            throw new BusinessException("Nome muito curto");
        }
        if (users.existsByEmailIgnoreCase(email)) {
            throw BusinessException.conflict("Já existe um usuário com este e-mail.");
        }
        Role role = request.role() == null ? Role.OPERATOR : request.role();
        User user = new User(name, email, encodeNew(request.password()), role);
        users.save(user);
        return Mappers.toResponse(user);
    }

    /** Desativa ou reativa uma conta. Ninguém desativa a si mesmo, então sempre sobra um admin ativo. */
    @Transactional
    public UserResponse setActive(Long actorId, Long userId, boolean active) {
        if (actorId.equals(userId)) {
            throw new BusinessException("Você não pode desativar ou reativar a própria conta.");
        }
        User actor = null;
        User target = null;
        for (User u : users.lockAllByIdOrdered(List.of(actorId, userId))) {
            if (u.getId().equals(actorId)) {
                actor = u;
            } else {
                target = u;
            }
        }
        if (actor == null || !actor.isActive() || !actor.isAdmin()) {
            throw BusinessException.conflict("Sua conta não tem mais permissão para isso.");
        }
        if (target == null) {
            throw BusinessException.notFound("Usuário não encontrado.");
        }
        if (target.isActive() != active) {
            target.setActive(active);
            if (!active) {
                target.revokeSessions();
            }
            users.saveAndFlush(target);
            audits.save(new AuditLog(actorId, active ? "ACTIVATE_USER" : "DEACTIVATE_USER", "User",
                    String.valueOf(userId), target.getEmail()));
        }
        return Mappers.toResponse(target);
    }

    /** Um admin define uma senha provisória para outro usuário. Para a própria, vale {@link #changeOwnPassword}. */
    @Transactional
    public void resetPassword(Long actorId, Long userId, String newPassword) {
        if (actorId.equals(userId)) {
            throw new BusinessException("Para trocar a sua senha, use \"Meu perfil\".");
        }
        User user = find(userId);
        setPassword(user, newPassword);
        audits.save(new AuditLog(actorId, "RESET_PASSWORD", "User", String.valueOf(userId), user.getEmail()));
    }

    /** Troca da própria senha; exige a atual e conta erros no mesmo bloqueio do login. */
    @Transactional
    public void changeOwnPassword(Long userId, String currentPassword, String newPassword, String clientIp) {
        User user = find(userId);
        if (throttle.isLocked(user.getEmail(), clientIp)) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS,
                    "Muitas tentativas. Tente novamente em alguns minutos.");
        }
        if (currentPassword == null || !encoder.matches(currentPassword, user.getPasswordHash())) {
            throttle.registerFailure(user.getEmail(), clientIp);
            throw new BusinessException("A senha atual está incorreta.");
        }
        setPassword(user, newPassword);
        audits.save(new AuditLog(userId, "CHANGE_PASSWORD", "User", String.valueOf(userId), user.getEmail()));
    }

    private void setPassword(User user, String newPassword) {
        user.setPasswordHash(encodeNew(newPassword));
        user.revokeSessions();
        users.saveAndFlush(user);
    }

    private String encodeNew(String password) {
        // o BCrypt só considera 72 bytes (letras acentuadas ocupam 2)
        if (password == null || password.length() < 6 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BusinessException("A senha precisa ter entre 6 e 72 caracteres.");
        }
        return encoder.encode(password);
    }

    private User find(Long id) {
        return users.findById(id).orElseThrow(() -> BusinessException.notFound("Usuário não encontrado."));
    }
}
