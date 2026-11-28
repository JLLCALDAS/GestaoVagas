package br.com.jllcaldas.gestao_vagas.frontend;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/{account:candidate|company}")
public class AccountController {

    private final RestClient api;

    public AccountController(@Value("${gestao-vagas.api-url}") String apiUrl) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(5));
        api = RestClient.builder().baseUrl(apiUrl).requestFactory(factory).build();
    }

    @ModelAttribute
    void preparePage(@PathVariable("account") String account, HttpSession session, Model model) {
        synchronized (session) {
            if (session.getAttribute("formToken") == null) {
                session.setAttribute("formToken", UUID.randomUUID().toString());
            }
            model.addAttribute("formToken", session.getAttribute("formToken"));
        }
        model.addAttribute("account", account);
        model.addAttribute("candidate", account.equals("candidate"));
    }

    @GetMapping("/login")
    String loginPage() {
        return "candidate/login";
    }

    @GetMapping("/register")
    String registerPage() {
        return "account/register";
    }

    @PostMapping("/login")
    String login(@PathVariable("account") String account, @RequestParam String username,
                 @RequestParam String password, @RequestParam String formToken,
                 HttpServletRequest request, Model model) {
        HttpSession session = request.getSession();
        verifyForm(session, formToken);
        model.addAttribute("username", username);
        try {
            String path = account.equals("candidate") ? "/candidate/auth/" : "/company/auth";
            var token = api.post().uri(path).contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("username", username, "password", password))
                    .retrieve().body(Token.class);
            if (token != null && token.access_token() != null && !token.access_token().isBlank()
                    && token.expires_in() > System.currentTimeMillis()) {
                request.changeSessionId();
                session.setAttribute(account + "Login", new Login(username, token));
                return "redirect:/" + account + "/area";
            }
            model.addAttribute("error", "A API retornou uma sessão inválida.");
        } catch (RestClientResponseException e) {
            model.addAttribute("error", e.getStatusCode().value() == 401
                    ? "Usuário ou senha inválidos." : "A API não conseguiu concluir o login.");
        } catch (RestClientException e) {
            model.addAttribute("error", "Não foi possível comunicar com a API. Tente novamente.");
        }
        return loginPage();
    }

    @PostMapping("/register")
    String register(@PathVariable("account") String account, @RequestParam Map<String, String> fields,
                    HttpSession session, Model model, RedirectAttributes redirect) {
        verifyForm(session, fields.get("formToken"));
        String profileField = account.equals("candidate") ? "curriculum" : "website";
        var body = new LinkedHashMap<String, String>();
        for (String field : List.of("name", "username", "email", "description", profileField)) {
            body.put(field, fields.getOrDefault(field, "").strip());
        }
        model.addAttribute("values", new LinkedHashMap<>(body));
        String password = fields.getOrDefault("password", "");
        if (body.get("name").isBlank() || !body.get("username").matches("\\S+")
                || !body.get("email").matches("[^\\s@]+@[^\\s@]+")
                || password.isBlank() || password.length() < 6 || password.length() > 50) {
            model.addAttribute("error", "Informe nome, usuário sem espaços, e-mail válido e senha de 6 a 50 caracteres.");
            return registerPage();
        }
        body.put("password", password);
        try {
            api.post().uri("/" + account + "/").contentType(MediaType.APPLICATION_JSON)
                    .body(body).retrieve().toBodilessEntity();
            redirect.addFlashAttribute("success", "Cadastro concluído. Entre com seu usuário e senha.");
            return "redirect:/" + account + "/login";
        } catch (RestClientResponseException e) {
            model.addAttribute("error", e.getStatusCode().is4xxClientError()
                    ? "Cadastro recusado. Confira os dados e se o usuário ou e-mail já está em uso."
                    : "A API não conseguiu concluir o cadastro.");
        } catch (RestClientException e) {
            model.addAttribute("error", "Não foi possível comunicar com a API. Tente novamente.");
        }
        return registerPage();
    }

    @GetMapping("/area")
    String area(@PathVariable("account") String account, HttpSession session, Model model) {
        if (session.getAttribute(account + "Login") instanceof Login login
                && login.token().expires_in() > System.currentTimeMillis()) {
            model.addAttribute("username", login.username());
            return "account/area";
        }
        session.removeAttribute(account + "Login");
        return "redirect:/" + account + "/login";
    }

    @PostMapping("/logout")
    String logout(@PathVariable("account") String account, @RequestParam String formToken, HttpSession session) {
        verifyForm(session, formToken);
        session.removeAttribute(account + "Login");
        return "redirect:/" + account + "/login";
    }

    private void verifyForm(HttpSession session, String formToken) {
        if (!session.getAttribute("formToken").equals(formToken)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }

    record Token(String access_token, long expires_in) {}

    private record Login(String username, Token token) {}
}
