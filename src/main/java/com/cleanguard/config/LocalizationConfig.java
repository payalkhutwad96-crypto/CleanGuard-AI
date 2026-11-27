package com.cleanguard.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.LocaleResolver;

import java.util.Locale;

/**
 * Registers the application's LocaleResolver bean.
 *
 * IMPORTANT — single source of truth: this resolver reads/writes the SAME
 * session attribute SettingsController.updateSettings() already writes:
 *
 *     session.setAttribute("language", language)   // "English" | "Hindi" | "Marathi"
 *
 * No second/competing session key is introduced. No new Controller,
 * Service, Repository, Entity, DTO, or database table is created — this
 * is purely a Spring MVC configuration bean, exactly as the standard
 * Spring Boot + Thymeleaf i18n architecture requires.
 *
 * Spring MVC's DispatcherServlet automatically calls
 * localeResolver.resolveLocale(request) on every request and stores the
 * result in LocaleContextHolder. Thymeleaf's #{...} message expressions
 * and the #locale expression object read the locale from there, and
 * SettingsController can call
 * messageSource.getMessage(key, null, LocaleContextHolder.getLocale())
 * without any extra plumbing.
 *
 * The bean MUST be named "localeResolver" (the method name below) —
 * Spring MVC's WebMvcAutoConfiguration looks up a bean with that exact
 * name and backs off its own default (AcceptHeaderLocaleResolver) via
 * @ConditionalOnMissingBean, so this does not create a duplicate bean.
 */
@Configuration
public class LocalizationConfig {

    private static final String SESSION_LANGUAGE_KEY = "language";

    @Bean
    public LocaleResolver localeResolver() {
        return new LocaleResolver() {

            @Override
            public Locale resolveLocale(HttpServletRequest request) {
                // getSession(false): never force-create a session as a side
                // effect of resolving a locale (mirrors the fix already
                // applied in GlobalAppearanceModelAdvice for theme/accentColor).
                HttpSession session = request.getSession(false);
                String language = (session != null)
                        ? (String) session.getAttribute(SESSION_LANGUAGE_KEY)
                        : null;
                return toLocale(language);
            }

            @Override
            public void setLocale(HttpServletRequest request, HttpServletResponse response, Locale locale) {
                // Not used by this application today — SettingsController
                // already writes session.setAttribute("language", language)
                // directly via the existing /settings/update endpoint.
                // Implemented defensively so this resolver still behaves
                // correctly if a LocaleChangeInterceptor is ever added later,
                // without introducing a second session key.
                HttpSession session = request.getSession();
                session.setAttribute(SESSION_LANGUAGE_KEY, toLanguageName(locale));
            }

            private Locale toLocale(String language) {
                if (language == null) {
                    return Locale.ENGLISH;
                }
                switch (language) {
                    case "Hindi":
                        return new Locale("hi");
                    case "Marathi":
                        return new Locale("mr");
                    case "English":
                    default:
                        return Locale.ENGLISH;
                }
            }

            private String toLanguageName(Locale locale) {
                if (locale == null) {
                    return "English";
                }
                String lang = locale.getLanguage();
                if ("hi".equals(lang)) return "Hindi";
                if ("mr".equals(lang)) return "Marathi";
                return "English";
            }
        };
    }
}