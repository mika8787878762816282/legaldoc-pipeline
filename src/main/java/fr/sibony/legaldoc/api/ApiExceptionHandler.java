package fr.sibony.legaldoc.api;

import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.net.URI;

/**
 * Traduction des erreurs en réponses RFC 7807.
 *
 * <p>Sans ce gestionnaire, une juridiction inconnue passée en paramètre remonte
 * une 500 avec une trace Spring en clair. Ici elle devient une 400 explicite,
 * qui dit au client ce qu'il doit corriger.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail parametreInvalide(MethodArgumentTypeMismatchException e) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                "Valeur invalide pour le paramètre « %s » : %s".formatted(e.getName(), e.getValue()));
        detail.setTitle("Paramètre invalide");
        detail.setType(URI.create("urn:legaldoc:erreur:parametre-invalide"));
        return detail;
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail contrainteViolee(ConstraintViolationException e) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, e.getMessage());
        detail.setTitle("Requête invalide");
        detail.setType(URI.create("urn:legaldoc:erreur:contrainte"));
        return detail;
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail inattendue(Exception e) {
        // La trace part dans les logs, jamais dans la réponse.
        log.error("Erreur non gérée", e);
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Une erreur interne est survenue.");
        detail.setTitle("Erreur interne");
        detail.setType(URI.create("urn:legaldoc:erreur:interne"));
        return detail;
    }
}
