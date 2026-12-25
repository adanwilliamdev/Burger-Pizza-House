package com.burgerpizzahouse.web;

import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import com.burgerpizzahouse.service.BusinessException;
import com.burgerpizzahouse.security.AppUserDetailsService;
import com.burgerpizzahouse.security.AppUserDetails;
import com.burgerpizzahouse.service.UserService;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class AuthViewController {

    private final UserService users;
    private final AppUserDetailsService userDetails;

    public AuthViewController(UserService users, AppUserDetailsService userDetails) {
        this.users = users;
        this.userDetails = userDetails;
    }

    @GetMapping("/")
    public String root() {
        return "redirect:/dashboard";
    }

    @GetMapping("/login")
    public String login(Authentication authentication,
                        @RequestParam(required = false) String error,
                        @RequestParam(required = false) String logout,
                        Model model) {
        if (authentication != null && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken)) {
            return "redirect:/dashboard";
        }
        if (error != null) {
            model.addAttribute("errorMessage", switch (error) {
                case "locked" -> "Muitas tentativas de login. Tente novamente em alguns minutos.";
                case "inactive" -> "Esta conta está inativa.";
                default -> "Credenciais inválidas.";
            });
        }
        model.addAttribute("loggedOut", logout != null);
        return "login";
    }

    @GetMapping("/me")
    public String me(@AuthenticationPrincipal AppUserDetails me, Model model) {
        model.addAttribute("profile", users.get(me.getId()));
        return "me";
    }

    @PostMapping("/me/password")
    public String changePassword(@RequestParam String currentPassword, @RequestParam String newPassword,
                                 @RequestParam String confirmation, @AuthenticationPrincipal AppUserDetails me,
                                 HttpServletRequest request, HttpServletResponse response,
                                 RedirectAttributes redirect) {
        if (!newPassword.equals(confirmation)) {
            redirect.addFlashAttribute("error", "A confirmação não confere com a nova senha.");
            return "redirect:/me";
        }
        try {
            users.changeOwnPassword(me.getId(), currentPassword, newPassword, request.getRemoteAddr());
        } catch (BusinessException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:/me";
        }
        // A troca encerra as sessões antigas: renova esta para quem trocou continuar logado.
        AppUserDetails fresh = (AppUserDetails) userDetails.loadUserByUsername(me.getUsername());
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(fresh, null, fresh.getAuthorities()));
        SecurityContextHolder.setContext(context);
        request.changeSessionId();
        new HttpSessionSecurityContextRepository().saveContext(context, request, response);
        redirect.addFlashAttribute("success", "Senha alterada.");
        return "redirect:/me";
    }
}
